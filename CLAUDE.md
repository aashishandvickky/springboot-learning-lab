# CLAUDE.md

Context for Claude Code sessions in this repository.

## What this is

A self-contained **Spring Boot learning lab** built for Ashish (experienced Java/Angular
dev, learning modern backend: Spring Boot, Hibernate/JPA, Maven, MySQL, Kafka, Docker,
Kubernetes). Companion to his React lab (`~/Documents/react-interview-lab`). Goal:
learn through a practical running app with heavily commented code and plain-language
docs. Anyone should be able to clone and run it easily.

## How to work in this repo

- **Every class has a 📖 teaching comment block** (Beginner's Map style). Keep that
  pattern for anything new: explain what/why in easy language, mark interview-relevant
  points as "Interview:", cross-reference docs/.
- **Docs live in `docs/`** — beginner tone, "try it yourself" commands, real file
  references. START_HERE.md is the learning path; GLOSSARY.md the jargon buster;
  EXERCISES.md has per-topic tasks + a graduation project (REWARDS-142, coupons);
  HOW_THIS_WAS_BUILT.md is the from-scratch build story with per-stage "🔍 See it
  happen" observation sections; OBSERVE_AND_LEARN.md is the 23-test manual
  observation workbook (DO/OBSERVE/LEARN); FILE_MAP.md maps every file's purpose.
  Keep all three updated when files/endpoints/behavior change.
- **The 3-level design is sacred**: Level 1 must always run with ONLY Java (H2
  in-memory, Kafka off via `app.kafka.enabled=false` → LoggingEventPublisher).
  Never add a hard dependency on Docker/MySQL/Kafka to the default profile.
- **Port 8888**, not 8080 — Ashish's machine has corporate services on 8080–8090.
- Stack: Java 21, Spring Boot 4.1 (note: modular test starters — @DataJpaTest is in
  `org.springframework.boot.data.jpa.test.autoconfigure`), Maven via ./mvnw (no local
  Maven), MySQL 8.4 + apache/kafka 3.9 via docker-compose, K8s manifests in k8s/
  (numbered apply order, Docker Desktop Kubernetes, image `rewards-service:local`).

## Commands

```bash
./mvnw spring-boot:run                                    # Level 1: H2, Kafka off
./mvnw test                                               # integration + slice tests
docker compose up -d mysql kafka                          # Level 2 infra
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql   # Level 2 app
docker build -t rewards-service:local . && kubectl apply -f k8s/   # Level 3
```

## Layout

- `src/main/java/com/learninglab/rewards/` — domain (JPA entities), repository
  (Spring Data), service (rules + @Transactional), web (REST + DTOs + ProblemDetail
  errors), events (EventPublisher interface; Kafka + logging impls via
  @ConditionalOnProperty), config (DataSeeder + WebConfig/CORS)
- `requests.http` — clickable API tour (IntelliJ); N+1 demo at GET /api/redemptions
  vs ?fast=true
- Profiles: default (H2) / mysql (localhost infra) / docker (container hostnames)

## Status / next steps

Built 2026-07-04, heavily extended same day. Verified: `./mvnw test` green (5 tests);
full API smoke on H2 (redeem, 422 rule, 400 validation, rollback, pagination, CORS,
PUT/points idempotency pair); **Level 2 verified end-to-end on this machine** (compose
mysql+kafka, mysql profile, write practice, Kafka round trip, restart persistence).
Two Level 2 first-run fixes now baked in: Kafka host port 29092 (9092 is taken by a
corporate broker on this machine) and JacksonJson(De)Serializer (Boot 4 = Jackson 3;
the plain Json* classes crash). Level 3 (K8s) still never run — next natural task
(docs/KUBERNETES.md; Docker Desktop K8s not yet enabled). Remote:
https://github.com/aashishandvickky/springboot-learning-lab (public). Future
exercises noted in docs/START_HERE.md: Spring Security, Flyway, monitoring, OpenAPI,
DevTools.
