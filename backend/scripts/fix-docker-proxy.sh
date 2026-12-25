#!/bin/bash
# scripts/fix-docker-proxy.sh
# Диагностика и исправление проблемы со stale docker-proxy / vpnkit — когда
# port-forward указывает на несуществующий IP контейнера (ghost), а реальный
# контейнер живёт в другой подсети. Причина: устаревший
# /var/lib/docker/network/files/local-kv.db.
#
# Симптомы:
#   • Контейнер healthy (docker ps), но запросы на host-порт уходят "в никуда"
#   • nc localhost:<port> подключается, но данные не доходят до контейнера
#   • Docker redis-cli видит ключи, а приложение — нет (или наоборот)
#   • docker inspect показывает IP 172.18.0.x, а port-forward — 172.19.0.x
#
# Использование:
#   ./scripts/fix-docker-proxy.sh              # диагностика + интерактивное исправление
#   ./scripts/fix-docker-proxy.sh --check       # только диагностика (dry-run)
#   ./scripts/fix-docker-proxy.sh --fix         # принудительно исправить

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"

# ─── Цвета ───
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
CYAN='\033[0;36m'
NC='\033[0m'

# ─── Хелперы вывода ───
log()  { echo -e "${GREEN}[$(date +%H:%M:%S)]${NC} $*"; }
warn() { echo -e "${YELLOW}[$(date +%H:%M:%S)] WARN:${NC} $*"; }
err()  { echo -e "${RED}[$(date +%H:%M:%S)] ERROR:${NC} $*" >&2; }
info() { echo -e "${CYAN}[$(date +%H:%M:%S)]${NC} $*"; }

# ─── Парсинг аргументов ───
MODE=""
for arg in "$@"; do
    case "$arg" in
        --check|-c)  MODE="check" ;;
        --fix|-f)    MODE="fix" ;;
        -h|--help)
            cat <<EOF
Использование: $0 [--check|--fix]
  --check, -c   Только диагностика (dry-run, без изменений)
  --fix,   -f   Принудительно исправить (без подтверждения)
  (без флага)   Диагностика + интерактивное исправление
EOF
            exit 0
            ;;
        *) err "Неизвестный аргумент: $arg"; exit 1 ;;
    esac
done

# ─── Проверка sudo ───
SUDO_PASS=""

run_sudo() {
    if [[ -n "${SUDO_PASS:-}" ]]; then
        echo "$SUDO_PASS" | sudo -S "$@"
    else
        sudo "$@"
    fi
}

ask_sudo_pass() {
    if [[ $EUID -eq 0 ]]; then
        return 0
    fi
    if sudo -n true 2>/dev/null; then
        return 0
    fi
    warn "Потребуются права sudo для перезапуска Docker."
    echo -n "Введите sudo-пароль (или Ctrl+C для отмены): "
    read -s SUDO_PASS
}

# ─── Проверка наличия Docker ───
if ! command -v docker &>/dev/null; then
    err "Docker не найден. Установите Docker и запустите скрипт снова."
    exit 1
fi

# ─── Определение Docker-среды ───
detect_docker_env() {
    local docker_info
    docker_info=$(docker info 2>/dev/null || true)

    if echo "$docker_info" | grep -q "Docker Desktop"; then
        echo "docker-desktop"
    elif echo "$docker_info" | grep -q "Rootless"; then
        echo "rootless"
    else
        echo "standard"
    fi
}

DOCKER_ENV=$(detect_docker_env)

# ─── Получение IP-адреса port-forward для конкретного host-порта ───
get_proxy_ip() {
    local host_port="$1"

    # Метод 1: docker-proxy процессы (standard Docker на Linux)
    local proxy_ip
    proxy_ip=$(ps aux 2>/dev/null \
                | grep 'docker-proxy' \
                | grep -v 'grep' \
                | grep "host-port ${host_port} " \
                | grep -oE 'container-ip [0-9.]+' \
                | awk '{print $2}' \
                | head -1 || true)
    if [[ -n "$proxy_ip" ]]; then
        echo "$proxy_ip"
        return 0
    fi

    # Метод 2: iptables DNAT (standard Docker на Linux с iptables)
    proxy_ip=$(run_sudo iptables -t nat -L DOCKER -n 2>/dev/null \
                | grep "dpt:${host_port}" \
                | grep -oE 'to:[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' \
                | sed 's/to://' \
                | head -1 || true)
    if [[ -n "$proxy_ip" ]]; then
        echo "$proxy_ip"
        return 0
    fi

    # Метод 3: Docker Desktop / vpnkit — нет прямого способа получить IP,
    #           проверяем через nc (доступность порта)
    echo ""
    return 1
}

# ─── Проверка доступности порта (TCP connect) ───
check_port() {
    local host="$1"
    local port="$2"
    local timeout="${3:-2}"

    if command -v nc &>/dev/null; then
        nc -z -w"$timeout" "$host" "$port" 2>/dev/null && return 0 || return 1
    elif command -v bash &>/dev/null; then
        # bash built-in: /dev/tcp
        (echo > "/dev/tcp/${host}/${port}") &>/dev/null && return 0 || return 1
    fi
    return 1
}

# ─── Диагностика ───
diagnose() {
    local issues=0

    echo ""
    info "═══════════════════════════════════════════════════════════════"
    info "  Диагностика docker port-forward"
    info "  Docker environment: $DOCKER_ENV"
    info "═══════════════════════════════════════════════════════════════"
    echo ""

    # 1. Собираем контейнеры с published-портами
    local containers
    containers=$(docker ps --format '{{.Names}}\t{{.Ports}}\t{{.Status}}' 2>/dev/null || true)

    if [[ -z "$containers" ]]; then
        warn "Нет запущенных контейнеров."
        return 0
    fi

    printf "  %-22s %-8s %-14s %-14s %-8s %s\n" "Контейнер" "Порт" "ActualIP" "ProxyIP" "TCP" "Статус"
    echo "  ────────────────────────────────────────────────────────────────────────────────────"

    while IFS=$'\t' read -r name ports status; do
        [[ -z "$name" ]] && continue

        # Парсим host-порты из формата "0.0.0.0:5432->5432/tcp,..."
        local host_ports=()
        while IFS= read -r hp; do
            [[ -n "$hp" ]] && host_ports+=("$hp")
        done < <(echo "$ports" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | sed 's/.*://' | sort -u || true)

        [[ ${#host_ports[@]} -eq 0 ]] && continue

        # Реальный IP контейнера
        local actual_ip
        actual_ip=$(docker inspect "$name" --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' 2>/dev/null || echo "N/A")

        for hp in "${host_ports[@]}"; do
            local proxy_ip
            proxy_ip=$(get_proxy_ip "$hp" 2>/dev/null || true)

            # Проверяем TCP-доступность
            local tcp_status
            if check_port "127.0.0.1" "$hp" 2; then
                tcp_status="${GREEN}✓${NC}"
            else
                tcp_status="${RED}✗${NC}"
            fi

            local status_icon="${GREEN}✓ OK${NC}"
            local status_text=""

            if [[ -z "$proxy_ip" ]]; then
                # Не удалось определить proxy_ip (Docker Desktop / vpnkit)
                if check_port "127.0.0.1" "$hp" 2; then
                    status_icon="${GREEN}✓ OK${NC}"
                else
                    status_icon="${RED}✗ PORT DOWN${NC}"
                    ((issues++))
                    status_text=" — порт $hp не отвечает"
                fi
            elif [[ "$proxy_ip" != "$actual_ip" ]]; then
                status_icon="${RED}✗ MISMATCH${NC}"
                ((issues++))
                status_text=" — proxy→$proxy_ip, контейнер→$actual_ip"
            fi

            printf "  %-22s %-8s %-14s %-14s %b     %b%s\n" \
                "$name" "$hp" "$actual_ip" "${proxy_ip:--}" "$tcp_status" "$status_icon" "$status_text"
        done
    done < <(echo "$containers")

    echo ""

    # 2. Проверяем stale local-kv.db
    local kvdb="/var/lib/docker/network/files/local-kv.db"
    local kvdb_info="не найден"
    if run_sudo test -f "$kvdb" 2>/dev/null; then
        local kvdb_size kvdb_mtime
        kvdb_size=$(run_sudo stat -c '%s' "$kvdb" 2>/dev/null || echo "?")
        kvdb_mtime=$(run_sudo stat -c '%y' "$kvdb" 2>/dev/null | cut -d. -f1 || echo "?")
        kvdb_info="${kvdb_size} bytes, modified: ${kvdb_mtime}"
    fi

    # 3. Проверяем рассинхронизацию подсетей
    local proxy_ips docker_ips
    proxy_ips=$(ps aux 2>/dev/null \
                | grep 'docker-proxy' | grep -v 'grep' \
                | grep -oE 'container-ip [0-9.]+' \
                | awk '{print $2}' | sort -u || true)
    if [[ -z "$proxy_ips" ]]; then
        # fallback: iptables
        proxy_ips=$(run_sudo iptables -t nat -L DOCKER -n 2>/dev/null \
                    | grep -oE 'to:[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' \
                    | sed 's/to://' | sort -u || true)
    fi

    docker_ips=$(docker network inspect designgen-network \
                    --format '{{range .Containers}}{{.IPv4Address}} {{end}}' 2>/dev/null \
                    | tr ' ' '\n' | sed 's|/.*||' | sort -u || true)

    local stale_ips=()
    while IFS= read -r ip; do
        [[ -z "$ip" ]] && continue
        if ! echo "$docker_ips" | grep -q "^${ip}$"; then
            stale_ips+=("$ip")
        fi
    done < <(echo "$proxy_ips")

    # ─── Отчёт ───
    echo -e "  ${CYAN}── Отчёт ──${NC}"
    echo "    Docker environment:      $DOCKER_ENV"
    echo "    local-kv.db:              $kvdb_info"
    echo "    docker-proxy IP-адреса:   $(echo "$proxy_ips" | tr '\n' ' ')"
    echo "    docker inspect IP-адреса: $(echo "$docker_ips" | tr '\n' ' ')"

    if [[ ${#stale_ips[@]} -gt 0 ]]; then
        echo -e "    ${RED}Stale IP (ghost):${NC}          ${stale_ips[*]}"
    else
        echo -e "    ${GREEN}Stale IP:${NC}                   нет"
    fi
    echo ""

    if [[ $issues -gt 0 || ${#stale_ips[@]} -gt 0 ]]; then
        err "Обнаружена проблема: port-forward указывает на stale IP-адреса."
        echo ""
        return 1
    fi

    log "Все port-forward'ы корректны. Проблем не обнаружено."
    return 0
}

# ─── Исправление ───
fix() {
    log "Начинаю исправление docker port-forward..."

    # 1. Останавливаем docker-compose
    if [[ -f "$PROJECT_ROOT/docker-compose.yml" ]]; then
        log "Останавливаю docker-compose..."
        cd "$PROJECT_ROOT"
        docker compose down 2>&1 | tail -5
    fi

    # 2. Останавливаем Docker daemon
    log "Останавливаю Docker daemon..."
    run_sudo systemctl stop docker 2>&1 || true
    run_sudo systemctl stop docker.socket 2>&1 || true
    sleep 3

    # 3. Удаляем stale local-kv.db
    local kvdb="/var/lib/docker/network/files/local-kv.db"
    if run_sudo test -f "$kvdb" 2>/dev/null; then
        log "Удаляю stale local-kv.db..."
        run_sudo rm -f "$kvdb"
        log "Удалён $kvdb"
    else
        info "local-kv.db не найден — пропускаю."
    fi

    # 4. Запускаем Docker daemon
    log "Запускаю Docker daemon..."
    run_sudo systemctl start docker 2>&1
    sleep 5

    if ! docker info &>/dev/null; then
        err "Docker не запустился. Проверьте: sudo systemctl status docker"
        exit 1
    fi
    log "Docker daemon запущен."

    # 5. Поднимаем docker-compose
    if [[ -f "$PROJECT_ROOT/docker-compose.yml" ]]; then
        log "Запускаю docker-compose..."
        cd "$PROJECT_ROOT"
        docker compose up -d 2>&1 | tail -10
        log "Ожидаю healthcheck контейнеров..."
        sleep 15
    fi

    log "Исправление завершено."
}

# ─── Верификация ───
verify() {
    log "Верификация port-forward'ов..."

    local all_ok=true
    local containers
    containers=$(docker ps --format '{{.Names}}\t{{.Ports}}' 2>/dev/null || true)

    while IFS=$'\t' read -r name ports; do
        [[ -z "$name" ]] && continue

        local host_ports=()
        while IFS= read -r hp; do
            [[ -n "$hp" ]] && host_ports+=("$hp")
        done < <(echo "$ports" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | sed 's/.*://' | sort -u || true)

        [[ ${#host_ports[@]} -eq 0 ]] && continue

        local actual_ip
        actual_ip=$(docker inspect "$name" --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' 2>/dev/null || echo "N/A")

        for hp in "${host_ports[@]}"; do
            local proxy_ip
            proxy_ip=$(get_proxy_ip "$hp" 2>/dev/null || true)

            if [[ -z "$proxy_ip" ]]; then
                if check_port "127.0.0.1" "$hp" 2; then
                    log "$name:$hp — OK (TCP connect)"
                else
                    err "$name:$hp — PORT DOWN"
                    all_ok=false
                fi
            elif [[ "$proxy_ip" != "$actual_ip" ]]; then
                err "$name:$hp — STILL MISMATCH: proxy=$proxy_ip, actual=$actual_ip"
                all_ok=false
            else
                log "$name:$hp — OK (IP: $actual_ip)"
            fi
        done
    done < <(echo "$containers")

    echo ""
    if $all_ok; then
        log "Все port-forward'ы корректны."
        return 0
    else
        err "Некоторые port-forward'ы всё ещё некорректны. Попробуйте перезапустить скрипт."
        return 1
    fi
}

# ─── Главная логика ───
case "$MODE" in
    check)
        ask_sudo_pass
        diagnose
        ;;
    fix)
        ask_sudo_pass
        fix
        verify
        ;;
    "")
        ask_sudo_pass
        if diagnose; then
            exit 0
        fi
        echo ""
        warn "Рекомендуемое исправление:"
        echo "  1. docker compose down"
        echo "  2. sudo systemctl stop docker docker.socket"
        echo "  3. sudo rm -f /var/lib/docker/network/files/local-kv.db"
        echo "  4. sudo systemctl start docker"
        echo "  5. docker compose up -d"
        echo ""
        read -p "$(echo -e ${CYAN}Выполнить исправление сейчас? [y/N]${NC}) " confirm
        if [[ "$confirm" =~ ^[Yy]$ ]]; then
            fix
            verify
        else
            info "Отменено. Запустите скрипт с --fix для принудительного исправления."
        fi
        ;;
esac
