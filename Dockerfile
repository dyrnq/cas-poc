FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY cas-poc-web/pom.xml cas-poc-web/pom.xml
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline -pl cas-poc-web -am

COPY cas-poc-web/src cas-poc-web/src
RUN --mount=type=cache,target=/root/.m2 mvn -B clean package -pl cas-poc-web -am

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /workspace/cas-poc-web/target/cas-poc-web-1.0.0-SNAPSHOT.jar app.jar

EXPOSE 18080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
