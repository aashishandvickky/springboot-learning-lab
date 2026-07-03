# Start Here — Your Guided Path Through This Repo

This is the front door to the learning lab: how to study the code, a 4-week self-paced
plan, and a map of every doc. Read this first, then come back to it whenever you finish
a section and wonder "what next?" You already know Java and Angular — this path assumes
that and skips nothing Spring/Kafka/Docker/K8s-specific.

---

## How to study this repo (the loop)

Don't read this repo like a book. Run it and poke it. The loop that works:

1. **Run the app.** `./mvnw spring-boot:run` — that's it for Level 1, no install.
2. **Hit an endpoint.** Open [`requests.http`](../requests.http) in IntelliJ, click the
   green ▶ next to a request. Watch the app's console *while* you click — the SQL and
   event logs are the lesson.
3. **Read the file that handled it.** Follow the request through the layers:
   controller ([`web/`](../src/main/java/com/learninglab/rewards/web)) → service
   ([`service/`](../src/main/java/com/learninglab/rewards/service)) → repository
   ([`repository/`](../src/main/java/com/learninglab/rewards/repository)) → entity
   ([`domain/`](../src/main/java/com/learninglab/rewards/domain)). Every file opens
   with a "📖 BEGINNER'S MAP" comment — those comments *are* the course.
4. **Read the matching doc** (table below) for the theory behind what you just saw.
5. **Do the exercises** for that topic in [`docs/EXERCISES.md`](EXERCISES.md). Reading
   creates familiarity; changing code creates skill.

Then repeat with the next endpoint. Twenty minutes of this loop beats two hours of
passive reading.

**The three levels** (you'll see these referenced in code comments):

| Level | What runs where | Needs |
|---|---|---|
| **1** | App on your machine, H2 in-memory DB, Kafka off (events just log) | Java only |
| **2** | MySQL + Kafka in Docker; app on your machine (`mysql` profile) or also in Docker (`docker` profile) | Docker Desktop |
| **3** | Everything in Kubernetes, 2 app replicas | Docker Desktop with K8s enabled |

The clever bit that makes Level 1 possible: the `EventPublisher` interface +
`@ConditionalOnProperty` (see [`docs/KAFKA.md`](KAFKA.md)) — the app degrades
gracefully when Kafka isn't there.

---

## The 4-week plan

Self-paced — "week" really means "sitting 3–5". Each week ends with a **checkpoint**:
things you should be able to explain out loud, from memory, as if in an interview. If
you can't, revisit before moving on.

### Week 1 — Run it, and learn the Spring vocabulary

Goal: the app runs, and no annotation in the codebase is mysterious anymore.

- Run Level 1: `./mvnw spring-boot:run`, then click through every request in
  [`requests.http`](../requests.http) top to bottom.
- Read [`docs/SPRING_BOOT_BASICS.md`](SPRING_BOOT_BASICS.md) — beans, dependency
  injection, `@RestController`/`@Service`/`@Component`, profiles, configuration.
- Read [`docs/MAVEN_BUILD.md`](MAVEN_BUILD.md) alongside [`pom.xml`](../pom.xml) —
  starters, the parent pom, `./mvnw`, the fat jar. (Coming from npm: pom.xml ≈
  package.json, `~/.m2` ≈ node_modules.)
- Follow ONE request end to end with [`docs/HOW_THE_APP_WORKS.md`](HOW_THE_APP_WORKS.md):
  `POST /api/redemptions` from `RedemptionController` → `RedemptionService` →
  repositories → the response. That single path touches 80% of the repo's ideas.
- Break something on purpose: POST a member with a blank name, GET member 999. Read
  [`GlobalExceptionHandler.java`](../src/main/java/com/learninglab/rewards/web/GlobalExceptionHandler.java)
  to see where the tidy error JSON comes from.

**Checkpoint — you can explain from memory:**
- What dependency injection is and why `RedemptionService` has no `new` anywhere.
- What a Spring Boot "starter" is and what `@SpringBootApplication` kicks off.
- The controller → service → repository layering and what belongs in each.
- Why the server is *inside* the jar (embedded Tomcat) and what `./mvnw package` produces.

### Week 2 — The database layer (JPA/Hibernate)

Goal: you can read an entity class like a table definition and predict the SQL.

- Read [`docs/JPA_HIBERNATE.md`](JPA_HIBERNATE.md) with
  [`Member.java`](../src/main/java/com/learninglab/rewards/domain/Member.java),
  [`Reward.java`](../src/main/java/com/learninglab/rewards/domain/Reward.java), and
  [`Redemption.java`](../src/main/java/com/learninglab/rewards/domain/Redemption.java)
  open in IntelliJ.
- Open the **H2 console** at http://localhost:8888/h2-console (JDBC URL
  `jdbc:h2:mem:testdb`, user `sa`, empty password). Run `SELECT * FROM members;`.
  Redeem something, re-run the query — watch rows change.
- Do the **N+1 demo**: hit `GET /api/redemptions` then
  `GET /api/redemptions?fast=true` and *count the SQL statements* in the console.
  Then read
  [`RedemptionRepository.java`](../src/main/java/com/learninglab/rewards/repository/RedemptionRepository.java)
  to see the `join fetch` fix.
- Study the three query styles in
  [`MemberRepository.java`](../src/main/java/com/learninglab/rewards/repository/MemberRepository.java):
  derived names, JPQL, native SQL.

**Checkpoint — you can explain from memory:**
- What an ORM does; entity vs table, `@Id`, why JPA needs a no-arg constructor.
- What `@Transactional` guarantees, and why it fails silently on `this.method()` calls.
- The N+1 problem: how it happens, how you detect it, how `join fetch` fixes it.
- Dirty checking — why `redeem()` never calls `save()` on member or reward.

### Week 3 — Level 2: real infrastructure (Docker, MySQL, Kafka)

Goal: comfortable starting/stopping containers, and you've watched a Kafka message
round-trip with your own eyes.

- Read [`docs/DOCKER.md`](DOCKER.md) with the [`Dockerfile`](../Dockerfile) and
  [`docker-compose.yml`](../docker-compose.yml) open — images vs containers,
  multi-stage builds, compose networks.
- Read [`docs/MYSQL_AND_ORACLE.md`](MYSQL_AND_ORACLE.md), then run Level 2a:
  `docker compose up -d mysql kafka` + the `mysql` profile. Verify data now
  **survives restarts** (it didn't with H2 — notice why).
- Read [`docs/KAFKA.md`](KAFKA.md) and do its full hands-on: POST a redemption, watch
  the `📤`/`📥` logs, check `GET /api/stats`, inspect raw messages with the console
  consumer.
- Run Level 2b: `docker compose up --build` — the app itself in a container. Compare
  [`application-mysql.yml`](../src/main/resources/application-mysql.yml) vs
  [`application-docker.yml`](../src/main/resources/application-docker.yml): only the
  hostnames differ, and the "two listeners" section of KAFKA.md explains why.

**Checkpoint — you can explain from memory:**
- Image vs container; what each Dockerfile stage does and why multi-stage exists.
- Why the app says `localhost:3306` in one profile and `mysql:3306` in the other.
- Topic, partition, offset, consumer group — and same-group vs different-group behavior.
- Why this app runs fine with Kafka off (interface + conditional bean).

### Week 4 — Level 3: Kubernetes, then prove it

Goal: you've deployed to K8s, killed a pod without downtime, and can defend it all in
an interview.

- Read [`docs/KUBERNETES.md`](KUBERNETES.md) and do the whole walkthrough: enable K8s
  in Docker Desktop, `docker build`, `kubectl apply -f k8s/`, the pod-kill demo, the
  scaling demo, config change + rollout restart, cleanup.
- Read the [`k8s/`](../k8s) YAML files themselves — the comments map every concept.
- Work through [`docs/EXERCISES.md`](EXERCISES.md): at minimum, everything 🟢, a good
  spread of 🟡, and the graduation project.
- Interview prep: re-read every "Interview:" one-liner across the docs, then answer
  the Q&A sections at the end of KAFKA.md and KUBERNETES.md out loud, without peeking.

**Checkpoint — you can explain from memory:**
- Pod vs Deployment vs Service, and what happens step-by-step when a pod dies.
- Readiness vs liveness probes, and what endpoint this app serves them from.
- How config flows: ConfigMap → env vars → Spring relaxed binding → overrides
  application.yml.
- The full journey of one redemption: HTTP → validation → transaction → SQL → Kafka
  event → consumer → `/api/stats`. (If you can narrate this cold, you understand the
  entire repo.)

---

## Which doc for what

| Doc | Read it when you want to know... |
|---|---|
| [`START_HERE.md`](START_HERE.md) | (this file) the path through everything |
| [`SPRING_BOOT_BASICS.md`](SPRING_BOOT_BASICS.md) | beans, DI, annotations, profiles, configuration — the Spring vocabulary |
| [`MAVEN_BUILD.md`](MAVEN_BUILD.md) | pom.xml, starters, `./mvnw`, how the fat jar gets built |
| [`HOW_THE_APP_WORKS.md`](HOW_THE_APP_WORKS.md) | one HTTP request followed through every layer of this codebase |
| [`JPA_HIBERNATE.md`](JPA_HIBERNATE.md) | entities, repositories, transactions, lazy loading, N+1, schema management |
| [`MYSQL_AND_ORACLE.md`](MYSQL_AND_ORACLE.md) | swapping H2 → MySQL, the JDBC URL anatomy, what Oracle would change |
| [`DOCKER.md`](DOCKER.md) | images, containers, the Dockerfile, compose, container networking |
| [`KAFKA.md`](KAFKA.md) | events, topics, partitions, consumer groups, this repo's producer/consumer |
| [`KUBERNETES.md`](KUBERNETES.md) | pods, deployments, services, probes, the full local cluster walkthrough |
| [`EXERCISES.md`](EXERCISES.md) | hands-on tasks per topic + the graduation project |
| [`GLOSSARY.md`](GLOSSARY.md) | any term you hit anywhere — quick plain-language lookups |

---

## What this repo deliberately does NOT cover

Kept out so the core path stays focused. Each is a natural "exercise for later" once
you finish Week 4 — and each is a one-line answer if an interviewer asks:

- **Spring Security** — authentication/authorization (logins, JWTs, roles); every real
  API has it. Future exercise: protect `POST /api/redemptions` with an API key filter.
- **Microservices communication** — how *separate* services call each other (REST
  clients, service discovery, resilience patterns like retries and circuit breakers).
  Here the "consumer" lives in-process on purpose. Future exercise: split the stats
  listener into its own Spring Boot app consuming the same topic.
- **Flyway/Liquibase migrations** — versioned SQL scripts that evolve the schema
  safely; production never uses `ddl-auto: update`. Future exercise: replace `ddl-auto`
  with Flyway scripts for the three tables.
- **Monitoring stack** — Prometheus (scrapes metrics; Actuator can expose them),
  Grafana (dashboards), alerting. Future exercise: add `micrometer-registry-prometheus`
  and chart redemptions per minute.

When these come up in interviews, "I know what it is, why it exists, and where it would
plug into my project" is a strong answer even without hands-on time.

**Start now:** `./mvnw spring-boot:run`, open [`requests.http`](../requests.http), and
click the first request.
