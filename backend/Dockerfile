FROM gradle:8.14-jdk21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/home/gradle/.gradle,sharing=locked gradle --no-daemon :app:bootJar :media-worker:bootJar

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends curl ffmpeg \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
USER 10001

FROM runtime AS worker
COPY --from=build /workspace/modules/media-worker/build/libs/worker.jar worker.jar
ENTRYPOINT ["java", "-jar", "worker.jar"]

FROM runtime AS backend
COPY --from=build /workspace/modules/app/build/libs/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
