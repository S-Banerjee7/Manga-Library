FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml build-settings.xml ./
COPY src src
RUN mvn -s build-settings.xml -ntp -B package -DskipTests
FROM eclipse-temurin:25-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/mangavault-*.jar /app.jar
USER 10001
ENTRYPOINT ["java","-jar","/app.jar"]
