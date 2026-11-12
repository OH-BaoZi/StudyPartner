# syntax=docker/dockerfile:1

FROM node:22.23.2-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/demo1/package.json frontend/demo1/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/demo1/ ./
# REST、SSE 和音频都使用当前站点，不能烘焙本机开发地址。
ENV VITE_API_BASE_URL=""
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /build/backend
COPY backend/pom.xml ./
COPY backend/src/main/ ./src/main/
COPY --from=frontend /build/frontend/dist/ ./src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app
# Temurin 的 Ubuntu JRE 镜像已带 curl，直接用于容器健康检查。
RUN command -v curl \
    && groupadd --gid 10001 studyagent \
    && useradd --uid 10001 --gid studyagent --no-create-home studyagent \
    && mkdir -p /app/uploads/avatars \
    && chown -R 10001:10001 /app/uploads
COPY --from=backend --chown=10001:10001 /build/backend/target/backend-0.0.1-SNAPSHOT.jar ./app.jar
ENV TZ=Asia/Shanghai \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -Dfile.encoding=UTF-8"
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=90s --retries=5 \
    CMD curl --fail --silent http://127.0.0.1:8080/index.html > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
