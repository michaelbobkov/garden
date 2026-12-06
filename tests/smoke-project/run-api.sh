#!/bin/sh
# Starts the api image against the exec-only smoke project (CI perf-smoke and DAST jobs, local checks).
# Usage: [NETWORK=<docker-network>] tests/smoke-project/run-api.sh <image> <host-port> [container-name]
set -eu
image="$1"; port="$2"; name="${3:-garden-ui-api-smoke}"
here="$(cd "$(dirname "$0")" && pwd)"
docker rm -f "$name" >/dev/null 2>&1 || true
docker run -d --name "$name" \
  --read-only --cap-drop ALL --security-opt no-new-privileges \
  --tmpfs /tmp --tmpfs /home/app:exec,uid=10001,gid=10001 --tmpfs /workspace:uid=10001,gid=10001 \
  -v "$here:/smoke:ro" \
  -e APP_ENVIRONMENT=local -e APP_AUTH_MODE=none \
  -e APP_GARDEN_ENVIRONMENTS=local -e APP_GARDEN_PROJECT_ROOT=/workspace/project \
  ${NETWORK:+--network "$NETWORK" --network-alias api} \
  -p "127.0.0.1:$port:8080" \
  --entrypoint /bin/sh "$image" -ec \
  'mkdir -p /workspace/project && cp /smoke/smoke.garden-project.yml /workspace/project/garden.yml && cd /workspace/project && git init -q && exec java -jar /app/app.jar' >/dev/null
for _ in $(seq 1 60); do
  if curl -fsS "http://127.0.0.1:$port/api/v1/me" >/dev/null 2>&1; then echo "api ready on :$port"; exit 0; fi
  sleep 2
done
docker logs "$name" 2>&1 | tail -5 | cut -c1-400
echo "api did not become ready" >&2
exit 1
