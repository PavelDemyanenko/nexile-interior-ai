#!/usr/bin/env bash
# scripts/docker-down.sh
# Остановка всех Docker контейнеров DesignGen.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

echo "==> docker compose down"
docker compose down --remove-orphans 2>&1 | tail -10
echo "==> OK: все контейнеры остановлены"
