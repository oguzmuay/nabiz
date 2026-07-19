# syntax=docker/dockerfile:1
#
# Build context = repo koku (multi-module: parent pom gerekli).
#   docker build -f nabiz-nats-consumer/Dockerfile .
# deploy/docker-compose.yml bunu zaten boyle cagiriyor.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY nabiz-pricing-engine/pom.xml nabiz-pricing-engine/
COPY nabiz-app/pom.xml nabiz-app/
COPY nabiz-ui/pom.xml nabiz-ui/
COPY nabiz-nats-consumer/pom.xml nabiz-nats-consumer/

COPY nabiz-nats-consumer/src/ nabiz-nats-consumer/src/

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -pl nabiz-nats-consumer -am package -DskipTests

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

RUN groupadd --system nabiz && useradd --system --gid nabiz nabiz
USER nabiz

COPY --from=build /build/nabiz-nats-consumer/target/*.jar app.jar

# HTTP portu yok: bu servis yalnizca NATS dinler.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
