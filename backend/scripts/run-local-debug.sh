#!/bin/bash
# scripts/run-local-debug.sh
# Запуск локально с отладкой (JDWP на порту 5005). Окружение (mock LLM/очередь, хранилище) - как у run-local.sh.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

echo "🐛 Running DesignGen with debug (JDWP :5005)..."
echo ""

export JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005 ${JAVA_TOOL_OPTIONS:-}"
exec ./scripts/run-local.sh
