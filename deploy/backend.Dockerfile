FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY backend/pom.xml .
COPY backend/src/main src/main
RUN mvn -B -Dmaven.test.skip=true package
FROM eclipse-temurin:17-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* && useradd --create-home --uid 10001 app
WORKDIR /opt/zhimian/backend
COPY --from=build /src/target/ai-mock-interviewer-*.jar app.jar
COPY --chown=app:app knowledge-base /opt/zhimian/knowledge-base
USER app
ENTRYPOINT ["java","-jar","app.jar"]
