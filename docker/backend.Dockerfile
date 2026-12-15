# syntax=docker/dockerfile:1
ARG MAVEN_IMAGE=maven:3.9.9-eclipse-temurin-21-alpine
ARG JRE_IMAGE=eclipse-temurin:21-jre-alpine

# -------------------------------------------------------------
# Stage 1: Build the Spring Boot application using Maven
# -------------------------------------------------------------
FROM --platform=$BUILDPLATFORM ${MAVEN_IMAGE} AS builder

ARG APP_VERSION=

WORKDIR /app

# Copy pom.xml and dependency definitions first for layer caching
COPY backend/pom.xml .
RUN mvn dependency:go-offline -B

# Copy backend source code
COPY backend/src ./src

# Build JAR package skipping unit & integration tests for fast image builds
RUN if [ -n "$APP_VERSION" ]; then \
        mvn -B versions:set -DnewVersion="$APP_VERSION" -DgenerateBackupPoms=false; \
    fi \
    && mvn clean package -DskipTests -B

# -------------------------------------------------------------
# Stage 2: Minimal Production JRE Runtime
# -------------------------------------------------------------
FROM ${JRE_IMAGE} AS runner

ARG APP_USER=authvane
ARG APP_GROUP=authvane
ARG PORT=8080
ARG MANAGEMENT_PORT=8090

# Create non-root application user
RUN addgroup -S ${APP_GROUP} && adduser -S ${APP_USER} -G ${APP_GROUP}

WORKDIR /app

# Copy built JAR from builder stage
COPY --from=builder /app/target/*.jar app.jar

# Set file permissions to non-root user
RUN chown -R ${APP_USER}:${APP_GROUP} /app

USER ${APP_USER}

# Standard application and actuator management ports
EXPOSE ${PORT} ${MANAGEMENT_PORT}

# JVM memory management and container flags
ENTRYPOINT ["java", "-XX:+UseG1GC", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
