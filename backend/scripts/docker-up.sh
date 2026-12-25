#!/usr/bin/env bash
# scripts/docker-up.sh
# Запуск инфраструктуры + API контейнера.
#   ./scripts/docker-up.sh               # Google GenAI через Privoxy proxy (нужен SSH-туннель: ./scripts/ssh-tunnel-up.sh)
#   ./scripts/docker-up.sh --openrouter  # llm.provider=openrouter: ключ из .env.local, исходящий прокси из
#                                        # OPENROUTER_PROXY или https_proxy (OpenRouter отвечает 403 на RU IP)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m'

echo -e "${BLUE}==> DesignGen: запуск бэкенда в Docker${NC}"

COMPOSE=(docker compose)
if [ "${1:-}" = "--openrouter" ]; then
  # OpenRouter: ключ из .env.local (в .gitignore), без Google-туннеля
  if ! grep -qE '^OPENROUTER_API_KEY=.+' .env.local 2>/dev/null; then
    echo -e "${RED}ERROR: OPENROUTER_API_KEY не найден в .env.local${NC}"
    exit 1
  fi
  PROXY="${OPENROUTER_PROXY:-${https_proxy:-${HTTPS_PROXY:-}}}"
  if [ -n "$PROXY" ]; then
    HOSTPORT="${PROXY#*://}"; HOSTPORT="${HOSTPORT%%/*}"; PHOST="${HOSTPORT%%:*}"; PPORT="${HOSTPORT##*:}"
    export OPENROUTER_JAVA_OPTS="-Dhttps.proxyHost=$PHOST -Dhttps.proxyPort=$PPORT -Dhttp.proxyHost=$PHOST -Dhttp.proxyPort=$PPORT -Dhttp.nonProxyHosts=postgres|redis|minio|mailpit|localhost|127.0.0.1|host.docker.internal"
    echo -e "${GREEN}  OpenRouter: ключ из .env.local, прокси $PHOST:$PPORT${NC}"
  else
    echo -e "${YELLOW}  OpenRouter: прокси не задан (OPENROUTER_PROXY / https_proxy) - с RU IP получите 403${NC}"
  fi
  COMPOSE=(docker compose --env-file .env --env-file .env.local -f docker-compose.yml -f docker-compose.openrouter.yml)
else
  # 1. Проверка SSH-туннеля
  if ! pgrep -f "ssh.*-D 1080" >/dev/null 2>&1; then
    echo -e "${RED}ERROR: SSH-туннель не запущен.${NC}"
    echo "  Запусти: ./scripts/ssh-tunnel-up.sh"
    exit 1
  fi
  echo -e "${GREEN}  SSH-туннель: OK${NC}"

  # 2. Проверка Privoxy
  if ! pgrep -x "privoxy" >/dev/null 2>&1; then
    echo -e "${RED}ERROR: Privoxy не запущен.${NC}"
    echo "  Проверь: sudo systemctl status privoxy"
    echo "  Должен слушать на 0.0.0.0:8118 (не 127.0.0.1)"
    exit 1
  fi
  echo -e "${GREEN}  Privoxy: OK${NC}"
fi

# 3. Запуск инфраструктуры + API
echo -e "${BLUE}==> docker compose up -d ...${NC}"
"${COMPOSE[@]}" up -d \
  postgres redis minio minio-setup \
  designgen-api \
  2>&1 | tail -10

# 4. Ожидание готовности API
echo -e "${BLUE}==> Ожидание готовности API...${NC}"
MAX_WAIT=60
for i in $(seq 1 $MAX_WAIT); do
  if curl -sf --noproxy '*' -m 2 http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo -e "${GREEN}==> API готов (${i}s)${NC}"
    curl -s --noproxy '*' http://localhost:8080/actuator/health
    echo ""
    echo -e "${GREEN}==> Бэкенд: http://localhost:8080${NC}"
    echo -e "${YELLOW}    Логи: ./scripts/docker-logs.sh${NC}"
    exit 0
  fi
  sleep 1
  printf "."
done

echo ""
echo -e "${RED}==> ERROR: API не запустился за ${MAX_WAIT}s${NC}"
echo "  Логи: docker logs designgen-api --tail 50"
exit 1
