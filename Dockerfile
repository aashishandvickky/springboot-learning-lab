# ═══════════════════════════════════════════════════════════════════════
# 📖 BEGINNER'S MAP — Dockerfile (how the app becomes a container IMAGE)
#
# WHAT A DOCKERFILE IS
# A recipe. `docker build` runs it top to bottom and produces an IMAGE —
# a frozen filesystem with Java + our jar inside. A running copy of an
# image is a CONTAINER. Ship the image anywhere Docker runs and it behaves
# identically — that's the whole pitch.
#
# THIS IS A MULTI-STAGE BUILD (two FROM lines) — the standard pattern:
#   Stage 1 "build"  — a fat image WITH Maven+JDK compiles the jar
#   Stage 2 (final)  — a slim image with ONLY a JRE + the jar
# The final image doesn't contain Maven, source code, or build caches.
# ═══════════════════════════════════════════════════════════════════════

# ── Stage 1: build the jar ────────────────────────────────────────────
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copy JUST the build files first. Docker caches each layer: as long as
# pom.xml is unchanged, re-builds skip the slow dependency download even
# when source code changed. Ordering lines cheap→volatile is THE
# Dockerfile optimization to know.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw dependency:go-offline -q

# Now the source — changes here only re-run from this line down.
COPY src src
RUN ./mvnw package -DskipTests -q

# ── Stage 2: the image we actually ship ──────────────────────────────
FROM eclipse-temurin:21-jre
WORKDIR /app

# Don't run as root inside containers — basic hardening.
RUN useradd -r appuser
USER appuser

# Pull the jar out of stage 1. Nothing else crosses over.
COPY --from=build /app/target/rewards-service-*.jar app.jar

# Documentation for humans/tools; publishing is done at `docker run -p`.
EXPOSE 8888

ENTRYPOINT ["java", "-jar", "app.jar"]
