#!/bin/bash
# scripts/stop-apps-only.sh
# Остановить только приложения, оставить инфраструктуру

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

echo "🛑 Stopping applications only..."

docker stop designgen-api designgen-worker 2>/dev/null || true
docker rm designgen-api designgen-worker 2>/dev/null || true

echo "✅ Applications stopped"
echo ""
echo "📋 Running containers:"
docker ps --format "table {{.Names}}\t{{.Status}}" | grep -E "postgres|redis|minio"