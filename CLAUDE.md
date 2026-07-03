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
  EXERCISES.md has per-topic tasks + a graduation project (REWARDS-142, coupons).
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
  @ConditionalOnProperty), config (DataSeeder)
- `requests.http` — clickable API tour (IntelliJ); N+1 demo at GET /api/redemptions
  vs ?fast=true
- Profiles: default (H2) / mysql (localhost infra) / docker (container hostnames)

## Status / next steps

Built 2026-07-04. Verified: `./mvnw test` green (5 tests), full API smoke test on H2
(redeem, 422 rule, 400 validation, rollback). Levels 2 and 3 written but not yet
exercised end-to-end on this machine — first natural task: walk through Level 2
(docs/KAFKA.md hands-on), then Level 3 (docs/KUBERNETES.md). No git remote yet.
Future exercises noted in docs/START_HERE.md: Spring Security, Flyway, monitoring.
