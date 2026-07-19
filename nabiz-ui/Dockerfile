# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY nabiz-pricing-engine/pom.xml nabiz-pricing-engine/
COPY nabiz-app/pom.xml nabiz-app/
COPY nabiz-ui/pom.xml nabiz-ui/
COPY nabiz-nats-consumer/pom.xml nabiz-nats-consumer/
COPY nabiz-ui/src/ nabiz-ui/src/

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -pl nabiz-ui -am package -DskipTests

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
RUN groupadd --system nabiz && useradd --system --gid nabiz nabiz
USER nabiz
COPY --from=build /build/nabiz-ui/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
