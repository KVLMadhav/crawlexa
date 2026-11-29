FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
RUN mvn -B -ntp package -DskipTests
FROM eclipse-temurin:21-jre-jammy
RUN groupadd --gid 10001 signal && useradd --uid 10001 --gid signal --no-create-home signal
WORKDIR /app
COPY --from=build /build/target/signal-marketing-1.0.0.jar app.jar
USER signal
ENV BIND_ADDRESS=0.0.0.0
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app/app.jar"]
