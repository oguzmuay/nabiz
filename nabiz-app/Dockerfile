# syntax=docker/dockerfile:1
#
# Build context = repo koku (multi-module: parent pom gerekli).
#   docker build -f nabiz-app/Dockerfile .
# deploy/docker-compose.yml bunu zaten boyle cagiriyor.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Once yalnizca pom'lar: kaynak degistiginde bagimlilik katmani yeniden cozulmesin.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY nabiz-pricing-engine/pom.xml nabiz-pricing-engine/
COPY nabiz-app/pom.xml nabiz-app/
COPY nabiz-ui/pom.xml nabiz-ui/
COPY nabiz-nats-consumer/pom.xml nabiz-nats-consumer/

COPY nabiz-pricing-engine/src/ nabiz-pricing-engine/src/
COPY nabiz-app/src/ nabiz-app/src/

# -pl nabiz-app -am: backend ve fiyat motoru derlenir; UI/tuketici derlenmez.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -pl nabiz-app -am package -DskipTests

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

# Root olarak kosmuyoruz.
RUN groupadd --system nabiz && useradd --system --gid nabiz nabiz
USER nabiz

COPY --from=build /build/nabiz-app/target/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
