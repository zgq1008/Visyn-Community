FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Pproduction-package -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/Visyn-*.jar app.jar
USER 10001:10001
EXPOSE 18081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
