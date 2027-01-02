# One package for every cloud: the website and the backend in one container.
# The database stays outside it.

# 1. Build the website (presentation tier).
FROM node:24-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# 2. Build the backend (application tier).
FROM eclipse-temurin:17-jdk AS backend
WORKDIR /backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY backend/src src
RUN ./mvnw -q -B package -DskipTests

# 3. The package itself: Java, the backend, the built website, and the database scripts.
FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends wget && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 homeification
WORKDIR /app
COPY --from=backend /backend/target/homeification-backend-*.jar app.jar
COPY --from=web /web/dist static
COPY database database
ENV HOMEIFICATION_DATABASE_DIR=/app/database \
    HOMEIFICATION_STATIC_DIR=/app/static
USER homeification
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
