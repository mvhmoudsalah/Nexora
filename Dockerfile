# ---- build stage: compile src/ and bundle everything into one jar ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B -e -DskipTests package

# ---- run stage: small image with only Java + the jar + the website files ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/nexora.jar app.jar
COPY web ./web
RUN useradd -r -u 1001 nexora
USER nexora
# Render's free plan has 512 MB of RAM
ENTRYPOINT ["java", "-Xmx320m", "-jar", "app.jar"]