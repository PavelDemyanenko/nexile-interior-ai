#!/usr/bin/env bash
# scripts/docker-logs.sh
# Просмотр логов Docker контейнеров DesignGen.
# По умолчанию: designgen-api. Аргумент: имя сервиса.
#   ./scripts/docker-logs.sh              # designgen-api
#   ./scripts/docker-logs.sh redis        # redis
#   ./scripts/docker-logs.sh --tail 100   # designgen-api, 100 строк
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

SERVICE="${1:-designgen-api}"
shift || true

echo "==> docker logs $SERVICE $*"
docker logs "$SERVICE" -f --tail 50 "$@"
