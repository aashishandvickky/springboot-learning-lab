# How This Project Was Built From Scratch — and How to Watch Each Piece Work

This doc answers two questions the other docs don't:

1. **"If I had to build this myself from an empty folder, what would I do, in what
   order?"** — the exact from-scratch story, stage by stage. Nothing here was magic;
   every stage is a small, repeatable set of steps.
2. **"When I run things, what should I be LOOKING at, and what is each thing on my
   screen teaching me?"** — a 🔍 *See it happen* section per stage that tells you what
   appears (console lines, browser pages, command output) and what lesson each one is.

Read it top to bottom once, then use it as a companion: whenever you reach a stage in
the 4-week plan ([START_HERE.md](START_HERE.md)), come back here and re-do that stage's
🔍 section with your own eyes.

**The one-line summary of every technology in this repo** (each links to its deep-dive):

| Tech | What it is (one line) | Why THIS project uses it |
|---|---|---|
| **Maven** | The build tool: downloads libraries, compiles, tests, packages one runnable jar ([MAVEN_BUILD.md](MAVEN_BUILD.md)) | So `./mvnw spring-boot:run` is the ONLY setup — no manual library installs |
| **Spring Boot** | A framework that wires your classes together (dependency injection) and auto-configures everything it finds on the classpath ([SPRING_BOOT_BASICS.md](SPRING_BOOT_BASICS.md)) | The industry-standard way to build Java REST services; the embedded server means the app is one self-contained jar |
| **JPA** | The Java *standard* (interfaces + annotations) for mapping Java objects ↔ database tables ([JPA_HIBERNATE.md](JPA_HIBERNATE.md)) | Write `member.setPoints(...)` instead of hand-written UPDATE statements |
| **Hibernate** | The most-used *implementation* of JPA — the engine that actually generates and runs the SQL | It's what Spring Boot picks by default; you code against JPA, Hibernate does the work |
| **MySQL** | A real, persistent relational database ([MYSQL_AND_ORACLE.md](MYSQL_AND_ORACLE.md)) | To prove the JPA promise: swap H2 → MySQL with ZERO code changes, and data survives restarts |
| **Kafka** | A durable, replayable event log that decouples the sender of an event from its consumers ([KAFKA.md](KAFKA.md)) | Redemptions publish an event; a consumer builds `/api/stats` — without the service knowing stats exist |
| **Docker** | Packages an app + its whole environment into an image that runs identically anywhere ([DOCKER.md](DOCKER.md)) | Run MySQL and Kafka without installing them; ship the app itself as an image |
| **Kubernetes** | Runs and *manages* containers: keeps N replicas alive, restarts crashes, routes traffic ([KUBERNETES.md](KUBERNETES.md)) | To see self-healing and scaling with your own eyes — the thing Docker alone doesn't do |

---

## Stage 0 — Prerequisites (what was on the machine before anything)

Only one thing is ever *installed* to start: **Java 21**. If you don't have it:
download **Temurin 21** from [adoptium.net](https://adoptium.net) (pick your OS),
run the installer with all defaults, open a new terminal, and check `java -version`
says `openjdk 21`. Done — that's the whole installation story of Level 1.

"But where do I install Spring Boot? Hibernate? Maven?" — you don't, and knowing
*why* for each one is half the setup lesson. Here's how every technology in this
repo arrives on your machine:

| Technology | How it arrives | When |
|---|---|---|
| **Java 21** | the ONE real install (Temurin from adoptium.net) | before anything |
| **Maven** | never installed — the `./mvnw` wrapper script downloads the right version into a cache on first run | first `./mvnw` command |
| **Spring Boot, Hibernate, JPA** | not programs at all — they're **libraries (jar files)** that Maven downloads into `~/.m2` because `pom.xml` asks for them | first `./mvnw` command |
| **MySQL, Kafka** | never installed — they run as Docker **containers** defined in `docker-compose.yml` | Level 2 (Stage 6) |
| **Docker Desktop** | one real install (the app that runs containers) | Level 2 (Stage 6) |
| **Kubernetes + kubectl** | no install — both come **bundled inside Docker Desktop**; K8s is a checkbox in its settings | Level 3 (Stage 7) |

Everything arrives exactly when its level needs it — that ordering is deliberate, so
you learn one tool at a time.

🔍 **See it happen** — verify your own machine the same way this project did:

```bash
java -version     # want: openjdk 21.x — the ONLY hard requirement for Level 1
docker --version  # ok if missing until Level 2
kubectl version --client   # ok if missing until Level 3
```

> Machine-specific note: this lab runs on port **8888** because 8080–8090 are occupied
> here by corporate services. When picking any port, check first:
> `lsof -nP -iTCP:8888 -sTCP:LISTEN` — empty output means the port is free. Lesson:
> "port already in use" is the #1 cause of "the app won't start".

---

## Stage 1 — Maven: the project skeleton (before any code exists)

**What/why recap:** Maven turns a folder into a *project*: you declare what libraries
you need in `pom.xml`, and it downloads them, compiles, tests, and packages. Without
it you'd be downloading `.jar` files by hand and managing 100+ transitive versions
yourself.

**How it was set up from scratch:**

1. Went to **[start.spring.io](https://start.spring.io)** (Spring Initializr — the
   official project generator; IntelliJ has it built in under *New Project → Spring Boot*):
   - Project: **Maven**, Language: **Java 21**, Spring Boot: **4.1.0**
   - Group `com.learninglab`, Artifact `rewards-service`
   - Dependencies ticked: **Spring Web (MVC)**, **Spring Data JPA**, **Validation**,
     **Spring for Apache Kafka**, **Spring Boot Actuator**, **H2 Database**, **MySQL Driver**
2. Clicked *Generate*, unzipped. That's the entire skeleton: [`pom.xml`](../pom.xml),
   the **Maven wrapper** (`mvnw` + `.mvn/`), an empty `src/main/java` tree, and the
   entry-point class.
3. `git init` + first commit — so every later stage is a readable diff.

That's it. The wrapper is why Maven never got installed: `./mvnw` downloads the right
Maven version into a cache on first use.

🔍 **See it happen:**

```bash
./mvnw dependency:tree | head -40
```

- **What appears:** a tree — your 13 declared dependencies at the roots (8 for the
  app, 5 test-only), and dozens of libraries underneath each.
- **What it teaches:** you declared `spring-boot-starter-data-jpa` ONCE; Maven pulled
  in Hibernate, the JPA API, HikariCP (connection pool) and friends *transitively*,
  with versions chosen by the Spring Boot parent pom. This is the answer to "who
  decided which Hibernate version I'm on?" — nobody typed it; see
  [`pom.xml`](../pom.xml)'s `<parent>` comment.
- Also look at `ls ~/.m2/repository/org/springframework` — that's the local cache
  every download lands in (the `node_modules` of the Java world, but shared machine-wide).

---

## Stage 2 — Spring Boot: a running (empty) web server

**What/why recap:** Spring Boot's two superpowers: **dependency injection** (it
constructs your classes and hands each one what it needs — no `new` anywhere) and
**auto-configuration** (it looks at what's on the classpath and configures it: sees the
web starter → starts an embedded Tomcat; sees H2 → creates an in-memory database).
"The server is inside the app" — you run a jar, not a Tomcat install.

**How it was set up from scratch:**

1. The Initializr already generated
   [`RewardsServiceApplication.java`](../src/main/java/com/learninglab/rewards/RewardsServiceApplication.java) —
   a plain `main()` plus `@SpringBootApplication`. It was left almost untouched; the
   teaching comment was added.
2. Created [`application.yml`](../src/main/resources/application.yml) with just
   `server.port: 8888` at first (see Stage 0 note), plus `show-sql: true` — the single
   most valuable learning setting in the repo.
3. Ran it. A web server with zero endpoints — but `/actuator/health` already answers,
   because the Actuator starter auto-configured it.

🔍 **See it happen** — start the app and READ the startup log for once, top to bottom:

```bash
./mvnw spring-boot:run
```

What scrolls by, in order, and what each line means:

| You'll see a line like… | The lesson |
|---|---|
| `Starting RewardsServiceApplication using Java 21` | your plain `main()` just handed control to Spring |
| `Tomcat initialized with port 8888 (http)` | the web server is a *library inside the app* — nothing was installed |
| `HikariPool-1 - Start completed` | a database connection pool exists — you never configured one; auto-config saw H2 on the classpath |
| `create table members (…)` etc. | Hibernate built the schema from your `@Entity` classes (Stage 3) |
| `🌱 Seeded 4 members and 6 rewards` | our own startup code ([`DataSeeder`](../src/main/java/com/learninglab/rewards/config/DataSeeder.java)) ran — Spring calls it because of its annotation, not because anything invokes it |
| `Started RewardsServiceApplication in ~3s` | ready — from here on, every log line is caused by a request YOU make |

Then open http://localhost:8888/actuator/health — `{"status":"UP"}`. Remember this
endpoint: Docker healthchecks (Stage 6) and Kubernetes probes (Stage 7) call this exact
URL to decide if the app is alive. It's the thread connecting all three levels.

---

## Stage 3 — JPA/Hibernate: objects become tables

**What/why recap:** JPA is the standard, Hibernate the engine
(interview one-liner: *"JPA is the interface, Hibernate is the implementation"*). You
annotate a class (`@Entity`) and Hibernate creates the table, generates the SQL, and —
the really clever part — **notices when you changed an object and writes the UPDATE
for you** (dirty checking).

**How it was set up from scratch (the order matters — it's dependency order):**

1. Wrote the entities in [`domain/`](../src/main/java/com/learninglab/rewards/domain):
   first [`Member.java`](../src/main/java/com/learninglab/rewards/domain/Member.java)
   and [`Reward.java`](../src/main/java/com/learninglab/rewards/domain/Reward.java)
   (standalone tables), then
   [`Redemption.java`](../src/main/java/com/learninglab/rewards/domain/Redemption.java)
   (it `@ManyToOne`-references the other two, so it came last), plus the
   [`Tier`](../src/main/java/com/learninglab/rewards/domain/Tier.java) enum.
2. Wrote the repositories in
   [`repository/`](../src/main/java/com/learninglab/rewards/repository) — *interfaces
   only*, no implementation classes anywhere. Spring Data generates the implementation
   at startup from the method names.
3. Configured Hibernate in [`application.yml`](../src/main/resources/application.yml):
   `ddl-auto: create-drop` (rebuild schema each start — learning mode) and
   `show-sql: true`.
4. Wrote [`DataSeeder`](../src/main/java/com/learninglab/rewards/config/DataSeeder.java)
   so there's always demo data to poke at.

🔍 **See it happen** — three experiments, each teaching one big idea:

1. **The mapping is real.** Open the H2 console at http://localhost:8888/h2-console
   (JDBC URL `jdbc:h2:mem:testdb`, user `sa`, empty password). Run
   `SELECT * FROM members;` — every column exists because of a field in `Member.java`.
   Then `SELECT * FROM rewards;` — it has a `version` column no seed data set
   (that's `@Version` in `Reward.java`, optimistic locking). *Java class ↔ table,
   field ↔ column, object ↔ row.*
2. **Dirty checking.** Redeem something (`requests.http` → POST /api/redemptions) and
   watch the console: you'll see an `update members set points=…` statement — but
   [`RedemptionService.redeem()`](../src/main/java/com/learninglab/rewards/service/RedemptionService.java)
   *never calls save() on the member*. Hibernate saw the object change inside the
   transaction and wrote the UPDATE itself. This is the #1 "aha" of JPA.
3. **The N+1 problem, live.** Hit `GET /api/redemptions` and *count the SELECT
   statements* in the console. Now hit `GET /api/redemptions?fast=true` — one query.
   Read [`RedemptionRepository`](../src/main/java/com/learninglab/rewards/repository/RedemptionRepository.java)
   for the `join fetch` fix. You've just seen the most common real-world JPA
   performance bug and its cure.

---

## Stage 4 — The REST API: controllers, validation, transactions

**What/why recap:** this is the "app" part of Spring Boot — HTTP in, JSON out, with a
strict 3-layer shape: **controller** (HTTP concerns only) → **service** (business
rules + transactions) → **repository** (data). Each layer only talks to the next one
down. Why: you can test rules without HTTP, and swap the database without touching rules.

**How it was set up from scratch:**

1. Service first:
   [`RedemptionService`](../src/main/java/com/learninglab/rewards/service/RedemptionService.java)
   with the business rules (enough points? in stock?) inside one `@Transactional`
   method — plus the two exception types (`NotFoundException`, `BusinessRuleException`)
   that the web layer later maps to 404/422.
2. Then the web layer in [`web/`](../src/main/java/com/learninglab/rewards/web):
   controllers, **DTO records** (API shapes kept separate from entities — so the DB
   schema isn't your public contract), `@Valid` on request bodies, and
   [`GlobalExceptionHandler`](../src/main/java/com/learninglab/rewards/web/GlobalExceptionHandler.java)
   turning every exception into a tidy RFC-7807 `ProblemDetail` JSON.
3. Wrote [`requests.http`](../requests.http) alongside — every endpoint got a clickable
   request the moment it existed.
4. Wrote the tests (`src/test/java`): a full-stack redemption flow test (including the
   rollback case) and a repository slice test.

🔍 **See it happen** — the three status codes tell the whole story. Click these in
[`requests.http`](../requests.http) with the console visible:

| Do this | Status you get | What it teaches |
|---|---|---|
| POST a valid redemption | **201** | the happy path: validation → transaction → 2 SELECTs, 1 INSERT, 2 UPDATEs → event. Trace it line-by-line with [HOW_THE_APP_WORKS.md](HOW_THE_APP_WORKS.md) |
| POST member with blank name | **400** | `@Valid` rejected it *before any code of ours ran* — no SQL in the console at all |
| POST a redemption the member can't afford | **422** + `"…rolled back"` detail | the service threw mid-transaction; check the H2 console: points unchanged, no redemption row. **That's `@Transactional` proving itself** — all-or-nothing |
| GET member 999 | **404** | `NotFoundException` → `GlobalExceptionHandler` → ProblemDetail JSON — one place formats ALL errors |

---

## Stage 5 — Kafka: events, with an off-switch

**What/why recap:** when a redemption happens, other things may care (analytics, email,
fraud). Calling them directly couples you to every one of them. Instead the service
publishes a fact — *"member 1 redeemed reward 5"* — to a Kafka **topic**, and any number
of consumers read it at their own pace. Kafka keeps the messages durably, so consumers
can even replay history.

**How it was set up from scratch (the design is the lesson here):**

1. **Interface first**:
   [`EventPublisher`](../src/main/java/com/learninglab/rewards/events/EventPublisher.java) —
   the service depends on this, never on Kafka directly.
2. Two implementations, switched by ONE property (`app.kafka.enabled` via
   `@ConditionalOnProperty`):
   [`LoggingEventPublisher`](../src/main/java/com/learninglab/rewards/events/LoggingEventPublisher.java)
   (default — just logs 📣) and
   [`KafkaEventPublisher`](../src/main/java/com/learninglab/rewards/events/KafkaEventPublisher.java)
   (real sends, 📤). **This is why Level 1 needs no Kafka** — the app degrades
   gracefully. The pattern to steal for interviews: *interface + conditional beans =
   optional infrastructure*.
3. A consumer:
   [`RedemptionEventListener`](../src/main/java/com/learninglab/rewards/events/RedemptionEventListener.java)
   (`@KafkaListener`, 📥) counts events into the numbers `/api/stats` serves.
4. Kafka itself was NOT installed — it's a single-node container in
   [`docker-compose.yml`](../docker-compose.yml) (KRaft mode, no ZooKeeper), and the
   [`mysql` profile](../src/main/resources/application-mysql.yml) holds the connection
   + JSON serializer settings.

🔍 **See it happen** — watch one event make the full round trip:

```bash
docker compose up -d mysql kafka
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

1. POST a redemption, then find these THREE lines in the console — they are the whole
   Kafka story in order:
   - `✅ Ashish redeemed …` — the service finished its transaction
   - `📤 Published to rewards.redemptions partition 0 offset 3: …` — producer confirmed;
     note the **offset**: message #3 in an append-only log. Redeem again → offset 4.
   - `📥 Consumed from Kafka: …` — a *different* part of the app received it,
     asynchronously, without the service knowing it exists
2. GET `/api/stats` — the numbers grew. They're built ONLY from consumed events.
3. Look inside the topic yourself (raw JSON messages, straight from the log):
   ```bash
   docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
     --bootstrap-server localhost:29092 --topic rewards.redemptions --from-beginning
   ```
4. **The retention demo (the "aha"):** restart the app — and notice the consumer does
   NOT re-read old messages (its group committed a bookmark; `earliest` only applies
   to groups with no bookmark yet), so `/api/stats` restarts at zero. But the messages
   themselves are still there: the console consumer in step 3 reads them all again any
   time, because it joins with no group. *Kafka retains; consumers just bookmark.* An
   HTTP call is gone once made — an event can be re-read forever, by anyone new.
5. Compare with Level 1: run without the profile and redeem — you get 📣
   `(Kafka disabled — logging instead)`. Same service code, different bean. Full deep
   dive + the networking gotcha: [KAFKA.md](KAFKA.md).

---

## Stage 6 — Docker: the same system, packaged

**What/why recap:** Docker solves "works on my machine". An **image** is a frozen
filesystem (app + exact Java version + OS libs); a **container** is a running copy of
one. This repo uses Docker two ways: to run infrastructure we don't want to install
(MySQL, Kafka), and to package the app itself so any machine — or Kubernetes — can
run it.

**How it was set up from scratch:**

1. [`docker-compose.yml`](../docker-compose.yml) came first (it's needed for Level 2):
   one service per container — `mysql` (with a **named volume** so data survives, and
   a **healthcheck**), `kafka` (with the two-listeners networking setup — the classic
   Kafka lesson, explained in the file), and optionally the app.
2. Then the [`Dockerfile`](../Dockerfile) — a **multi-stage build**: stage 1 (full JDK
   + Maven) compiles the jar; stage 2 (slim JRE, non-root user) contains ONLY the jar.
   Build tools never ship to production.
3. Then [`application-docker.yml`](../src/main/resources/application-docker.yml) — a
   copy of the mysql profile where `localhost` becomes `mysql`/`kafka`, because inside
   the compose network containers address each other **by service name**.

🔍 **See it happen:**

1. ```bash
   docker compose up -d mysql kafka && docker compose ps
   ```
   Watch `mysql` go `(health: starting)` → `(healthy)` — that's the healthcheck pinging
   until MySQL truly accepts connections. *Lesson: "container started" ≠ "service
   ready"; the `app` service waits for `healthy`, not `started`.*
2. **Persistence, proven:** redeem something (mysql profile), `Ctrl+C` the app,
   start it again → your redemption is still in `GET /api/redemptions`. With H2 it
   wasn't. Then `docker compose exec mysql mysql -urewards -prewards rewards` and
   `SELECT * FROM redemptions;` — same rows, seen from inside the container.
3. **Layer caching, timed:** run `docker build -t rewards-service:local .` twice.
   First build: minutes (dependency download). Second: seconds — every line says
   `CACHED`. Now touch a file in `src/` and build again: compile reruns but the
   download step is STILL cached. That's why the Dockerfile copies `pom.xml` before
   `src/` — cheap-to-volatile ordering.
4. **The whole system in one command:** `docker compose up --build`, then
   http://localhost:8888/api/members. Nothing of this stack is installed on your
   machine — Java runs *inside* the app image. `docker compose down` removes it all
   (add `-v` to also wipe MySQL's data — try that too, and see the seeder re-seed).

---

## Stage 7 — Kubernetes: the system, managed

**What/why recap:** compose *starts* containers; Kubernetes *keeps them running*. You
declare a desired state — "2 replicas of the app, this config, restart it if
`/actuator/health` stops answering" — and K8s continuously reconciles reality toward
it. Crash → replaced. Node dies → rescheduled. That reconciliation loop is the whole
idea.

**How it was set up from scratch:**

1. Enabled Kubernetes in Docker Desktop (Settings → Kubernetes → Enable) — a real
   one-node cluster, no minikube needed.
2. Wrote the manifests in [`k8s/`](../k8s), numbered in dependency order (apply order
   = the order you read them):
   - [`00-namespace.yaml`](../k8s/00-namespace.yaml) — a folder (`rewards-lab`) so
     cleanup is one command
   - [`01-config.yaml`](../k8s/01-config.yaml) — ConfigMap + Secret: config lives in
     the cluster, NOT in the image (same image, any environment)
   - [`02-mysql.yaml`](../k8s/02-mysql.yaml), [`03-kafka.yaml`](../k8s/03-kafka.yaml) —
     the infrastructure, each with a **Service** (a stable DNS name in front of pods)
   - [`04-app.yaml`](../k8s/04-app.yaml) — the app **Deployment**: `replicas: 2`,
     readiness + liveness probes pointing at `/actuator/health`, and the Service that
     load-balances across the replicas
3. Built the image locally (`docker build -t rewards-service:local .`) — Docker
   Desktop's cluster sees local images, so no registry push needed.

🔍 **See it happen** — the demos that make K8s click (full script: [KUBERNETES.md](KUBERNETES.md)):

1. ```bash
   kubectl apply -f k8s/
   kubectl get pods -n rewards-lab -w
   ```
   Watch statuses evolve: `Pending → ContainerCreating → Running`, and READY go
   `0/1 → 1/1` — that `0/1` window is the **readiness probe** holding traffic until
   Spring Boot finishes starting. *Lesson: K8s doesn't guess "ready"; it asks your
   Actuator endpoint.*
2. **THE demo — self-healing.** In one terminal keep
   `kubectl get pods -n rewards-lab -w` running; in another, delete an app pod
   (`kubectl delete pod <one-of-the-app-pods> -n rewards-lab`) while repeatedly
   hitting http://localhost:8888/api/members. The API never stops answering (the
   Service routes to the surviving replica) and a replacement pod appears within
   seconds *without you doing anything*. Nobody restarted it. That's the
   reconciliation loop, live.
3. **Scaling is one number:**
   `kubectl scale deployment rewards-app --replicas=4 -n rewards-lab` → two more pods
   appear. Scale back to 2 → two Terminate. Compare: at Level 2 "scaling" would mean
   editing compose and fighting over ports.
4. **Config without rebuild:** edit a value in `01-config.yaml`, `kubectl apply` it,
   `kubectl rollout restart deployment rewards-app -n rewards-lab` — watch new pods
   start with new config *before* old ones stop (rolling update, zero downtime). The
   image never changed. Same jar since Stage 6.
5. Clean up: `kubectl delete namespace rewards-lab` — everything in the folder, gone.

---

## The build order, and why it's also your learning order

```
Stage 1  Maven skeleton        nothing runs yet
Stage 2  Spring Boot           an empty server runs        ← Level 1 exists
Stage 3  JPA/Hibernate + H2    data, in memory
Stage 4  REST + rules + tests  the actual product
Stage 5  Kafka (off-switch!)   events — still Level 1 safe
Stage 6  Docker + MySQL        real infra, zero installs   ← Level 2 exists
Stage 7  Kubernetes            managed, self-healing       ← Level 3 exists
```

Two principles made this order work — steal both for your own projects:

- **Inside-out:** domain → data → rules → API → integrations → packaging → operations.
  Every stage produced something runnable; no stage required a later one.
- **Optional infrastructure:** each new external dependency (Kafka, MySQL, Docker, K8s)
  arrived with a way to run WITHOUT it (interface + conditional bean, profiles, H2).
  The default level never broke. That's why `./mvnw spring-boot:run` works on a
  freshly-cloned repo today, and always will.

**Your graduation exercise:** rebuild a mini version of this from an actual empty
folder — start.spring.io, one entity, one endpoint, one event. The spec is ticket
REWARDS-142 in [EXERCISES.md](EXERCISES.md); this doc is your reference for "what
order do I do things in". If you can rebuild it, you've learned it.
