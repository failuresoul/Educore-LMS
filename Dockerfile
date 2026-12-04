# Stage 1: Build with Maven and cached dependencies
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /workspace

# Copy Maven wrapper/config and POM first for dependency layer caching
COPY pom.xml ./
COPY .mvn ./.mvn
RUN mvn -B dependency:go-offline

# Copy application source and package the executable JAR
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
