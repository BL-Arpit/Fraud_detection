FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
COPY wait-for-temporal.sh wait-for-temporal.sh
RUN chmod +x wait-for-temporal.sh
EXPOSE 8080
ENTRYPOINT ["./wait-for-temporal.sh", "java", "-jar", "app.jar"]
