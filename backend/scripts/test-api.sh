#!/bin/bash
# scripts/test-api.sh
# Примеры curl-запросов для ручного тестирования DesignGen API.
# Предварительно запустите приложение: ./scripts/run-google-genai.sh
#
# Использование:
#   ./scripts/test-api.sh                # все тесты
#   ./scripts/test-api.sh upload         # только upload
#   ./scripts/test-api.sh generate       # только generate
#   ./scripts/test-api.sh presets        # только presets
#   ./scripts/test-api.sh products      # только products
#   ./scripts/test-api.sh subscription  # только subscription
#   ./scripts/test-api.sh orders        # только orders

set -euo pipefail

# ─── Конфигурация ───
BASE_URL="${BASE_URL:-http://localhost:8080}"
IMAGE_DIR="${IMAGE_DIR:-/home/pavel/repos/ai-designer/images}"
TEST_IMAGE="${IMAGE_DIR}/test_room.jpg"

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

PASS=0
FAIL=0
declare -a RESULTS

log()  { echo -e "${GREEN}[$(date +%H:%M:%S)]${NC} $*"; }
info() { echo -e "${CYAN}  →${NC} $*"; }
ok()   { PASS=$((PASS+1)); RESULTS+=("✓ $1"); }
fail() { FAIL=$((FAIL+1)); RESULTS+=("✗ $1 — $2"); }

# ─── Утилиты ───
json_pp() {
    python3 -m json.tool 2>/dev/null || cat
}

# ─── 1. Health ───
test_health() {
    log "Health check"
    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/actuator/health" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "Health: ${code}"
    else
        fail "Health" "HTTP ${code}"
    fi
}

# ─── 2. Upload ───
test_upload() {
    log "Upload image"
    if [ ! -f "$TEST_IMAGE" ]; then
        fail "Upload" "Файл не найден: $TEST_IMAGE"
        return
    fi
    local resp code image_path
    resp=$(curl -s --noproxy '*' --max-time 15 -X POST "${BASE_URL}/api/v1/uploads" \
        -F "file=@${TEST_IMAGE}" 2>/dev/null)
    code=$?
    image_path=$(echo "$resp" | python3 -c "import sys,json; print(json.load(sys.stdin).get('imagePath',''))" 2>/dev/null || echo "")
    if [ -n "$image_path" ]; then
        info "imagePath: ${image_path}"
        ok "Upload: ${image_path}"
        echo "$image_path" > /tmp/designgen-last-upload-path.txt
    else
        fail "Upload" "Нет imagePath в ответе: ${resp:0:200}"
    fi
}

# ─── 3. Generate ───
test_generate() {
    log "Generate design (scandinavian-minimal, 1K, Fast)"
    local image_path
    if [ -f /tmp/designgen-last-upload-path.txt ]; then
        image_path=$(cat /tmp/designgen-last-upload-path.txt)
    else
        image_path="uploads/test_room.jpg"
    fi
    info "imagePath: ${image_path}"

    local resp status final_path products_count
    resp=$(curl -s --noproxy '*' --max-time 120 -X POST "${BASE_URL}/api/v1/design/generate" \
        -H 'Content-Type: application/json' \
        -d "{\"imagePath\": \"${image_path}\", \"presetSlug\": \"scandinavian-minimal\", \"resolution\": \"1K\", \"mode\": \"Fast\"}" \
        2>/dev/null)

    status=$(echo "$resp" | python3 -c "import sys,json; print(json.load(sys.stdin).get('status',''))" 2>/dev/null || echo "")
    final_path=$(echo "$resp" | python3 -c "import sys,json; print(json.load(sys.stdin).get('finalImagePath') or '')" 2>/dev/null || echo "")
    products_count=$(echo "$resp" | python3 -c "import sys,json; print(len(json.load(sys.stdin).get('suggestedProducts',[])))" 2>/dev/null || echo "0")

    if [ "$status" = "COMPLETED" ]; then
        info "status=${status}, finalImagePath=${final_path:-null}, products=${products_count}"
        ok "Generate: status=${status}, products=${products_count}"
    elif [ "$status" = "PENDING" ]; then
        info "status=PENDING (асинхронная обработка)"
        local task_id
        task_id=$(echo "$resp" | python3 -c "import sys,json; print(json.load(sys.stdin).get('taskId',''))" 2>/dev/null || echo "")
        if [ -n "$task_id" ]; then
            info "taskId=${task_id} — проверьте статус через ~60с"
            ok "Generate: queued taskId=${task_id}"
        else
            fail "Generate" "PENDING без taskId"
        fi
    else
        fail "Generate" "status=${status}"
        echo "  Response: ${resp:0:300}"
    fi
}

# ─── 4. Generate с customPrompt ───
test_generate_custom() {
    log "Generate design with customPrompt"
    local image_path="uploads/test_room.jpg"
    local resp status
    resp=$(curl -s --noproxy '*' --max-time 120 -X POST "${BASE_URL}/api/v1/design/generate" \
        -H 'Content-Type: application/json' \
        -d "{\"imagePath\": \"${image_path}\", \"presetSlug\": \"modern-classic\", \"resolution\": \"2K\", \"mode\": \"Fast\", \"customPrompt\": \"Добавить больше растений и натурального света\"}" \
        2>/dev/null)
    status=$(echo "$resp" | python3 -c "import sys,json; print(json.load(sys.stdin).get('status',''))" 2>/dev/null || echo "")
    if [ -n "$status" ]; then
        ok "Generate customPrompt: status=${status}"
    else
        fail "Generate customPrompt" "нет ответа"
    fi
}

# ─── 5. Presets ───
test_presets() {
    log "Presets API"

    # Все пресеты
    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/presets/all" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /presets/all: ${code}"
    else
        fail "GET /presets/all" "HTTP ${code}"
    fi

    # По slug
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/presets/scandinavian-minimal" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /presets/scandinavian-minimal: ${code}"
    else
        fail "GET /presets/scandinavian-minimal" "HTTP ${code}"
    fi

    # Поиск
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/presets/search?keyword=scandi" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /presets/search?keyword=scandi: ${code}"
    else
        fail "GET /presets/search" "HTTP ${code}"
    fi
}

# ─── 6. Products ───
test_products() {
    log "Products API"

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/products/popular" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /products/popular: ${code}"
    else
        fail "GET /products/popular" "HTTP ${code}"
    fi

    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/products/search?keyword=table" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /products/search?keyword=table: ${code}"
    else
        fail "GET /products/search" "HTTP ${code}"
    fi
}

# ─── 7. Subscription ───
test_subscription() {
    log "Subscription API"

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/subscription/plan" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /subscription/plan: ${code}"
    else
        fail "GET /subscription/plan" "HTTP ${code}"
    fi

    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/subscription/usage" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /subscription/usage: ${code}"
    else
        fail "GET /subscription/usage" "HTTP ${code}"
    fi
}

# ─── 8. Credits ───
test_credits() {
    log "Credits API"

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/credits/balance" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /credits/balance: ${code}"
    else
        fail "GET /credits/balance" "HTTP ${code}"
    fi
}

# ─── 9. Task status ───
test_task_status() {
    log "Task status API (требует taskId из generate)"
    local task_id="${1:-}"

    if [ -z "$task_id" ]; then
        info "Нет taskId. Используйте: $0 task-status <taskId>"
        return
    fi

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/design/task/${task_id}" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /design/task/${task_id}: ${code}"
        curl -s --noproxy '*' --max-time 5 "${BASE_URL}/api/v1/design/task/${task_id}" | json_pp
    else
        fail "GET /design/task/${task_id}" "HTTP ${code}"
    fi
}

# ─── 10. User ───
test_user() {
    log "User API"

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 5 \
        "${BASE_URL}/api/v1/users/me" 2>/dev/null || echo "000")
    if [ "$code" = "200" ]; then
        ok "GET /users/me: ${code}"
    else
        fail "GET /users/me" "HTTP ${code}"
    fi
}

# ─── 11. Auth (guest) ───
test_auth_guest() {
    log "Auth guest API"

    local code
    code=$(curl -s --noproxy '*' -o /dev/null -w "%{http_code}" --max-time 10 \
        -X POST "${BASE_URL}/api/v1/auth/guest" 2>/dev/null || echo "000")
    if [ "$code" = "200" ] || [ "$code" = "201" ]; then
        ok "POST /auth/guest: ${code}"
    else
        fail "POST /auth/guest" "HTTP ${code}"
    fi
}

# ─── Вывод результатов ───
print_summary() {
    echo ""
    echo "════════════════════════════════════════"
    for r in "${RESULTS[@]}"; do
        echo "  ${r}"
    done
    echo "════════════════════════════════════════"
    echo -e "  ${GREEN}Passed: ${PASS}${NC}  ${YELLOW}Failed: ${FAIL}${NC}"
    echo "════════════════════════════════════════"
}

trap print_summary EXIT

# ─── CLI ───
case "${1:-all}" in
    health)       test_health ;;
    upload)       test_health; test_upload ;;
    generate)     test_health; test_upload; test_generate ;;
    generate-custom) test_generate_custom ;;
    presets)      test_presets ;;
    products)     test_products ;;
    subscription) test_subscription; test_credits ;;
    orders)       log "Orders API — требует orderId, см. код" ;;
    user)         test_user ;;
    auth)         test_auth_guest ;;
    task-status)  test_task_status "${2:-}" ;;
    all)
        test_health
        test_presets
        test_products
        test_subscription
        test_credits
        test_user
        test_upload
        test_generate
        ;;
    -h|--help)
        echo "Использование: $0 [command]"
        echo ""
        echo "Commands:"
        echo "  all           — все тесты (по умолчанию)"
        echo "  health        — health check"
        echo "  upload        — загрузка изображения"
        echo "  generate      — генерация дизайна (upload + generate)"
        echo "  generate-custom — генерация с customPrompt"
        echo "  presets       — API пресетов"
        echo "  products      — API товаров"
        echo "  subscription  — API подписки + кредиты"
        echo "  user          — API пользователя"
        echo "  auth          — guest auth"
        echo "  task-status <taskId> — статус задачи"
        ;;
    *)
        echo "Неизвестная команда: $1"
        echo "Используйте: $0 --help"
        exit 1
        ;;
esac
