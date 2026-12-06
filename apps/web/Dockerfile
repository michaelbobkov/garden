# syntax=docker/dockerfile:1
# Build: node 26 LTS + pnpm (pinned via packageManager / corepack), reproducible from pnpm-lock.yaml.
FROM node:26-alpine@sha256:454d0b047f8c94058fee4e5c4c05c6ff84eb61989321c334cbb6f343f295a9eb AS build
WORKDIR /app
RUN npm install -g pnpm@12.26.0 --ignore-scripts
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml .npmrc ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm build && rm -rf dist/.vite

# Runtime: official nginx (1.30.8, alpine-slim), run unprivileged as uid 101.
# nginxinc/nginx-unprivileged lagged behind (its newest stable-alpine still shipped nginx 1.30.6 with
# fixable CRITICAL CVEs), so the same non-root changes are applied here: no `user` directive,
# pid file and temp paths in /tmp (emptyDir/tmpfs), listen 8080 (in the template).
FROM nginx:1.30.8-alpine-slim@sha256:e9eaa7298465eab06d618c51556fdcf3fb5061f9ff40bd28ee898fbd7ee7f900
# Root FS is read-only at runtime: the template is rendered into /tmp and linked into conf.d.
ENV API_UPSTREAM=api:8080 \
    NGINX_ENVSUBST_OUTPUT_DIR=/tmp
# Pull Alpine security fixes newer than the pinned base digest (Trivy image gate).
# Temp paths (http context) are set in the template. One worker: the pod is limited to 100m CPU, and
# `auto` would start one worker per node CPU (the entrypoint autotune cannot edit a read-only nginx.conf).
RUN apk upgrade --no-cache \
    && sed -i -e '/^user /d' -e 's,^pid .*,pid /tmp/nginx.pid;,' -e 's,^worker_processes .*,worker_processes 1;,' /etc/nginx/nginx.conf \
    && rm -f /etc/nginx/conf.d/default.conf \
    && ln -s /tmp/default.conf /etc/nginx/conf.d/default.conf
COPY --chown=root:root nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chown=root:root nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build --chown=root:root /app/dist /usr/share/nginx/html
USER 101:101
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1
