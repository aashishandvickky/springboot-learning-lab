# Exercises — Learn by Changing the Code

Reading made things familiar; these tasks make them yours. Each exercise says **where**
to work and **how you'll know you succeeded** — do them after the matching doc, and
don't skip the 🟢 ones, they build the muscle memory the harder ones assume.

Difficulty: 🟢 warm-up (≤30 min) · 🟡 solid task (1–2 h) · 🔴 stretch (half a day, may
require research beyond this repo's docs).

General tips: keep the app running with `./mvnw spring-boot:run` and re-test via
[`requests.http`](../requests.http) after every change (add your new requests to that
file — future-you will thank you). Run `./mvnw test` before declaring victory.

---

## Spring & REST

### 🟢 1. Add `DELETE /api/members/{id}`

**Where:** [`MemberController.java`](../src/main/java/com/learninglab/rewards/web/MemberController.java)

Add a `@DeleteMapping("/{id}")` method. Return **204 No Content** on success (hint:
`@ResponseStatus(HttpStatus.NO_CONTENT)` — the same trick the POST uses for 201) and
**404** for an unknown id (throw `NotFoundException` like the other methods; the
[`GlobalExceptionHandler`](../src/main/java/com/learninglab/rewards/web/GlobalExceptionHandler.java)
does the rest).

**Success:** DELETE an existing member → 204 and a follow-up GET returns 404.
DELETE member 999 → 404 ProblemDetail JSON. Bonus question: what happens if the member
has redemptions, and why? (Watch the console — it's a foreign key lesson.)

### 🟢 2. Wire up the unused `findBigSpenders` query

**Where:** [`MemberController.java`](../src/main/java/com/learninglab/rewards/web/MemberController.java) —
the query already exists in
[`MemberRepository.java`](../src/main/java/com/learninglab/rewards/repository/MemberRepository.java), unused.

Extend `GET /api/members` with an optional `?minPoints=` parameter, next to the
existing `?tier=` (hint: a second `@RequestParam(required = false) Integer minPoints`).
Decide the behavior when *both* params are passed and be able to defend it.

**Success:** `GET /api/members?minPoints=4000` returns Priya, Ashish, and Sneha,
sorted by points descending — and the console shows the JPQL-generated SQL.

### 🟢 3. Add a field to a DTO

**Where:** [`RewardDto.java`](../src/main/java/com/learninglab/rewards/web/dto/RewardDto.java)

Add a computed `affordableForNewMember` boolean (say, `pointsCost <= 1000`) to the
record and its `from()` mapper. The point: the API shape changed, the entity and table
did **not** — that separation is why DTOs exist.

**Success:** `GET /api/rewards` shows the new field on every reward; no entity or
database change anywhere in your diff.

---

## JPA / Hibernate

### 🟢 4. A new derived query, name-only

**Where:** [`RewardRepository.java`](../src/main/java/com/learninglab/rewards/repository/RewardRepository.java)
and [`RewardController.java`](../src/main/java/com/learninglab/rewards/web/RewardController.java)

Declare `List<Reward> findByCategoryAndStockGreaterThan(String category, int stock);`
— no `@Query`, no implementation, just the method name. Expose it, e.g. by making
`GET /api/rewards?category=X&inStockOnly=true` use it.

**Success:** the endpoint returns only in-stock rewards of that category, and the
console SQL shows `WHERE category=? AND stock>?` — SQL you never wrote.

### 🟡 5. Create your own N+1, then kill it

**Where:** [`MemberRepository.java`](../src/main/java/com/learninglab/rewards/repository/MemberRepository.java)
(new query), any controller to expose it.

The repo demos N+1 on redemptions; now build and fix one yourself. Write an endpoint
returning each member's redemptions *with reward names* by iterating lazily (copy the
slow pattern behind `GET /api/redemptions`). Count the queries in the console. Then
write a `join fetch` JPQL query (model it on
[`RedemptionRepository.findAllWithDetails`](../src/main/java/com/learninglab/rewards/repository/RedemptionRepository.java))
and count again.

**Success:** you can state the exact query counts before/after (e.g. "1+2N → 1") and
explain *why* lazy loading caused it.

### 🔴 6. Provoke an optimistic-locking conflict

**Where:** no code changes needed at first — a terminal and
[`Reward.java`](../src/main/java/com/learninglab/rewards/domain/Reward.java)'s
`@Version` field.

Resistance Bands (reward 6) has stock 2. Fire two redemptions for it *at the same
time*:

```bash
curl -s -X POST http://localhost:8888/api/redemptions -H "Content-Type: application/json" -d '{"memberId":1,"rewardId":6}' &
curl -s -X POST http://localhost:8888/api/redemptions -H "Content-Type: application/json" -d '{"memberId":2,"rewardId":6}' &
wait
```

Run it a few times (restart the app between runs to reset H2 stock). Sometimes both
succeed cleanly; occasionally one hits an `OptimisticLockException` — Hibernate's
`UPDATE ... WHERE id=? AND version=?` matched 0 rows. Then improve the app: catch
`ObjectOptimisticLockingFailureException` in the
[`GlobalExceptionHandler`](../src/main/java/com/learninglab/rewards/web/GlobalExceptionHandler.java)
and return a friendly **409 Conflict** ("please retry").

**Success:** you triggered the conflict at least once, can read the version check in
the SQL log, and the API now answers 409 instead of a 500 stack trace.

---

## Validation & error handling

### 🟢 7. Add `@Size` validation to name

**Where:** [`CreateMemberRequest.java`](../src/main/java/com/learninglab/rewards/web/dto/CreateMemberRequest.java)

Add `@Size(min = 2, max = 60, message = "...")` to `name` alongside `@NotBlank`.

**Success:** POST a one-letter name → 400 whose body names the `name` field and your
message; a valid POST still returns 201. Note what you did NOT write: any if-statement.

### 🟡 8. New business rule: PLATINUM members pay 10% less

**Where:** [`RedemptionService.java`](../src/main/java/com/learninglab/rewards/service/RedemptionService.java)
(business rules live in the service — never the controller).

If `member.getTier() == Tier.PLATINUM`, charge 90% of `pointsCost` (decide rounding
and document it). The discounted number must flow everywhere: points deducted, the
`Redemption`'s `pointsSpent`, and the Kafka/log event.

**Success:** Priya (PLATINUM) redeems the Yoga Mat (900) and loses **810** points —
verify via `GET /api/members/2` and her redemption history showing `pointsSpent: 810`;
a GOLD member still pays 900. Keep this working — exercise 18 tests it.

---

## Kafka (needs Level 2: `docker compose up -d mysql kafka` + `mysql` profile)

### 🟡 9. The fan-out lesson: a second listener, different group

**Where:** new class in [`events/`](../src/main/java/com/learninglab/rewards/events)
(model it on
[`RedemptionEventListener.java`](../src/main/java/com/learninglab/rewards/events/RedemptionEventListener.java),
including the `@ConditionalOnProperty`).

Create `FraudSpotterListener` with `@KafkaListener(topics = "${app.kafka.topic}",
groupId = "fraud-detection")` — a **different** groupId — that logs
`🕵️ Fraud check: ...` per event.

**Success:** one POST to `/api/redemptions` produces BOTH `📥` and `🕵️` lines — one
message, delivered in full to each group. Then the flip side: change the groupId to
`rewards-analytics` (same as the stats listener), restart, redeem a few times — now
each event reaches only ONE of the two. Explain both behaviors in one sentence each.
(Restore the different groupId when done, and note what `auto-offset-reset: earliest`
did the first time the new group connected.)

### 🔴 10. A second event, end to end: `MemberCreatedEvent`

**Where:** [`events/`](../src/main/java/com/learninglab/rewards/events),
[`MemberController.java`](../src/main/java/com/learninglab/rewards/web/MemberController.java)
(or better: introduce a small `MemberService`), config in
[`application.yml`](../src/main/resources/application.yml).

You've traced the redemption event; now build one yourself: a `MemberCreatedEvent`
record → published on `POST /api/members` to a new topic `rewards.members` → consumed
by a listener that logs a welcome line. Design decisions you must make (that's the
exercise): does `EventPublisher` grow a second method, or become generic? What's the
message key? Does `LoggingEventPublisher` handle it too, so Level 1 still works?

**Success:** creating a member shows publish + consume log lines for the new topic;
the app still boots and works with the default (Kafka-off) profile; both events keep
flowing.

### 🟢 11. Inspect the raw bytes

**Where:** a terminal, no code.

Use the console consumer from [`docs/KAFKA.md`](KAFKA.md) to dump
`rewards.redemptions` from the beginning. Add `--property print.key=true` to also see
each message's key.

**Success:** you can point at the key (a memberId) and the JSON value, and answer:
why do two redemptions by the same member always appear in the order they happened?

---

## Docker

### 🟢 12. Watch the layer cache work (and break)

**Where:** [`Dockerfile`](../Dockerfile), a terminal.

Run `docker build -t rewards-service:local .` twice — the second run is nearly instant
(every step says CACHED). Now edit a comment in `RedemptionService.java` and rebuild:
the `COPY src` step and everything after re-runs, but `dependency:go-offline` (the slow
download) is still CACHED. Finally add a dependency-less whitespace change to
`pom.xml` and rebuild: the download step re-runs.

**Success:** you can say which line invalidates which layers and why the Dockerfile
copies `pom.xml` before `src` — the cheap→volatile ordering rule.

### 🟡 13. Add a healthcheck to the `app` compose service

**Where:** [`docker-compose.yml`](../docker-compose.yml) — the `mysql` service already
has one to copy the shape from.

Give `app` a healthcheck hitting `http://localhost:8888/actuator/health` (hint: the
slim JRE image has no `curl`; options: `wget -qO- ...`, or use Java itself, or accept
installing curl in the Dockerfile — pick one and justify it). Give it a generous
`start_period` — Spring Boot needs time to boot.

**Success:** `docker compose up --build -d` then `docker compose ps` shows the app go
`(health: starting)` → `(healthy)`. Bonus: this is compose's version of the K8s
readiness probe you'll meet in Level 3.

---

## Kubernetes (needs Level 3 running — see [`docs/KUBERNETES.md`](KUBERNETES.md))

### 🟢 14. Scale up, scale down

**Where:** a terminal.

`kubectl scale deployment rewards-app --replicas=4 -n rewards-lab`, watch pods appear
with `kubectl get pods -n rewards-lab -w`, hit the API a few times, scale back to 2.

**Success:** you saw new pods pass readiness before serving, and can explain what you
did NOT have to configure (load balancer membership — the Service's label selector
handled it).

### 🟡 15. Break the liveness probe on purpose

**Where:** [`k8s/04-app.yaml`](../k8s/04-app.yaml)

Change the **liveness** probe's path to `/actuator/nope`, `kubectl apply -f
k8s/04-app.yaml`, and watch: `kubectl get pods -n rewards-lab -w` shows RESTARTS
climbing, eventually `CrashLoopBackOff`. Now the real skill — diagnose it like an
on-call engineer: `kubectl describe pod <name> -n rewards-lab` and find the Events
line saying the liveness probe returned 404. Fix the path, re-apply.

**Success:** you can quote the exact Events line that told you the cause, and explain
why the pods still showed READY 1/1 for a while (readiness was passing; liveness is
what restarts).

### 🟡 16. Change config, roll it out, prove it landed

**Where:** [`k8s/01-config.yaml`](../k8s/01-config.yaml), a terminal.

Add a harmless env var to the ConfigMap (e.g. `GREETING: "hello-from-configmap"` or
the DEBUG logging var from KUBERNETES.md). Then:

```bash
kubectl apply -f k8s/01-config.yaml
kubectl rollout restart deployment/rewards-app -n rewards-lab
kubectl exec -n rewards-lab deploy/rewards-app -- printenv | grep -i greeting
```

**Success:** `printenv` inside the container shows your value. Extra credit: run
`printenv` *before* the rollout restart too, and explain why applying the ConfigMap
alone wasn't enough (env vars are read at process start).

---

## Tests

### 🟡 17. A `@DataJpaTest` for `findAllWithDetails`

**Where:** new file
`src/test/java/com/learninglab/rewards/repository/RedemptionRepositoryTest.java` —
copy the setup style from
[`MemberRepositoryTest.java`](../src/test/java/com/learninglab/rewards/repository/MemberRepositoryTest.java).

Persist a member, a reward, and two redemptions; call `findAllWithDetails()`; assert
order (newest first) and that `getMember().getName()` works. `@DataJpaTest` boots only
the JPA slice against H2 — fast, no web layer.

**Success:** `./mvnw test` is green, and you understand why accessing the lazy
`member` didn't explode here (join fetch already loaded it — relate this to the N+1
demo).

### 🟡 18. Red → green: test the PLATINUM discount

**Where:** a new service test (model on
[`RedemptionFlowTest.java`](../src/test/java/com/learninglab/rewards/RedemptionFlowTest.java)).

TDD in miniature, using exercise 8's rule. Write the test FIRST on an unmodified
service: "PLATINUM member redeems a 900-point reward → 810 points deducted and
`pointsSpent == 810`." Run it. **Watch it fail** — a failing test proves the test can
fail. Then implement (or restore) the rule and watch it pass. Add the guard case: GOLD
still pays full price.

**Success:** you saw red before green, and both assertions pass in `./mvnw test`.

---

## Pagination & CORS (added with the pagination endpoint — do after Week 2)

### 🟢 19. Paginate a member's redemption history

**Where:** [`RedemptionRepository.java`](../src/main/java/com/learninglab/rewards/repository/RedemptionRepository.java)
and [`MemberController.java`](../src/main/java/com/learninglab/rewards/web/MemberController.java) —
model everything on the existing
[`RewardController.paged()`](../src/main/java/com/learninglab/rewards/web/RewardController.java).

`GET /api/members/{id}/redemptions` currently returns the full history — unbounded.
Make it paginated: change the repository method to
`Page<Redemption> findByMemberId(Long memberId, Pageable pageable)` (note: derived
queries accept a `Pageable` as the last parameter, and the `OrderBy` in the name can
go — sorting now arrives via `?sort=`), take a `Pageable` in the controller method
with a sensible `@PageableDefault(sort = "createdAt")`, and return a
`PagedModel<RedemptionDto>` via `Page.map`.

**Success:** redeem enough times to fill 2+ pages, then
`GET /api/members/1/redemptions?page=0&size=2&sort=createdAt,desc` shows 2 rows +
correct `totalElements`, and page 1 shows the rest. The console shows `limit`/offset
SQL plus the `count(*)`. Bonus question: this endpoint does N+1 queries per page
(lazy member/reward in the DTO mapping) — how would you fix it while KEEPING
pagination? (Hint: `@EntityGraph` or a `join fetch` with `countQuery`.)

### 🟡 20. Point the React lab at THIS service (CORS in action)

**Where:** the sibling repo `~/Documents/react-interview-lab` (its Rewards Store
capstone) + [`WebConfig.java`](../src/main/java/com/learninglab/rewards/config/WebConfig.java) here.

The React capstone uses stubbed JSON; swap its data source for
`http://localhost:8888/api/rewards` (start with the catalog page). Run both apps,
open the browser DevTools **Network** tab and find the `Access-Control-Allow-Origin`
response header — that's `WebConfig` letting the call through. Then the negative
proof: remove `http://localhost:5173` from `allowedOrigins`, restart, reload — read
the exact CORS error in the console. Put it back.

**Success:** the React catalog renders live data from this service; you've seen both
the allowing header and the blocked-by-CORS error, and can explain why the fix was
on the backend, in one sentence.

---

## 🎓 Graduation project: the Coupons feature

Do this last — it composes everything, with no step-by-step help. Spec'd the way a
real sprint ticket would be:

> **REWARDS-142 — Members can apply discount coupons to redemptions**
>
> *Background.* Marketing wants to issue coupon codes (e.g. `WELCOME10`) that reduce a
> redemption's point cost by a percentage. Codes have limited uses and can expire.
>
> **Acceptance criteria**
> 1. A `Coupon` entity exists: `code` (unique), `percentOff` (1–50),
>    `remainingUses` (≥ 0), `expiresOn` (date). Seeded with 2–3 examples in
>    [`DataSeeder`](../src/main/java/com/learninglab/rewards/config/DataSeeder.java).
> 2. `GET /api/coupons` lists active (unexpired, uses remaining) coupons.
> 3. `POST /api/redemptions` accepts an **optional** `couponCode`. Valid code → the
>    discounted cost is deducted and recorded in `pointsSpent`, and `remainingUses`
>    decrements **in the same transaction**.
> 4. Invalid, expired, or exhausted codes → **422** with a message saying which rule
>    failed. Unknown code → 404 or 422 — pick one and document why in a comment.
> 5. The `RedemptionEvent` gains an optional `couponCode` field; existing consumers
>    keep working (event evolution!). Both event publishers handle it; the app still
>    runs Kafka-off.
> 6. Request validation: `couponCode`, when present, is 3–20 characters.
> 7. Tests: a `@DataJpaTest` for the coupon lookup query; service tests for the happy
>    path AND at least two rejection rules (written failing-first).
>
> **Out of scope:** per-member usage limits, stacking multiple coupons, admin CRUD.
>
> **Definition of done:** `./mvnw test` green · new requests added to
> [`requests.http`](../requests.http) · works in Level 1 (H2, no Kafka) and Level 2
> (MySQL + Kafka, event visible in the console consumer) · deployed once to the local
> K8s cluster and exercised via `curl http://localhost:8888/api/coupons`.

Deliberately unspecified: layer placement of the discount logic, transaction
boundaries, how the service loads the coupon, concurrent last-use handling (hint:
you met `@Version` in exercise 6). Those decisions are the graduation.

When it's done, you haven't "studied Spring Boot" — you've shipped a feature through
entity, repository, service rules, validation, error handling, events, tests, and a
Kubernetes deployment. That's the sentence to say in the interview.
