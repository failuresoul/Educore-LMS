# syntax=docker/dockerfile:1

# Optional pre-populated Maven repository. Contains only a placeholder file by default;
# CI overrides it with `--build-context maven-repo=$HOME/.m2/repository` so the build reuses
# dependencies the test job already downloaded (avoids Maven Central HTTP 429 rate limits)
# without using `--mount=type=bind` (which Railway's Dockerfile validator rejects).
FROM scratch AS maven-repo
COPY pom.xml /.maven-repo-keep

# Stage 1: Build with Maven
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /workspace

COPY --from=maven-repo / /root/.m2/repository/
COPY pom.xml ./
COPY .mvn ./.mvn
COPY src ./src

RUN mvn -B package -DskipTests

# Stage 2: Minimal Alpine JRE runtime with non-root user
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

RUN addgroup -S appgroup \
    && adduser -S appuser -G appgroup \
    && mkdir -p /app/uploads \
    && chown -R appuser:appgroup /app

COPY --from=builder --chown=appuser:appgroup /workspace/target/*.jar /app/app.jar

USER appuser

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD wget -q --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
