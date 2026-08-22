# ── Stage 1: Build ───────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /app

# pom.xml pehle copy karo - Docker layer caching ke liye
# Agar sirf code change hua toh dependencies dobara download nahi hongi
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Source code copy karo aur build karo
COPY src ./src
RUN mvn clean package -DskipTests -B

# ── Stage 2: Run ─────────────────────────────────────────
# CHANGED: alpine → jammy (Ubuntu) — M1/M2 Mac ke liye ARM compatible
FROM eclipse-temurin:17-jre-jammy

# Alpine = lightweight Linux (70MB vs 200MB+)
# JRE only = JDK nahi chahiye runtime pe

WORKDIR /app

RUN apt-get update \
  && apt-get install -y --no-install-recommends curl \
  && rm -rf /var/lib/apt/lists/*

# Non-root user banao - security best practice
# Production mein root pe app nahi chalate
RUN groupadd -r taskqueue && useradd -r -g taskqueue taskworker

# Built jar copy karo
COPY --from=builder /app/target/*.jar app.jar

# File ka owner worker user ko do
RUN chown taskworker:taskqueue app.jar

USER taskworker

# Worker port
EXPOSE 8081

# Health check - Docker ko pata chalega service alive hai ya nahi
HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:8081/api/worker/health || exit 1

# JVM tuning flags - container ke andar memory limits respect kare
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-XX:+UseG1GC", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]