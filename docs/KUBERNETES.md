# Kubernetes — Running the Whole System, Self-Healing Included

This doc explains what Kubernetes (K8s) is, maps every building block to a real file in
this repo's [`k8s/`](../k8s) folder, and walks you through running the rewards service
on the Kubernetes that ships with Docker Desktop — including the demo where you kill a
pod and watch it come back. Read this in Level 3, after Docker and the compose setup
feel comfortable.

---

## The problem Kubernetes solves

Docker Compose was great: one file, one command, the whole system runs. But compose
answers only "start these containers **on this one machine**." Production asks harder
questions:

- The app container crashed at 3am. **Who restarts it?**
- Black Friday traffic — we need 10 copies of the app, not 2. **Who starts them, and
  who spreads requests across them?**
- One of our 40 servers died. **Who moves its containers to healthy servers?**
- We're deploying a new version. **Who swaps containers one by one so users never see
  downtime?**

Kubernetes' answer to all four: **you declare the destination, K8s does the driving.**
You never say "start a container" — you say "there should always be 2 healthy copies of
`rewards-service:local` behind one address", and K8s continuously works to make reality
match. Container dies → replaced. Node dies → rescheduled elsewhere. You edit
"2 copies" to "10" → 8 more appear.

A fair one-liner: **"Docker Compose for a datacenter, with a thermostat."** A
thermostat doesn't turn the heater on once; it watches the temperature forever and
corrects drift. K8s does that for containers. (This "declare desired state, let the
system reconcile" idea is the single most interview-quotable thing about Kubernetes.)

> **Interview:** "Kubernetes is a container orchestrator: it schedules containers
> across a cluster of machines and continuously reconciles actual state with the
> desired state you declared in YAML."

---

## The building blocks — mapped to this repo's files

The [`k8s/`](../k8s) folder is numbered in apply order. Each file introduces concepts;
all of them are heavily commented — read the YAML alongside this table.

| Concept | What it is (plain language) | Where in this repo |
|---|---|---|
| **Namespace** | A folder inside the cluster. Groups everything so one command deletes it all. | [`k8s/00-namespace.yaml`](../k8s/00-namespace.yaml) → `rewards-lab` |
| **ConfigMap** | Plain-text settings stored in the cluster, injected into containers as env vars. Same image, different config per environment. | [`k8s/01-config.yaml`](../k8s/01-config.yaml) → `SPRING_PROFILES_ACTIVE`, DB URL, Kafka address |
| **Secret** | Like a ConfigMap but for sensitive values. Base64-encoded — *encoded, not encrypted*; real clusters add encryption or external vaults. | [`k8s/01-config.yaml`](../k8s/01-config.yaml) → DB username/password |
| **Pod** | The smallest deployable unit: one (usually) container plus its network identity. Pods are *cattle*: they die, get replaced, and their IPs change. You almost never create pods directly. | Created *for* you by the Deployments below |
| **Deployment** | "Keep N copies of this pod template running, always." The thermostat. Also handles rolling updates. | [`k8s/04-app.yaml`](../k8s/04-app.yaml) (`replicas: 2`), [`k8s/02-mysql.yaml`](../k8s/02-mysql.yaml), [`k8s/03-kafka.yaml`](../k8s/03-kafka.yaml) |
| **Service** | A stable DNS name + built-in load balancer in front of ever-changing pods. The app connects to `mysql:3306` and `kafka:9092` — those are Service names, exactly like compose service names. | Bottom of files 02, 03, 04 |
| **PVC** (PersistentVolumeClaim) | "I need 1Gi of disk that survives pod restarts." Pods are disposable; volumes are where state lives. | [`k8s/02-mysql.yaml`](../k8s/02-mysql.yaml) → `mysql-data` |
| **Probes** | K8s health checks. **Readiness** = "may I send this pod traffic?" (not ready → removed from the Service). **Liveness** = "is it hung?" (failing → container restarted). Both hit Spring Actuator's `/actuator/health` — this is why actuator is in [`pom.xml`](../pom.xml). | [`k8s/04-app.yaml`](../k8s/04-app.yaml) |
| **Resources** | `requests` = "I need this much to run" (used to pick a node); `limits` = "never let me exceed this." How K8s packs many apps onto few machines safely. | [`k8s/04-app.yaml`](../k8s/04-app.yaml) → 250m CPU, 512–768Mi memory |

How the pieces find each other: Deployments stamp pods with **labels**
(`app: rewards-app`), and Services **select** pods by those labels. That
loose label-matching — not hardcoded names — is the glue everywhere in K8s.

> **Interview:** "A Service gives pods a stable virtual IP and DNS name and load
> balances across whatever pods currently match its label selector. Pods come and go;
> the Service name never changes."

---

## Hands-on: the full walkthrough on Docker Desktop

There is nothing new to install for this level: Docker Desktop (installed for
Level 2 — see [`DOCKER.md`](DOCKER.md) Step 0) **bundles both** a real single-node
Kubernetes cluster and the `kubectl` command-line tool. The cluster is just
switched off by default. (Check: `kubectl version --client` — if it answers, you
already have the CLI.)

### Step 0: Enable Kubernetes in Docker Desktop

1. Open **Docker Desktop**.
2. Click the **gear icon** (Settings), then **Kubernetes** in the left sidebar.
3. Check **Enable Kubernetes** and click **Apply & Restart**.
4. Wait a few minutes — the first enable downloads cluster images. You're done when
   the Kubernetes whale/wheel icon in the bottom status bar turns green.

Verify from a terminal that `kubectl` is talking to *this* cluster:

```bash
kubectl config current-context
```

It must print `docker-desktop`. (If it prints something else — say a work cluster! —
switch with `kubectl config use-context docker-desktop` before going further. Applying
lab manifests to the wrong cluster is a classic oops.)

Sanity check:

```bash
kubectl get nodes
# NAME             STATUS   ROLES           AGE   VERSION
# docker-desktop   Ready    control-plane   ...   ...
```

One node — your machine is both the whole cluster and the control plane. Fine for
learning; the commands are identical on a 500-node cluster.

### Step 1: Build the app image

K8s runs **images**, so build one from the [`Dockerfile`](../Dockerfile):

```bash
cd ~/Documents/springboot-learning-lab
docker build -t rewards-service:local .
```

The tag `rewards-service:local` matches the `image:` line in
[`k8s/04-app.yaml`](../k8s/04-app.yaml). That file also sets `imagePullPolicy: Never` —
"don't try to download this image, use the local one." This works on Docker Desktop
because the cluster shares your machine's Docker images. Real clusters can't see your
laptop — they pull from a registry (Docker Hub, ECR, GCR). More in "what we
simplified" below.

Also: if you still have the compose stack running, stop it first so port 8888 and
3306 are free:

```bash
docker compose down
```

### Step 2: Apply the manifests

```bash
kubectl apply -f k8s/
```

`kubectl` applies the files alphabetically — that's why they're numbered. You'll see
each object confirmed: namespace, configmap, secret, PVC, deployments, services.

### Step 3: Watch it come up

```bash
kubectl get pods -n rewards-lab -w
```

(`-n rewards-lab` = look in our namespace; `-w` = watch live.) You'll see the story
unfold: pods go `Pending` → `ContainerCreating` → `Running`, and the app pods' READY
column flips `0/1` → `1/1` only once the **readiness probe** starts passing (the app
needs ~20 seconds to boot, connect to MySQL, and join Kafka). Expect:

```
NAME                           READY   STATUS    RESTARTS   AGE
kafka-...                      1/1     Running   0          90s
mysql-...                      1/1     Running   0          90s
rewards-app-...-abc12          1/1     Running   0          90s
rewards-app-...-def34          1/1     Running   0          90s
```

Two `rewards-app` pods — that's `replicas: 2` from
[`k8s/04-app.yaml`](../k8s/04-app.yaml). Ctrl+C to stop watching.

If an app pod restarts once or twice on first boot, don't panic: it likely raced MySQL
and got restarted by its probe — self-healing already doing its job.

### Step 4: Hit the API

The `rewards-app` Service is `type: LoadBalancer`; on Docker Desktop that publishes it
on localhost:

```bash
curl http://localhost:8888/api/members
```

Or open http://localhost:8888/api/members in your browser. Full app, two replicas,
Kafka and MySQL — all inside the cluster. Every request in
[`requests.http`](../requests.http) works now, including `GET /api/stats` after a
redemption.

### Step 5: THE demo — kill a pod, watch Kubernetes heal

This is the moment K8s clicks. In one terminal, keep the API busy:

```bash
while true; do curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8888/api/members; sleep 1; done
```

In a second terminal, list the app pods and delete one (pick either name):

```bash
kubectl get pods -n rewards-lab
kubectl delete pod rewards-app-<paste-one-pod-name> -n rewards-lab
kubectl get pods -n rewards-lab -w
```

Watch both terminals:

- The curl loop keeps printing `200` — the Service instantly stopped routing to the
  dead pod and sent everything to the survivor. **No downtime.**
- In the watch, a **brand-new pod appears within seconds**, with a new name and
  suffix. The Deployment noticed "desired: 2, actual: 1" and fixed it. Nobody paged an
  engineer.

You just deleted a "server" in production and nothing happened. That's the pitch.

> **Interview:** "Deleting a pod isn't an outage — the Deployment's ReplicaSet
> reconciles back to the desired replica count, and the Service only routes to pods
> passing their readiness probe."

### Step 6: Scale up (and down)

```bash
kubectl scale deployment rewards-app --replicas=3 -n rewards-lab
kubectl get pods -n rewards-lab
```

A third pod appears and starts taking traffic once ready. Scale back:

```bash
kubectl scale deployment rewards-app --replicas=2 -n rewards-lab
```

One pod is terminated gracefully. Note what you did NOT do: touch a load balancer,
edit nginx config, tell the other pods anything. Declare the number; done.

### Step 7: Read the logs

Logs from all pods of the deployment (follow mode):

```bash
kubectl logs -f deployment/rewards-app -n rewards-lab
```

Now POST a redemption and watch for the `📤` / `📥` lines from
[`docs/KAFKA.md`](KAFKA.md) — same app, now inside a cluster. To follow **one** pod
instead: `kubectl logs -f <pod-name> -n rewards-lab`. Repeat some API calls and notice
requests landing on different pods — that's the Service load balancing.

### Step 8: Change config without changing the image

The pods get their settings from the ConfigMap
([`k8s/01-config.yaml`](../k8s/01-config.yaml)). Change a value — say, turn up our
package's logging. Add this line under `data:` in `01-config.yaml`:

```yaml
  LOGGING_LEVEL_COM_LEARNINGLAB_REWARDS: "DEBUG"
```

(Spring's *relaxed binding* maps that env var onto the
`logging.level.com.learninglab.rewards` property from
[`application.yml`](../src/main/resources/application.yml).) Then:

```bash
kubectl apply -f k8s/01-config.yaml
kubectl rollout restart deployment/rewards-app -n rewards-lab
kubectl get pods -n rewards-lab -w
```

Watch the **rolling restart**: a new pod starts, becomes ready, *then* an old one is
terminated — repeat. Traffic never dropped. Env vars are read at process start, which
is why the restart is needed. Same image, new behavior: config lives in the cluster,
not in the jar.

### Step 9: Clean up

Everything lives in one namespace, so one command removes it all:

```bash
kubectl delete namespace rewards-lab
```

(Deployments, services, pods, config, the PVC — gone.) Docker Desktop's cluster keeps
running; disable it in settings if you want the resources back.

---

## kubectl cheat sheet

| Command | What it does |
|---|---|
| `kubectl get pods -n rewards-lab` | List pods (add `-w` to watch live, `-o wide` for node/IP) |
| `kubectl get all -n rewards-lab` | Everything in the namespace at a glance |
| `kubectl describe pod <name> -n rewards-lab` | Full detail + the **Events** section — your #1 debugging tool |
| `kubectl logs -f <pod> -n rewards-lab` | Follow a pod's logs (`deployment/rewards-app` for the whole deployment) |
| `kubectl exec -it <pod> -n rewards-lab -- sh` | Shell *inside* a running container |
| `kubectl apply -f k8s/` | Create/update everything from the YAML files |
| `kubectl delete pod <name> -n rewards-lab` | Kill a pod (and watch it come back) |
| `kubectl scale deployment rewards-app --replicas=N -n rewards-lab` | Change the desired copy count |
| `kubectl rollout restart deployment/rewards-app -n rewards-lab` | Rolling restart (e.g., after a config change) |
| `kubectl rollout status deployment/rewards-app -n rewards-lab` | Wait for/see a rollout's progress |
| `kubectl config current-context` | Which cluster is kubectl talking to? |
| `kubectl delete namespace rewards-lab` | Nuke the whole lab |

Tip: `describe` + the Events list at its bottom answers 90% of "why is my pod not
running" questions (image not found, probe failing, out of memory...).

---

## Honest section: what this lab simplified

This lab is real Kubernetes, but production adds layers. Know these by name so nothing
in a real cluster (or interview) surprises you:

- **Single-node MySQL and Kafka via Deployments.** Real stateful systems use
  **StatefulSets** (stable pod identities, per-pod storage) and usually **operators**
  (e.g., Strimzi for Kafka) — or you skip the problem and use managed services
  (RDS, MSK). Databases are the hardest thing to run in K8s; many teams deliberately
  run them outside.
- **`imagePullPolicy: Never` + a local image.** Only works because Docker Desktop's
  cluster shares your Docker daemon. Real flow: CI builds the image, pushes to a
  **registry**, manifests reference `registry.example.com/rewards-service:1.4.2`, and
  the cluster pulls it (with `imagePullSecrets` for private registries).
- **No Ingress.** We used `type: LoadBalancer`, which Docker Desktop maps to
  localhost. Real clusters put an **Ingress** (nginx, Traefik) or Gateway in front:
  one entry point routing by hostname/path, handling TLS.
- **No HPA (Horizontal Pod Autoscaler).** We scaled by hand. Production defines an HPA:
  "keep 2–10 replicas, add pods when average CPU > 70%."
- **Secrets are only base64.** Real setups add encryption at rest, RBAC limiting who
  can read Secrets, and often external stores (Vault, AWS Secrets Manager, sealed
  secrets in git).
- **Plain YAML, applied by hand.** Teams template with **Helm** or **Kustomize** and
  deploy via **GitOps** (Argo CD/Flux): git is the desired state, a controller applies
  it — the thermostat pattern one level up.
- **No monitoring/alerting.** Production pairs K8s with Prometheus + Grafana (metrics —
  Actuator can expose them) and centralized logging.

None of these change the mental model you just built — they're the same "declare and
reconcile" idea with more moving parts.

---

## Interview Q&A

**Q1. What is Kubernetes and why use it over plain Docker?**
Docker runs containers on one machine; Kubernetes orchestrates them across many. It
schedules containers onto nodes, restarts them on failure, replaces them when nodes
die, scales replica counts, load balances, and performs zero-downtime rolling updates —
all by reconciling actual state toward the desired state declared in YAML.

**Q2. Pod vs Deployment vs Service — the classic triple.**
A **Pod** is the smallest deployable unit (a container + network identity), disposable
by design. A **Deployment** keeps N replicas of a pod template running and manages
rolling updates. A **Service** is a stable DNS name and virtual IP that load balances
to whatever pods currently match its label selector.

**Q3. What happens, step by step, when you delete a pod managed by a Deployment?**
The pod terminates; the Deployment's ReplicaSet sees actual (1) < desired (2) and
creates a replacement; the scheduler places it on a node; kubelet starts the container;
once its readiness probe passes, the Service adds it back to the endpoint list. Users
notice nothing — the Service stopped routing to the dead pod immediately.

**Q4. Readiness vs liveness probe?**
Readiness: "can this pod take traffic *right now*?" — failing pods are removed from the
Service but not restarted (protects during startup or temporary overload). Liveness:
"is the process hung beyond recovery?" — failing pods get their container restarted.
In this repo both hit Spring Actuator's `/actuator/health`
([`k8s/04-app.yaml`](../k8s/04-app.yaml)); a real app might use the more precise
`/actuator/health/readiness` and `/liveness` groups.

**Q5. How does the app find MySQL inside the cluster?**
Cluster DNS. The Service named `mysql` gets the DNS name `mysql` in its namespace, so
the JDBC URL is `jdbc:mysql://mysql:3306/rewards`
([`k8s/01-config.yaml`](../k8s/01-config.yaml)) — identical concept to compose service
names.

**Q6. ConfigMap vs Secret?**
Both inject configuration (env vars or mounted files) so one image runs in every
environment. ConfigMaps hold plain settings; Secrets hold sensitive values and are
base64-*encoded*, not encrypted — production adds encryption at rest, RBAC, or an
external secret manager.

**Q7. Resource requests vs limits?**
`requests` = guaranteed minimum, used by the scheduler to pick a node with room.
`limits` = hard cap — exceed the memory limit and the container is OOM-killed; CPU
over limit is throttled. Requests without limits risk noisy neighbors; limits far below
real usage cause mystery restarts (a very common Java-in-K8s incident: heap vs
container memory limit).

**Q8. How do rolling updates avoid downtime?**
The Deployment creates new-version pods gradually, waits for each to pass its
*readiness probe*, then terminates old ones. At any moment enough ready pods serve
traffic. If the new version never becomes ready, the rollout stalls instead of taking
the site down — and `kubectl rollout undo` goes back.

**Q9. Why doesn't `imagePullPolicy: Never` work on a real cluster?**
Real cluster nodes can't see images on your laptop; they pull from a registry. The
production flow is CI → build → push to registry → manifests reference the registry
tag. `Never` works here only because Docker Desktop's single node shares the local
Docker image store.

**Q10. How would you debug a pod stuck in `CrashLoopBackOff`?**
`kubectl describe pod` for the Events (probe failures, OOMKilled, image errors), then
`kubectl logs <pod> --previous` to see the *previous* crashed container's output. Usual
suspects: the app can't reach a dependency (DB not up yet), a liveness probe that fires
before the app finishes booting (`initialDelaySeconds` too small), or a memory limit
below what the JVM needs.
