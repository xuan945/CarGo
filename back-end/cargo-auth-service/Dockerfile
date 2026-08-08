FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY common-core/pom.xml common-core/pom.xml
COPY cargo-auth-service/pom.xml cargo-auth-service/pom.xml
RUN mvn -q -pl cargo-auth-service -am dependency:go-offline
COPY common-core/src common-core/src
COPY cargo-auth-service/src cargo-auth-service/src
RUN mvn -q -pl cargo-auth-service -am package -DskipTests

FROM eclipse-temurin:17-jre-jammy
RUN apt-get update \
    && apt-get install --no-install-recommends -y wget \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home cargo
WORKDIR /app
COPY --from=build /workspace/cargo-auth-service/target/cargo-auth-service-*.jar app.jar
USER cargo
EXPOSE 8101
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
