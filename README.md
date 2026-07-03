# ☕ Spring Boot Learning Lab — Rewards Service

A real, runnable backend for learning **Spring Boot, Hibernate/JPA, MySQL, Kafka,
Docker, and Kubernetes** by reading and running heavily commented code. The app is a
loyalty **rewards service**: members have points, a catalog has rewards, and
`POST /api/redemptions` spends points on a reward inside a proper database
transaction, then publishes an event to Kafka.

Every class explains itself with a 📖 comment block, every topic has a plain-language
doc in `docs/`, and the whole thing runs in **three levels** — you only install more
tooling when you're ready for the next level.

> ## 🆕 Completely new? Your first 15 minutes
> 1. Check you have Java 21+: `java -version` — you want to see `openjdk 21` (or
>    higher). If not: go to [adoptium.net](https://adoptium.net), download
>    **Temurin 21** for your OS, run the installer (all defaults are fine), open a
>    NEW terminal, and run `java -version` again. Java is the **only** thing you
>    ever install for Level 1 — Spring Boot, Hibernate, and Maven are not programs
>    you install, they're libraries the first command below downloads by itself.
> 2. Run **Level 1** below — two commands, nothing else to install.
> 3. Open [`docs/START_HERE.md`](docs/START_HERE.md) — your guided learning path.

---

## The three levels

| Level | What runs | What you need |
|---|---|---|
| **1** | The app with an in-memory DB (H2), Kafka off | Java 21 only |
| **2** | + real **MySQL** + real **Kafka** in containers | + Docker Desktop |
| **3** | Everything deployed to **Kubernetes**, 2 app replicas | + Docker Desktop's Kubernetes enabled |

The Java code is IDENTICAL at every level — only configuration changes. That's
one of the big lessons of this repo.

> **Note:** the app uses port **8888** (not Spring's default 8080 — that's the most
> commonly occupied port on developer machines). Everything is already configured
> for it.

---

## 🟢 Level 1 — just Java (start here)

```bash
git clone https://github.com/aashishandvickky/springboot-learning-lab.git
cd springboot-learning-lab
./mvnw spring-boot:run
```

The first run downloads Maven itself and all dependencies (a few minutes); after
that it starts in seconds. You'll see SQL statements scroll by — that's Hibernate
creating tables and the seeder inserting demo data. When you see
`Started RewardsServiceApplication`, try it:

- **API:** http://localhost:8888/api/members — the seeded members as JSON
- **Health:** http://localhost:8888/actuator/health
- **Database console:** http://localhost:8888/h2-console — JDBC URL
  `jdbc:h2:mem:testdb`, user `sa`, empty password. Browse the tables Hibernate made!

Then open **`requests.http` in IntelliJ** and click the green ▶ arrows — it's a
ready-made tour of every endpoint (redeem a reward! trigger a validation error!
watch a transaction roll back!). Keep the console visible: the SQL that scrolls by
is half the learning.

Stop the app with `Ctrl + C`.

```bash
./mvnw test      # run the test suite (integration + repository slice tests)
./mvnw package   # build the runnable jar into target/
```

## 🟡 Level 2 — real MySQL + Kafka (via Docker)

Install [Docker Desktop](https://www.docker.com/products/docker-desktop/) if you
don't have it, then:

```bash
docker compose up -d mysql kafka                     # start the infrastructure
docker compose ps                                    # wait for mysql "(healthy)"
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql   # app with the "mysql" profile
```

> First time here? [`docs/MYSQL_AND_ORACLE.md`](docs/MYSQL_AND_ORACLE.md) walks this
> exact path from a fresh clone — Docker Desktop installation, what every command
> prints and why, every line of the connection config explained, hands-on write
> practice, and a symptom→cause→fix troubleshooting table for when it doesn't work.

What changed (and what didn't — no code changed!):

- Data now lives in **MySQL** — stop and restart the app: your redemptions survive.
- Redemptions now publish **real Kafka events** — watch for 📤 (sent) and 📥
  (consumed) lines in the console, then check http://localhost:8888/api/stats —
  those numbers are built by the Kafka consumer.
- Explore MySQL directly:
  `docker compose exec mysql mysql -urewards -prewards rewards` then `SHOW TABLES;`

Alternative — run **everything** in containers (app included):

```bash
docker compose up --build
```

Tear down with `docker compose down` (add `-v` to also erase MySQL's data).

## 🔴 Level 3 — Kubernetes

Enable Kubernetes in Docker Desktop (Settings → Kubernetes → Enable), then:

```bash
docker build -t rewards-service:local .    # build the app's image
kubectl apply -f k8s/                      # deploy everything
kubectl get pods -n rewards-lab -w         # watch pods come up (Ctrl+C when Running)
```

Then open http://localhost:8888/api/members — served by one of TWO app replicas.
The fun part: kill a pod and watch Kubernetes heal it while the API keeps working —
the walkthrough is in [`docs/KUBERNETES.md`](docs/KUBERNETES.md).

Clean up everything with one command: `kubectl delete namespace rewards-lab`.

---

## What's inside (the layers)

```
src/main/java/com/learninglab/rewards/
  RewardsServiceApplication.java   ← START READING HERE (the entry point)
  domain/       Member, Reward, Redemption — JPA entities (the tables)
  repository/   Spring Data interfaces — queries without SQL
  service/      RedemptionService — business rules + @Transactional
  web/          REST controllers + DTOs + global error handling
  events/       Kafka producer/consumer + typed config (+ the off-switch for Level 1)
  config/       DataSeeder (demo data at startup) + WebConfig (CORS for the React lab)
src/main/resources/
  application.yml           defaults: H2, Kafka off, SQL logging on
  application-mysql.yml     Level 2: MySQL + Kafka on localhost
  application-docker.yml    Level 2b: same, with container hostnames
src/test/java/              integration + repository slice tests
Dockerfile                  multi-stage build → slim runnable image
docker-compose.yml          MySQL + Kafka (+ optionally the app)
k8s/                        numbered Kubernetes manifests (apply in order)
requests.http               clickable API tour (IntelliJ)
docs/                       the plain-language guides — see below
```

## The docs (`docs/`)

Read in this order (full reading plan: [`docs/START_HERE.md`](docs/START_HERE.md)):

| Doc | What it teaches |
|---|---|
| **START_HERE.md** | the guided 4-week learning path |
| **HOW_THIS_WAS_BUILT.md** | how this project was assembled from an empty folder, stage by stage — and what to watch on screen at each stage |
| **OBSERVE_AND_LEARN.md** | the manual testing workbook: 23 DO/OBSERVE/LEARN tests — run each, see the expected output, learn the lesson it proves |
| **FILE_MAP.md** | every file in the repo: what it is, why it exists, and what would break without it |
| **MAVEN_BUILD.md** | Maven from zero: pom.xml, lifecycle, the wrapper |
| **SPRING_BOOT_BASICS.md** | the container, beans, DI, auto-config, profiles |
| **HOW_THE_APP_WORKS.md** | one request traced end-to-end through every layer |
| **JPA_HIBERNATE.md** | ORM, entities, transactions, N+1, dirty checking |
| **MYSQL_AND_ORACLE.md** | MySQL via Docker + coming-from-Oracle translation |
| **DOCKER.md** | images, containers, the Dockerfile, compose networking |
| **KAFKA.md** | topics, partitions, producers/consumers — hands-on |
| **KUBERNETES.md** | pods, deployments, services — deploy + self-healing demo |
| **GLOSSARY.md** | every confusing word, in plain language |
| **EXERCISES.md** | hands-on tasks per topic + a graduation project |

## The one demo to try first

```bash
curl -X POST http://localhost:8888/api/redemptions \
  -H "Content-Type: application/json" \
  -d '{"memberId":1,"rewardId":5}'
```

Watch the console: one transaction deducts 900 points from Ashish, decrements the
Yoga Mat's stock, inserts a redemption row — and publishes an event. Then try a
member who can't afford a reward and watch the whole thing roll back. That single
request is Spring Boot, Hibernate, validation, transactions, and eventing in one
round trip — and you can read every line of code it touched.
