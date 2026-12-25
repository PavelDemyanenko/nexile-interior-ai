#!/usr/bin/env bash
# TCP-прокси: 127.0.0.1:2375 -> /var/run/docker.sock
#
# Используется Testcontainers на WSL2, где Java-клиент Docker не может
# напрямую подключиться к Unix-сокету.
#
# Заменяет более раннюю версию на чистом Python (docker-tcp-proxy.py):
# её собственный select()-based форвардинг не был потокобезопасным при
# нескольких одновременных соединениях (несколько потоков делят одну и ту
# же пару сокетов в bidirectional forwarding) — под нагрузкой от
# Testcontainers, которая держит много параллельных соединений сразу для
# 2-3 контейнеров, это давало "Connection reset by peer" и
# "Bad file descriptor" и ломало запуск контейнеров непредсказуемо.
# socat -fork порождает отдельный процесс на каждое соединение, поэтому
# этой проблемы нет.
#
# Запуск:
#   ./scripts/docker-tcp-proxy.sh &
#
# Проверка:
#   curl --noproxy '*' http://127.0.0.1:2375/version

set -euo pipefail

LISTEN_HOST="127.0.0.1"
LISTEN_PORT="2375"
SOCK_PATH="/var/run/docker.sock"

if ! command -v socat >/dev/null 2>&1; then
    echo "socat не найден. Установите: sudo apt install socat" >&2
    exit 1
fi

if ss -tln 2>/dev/null | grep -q ":${LISTEN_PORT} "; then
    echo "Порт ${LISTEN_PORT} уже занят. Возможно, прокси уже запущен." >&2
    echo "Проверьте: ss -tlnp | grep ${LISTEN_PORT}" >&2
    exit 1
fi

echo "Proxy listening ${LISTEN_HOST}:${LISTEN_PORT} -> ${SOCK_PATH}"
exec socat TCP-LISTEN:${LISTEN_PORT},bind=${LISTEN_HOST},reuseaddr,fork UNIX-CONNECT:${SOCK_PATH}
