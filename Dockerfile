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

# ── Runtime ──
FROM eclipse-temurin:25-jre

WORKDIR /app
COPY --from=builder /app/app.jar app.jar

USER ubuntu
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
