#!/bin/bash
# scripts/ssh-tunnel-up.sh
# Поднимает SSH SOCKS5-туннель через VPS (Амстердам) для обхода региональных
# ограничений Google GenAI API. Также запускает Privoxy как HTTP-прокси поверх SOCKS.
#
# Архитектура:
#   Google GenAI API → Privoxy (127.0.0.1:8118, HTTP) → SSH SOCKS5 (127.0.0.1:1080) → VPS → Internet
#
# Использование:
#   ./scripts/ssh-tunnel-up.sh          # поднять туннель + privoxy
#   ./scripts/ssh-tunnel-up.sh --check  # проверить статус
#   ./scripts/ssh-tunnel-up.sh --down   # остановить туннель + privoxy

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"

# ─── Конфигурация ───
VPS_HOST="${VPS_HOST:-}"   # your OpenRouter egress VPS; a dyn-DNS name is preferred over a raw IP
VPS_USER="root"
SSH_KEY="$HOME/.ssh/id_vps"
SOCKS_PORT=1080
PRIVOXY_PORT=8118
PRIVOXY_CONFIG="/etc/privoxy/config"
PRIVOXY_PIDFILE="/tmp/designgen-privoxy.pid"

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

log()  { echo -e "${GREEN}[$(date +%H:%M:%S)]${NC} $*"; }
warn() { echo -e "${YELLOW}[$(date +%H:%M:%S)] WARN:${NC} $*"; }
err()  { echo -e "${RED}[$(date +%H:%M:%S)] ERROR:${NC} $*" >&2; }

# ─── Проверка статуса ───
check_status() {
    local status="ok"
    local socks_pid privoxy_pid

    socks_pid=$(ss -tlnp 2>/dev/null | grep ":${SOCKS_PORT}" | grep -oP 'pid=\K\d+' | head -1 || true)
    # Privoxy runs as a different user — ss without sudo can't see PID.
    # Check by port listening instead.
    if ss -tln 2>/dev/null | grep -q ":${SOCKS_PORT}"; then
        if [ -n "$socks_pid" ]; then
            log "SSH SOCKS5 туннель: ✓ (PID $socks_pid, порт $SOCKS_PORT)"
        else
            log "SSH SOCKS5 туннель: ✓ (порт $SOCKS_PORT)"
        fi
    else
        warn "SSH SOCKS5 туннель: ✗ (порт $SOCKS_PORT свободен)"
        status="down"
    fi

    privoxy_pid=$(ss -tlnp 2>/dev/null | grep ":${PRIVOXY_PORT}" | grep -oP 'pid=\K\d+' | head -1 || true)
    if ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        if [ -n "$privoxy_pid" ]; then
            log "Privoxy HTTP-прокси: ✓ (PID $privoxy_pid, порт $PRIVOXY_PORT)"
        else
            log "Privoxy HTTP-прокси: ✓ (порт $PRIVOXY_PORT)"
        fi
    else
        warn "Privoxy HTTP-прокси: ✗ (порт $PRIVOXY_PORT свободен)"
        status="down"
    fi

    if [ "$status" = "ok" ]; then
        log "Все компоненты туннеля работают."
    else
        warn "Туннель не полностью запущен. Запустите: $0 (без аргументов)"
    fi
    return 0
}

# ─── Остановка ───
down_tunnel() {
    log "Остановка туннеля..."

    # SSH SOCKS — запущен от текущего пользователя, PID виден
    local socks_pid
    socks_pid=$(ss -tlnp 2>/dev/null | grep ":${SOCKS_PORT}" | grep -oP 'pid=\K\d+' | head -1 || true)
    if [ -n "$socks_pid" ]; then
        kill "$socks_pid" 2>/dev/null || true
        log "SSH SOCKS (PID $socks_pid) остановлен."
    elif ss -tln 2>/dev/null | grep -q ":${SOCKS_PORT}"; then
        # PID не виден (другой пользователь) — pkill по имени
        pkill -f "ssh.*-D ${SOCKS_PORT}" 2>/dev/null || true
        log "SSH SOCKS (порт $SOCKS_PORT) остановлен через pkill."
    fi

    # Privoxy — может быть запущен от пользователя privoxy (systemd) или от нас
    local privoxy_pid
    privoxy_pid=$(ss -tlnp 2>/dev/null | grep ":${PRIVOXY_PORT}" | grep -oP 'pid=\K\d+' | head -1 || true)
    if [ -n "$privoxy_pid" ]; then
        kill "$privoxy_pid" 2>/dev/null || true
        log "Privoxy (PID $privoxy_pid) остановлен."
    elif ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        # PID не виден — останавливаем через systemd или pkill
        sudo systemctl stop privoxy 2>/dev/null || sudo pkill -x privoxy 2>/dev/null || true
        log "Privoxy (порт $PRIVOXY_PORT) остановлен."
    fi
    [ -f "$PRIVOXY_PIDFILE" ] && rm -f "$PRIVOXY_PIDFILE"

    log "Туннель остановлен."
}

# ─── Настройка Privoxy (одноразово) ───
setup_privoxy() {
    if [ ! -f "$PRIVOXY_CONFIG" ]; then
        err "Privoxy не установлен. Установите: sudo apt-get install -y privoxy"
        return 1
    fi

    # Проверяем, настроен ли forward-socks5t
    if ! grep -q 'forward-socks5t / 127.0.0.1:' "$PRIVOXY_CONFIG" 2>/dev/null; then
        warn "Privoxy не настроен. Добавляю forward-socks5t..."
        echo "forward-socks5t / 127.0.0.1:${SOCKS_PORT} ." | sudo tee -a "$PRIVOXY_CONFIG" > /dev/null
        echo "listen-address 127.0.0.1:${PRIVOXY_PORT}" | sudo tee -a "$PRIVOXY_CONFIG" > /dev/null
        log "Privoxy настроен: HTTP :${PRIVOXY_PORT} → SOCKS5 :${SOCKS_PORT}"
    fi
}

# ─── Запуск SSH SOCKS-туннеля ───
up_ssh_tunnel() {
    # Проверка SSH-ключа
    if [ ! -f "$SSH_KEY" ]; then
        err "SSH-ключ не найден: $SSH_KEY"
        warn "Создайте ключ и скопируйте на VPS:"
        warn "  ssh-keygen -t ed25519 -f $SSH_KEY -N ''"
        warn "  ssh-copy-id -i $SSH_KEY ${VPS_USER}@${VPS_HOST}"
        return 1
    fi
    chmod 600 "$SSH_KEY" 2>/dev/null || true

    # Проверка — уже запущен?
    if ss -tln 2>/dev/null | grep -q ":${SOCKS_PORT}"; then
        log "SSH SOCKS-туннель уже запущен (порт $SOCKS_PORT)."
        return 0
    fi

    log "Запуск SSH SOCKS5-туннеля → ${VPS_USER}@${VPS_HOST}:${SOCKS_PORT} ..."
    nohup ssh -i "$SSH_KEY" -D "$SOCKS_PORT" -N -o ServerAliveInterval=60 -o ServerAliveCountMax=3 \
        -o ExitOnForwardFailure=yes -o StrictHostKeyChecking=accept-new \
        "${VPS_USER}@${VPS_HOST}" > /tmp/designgen-ssh-tunnel.log 2>&1 &
    local ssh_pid=$!
    sleep 3

    if ss -tln 2>/dev/null | grep -q ":${SOCKS_PORT}"; then
        log "SSH SOCKS5-туннель запущен ✓ (PID $ssh_pid, порт $SOCKS_PORT)"
    else
        err "Не удалось запустить SSH-туннель. Лог:"
        cat /tmp/designgen-ssh-tunnel.log 2>/dev/null || true
        return 1
    fi
}

# ─── Запуск Privoxy ───
up_privoxy() {
    if ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        log "Privoxy уже запущен (порт $PRIVOXY_PORT)."
        return 0
    fi

    setup_privoxy || return 1

    log "Запуск Privoxy на 127.0.0.1:${PRIVOXY_PORT}..."
    # Останавливаем системный privoxy если есть
    sudo systemctl stop privoxy 2>/dev/null || true
    # Запускаем вручную (без systemd, чтобы не блокировать порт)
    sudo privoxy --no-actions /etc/privoxy/config > /tmp/designgen-privoxy.log 2>&1 &
    echo $! > "$PRIVOXY_PIDFILE"
    sleep 2

    if ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        log "Privoxy запущен ✓ (порт $PRIVOXY_PORT)"
    else
        err "Не удалось запустить Privoxy. Лог:"
        cat /tmp/designgen-privoxy.log 2>/dev/null || true
        return 1
    fi
}

# ─── Запуск всего ───
up_all() {
    log "=== Запуск туннеля для Google GenAI API ==="
    log "VPS: ${VPS_USER}@${VPS_HOST}"
    log "Маршрут: App → Privoxy(:${PRIVOXY_PORT}) → SOCKS5(:${SOCKS_PORT}) → VPS → Google API"
    echo ""

    up_ssh_tunnel || return 1
    up_privoxy || return 1

    echo ""
    log "=== Туннель готов ==="
    log "JVM proxy args для приложения:"
    log "  -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=${PRIVOXY_PORT}"
    log "  -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=${PRIVOXY_PORT}"
    log "  -Dhttp.nonProxyHosts=localhost|127.0.0.1"
    echo ""
    log "Проверка: curl --proxy http://127.0.0.1:${PRIVOXY_PORT} https://generativelanguage.googleapis.com/"
}

# ─── CLI ───
case "${1:-up}" in
    --check)  check_status ;;
    --down)  down_tunnel ;;
    up|"")   up_all ;;
    -h|--help)
        echo "Использование: $0 [--up|--check|--down]"
        echo "  (без аргументов)  — поднять туннель + privoxy"
        echo "  --check           — проверить статус"
        echo "  --down            — остановить туннель + privoxy"
        ;;
    *)
        err "Неизвестная команда: $1"
        echo "Использование: $0 [--up|--check|--down]"
        exit 1
        ;;
esac
