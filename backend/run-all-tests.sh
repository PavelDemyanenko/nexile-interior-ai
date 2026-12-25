#!/usr/bin/env bash
#
# run-all-tests.sh — запускает все unit- и integration-тесты проекта DesignGen.
#
# Включает:
#   • Unit-тесты (surefire) во всех модулях
#   • Integration-тесты (failsafe) в designgen-api через Testcontainers
#     (PostgreSQL 15, LocalStack S3/SQS, Redis 7)
#   • Качественные проверки: PMD, Checkstyle, SpotBugs
#
# Usage:
#   ./run-all-tests.sh              # полная очистка + все тесты + quality
#   ./run-all-tests.sh --no-clean   # без clean (инкрементальная сборка)
#   ./run-all-tests.sh --quick      # без quality-плагинов (только тесты)
#   ./run-all-tests.sh --module designgen-application   # только один модуль
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$SCRIPT_DIR"
DOCKER_PROXY_SCRIPT="$PROJECT_DIR/scripts/docker-tcp-proxy.sh"
DOCKER_PROXY_LOG="/tmp/docker-tcp-proxy.log"

# ─── Цвета ───
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

log()  { echo -e "${CYAN}[$(date +%H:%M:%S)]${NC} $*"; }
ok()   { echo -e "${GREEN}[$(date +%H:%M:%S)] ✓ $*${NC}"; }
warn() { echo -e "${YELLOW}[$(date +%H:%M:%S)] ⚠ $*${NC}"; }
err()  { echo -e "${RED}[$(date +%H:%M:%S)] ✗ $*${NC}" >&2; }

# ─── Парсинг аргументов ───
DO_CLEAN=true
QUICK=false
MODULE=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --no-clean) DO_CLEAN=false; shift ;;
        --quick)    QUICK=true; shift ;;
        --module)   MODULE="$2"; shift 2 ;;
        --help|-h)
            head -16 "$0" | tail -14
            exit 0 ;;
        *) err "Неизвестный аргумент: $1"; exit 1 ;;
    esac
done

# ─── Проверка Docker ───
check_docker() {
    if ! command -v docker &>/dev/null; then
        warn "docker CLI не найден — проверяю только сокет"
    fi
    if [ ! -S /var/run/docker.sock ]; then
        err "Docker сокет /var/run/docker.sock не найден"
        err "Убедитесь, что Docker daemon запущен"
        exit 1
    fi
}

# ─── TCP-прокси для Testcontainers на WSL2 ───
start_docker_proxy() {
    # Если прокси уже слушает 2375 — ничего не делаем
    if ss -tlnp 2>/dev/null | grep -q ':2375 '; then
        log "TCP-прокси 127.0.0.1:2375 уже запущен"
        return 0
    fi

    if [ ! -f "$DOCKER_PROXY_SCRIPT" ]; then
        err "TCP-прокси скрипт не найден: $DOCKER_PROXY_SCRIPT"
        exit 1
    fi

    log "Запускаю TCP-прокси: 127.0.0.1:2375 → /var/run/docker.sock"
    nohup "$DOCKER_PROXY_SCRIPT" > "$DOCKER_PROXY_LOG" 2>&1 &
    local proxy_pid=$!
    sleep 1

    if ss -tlnp 2>/dev/null | grep -q ':2375 '; then
        ok "TCP-прокси запущен (PID $proxy_pid)"
    else
        err "TCP-прокси не смог запуститься. Лог:"
        cat "$DOCKER_PROXY_LOG" >&2
        exit 1
    fi
}

# ─── Настройка ~/.testcontainers.properties ───
configure_testcontainers() {
    local tc_props="$HOME/.testcontainers.properties"
    log "Настройка $tc_props"

    # Testcontainers иногда перезаписывает файл — принудительно ставим правильную strategy
    cat > "$tc_props" << 'EOF'
#Managed by run-all-tests.sh
docker.client.strategy=org.testcontainers.dockerclient.EnvironmentAndSystemPropertyClientProviderStrategy
docker.host=tcp://127.0.0.1:2375
EOF

    ok "testcontainers.properties настроен (EnvironmentAndSystemPropertyClientProviderStrategy)"
}

# ─── Сборка Maven-команды ───
build_maven_command() {
    local cmd="mvn"

    if $DO_CLEAN; then
        cmd="$cmd clean"
    fi
    cmd="$cmd verify -Pquality"

    # Модуль или весь проект
    if [[ -n "$MODULE" ]]; then
        cmd="$cmd -pl $MODULE -am"
    fi

    # Quick-режим: пропускаем quality-плагины
    if $QUICK; then
        cmd="$cmd -Dpmd.skip=true -Dcpd.skip=true -Dcheckstyle.skip=true -Dspotbugs.skip=true -Djacoco.skip=true"
    fi

    # Failsafe не должен падать, если в каком-то модуле нет integration-тестов
    cmd="$cmd -Dfailsafe.failIfNoSpecifiedTests=false"

    echo "$cmd"
}

# ─── Подсчёт результатов ───
print_summary() {
    echo ""
    echo "═══════════════════════════════════════════════════════════════"
    echo "  ИТОГИ ТЕСТИРОВАНИЯ"
    echo "═══════════════════════════════════════════════════════════════"

    local total_unit=0 total_unit_fail=0 total_unit_err=0
    local total_it=0  total_it_fail=0  total_it_err=0

    # Unit-тесты (surefire) — по всем модулям
    echo ""
    echo "  Unit-тесты (surefire):"
    for m in designgen-shared designgen-domain designgen-infrastructure designgen-billing designgen-application; do
        local dir="$PROJECT_DIR/$m/target/surefire-reports"
        if [ -d "$dir" ]; then
            local stats
            stats=$(grep -h "Tests run:" "$dir"/*.txt 2>/dev/null | awk -F'[ ,]' '{r+=$3; f+=$5; e+=$7} END {print r+0, f+0, e+0}')
            read -r r f e <<< "$stats"
            if [[ $r -gt 0 ]]; then
                printf "    %-30s %3d tests" "$m" "$r"
                if [[ $f -gt 0 || $e -gt 0 ]]; then
                    printf "  ${RED}%d fail, %d err${NC}\n" "$f" "$e"
                else
                    printf "  ${GREEN}✓${NC}\n"
                fi
                total_unit=$((total_unit + r))
                total_unit_fail=$((total_unit_fail + f))
                total_unit_err=$((total_unit_err + e))
            fi
        fi
    done

    # Integration-тесты (failsafe) — в designgen-api
    echo ""
    echo "  Integration-тесты (failsafe, Testcontainers):"
    local it_dir="$PROJECT_DIR/designgen-api/target/failsafe-reports"
    if [ -d "$it_dir" ]; then
        for f in "$it_dir"/*.txt; do
            if [ -f "$f" ]; then
                local name
                name=$(basename "$f" .txt)
                # Короткое имя класса без пакета
                name=${name##*.}
                local stats
                stats=$(grep -h "Tests run:" "$f" 2>/dev/null | head -1 | awk -F'[ ,]' '{print $3+0, $5+0, $7+0}')
                read -r r f_err e <<< "$stats"
                if [[ $r -gt 0 ]]; then
                    printf "    %-40s %3d tests" "$name" "$r"
                    if [[ $f_err -gt 0 || $e -gt 0 ]]; then
                        printf "  ${RED}%d fail, %d err${NC}\n" "$f_err" "$e"
                    else
                        printf "  ${GREEN}✓${NC}\n"
                    fi
                    total_it=$((total_it + r))
                    total_it_fail=$((total_it_fail + f_err))
                    total_it_err=$((total_it_err + e))
                fi
            fi
        done
    else
        echo "    (нет failsafe-отчётов — integration-тесты не запускались)"
    fi

    echo ""
    echo "───────────────────────────────────────────────────────────────"
    printf "  Unit:          %3d tests, " "$total_unit"
    if [[ $total_unit_fail -eq 0 && $total_unit_err -eq 0 ]]; then
        printf "${GREEN}0 fail, 0 err${NC}\n"
    else
        printf "${RED}%d fail, %d err${NC}\n" "$total_unit_fail" "$total_unit_err"
    fi

    printf "  Integration:   %3d tests, " "$total_it"
    if [[ $total_it_fail -eq 0 && $total_it_err -eq 0 ]]; then
        printf "${GREEN}0 fail, 0 err${NC}\n"
    else
        printf "${RED}%d fail, %d err${NC}\n" "$total_it_fail" "$total_it_err"
    fi

    local grand_total=$((total_unit + total_it))
    local grand_fail=$((total_unit_fail + total_it_fail))
    local grand_err=$((total_unit_err + total_it_err))
    echo "───────────────────────────────────────────────────────────────"
    printf "  ВСЕГО:         %3d tests" "$grand_total"
    if [[ $grand_fail -eq 0 && $grand_err -eq 0 ]]; then
        printf "  ${GREEN}✓ ALL PASSED${NC}\n"
    else
        printf "  ${RED}%d fail, %d err${NC}\n" "$grand_fail" "$grand_err"
    fi
    echo "═══════════════════════════════════════════════════════════════"

    if [[ $grand_fail -gt 0 || $grand_err -gt 0 ]]; then
        return 1
    fi
    return 0
}

# ─── Главная логика ───
main() {
    log "Запуск всех тестов DesignGen"
    log "Проект: $PROJECT_DIR"
    log "Clean: $DO_CLEAN | Quick: $QUICK | Module: ${MODULE:-все}"
    echo ""

    # 1. Проверяем Docker
    check_docker

    # 2. Поднимаем TCP-прокси
    start_docker_proxy

    # 3. Настраиваем Testcontainers
    configure_testcontainers

    # 4. Собираем Maven-команду
    local maven_cmd
    maven_cmd=$(build_maven_command)
    log "Maven команда: $maven_cmd"
    echo ""

    # 5. Запускаем
    local start_time=$SECONDS
    (
        cd "$PROJECT_DIR"
        export HTTP_PROXY="" HTTPS_PROXY="" http_proxy="" https_proxy=""
        export NO_PROXY="*" no_proxy="*"
        export DOCKER_HOST=tcp://127.0.0.1:2375
        export DOCKER_API_VERSION=1.41
        export JAVA_TOOL_OPTIONS="-Ddocker.host=tcp://127.0.0.1:2375 -Dapi.version=1.41 -Dhttp.proxyHost= -Dhttps.proxyHost= -Dhttp.nonProxyHosts=*"

        eval "$maven_cmd"
    )
    local mvn_exit=$?
    local elapsed=$((SECONDS - start_time))
    local mins=$((elapsed / 60))
    local secs=$((elapsed % 60))

    echo ""
    log "Время выполнения: ${mins}m ${secs}s"

    # 6. Выводим итоги
    print_summary
    local summary_exit=$?

    if [[ $mvn_exit -ne 0 ]]; then
        err "Maven завершился с кодом $mvn_exit"
        exit $mvn_exit
    fi

    if [[ $summary_exit -ne 0 ]]; then
        err "Есть проваленные тесты"
        exit 1
    fi

    ok "Все тесты успешно пройдены!"
}

main "$@"
