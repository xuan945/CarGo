FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY common-core/pom.xml common-core/pom.xml
COPY cargo-permission-service/pom.xml cargo-permission-service/pom.xml
RUN mvn -q -pl cargo-permission-service -am dependency:go-offline
COPY common-core/src common-core/src
COPY cargo-permission-service/src cargo-permission-service/src
RUN mvn -q -pl cargo-permission-service -am package -DskipTests

FROM eclipse-temurin:17-jre-jammy
RUN apt-get update \
    && apt-get install --no-install-recommends -y wget \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home cargo
WORKDIR /app
COPY --from=build /workspace/cargo-permission-service/target/cargo-permission-service-*.jar app.jar
USER cargo
EXPOSE 8203
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
