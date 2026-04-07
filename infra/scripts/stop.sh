#!/usr/bin/env bash
# Stop the stack. Pass --volumes to also drop the Postgres data volume.
set -euo pipefail

COMPOSE_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/../docker" && pwd)/docker-compose.yml"

if [ "${1:-}" = "--volumes" ]; then
  docker compose -f "$COMPOSE_FILE" down -v
else
  docker compose -f "$COMPOSE_FILE" down
fi
