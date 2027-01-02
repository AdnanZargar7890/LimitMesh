#!/usr/bin/env bash
set -euo pipefail

image=${1:?Specify the dashboard image}
network="limitmesh-ui-test-$$-$RANDOM"
ui=""
api=""
cleanup() {
  if [[ -n "$ui" ]]; then docker rm -f "$ui" >/dev/null; fi
  if [[ -n "$api" ]]; then docker rm -f "$api" >/dev/null; fi
  docker network rm "$network" >/dev/null
}
docker network create "$network" >/dev/null
trap cleanup EXIT
ui=$(docker run -d --network "$network" --read-only --tmpfs /tmp --cap-drop ALL \
  -p 127.0.0.1::8080 "$image")
base="http://$(docker port "$ui" 8080/tcp)"
fetch() {
  curl --silent --show-error --fail --retry 5 --retry-connrefused --max-time 8 "$base$1"
}

# The offline demo must start without a backend.
html=$(fetch /) || { docker logs "$ui"; exit 1; }
[[ "$html" == *'id="root"'* ]]
[[ "$(docker exec "$ui" id -u)" != 0 ]]
[[ "$(fetch /algorithms)" == "$html" ]]
[[ "$(fetch /api-keys)" == "$html" ]]
asset=$(grep -oE '/assets/[^"]+\.js' <<<"$html" | head -n 1)
[[ "$(fetch "$asset" | wc -c)" -gt 0 ]]
curl -sSI "$base/assets/missing.js" | grep -qE '^HTTP/[^ ]+ 404 '

# Use the same local image as a disposable echo server, without any credentials.
api=$(docker run -d --network "$network" --network-alias app --entrypoint sh "$image" -c '
  cat >/tmp/echo.conf <<EOF
pid /tmp/echo.pid;
error_log /dev/stderr;
events {}
http {
  access_log off;
  server {
    listen 8080;
    return 200 "\$request_method \$request_uri [\$http_authorization]";
  }
}
EOF
  exec nginx -c /tmp/echo.conf -g "daemon off;"
')
docker exec "$api" sh -c 'for i in 1 2 3 4 5; do
  wget -qO /dev/null http://127.0.0.1:8080/ && exit 0
  sleep 1
done; exit 1'
for path in '/admin/history?hours=24' /metrics /actuator/health; do
  [[ "$(fetch "$path")" == "GET $path []" ]]
done
reply=$(curl -fsS -H 'Authorization: Bearer simulation' -d '{}' "$base/api/ratelimit/check")
[[ "$reply" == "POST /api/ratelimit/check [Bearer simulation]" ]]
echo "Dashboard assets, client routes, non-root runtime and API proxy passed"
