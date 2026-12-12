# One image with everything: the React build is served by Spring Boot next to the API.
#   docker build -t krillion .
# See DEPLOY.md for running it with Postgres and HTTPS.

# ---- 1. the frontend ----
FROM node:22-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# ---- 2. the backend, with the frontend inside it ----
FROM eclipse-temurin:25-jdk AS app
WORKDIR /src
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY backend/src src
COPY --from=web /web/dist src/main/resources/static
RUN ./mvnw -q -B -DskipTests package && cp target/krillion-*.jar /app.jar

# ---- 3. what runs ----
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 krillion
USER krillion
COPY --from=app /app.jar /app/app.jar
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
