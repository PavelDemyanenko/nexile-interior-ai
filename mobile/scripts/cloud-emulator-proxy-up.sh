#!/bin/bash
# scripts/cloud-emulator-proxy-up.sh
# Мост "эмулятор (Windows) -> облачный backend" для cloudDebug-сборки.
#
# Ни WSL само по себе (после unset http_proxy/https_proxy - см. ниже), ни тем более Windows-хост/
# эмулятор не достают тестовую ВМ напрямую по-разному: WSL может упираться
# в случайно выставленный системный http_proxy/https_proxy (проверить: env | grep -i proxy - если
# что-то указывает на посторонний прокси вроде 192.168.1.1:8090, это ложная тревога, а не реальный
# сетевой блок), а вот Windows/эмулятор блокируются на сетевом уровне по-настоящему (подтверждено
# curl/Invoke-WebRequest с обеих сторон - таймаут без всякого прокси).
#
# Изначально для моста планировался прыжок через VPS backend-репо (ssh-tunnel-up.sh, SOCKS5 + Privoxy
# forward-socks5t) - но в тесте выяснилось, что тот VPS сам не может достучаться до диапазона Yandex
# Cloud Compute (до yandex.ru прокси доходит, до 51.250.14.209 - нет). Раз эта машина и так видит
# облачную ВМ напрямую, мост проще: отдельный локальный Privoxy БЕЗ forward-socks5t (прямое
# подключение) + adb reverse, работает благодаря автоматическому WSL2 localhost-passthrough (тот же
# механизм, что уже даёт эмулятору достучаться до локального Docker-бэкенда на 8080).
#
# Использование:
#   ./scripts/cloud-emulator-proxy-up.sh [device]           # поднять мост (по умолчанию emulator-5554)
#   ./scripts/cloud-emulator-proxy-up.sh --down [device]    # снять мост
#   ./scripts/cloud-emulator-proxy-up.sh --check [device]   # проверить, что мост поднят и достаёт облако

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ADB="/mnt/c/Users/Pavel/AppData/Local/Android/Sdk/platform-tools/adb.exe"
PRIVOXY_PORT=8119
PRIVOXY_CONFIG="$SCRIPT_DIR/cloud-emulator-proxy.privoxy.conf"
PRIVOXY_PIDFILE="/tmp/cloud-emulator-proxy-privoxy.pid"
# Имя API в DNS (A-запись в Beget), а не <ip>.sslip.io: после аварии зоны a (11.10.2026) ВМ пересоздана в зоне d с
# другим IP, имя sslip.io старой ВМ перенаправить нельзя. Переопределение: CLOUD_HEALTH_URL=... ./scripts/...sh
CLOUD_HEALTH_URL="${CLOUD_HEALTH_URL:-http://10.0.2.2:8080/actuator/health}"

up_privoxy() {
    if ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        echo "Privoxy уже слушает :${PRIVOXY_PORT}."
        return 0
    fi
    privoxy --no-daemon "$PRIVOXY_CONFIG" > /tmp/cloud-emulator-proxy-privoxy.log 2>&1 &
    echo $! > "$PRIVOXY_PIDFILE"
    disown
    sleep 1
    if ! ss -tln 2>/dev/null | grep -q ":${PRIVOXY_PORT}"; then
        echo "Не удалось поднять Privoxy на :${PRIVOXY_PORT}. Лог:" >&2
        cat /tmp/cloud-emulator-proxy-privoxy.log >&2 2>/dev/null || true
        return 1
    fi
    echo "Privoxy поднят на 127.0.0.1:${PRIVOXY_PORT} (прямое подключение, без VPS)."
}

down_privoxy() {
    if [ -f "$PRIVOXY_PIDFILE" ]; then
        kill "$(cat "$PRIVOXY_PIDFILE")" 2>/dev/null || true
        rm -f "$PRIVOXY_PIDFILE"
    fi
    pkill -f "privoxy --no-daemon $PRIVOXY_CONFIG" 2>/dev/null || true
}

check_health() {
    local device="$1"
    echo -n "Проверка $CLOUD_HEALTH_URL через мост: "
    local out
    out=$(env -u http_proxy -u https_proxy curl -sS -m 10 --proxy "http://127.0.0.1:${PRIVOXY_PORT}" \
        -o /dev/null -w "%{http_code}" "$CLOUD_HEALTH_URL" 2>&1) || true
    echo "HTTP $out"
}

case "${1:-}" in
    --down)
        DEVICE="${2:-emulator-5554}"
        echo "Снимаю прокси-мост с $DEVICE..."
        "$ADB" -s "$DEVICE" shell settings put global http_proxy :0
        "$ADB" -s "$DEVICE" reverse --remove "tcp:$PRIVOXY_PORT" 2>/dev/null || true
        down_privoxy
        echo "Готово. Эмулятор снова использует обычный интернет; Privoxy для моста остановлен."
        ;;
    --check)
        DEVICE="${2:-emulator-5554}"
        "$ADB" -s "$DEVICE" shell settings get global http_proxy
        check_health "$DEVICE"
        ;;
    *)
        DEVICE="${1:-emulator-5554}"
        up_privoxy
        echo "Настраиваю adb reverse + системный прокси на $DEVICE..."
        "$ADB" -s "$DEVICE" reverse "tcp:$PRIVOXY_PORT" "tcp:$PRIVOXY_PORT"
        "$ADB" -s "$DEVICE" shell settings put global http_proxy "127.0.0.1:$PRIVOXY_PORT"
        echo -n "Текущее значение http_proxy на устройстве: "
        "$ADB" -s "$DEVICE" shell settings get global http_proxy
        check_health "$DEVICE"
        echo "Мост поднят. Не забудьте снять его после теста: $0 --down $DEVICE"
        ;;
esac
