# Maven: the Build Tool

Everything you need to use Maven confidently in this project, assuming you have never
used a Java build tool. Read it once end-to-end with `pom.xml` open beside it, then
come back to the cheat-sheet and troubleshooting sections whenever a build misbehaves.

---

## 1. What a build tool does

Compiling one Java file is easy: `javac Hello.java`. A real project is not one file.
This app has ~30 source files, depends on dozens of libraries (Spring, Hibernate, the
MySQL driver...), each of which depends on more libraries, and the result must become
one runnable artifact. Doing that by hand — downloading jars, keeping versions
compatible, setting classpaths, compiling in order, running tests, zipping it up — is
the job Maven automates.

Maven does four things for you:

1. **Downloads dependencies.** You *declare* what you need in `pom.xml`; Maven fetches
   it (and everything *it* needs) from the internet.
2. **Compiles** your code with the declared Java version.
3. **Runs tests** and fails the build if they fail.
4. **Packages** everything into `target/rewards-service-0.0.1-SNAPSHOT.jar`.

You know this world already from the React lab:

| npm world | Maven world |
|---|---|
| `package.json` | `pom.xml` |
| `node_modules/` (per project) | `~/.m2/repository/` (shared, machine-wide) |
| `npm install` | happens automatically on any build |
| `npm run dev` | `./mvnw spring-boot:run` |
| `npm test` | `./mvnw test` |
| `npm run build` → `dist/` | `./mvnw package` → `target/` |
| `npx` (pinned tool version) | `./mvnw` (the wrapper) |
| npm registry | Maven Central |

One difference worth noting: npm installs dependencies into each project's
`node_modules`; Maven keeps ONE shared cache for your whole machine (`~/.m2`), and
every project reads from it. No 500MB folder per project.

## 2. The pom.xml, section by section

POM = "Project Object Model". Open `pom.xml` — this repo's copy is heavily commented,
so this section just gives you the reading order. Follow along in the file.

### `<parent>` — where all the version numbers went

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.0</version>
</parent>
```

Our pom **inherits** from Spring Boot's parent pom. Scroll through the
`<dependencies>` in our pom: not one of them declares a `<version>`. The parent
manages a curated list of library versions **tested to work together**. This kills the
classic "jar A needs jar B v1 but jar C needs jar B v2" nightmare. Upgrading Spring
Boot = changing this one number.

npm has no real equivalent — imagine a `package.json` that inherits a lock-file of
known-good versions maintained by the framework team.

### The GAV — coordinates

```xml
<groupId>com.learninglab</groupId>
<artifactId>rewards-service</artifactId>
<version>0.0.1-SNAPSHOT</version>
```

Every artifact in the Maven universe is addressed by **G**roupId : **A**rtifactId :
**V**ersion. `org.springframework.boot:spring-boot-starter-webmvc:4.1.0` is a complete,
unambiguous address — that's what Maven resolves and downloads. Our own GAV determines
the build output name: `target/rewards-service-0.0.1-SNAPSHOT.jar`.

`-SNAPSHOT` means "work in progress, not a release." Tools treat snapshots as mutable
(re-check for newer copies) and releases as immutable.

Interview: GAV = the unique coordinates of any Maven artifact.

### `<properties>`

```xml
<properties>
    <java.version>21</java.version>
</properties>
```

Build variables. `java.version` is read by the parent pom to configure the compiler.
This project requires **Java 21** — the #1 troubleshooting item at the bottom of this
doc.

### `<dependencies>` — the libraries

Each `<dependency>` block is one library. Read the comments in `pom.xml` next to each —
they say what capability each starter provides and which doc covers it.

Three concepts to actually understand:

**Starters.** `spring-boot-starter-data-jpa` is not a library — it's an (almost empty)
package whose only job is to depend on the right set of real libraries: Spring Data,
Hibernate, a connection pool. One line, whole capability.

**Transitive dependencies.** You declare ~12 dependencies; your app runs with 100+
jars. Everything a dependency needs comes along automatically ("transitively"), with
Maven mediating version conflicts. See the whole tree:

```bash
./mvnw dependency:tree
```

**Try it yourself** — run that command and find Hibernate in the output. You never
declared it; `spring-boot-starter-data-jpa` did.

**Scopes** — *when* is the dependency on the classpath:

| Scope | Available during | Example in our pom |
|---|---|---|
| compile (default) | compiling, testing, running | all the starters |
| `runtime` | running/testing only, NOT compiling | `h2`, `mysql-connector-j` — our code compiles against JPA interfaces; the driver plugs in at run time. Scope enforces that we never import driver classes directly. |
| `test` | test compilation and execution only | all the `-test` starters — JUnit/Mockito never ship inside the production jar |

Interview: why is the JDBC driver `runtime` scope? Because code should depend on the
JDBC/JPA abstraction, never on driver classes — the scope makes that a compile error.

### `<build><plugins>` — the spring-boot plugin

Maven itself only knows the generic lifecycle (below); **plugins** do the actual work.
Our pom adds one: `spring-boot-maven-plugin`, which has two jobs:

1. `./mvnw spring-boot:run` — compile and start the app in place. Your dev-time
   command, like `npm run dev`.
2. **Repackaging.** A normal `jar` contains only *your* classes. During `package`, the
   plugin rebuilds it into a **fat jar** (executable jar): your code + all
   dependencies + embedded Tomcat + a tiny launcher. Result:

   ```bash
   java -jar target/rewards-service-0.0.1-SNAPSHOT.jar
   ```

   runs the entire service anywhere with just Java installed. That fat jar is exactly
   what the `Dockerfile` copies into the container image — look at its final
   `COPY --from=build /app/target/rewards-service-*.jar app.jar` line.

## 3. `~/.m2` — the local repository

The first build ever is slow: Maven downloads hundreds of jars from **Maven Central**
(the public registry) into `~/.m2/repository/`, organized by GAV:

```
~/.m2/repository/org/springframework/boot/spring-boot-starter-webmvc/4.1.0/...
```

Every later build is fast — everything resolves from this cache, shared by all your
projects. `mvn install` (below) puts *your own* project's jar there too, so other local
projects could depend on it.

If the cache gets corrupted (interrupted download), see troubleshooting: `-U`.

## 4. The lifecycle: validate → compile → test → package → install

Here is Maven's one genuinely non-obvious idea. You don't run *tasks*, you run
**phases** of a fixed lifecycle, and running a phase runs **all phases before it**:

```
validate → compile → test → package → verify → install → deploy
```

So `./mvnw package` = validate + compile + test + package. You can't package broken or
failing code by accident — the earlier phases gate it.

What each phase you'll actually use does:

| Phase | What happens |
|---|---|
| `validate` | pom is well-formed, required info present |
| `compile` | `src/main/java` → `target/classes` (javac, at `java.version` 21) |
| `test` | compiles `src/test/java`, runs JUnit tests (this repo: `src/test/java/com/learninglab/rewards/`). **Any failure stops the build** |
| `package` | jar built, then the spring-boot plugin repackages it into the fat jar in `target/` |
| `install` | copies that jar into `~/.m2` so other local projects can use it |
| `deploy` | uploads to a remote repository (company Nexus/Artifactory) — CI's job, you'll rarely run it |

Plus one that's not a phase but you'll type constantly: `clean` — deletes `target/`
entirely. `./mvnw clean package` = "build from scratch."

Interview: phases vs goals — a phase is a lifecycle step; a goal is one plugin task
(e.g. `spring-boot:run`, `dependency:tree`). Phases work by having plugin goals bound
to them.

## 5. `./mvnw` — the wrapper

You may have noticed this doc never says `mvn`, always `./mvnw`. The files `mvnw`
(mac/linux), `mvnw.cmd` (Windows) and `.mvn/wrapper/maven-wrapper.properties` are the
**Maven wrapper**:

- First run, it downloads the exact Maven version pinned in
  `.mvn/wrapper/maven-wrapper.properties` (3.9.16 here) and caches it.
- Every run after that uses that version.

Why it exists: **nobody has to install Maven, and everybody builds with the same
version.** Clone → `./mvnw spring-boot:run` → works. No "works on my machine because I
have Maven 3.8." Always commit the wrapper files; always use `./mvnw` in docs, scripts,
CI, and Dockerfiles (our `Dockerfile` does).

npm analogy: it's `packageManager`/`npx`-style version pinning, built from the start.

## 6. Command cheat-sheet

```bash
./mvnw spring-boot:run       # start the app (npm run dev)
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql   # with a profile
./mvnw test                  # run the tests (npm test)
./mvnw package               # full build → target/rewards-service-...jar
./mvnw clean package         # same, from a clean slate
./mvnw package -DskipTests   # build without running tests (use sparingly!)
./mvnw clean                 # delete target/
./mvnw dependency:tree       # show the full dependency tree
./mvnw install               # package + copy the jar into ~/.m2
./mvnw -U clean package      # force re-check/re-download of dependencies
java -jar target/rewards-service-0.0.1-SNAPSHOT.jar   # run the built artifact
```

**Try it yourself:** run `./mvnw clean package`, watch the phases scroll by (you'll see
the tests from `src/test/java` run, including `RedemptionFlowTest`), then start the
result with `java -jar target/rewards-service-0.0.1-SNAPSHOT.jar` and hit
http://localhost:8888/api/rewards. That jar is the thing that ships.

## 7. How IntelliJ works with Maven

IntelliJ doesn't replace Maven — it **reads `pom.xml`** and configures itself from it.

- **Import:** open the project folder (or `pom.xml` directly → "Open as Project").
  IntelliJ detects the pom, downloads dependencies, sets up the JDK level from
  `<java.version>`, and marks `src/main/java` / `src/test/java` as source roots. Red
  imports everywhere usually means this import didn't finish.
- **Reload:** whenever you edit `pom.xml` (say, add a dependency), IntelliJ shows a
  small floating Maven icon over the editor — click it ("Load Maven Changes"), or use
  the Maven tool window's reload button. Until you do, the IDE doesn't know about the
  new library. This is the step beginners forget.
- **Maven tool window** (right-hand sidebar, "m" icon): the whole lifecycle as a tree —
  double-click `package` there instead of typing it. Also shows plugins
  (`spring-boot:run` lives under Plugins → spring-boot).
- **Run configs:** the green ▶ next to `main()` in
  `src/main/java/com/learninglab/rewards/RewardsServiceApplication.java` runs the app
  directly (IntelliJ compiles with its own builder — faster than Maven for dev loops).
  To run with a profile: edit the run configuration → "Active profiles: mysql" (or add
  `-Dspring.profiles.active=mysql` to VM options).
- Tests: green ▶ next to any test class/method. Same result as `./mvnw test`, nicer
  output.

Rule of thumb: IDE for the inner loop (run/debug/test one thing), `./mvnw` for the
truth (full clean build, exactly what CI and the Dockerfile do).

## 8. Maven vs Gradle

The other build tool you'll meet is **Gradle**. Same jobs, different style:

- Maven: **declarative XML.** You describe *what* the project is; the fixed lifecycle
  does the rest. Verbose but extremely predictable — every Maven project looks the
  same, and that's why this learning project uses it (plus: XML poms are what you'll
  most often see in enterprise/banking/loyalty codebases).
- Gradle: **build scripts in Kotlin or Groovy.** You can write logic in the build.
  Terser, faster on big multi-module builds (incremental builds, build cache), and the
  default in the Android world.

So you recognize one on sight — the same dependencies in a `build.gradle.kts`:

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.1.0"
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.h2database:h2")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
```

Note `implementation`/`runtimeOnly`/`testImplementation` — Gradle's names for scopes.
`./gradlew` is its wrapper, same idea as `./mvnw`. Concepts transfer 1:1; only syntax
changes.

Interview: "Maven = convention + XML + fixed lifecycle; Gradle = configurable build
scripts + build cache, often faster. Both resolve from the same repositories."

## 9. Troubleshooting

**"invalid target release: 21" / "release version 21 not supported" /
UnsupportedClassVersionError**
Maven is running on an older JDK than the pom requires. Check with `java -version` and
`./mvnw -version` (the second line shows which Java Maven itself uses — it honors
`JAVA_HOME`). Fix: install a JDK 21 (e.g. Temurin) and point `JAVA_HOME` at it. In
IntelliJ also check File → Project Structure → SDK, and Settings → Build Tools → Maven →
Runner → JRE.

**"Could not resolve dependencies" / "artifact ... not found"**
Usually one of: (a) no/blocked network or a corporate proxy — Maven needs to reach
Maven Central (proxy settings go in `~/.m2/settings.xml`); (b) a typo in a GAV;
(c) a half-downloaded, corrupted cache entry. For (c):

```bash
./mvnw -U clean package
```

`-U` forces Maven to re-check and re-download. Nuclear option: delete the offending
folder under `~/.m2/repository/...` and build again.

**"There are test failures" and the build stops at `package`**
By design: `test` runs before `package`, and failures block the pipeline. Right fix:
read the failure in `target/surefire-reports/` (or IntelliJ's test output) and fix the
code or the test. Escape hatch when you knowingly need an artifact anyway:

```bash
./mvnw package -DskipTests
```

Don't make it a habit — tests are the safety net.

**IntelliJ shows red imports but `./mvnw package` works**
The IDE is out of sync with the pom. Maven tool window → Reload All Maven Projects. If
that fails: File → Invalidate Caches / Restart.

**First build is extremely slow**
Normal — it's populating `~/.m2` (hundreds of jars). Subsequent builds use the cache.
Same reason the `Dockerfile` copies `pom.xml` and runs `dependency:go-offline` *before*
copying `src`: Docker caches the dependency layer so code changes don't re-download
the world.

**Port 8888 already in use when running**
Not Maven's fault — a previous app instance is still running. Find and stop it
(`lsof -i :8888`), or run on another port:
`./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`.
