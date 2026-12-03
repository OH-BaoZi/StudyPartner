FROM node:22.23.2-bookworm-slim AS frontend-build

WORKDIR /workspace/frontend
COPY frontend/demo1/package.json frontend/demo1/package-lock.json ./
RUN npm ci
COPY frontend/demo1/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS runtime

WORKDIR /app
RUN mkdir -p /app/uploads /app/static \
    && chown -R 10001:10001 /app/uploads /app/static
COPY --chown=10001:10001 backend/target/docker-package/backend-0.0.1-SNAPSHOT.jar /app/app.jar
COPY --from=frontend-build --chown=10001:10001 /workspace/frontend/dist/ /app/static/

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
