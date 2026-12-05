# syntax=docker/dockerfile:1
# Build: node 26 LTS + pnpm (pinned via packageManager / corepack), reproducible from pnpm-lock.yaml.
FROM node:26-alpine@sha256:454d0b047f8c94058fee4e5c4c05c6ff84eb61989321c334cbb6f343f295a9eb AS build
WORKDIR /app
RUN npm install -g pnpm@12.26.0 --ignore-scripts
COPY package.json pnpm-lock.yaml .npmrc ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm build && rm -rf dist/.vite

# Runtime: unprivileged nginx (uid 101), static files + /api reverse proxy.
FROM nginxinc/nginx-unprivileged:stable-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03
# Root FS is read-only at runtime: the template is rendered into /tmp (emptyDir/tmpfs) and linked into conf.d.
ENV API_UPSTREAM=api:8080     NGINX_ENVSUBST_OUTPUT_DIR=/tmp
USER root
RUN rm -f /etc/nginx/conf.d/default.conf && ln -s /tmp/default.conf /etc/nginx/conf.d/default.conf
COPY --chown=root:root nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chown=root:root nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build --chown=root:root /app/dist /usr/share/nginx/html
USER 101
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1
