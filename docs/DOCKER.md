# 🐳 Docker — containers, images, and this repo's setup

What Docker is, why every backend team uses it, and how this repo uses it to give
you a real MySQL and Kafka without installing either. Read this at the start of
Week 3 (Level 2 in the README), together with the heavily commented
[`Dockerfile`](../Dockerfile) and [`docker-compose.yml`](../docker-compose.yml).

## Step 0 — installing Docker Desktop (the one-time setup)

Docker Desktop is the only thing you install for Level 2 — MySQL and Kafka then run
*through* it, never *on* your machine.

1. Download it from https://www.docker.com/products/docker-desktop/ (pick Apple
   Silicon or Intel to match your Mac; Windows/Linux installers exist too).
2. Open the `.dmg`, drag Docker into Applications, launch it, accept the prompts.
   Wait for the whale icon in the menu bar to stop animating — that means the
   Docker **engine** (a small Linux VM that actually runs your containers) is up.
3. Verify with two commands — they fail for two *different* reasons, and telling
   them apart will save you an hour someday:

```bash
docker --version   # proves the CLI is installed  → "Docker version 27…"
docker info        # proves the ENGINE is running → lots of output, no error
```

If `docker info` says "Cannot connect to the Docker daemon", the Docker Desktop
*application* isn't running — start it. (The #1 beginner trap: an installed CLI
doesn't mean the engine is on. The terminal command is just a remote control; the
whale is the machine.)

## The problem Docker solves

"Works on my machine" — different OS, different MySQL version, different config.
A **container** packages a process WITH its entire environment (OS libraries,
runtime, config) so it runs identically on your Mac, a teammate's Windows laptop,
and a Linux server in production. That's why this repo can say "run
`docker compose up -d mysql kafka`" and know it works for everyone.

Containers are NOT virtual machines: they share your machine's OS kernel, start in
milliseconds, and cost megabytes instead of gigabytes. Interview: "containers
virtualize the OS; VMs virtualize the hardware."

## The three words that matter

- **Image** — the frozen blueprint: a filesystem snapshot + a start command.
  Built once, shared via a **registry** (Docker Hub is npm-for-images — `mysql:8.4`
  and `apache/kafka:3.9.0` in our compose file come from there).
- **Container** — a RUNNING copy of an image. Disposable by design: stop it,
  delete it, start a fresh one. Ten containers can run from one image.
- **Volume** — persistent storage that OUTLIVES containers. Our `mysql-data`
  volume is why your MySQL data survives `docker compose down`.

## The Dockerfile — how OUR app becomes an image

Open [`Dockerfile`](../Dockerfile) — it's fully commented. The shape to remember:

```
Stage 1 (build):  JDK + Maven image → compile → fat jar
Stage 2 (ship):   slim JRE image ← copy ONLY the jar
```

Two ideas worth internalizing:

1. **Multi-stage builds** — the shipped image contains a JRE and `app.jar`,
   nothing else. No Maven, no source code, no build cache. Smaller, faster to
   ship, less to attack. Interview: "how do you keep Java images small?" — this.
2. **Layer caching** — every Dockerfile line creates a cached layer, and a line's
   cache survives as long as nothing ABOVE it changed. That's why `pom.xml` is
   copied (and dependencies downloaded) BEFORE `src/` is copied: edit your code
   and rebuild — the slow dependency download is skipped. Try it:

```bash
docker build -t rewards-service:local .   # first build: slow (downloads everything)
docker build -t rewards-service:local .   # again, no changes: all "CACHED", ~1s
# now edit any file in src/ and build again: compile reruns, downloads DON'T
```

## Compose — several containers as one system

`docker compose up` reads [`docker-compose.yml`](../docker-compose.yml) and starts
MySQL, Kafka, and (optionally) the app on a **private network** where containers
reach each other **by service name**. This is the detail that bites every
beginner, so once more:

> Inside a container, `localhost` means THE CONTAINER ITSELF. The app-in-Docker
> reaches MySQL at `mysql:3306`, not `localhost:3306`. From YOUR machine
> (outside), it's the reverse — you use `localhost:3306`, which works only because
> the compose file **publishes** the port (`ports: "3306:3306"`).

That's also why there are two Spring profiles: `mysql` (app on your machine →
`localhost`) and `docker` (app in a container → service names). Compare
`application-mysql.yml` and `application-docker.yml` — the hostnames are the ONLY
real difference.

## The commands you'll actually use

| Command | What it does |
|---|---|
| `docker compose up -d mysql kafka` | start just the infrastructure, in the background |
| `docker compose up --build` | build the app image + start everything |
| `docker compose ps` | what's running, ports, health |
| `docker compose logs -f app` | follow a service's logs (Ctrl+C to stop watching) |
| `docker compose exec mysql mysql -urewards -prewards rewards` | open a MySQL shell inside the container |
| `docker compose down` | stop and remove the containers (volumes survive) |
| `docker compose down -v` | …and wipe the volumes too (fresh MySQL next time) |
| `docker images` / `docker ps` | list images / running containers |

## Try it — the 10-minute tour

```bash
docker compose up -d mysql kafka      # 1. infrastructure up
docker compose ps                     # 2. wait until mysql shows (healthy)
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql   # 3. app against real infra
# 4. redeem something (requests.http), then:
docker compose exec mysql mysql -urewards -prewards rewards
mysql> SHOW TABLES;                   -- the tables Hibernate created
mysql> SELECT * FROM redemptions;    -- your redemption, in real MySQL
mysql> exit
# 5. stop the app (Ctrl+C), start it again — data still there (compare Level 1!)
docker compose down                   # 6. done for the day (data kept)
```

## Where Docker ends and Kubernetes begins

Compose runs containers on ONE machine and restarts nothing automatically.
Production needs many machines, self-healing, scaling, rolling updates — that's
[`KUBERNETES.md`](KUBERNETES.md), and the mental bridge is short: a K8s Deployment
≈ a compose service with a supervisor, a K8s Service ≈ the compose network's DNS
name, made stable.

Interview: "Docker packages and runs containers; Kubernetes orchestrates them
across a fleet."
