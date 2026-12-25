#!/usr/bin/env bash
# Запускает бэкенд в Docker: SSH-туннель + Privoxy + инфраструктура + API контейнер.
# Использование: ./scripts/start-backend.sh
set -euo pipefail

BACKEND_DIR="/home/pavel/repos/ai-designer/blueprint/designgen"

echo "==> 1/4: Проверка SSH-туннеля + Privoxy"
if ! pgrep -f "ssh.*1080" >/dev/null 2>&1; then
  echo "    SSH-туннель не запущен. Запускаю..."
  cd "$BACKEND_DIR"
  ./scripts/ssh-tunnel-up.sh
else
  echo "    SSH-туннель: OK"
fi

if ! pgrep -f "privoxy" >/dev/null 2>&1; then
  echo "    Privoxy не запущен. Проверьте /etc/privoxy/config (listen-address 0.0.0.0:8118)"
  exit 1
else
  echo "    Privoxy: OK"
fi

echo "==> 2/4: Остановка старых контейнеров"
cd "$BACKEND_DIR"
docker compose down --remove-orphans 2>&1 | tail -3

echo "==> 3/4: Запуск инфраструктуры + API"
docker compose up -d \
  postgres redis minio minio-setup \
  designgen-api \
  2>&1 | tail -5

echo "==> 4/4: Ожидание готовности API"
MAX_WAIT=60
for i in $(seq 1 $MAX_WAIT); do
  if curl -sf --noproxy '*' -m 2 http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo "    API готов (${i}s)"
    curl -s --noproxy '*' http://localhost:8080/actuator/health
    echo ""
    echo "==> Бэкенд запущен: http://localhost:8080"
    exit 0
  fi
  sleep 1
  printf "."
done

echo ""
echo "==> ERROR: API не запустился за ${MAX_WAIT}s"
echo "    Логи: docker logs designgen-api --tail 50"
exit 1
