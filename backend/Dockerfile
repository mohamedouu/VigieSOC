# Étape 1 : construction (les tests sont lancés avant, avec ./mvnw verify)
FROM maven:3.10.3-eclipse-temurin-25 AS construction
WORKDIR /src
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# Étape 2 : image finale, sans outil de construction et sans compte root
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S vigiesoc && adduser -S -G vigiesoc vigiesoc
WORKDIR /app
COPY --from=construction /src/target/vigiesoc.jar vigiesoc.jar
USER vigiesoc
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "vigiesoc.jar"]
