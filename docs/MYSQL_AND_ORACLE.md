# MySQL for the Oracle developer — running this app on a real database

This doc gets you from "H2 in memory" to "real MySQL in Docker" and translates your
Oracle SQL knowledge to MySQL along the way. Read it when you're ready for Level 2:
the app's Java code won't change at all — that's the whole lesson. No MySQL install
needed; your machine's Oracle setup stays untouched.

---

## 1. Why MySQL here (and not Oracle)?

Nothing against Oracle — you'll see below that this app could run on it. MySQL is the
lab choice because:

- **Free and everywhere.** No licenses, no fuss; it's the database you'll meet in most
  Spring Boot tutorials, docker-compose files, and startups.
- **Docker-friendly.** The official `mysql:8.4` image boots in seconds and can create
  a database + user from four environment variables (see the `mysql:` service in
  `docker-compose.yml`).
- **Perfect contrast to H2.** H2 lives *inside* the app and forgets everything on
  restart. MySQL is a separate server with data on disk — the mental model you need
  for real systems.

Your SQL skills transfer almost 1:1. The differences are syntax trivia — there's a
translation table below.

## 2. Getting MySQL running — from a fresh clone, every step

"Installing MySQL" in this lab means: install **Docker Desktop** once, then let it
run MySQL in a container. Why not install MySQL itself? Because a real MySQL install
is a system service you must version, configure, secure, and someday uninstall —
while a container starts in seconds, is configured by four lines of YAML, and
vanishes without a trace. This is how most dev teams run local databases today.

### Step 0 — install Docker Desktop (one-time; skip if `docker info` works)

1. Download Docker Desktop for Mac from https://www.docker.com/products/docker-desktop/
   (pick Apple Silicon or Intel to match your Mac).
2. Open the `.dmg`, drag Docker into Applications, launch it, accept the prompts.
   Wait for the whale icon in the menu bar to stop animating — that means the Docker
   *engine* (a small Linux VM that actually runs the containers) is up.
3. Verify — two different checks that fail for two different reasons:

```bash
docker --version   # proves the CLI is installed        → "Docker version 27…"
docker info        # proves the ENGINE is running       → lots of output, no error
```

If `docker info` says "Cannot connect to the Docker daemon", Docker Desktop the
*application* isn't running — start it. (This is the #1 Docker beginner trap: the
CLI being installed doesn't mean the engine is on.)

### Step 1 — start MySQL

```bash
cd ~/Documents/springboot-learning-lab   # or wherever you cloned it
docker compose up -d mysql               # start ONLY the mysql service, detached
```

**What you'll see:** first time, ~10 lines of `Pulling` progress (downloading the
`mysql:8.4` image, a few hundred MB, once ever), then:

```
✔ Network springboot-learning-lab_default    Created
✔ Container springboot-learning-lab-mysql-1  Started
```

**What just happened, and why it works with zero setup:** the `mysql:` service in
`docker-compose.yml` passes four `MYSQL_*` environment variables into the container;
on first boot the image reads them and **creates the database `rewards` and the user
`rewards`/`rewards` for you**. Those are exactly the credentials
`application-mysql.yml` will use — the two files agree by design, and that agreement
IS the connection setup.

### Step 2 — wait until MySQL is genuinely ready

```bash
docker compose ps
```

**What you'll see:** `STATUS` goes `Up 3 seconds (health: starting)` → after
~10–20 s → `Up 20 seconds (healthy)`. Wait for `(healthy)`.

**Why this step exists:** "container started" only means the process launched;
MySQL still needs seconds to initialize before it accepts connections. The
`healthcheck:` block in the compose file pings it (`mysqladmin ping`) until it truly
answers. Start the app too early and you get `Communications link failure` — see
Troubleshooting (§11).

### Step 3 — prove it's reachable, before involving the app

```bash
docker compose exec mysql mysql -urewards -prewards rewards -e "SELECT 1;"
```

**What you'll see:** a tiny table printing `1`. That's a full login as the app's
user, against the app's database. If this works and the app later can't connect,
the problem is in the app's config, not in MySQL — that's why you test the layers
separately.

MySQL is now listening on `localhost:3306` — the `ports: "3306:3306"` line in the
compose file pokes that hole from the container to your machine. Nothing was
installed on your Mac; `docker compose down -v` removes every trace. Your Oracle
installation never notices.

(If you also want the Kafka half of the lab: `docker compose up -d mysql kafka`.
Connecting the app comes in §4, after you understand the config file it uses — §3.)

## 3. The JDBC URL, dissected

From `src/main/resources/application-mysql.yml`:

```
jdbc:mysql://localhost:3306/rewards
└─┬─┘ └─┬─┘  └───┬───┘ └┬─┘ └──┬──┘
  │     │        │      │      └─ database (schema) name to use
  │     │        │      └─ port — 3306 is MySQL's default (Oracle: 1521)
  │     │        └─ host — your machine, because compose published the port
  │     └─ which driver handles this URL (mysql-connector-j, from pom.xml)
  └─ "this is a JDBC connection string"
```

Compare with what you know: `jdbc:oracle:thin:@//host:1521/servicename`. Same idea,
different dialect of URL. One MySQL-specific note: there is no "service name" — you
connect straight to a *database* (which MySQL also calls a *schema*; the two words
are interchangeable there, unlike Oracle where schema = user).

The username and password sit next to the URL in the same YAML file — `rewards` /
`rewards`, matching what the compose file created. (Dev-only; real credentials come
from environment variables or secrets, as the comment in the file says.)

### The whole connection file, line by line

`application-mysql.yml` is the ENTIRE "connect the app to MySQL (and Kafka)" story —
every line below, with what it does and why it's there. Open the file alongside;
remember it *layers on top of* `application.yml`, so only differences appear here.

| Line(s) | What it does | Why |
|---|---|---|
| `spring.datasource.url: jdbc:mysql://localhost:3306/rewards` | Where the database lives (dissected above). | Its mere presence is the switch: with a URL configured, Boot stops auto-creating H2 and builds a MySQL connection pool instead. |
| `datasource.username / password: rewards` | Credentials for every connection the pool opens. | Must match what the compose file's `MYSQL_USER`/`MYSQL_PASSWORD` created — the two files are a matched pair. |
| *(nothing about a driver!)* | — | You never name the driver class: Boot infers `mysql-connector-j` (in `pom.xml`, `runtime` scope) from the `jdbc:mysql:` prefix. Old tutorials showing `driver-class-name:` are stating the default. |
| `jpa.hibernate.ddl-auto: update` | Hibernate adds missing tables/columns but never drops. | The default profile uses `create-drop` (fresh schema each run — fine when data is disposable). Against a *persistent* DB that would erase your data on every restart, so this profile overrides it. Production uses neither — `validate` + Flyway (JPA_HIBERNATE.md §9). |
| `kafka.bootstrap-servers: localhost:29092` | The broker's address — Kafka's equivalent of the JDBC URL. | 29092, not the default 9092, because developer machines often already run a Kafka on 9092 (this one does). |
| `producer.key-serializer: StringSerializer` | How the message KEY becomes bytes. | Keys here are member ids as strings; same key → same partition → per-member ordering. |
| `producer.value-serializer: JacksonJsonSerializer` | How the event object becomes bytes (JSON). | The `Jackson` prefix matters: Boot 4 ships Jackson 3, and the older plain `JsonSerializer` crashes at startup (§11 has the exact error). |
| `consumer.group-id: rewards-analytics` | The consumer group name for `@KafkaListener`. | The group is Kafka's unit of "who has read what" — its committed offset is why restarts don't re-consume (KAFKA.md). |
| `consumer.auto-offset-reset: earliest` | Where a group with NO committed offset starts. | `earliest` = read history on first-ever connect; after that, the committed offset wins. |
| `consumer.key/value-deserializer` | Mirror images of the producer's serializers. | Producer and consumer must agree on the wire format — always configure them as a pair. |
| `spring.json.trusted.packages: com.learninglab.rewards.events` | Only deserialize into classes from OUR package. | Security: class names travel in message headers; without a whitelist, a malicious message could name any class. |
| `spring.json.value.default.type: …RedemptionEvent` | What class to build when no header says. | Lets plain-JSON producers (like the console producer) still be consumed. |
| `app.kafka.enabled: true` | OUR flag (not Spring's). | Flips the `events/` package from the logging stand-in to the real `KafkaEventPublisher` — the `@ConditionalOnProperty` switch that keeps Level 1 infrastructure-free. |

One honest wrinkle: this file mixes two concerns (MySQL + Kafka) because the lab
treats "Level 2" as one step. If you only want MySQL, set `app.kafka.enabled: false`
in this file and skip starting the kafka container — the app runs happily with real
MySQL and logged events. Good exercise: try it and explain why it works.

## 4. Switching H2 → MySQL: one flag, zero code

With the default configuration (`application.yml`) there is **no datasource at all** —
Spring Boot sees the H2 driver on the classpath and conjures an in-memory database.
To use MySQL instead, activate the `mysql` **profile**, which layers
`application-mysql.yml` on top:

**Try it yourself:**

```bash
docker compose up -d mysql kafka
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Watch the startup log: Hibernate now speaks MySQL dialect and issues `CREATE TABLE`
statements against a real server. Then click any request in `requests.http` — the app
behaves identically.

**How to be SURE you're on MySQL and not H2** — the sneaky failure here is silent:
forget the `-Dspring-boot.run.profiles=mysql` flag and everything still works…
against H2. Three proofs, pick any:

```bash
curl -s http://localhost:8888/actuator/health   # → contains "database":"MySQL"
```

or find `HikariPool-1 - Added connection com.mysql.cj.jdbc.ConnectionImpl…` in the
startup log (H2 would say `conn0: url=jdbc:h2:mem:…`), or the definitive one: create
a member, then look for the row from *outside* the app —
`docker compose exec mysql mysql -urewards -prewards rewards -e "SELECT * FROM members;"`.
If the API shows data that MySQL doesn't have, you're on H2.

Pause on what just happened. **Not one line of Java changed.** Entities, repositories,
service, controllers — untouched. Only configuration moved: a URL, a username, a
password, and `ddl-auto: update` instead of `create-drop`. That is the ORM
portability promise from `docs/JPA_HIBERNATE.md`, demonstrated: your code is written
against JPA; Hibernate translates to whatever database the config points at.

And unlike H2, your data now **survives restarts**. Redeem something, kill the app,
start it again: the redemption is still there, and `config/DataSeeder.java` sees rows
already exist and skips re-seeding.

**Interview:** "How do you switch databases in Spring Boot?" — change the datasource
config (usually per profile) and let the ORM handle dialect differences; code doesn't
change unless you used native SQL.

## 5. Connecting and browsing the data

### Option A: the mysql CLI inside the container

No client install needed — the container ships one:

```bash
docker compose exec mysql mysql -urewards -prewards rewards
```

(Reads as: in the `mysql` service, run the `mysql` client, user `rewards`, password
`rewards`, database `rewards`.) You now have a SQL prompt. Some Oracle-reflex
adjustments:

```sql
SHOW TABLES;                       -- your SELECT * FROM user_tables
DESCRIBE members;                  -- your DESC members (same!)
SELECT * FROM members;
SHOW CREATE TABLE redemptions;     -- the full DDL, FKs and all
exit
```

### Option B: IntelliJ's Database tool window

1. `View → Tool Windows → Database`, then `+ → Data Source → MySQL`.
2. Host `localhost`, port `3306`, user `rewards`, password `rewards`, database
   `rewards`. IntelliJ offers to download the driver — accept.
3. Test Connection → OK. You can now browse tables and run SQL consoles exactly as
   you would against Oracle.

(For the H2 default profile the equivalent is the web console at
`http://localhost:8888/h2-console`, JDBC URL `jdbc:h2:mem:testdb`, user `sa`, empty
password — but only while the app runs, since the database lives inside it.)

## 6. Oracle → MySQL translation table

The dialect differences you'll actually notice:

| You know (Oracle) | MySQL equivalent | Notes |
|---|---|---|
| `VARCHAR2(255)` | `VARCHAR(255)` | plain `VARCHAR` is the normal type |
| `NUMBER` / `NUMBER(10)` / `NUMBER(10,2)` | `INT`, `BIGINT`, `DECIMAL(10,2)` | MySQL has real integer types; `DECIMAL` for money |
| `CREATE SEQUENCE` + `seq.NEXTVAL` | `AUTO_INCREMENT` on the PK column | why our entities use `GenerationType.IDENTITY`; MySQL 8 has no sequences |
| `SYSDATE` / `SYSTIMESTAMP` | `NOW()` / `CURRENT_TIMESTAMP` | |
| `SELECT ... FROM DUAL` | `SELECT ...` | no table needed; `DUAL` is tolerated but pointless |
| `ROWNUM <= 10` / `FETCH FIRST 10 ROWS ONLY` | `LIMIT 10` (and `LIMIT 10 OFFSET 20`) | this is what Hibernate pagination generates on MySQL |
| `a || b` | `CONCAT(a, b)` | `||` means logical OR in default MySQL mode |
| `NVL(x, y)` | `IFNULL(x, y)` / `COALESCE(x, y)` | `COALESCE` works on both |
| schema = user, one per app | database ≈ schema, users are separate | one MySQL user can own/use many databases; `CREATE DATABASE` is casual, not a DBA event |
| `MERGE INTO` | `INSERT ... ON DUPLICATE KEY UPDATE` | |
| empty string `''` is NULL | `''` and NULL are different | a classic Oracle habit to unlearn |

Case sensitivity gotcha: on Linux (i.e., inside Docker) MySQL table names are
**case-sensitive** because they map to file names. Hibernate lowercases everything
(`members`, `points_cost`), so you won't hit it — but `SELECT * FROM MEMBERS` at the
CLI may fail where Oracle wouldn't care.

## 7. What Hibernate generated for this schema

With the `mysql` profile, `ddl-auto: update` makes Hibernate create the tables on
first run. Cleaned up, the result is (verify yourself with `SHOW CREATE TABLE` —
column order and constraint names will differ):

```sql
CREATE TABLE members (
    id        BIGINT NOT NULL AUTO_INCREMENT,          -- @GeneratedValue(IDENTITY)
    name      VARCHAR(255) NOT NULL,
    email     VARCHAR(255) NOT NULL,                   -- + UNIQUE KEY (unique = true)
    tier      ENUM('SILVER','GOLD','PLATINUM') NOT NULL, -- @Enumerated(STRING)*
    points    INT NOT NULL,
    joined_on DATE,                                    -- LocalDate → DATE
    PRIMARY KEY (id),
    UNIQUE KEY uk_members_email (email)
) ENGINE=InnoDB;

CREATE TABLE rewards (
    id          BIGINT NOT NULL AUTO_INCREMENT,
    name        VARCHAR(255) NOT NULL,
    category    VARCHAR(255) NOT NULL,
    points_cost INT NOT NULL,                          -- camelCase → snake_case!
    stock       INT NOT NULL,
    version     BIGINT,                                -- @Version (optimistic locking)
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE redemptions (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    member_id    BIGINT NOT NULL,                      -- @JoinColumn / @ManyToOne
    reward_id    BIGINT NOT NULL,
    points_spent INT NOT NULL,
    status       ENUM('COMPLETED','CANCELLED') NOT NULL,
    created_at   DATETIME(6) NOT NULL,                 -- Instant → microsecond precision
    PRIMARY KEY (id),
    FOREIGN KEY (member_id) REFERENCES members (id),
    FOREIGN KEY (reward_id) REFERENCES rewards (id)
) ENGINE=InnoDB;
```

Things worth noticing:

- **Naming strategy:** Java `pointsCost` became column `points_cost` — Spring's
  default camelCase→snake_case conversion. Nobody configured that; know it exists.
- **`ENUM(...)`*:** recent Hibernate uses MySQL's native ENUM type for
  `@Enumerated(STRING)` fields (older versions generate `VARCHAR` + a CHECK
  constraint — either way the stored value is the readable string `'GOLD'`).
- **`ENGINE=InnoDB`:** MySQL's transactional storage engine — the one that gives you
  the ACID behavior you take for granted on Oracle. It's the default; just recognize
  the word.
- **The FKs came from `@JoinColumn`** on `domain/Redemption.java` — the object
  relationship became honest referential integrity.

## 8. Could this app run on Oracle?

Yes — and that's the punchline of the whole doc. The recipe:

1. Swap the driver in `pom.xml`: `mysql-connector-j` → `com.oracle.database.jdbc:ojdbc11`.
2. New profile with an Oracle URL: `jdbc:oracle:thin:@//localhost:1521/FREEPDB1`
   plus username/password.
3. That's… basically it.

Hibernate detects the database and switches its **dialect** — the internal module
that knows each vendor's SQL flavor: `LIMIT` vs `FETCH FIRST`, `AUTO_INCREMENT` vs
sequences, type names. The same JPQL in `MemberRepository.findBigSpenders()` would
compile to Oracle-flavored SQL. Only two things in this repo would deserve a check:

- The **native query** in `MemberRepository.countMembersInTier()` — native SQL skips
  the dialect. This particular one is plain enough to run anywhere, but this is
  exactly *why* the JPA doc says "native queries cost you portability".
- `GenerationType.IDENTITY` — works on modern Oracle (12c+ identity columns), but
  `SEQUENCE` would be the idiomatic choice there.

**Interview:** "What is a Hibernate dialect?" — the per-vendor SQL translation layer;
it's what makes JPQL and pagination portable across MySQL/Oracle/Postgres.

## 9. Persistence: where the data actually lives

In `docker-compose.yml`, the mysql service mounts a **named volume**:

```yaml
volumes:
  - mysql-data:/var/lib/mysql
```

`/var/lib/mysql` is where MySQL writes its files *inside the container*. Containers
are disposable — without the volume, every `docker compose down` would erase the
database. The named volume `mysql-data` is a chunk of Docker-managed disk that
outlives containers.

**Try it yourself:**

```bash
docker compose down          # stop and REMOVE the containers
docker compose up -d mysql   # brand-new container...
docker compose exec mysql mysql -urewards -prewards rewards -e "SELECT COUNT(*) FROM redemptions;"
# ...same data. The volume survived.

docker compose down -v       # -v = also DELETE the volume: factory reset
docker compose up -d mysql   # truly fresh — DataSeeder will re-seed on next app start
```

`docker compose down -v` is your reset button whenever you want a clean slate (or
have broken the schema experimenting with `ddl-auto`).

## 10. Write practice: POST and PUT against MySQL, step by step

The reads above prove connectivity; this walkthrough makes you *write* through every
layer — HTTP → validation → entity → Hibernate → real MySQL rows — using a dummy
member, and teaches the POST-vs-PUT distinction (idempotency) with your own eyes.
The requests live in `requests.http` under "POST vs PUT write practice".

Setup (Level 2a):

```bash
docker compose up -d mysql kafka
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

**Step 1 — POST the dummy member (create).**
DO: click Step 1 in `requests.http` ("Dummy Dave").
OBSERVE: `201` with `"tier":"SILVER","points":0` (defaults the *server* chose — the
request never sent them) and an `id` (note it; the steps assume 5). Console: one
`insert into members …`. Now see the actual row:

```bash
docker compose exec mysql mysql -urewards -prewards rewards \
  -e "SELECT id, name, email, tier, points FROM members WHERE email LIKE 'dummy%';"
```

LEARN: your JSON became a real MySQL row, and business defaults belong to the code,
not the client.

**Step 2 — PUT the profile (replace), three times.**
DO: click Step 2 (rename to "Dummy Dave Jr.", tier GOLD) **three times in a row**.
OBSERVE: `200` with the same body every time. Console: first click = `select` +
`update`; clicks 2 and 3 = `select` only — **the UPDATE disappears**. Re-run the
mysql query above: name and tier changed, `points` untouched.
LEARN: two lessons in one. ① PUT is **idempotent** — "make the row look exactly like
this"; once it does, there's nothing to write (Hibernate's dirty checking found no
difference, so it skipped the UPDATE — you can *see* dirty checking deciding). Safe
to retry on a flaky network. ② The endpoint deliberately can't touch `points` —
which fields a PUT may edit is a design decision (`Member.updateProfile()` explains).

**Step 3 — POST an action (earn points), three times.**
DO: click Step 3 (`{"amount": 500}`) three times.
OBSERVE: `points` climbs 500 → 1000 → 1500. Console: `select` + `update` EVERY time.
OBSERVE in MySQL: the row now has 1500 points.
LEARN: POST is **not** idempotent — each send is a new event, so retrying a POST
blindly is dangerous (the classic "double-charged the customer" bug; real systems
use idempotency keys). This is the PUT-vs-POST interview answer, measured.

**Step 4 & 5 — the failure shapes.**
DO: click Step 4 (PUT missing `tier`) and Step 5 (PUT to member 999).
OBSERVE: `400` naming the missing field; `404` ProblemDetail. Console: for the 400,
no SQL at all — validation rejected it before the code ran.
LEARN: PUT means "replace with exactly this", so every editable field is required —
a missing field is an error, not "keep the old value" (that would be PATCH).

**Step 6 — the MySQL payoff.**
DO: `Ctrl+C` the app, start it again (mysql profile), `GET /api/members/5`.
OBSERVE: Dummy Dave Jr., GOLD, 1500 points — everything you wrote survived.
LEARN: with H2 all of this would be gone. Real database, real persistence — your
writes now outlive the process that made them.

(Cleanup, optional: he's harmless, but `docker compose down -v` resets everything.)

## 11. Troubleshooting the connection — symptom → cause → fix

Every entry below is a failure a first run realistically hits (two of them actually
happened on the machine this lab was built on). Read the symptom in your terminal,
find it here, learn the concept behind it — connection debugging IS systems learning.

| Symptom (what your terminal says) | Cause | Fix — and the lesson |
|---|---|---|
| `Cannot connect to the Docker daemon` | Docker Desktop (the app) isn't running; only the CLI is installed. | Start Docker Desktop, wait for the whale. *CLI ≠ engine.* |
| `bind: address already in use` on `docker compose up` | Something on your machine already owns that port (3306: another MySQL; 9092: another Kafka — a corporate broker, in this repo's case). | Find the squatter with `lsof -nP -iTCP:<port> -sTCP:LISTEN`, then change the HOST side of the mapping (`"3307:3306"`) and the matching URL. *Never kill a process you don't recognize — it may be real work.* This is why the lab's Kafka already sits on 29092. |
| App dies at startup: `Communications link failure` | The app raced MySQL: container started but MySQL wasn't ready (or isn't running at all). | `docker compose ps` — wait for `(healthy)`, then start the app. *Started ≠ ready; healthchecks exist for this.* |
| `Access denied for user 'rewards'@…` | Credentials in `application-mysql.yml` don't match what the container created — usually because the volume still holds an OLD first-boot (the `MYSQL_*` vars only apply on FIRST boot of an empty volume). | `docker compose down -v` (wipes the volume) then `up -d mysql` for a fresh first boot. *First-boot-only initialization is a common container pattern.* |
| `Unknown database 'rewards'` | Same story as above: the database is created on first boot only. | Same fix: `down -v`, then `up -d mysql`. |
| `Public Key Retrieval is not allowed` (usually from IntelliJ/external tools) | MySQL 8's default auth needs the client's permission to fetch the server's public key. | In IntelliJ's data source → Advanced, set `allowPublicKeyRetrieval=true` (safe locally). |
| App starts fine but data isn't in MySQL | Forgot the profile flag — you're silently on H2. | See "How to be SURE you're on MySQL" in §4. *Defaults are silent; verify, don't assume.* |
| `ClassNotFoundException: com.fasterxml.jackson.databind.JavaType` at startup | Kafka serializers config names the old Jackson-2 `JsonSerializer`; Spring Boot 4 ships Jackson 3. | Use `JacksonJsonSerializer`/`JacksonJsonDeserializer` (this repo already does — the story is in KAFKA.md's serialization section). *Major-version upgrades move classes; read the error's missing package name.* |
| `Broker may not be available` (Kafka, endless retries) | Wrong door: the app is dialing a listener address it can't reach. | Read KAFKA.md's "two doors" section — `localhost:29092` from your machine, `kafka:19092` from inside compose. |

General method (works for any "app can't reach X"): **test each layer separately,
bottom-up** — is Docker up (`docker info`)? is the container healthy (`compose ps`)?
does the service answer inside its own container (§2 Step 3)? only THEN suspect the
app's config. Skipping layers is how people burn hours.

---

Next steps: with `mysql` profile running, redeem via `requests.http` and check
`GET /api/stats` — the Kafka half of the lab is now live too (`docs/KAFKA.md`, when
written). Confused by any word here? `docs/GLOSSARY.md`.
