# Spring Boot Basics

What Spring actually is (a container that builds your objects for you), what Spring Boot
adds on top, and the small annotation vocabulary that makes every file in this repo
readable. Read this first, with the code open next to it — every section points at a
real file in `src/main/java/com/learninglab/rewards/`.

---

## 1. What Spring is: the container

Forget frameworks for a second. Here is the problem Spring solves.

A real app is a graph of objects. `RedemptionService` needs three repositories and an
`EventPublisher`. The controllers need the service. Somebody has to `new` all of these,
in the right order, and pass each one its dependencies. In a plain Java program, that
somebody is you, in `main()`, by hand.

Spring's core idea: **you don't build the object graph — the container does.**

- The **container** (also called the *application context*) is a big registry of objects
  that Spring creates and manages.
- Each managed object is called a **bean**. Boring word, simple meaning: "an object
  Spring created and holds on to."
- **Dependency injection (DI)** means: when Spring creates a bean, it looks at what the
  bean needs (its constructor parameters) and hands those in from the registry.

You already know this pattern. Angular does exactly the same thing: `@Injectable()`
services, constructor injection, one instance shared everywhere. Spring beans are
Angular services for the backend. Same idea, same benefits: loose coupling, easy
testing (inject a fake), one place to swap implementations.

See it live in `src/main/java/com/learninglab/rewards/service/RedemptionService.java`:

```java
public RedemptionService(MemberRepository memberRepository,
                         RewardRepository rewardRepository,
                         RedemptionRepository redemptionRepository,
                         EventPublisher eventPublisher) { ... }
```

Nowhere in this repo is there a `new RedemptionService(...)`. Search for it — you won't
find one. Spring sees the `@Service` annotation, sees the constructor, finds the four
dependencies among its beans, and wires it all up at startup.

Interview: "Inversion of Control" just means this — the framework calls your code and
builds your objects, instead of your code building everything.

## 2. What Spring Boot adds

Spring itself is old (2004) and, historically, painful to set up: XML files describing
every bean, a separate Tomcat server to install and deploy into, version conflicts
between libraries. Spring **Boot** (2014) is Spring plus three conveniences:

1. **Auto-configuration.** Boot looks at what's on your classpath and configures it
   with sensible defaults. This repo has the H2 database jar in `pom.xml` and no
   `spring.datasource.url` in `application.yml` — so Boot creates an in-memory H2
   database automatically. It sees Spring MVC → it starts a web server. It sees
   Hibernate → it sets up JPA. Convention over configuration.
2. **Starters.** One dependency pulls in everything for a capability. Open `pom.xml`:
   `spring-boot-starter-webmvc` alone gives you Spring MVC + Jackson (JSON) + embedded
   Tomcat. You never hunt for compatible versions of ten jars.
3. **Embedded server.** The app IS the server. Tomcat runs *inside* your jar as a
   library. `java -jar target/rewards-service-0.0.1-SNAPSHOT.jar` and you're serving
   HTTP on port 8888 (configured in application.yml; the 8080 default is taken on many machines). No server install, no deployment step. This is also what makes
   Docker/Kubernetes trivial — see the `Dockerfile`.

React-lab analogy: Spring Boot is to Spring what Vite+templates were to hand-rolled
webpack configs. Same underlying machinery, all the setup decisions made for you,
overridable when you care.

### Startup, in one paragraph

Open `src/main/java/com/learninglab/rewards/RewardsServiceApplication.java`. It's a
normal `main()`. `SpringApplication.run()` does three things: scans the package for
beans, builds and wires them (DI), and runs auto-configuration for everything on the
classpath. The comment block in that file is the map — it is genuinely the best place
to start reading this project.

**Try it yourself:**

```bash
./mvnw spring-boot:run
```

Read the startup log top to bottom. You can see the story: Tomcat starting on 8888,
Hibernate creating tables (`create table members ...`), the `DataSeeder` logging
"Seeded 4 members and 6 rewards". Then hit http://localhost:8888/api/members in a
browser.

## 3. The annotation vocabulary

Spring finds beans by scanning for annotations. There are only a handful, and they're
mostly the same thing with different names for readability:

| Annotation | Meaning | In this repo |
|---|---|---|
| `@Component` | "make this a bean" — the generic one | `config/DataSeeder.java`, both publishers in `events/` |
| `@Service` | a `@Component` that holds business logic | `service/RedemptionService.java` |
| `@RestController` | a `@Component` that handles HTTP and returns JSON | everything in `web/` |
| `@Configuration` | a class that *defines* beans via `@Bean` methods | part of `@SpringBootApplication` |
| `@Repository` | a `@Component` for data access | you rarely write it — Spring Data generates repository beans from the interfaces in `repository/` |

Interview: `@Service` vs `@Component` — functionally identical; the specialized names
document intent (and `@Repository` adds exception translation).

### `@SpringBootApplication` is three annotations

On `RewardsServiceApplication.java`:

- `@Configuration` — this class may define beans.
- `@ComponentScan` — scan `com.learninglab.rewards` and below for the annotations above.
- `@EnableAutoConfiguration` — the classpath magic from section 2.

Interview: beans outside the main class's package are NOT found by default — a classic
"why is my bean missing" bug.

### Constructor injection (the only injection you should use)

Every bean in this repo gets dependencies through its constructor, stored in `final`
fields. Look at any controller in `web/`. Note there is no `@Autowired` anywhere: with a
single constructor, Spring injects automatically.

Why constructor over field injection (`@Autowired` on a field)?

- `final` fields — the object is complete and immutable once constructed.
- You can `new` it in a plain unit test without Spring at all.
- Too many constructor params becomes visually painful — which is a *feature*: it tells
  you the class does too much.

Interview: "constructor injection over field injection" — say it, then give the
testability reason.

### The bean lifecycle: `@PostConstruct` and `@PreDestroy`

A bean's life: constructor runs → dependencies are set → **`@PostConstruct`** method
runs (the bean is fully wired — do warm-ups, sanity checks, cache pre-loads here) →
the bean serves for the app's lifetime → **`@PreDestroy`** runs at shutdown (release
resources). Why not do init work in the constructor? Because during the constructor
Spring may not have finished the surrounding setup (proxies!, other beans) — 
`@PostConstruct` is the "everything is ready" hook.

This repo needs startup work in one place — seeding demo data — and uses the other
common idiom for it: `config/DataSeeder.java` implements **`CommandLineRunner`**,
which Spring calls once after the whole application (not just one bean) is up. Rule of
thumb: `@PostConstruct` = per-bean init; `CommandLineRunner` = app-level startup task.

Interview: name the hooks in order (constructor → injection → `@PostConstruct` → …
→ `@PreDestroy`) and one real use for each.

### `@ConditionalOnProperty` — beans that exist only sometimes

This is the best DI demo in the repo. The business layer publishes an event after every
redemption, but it depends only on the **interface**
`events/EventPublisher.java`. There are two implementations:

- `events/LoggingEventPublisher.java` —
  `@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "false", matchIfMissing = true)`
  → this bean exists when Kafka is off (the default). It just logs.
- `events/KafkaEventPublisher.java` —
  `@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")`
  → this bean exists when the `mysql` or `docker` profile flips `app.kafka.enabled` to true.

So at startup exactly ONE `EventPublisher` bean exists, and
`RedemptionService` gets whichever it is — it cannot tell the difference and never
mentions Kafka. Swap "Kafka" for mail, SMS, a payment gateway: this
interface-plus-conditional-beans pattern is how Spring apps stay runnable on a laptop
with zero infrastructure.

Angular analogy: providing a different implementation for an `InjectionToken` depending
on the environment.

**Try it yourself:** run the app (default profile), redeem a reward (see
`requests.http`, the POST `/api/redemptions` request), and watch the console print
`📣 (Kafka disabled — logging instead) ...`. That line comes from
`LoggingEventPublisher` — proof of which bean won.

One more trick worth knowing: `web/StatsController.java` injects
`ObjectProvider<RedemptionEventListener>` — "give me this bean IF it exists" — because
the Kafka listener bean doesn't exist in the default profile, but the controller must
still start.

## 4. Configuration and profiles

Spring Boot reads `src/main/resources/application.yml` at startup. The rule set:

- `application.yml` — **always** loaded. The defaults. In this repo: no datasource
  (→ auto-configured H2), `show-sql: true`, Kafka off.
- `application-mysql.yml` — *additionally* loaded when the `mysql` profile is active.
  Its values **override** the defaults. Only the differences live there: a real MySQL
  URL, `ddl-auto: update`, Kafka on.
- `application-docker.yml` — same idea for running inside docker compose. Diff it
  against the mysql one: the only real change is hostnames (`localhost` → service
  names). That's a Docker lesson, not a Spring one.

Activate a profile at run time:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Angular analogy: `environment.ts` vs `environment.prod.ts` — except profiles switch at
**run** time, not build time. One jar, many environments. That is a big deal for
Docker/K8s: the same image runs everywhere, only config changes.

### Environment variables and relaxed binding

Every property can also come from an environment variable. Spring's **relaxed binding**
maps between naming styles automatically:

```
spring.jpa.show-sql   ←→   SPRING_JPA_SHOW_SQL
app.kafka.enabled     ←→   APP_KAFKA_ENABLED
```

Dots become underscores, everything uppercase. Env vars **beat** yml files. You can see
this used for real in `docker-compose.yml` (`SPRING_PROFILES_ACTIVE: docker`) and in
`k8s/01-config.yaml`. This is THE cloud configuration pattern: never rebuild the jar to
change config.

Also note `application.yml` has an `app:` section — `app.kafka.enabled`,
`app.kafka.topic`. That's **our own** namespace, not Spring's. You can invent
properties freely, and there are two ways to read them (an interview contrast):

- **`@Value("${app.kafka.topic}")`** — inject one value where needed. Fine for a
  single string; stringly-typed and scattered when a feature has several settings.
- **`@ConfigurationProperties`** — bind a whole subtree onto one typed object. See
  `events/AppKafkaProperties.java`: a record annotated
  `@ConfigurationProperties(prefix = "app.kafka")` (found via
  `@ConfigurationPropertiesScan` on the main class), injected into
  `KafkaEventPublisher` as a normal dependency. Typed, grouped, immutable,
  IDE-completable — the standard once you have 2+ related values.

Interview: property precedence (simplified) — command-line args > env vars >
profile-specific yml > application.yml > auto-config defaults. And "@Value vs
@ConfigurationProperties?" — one value vs a typed group; prefer the latter for
feature config.

## 5. Actuator: free ops endpoints

The `spring-boot-starter-actuator` dependency in `pom.xml` adds production endpoints
with no code written:

**Try it yourself** (app running):

```
GET http://localhost:8888/actuator/health
```

(It's the first request in `requests.http`.) You get `{"status":"UP"}` plus details —
including whether the database connection works, because auto-configuration noticed you
have a DataSource and added a DB health check automatically.

Why care? Because machines call this. The Kubernetes probes in `k8s/04-app.yaml` hit
`/actuator/health` to decide "may I send this pod traffic?" (readiness) and "should I
restart it?" (liveness). (Actuator can also expose dedicated
`/actuator/health/readiness` and `/liveness` groups — the production refinement, so
the two questions can get different answers.) Actuator is the reason a Spring Boot
app is Kubernetes-ready out of the box. `application.yml` controls which endpoints are exposed
(`management.endpoints.web.exposure.include: health,info,metrics`).

## 6. The 3-layer architecture

Every Spring backend you will ever read has this shape. Memorize the picture using this
repo's files:

```
HTTP request
    │
    ▼
web/         RedemptionController.java     speaks HTTP
             — parses JSON, validates (@Valid), returns DTOs + status codes
             — NO business rules ("a controller never ifs about points")
    │
    ▼
service/     RedemptionService.java        speaks BUSINESS
             — rules (enough points? in stock?), orchestration
             — @Transactional boundaries live here
    │
    ▼
repository/  MemberRepository.java etc.    speaks DATABASE
             — interfaces only! Spring Data writes the implementation
    │
    ▼
domain/      Member.java, Reward.java...   the ENTITIES
             — mapped to tables by Hibernate, carry their own behavior
               (Member.spendPoints, Reward.decrementStock)
```

Angular analogy: component → service → HttpClient. Same discipline, same reason —
each layer is replaceable and testable alone.

Two supporting casts:

- `web/dto/` — the JSON shapes of the API, kept separate from entities.
  `web/dto/MemberDto.java` explains why (lazy-loading explosions, stable API contract,
  no leaking internals).
- `web/GlobalExceptionHandler.java` — one class that converts exceptions from any layer
  into proper HTTP responses (404/422/400). Services throw meaningful exceptions and
  never think about HTTP.

Note a pragmatic exception to the pattern: simple reads (like `GET /api/rewards` in
`web/RewardController.java`) call the repository directly — no service, because there
are no rules to enforce. Layers are for a reason, not for ceremony.

The full walkthrough of one request through all layers:
`docs/HOW_THE_APP_WORKS.md`.

---

## 7. Two modern topics interviewers love

### CORS — why the browser blocks your frontend, and why the backend fixes it

The moment a React/Angular app on `http://localhost:5173` calls this API on
`http://localhost:8888`, the **browser** blocks the response — different port =
different origin = cross-origin. The fix always lives on the **backend**: it must
answer with an `Access-Control-Allow-Origin` header telling the browser that origin
is welcome. This repo does it in `config/WebConfig.java` (a `WebMvcConfigurer` —
also the general pattern for customizing Spring MVC), allowing the sibling React
lab's dev server to call this service. The full story — preflight `OPTIONS`
requests included — is in that file's 📖 comment. Three things to say in an
interview: browser-enforced (curl/Postman don't care), backend-fixed, and
port counts as origin.

### Virtual threads — Java 21's answer to "how do we scale blocking code?"

Classic Tomcat: a pool of ~200 heavyweight platform threads; a request that blocks
on the database occupies one the whole time, and under load requests queue. Java
21's **virtual threads** are cheap (millions are fine) and don't waste an OS thread
while blocked — so plain, readable, blocking code (like this whole repo) scales the
way async/reactive code used to be needed for. In Spring Boot it's ONE config line:
`spring.threads.virtual.enabled: true` — already sitting in
[`application.yml`](../src/main/resources/application.yml), commented out, with a
teaching note. Uncomment, restart, and the app behaves identically (that's the
point). Interview one-liner: *"virtual threads give reactive-level scalability while
keeping the simple thread-per-request programming model."*

---

## Interview questions

**1. What is dependency injection and why use it?**
The container builds objects and passes in their dependencies, instead of objects
constructing their own. Benefits: loose coupling to interfaces, swap implementations
via config (see `EventPublisher`), and unit tests can inject mocks.

**2. What does `@SpringBootApplication` do?**
It's `@Configuration` + `@ComponentScan` + `@EnableAutoConfiguration`. Scans the
current package downward for beans, and auto-configures whatever is on the classpath.

**3. How does Spring Boot auto-configuration work?**
Conditional configuration classes shipped with Boot check the classpath and existing
beans (`@ConditionalOnClass`, `@ConditionalOnMissingBean`...). H2 driver present + no
DataSource defined → Boot creates one. Your own config always wins because Boot's
backs off when a bean already exists.

**4. Difference between `@Component`, `@Service`, `@Repository`, `@Controller`?**
All create beans; the names document the layer. `@Repository` adds persistence
exception translation; `@RestController` = `@Controller` + `@ResponseBody` (return
values become the response body).

**5. Constructor vs field injection?**
Constructor: enables `final` fields, guarantees a fully-initialized object, works in
plain unit tests without Spring. Field injection hides dependencies and needs
reflection to test. Single constructor needs no `@Autowired`.

**6. What is a Spring profile?**
A named set of configuration (and optionally beans) activated at run time, e.g.
`application-mysql.yml` loads on top of `application.yml` when `mysql` is active.
Same artifact, different environments.

**7. What's the default bean scope? Is that a problem for concurrency?**
Singleton — one instance shared by all requests. Fine as long as beans are stateless
(all of this repo's services/controllers are: only `final` dependencies, no mutable
request state). Other scopes exist (prototype, request, session) but are rare.

**8. How do you externalize configuration?**
`application.yml` for defaults, profile files for per-environment diffs, environment
variables/command-line args for deployment overrides (relaxed binding:
`app.kafka.enabled` ↔ `APP_KAFKA_ENABLED`). Precedence: args > env > profile yml >
default yml.

**9. What is the Actuator and why does Kubernetes care?**
Production endpoints (health, info, metrics) added by a starter. K8s
readiness/liveness probes call `/actuator/health/*` to route traffic and restart dead
pods — see `k8s/04-app.yaml`.

**10. Why an embedded server instead of deploying a WAR to Tomcat?**
The app is self-contained: `java -jar` runs it anywhere with a JRE, versions of app and
server travel together, and containerization becomes trivial. WAR deployment survives
mainly in legacy enterprises.

**11. `@Value` vs `@ConfigurationProperties`?**
`@Value` injects one property; `@ConfigurationProperties` binds a whole prefix onto a
typed (ideally immutable — record) object. Prefer the latter for grouped feature
config — see `events/AppKafkaProperties.java`.

**12. A browser app gets a CORS error calling your API — whose bug is it and what's
the fix?** No one's code is "wrong": the browser blocks cross-origin reads by design.
The backend must allow the frontend's origin (`Access-Control-Allow-Origin`); in
Spring, CORS rules via `WebMvcConfigurer.addCorsMappings` (`config/WebConfig.java`)
or `@CrossOrigin`. curl/Postman bypass it — it's browser-enforced.

**13. What do virtual threads change for a Spring Boot app?**
With `spring.threads.virtual.enabled=true`, each request runs on a cheap JVM-managed
thread that doesn't hold an OS thread while blocking — thread-pool exhaustion under
I/O-heavy load largely disappears, with zero code changes. It removes most (not all)
of the case for rewriting blocking apps reactively.

**14. `@PostConstruct` vs `CommandLineRunner`?**
Both run "at startup": `@PostConstruct` per bean, right after that bean's wiring;
`CommandLineRunner` once, after the entire application is ready (how
`config/DataSeeder.java` seeds demo data).
