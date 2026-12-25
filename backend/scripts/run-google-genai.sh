#!/bin/bash
# scripts/run-google-genai.sh
# Запуск приложения с Google GenAI provider через SSH-туннель.
#
# Предварительно запустите туннель:
#   ./scripts/ssh-tunnel-up.sh
#
# Использование:
#   ./scripts/run-google-genai.sh              # запуск
#   ./scripts/run-google-genai.sh --debug      # с JDWP-отладкой на порту 5005
#   GOOGLE_AI_API_KEY=xxx ./scripts/run-google-genai.sh  # с своим ключом

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

# ─── Парсинг аргументов ───
DEBUG_MODE=false
for arg in "$@"; do
    case "$arg" in
        --debug|-d) DEBUG_MODE=true ;;
        -h|--help)
            echo "Использование: $0 [--debug]"
            echo "  --debug, -d   включить JDWP-отладку (порт 5005, suspend=n)"
            exit 0
            ;;
        *) echo "Неизвестный аргумент: $arg" >&2; exit 1 ;;
    esac
done

# ─── Проверка туннеля ───
PRIVOXY_PORT=8118
if ! ss -tlnp 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
    echo "⚠️  Privoxy не запущен (порт ${PRIVOXY_PORT})."
    echo "   Сначала запустите туннель: ./scripts/ssh-tunnel-up.sh"
    exit 1
fi

# ─── Переменные окружения ───
export LLM_PROVIDER="${LLM_PROVIDER:-google-genai}"
export GOOGLE_AI_API_KEY="${GOOGLE_AI_API_KEY:-}"
export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:-local}"

# ─── JVM proxy args (через Privoxy → SSH SOCKS5 → VPS) ───
PROXY_HOST=127.0.0.1
JVM_PROXY_ARGS="-Dhttp.proxyHost=${PROXY_HOST} -Dhttp.proxyPort=${PRIVOXY_PORT}"
JVM_PROXY_ARGS="${JVM_PROXY_ARGS} -Dhttps.proxyHost=${PROXY_HOST} -Dhttps.proxyPort=${PRIVOXY_PORT}"
JVM_PROXY_ARGS="${JVM_PROXY_ARGS} -Dhttp.nonProxyHosts=localhost|127.0.0.1"

# ─── Debug args ───
if [ "$DEBUG_MODE" = true ]; then
    JVM_PROXY_ARGS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005 ${JVM_PROXY_ARGS}"
fi

echo "🚀 Запуск DesignGen с Google GenAI..."
echo "   LLM_PROVIDER:     ${LLM_PROVIDER}"
echo "   API_KEY:          ${GOOGLE_AI_API_KEY:0:12}..."
echo "   Proxy:            ${PROXY_HOST}:${PRIVOXY_PORT} (Privoxy → SOCKS5 → VPS)"
echo "   Spring profiles:  ${SPRING_PROFILES_ACTIVE}"
if [ "$DEBUG_MODE" = true ]; then
    echo "   Debug:            JDWP на *:5005 (suspend=n)"
fi
echo ""

exec mvn spring-boot:run -pl designgen-api \
    -Dspring-boot.run.jvmArguments="${JVM_PROXY_ARGS}"
