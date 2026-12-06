# syntax=docker/dockerfile:1
# ---- build: Gradle 9.9.3 + JDK 25, dependency versions locked (gradle.lockfile) ----
FROM gradle:9.9.3-jdk25@sha256:eac075c62b05b8129307dace8bdfd5da4e7c9c87ef0fc896324ef1608bab8742 AS build
WORKDIR /src
COPY --chown=gradle:gradle . .
RUN gradle --no-daemon -q bootJar -x test

# ---- garden: download the Garden CLI release and verify its sha256 ----
FROM eclipse-temurin:26.0.2.1_1-jre-noble@sha256:adfd44c114916dc79fa9a24087fbac34252096edb9892d1c2d9d82db3f8947b3 AS garden
ARG GARDEN_VERSION=0.14.20
ARG GARDEN_SHA256_AMD64=83e148491e00cb5ca831caeb401a3d1bc5cb8d66b972150af96a129ab7aac505
ARG GARDEN_SHA256_ARM64=7a196797625ecd01b13c790809a8ffd2de7c0b6336bff990b8d85b98d342dbce
ARG TARGETARCH
RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates && rm -rf /var/lib/apt/lists/*
RUN set -eu; \
    case "${TARGETARCH:-amd64}" in \
      amd64) sum="$GARDEN_SHA256_AMD64" ;; \
      arm64) sum="$GARDEN_SHA256_ARM64" ;; \
      *) echo "unsupported arch ${TARGETARCH}" >&2; exit 1 ;; \
    esac; \
    url="https://github.com/garden-io/garden/releases/download/${GARDEN_VERSION}/garden-${GARDEN_VERSION}-linux-${TARGETARCH:-amd64}.tar.gz"; \
    curl -fsSL --proto '=https' --tlsv1.2 -o /tmp/garden.tgz "$url"; \
    echo "${sum}  /tmp/garden.tgz" | sha256sum -c -; \
    mkdir -p /opt/garden; \
    tar -xzf /tmp/garden.tgz -C /opt/garden --strip-components=1; \
    rm /tmp/garden.tgz

# ---- runtime: JRE 25 + git + Garden, non-root, no shell tools beyond the base image ----
FROM eclipse-temurin:26.0.2.1_1-jre-noble@sha256:adfd44c114916dc79fa9a24087fbac34252096edb9892d1c2d9d82db3f8947b3
RUN set -eu; \
    apt-get update; \
    apt-get install -y --no-install-recommends git ca-certificates; \
    rm -rf /var/lib/apt/lists/*; \
    groupadd --gid 10001 app; \
    useradd --uid 10001 --gid app --home-dir /home/app --create-home --shell /usr/sbin/nologin app; \
    mkdir -p /workspace/project; \
    chown app:app /workspace /workspace/project
COPY --from=garden /opt/garden /opt/garden
RUN ln -s /opt/garden/garden /usr/local/bin/garden
COPY --from=build /src/build/libs/app.jar /app/app.jar
ENV HOME=/home/app \
    GARDEN_DISABLE_ANALYTICS=true \
    GARDEN_DISABLE_VERSION_CHECK=true \
    APP_GARDEN_BINARY=/usr/local/bin/garden \
    APP_GARDEN_PROJECT_ROOT=/workspace/project \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=45 -XX:+ExitOnOutOfMemoryError"
USER 10001:10001
WORKDIR /app
EXPOSE 8080 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
