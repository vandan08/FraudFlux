#!/usr/bin/env bash
# Build and start the entire FraudFlux stack (infra + 7 services + dashboard).
set -euo pipefail

COMPOSE_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/../docker" && pwd)/docker-compose.yml"

echo "==> Building images and starting the stack"
docker compose -f "$COMPOSE_FILE" up -d --build

echo "==> Waiting for the API gateway to report healthy"
until [ "$(docker inspect -f '{{.State.Health.Status}}' fraudflux-api-gateway 2>/dev/null)" = "healthy" ]; do
  sleep 5
  echo "    ... still starting"
done

cat <<'BANNER'

FraudFlux is up:
  Dashboard      http://localhost:4200
  API Gateway    http://localhost:8080
  Swagger (write) http://localhost:8081/swagger-ui.html
  Swagger (read)  http://localhost:8085/swagger-ui.html

BANNER
