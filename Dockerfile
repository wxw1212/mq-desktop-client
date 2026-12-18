# Stage 1: Build Vue 3 Web UI
FROM node:22-alpine AS frontend-build
WORKDIR /app/frontend
COPY frontend/package.json ./
RUN npm install --registry=https://registry.npmjs.org
COPY frontend/ ./
RUN npm run build:web

# Stage 2: Build Spring Boot all-in-one Web JAR
FROM maven:3.9-eclipse-temurin-17-alpine AS backend-build
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend-build /app/frontend/dist ./src/main/resources/static
RUN mvn -B package -DskipTests

# Stage 3: Runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=backend-build /app/backend/target/mq-desktop-backend-1.0.0.jar /app/mq-web-client.jar

ENV MQ_CLIENT_HOST=0.0.0.0 \
    MQ_CLIENT_PORT=18080 \
    MQ_CLIENT_DATA_DIR=/data \
    MQ_CLIENT_AUTH_TOKEN=

VOLUME ["/data"]
EXPOSE 18080

ENTRYPOINT ["java", "-Xmx512m", "-jar", "/app/mq-web-client.jar"]
