# Glossary — every confusing word in this repo, in plain language

Every term you'll meet in this codebase and its docs, explained in 1–3 sentences,
grouped by area. Use it as a lookup, not a read-through: when a doc or code comment
uses a word that makes you frown, find it here. Where a term lives in a specific file,
the file is named so you can see it in action.

---

## Build & tooling

**Maven** — the build tool: downloads libraries, compiles, tests, and packages the app
into one jar. You describe *what* you need in `pom.xml`; Maven figures out *how*.
(npm for Java, roughly.)

**pom.xml** — Maven's build file at the repo root ("Project Object Model"). Lists the
project's identity, dependencies, and build plugins. The file itself is heavily
commented — read it.

**GAV** — groupId : artifactId : version, the coordinates that uniquely identify any
Maven artifact in the world. Ours: `com.learninglab:rewards-service:0.0.1-SNAPSHOT`.
`-SNAPSHOT` means "work in progress, not a release".

**Artifact** — anything Maven builds or downloads, usually a `.jar` file. Identified
by its GAV.

**Dependency** — a library your project needs, declared in `pom.xml`. Maven downloads
it (and its dependencies) automatically.

**Transitive dependency** — a dependency of your dependency. You declare
`spring-boot-starter-data-jpa`; Hibernate, HikariCP, and dozens more arrive
transitively. `./mvnw dependency:tree` shows the whole family tree.

**Scope** — *when* a dependency is on the classpath. `compile` (default) = always;
`runtime` = not needed to compile, only to run (our H2 and MySQL drivers); `test` =
tests only.

**Lifecycle / phase** — Maven builds run through fixed phases in order: `compile` →
`test` → `package` → `install`. Asking for a phase runs everything before it too;
`./mvnw package` compiles and tests first.

**Plugin** — a tool that adds work to the build. Our only explicit one is
`spring-boot-maven-plugin` (bottom of `pom.xml`), which gives us `spring-boot:run`
and fat-jar packaging.

**Fat jar (executable jar)** — one `.jar` containing your code *plus every dependency
plus the web server*. `java -jar target/rewards-service-0.0.1-SNAPSHOT.jar` runs the
whole app anywhere Java exists — this is what the `Dockerfile` ships.

**Wrapper / mvnw** — the `./mvnw` script downloads the correct Maven version on first
use, so nobody has to install Maven or fight version drift. Always use `./mvnw`, not
`mvn`.

**~/.m2** — Maven's local cache directory in your home folder. Every downloaded
library lands in `~/.m2/repository` once and is reused by all your projects (Java's
`node_modules`, but shared and global).

## Spring words

**Container / application context** — the Spring runtime that creates and holds all
your objects (beans) and wires them together. When people say "Spring", this is
usually the thing they mean.

**Bean** — any object Spring creates and manages inside the container. Our
`RedemptionService`, the repositories, and the controllers are all beans.

**Dependency injection (DI)** — instead of `new RedemptionService(...)`, Spring
builds objects and hands each one the dependencies its constructor asks for. See
`RedemptionService`'s constructor: four dependencies arrive, nobody news anything.

**Component scan** — at startup Spring scans the packages under
`RewardsServiceApplication` for annotations like `@Service`, `@Component`,
`@RestController`, and turns each annotated class into a bean.

**Auto-configuration** — Spring Boot's "sensible defaults based on what's on the
classpath" magic. H2 driver present + no datasource configured → it builds an
in-memory database, unasked. That's why `application.yml` configures no datasource.

**Starter** — a curated dependency bundle for one capability.
`spring-boot-starter-data-jpa` pulls in Spring Data, Hibernate, and a connection pool
in one line — see the dependency list in `pom.xml`.

**Profile** — a named configuration variant switchable at startup.
`application-mysql.yml` is only loaded with the `mysql` profile
(`./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql`); its values override
`application.yml`.

**Property / relaxed binding** — a config value like `spring.jpa.show-sql`. "Relaxed
binding" means `spring.jpa.show-sql`, `SPRING_JPA_SHOW_SQL` (env var), and
`spring.jpa.showSql` all reach the same setting — which is how Docker/Kubernetes
override YAML without touching the jar.

**Actuator** — free operational endpoints from a starter.
`GET /actuator/health` says whether the app is up; Docker healthchecks and Kubernetes
probes call it (first request in `requests.http`).

**Embedded server** — the web server (Tomcat) is a *library inside the jar*, not
something you install and deploy into. The app IS the server; that's why
`./mvnw spring-boot:run` is all it takes.

**Proxy** — a wrapper object Spring puts around a bean to add behavior on each call.
`@Transactional` works by proxy: it opens a transaction before your method and
commits/rolls back after — which is why self-invocation bypasses it (see
`docs/JPA_HIBERNATE.md`).

**AOP** — Aspect-Oriented Programming: the general technique of adding cross-cutting
behavior (transactions, security, logging) around methods via proxies instead of
copy-pasting it into every method.

**@ConfigurationProperties** — binds a whole config prefix (`app.kafka.*`) onto one
typed object instead of injecting values one by one with `@Value`. See
`events/AppKafkaProperties.java` — a record, so the config is immutable.

**Bean lifecycle** — the ordered hooks in a bean's life: constructor → dependency
injection → `@PostConstruct` (init work; everything is wired now) → serving →
`@PreDestroy` (cleanup at shutdown). For app-level startup work there's
`CommandLineRunner` (how `config/DataSeeder.java` runs).

**Virtual threads** — Java 21 threads that are cheap to create and don't occupy an
OS thread while blocked, so plain blocking code scales like async code. One line
enables them for the web server: `spring.threads.virtual.enabled: true` (commented,
with notes, in `application.yml`).

**SLF4J / Logger** — Java's standard logging front door. Every class that logs does
`LoggerFactory.getLogger(TheClass.class)` and calls `log.info("… {}", value)` — the
`{}` placeholders avoid building strings that might never print. Five classes here
log this way (grep for `LoggerFactory`); never use `System.out.println` in real code
(no levels, no timestamps, can't be silenced).

**Log level** — each message has a severity: `TRACE` < `DEBUG` < `INFO` < `WARN` <
`ERROR`, and config decides the cutoff per package (`logging.level.…` in
`application.yml`). That's how you make YOUR code chatty and libraries quiet — or
temporarily crank one package to `TRACE` while debugging (try the commented Hibernate
bind-params line in `application.yml`) without touching code.

**Lombok** — a popular library that generates getters/constructors/builders at
compile time via annotations (`@Getter`, `@Builder`…). You'll meet it in most real
codebases — but NOT here, deliberately: this repo hand-writes that code (and uses
records for DTOs) so you see exactly what exists. Once that's boring to you, Lombok
is just a shortcut for it.

## Persistence words

**ORM** — Object-Relational Mapper: a library that maps Java classes to database
tables so you work with objects and it writes the SQL. The subject of
`docs/JPA_HIBERNATE.md`.

**JPA** — Jakarta Persistence API, the *standard* (annotations + interfaces) for ORMs
in Java. Our entities import `jakarta.persistence.*` — the standard, not Hibernate
directly.

**Hibernate** — the most popular *implementation* of JPA; the engine that actually
generates and executes SQL. It arrives via the JPA starter.

**Entity** — a class mapped to a table; one instance = one row. Ours:
`domain/Member.java`, `Reward.java`, `Redemption.java`.

**Persistence context** — Hibernate's per-transaction memory of every entity it has
loaded (also called the first-level cache). Enables dirty checking and guarantees the
same row = the same Java object within a transaction.

**Dirty checking** — Hibernate compares managed entities against a snapshot at commit
and auto-writes UPDATEs for anything that changed. Why `RedemptionService.redeem()`
never calls `save()` on member or reward.

**Lazy / eager (fetching)** — whether a related entity loads immediately with its
owner (eager) or only when first accessed (lazy). `Redemption`'s member/reward are
lazy; see `FetchType.LAZY` in `domain/Redemption.java`.

**N+1** — the classic ORM performance bug: one query loads a list, then one extra
query fires per row for a lazy relation. Demo it live: `GET /api/redemptions` (N+1)
vs `GET /api/redemptions?fast=true` (one query).

**Transaction** — a group of database operations that succeed or fail as one unit.
`@Transactional` on `RedemptionService.redeem()` makes deduct-points +
decrement-stock + insert-redemption atomic.

**ACID** — the four transaction guarantees: Atomic (all or nothing), Consistent
(rules hold), Isolated (concurrent transactions don't see each other's half-work),
Durable (committed = survives a crash).

**Rollback** — undoing a transaction's changes as if it never ran. Spring rolls back
automatically when an unchecked exception escapes a `@Transactional` method.

**Optimistic locking** — detect concurrent-update conflicts with a `@Version` column
check at UPDATE time; no locks held, an exception on conflict. See
`domain/Reward.java`.

**Pessimistic locking** — prevent conflicts by locking rows on read
(`SELECT ... FOR UPDATE`) so others wait. Safer under heavy contention, slower
everywhere else.

**JPQL** — JPA's query language: looks like SQL but names *entities and fields*
(`select m from Member m where m.points >= :minPoints`), so it's portable across
databases. Examples in `repository/MemberRepository.java`.

**Native query** — real vendor SQL passed through untranslated
(`@Query(nativeQuery = true)`). Full power, no portability; the last resort of the
three query styles in `MemberRepository`.

**Connection pool / HikariCP** — opening a DB connection is slow, so a pool keeps a
handful open and lends them out per request. HikariCP is the pool Spring Boot uses by
default (you'll see its name in the startup log).

**DDL** — Data Definition Language: the `CREATE TABLE` / `ALTER TABLE` side of SQL,
as opposed to querying data. `spring.jpa.hibernate.ddl-auto` controls whether
Hibernate runs DDL for you.

**Dialect** — Hibernate's per-vendor SQL translation module (MySQL's `LIMIT` vs
Oracle's `FETCH FIRST`, etc.). It's what lets the same code run on H2, MySQL, or
Oracle.

**H2** — a small database written in Java that runs *inside* the app with data in
memory. Zero install, vanishes on restart; our no-profile default. Browse it at
`http://localhost:8888/h2-console`.

**Migration / Flyway** — versioned SQL scripts (`V1__...sql`, `V2__...sql`) that a
tool like Flyway or Liquibase applies in order and records. The production-grade
replacement for `ddl-auto` schema generation.

**Propagation** — what a `@Transactional` method does about an already-running
transaction: join it (`REQUIRED`, the default) or suspend it and run independently
(`REQUIRES_NEW` — commits even if the caller rolls back; think audit logs).

**Isolation level** — how much concurrent transactions may see of each other's work,
from `READ_UNCOMMITTED` to `SERIALIZABLE`. Spring's default defers to the database
(MySQL: `REPEATABLE_READ`). The anomalies and levels: `docs/JPA_HIBERNATE.md` §7.

**Second-level cache** — Hibernate's optional shared cache across transactions (the
always-on per-transaction one is the "first-level cache", a.k.a. the persistence
context). Opt-in, needs a provider (Ehcache/Caffeine), great for read-mostly data,
a source of staleness bugs when misused.

**Pageable / Page** — Spring Data's pagination pair: `Pageable` carries the request
(page, size, sort — built automatically from `?page=&size=&sort=`), `Page<T>`
carries one slice of results plus the totals a UI pager needs. See
`RewardController.paged()` and the pagination requests in `requests.http`.

## Web / API words

**REST** — a style of HTTP API: URLs name *things* (`/api/members/1`), HTTP verbs say
what to do with them (GET read, POST create), responses use status codes honestly.

**Endpoint** — one callable URL + verb combination, e.g. `POST /api/redemptions`.
`requests.http` is a clickable list of every endpoint in this app.

**Controller** — the class that receives HTTP requests and returns responses; the
`@RestController` classes in `web/`. Thin by design — business logic belongs in the
service layer.

**DTO** — Data Transfer Object: a plain class shaped for the API, separate from the
entity. `web/dto/RedemptionDto.java` decides what JSON callers see, so the entity can
change without breaking the API (and lazy fields don't leak into serialization).

**JSON** — the text format of API request/response bodies:
`{"memberId": 1, "rewardId": 5}`.

**Jackson** — the library Spring uses to convert Java objects ↔ JSON automatically.
You never call it directly; returning a DTO from a controller is enough.

**Serialization** — turning an object into bytes/text for the wire (object → JSON);
deserialization is the reverse. Same word appears in Kafka land for the same idea.

**Status codes** — the response's machine-readable verdict. This app uses: 200 OK,
201 created (redeem success), 400 malformed/invalid input, 404 doesn't exist, 422
valid request but business said no (out of stock, insufficient points), 500 our bug.
See `web/GlobalExceptionHandler.java`.

**Validation** — declarative input checking with annotations (`@NotBlank`, `@Email`)
on request DTOs, triggered by `@Valid` in the controller. Bad input becomes a 400
with per-field errors before any business code runs.

**ProblemDetail** — the standard JSON error shape (RFC 7807):
`{"status": 404, "detail": "Member 999 not found"}`. Built into Spring; produced by
our `GlobalExceptionHandler`.

**Path variable** — a value inside the URL path: the `1` in `/api/members/1`
(`@PathVariable`).

**Query param** — a value after the `?`: `?tier=GOLD`, `?fast=true`
(`@RequestParam`). For filtering/options rather than identity.

**Request body** — the JSON payload of a POST/PUT, mapped to a DTO with
`@RequestBody`.

**CORS** — Cross-Origin Resource Sharing: the *browser* blocks JavaScript from one
origin (scheme+host+port) reading responses from another origin unless the backend's
response allows it (`Access-Control-Allow-Origin` header). Configured for this API
in `config/WebConfig.java` so the React lab's dev server may call it. curl/Postman
are unaffected — it's browser-enforced.

**Preflight request** — the automatic `OPTIONS` request a browser sends before a
"non-simple" cross-origin call (e.g. a JSON POST), asking which methods/headers are
allowed. Spring answers it from your CORS rules; you never write an OPTIONS handler.

**Idempotent** — safe to repeat: doing it N times leaves the same end state as doing
it once. GET, PUT, DELETE are idempotent by contract; POST is not (each send is a new
event). Why it matters: networks retry — retrying a PUT is harmless, retrying a POST
can double-charge. Prove it live: the "POST vs PUT write practice" in `requests.http`.

## Kafka words

**Broker** — a Kafka server; it stores messages and serves producers and consumers.
Our compose file runs a single broker (the `kafka` service).

**Topic** — a named stream of messages, like a durable, append-only log. Ours:
`rewards.redemptions` (set in `application.yml` under `app.kafka.topic`).

**Partition** — a topic is split into partitions, the unit of parallelism and
ordering. Order is guaranteed *within* one partition only.

**Offset** — a message's position number within its partition. Consumers remember
"I've read up to offset X" to resume after restarts.

**Producer** — anything that writes messages to a topic. `KafkaEventPublisher` in
`events/` produces a message per redemption.

**Consumer** — anything that reads from a topic. `RedemptionEventListener` consumes
redemption events and feeds `GET /api/stats`.

**Consumer group** — consumers that share a `group-id` split a topic's partitions
between them; each message goes to one member of the group. Ours:
`rewards-analytics` (in `application-mysql.yml`).

**Key** — an optional label on each message; all messages with the same key land in
the same partition, preserving their order (e.g. key by memberId to keep one member's
events ordered).

**Serializer** — converts objects to bytes for the wire (and back, deserializer).
We use `StringSerializer` for keys and `JacksonJsonSerializer` for the
`RedemptionEvent` value — see the `kafka:` block in `application-mysql.yml` (and its
comment on why NOT the older plain `JsonSerializer`).

**KRaft** — modern Kafka's built-in consensus mode that removed the ZooKeeper
dependency. Our compose broker runs KRaft (`KAFKA_PROCESS_ROLES: broker,controller`).

**At-least-once** — the usual delivery promise: no message is lost, but a message may
occasionally arrive twice, so consumers should handle duplicates.

## Container words

**Image** — a frozen, layered snapshot of a filesystem + start command; the template.
`mysql:8.4` is an image; our `Dockerfile` builds one for the app.

**Container** — a running instance of an image, isolated from your machine. Start
ten containers from one image like ten objects from one class.

**Dockerfile** — the recipe for building an image, step by step (ours: take a Java
base image, copy in the fat jar, run it).

**Layer** — each Dockerfile step produces a cached layer; unchanged layers are reused
on rebuild. Why our Dockerfile copies `pom.xml` before source code — dependencies
re-download only when the pom changes.

**Registry** — a server that stores and serves images (Docker Hub is the default);
`docker pull mysql:8.4` fetches from one.

**Compose** — `docker-compose.yml`: one file that defines several containers plus a
private network where they reach each other *by service name* (the app connects to
`mysql:3306`, not localhost). `docker compose up -d` starts the lot.

**Volume** — Docker-managed disk that outlives containers. Our named volume
`mysql-data` is why MySQL data survives `docker compose down` (and dies with
`down -v`).

**Healthcheck** — a repeated command that decides if a container is genuinely ready,
not just started. The app's `depends_on: condition: service_healthy` waits for
MySQL's ping healthcheck — see `docker-compose.yml`.

**Port mapping** — `"3306:3306"` (host:container) pokes a hole so your machine
reaches a container's network. Without it, the port exists only inside Docker's
network.

## Kubernetes words

(The `k8s/` directory is where these live — `00-namespace.yaml` through `04-app.yaml`.)

**Cluster** — a set of machines that Kubernetes manages as one big computer you
submit workloads to.

**Node** — one machine in the cluster (VM or physical). Pods get scheduled onto
nodes.

**Pod** — the smallest deployable unit: one or more containers that share a network
identity and live/die together. Usually one main container per pod.

**Deployment** — a declaration: "keep N replicas of this pod spec running". Kubernetes
creates, replaces, and heals pods to match it. Our app's is in `k8s/04-app.yaml`.

**Replica** — one copy of a pod under a deployment. Set `replicas: 3` and Kubernetes
keeps three identical pods alive.

**Service** — a stable name + virtual IP in front of a set of pods, load-balancing
across them. Pods are mortal; the service name (`mysql`, `rewards-app`) is what other
pods actually connect to.

**ConfigMap** — configuration key/values stored in the cluster and injected into pods
as env vars or files — how `SPRING_PROFILES_ACTIVE` and friends reach the app without
rebuilding the image (`k8s/01-config.yaml`).

**Secret** — like a ConfigMap but for sensitive values (passwords, keys); stored and
handled separately so they can be locked down.

**Namespace** — a named compartment inside a cluster to group and isolate resources
(ours is created by `k8s/00-namespace.yaml`).

**Probe** — Kubernetes' healthchecks on a pod. Liveness ("restart it if this fails")
and readiness ("send it traffic only when this passes") — both typically point at
`/actuator/health` in a Spring Boot app.

**PVC** — PersistentVolumeClaim: a pod's request for durable storage that survives
pod restarts. Kubernetes' answer to Docker's named volume; MySQL's data uses one
(`k8s/02-mysql.yaml`).

**kubectl** — the Kubernetes CLI: `kubectl apply -f k8s/` submits the manifests,
`kubectl get pods` shows what's running, `kubectl logs` reads output.

**Manifest** — a YAML file describing the *desired state* of one or more resources.
You apply manifests; Kubernetes works to make reality match them.

**Rollout** — the gradual replacement of old pods with new ones when a deployment
changes (new image version), done a few at a time so the service never fully goes
down. `kubectl rollout status deployment/rewards-app` watches it.
