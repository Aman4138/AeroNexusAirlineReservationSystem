# Stage 1 - Build React Frontend
FROM node:22-alpine AS frontend

WORKDIR /app/frontend

COPY frontend/package*.json ./

RUN npm ci

COPY frontend/ ./

RUN npm run build


# Stage 2 - Build Spring Boot Backend
FROM maven:3.9-eclipse-temurin-21 AS backend

WORKDIR /app/backend

COPY backend/pom.xml ./

COPY backend/src ./src

COPY --from=frontend /app/backend/src/main/resources/static ./src/main/resources/static

RUN mvn clean package -DskipTests


# Stage 3 - Runtime
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

COPY --from=backend /app/backend/target/*.jar app.jar

ENV BIND_ADDRESS=0.0.0.0

EXPOSE 8080

ENTRYPOINT ["java","-Xmx384m","-jar","app.jar"]