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

## 2. Getting MySQL running — no install, just Docker

The `docker-compose.yml` at the repo root defines a `mysql` service. First boot, the
container creates a database `rewards` and a user `rewards`/`rewards` automatically
(the `MYSQL_*` environment variables in the compose file do that).

**Try it yourself:**

```bash
cd ~/Documents/springboot-learning-lab

docker compose up -d mysql     # start ONLY MySQL, in the background
docker compose ps              # wait until mysql shows "healthy"
```

That's it. MySQL is listening on `localhost:3306` — the `ports: "3306:3306"` line in
the compose file pokes that hole from the container to your machine. Nothing was
installed on your Mac; deleting the container removes every trace. Your Oracle
installation never notices.

(If you also want the Kafka half of the lab: `docker compose up -d mysql kafka`.)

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

---

Next steps: with `mysql` profile running, redeem via `requests.http` and check
`GET /api/stats` — the Kafka half of the lab is now live too (`docs/KAFKA.md`, when
written). Confused by any word here? `docs/GLOSSARY.md`.
