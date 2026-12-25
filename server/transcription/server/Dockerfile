ARG JAVA_VERSION=21

FROM eclipse-temurin:${JAVA_VERSION}-jdk-jammy AS build
WORKDIR /src

COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle gradle
COPY buildSrc buildSrc
COPY server server

RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew :server:transcription:server:dockerLayout --no-daemon -q

ARG JAVA_MODULES=java.base,java.desktop,java.logging,java.management,java.naming,java.security.jgss,java.sql,java.xml,jdk.unsupported,jdk.crypto.ec,jdk.zipfs
RUN jlink --add-modules "$JAVA_MODULES" \
        --strip-debug --no-man-pages --no-header-files --compress=zip-6 \
        --output /jre

FROM debian:bookworm-slim
ENV JAVA_HOME=/opt/java \
    PATH=/opt/java/bin:$PATH \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl libstdc++6 tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app app

COPY --from=build /jre /opt/java

WORKDIR /app
COPY --from=build /src/server/transcription/server/build/docker/libs libs
COPY --from=build /src/server/transcription/server/build/docker/app app

USER app
EXPOSE 9091 8086
ENTRYPOINT ["java", "-cp", "/app/app/*:/app/libs/*", "ru.kovalenko.MainKt"]
