# File Map — Every File, Why It Exists, and What Breaks Without It

Every file in this repo, in plain language: **what it is → why it exists → what would
break if it vanished**. Use it two ways: read a directory's section before diving into
its files, or look up any file that makes you wonder "why is this here?"

The repo has a shape worth seeing first — a request flows **top to bottom**, and each
layer only knows about the one below it:

```
requests.http ──HTTP──▶ web/ (controllers + DTOs)      "translate HTTP ↔ Java"
                           │
                           ▼
                        service/                        "the business rules"
                           │                    ──────▶ events/  "tell the world"
                           ▼
                        repository/                     "talk to the database"
                           │
                           ▼
                        domain/ (entities)              "the data itself"
```

Everything else (pom.xml, resources, Dockerfile, compose, k8s/) exists to **build,
configure, package, or run** that arrow.

---

## Root — build & run files

| File | What / why it exists | Without it… |
|---|---|---|
| `pom.xml` | Maven's build file: declares the 13 dependencies this app needs (8 for the app — Spring starters, H2, MySQL driver — plus 5 test-only) and inherits every version number from the Spring Boot parent. Heavily commented — it's a lesson in itself. | Nothing compiles; `./mvnw` has no idea what this project is. |
| `mvnw` + `.mvn/wrapper/` | The **Maven wrapper**: a tiny script that downloads the right Maven (3.9.x) on first use. Why: so nobody ever installs Maven or fights version drift — clone and run. | You'd need Maven installed locally, at the correct version, on every machine. |
| `requests.http` | A clickable tour of every endpoint (IntelliJ: green ▶ arrows). Why: "hit the API and watch the console" is this repo's core learning loop, and this file makes each hit one click. | You'd hand-craft curl commands; the guided tour and its teaching comments disappear. |
| `Dockerfile` | The recipe that turns the app into a container **image** (multi-stage: JDK+Maven builds the jar, a slim JRE ships it, non-root user). Why: Level 2b and Level 3 need the app as an image. | `docker compose up --build` and all of Kubernetes (which runs `rewards-service:local`) are impossible. |
| `docker-compose.yml` | One file that starts MySQL 8.4 + Kafka 3.9 (and optionally the app) on a private network with healthchecks. Why: real infrastructure with **zero installs** — Level 2 in two words (`compose up`). | Level 2 would mean manually installing/configuring MySQL and Kafka on your Mac. |
| `README.md` | The front door: the three levels, first commands, what's inside. | New readers wouldn't know the app runs with just Java. |
| `CLAUDE.md` | Context notes for AI-assisted sessions in this repo (conventions, constraints like port 8888). | Future sessions would re-discover the repo's rules the hard way. |

## `src/main/java/com/learninglab/rewards/` — the application

### The root package

| File | What / why it exists | Without it… |
|---|---|---|
| `RewardsServiceApplication.java` | The entry point: a normal `main()` plus `@SpringBootApplication` (component scan + auto-configuration) and `@ConfigurationPropertiesScan` (finds typed config like `AppKafkaProperties`). Its 📖 comment is the recommended reading order for the whole repo. | There is no app. This class IS "the program". |

### `domain/` — the entities (what the data IS)

These four files define the business's nouns. Each `@Entity` class becomes a database
table (Hibernate generates the `CREATE TABLE` from the fields), and each instance is
one row. They also hold the tiny behaviors that belong to the data itself.

| File | What / why it exists | Without it… |
|---|---|---|
| `Member.java` | A loyalty member: id, name, unique email, tier, points, join date → the `members` table. Owns its own micro-rules: `spendPoints()` refuses to go negative, `earnPoints()` refuses ≤ 0 — the entity protects its own consistency instead of trusting every caller. | No members table, no one to redeem anything. |
| `Reward.java` | A catalog item: name, category, pointsCost, stock → the `rewards` table. Carries the repo's **optimistic locking** demo: the `@Version` field makes concurrent stock updates safe (watch it tick up in OBSERVE_AND_LEARN Test 6). | No catalog; and the concurrency lesson (exercise 6) goes with it. |
| `Redemption.java` | The event of a member claiming a reward → the `redemptions` table. Its two `@ManyToOne(fetch = LAZY)` links to member/reward are where the repo's **lazy-loading and N+1** lessons live; `pointsSpent` copies the cost at redemption time (prices change; history must not). | Nothing connects members to rewards — the whole "main event" of the app. |
| `Tier.java` | A 3-value enum (SILVER/GOLD/PLATINUM), stored as a string (`@Enumerated(STRING)` — the safe choice; ORDINAL corrupts silently when the enum changes). | Members lose their loyalty level; the enum-mapping lesson disappears. |

### `repository/` — the queries (HOW to fetch/store)

Three **interfaces with no implementation anywhere** — Spring Data generates the code
at startup. Each exists to demonstrate a different querying technique on top of the
~20 CRUD methods that `extends JpaRepository` gives free.

| File | What / why it exists | Without it… |
|---|---|---|
| `MemberRepository.java` | The teaching sampler: all **three query styles** side by side — derived names (`findByEmail`), JPQL (`findBigSpenders`), and native SQL (`countMembersInTier`). | Controllers/service can't reach member rows; the query-styles lesson vanishes. |
| `RewardRepository.java` | Deliberately boring: two derived queries, nothing else — because *most real repositories look exactly like this*. | No catalog lookups (including pagination's `findAll(Pageable)`, inherited). |
| `RedemptionRepository.java` | Holds the repo's performance star: `findAllWithDetails()` with `join fetch` — the **N+1 fix** you can measure (`?fast=true`). | The N+1 demo loses its "after" picture; histories unqueryable. |

### `service/` — the business rules (WHAT is allowed)

| File | What / why it exists | Without it… |
|---|---|---|
| `RedemptionService.java` | THE most important class: `redeem()` checks the rules in order (member exists → reward exists → in stock → can afford), then changes points/stock/history **inside one `@Transactional` method** — all-or-nothing — and publishes an event. Notice what it *doesn't* do: no HTTP, no JSON, no SQL, no Kafka classes. Pure rules. | Redemptions would need their rules scattered into controllers — untestable, unreusable, and non-transactional. |
| `BusinessRuleException.java` | "Your request was valid but the business says no" (out of stock, can't afford). A `RuntimeException` **on purpose**: unchecked exceptions trigger transaction rollback. Mapped to HTTP 422. | Rule violations couldn't be told apart from crashes (500s) — and wouldn't roll back cleanly. |
| `NotFoundException.java` | "The thing you named doesn't exist" (member 999). Same design; mapped to 404. | Missing-row errors would surface as ugly 500s. |

### `web/` — the HTTP layer (translate HTTP ↔ Java)

Controllers are thin **on purpose**: URLs, verbs, status codes, and delegation. If you
find an if-statement about points in a controller, it's in the wrong file.

| File | What / why it exists | Without it… |
|---|---|---|
| `MemberController.java` | `/api/members`: list (with `?tier=` filter), one-by-id, per-member history, create (validated, 201), PUT profile update, and POST …/{id}/points (earn) — the last two form the idempotency teaching pair. The file's 📖 comment is the annotation vocabulary (`@PathVariable` vs `@RequestParam` vs `@RequestBody`) for all controllers. | No way to see, create, or update members over HTTP. |
| `RewardController.java` | `/api/rewards`: catalog, filter, one-by-id — plus `/paged`, the **pagination** demo (`Pageable` in, `PagedModel` out). | No catalog API, no pagination lesson. |
| `RedemptionController.java` | `/api/redemptions`: the POST that triggers `RedemptionService.redeem()`, and the GET with the deliberate **N+1 slow path** vs `?fast=true`. | The main event has no front door. |
| `StatsController.java` | `/api/stats`: numbers built **only from consumed Kafka events**. When Kafka is off it says so with a hint — via `ObjectProvider` ("inject this bean IF it exists"), the trick that lets the controller survive the listener bean's absence in Level 1. | Nothing proves the Kafka consumer actually consumed. |
| `GlobalExceptionHandler.java` | ONE class that turns every exception into tidy RFC-7807 ProblemDetail JSON: `NotFoundException`→404, `BusinessRuleException`→422, validation→400 with per-field errors. Why central: error format is decided once, not per controller. | Every error becomes a stack-trace 500; every controller would need try/catch. |

### `web/dto/` — the API's public shapes

Seven Java records that define **what JSON callers see** — deliberately separate from
entities so the database schema is not your public contract (add a DB column, the API
doesn't change; and lazy entity fields never leak into serialization).

| File | What / why it exists |
|---|---|
| `MemberDto.java`, `RewardDto.java`, `RedemptionDto.java` | Response shapes, each with a `from(entity)` mapper. `RewardDto` omits the `version` field (internal bookkeeping); `RedemptionDto` flattens the object graph to `memberName`/`rewardName` (JSON-friendly, no lazy surprises). |
| `CreateMemberRequest.java`, `RedeemRequest.java`, `UpdateMemberRequest.java`, `EarnPointsRequest.java` | Request shapes carrying the **validation rules** (`@NotBlank`, `@Email`, `@NotNull`, `@Min` with human messages) that `@Valid` enforces before any business code runs. The update/earn pair also carries the PUT-vs-POST design notes in their 📖 comments. |

Without this package: entities serialize directly — lazy-loading crashes, leaked
internals, and a DB schema you can never change without breaking clients.

### `events/` — the Kafka corner (and its off-switch)

This package is one design pattern made of six files: *the service depends on an
interface; which implementation exists is a config decision.* It's why Level 1 needs
no Kafka.

| File | What / why it exists | Without it… |
|---|---|---|
| `EventPublisher.java` | The interface — one method, `publish(event)`. The service knows ONLY this. | The service would import Kafka classes directly — welded to infrastructure. |
| `LoggingEventPublisher.java` | The stand-in: exists when `app.kafka.enabled=false` (the default; `matchIfMissing = true`), just logs 📣. | Level 1 (`./mvnw spring-boot:run` with nothing installed) would crash trying to reach Kafka. |
| `KafkaEventPublisher.java` | The real thing: exists when the flag is true; sends via `KafkaTemplate`, keyed by memberId (same key → same partition → per-member ordering), asynchronously, logging 📤 with partition/offset. | Level 2's events never reach the broker. |
| `RedemptionEvent.java` | The message itself — a record with just facts (ids, names, points, timestamp), serialized to JSON on the wire. | Publishers/consumer have no shared contract. |
| `RedemptionEventListener.java` | The consumer: `@KafkaListener` (group `rewards-analytics`) logging 📥 and counting into thread-safe fields that `/api/stats` snapshots. Lives in-process for simplicity — in real systems this would be another service entirely. | Messages published, nobody listening; `/api/stats` forever empty. |
| `AppKafkaProperties.java` | The `app.kafka.*` settings as one typed record (`@ConfigurationProperties`) — the grown-up alternative to `@Value`, and the file to read for that interview contrast. | The topic name would go back to string-typed `@Value` injections. |

### `config/` — startup & cross-cutting setup

| File | What / why it exists | Without it… |
|---|---|---|
| `DataSeeder.java` | A `CommandLineRunner` (runs once, after the app is fully up) that seeds 4 members and 6 rewards — only when the database is empty. Why: every fresh start has data to poke at; H2 wipes on restart, so this is what makes Level 1 instantly explorable. | Every start is an empty API; each demo begins with manual data entry. |
| `WebConfig.java` | The **CORS** rules: browsers running the React lab (localhost:5173/3000) may call this API. Also demonstrates `WebMvcConfigurer` — the standard way to customize Spring MVC. | Browser frontends get blocked by CORS; curl/Postman would still work (that asymmetry is the lesson — see the file's 📖 comment). |

## `src/main/resources/` — configuration (no code, all behavior)

| File | What / why it exists | Without it… |
|---|---|---|
| `application.yml` | The **defaults**, always loaded: port 8888, no datasource (→ auto-configured in-memory H2), `ddl-auto: create-drop`, `show-sql: true` (the #1 learning feature), H2 console on, Kafka OFF, actuator endpoints, our log levels — plus the commented-out virtual-threads switch. | The app starts on 8080 (occupied here!), no SQL visibility, no H2 console — Level 1 stops being effortless. |
| `application-mysql.yml` | Loaded ON TOP when you run with the `mysql` profile: real MySQL URL, `ddl-auto: update` (data survives restarts), Kafka ON with serializers and consumer group. Only the *differences* live here. | Level 2a (infra in Docker, app on your machine) has no configuration. |
| `application-docker.yml` | Same as mysql, except hostnames: `localhost` → `mysql`/`kafka`, because inside the compose network containers address each other by service name. Diff the two files — that hostname change is the whole Docker networking lesson. | Level 2b (`compose up --build`) — the containerized app couldn't find its neighbors. |

## `src/test/java/` — the safety net

| File | What / why it exists |
|---|---|
| `RewardsServiceApplicationTests.java` | The smoke test: `@SpringBootTest` boots the ENTIRE app; the one empty test proves all wiring/config is sound. Most config mistakes explode at startup — this catches them in `./mvnw test`. |
| `RedemptionFlowTest.java` | Full-stack integration tests of the core flow: a successful redemption (points deducted, stock down, row saved) AND the rollback case (business failure → points and stock untouched). The rollback assertion is the repo's most valuable test. |
| `repository/MemberRepositoryTest.java` | A `@DataJpaTest` **slice** test: boots only the JPA layer (fast) to verify the derived query and the JPQL query return the right rows in the right order. The contrast with `@SpringBootTest` above is itself an interview topic. |

## `k8s/` — Level 3, numbered in apply order

The numbering is dependency order: namespace before things going into it, config
before pods that read it, databases before the app that connects to them.

| File | What / why it exists | Without it… |
|---|---|---|
| `00-namespace.yaml` | Creates the `rewards-lab` compartment. Why: isolation + one-command cleanup (`kubectl delete namespace rewards-lab`). | Resources scatter into `default`; cleanup becomes a scavenger hunt. |
| `01-config.yaml` | ConfigMap (profile, DB URL, Kafka address) + Secret (passwords). Why: config lives in the **cluster**, not the image — same image, any environment; env vars beat application.yml. | The app image would need environment baked in — rebuild per environment, secrets in git. |
| `02-mysql.yaml` | MySQL: Deployment (1 replica) + PVC (1Gi — data survives pod death) + Service (the stable DNS name `mysql`) + readiness probe (`mysqladmin ping`). | The app's pods boot, find no database, and crash-loop. |
| `03-kafka.yaml` | Kafka: single-node KRaft Deployment + Service `kafka`. Simpler listener setup than compose — everything is inside the cluster network, so one listener suffices. | Redemptions publish into the void; `/api/stats` stays empty. |
| `04-app.yaml` | The main act: Deployment with **replicas: 2** (`image: rewards-service:local`, `imagePullPolicy: Never` — use the locally built image, no registry), **readiness + liveness probes** on `/actuator/health`, memory/cpu requests, and a LoadBalancer Service on 8888. Every K8s demo (self-healing, scaling, rollouts) happens on this file's objects. | No app in the cluster — Level 3 is just a database talking to itself. |

## `docs/` — the theory layer

Each doc pairs with the code you just read: [START_HERE.md](START_HERE.md) (the path),
[HOW_THIS_WAS_BUILT.md](HOW_THIS_WAS_BUILT.md) (the from-scratch story),
[OBSERVE_AND_LEARN.md](OBSERVE_AND_LEARN.md) (the manual testing workbook),
[HOW_THE_APP_WORKS.md](HOW_THE_APP_WORKS.md) (one request, end to end),
[SPRING_BOOT_BASICS.md](SPRING_BOOT_BASICS.md), [MAVEN_BUILD.md](MAVEN_BUILD.md),
[JPA_HIBERNATE.md](JPA_HIBERNATE.md), [MYSQL_AND_ORACLE.md](MYSQL_AND_ORACLE.md),
[KAFKA.md](KAFKA.md), [DOCKER.md](DOCKER.md), [KUBERNETES.md](KUBERNETES.md),
[GLOSSARY.md](GLOSSARY.md), [EXERCISES.md](EXERCISES.md), and this file.

---

## The takeaway shape

Notice how few files each concern needs: the business rules are ONE class; errors are
ONE class; the Kafka on/off trick is ONE interface + two implementations; each
environment is ONE small yml. When you build your own project (exercise: REWARDS-142),
steal this shape — every file above earns its place by doing one job you can name in
a sentence. If you can't say why a file exists, it probably shouldn't.
