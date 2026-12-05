# syntax=docker/dockerfile:1

# Optional pre-populated Maven repository. Empty by default; CI overrides it with
# `--build-context maven-repo=$HOME/.m2/repository` so the build reuses the dependencies the
# test job already downloaded instead of hitting Maven Central (avoids HTTP 429 rate limits).
FROM scratch AS maven-repo

# Stage 1: Build with Maven. The local repository lives in a BuildKit cache mount, so repeat
# builds reuse downloaded dependencies without needing a separate `dependency:go-offline` layer
# (which also resolves unused plugins such as maven-site-plugin and triples the downloads).
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /workspace

COPY pom.xml ./
COPY .mvn ./.mvn
COPY src ./src

# Seed the cache from the optional `maven-repo` context, then package the executable JAR
RUN --mount=type=bind,from=maven-repo,target=/maven-seed \
    --mount=type=cache,id=educore-m2,target=/root/.m2/repository \
    cp -a /maven-seed/. /root/.m2/repository/ \
    && mvn -B package -DskipTests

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
