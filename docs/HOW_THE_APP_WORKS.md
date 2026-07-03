# How the App Works: One Request, End to End

This doc follows a single real request — `POST /api/redemptions` with
`{"memberId":1,"rewardId":5}` — through every layer of the app, from the TCP socket to
the SQL to the JSON response. Read it with the app running and the console visible;
every step below is observable in the logs.

Best experienced live:

```bash
./mvnw spring-boot:run
```

then open `requests.http` in IntelliJ and click ▶ on the "Redeem! Member 1 buys reward
5" request while watching the console.

---

## 0. Before any request: what startup did

When `SpringApplication.run()` executed
(`src/main/java/com/learninglab/rewards/RewardsServiceApplication.java`), five things
happened, in order. You can find each in the startup log:

1. **Component scan.** Spring scanned `com.learninglab.rewards.*` for annotations and
   registered the beans: 4 controllers (`web/`), 1 service (`service/`), the seeder
   (`config/`), and — because `app.kafka.enabled` defaults to `false` in
   `application.yml` — the `LoggingEventPublisher` from `events/` (its Kafka twin was
   skipped by `@ConditionalOnProperty`).
2. **Auto-configuration.** No `spring.datasource.url` is configured, but the H2 driver
   is on the classpath (`pom.xml`) → Boot created an in-memory H2 database and a
   HikariCP connection pool.
3. **Hibernate built the schema.** `ddl-auto: create-drop` → Hibernate read the
   `@Entity` classes in `domain/` and ran `create table members ...`,
   `create table rewards ...`, `create table redemptions ...` (visible in the log).
   Spring Data also generated implementations for the three repository *interfaces*.
4. **Tomcat started** on port 8888 — the embedded web server inside the jar.
5. **DataSeeder ran.** `config/DataSeeder.java` implements `CommandLineRunner`, so
   Spring called it after startup. The DB was empty, so it inserted 4 members and 6
   rewards — you saw the INSERT statements and then
   `🌱 Seeded 4 members and 6 rewards`.

So at rest, the app holds: member 1 = Ashish Sharma (GOLD, **5000 points**), and
reward 5 = Yoga Mat (Fitness, **900 points**, stock 20). Those two are about to meet.

## 1. The happy path: POST /api/redemptions

```
you (requests.http)
   │  POST /api/redemptions  {"memberId":1,"rewardId":5}
   ▼
┌──────────────────────────────────────────────────────────────────────┐
│ Embedded TOMCAT (:8888)          accepts the socket, parses HTTP     │
└──────────────────────────────────────────────────────────────────────┘
   ▼
┌──────────────────────────────────────────────────────────────────────┐
│ DispatcherServlet (Spring MVC)   "who handles POST /api/redemptions?"│
│   → JSON body → RedeemRequest    (Jackson)                           │
│   → @Valid                      (bean validation)                    │
└──────────────────────────────────────────────────────────────────────┘
   ▼
┌──────────────────────────────────────────────────────────────────────┐
│ WEB LAYER        web/RedemptionController.java                       │
│   redeem(request) — one line, no logic                               │
└──────────────────────────────────────────────────────────────────────┘
   ▼
┌──────────────────────────────────────────────────────────────────────┐
│ SERVICE LAYER    service/RedemptionService.java                      │
│   @Transactional ──────────────── BEGIN TRANSACTION                  │
│   load member, load reward                                           │
│   business rules: in stock? enough points?                           │
│   member.spendPoints(900)  reward.decrementStock()                   │
│   save(new Redemption(...))                                          │
│   publish event ──────────────▶ events/LoggingEventPublisher (or     │
│   COMMIT ✔ (dirty checking       Kafka, if enabled)                  │
│            writes the UPDATEs)                                       │
└──────────────────────────────────────────────────────────────────────┘
   ▼                                        ▼
┌───────────────────────────────┐  ┌────────────────────────────────┐
│ REPOSITORIES + HIBERNATE      │  │ DATABASE (H2 in-memory)        │
│ repository/*.java (interfaces;│  │ members / rewards / redemptions│
│ Spring Data wrote the bodies) │  │                                │
└───────────────────────────────┘  └────────────────────────────────┘
   ▼
back up: Redemption → RedemptionDto → Jackson → JSON → 201 Created
```

Now the same trip in slow motion.

### Step 1 — Tomcat accepts the connection

The embedded Tomcat (pulled in by `spring-boot-starter-webmvc`, started at boot)
accepts the TCP connection on 8888 and parses the raw HTTP: method `POST`, path
`/api/redemptions`, header `Content-Type: application/json`, and the body bytes. It
hands all of it to one special servlet Spring registered: the **DispatcherServlet**.

### Step 2 — DispatcherServlet routes the request

The DispatcherServlet is Spring MVC's front door — every request goes through it (think
of it as the Angular Router of the backend). At startup it indexed all
`@RequestMapping`/`@PostMapping` annotations. It looks up
"POST /api/redemptions" and finds exactly one match:
`RedemptionController.redeem()` in `web/RedemptionController.java`
(`@RequestMapping("/api/redemptions")` on the class + `@PostMapping` on the method).

### Step 3 — JSON becomes a Java object, then gets validated

Before calling the method, Spring prepares its parameters:

- `@RequestBody RedeemRequest request` → **Jackson** (the JSON library, auto-configured)
  parses the body into the record `web/dto/RedeemRequest.java`:
  `new RedeemRequest(1L, 5L)`.
- `@Valid` → bean validation runs the annotations declared on that record: both fields
  are `@NotNull`. They are present, so validation passes. (If not — see the failure
  section.)

Only now does the controller method body run.

### Step 4 — the controller does almost nothing (on purpose)

```java
@PostMapping
@ResponseStatus(HttpStatus.CREATED)
public RedemptionDto redeem(@Valid @RequestBody RedeemRequest request) {
    return RedemptionDto.from(
            redemptionService.redeem(request.memberId(), request.rewardId()));
}
```

One line: delegate to the service, map the result to a DTO. No if-statements about
points or stock — controllers speak HTTP, not business. That's the layering rule
(see `docs/SPRING_BOOT_BASICS.md`, section 6).

### Step 5 — @Transactional: a database transaction begins

The call enters `service/RedemptionService.java#redeem()`. The method is annotated
`@Transactional`, and here Spring does something sneaky and important: the
`redemptionService` the controller holds is not the raw object — it's a Spring
**proxy** wrapping it. The proxy:

1. gets a DB connection from the pool,
2. starts a transaction (`autocommit off`),
3. calls the real method,
4. **commits** if it returns normally, **rolls back** if it throws.

Everything in steps 6–8 happens inside this one transaction: all of it will become
permanent together, or none of it will.

Interview: because it's a proxy, `@Transactional` on a private method or on a
`this.someMethod()` self-call silently does nothing — the call never passes through
the proxy.

### Step 6 — load the entities (the first SQL)

```java
Member member = memberRepository.findById(memberId)
        .orElseThrow(() -> new NotFoundException("Member", memberId));
Reward reward = rewardRepository.findById(rewardId)
        .orElseThrow(() -> new NotFoundException("Reward", rewardId));
```

`findById` comes free from `JpaRepository` (see
`repository/MemberRepository.java` — an interface with no implementation anywhere;
Spring Data generated it at startup). Because `show-sql: true` is set in
`application.yml`, you see the exact SQL in the console:

```sql
select m1_0.id, m1_0.email, m1_0.joined_on, m1_0.name, m1_0.points, m1_0.tier
from members m1_0 where m1_0.id=?
```

```sql
select r1_0.id, r1_0.category, r1_0.name, r1_0.points_cost, r1_0.stock, r1_0.version
from rewards r1_0 where r1_0.id=?
```

Both entities are now **managed** — Hibernate keeps them in its session (the
"persistence context") and watches them. Remember that; it pays off in step 8.

### Step 7 — business rules, in plain Java

```java
if (!reward.inStock()) throw new BusinessRuleException(...);
if (!member.spendPoints(reward.getPointsCost())) throw new BusinessRuleException(...);
reward.decrementStock();
```

The Yoga Mat has stock 20 → in stock. Ashish has 5000 points, the mat costs 900 →
`spendPoints(900)` succeeds, his points field becomes 4100. Stock drops to 19.

Note the rules live as methods **on the entities** (`domain/Member.java#spendPoints`,
`domain/Reward.java#decrementStock`) — the data protects itself; the service just
orchestrates. And notice what did NOT happen: no SQL yet. We just mutated two Java
objects in memory.

### Step 8 — save the redemption + dirty checking (the clever part)

```java
Redemption redemption = redemptionRepository.save(
        new Redemption(member, reward, reward.getPointsCost()));
```

The `Redemption` entity (`domain/Redemption.java`) is the "receipt": who, what, how
many points — with the cost **copied** at redemption time so history never changes if
prices do. `save()` triggers the INSERT (immediately, because the id is
database-generated and Hibernate needs it back):

```sql
insert into redemptions (created_at, member_id, points_spent, reward_id, status, id)
values (?, ?, ?, ?, ?, default)
```

Then the method returns, and the transaction proxy **commits**. At commit, Hibernate's
**dirty checking** kicks in: it compares every managed entity against the snapshot it
took when loading. Member's points changed, reward's stock changed — so Hibernate
writes the UPDATEs *we never asked for*:

```sql
update members set email=?, joined_on=?, name=?, points=?, tier=? where id=?
update rewards set category=?, name=?, points_cost=?, stock=?, version=?
       where id=? and version=?
```

We never called `memberRepository.save(member)`. Changing a managed entity inside a
transaction is enough. That's the single most surprising Hibernate behavior for
newcomers — watch it happen in your console.

Also note the reward UPDATE's `where ... and version=?` — that's the `@Version` field
(optimistic locking, explained in `domain/Reward.java`): if another request bought the
last mat concurrently, this UPDATE would match 0 rows and fail instead of overselling.

### Step 9 — the event goes out

Still inside `redeem()` (just before returning), the service tells the world:

```java
eventPublisher.publish(new RedemptionEvent(...));
```

`EventPublisher` (`events/EventPublisher.java`) is an interface with two
implementations, and Spring injected exactly one at startup:

- **Default profile** (`app.kafka.enabled=false`): `events/LoggingEventPublisher.java`.
  Your console shows:
  `📣 (Kafka disabled — logging instead) Redemption event: RedemptionEvent[...]`.
- **mysql/docker profile** (`app.kafka.enabled=true`): `events/KafkaEventPublisher.java`
  sends the event as JSON to the Kafka topic `rewards.redemptions`, keyed by memberId
  (same member → same partition → ordered). The send is asynchronous — the HTTP request
  doesn't wait for Kafka. In-process, `events/RedemptionEventListener.java` consumes it
  and updates the live stats behind `GET /api/stats`.

The service knows only the interface — it cannot tell which one ran. (See
`docs/SPRING_BOOT_BASICS.md` on `@ConditionalOnProperty`.)

### Step 10 — entity → DTO → JSON → 201

Back in the controller, `RedemptionDto.from(redemption)`
(`web/dto/RedemptionDto.java`) flattens the object graph — the entity holds whole
`Member`/`Reward` objects, the API exposes just their names. We never return entities
directly (lazy-loading landmines, leaky contract — the DTO files explain).

Spring MVC sees a `@RestController` returned an object → Jackson serializes it →
`@ResponseStatus(HttpStatus.CREATED)` sets the code. The wire gets:

```
HTTP/1.1 201 Created
Content-Type: application/json

{
  "id": 1,
  "memberName": "Ashish Sharma",
  "rewardName": "Yoga Mat",
  "pointsSpent": 900,
  "status": "COMPLETED",
  "createdAt": "2026-07-04T..."
}
```

**Try it yourself, the full loop:** click the redemption request in `requests.http`,
then `GET http://localhost:8888/api/members/1` — points now 4100 — and
`GET http://localhost:8888/api/members/1/redemptions` — history has one entry. Or open
the H2 console (http://localhost:8888/h2-console, JDBC URL `jdbc:h2:mem:testdb`, user
`sa`) and `SELECT * FROM redemptions;` yourself.

## 2. What happens when it fails

The interesting design: **no layer between the exception and the response contains a
try/catch.** Services throw meaningful exceptions;
`web/GlobalExceptionHandler.java` (`@RestControllerAdvice` = "watches every
controller") converts each type into an RFC 7807 `ProblemDetail` JSON response. Three
distinct failures, three distinct status codes — all clickable in `requests.http`:

### 404 — the thing doesn't exist

`GET /api/members/999`. The controller's `orElseThrow` raises
`service/NotFoundException.java`; the handler maps it:

```json
{ "status": 404, "detail": "Member 999 not found", ... }
```

### 422 — valid request, business says no (and the rollback proof)

`POST /api/redemptions {"memberId":3,"rewardId":2}` — Rahul (800 points) wants the
Smart Watch (8000 points). Everything parses and validates fine; the rule in
`RedemptionService` throws `service/BusinessRuleException.java` → 422 Unprocessable
Entity with the helpful message
`"Rahul Verma has 800 points but Smart Watch costs 8000"`.

Here's the part worth savoring: **the exception crossed the `@Transactional` boundary,
so the proxy rolled the transaction back.** Nothing Hibernate did in that session is
committed. `GET /api/members/3` → still exactly 800 points. Try it — this is
`@Transactional` earning its keep. (The integration test
`src/test/java/com/learninglab/rewards/RedemptionFlowTest.java` asserts precisely
this.)

### 400 — malformed input

`POST /api/members` with `{"name":"","email":"not-an-email"}`. Jackson parses fine,
but `@Valid` fails against `web/dto/CreateMemberRequest.java` (`@NotBlank`, `@Email`).
Spring throws `MethodArgumentNotValidException` **before the controller body runs**;
the handler returns 400 with a per-field map:

```json
{ "status": 400, "detail": "Validation failed",
  "errors": { "name": "name must not be blank",
              "email": "must be a valid email address" } }
```

Cheat-sheet: **400** = you spoke garbage, **404** = it doesn't exist, **422** = I
understood you, and no. Interview: knowing 400 vs 422 (validation vs business rule) is
a real code-review discussion.

## 3. Map of the repository

```
springboot-learning-lab/
├── pom.xml                  Maven build file — dependencies, plugins.
│                            Heavily commented; docs/MAVEN_BUILD.md is the guide.
├── mvnw / mvnw.cmd / .mvn/  Maven wrapper — pins the Maven version; use ./mvnw always
├── requests.http            Clickable API collection (IntelliJ ▶) — THE way to poke
│                            the app while reading code
├── Dockerfile               Two-stage image build: mvnw package inside Docker,
│                            then a slim JRE image with just the fat jar
├── docker-compose.yml       MySQL + Kafka (+ optionally the app) on one machine;
│                            heavily commented, including the Kafka listener trap
├── k8s/                     Kubernetes manifests, numbered in apply order:
│   ├── 00-namespace.yaml      the "rewards-lab" namespace
│   ├── 01-config.yaml         ConfigMap/Secret → env vars (config beats rebuilds)
│   ├── 02-mysql.yaml          MySQL Deployment + Service + storage
│   ├── 03-kafka.yaml          Kafka broker
│   └── 04-app.yaml            OUR app: 2 replicas, actuator probes, LoadBalancer
├── target/                  Build output (generated; ./mvnw clean deletes it)
│
└── src/
    ├── main/
    │   ├── java/com/learninglab/rewards/
    │   │   ├── RewardsServiceApplication.java   entry point — START READING HERE
    │   │   ├── domain/       JPA entities = the tables (Member, Reward,
    │   │   │                 Redemption, Tier). Business behavior lives here too
    │   │   ├── repository/   Spring Data interfaces — no implementations, the
    │   │   │                 framework writes them; home of the N+1 lesson
    │   │   ├── service/      Business logic + @Transactional
    │   │   │                 (RedemptionService) and the two domain exceptions
    │   │   ├── web/          REST controllers + GlobalExceptionHandler
    │   │   │   └── dto/      Request/response JSON shapes, validation annotations
    │   │   ├── events/       The Kafka seam: EventPublisher interface, its two
    │   │   │                 conditional implementations, the event record, the
    │   │   │                 consumer (RedemptionEventListener → /api/stats), and
    │   │   │                 the typed app.kafka.* config (AppKafkaProperties)
    │   │   └── config/       DataSeeder (demo data at startup) + WebConfig (CORS)
    │   └── resources/
    │       ├── application.yml         defaults: H2, show-sql, Kafka off
    │       ├── application-mysql.yml   profile: real MySQL + Kafka, app on host
    │       └── application-docker.yml  profile: same, hostnames for compose
    └── test/java/com/learninglab/rewards/
        ├── RedemptionFlowTest.java          integration test of the whole flow
        │                                    (including the rollback)
        ├── repository/MemberRepositoryTest.java   @DataJpaTest slice
        └── RewardsServiceApplicationTests.java    "does the context even start"
```

Where to go next: `docs/SPRING_BOOT_BASICS.md` for the concepts this trace used, or
`docs/MAVEN_BUILD.md` for how the artifact gets built at all.
