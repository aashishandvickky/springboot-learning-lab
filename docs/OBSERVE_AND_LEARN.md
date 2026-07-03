# Observe & Learn — the Manual Testing Workbook

This is a lab workbook: a numbered sequence of small manual tests. Each one has the
same shape —

- **DO** — exact steps/commands (copy-paste ready)
- **OBSERVE** — what appears on your screen (quoted, so you know you're looking at
  the right thing)
- **LEARN** — the one idea that output just proved

Work with a split view: the app console on one side, this doc + `requests.http` on
the other. **The console is half the course** — almost every test's real lesson is a
log line, not a JSON response. Do the tests in order the first time (later ones build
on earlier ones); after that, use any test as a quick refresher.

Tests 1–13 need only Java (Level 1). Tests 14–19 need Docker (Level 2). Tests 20–23
need Kubernetes (Level 3). Cross-references point at the doc that explains the theory
behind each observation.

---

## Part 1 — Level 1: just Java

Start fresh:

```bash
./mvnw spring-boot:run
```

### Test 1 — Read the startup log like a story

**DO:** Nothing but read, top to bottom, once in your life.
**OBSERVE:** In order: the Spring banner → `Starting RewardsServiceApplication using
Java 21` → `Tomcat initialized with port 8888` → `HikariPool-1 - Start completed` →
a series of `create table …` statements → `🌱 Seeded 4 members and 6 rewards` →
`Started RewardsServiceApplication in ~3s`.
**LEARN:** Each line is one technology introducing itself: your `main()` handing over
to Spring, the embedded web server (a library, not an install), the auto-configured
connection pool, Hibernate building the schema from `@Entity` classes, and our own
`DataSeeder` running last. The line-by-line table is in
[HOW_THIS_WAS_BUILT.md](HOW_THIS_WAS_BUILT.md) Stage 2.

### Test 2 — The health endpoint (the line that connects all 3 levels)

**DO:** Open http://localhost:8888/actuator/health
**OBSERVE:** `{"status":"UP", ...}` including a `db` component — a database health
detail you never wrote.
**LEARN:** Actuator gives ops endpoints for free, and auto-configuration noticed you
have a DataSource and added a DB check by itself. Remember this URL: Docker
healthchecks (Test 15) and Kubernetes probes (Test 20) call it to decide if the app
is alive.

### Test 3 — Seed data, seen from two directions

**DO:** ① `GET http://localhost:8888/api/members` (first members request in
`requests.http`). ② Open http://localhost:8888/h2-console (JDBC URL
`jdbc:h2:mem:testdb`, user `sa`, empty password) and run `SELECT * FROM members;`
then `SELECT * FROM rewards;`.
**OBSERVE:** The same four people both ways — Ashish (GOLD, 5000 points), Priya
(PLATINUM, 12000), Rahul (SILVER, 800), Sneha (GOLD, 4200). In the rewards table,
a `version` column that is `0` everywhere, which no seed code set.
**LEARN:** ① API JSON and SQL rows are two views of the same JPA entities — class ↔
table, field ↔ column, object ↔ row. ② That surprise `version` column comes from one
annotation (`@Version` in `Reward.java`) — Hibernate grew the schema from the class.
You'll watch that column *move* in Test 6.

### Test 4 — Create a member and catch the INSERT

**DO:** Click the "Create a member → 201" request in `requests.http`, console visible.
**OBSERVE:** Response `201` with the new member (note: `"tier":"SILVER"`,
`"points":0` — you didn't send those). Console: one `insert into members …`.
**LEARN:** The controller decided the defaults (new members start at SILVER/0 — code,
not client, owns business defaults), and one `repository.save()` became one INSERT.
201 is the "something new now exists" status — the API speaks HTTP honestly.

### Test 5 — Send garbage, and notice what DIDN'T happen

**DO:** Click the "Create with INVALID input → 400" request (blank name, bad email).
**OBSERVE:** A 400 ProblemDetail JSON that names each bad field. Console: **no SQL at
all**.
**LEARN:** `@Valid` rejected the request *before any of our code or the database was
touched*. Validation is a gate at the front door — the absence of SQL in the console
is the proof. (Where do the tidy errors come from? `web/GlobalExceptionHandler.java`.)

### Test 6 — THE test: one redemption, every technology at once

**DO:** Click "Redeem! Member 1 buys reward 5" (Yoga Mat, 900 points). Console visible
— this is the repo's centerpiece.
**OBSERVE, in the console, in order:**
1. two `select …` (member 1, reward 5)
2. one `insert into redemptions …`
3. **two `update …` statements** — members and rewards
4. `✅ Ashish Sharma redeemed Yoga Mat for 900 points`
5. `📣 (Kafka disabled — logging instead) Redemption event: …`

Then verify the damage: `GET /api/members/1` → 4100 points. And in the H2 console:
`SELECT version FROM rewards WHERE id = 5;` → it went **0 → 1**.
**LEARN:** Three big ones. ① The two UPDATEs have no corresponding `save()` call in
`RedemptionService.redeem()` — Hibernate's **dirty checking** noticed the objects
changed inside the transaction and wrote the SQL itself. ② The version bump is
**optimistic locking** doing bookkeeping (Hibernate ran `update … where id=? and
version=0`). ③ The 📣 line is the Kafka **off-switch**: same service code, a logging
stand-in bean because `app.kafka.enabled=false`. Full trace of this request:
[HOW_THE_APP_WORKS.md](HOW_THE_APP_WORKS.md).

### Test 7 — Break a business rule, watch a transaction roll back

**DO:** Click "Business rule violation" (Rahul, 800 points, wants the 8000-point
Smart Watch). Then `GET /api/members/3`.
**OBSERVE:** A 422 with a human-readable reason. Rahul still has exactly 800 points;
`SELECT count(*) FROM redemptions;` in H2 didn't grow.
**LEARN:** Between the SELECT and the exception, Rahul's points *had already been
changed in memory* — but the exception rolled the transaction back, so the pending
UPDATE was discarded. All-or-nothing is what `@Transactional` means; this test is it
failing *safely*. Also note 422 vs 400 (Test 5): "you sent nonsense" vs "you sent a
valid request the business refuses" — different failures, different codes.

### Test 8 — Ask for something that doesn't exist

**DO:** Click "A member that doesn't exist → 404" (`GET /api/members/999`).
**OBSERVE:** `{"status":404,"detail":"Member 999 not found",…}` — the same tidy
ProblemDetail shape as every other error.
**LEARN:** One class (`GlobalExceptionHandler`) formats ALL failures. Controllers just
throw; the shape of error responses is decided once, centrally — which is why every
error in this API looks like family.

### Test 9 — The N+1 problem: count queries with your own eyes

**DO:** Redeem 2–3 more times first (more rows = clearer effect). Then click the SLOW
path `GET /api/redemptions`, and count `select` statements in the console. Then the
FAST path `GET /api/redemptions?fast=true`, and count again.
**OBSERVE:** Slow: 1 query for the list, then **2 more per redemption** (each row
lazily loads its member and its reward). Fast: **one** query containing `join` —
identical JSON out.
**LEARN:** This is the most common real-world ORM performance bug, and you just
*measured* it instead of reading about it. The fix is one `join fetch` JPQL query —
`RedemptionRepository.findAllWithDetails()`. Theory:
[JPA_HIBERNATE.md](JPA_HIBERNATE.md) §5.

### Test 10 — Pagination: the response that carries its own map

**DO:** Click the four pagination requests in `requests.http`, starting with
`GET /api/rewards/paged?page=0&size=3&sort=pointsCost,asc`.
**OBSERVE:** JSON with a `content` array (3 rewards, cheapest first) AND a `page`
block: `{"size":3,"number":0,"totalElements":6,"totalPages":2}`. Console: the data
query has a `limit`/`offset`, followed by a separate `count(*)` query. Page 1 shows
the other 3 rewards.
**LEARN:** Real APIs never return unbounded lists. `Pageable` (built for you from the
query params) goes in, `Page` (slice + totals) comes out — and the metadata a UI pager
needs costs the database one extra count query. `RewardController.paged()` is the
whole implementation: ~3 lines.

### Test 11 — CORS: watch the backend say "you may" and "you may not"

**DO (terminal, app running):**
```bash
# an allowed origin (the React lab's dev server) asks permission:
curl -si -X OPTIONS http://localhost:8888/api/members \
  -H "Origin: http://localhost:5173" -H "Access-Control-Request-Method: POST" | head -6
# an origin nobody invited:
curl -si -X OPTIONS http://localhost:8888/api/members \
  -H "Origin: http://evil.example" -H "Access-Control-Request-Method: POST" | head -3
```
**OBSERVE:** First: `HTTP/1.1 200` with `Access-Control-Allow-Origin:
http://localhost:5173`. Second: `HTTP/1.1 403`.
**LEARN:** You just impersonated a browser's **preflight** request. That
`Access-Control-Allow-Origin` header (granted or withheld by `config/WebConfig.java`)
is the entire CORS mechanism — the browser blocks or allows the real call based on
it. And note curl itself was never blocked: CORS is browser-enforced, backend-fixed.

### Test 12 — Restart, and lose everything (on purpose)

**DO:** `Ctrl+C` the app. Start it again. `GET /api/members/1`.
**OBSERVE:** Ashish has 5000 points again; your redemptions are gone; the console
shows tables being dropped and recreated, and the seeder ran again.
**LEARN:** H2 lives *in memory* and `ddl-auto: create-drop` rebuilds the schema each
start — perfect for learning (every run is a clean slate), useless for real data.
This "loss" is the setup for Test 16, where MySQL keeps everything.

### Test 13 — One line, different engine: virtual threads

**DO:** In `application.yml`, uncomment the `threads.virtual.enabled: true` block.
Restart. Re-run Tests 2, 6, 10.
**OBSERVE:** …nothing different. Everything behaves identically.
**LEARN:** That non-observation IS the lesson: Java 21 virtual threads change *how
requests are scheduled* (cheap threads that don't hog an OS thread while blocked on
the DB), not what your code does. Scalability without rewriting to async — the
one-liner interviewers want. Comment it back out to keep the classic model while
learning.

---

## Part 2 — Level 2: real MySQL + Kafka (Docker)

```bash
docker compose up -d mysql kafka
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

### Test 14 — "Started" is not "ready"

**DO:** Right after `docker compose up -d mysql kafka`, run `docker compose ps`
repeatedly (or `watch` it).
**OBSERVE:** mysql goes `(health: starting)` → `(healthy)` over ~10–20 seconds.
**LEARN:** A container can be running while the service inside is still booting.
Healthchecks close that gap — and the compose file's `depends_on: condition:
service_healthy` is why the containerized app never races a half-booted MySQL.

### Test 15 — Same code, different database

**DO:** Watch the app's startup log with the `mysql` profile active.
**OBSERVE:** The JDBC URL now says `mysql://localhost:3306/rewards`; no `create
table` storm this first time — instead Hibernate only creates what's missing
(`ddl-auto: update`). Then look at the data from inside the container:
```bash
docker compose exec mysql mysql -urewards -prewards rewards -e "SHOW TABLES; SELECT name, points FROM members;"
```
**LEARN:** Not one line of Java changed — swapping H2 → MySQL was pure configuration.
That is the ORM portability promise, live ([MYSQL_AND_ORACLE.md](MYSQL_AND_ORACLE.md)).

### Test 16 — The event round trip: three log lines, one story

**DO:** POST a redemption (same request as Test 6). Watch the console. Then
`GET /api/stats`.
**OBSERVE, in order:**
1. `✅ … redeemed …` — the transaction committed
2. `📤 Published to rewards.redemptions partition 0 offset 0: …`
3. `📥 Consumed from Kafka: …`

`/api/stats` now counts your redemption. Redeem again: the offset increments (1, 2…).
**LEARN:** ✅→📤→📥 is the whole Kafka story: service commits, producer confirms
(offset = position in an append-only log), and a *separate* consumer receives it
asynchronously — the service never knew stats existed. The 📣 line from Test 6 is
gone: `app.kafka.enabled=true` swapped in the real bean.

### Test 17 — the restart: what survives, what resets, and what does NOT replay

**DO:** `Ctrl+C` the app. Start it again (mysql profile). Watch the console, then
check `GET /api/members/1`, `GET /api/redemptions`, and `GET /api/stats`.
**OBSERVE (verified on this machine):** ① Your members and redemptions are all still
there, and the seeder logs `Database already has data — skipping seed` (contrast
Test 12!). ② **No** `📥` lines appear — and `/api/stats` is back to
`{"totalRedemptions":0,…}` even though redemptions exist in MySQL.
**LEARN:** ① MySQL is a real database; restarts don't erase it. ② The consumer did
NOT re-read old messages: the `rewards-analytics` group **committed its offset**
(its bookmark) after consuming, and a restart resumes from the bookmark.
`auto-offset-reset: earliest` only applies to a group with *no* bookmark yet — a
classic Kafka misconception, disproven here live. ③ So the in-memory stats lost
history: exactly why real analytics either persist their state or rebuild by
re-reading with a fresh/reset group. Kafka *retains* the messages regardless — Test
18 proves it by reading them with no group at all.

### Test 18 — Look at the raw bytes on the topic

**DO:**
```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:29092 --topic rewards.redemptions \
  --from-beginning --property print.key=true
```
(Leave it running; POST another redemption in a second terminal. `Ctrl+C` to stop.)
**OBSERVE:** One line per event: the key (a memberId, e.g. `1`) then the JSON value.
New redemptions appear live.
**LEARN:** No Java anywhere — the topic is just data at rest that ANY consumer can
read. The key is why one member's events stay in order (same key → same partition).
More: [KAFKA.md](KAFKA.md).

### Test 19 — Docker's layer cache, timed with a stopwatch

**DO:** `docker build -t rewards-service:local .` — note the time. Run it again —
note the time. Touch a comment in any file under `src/`, build a third time.
**OBSERVE:** First build: minutes (dependency download). Second: seconds, every step
`CACHED`. Third: the `COPY src` step onward re-runs, but the slow download step is
STILL `CACHED`.
**LEARN:** Docker caches per Dockerfile line, top-down, invalidating from the first
changed line. That's why the Dockerfile copies `pom.xml` before `src/` — order
cheap→volatile and rebuilds stay fast.

---

## Part 3 — Level 3: Kubernetes

```bash
docker build -t rewards-service:local .
kubectl apply -f k8s/
```

### Test 20 — READY 0/1: the readiness window

**DO:** Immediately after apply: `kubectl get pods -n rewards-lab -w`
**OBSERVE:** Pods go `Pending → ContainerCreating → Running`, and READY sits at `0/1`
for a while before flipping to `1/1`.
**LEARN:** "Running" means the process started; `1/1` means the **readiness probe**
(calling this app's `/actuator/health` — Test 2's endpoint!) started passing. K8s
holds traffic until the app *says* it's ready. Spring Boot's boot time is exactly
that 0/1 window.

### Test 21 — Kill a pod. Nobody notices.

**DO:** Keep `kubectl get pods -n rewards-lab -w` in one terminal. In another, loop
requests: `while true; do curl -s http://localhost:8888/api/members > /dev/null && echo ok; sleep 0.5; done`.
Now delete one app pod: `kubectl delete pod <an-app-pod-name> -n rewards-lab`.
**OBSERVE:** The `ok` stream never stops. In the watch: the pod goes `Terminating`
AND a brand-new pod appears within seconds, unasked, walking through Test 20's
lifecycle.
**LEARN:** The Service routed traffic to the surviving replica (that's why
`replicas: 2`), and the Deployment's reconciliation loop replaced the dead pod to
match desired state. Nobody restarted anything — that's the difference between
Kubernetes and `docker compose`.

### Test 22 — Scaling is a number, not a project

**DO:** `kubectl scale deployment rewards-app --replicas=4 -n rewards-lab`, watch,
then scale back to 2.
**OBSERVE:** Two new pods appear (each passing 0/1 → 1/1), then two terminate.
**LEARN:** Capacity is one declarative field. Note what you did NOT do: register the
new pods with the load balancer — the Service's label selector picked them up
automatically.

### Test 23 — Change config without touching the image

**DO:** Follow [KUBERNETES.md](KUBERNETES.md) Step 8 (edit `k8s/01-config.yaml`,
`kubectl apply`, `kubectl rollout restart deployment/rewards-app -n rewards-lab`)
while watching pods.
**OBSERVE:** New pods start *before* old ones stop (rolling update — the API stays up
throughout), and `kubectl exec … -- printenv` shows your new value inside the
container.
**LEARN:** The image (built in Test 19) never changed — config lives in the cluster
and reaches the app as env vars, which beat `application.yml` (Spring's property
precedence, from [SPRING_BOOT_BASICS.md](SPRING_BOOT_BASICS.md) §4). Same jar from
laptop to cluster; only configuration differs. That sentence is the whole 3-level
design.

---

## Done?

If you've run all 23 tests, you have *seen with your own eyes*: auto-configuration,
dirty checking, optimistic locking, transactions rolling back, validation gating,
N+1 and its fix, pagination SQL, CORS headers, database portability, container
healthchecks, an event's full life (publish → consume → retained for any new reader,
but never re-consumed past a group's bookmark), layer caching,
readiness gating, self-healing, scaling, and rolling config updates.

Two follow-ups: do the [EXERCISES.md](EXERCISES.md) tasks for anything that felt
fuzzy (observing teaches recognition; changing code teaches skill), and re-tell each
test's LEARN line out loud from memory — those are interview answers with evidence
behind them.
