# ─── Docteur X — image unique pour Render (frontend + backend) ───
# Le backend Spring Boot sert l'API (/api/**) ET les pages de frontend/public.
# Les Dockerfile de backend/ et frontend/ restent utilisables séparément (docker-compose).

# Étape 1 : compilation
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
# Les pages sont embarquées dans le jar (servies à la racine du site)
COPY frontend/public/ ./src/main/resources/static/
RUN mvn -B -q package -DskipTests

# Étape 2 : exécution
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --create-home docteurx
COPY --from=build /build/target/docteurx-*.jar /app/app.jar
USER docteurx

ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8080
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
