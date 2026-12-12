# ── Build ──
FROM eclipse-temurin:25-jdk AS builder

WORKDIR /app

# Maven wrapper and pom first: dependencies stay cached until pom.xml changes
COPY mvnw pom.xml ./
COPY .mvn/ .mvn/
RUN ./mvnw -B -q dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -q package -DskipTests \
    && cp target/*.jar /app/app.jar

# Docker CLI with its compose and buildx plugins, to drive the servers
FROM docker:cli AS docker

# ── Runtime ──
FROM eclipse-temurin:25-jre

COPY --from=docker /usr/local/bin/docker /usr/local/bin/docker
COPY --from=docker /usr/local/libexec/docker/cli-plugins/ /usr/local/libexec/docker/cli-plugins/

WORKDIR /app
COPY --from=builder /app/app.jar app.jar

# Each server's compose file, Dockerfile and scripts (build contexts) and its
# config.json and args/ (seeds for empty volumes)
COPY minecraft/ /opt/minecraft/

# Runs as root: it talks to the Docker socket and hands the files it writes
# in the volumes to each server's PUID/PGID
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
