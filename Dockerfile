# syntax=docker/dockerfile:1.4

# =============================
# 1. BUILD STAGE
# =============================
FROM gradle:8.10-jdk21 AS builder

WORKDIR /build

# Copy Gradle wrapper + build files
COPY gradlew ./
COPY gradle ./gradle
COPY settings.gradle.kts build.gradle.kts ./
RUN chmod +x gradlew

# Warm up dependencies using BuildKit cache
RUN --mount=type=cache,target=/home/gradle/.gradle \
    ./gradlew dependencies --no-daemon || true

# Copy application source
COPY src ./src

# Build Spring Boot JAR
RUN --mount=type=cache,target=/home/gradle/.gradle \
    ./gradlew clean bootJar -x test --no-daemon -q


# =============================
# 2. RUNTIME STAGE
# =============================
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

USER root
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Copy JAR produced by builder
COPY --from=builder /build/build/libs/*.jar app.jar

# Create a non-root user
RUN useradd -m appuser
USER appuser

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=30s --retries=3 \
  CMD curl -f http://localhost:8080/api/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
