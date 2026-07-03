# Kafka — Events, Topics, and Why the App Doesn't Care Who's Listening

This doc explains what Apache Kafka is, the problem it solves, and how this repo uses it
end to end: producing an event when a redemption happens, consuming it to build
`GET /api/stats`, and running the whole thing with Docker. Read this when you start
Level 2 (real MySQL + real Kafka) — the app works fine without Kafka, and the first
section explains why that's on purpose.

---

## The problem Kafka solves

Imagine this rewards service in production. A member redeems a reward. Now three other
teams want to know about it:

- **Analytics** wants to count redemptions per reward.
- **Email** wants to send "your Yoga Mat is on the way!"
- **Fraud** wants to check if someone redeemed 50 things in one minute.

The naive approach: `RedemptionService` calls all three systems directly.

```
redeem() → save to DB → call analytics → call email → call fraud → respond
```

That's bad for three reasons:

1. **Slow.** The member waits while we talk to three other systems.
2. **Fragile.** Email service down? The redemption fails. Points already deducted?
   Now you have a mess.
3. **Coupled.** Every new interested team means editing `RedemptionService`. The
   redemption code has to *know about* everyone who cares.

Kafka flips this around. The service does its job, then shouts one message into a log:

```
redeem() → save to DB → publish "RedemptionEvent" → respond   (done, fast)
```

Analytics, email, and fraud each read that log **on their own schedule, at their own
speed, independently**. If email is down for an hour, the messages wait; email catches
up later. `RedemptionService` never changes — it doesn't know or care who listens.

> **Interview:** "Kafka decouples producers from consumers in *time* (consumers can be
> down and catch up), in *space* (they don't know each other's addresses), and in
> *number* (add consumers without touching the producer)."

Look at [`src/main/java/com/learninglab/rewards/service/RedemptionService.java`](../src/main/java/com/learninglab/rewards/service/RedemptionService.java):
the last thing `redeem()` does is `eventPublisher.publish(...)`. That one line is this
entire story.

---

## Core concepts, in plain language

### Broker

The Kafka **server process**. It receives messages, stores them on disk, and hands them
to consumers. Real deployments run a cluster of brokers; this repo runs exactly one
(see the `kafka:` service in [`docker-compose.yml`](../docker-compose.yml)). One broker
is plenty for learning — the concepts are identical.

### Topic — an append-only log

A topic is a **named log of messages**. Ours is called `rewards.redemptions` (named in
[`application.yml`](../src/main/resources/application.yml) under `app.kafka.topic`).

The key mental shift from a traditional message queue: messages are **not deleted when
read**. They're appended to the end of the log and kept (for a configured retention
time, default 7 days). Reading a message doesn't remove it — it's more like a shared
diary than a mailbox. That's why ten different systems can each read *every* message.

### Partitions — and how keys give you ordering

A topic is split into **partitions** (numbered logs: partition 0, partition 1, ...).
Two reasons:

1. **Parallelism.** Different partitions can live on different brokers and be read by
   different consumers at once. Partitions are Kafka's unit of scaling.
2. **Ordering.** Kafka guarantees order **within one partition only** — not across the
   whole topic.

So how do you keep related messages in order? With the **key**. Messages with the same
key always land in the same partition (Kafka hashes the key to pick one). This repo
keys every event by `memberId` — see this line in
[`KafkaEventPublisher.java`](../src/main/java/com/learninglab/rewards/events/KafkaEventPublisher.java):

```java
String key = String.valueOf(event.memberId());
kafkaTemplate.send(topic, key, event)...
```

Result: all of member 1's redemptions arrive in the order they happened. Member 1's
events and member 2's events may interleave — and that's fine, nobody needs cross-member
ordering.

> **Interview:** "Kafka guarantees ordering per partition, and the message key
> determines the partition — so choose a key that groups the messages whose order
> matters (user ID, order ID, account ID)."

### Offsets — a bookmark, per consumer

Each message in a partition has a sequential number: its **offset** (0, 1, 2, ...).
A consumer just remembers "I've read up to offset 42" — a bookmark. Kafka stores that
bookmark for you (in an internal topic, funnily enough).

This is why consumers can crash and resume: restart, look up your bookmark, continue.
And it's why `auto-offset-reset` exists in
[`application-mysql.yml`](../src/main/resources/application-mysql.yml): it answers
"where does a **brand-new** consumer group with no bookmark start?" We use `earliest`
(read from the beginning) so our stats include events published before the listener
started.

### Producer and consumer

- **Producer** — writes messages to a topic. Ours:
  [`KafkaEventPublisher`](../src/main/java/com/learninglab/rewards/events/KafkaEventPublisher.java).
- **Consumer** — reads messages from a topic. Ours:
  [`RedemptionEventListener`](../src/main/java/com/learninglab/rewards/events/RedemptionEventListener.java).

In this repo both live in the same app so you can watch both ends in one console. In
real systems the consumer is usually a *different service* — that separation is the
whole point.

### Consumer groups — share the work, or get your own copy

The one Kafka concept interviewers always probe. A consumer declares a **group id**
(ours is `rewards-analytics`, set on the `@KafkaListener` annotation). The rule:

- Consumers in the **same group** *share* the topic — each message is delivered to
  **one** member of the group. Run 3 copies of your analytics service in group
  `rewards-analytics` and Kafka splits the partitions between them. That's
  **scale-out**.
- Consumers in **different groups** each get their **own full copy** of every message.
  Group `email-service` and group `fraud-detection` both see everything. That's
  **fan-out**.

Same topic, both behaviors, controlled by one string. (Exercise 🟡 in
[`docs/EXERCISES.md`](EXERCISES.md) has you add a second group and watch the fan-out
happen live.)

> **Interview:** "Same group = a queue (work sharing). Different groups = pub/sub
> (broadcast). Kafka gives you both with one mechanism. Also: more consumers than
> partitions in a group = the extras sit idle, since a partition goes to at most one
> consumer per group."

---

## How THIS repo wires it up

### The toggle: an interface + `@ConditionalOnProperty`

Open [`src/main/java/com/learninglab/rewards/events/EventPublisher.java`](../src/main/java/com/learninglab/rewards/events/EventPublisher.java).
It's a one-method interface. `RedemptionService` depends on **the interface** — it has
no idea whether Kafka exists.

Two implementations, and Spring picks one at startup based on `app.kafka.enabled`:

| Property value | Active bean | What `publish()` does |
|---|---|---|
| `false` (or missing) — the default | [`LoggingEventPublisher`](../src/main/java/com/learninglab/rewards/events/LoggingEventPublisher.java) | Logs `📣 (Kafka disabled — logging instead)` |
| `true` — set by the `mysql` and `docker` profiles | [`KafkaEventPublisher`](../src/main/java/com/learninglab/rewards/events/KafkaEventPublisher.java) | Sends the event to the real broker |

The selection happens through `@ConditionalOnProperty` on each class — "only create
this bean if the property has this value." Note `matchIfMissing = true` on the logging
one: that's why a fresh clone runs with **zero infrastructure**. No Kafka installed,
no problem — events just go to the console.

This isn't a lab trick; it's a pattern you'll use constantly: keep external systems
behind an interface, swap the implementation per environment. (Angular analogy: providing
a different service for an `InjectionToken` per environment.)

### The producer: async send

`KafkaEventPublisher.publish()` calls `kafkaTemplate.send(topic, key, event)`.
Two things to notice:

1. **`KafkaTemplate` is auto-configured.** We never construct a producer. Spring Boot
   reads `spring.kafka.*` from the active profile's yml and builds it. Same convention
   as `JdbcTemplate` for SQL.
2. **`send()` is asynchronous.** It returns a `CompletableFuture` immediately; the
   actual network send happens in the background. The HTTP response to the member does
   not wait for Kafka, and a Kafka hiccup does not fail the redemption — check the
   `whenComplete` callback: on failure we log an error, we don't throw. (Whether that's
   good enough is the "delivery semantics" section below.)

On success it logs the proof: `📤 Published to rewards.redemptions partition X offset Y`.

### The consumer: `@KafkaListener` → `/api/stats`

[`RedemptionEventListener`](../src/main/java/com/learninglab/rewards/events/RedemptionEventListener.java)
has one annotated method:

```java
@KafkaListener(topics = "${app.kafka.topic}", groupId = "rewards-analytics")
public void onRedemption(RedemptionEvent event) { ... }
```

Spring runs a background poller that fetches messages, deserializes the JSON back into
a `RedemptionEvent`, and calls this method per message. The listener keeps running
totals in memory (total redemptions, total points, counts per reward).

[`StatsController`](../src/main/java/com/learninglab/rewards/web/StatsController.java)
exposes those totals at `GET /api/stats`. So when the stats move after a redemption,
you have *proof* the message made the full round trip:
**service → broker → back into the app**. (StatsController also shows a neat trick:
`ObjectProvider<T>` = "inject this bean *if it exists*" — the listener bean doesn't
exist when Kafka is off, but the endpoint still answers with a friendly hint.)

### Serialization: how a Java record becomes bytes

Kafka moves **bytes**; it doesn't know what JSON or Java is. The `mysql` profile
([`application-mysql.yml`](../src/main/resources/application-mysql.yml)) configures the
translation:

- Producer: `StringSerializer` for the key, `JacksonJsonSerializer` for the value —
  our [`RedemptionEvent`](../src/main/java/com/learninglab/rewards/events/RedemptionEvent.java)
  record becomes a JSON string on the wire. (Why the `Jackson` prefix? Spring Boot 4
  moved to Jackson 3; spring-kafka's older plain `JsonSerializer` needs Jackson 2 and
  dies at startup with `ClassNotFoundException: com.fasterxml.jackson.databind.JavaType`
  — a dependency-migration bug this repo hit for real. If you see that error in the
  wild, you now know the story.)
- Consumer: the matching deserializers, plus two safety settings:
  `spring.json.trusted.packages` (only deserialize into classes from *our* package —
  a security measure, since class names travel in message headers) and
  `spring.json.value.default.type` (what class to build when no header says otherwise).

`RedemptionEvent` itself is worth a look: it's plain data — no JPA entities inside.
Events are frozen snapshots of "what happened", built to be read by other systems,
possibly years later.

---

## Hands-on: watch a message make the round trip

Prerequisite: Docker Desktop running. Everything below is copy-paste.

**1. Start the infrastructure (but not the app):**

```bash
cd ~/Documents/springboot-learning-lab
docker compose up -d mysql kafka
docker compose ps        # wait until mysql shows "healthy"
```

**2. Run the app on your machine with the `mysql` profile:**

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Watch the startup logs — you'll see Kafka consumer logs about joining group
`rewards-analytics` and being assigned partitions. That's your listener subscribing.

**3. Redeem a reward.** Open [`requests.http`](../requests.http) in IntelliJ and click
the ▶ next to the redemption request, or from a second terminal:

```bash
curl -X POST http://localhost:8888/api/redemptions \
  -H "Content-Type: application/json" \
  -d '{"memberId": 1, "rewardId": 5}'
```

**4. Watch the app console.** Three log lines tell the whole story, in order:

```
✅ Ashish Sharma redeemed Yoga Mat for 900 points          ← the business logic
📤 Published to rewards.redemptions partition 0 offset 0: ...  ← producer confirmed
📥 Consumed from Kafka: RedemptionEvent[...]               ← consumer received it
```

The message left your app, hit the broker, and came back in. Different threads, fully
decoupled — the 📤 confirmation often prints *after* the HTTP response was already sent.

**5. Check the stats the consumer built:**

```bash
curl http://localhost:8888/api/stats
```

```json
{"totalRedemptions":1,"totalPointsSpent":900,"redemptionsByReward":{"Yoga Mat":1}}
```

Redeem a few more times and watch the numbers climb.

**6. Now restart the app** (Ctrl+C, run again) and hit `/api/stats` after ~20 seconds.
Prediction time: the stats were in memory, and the group uses `auto-offset-reset:
earliest` — so they'll rebuild from the beginning, right? **No** (verified on this
machine): the group *has* a committed bookmark now, so it does **not** re-read old
messages — the stats come back as zeros while MySQL still shows every redemption.
`earliest` only decides where a group with NO bookmark starts. Getting this right is
exactly what separates "I read about Kafka" from "I ran Kafka" — and it's why real
analytics persist their state, or rebuild by resetting the group's offsets
(`kafka-consumer-groups.sh --reset-offsets`) or consuming with a brand-new group id
(exercise 9 shows that a new group DOES read history).

### Look inside the topic with the console consumer

Kafka ships command-line tools inside the container. This one prints every message on
the topic, from the beginning:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:29092 \
  --topic rewards.redemptions \
  --from-beginning
```

Leave it running, POST another redemption, and watch the raw JSON appear:

```json
{"redemptionId":2,"memberId":1,"memberName":"Ashish Sharma","rewardName":"Yoga Mat","pointsSpent":900,"occurredAt":"2026-07-04T..."}
```

This is the actual bytes-on-the-wire view — no Spring, no Java, just the log. Notice
you see *old* messages too: the log retains them; your app's consumer group simply
doesn't re-read past its bookmark. Ctrl+C to exit.

---

## The two-doors networking lesson (read before you hit the classic error)

Open [`docker-compose.yml`](../docker-compose.yml) and find these lines on the `kafka`
service:

```yaml
KAFKA_LISTENERS: INTERNAL://:19092,CONTROLLER://:9093,EXTERNAL://:29092
KAFKA_ADVERTISED_LISTENERS: INTERNAL://kafka:19092,EXTERNAL://localhost:29092
```

(Why 29092 instead of Kafka's default 9092? Same story as the app's port 8888:
developer machines often already run a Kafka on 9092 — this one does — and the
symptom is `bind: address already in use` the moment compose starts. Non-default
ports keep the lab from colliding with real work.)

Why does one broker need **two doors**? Because of a Kafka quirk: when a client
connects, the broker replies "here's the address to use for actual traffic" — the
**advertised** listener. If the broker advertises an address you can't reach, you get
the infamous, maddeningly vague error:

```
Connection to node -1 (localhost/127.0.0.1:29092) could not be established.
Broker may not be available.
```

Inside the compose network, `localhost` means "this container" — useless. From your
Mac, `kafka` isn't a resolvable hostname — also useless. So the broker opens two doors,
each advertising the address that works for that audience:

| Door | Advertised as | Who uses it | Which config |
|---|---|---|---|
| `:29092` (published to your Mac) | `localhost:29092` | The app running on **your machine** | `application-mysql.yml` → `bootstrap-servers: localhost:29092` |
| `:19092` (compose network only) | `kafka:19092` | The app running **inside compose** | `application-docker.yml` → `bootstrap-servers: kafka:19092` |

That's the only meaningful difference between the `mysql` and `docker` profiles — the
hostnames. Compare the two yml files side by side and confirm it.

> **Interview:** "The number one Kafka connectivity bug is misconfigured
> `advertised.listeners` — clients connect fine, then get redirected to an address they
> can't reach. Docker/Kubernetes setups need one listener per network the clients live
> in."

---

## Delivery semantics: how many times does a message arrive?

Three possible promises a messaging system can make:

- **At-most-once** — fire and forget. Fast, may lose messages.
- **At-least-once** — retry until acknowledged. Never loses, may **duplicate** (the
  ack got lost, so the producer resends — Kafka's practical default posture).
- **Exactly-once** — the holy grail; possible in Kafka within limits (idempotent
  producers + transactions), but expensive and often unnecessary.

The pragmatic industry answer: **at-least-once delivery + idempotent consumers**.
Design consumers so processing the same message twice is harmless (e.g., "set status
to SHIPPED" is safe to repeat; "add 900 points" is not — key it by `redemptionId` and
skip already-seen ids).

And this repo has a deliberate, documented flaw — find the comment in
[`RedemptionService.redeem()`](../src/main/java/com/learninglab/rewards/service/RedemptionService.java):
we publish the event **inside** the transaction, before the commit. Two failure modes:

1. Kafka is down → redemption commits, event never sent (the `whenComplete` just logs).
   A redemption analytics never hears about.
2. Publish succeeds, then the commit fails → the world hears about a redemption that
   never happened.

The production fix is the **outbox pattern**: inside the DB transaction, write the
event to an `outbox` table (so "business change + event" commit atomically). A separate
process reads the outbox and publishes to Kafka, retrying until it succeeds. The DB
transaction becomes the single source of truth; Kafka delivery becomes at-least-once
from there.

> **Interview:** "You can't atomically write to a database AND publish to Kafka — it's
> two systems, no shared transaction. The outbox pattern makes the DB commit the source
> of truth and replays events from it."

---

## Interview Q&A

**Q1. What is Kafka in one sentence?**
A distributed, durable, append-only log that lets producers publish events and any
number of consumers read them independently, at their own pace.

**Q2. How is Kafka different from a traditional message queue (RabbitMQ/ActiveMQ)?**
A queue deletes a message once consumed — one consumer gets it, then it's gone. Kafka
retains messages for a configured time regardless of who read them, so many independent
consumer groups can each read everything, and you can replay history. Kafka also scales
via partitions rather than competing consumers on one queue.

**Q3. What ordering guarantees does Kafka give?**
Order is guaranteed **within a partition only**. Messages with the same key go to the
same partition, so pick a key that groups the events whose relative order matters —
this repo keys by `memberId`.

**Q4. What's a consumer group?**
A set of consumers sharing one group id. Within a group, each partition is assigned to
exactly one consumer → the group shares the work (scaling). Different groups each
receive every message (fan-out/pub-sub). One mechanism, both patterns.

**Q5. What is an offset, and what does `auto-offset-reset: earliest` do?**
An offset is a message's position in a partition; a consumer group commits "read up to
offset N" as its bookmark. `auto-offset-reset` only applies when a group has **no**
committed offset yet: `earliest` starts from the beginning of the log, `latest` only
sees new messages.

**Q6. Can a redemption fail because Kafka is down in this app?**
No. `KafkaTemplate.send()` is async and the failure callback only logs
(see `KafkaEventPublisher`). The trade-off: the event can be silently lost — which is
why the outbox pattern exists.

**Q7. What happens if you run more consumers than partitions in one group?**
The extra consumers sit idle. A partition is consumed by at most one consumer per
group, so partition count is the ceiling on a group's parallelism.

**Q8. How do Java objects travel through Kafka?**
As bytes. Producer serializers turn key/value into bytes (here: String key, JSON
value via Spring's `JacksonJsonSerializer`); consumer deserializers reverse it. Config lives in
`application-mysql.yml`. Larger shops use Avro/Protobuf plus a schema registry so
producers and consumers can evolve the format without breaking each other.

**Q9. Explain at-least-once vs exactly-once.**
At-least-once: retry until acknowledged; duplicates possible; the practical default.
Exactly-once: Kafka can do it within a Kafka-to-Kafka pipeline (idempotent producer +
transactions), but end-to-end across a DB it's better to design idempotent consumers
and use the outbox pattern.

**Q10. Why does this app run fine with Kafka completely off?**
Business code depends on the `EventPublisher` interface, and `@ConditionalOnProperty`
picks the implementation at startup: `LoggingEventPublisher` when `app.kafka.enabled`
is false or missing, `KafkaEventPublisher` when true. Infrastructure behind an
interface, chosen by config — the same pattern keeps any external dependency optional.
