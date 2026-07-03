# JPA & Hibernate — how this app talks to the database without SQL

This doc explains the persistence half of the lab: what an ORM does, how our three
entities map to tables, why lazy loading and N+1 matter, and what `@Transactional`
really does under the hood. Read it alongside the entity files in
`src/main/java/com/learninglab/rewards/domain/` — they carry the annotations, this doc
carries the "why". Best read after you've started the app once and seen SQL scroll by
in the console.

---

## 1. The problem an ORM solves

You know this pain from plain JDBC (or any hand-rolled data layer):

```java
// Without an ORM — for EVERY table, forever:
PreparedStatement ps = conn.prepareStatement(
    "SELECT id, name, email, tier, points, joined_on FROM members WHERE id = ?");
ps.setLong(1, id);
ResultSet rs = ps.executeQuery();
Member m = new Member();
m.setName(rs.getString("name"));   // copy column → field, one by one
// ... 5 more lines of copying ... and again for INSERT, UPDATE, DELETE
```

It's repetitive, error-prone, and the mapping between "row" and "object" is smeared
across your whole codebase. An **ORM** (Object-Relational Mapper) centralizes that
mapping: you declare *once*, on the class, how it corresponds to a table. After that
you work with Java objects and the ORM writes the SQL.

In this repo the entire "data layer" for members is:

- `domain/Member.java` — the mapping (one class = one table)
- `repository/MemberRepository.java` — an interface; the queries are generated

There is no hand-written `SELECT * FROM members` anywhere. Yet the SQL is real — turn
your eyes to the console (`spring.jpa.show-sql: true` in
`src/main/resources/application.yml` makes Hibernate print every statement).

**Interview:** "What does an ORM buy you?" — it removes the object↔row mapping
boilerplate, gives you portability across databases, and adds features like caching,
dirty checking, and lazy loading. The cost: you must understand what SQL it generates,
or it will bite you (see N+1 below).

## 2. JPA vs Hibernate — standard vs implementation

Two names, one thing, roughly:

- **JPA** (Jakarta Persistence API) is a **specification** — a set of interfaces and
  annotations (`@Entity`, `@Id`, `EntityManager`…). It contains no working code.
- **Hibernate** is the most popular **implementation** of that spec — the engine that
  actually generates and runs the SQL.

Look at the imports in `Member.java`: `jakarta.persistence.*`. Our code is written
against the *standard*. Hibernate arrives via `spring-boot-starter-data-jpa` in
`pom.xml` and plugs in underneath. In theory you could swap Hibernate for EclipseLink
without touching the entities.

Analogy from your world: JPA is to Hibernate what the JDBC API is to the Oracle
driver. Or in Angular terms: an abstract service token vs the concrete provider.

**Interview:** "Difference between JPA and Hibernate?" — JPA is the API/spec,
Hibernate implements it (and adds extras beyond the spec). Spring Data JPA is a third
layer on top that generates repository implementations.

## 3. Entities — the mapping, walked through with this repo

An **entity** is a class Hibernate maps to a table. One instance = one row. Our three:

| Entity | Table | New concept it teaches |
|---|---|---|
| `domain/Member.java` | `members` | the full anatomy: `@Entity`, `@Id`, columns, constructors |
| `domain/Reward.java` | `rewards` | `@Version` — optimistic locking |
| `domain/Redemption.java` | `redemptions` | `@ManyToOne` relationships + `FetchType.LAZY` |

The files are heavily commented — read them in that order. Highlights worth extra
depth:

### `@Id` and generation strategies

```java
@Id
@GeneratedValue(strategy = GenerationType.IDENTITY)
private Long id;
```

Who invents the primary key value? Options:

- **IDENTITY** — the database's auto-increment column does it (MySQL
  `AUTO_INCREMENT`, what all three entities here use). Simple; the id is known only
  *after* the INSERT.
- **SEQUENCE** — a database sequence object hands out numbers (the classic Oracle
  way — `CREATE SEQUENCE`). Hibernate can grab ids *before* inserting, which lets it
  batch inserts. Preferred on databases that have real sequences.
- **AUTO** — "Hibernate, you pick based on the database". Convenient, but you should
  know what it picked.

**Interview:** IDENTITY vs SEQUENCE — IDENTITY forces an immediate INSERT to learn the
id (kills JDBC batching); SEQUENCE lets Hibernate pre-fetch ids and batch. On Oracle,
use SEQUENCE.

### `@Enumerated`: STRING vs ORDINAL

`Member.tier` is the enum `domain/Tier.java`, stored with
`@Enumerated(EnumType.STRING)` so the column holds the text `'GOLD'`.

The alternative, `ORDINAL`, stores the enum's *position* (SILVER=0, GOLD=1…). Now
imagine someone adds `BRONZE` at the top of the enum next year: every stored number
silently means a different tier. No error, just wrong data. That's why the rule is
absolute.

**Interview:** always `EnumType.STRING`, never `ORDINAL` — ordinal breaks silently
when the enum is reordered or a value is inserted.

### `@Version`: optimistic locking

`Reward.java` has a field you never touch:

```java
@Version
private Long version;
```

Hibernate now guards every UPDATE:

```sql
UPDATE rewards SET stock=?, version=version+1 WHERE id=? AND version=?
```

Two users race for the last Yoga Mat. Both read version 7. The first UPDATE matches
and bumps to 8. The second UPDATE's `WHERE ... version=7` matches **zero rows** —
Hibernate throws `OptimisticLockException` instead of overselling. No lock was ever
held, so reads stay fast.

The pessimistic alternative is `SELECT ... FOR UPDATE`: lock the row up front, make
everyone else wait. Safe but serializes access.

**Interview:** optimistic = detect conflicts at write time via a version column, no
locks held, retry on failure; pessimistic = prevent conflicts by locking on read.
Default to optimistic; go pessimistic only for genuinely high-contention rows.

### `equals()`/`hashCode()` on entities — the classic trap

Notice the entities in `domain/` override **neither**. That's deliberate, and
interviewers love asking why entities are tricky here:

- IDE-generated `equals`/`hashCode` over *all fields* breaks as soon as Hibernate's
  dirty checking is in play (the object's "identity" changes when a field does).
- Using the `@Id` looks right — but the id is `null` until the INSERT happens, so a
  new entity changes its hashCode after `save()`. Put one in a `HashSet` before
  saving and you may never find it again.

Safe options, in order of popularity: don't override at all (Java's default
object-identity semantics — enough inside one persistence context, which guarantees
one object per row anyway); or use a business key that never changes (e.g.
`Member.email`); or the id-based pattern that returns a **constant hashCode**. The
one-line interview answer: *"entity equality is subtle because the id arrives late
and fields mutate — I default to not overriding, and rely on the persistence
context's identity guarantee."*

## 4. Relationships and LAZY vs EAGER

`Redemption.java` is where objects meet foreign keys:

```java
@ManyToOne(fetch = FetchType.LAZY, optional = false)
@JoinColumn(name = "member_id")
private Member member;
```

In the table this is just a `member_id BIGINT` FK column. In Java it's the actual
`Member` object — Hibernate does the join for you. The question is *when*:

- **LAZY** — loading a Redemption does **not** load the member. Hibernate puts a
  lightweight proxy in the field and runs the SELECT only when you first call
  `getMember()`. Pay only for what you use.
- **EAGER** — every Redemption load always joins/loads member and reward too, whether
  the caller needs them or not.

We chose LAZY (the recommended default for all `@ManyToOne` — note JPA's *spec*
default for `@ManyToOne` is EAGER, which is widely considered a mistake). LAZY has one
catch: the proxy can only load while the Hibernate session is open. Touch it after the
transaction ends and you get the infamous `LazyInitializationException`. That's why
`RedemptionController.all()` is annotated `@Transactional(readOnly = true)` — it keeps
the session open while `RedemptionDto.from()` touches the lazy fields.

**Interview:** make everything LAZY, then fetch eagerly *per query* where needed
(join fetch / entity graphs). Blanket EAGER can't be undone per query; LAZY can.

## 5. The N+1 problem — live demo on your machine

The most-asked JPA performance question, and this repo ships it running:

1. `GET /api/redemptions` calls `redemptionRepository.findAll()` — one SELECT for the
   redemptions. Then the DTO mapper loops calling `getMember()` / `getReward()`, and
   each lazy proxy fires its own SELECT. With N redemptions: **1 + N + N queries**.
2. `GET /api/redemptions?fast=true` calls `findAllWithDetails()` in
   `repository/RedemptionRepository.java`, whose JPQL says `join fetch r.member join
   fetch r.reward` — everything arrives in **one** SELECT with JOINs.

Same JSON out. Wildly different database cost.

**Try it yourself:**

```bash
./mvnw spring-boot:run
```

Redeem two or three times first (the `POST /api/redemptions` requests in
`requests.http`) so there are rows to load. Then click the two GETs under "The N+1
lesson" in `requests.http` and **count the `select` statements in the console** for
each. The slow path prints a small pile; the fast path prints exactly one. Nothing in
a book beats seeing that.

**Interview:** N+1 = one query for a list plus one lazy query per row. Detect it by
logging SQL; fix it with `join fetch` in JPQL, `@EntityGraph`, or a DTO projection.

## 6. The persistence context — why the service never calls save()

Read `service/RedemptionService.java` closely. It changes member points and reward
stock — `member.spendPoints(...)`, `reward.decrementStock()` — and then **never calls
`memberRepository.save()` or `rewardRepository.save()`**. Yet the UPDATEs happen. How?

Inside a transaction, Hibernate keeps a **persistence context**: a memory area holding
every entity loaded in this transaction. Three consequences:

1. **First-level cache.** `findById(1)` twice in one transaction = one SELECT; the
   second call returns the cached object. Also guarantees identity: the same row is
   always the same Java object within a transaction. (The interview follow-up:
   *"and the second-level cache?"* — an **optional**, cross-transaction,
   application-wide cache you must switch on and back with a provider like
   Ehcache/Caffeine, marking entities `@Cacheable`. Powerful for read-mostly
   reference data — the rewards catalog would qualify — but it introduces staleness
   and invalidation problems, so most teams reach for it late, if ever. First-level:
   always on, per-transaction. Second-level: opt-in, shared, dangerous when misused.)
2. **Dirty checking.** When an entity is loaded, Hibernate snapshots it. At commit
   (technically at "flush") it compares current state to the snapshot, and every
   *managed* entity that changed gets an UPDATE — automatically. That's why plain
   Java setter calls are enough. `save()` on an already-managed entity is redundant.
3. **Write-behind.** SQL isn't sent the instant you change something; Hibernate queues
   changes and flushes them at commit (or before a query that needs them), often in a
   smarter order.

The one `save()` in `redeem()` is for the **new** `Redemption` — a brand-new object
Hibernate has never seen must be handed over explicitly.

**Try it yourself:** POST a redemption from `requests.http` and read the console.
You'll see the SELECTs for member and reward, an INSERT for the redemption, and *two
UPDATEs nobody wrote code for* — dirty checking at work.

### Entity lifecycle states

Every entity object is in one of these states — the vocabulary behind everything above:

- **Transient** — `new Redemption(...)` before save: just a Java object, Hibernate
  doesn't know it, no row exists.
- **Managed** — inside the persistence context (after `save()` or any `find…`).
  Watched by dirty checking; changes flow to the DB at commit.
- **Detached** — the transaction ended; the object still exists in Java but Hibernate
  stopped watching. Changes go nowhere unless you re-attach (`save()` merges it back).
- **Removed** — marked for deletion; the DELETE runs at flush.

**Interview:** "Why did my entity change not hit the database?" — the entity was
detached (modified outside a transaction). "Why did an UPDATE run I never asked for?"
— it was managed, and dirty checking flushed the change.

## 7. `@Transactional` — proxies, rollbacks, and the trap

`RedemptionService.redeem()` deducts points, decrements stock, and inserts a row.
Those three must be all-or-nothing — that's a **transaction**, and `@Transactional`
gives you one per method call.

### How it actually works: proxies

Spring does not modify your class. At startup it wraps the bean in a **proxy** — an
object that *looks like* `RedemptionService` but intercepts calls:

```
caller → [proxy: open transaction] → your redeem() → [proxy: commit or roll back]
```

This mechanism (AOP) explains every quirk:

- **Self-invocation trap.** If a method calls `this.otherTransactionalMethod()`, the
  call goes directly to your object, *bypassing the proxy* — no transaction starts.
  Only calls arriving *from outside the bean* pass through the proxy.
- Same reason `@Transactional` on a `private` method does nothing: the proxy can't
  intercept it.

**Interview:** "Why doesn't `@Transactional` work on a private method or a
this-call?" — Spring transactions are proxy-based; internal calls never reach the
proxy. Fix: move the method to another bean, or restructure.

### Rollback rules

Default: rollback on **unchecked** exceptions (`RuntimeException`, `Error`); **commit
anyway** on checked exceptions. Surprising but true — it's historical. Our
`BusinessRuleException` and `NotFoundException` (in `service/`) extend
`RuntimeException` precisely so business failures roll back. You can override with
`@Transactional(rollbackFor = SomeCheckedException.class)`.

**Try it yourself:** run the "business rule violation" request in `requests.http`
(member 3, 800 points, tries the 8000-point Smart Watch). You get a 422. Then
`GET /api/members/3` — still 800 points. Between the SELECT and the exception the
member object *had* been debited in memory... but the transaction rolled back, so
dirty checking's pending UPDATE was discarded. Nothing reached the database.

### readOnly

`@Transactional(readOnly = true)` (see `RedemptionController.all()`) tells Hibernate
"no writes coming": it skips dirty-checking snapshots (faster, less memory) and hints
the JDBC driver/database. Use it on every query-only service method as a habit.

### Propagation and isolation — the two classic follow-up questions

**Propagation** answers: *what happens when one `@Transactional` method calls
another?* Set via `@Transactional(propagation = ...)`:

| value | behavior | when you'd want it |
|---|---|---|
| `REQUIRED` (default) | join the caller's transaction if one exists, else start one | almost always — one business action = one transaction. `redeem()` relies on this |
| `REQUIRES_NEW` | **suspend** the caller's transaction, run in a fresh one that commits/rolls back independently | audit logs or notifications that must survive even when the main action rolls back |
| `SUPPORTS` | join if present, run without one otherwise | rarely; flexible read methods |
| `MANDATORY` | fail unless the caller already has a transaction | guard methods that must never run standalone |
| `NEVER` / `NOT_SUPPORTED` | fail if / suspend any transaction | code that must not run transactionally |

The one to *really* know is `REQUIRES_NEW` — and remember it's still proxy-based, so
a `this.`-call to a `REQUIRES_NEW` method does **nothing** (same self-invocation trap
as above). A concrete scenario for interviews: "write an audit row even when the
redemption fails" → put the audit insert in another bean with `REQUIRES_NEW`.

**Isolation** answers: *what may concurrent transactions see of each other?* From
loosest to strictest: `READ_UNCOMMITTED` (dirty reads possible) → `READ_COMMITTED`
(each read sees only committed data; Oracle's and PostgreSQL's default) →
`REPEATABLE_READ` (re-reading a row gives the same answer; **MySQL InnoDB's
default**) → `SERIALIZABLE` (as if transactions ran one at a time; slowest). Spring's
`Isolation.DEFAULT` means "whatever the database defaults to" — this repo never
overrides it, which is the normal choice. Interview framing: name the anomalies
(dirty read, non-repeatable read, phantom read), say which level kills which, and
note that this repo's stock race is handled by **optimistic locking** (`@Version`)
rather than by cranking isolation up — cheaper under low contention.

## 8. Repositories — three ways to query

`repository/MemberRepository.java` is an interface with no implementation in the
project. Spring Data JPA generates the implementation at startup. Extending
`JpaRepository<Member, Long>` gives ~20 CRUD methods free; the file demonstrates all
three ways to add your own:

1. **Derived queries** — Spring parses the *method name*:
   `findByEmail`, `findByTierOrderByPointsDesc`. Zero query code; great until the
   name gets absurd.
2. **JPQL** — `@Query("select m from Member m where m.points >= :minPoints ...")`.
   Looks like SQL but `Member` and `points` are the **class and field**, not the
   table and column. Hibernate translates to the active database's SQL — portable.
3. **Native SQL** — `@Query(value = "select count(*) from members ...", nativeQuery
   = true)`. Real SQL against real tables. Full power, zero portability. Last resort.

**Try it yourself:** hit `GET /api/members?tier=GOLD` and watch the console — you'll
see the SQL that the method name `findByTierOrderByPointsDesc` turned into.

**Interview:** JPQL queries entities (portable, returns managed entities); native SQL
queries tables (vendor-specific). Prefer derived/JPQL; use native only for
vendor-specific features.

### Pagination and sorting — the fourth thing repositories give you

Real endpoints never return unbounded lists ("all rewards" could be 100k rows).
Spring Data ships the whole solution:

```java
Page<Reward> page = rewardRepository.findAll(pageable);   // free with JpaRepository
```

- **`Pageable`** is the request: page number, page size, sort. In a controller, just
  declare it as a parameter and Spring builds it from `?page=1&size=3&sort=pointsCost,desc`
  (see `RewardController.paged()` — note `@PageableDefault` for when the caller sends
  nothing).
- **`Page<T>`** is the response: one slice of rows **plus** `totalElements`,
  `totalPages`, and the current page — everything a UI pager needs. Getting the total
  costs Hibernate a second `count(*)` query; if you don't need totals, return
  `Slice<T>` instead (only knows "is there a next page", no count query).
- Derived queries paginate too: `Page<Reward> findByCategory(String c, Pageable p)`.
- Sort properties are **entity field names** (`pointsCost`), not column names — you're
  still in JPA-land.

**Try it yourself:** click the pagination requests in `requests.http` and watch the
console: `limit ?` (H2/MySQL) on the data query, then the extra `count(*)`. Flip
between page 0 and 1 — same query, different offset.

**Interview:** "How do you paginate?" — repository takes `Pageable`, returns
`Page`/`Slice`. Follow-up they like: deep OFFSET pagination gets slower with depth
(the DB still walks the skipped rows); the fix for infinite-scroll scale is **keyset
pagination** (`WHERE id > :lastSeen ORDER BY id LIMIT n`).

## 9. Schema management — who creates the tables?

Nobody in this repo wrote `CREATE TABLE`. Hibernate did, controlled by
`spring.jpa.hibernate.ddl-auto`:

| value | meaning | when |
|---|---|---|
| `create-drop` | drop + create at start, drop at exit | learning, tests — our default (`application.yml`) |
| `create` | drop + create at start, keep at exit | rarely useful |
| `update` | add missing tables/columns, never drop | demos with persistent data — our `application-mysql.yml` uses this so your MySQL data survives restarts. Never trust it in prod: it only *adds*, never renames/removes, and can't fix mistakes |
| `validate` | change nothing; fail startup if entities and schema disagree | **production** |
| `none` | do nothing | production, if you don't even want validation |

So how does production get its tables? **Migration tools: Flyway or Liquibase.** You
write versioned SQL scripts (`V1__create_members.sql`, `V2__add_tier.sql`…); the tool
runs the not-yet-applied ones at startup and records them in a history table. Schema
changes become reviewed, ordered, repeatable code — with `ddl-auto: validate` as the
safety net confirming entities still match. Adding Flyway to this lab is a good
exercise.

**Interview:** "ddl-auto in production?" — the expected answer is `validate` (or
`none`) plus Flyway/Liquibase migrations. Saying `update` in prod is a red flag.

## 10. Interview Q&A

Quick-fire, in this repo's terms:

1. **JPA vs Hibernate vs Spring Data JPA?** Spec / implementation / a Spring layer on
   top that generates repositories from interfaces like `MemberRepository`.

2. **What is the N+1 problem and how do you fix it?** One query for a list, then one
   lazy query per row (1+2N in our `GET /api/redemptions`). Fix: `join fetch`
   (`RedemptionRepository.findAllWithDetails()`), `@EntityGraph`, or a DTO projection.

3. **LAZY vs EAGER — which and why?** LAZY everywhere; fetch eagerly per-query where
   needed. EAGER is a global decision you can't undo per call.

4. **What is `LazyInitializationException`?** Touching a lazy proxy after the session
   closed. Fix by fetching within the transaction (join fetch) or mapping to DTOs
   inside it — not by the `open-in-view` band-aid.

5. **What is dirty checking?** Hibernate snapshots managed entities and auto-writes
   UPDATEs for changes at flush — why `RedemptionService` never calls `save()` on
   member or reward.

6. **Entity lifecycle states?** Transient (new, unknown), managed (in the persistence
   context, watched), detached (context closed, unwatched), removed (queued DELETE).

7. **How does `@Transactional` work?** Spring wraps the bean in a proxy that begins,
   commits, or rolls back around the method. Hence: no effect on private methods or
   self-invocation.

8. **Default rollback rules?** Rollback on unchecked exceptions only; checked
   exceptions commit unless `rollbackFor` says otherwise.

9. **Optimistic vs pessimistic locking?** `@Version` column check at UPDATE time
   (no locks, exception on conflict — `Reward.java`) vs `SELECT FOR UPDATE` (blocks
   others). Default optimistic.

10. **`EnumType.STRING` vs `ORDINAL`?** STRING always — ORDINAL stores position and
    corrupts silently when the enum changes.

11. **IDENTITY vs SEQUENCE id generation?** IDENTITY = DB auto-increment, id known
    only after INSERT, prevents insert batching. SEQUENCE = pre-fetched ids, batchable,
    the Oracle-native way.

12. **`ddl-auto` in production?** `validate` (or `none`) + Flyway/Liquibase. `create*`
    destroys data; `update` accumulates and never cleans up.

13. **First-level vs second-level cache?** First-level = the persistence context:
    always on, per-transaction, gives identity + dirty checking. Second-level =
    optional shared cache across transactions (Ehcache/Caffeine + `@Cacheable`
    entities); great for read-mostly data, risky because of staleness/invalidation.

14. **Propagation: what does `REQUIRES_NEW` do?** Suspends the current transaction
    and runs in an independent one — its commit survives the outer rollback. Classic
    use: audit logging. And it only works through the proxy — never on a `this.` call.

15. **Which isolation level do you use?** The database default (`READ_COMMITTED` on
    Oracle/Postgres, `REPEATABLE_READ` on MySQL) unless a proven anomaly demands more —
    and prefer optimistic locking (`@Version`, see `Reward.java`) over raising
    isolation for write conflicts.

16. **How do you paginate, and what's wrong with page 10,000?** `Pageable` in,
    `Page`/`Slice` out (`RewardController.paged()`). Deep pages are slow because
    OFFSET scans the skipped rows — keyset/seek pagination is the scalable fix.

17. **Why not override `equals`/`hashCode` on entities with all fields?** Ids arrive
    late (null until INSERT) and fields mutate, so hash-based collections break.
    Default: rely on persistence-context identity; if needed, use an immutable
    business key.

---

Next: `docs/MYSQL_AND_ORACLE.md` — run this same code against a real MySQL and see
what Hibernate actually created.
