# ================================================================
# task-producer/Dockerfile — Multi-Stage Build
#
# WHY MULTI-STAGE BUILD?
#
# Stage 1 (builder): Uses a full JDK image with Maven to compile and package.
#                    This image is large (~500MB) because it includes the
#                    Maven toolchain and all dependencies.
#
# Stage 2 (runtime): Starts fresh from a tiny JRE image (~200MB).
#                    Only copies the compiled JAR from stage 1.
#                    Maven, source code, and intermediate files stay behind.
#
# RESULT: Final image is ~250MB instead of ~700MB.
# Smaller image = faster pulls, less storage, smaller attack surface.
# ================================================================

# ────────────────────────────────────────────────────────────────
# STAGE 1: Build
# ────────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /app

# Copy pom.xml FIRST, then download dependencies.
# Docker layer caching: if pom.xml hasn't changed, this layer is cached
# and mvn dependency:go-offline is skipped on subsequent builds.
# This makes rebuilds MUCH faster when you only change Java source files.
COPY pom.xml .
RUN mvn dependency:go-offline -B --no-transfer-progress 2>/dev/null || true

# Now copy source code and build
# This layer only invalidates (rebuilds) if source code changes
COPY src ./src
RUN mvn clean package -DskipTests --no-transfer-progress

# ────────────────────────────────────────────────────────────────
# STAGE 2: Runtime
# Alpine = minimal Linux distro (~5MB base). JRE = runtime only (no compiler).
# ────────────────────────────────────────────────────────────────
FROM eclipse-temurin:17-jre

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Create a non-root user — security best practice.
# Running as root inside a container is a security risk.
# If the container is compromised, the attacker gets root on the host too.
RUN groupadd -r appgroup && useradd -r -g appgroup appuser

# Copy ONLY the compiled JAR from the build stage
COPY --from=builder /app/target/task-producer-*.jar app.jar

# Change ownership of the JAR to the non-root user
RUN chown appuser:appgroup app.jar

# Switch to non-root user
USER appuser

# Document which port this container listens on.
# This is metadata only — it doesn't actually expose the port.
# The actual port mapping happens in docker-compose.yml.
EXPOSE 8080

# JVM tuning for containers:
# -XX:+UseContainerSupport → JVM respects cgroup memory limits (not host RAM)
# -XX:MaxRAMPercentage=75.0 → Use max 75% of container's memory for heap
# -XX:+UseG1GC → G1 garbage collector (default in Java 9+, good for containers)
# -Dspring.profiles.active=docker → activates docker profile in application.yml
ENTRYPOINT ["java", \
            "-XX:+UseContainerSupport", \
            "-XX:MaxRAMPercentage=75.0", \
            "-XX:+UseG1GC", \
            "-jar", "app.jar"]