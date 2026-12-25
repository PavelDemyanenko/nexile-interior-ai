#!/bin/bash

# ============================================================
# designgen-full-check-simple.sh
# Упрощенный скрипт для полной проверки проекта
# ============================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

# Цвета для вывода
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

print_header() {
    echo ""
    echo -e "${BLUE}============================================================${NC}"
    echo -e "${BLUE}$1${NC}"
    echo -e "${BLUE}============================================================${NC}"
}

print_success() {
    echo -e "${GREEN}✓${NC} $1"
}

print_error() {
    echo -e "${RED}✗${NC} $1"
}

print_info() {
    echo -e "${YELLOW}ℹ${NC} $1"
}

# Проверка, что мы в правильной директории
if [ ! -f "pom.xml" ]; then
    print_error "Скрипт должен запускаться из корневой директории проекта (designgen/)"
    echo ""
    echo "Нажмите Enter для выхода..."
    read
    exit 0
fi

print_header "ПОЛНАЯ ПРОВЕРКА ПРОЕКТА (БЕЗ ТЕСТОВ)"

# ============================================================
# 1. ФОРМАТИРОВАНИЕ КОДА
# ============================================================

print_header "1. ФОРМАТИРОВАНИЕ КОДА"

print_info "Запуск fmt-maven-plugin..."
if mvn com.spotify.fmt:fmt-maven-plugin:2.22:format 2>&1 | grep -q "BUILD SUCCESS"; then
    print_success "Форматирование выполнено ✅"
else
    print_error "Ошибка форматирования ❌"
fi

# ============================================================
# 2. СОРТИРОВКА ИМПОРТОВ
# ============================================================

print_header "2. СОРТИРОВКА ИМПОРТОВ"

print_info "Запуск impsort-maven-plugin..."
if mvn net.revelc.code:impsort-maven-plugin:1.12.0:sort 2>&1 | grep -q "BUILD SUCCESS"; then
    print_success "Сортировка импортов выполнена ✅"
else
    print_error "Ошибка сортировки импортов ❌"
fi

# ============================================================
# 3. КОМПИЛЯЦИЯ
# ============================================================

print_header "3. КОМПИЛЯЦИЯ"

print_info "Запуск mvn clean compile -DskipTests..."
if mvn clean compile -DskipTests 2>&1 | grep -q "BUILD SUCCESS"; then
    print_success "Компиляция успешна ✅"
else
    print_error "Ошибка компиляции ❌"
fi

# ============================================================
# 4. ПРОВЕРКА СТИЛЯ (CHECKSTYLE)
# ============================================================

print_header "4. ПРОВЕРКА СТИЛЯ (CHECKSTYLE)"

print_info "Запуск checkstyle..."
OUTPUT=$(mvn checkstyle:checkstyle 2>&1)
if echo "$OUTPUT" | grep -q "BUILD SUCCESS"; then
    print_success "Checkstyle пройден ✅"
else
    print_error "Найдены нарушения Checkstyle ❌"
    echo "$OUTPUT" | grep -o "[0-9]\+ violations" | head -1
fi

# ============================================================
# 5. АНАЛИЗ КОДА (PMD)
# ============================================================

print_header "5. АНАЛИЗ КОДА (PMD)"

print_info "Запуск pmd..."
OUTPUT=$(mvn pmd:check 2>&1)
if echo "$OUTPUT" | grep -q "BUILD SUCCESS"; then
    print_success "PMD пройден ✅"
else
    print_error "Найдены нарушения PMD ❌"
    echo "$OUTPUT" | grep -o "[0-9]\+ violations" | head -1
fi

# ============================================================
# 6. ПОИСК БАГОВ (SPOTBUGS)
# ============================================================

print_header "6. ПОИСК БАГОВ (SPOTBUGS)"

print_info "Запуск spotbugs..."
OUTPUT=$(mvn spotbugs:check 2>&1)
if echo "$OUTPUT" | grep -q "BUILD SUCCESS"; then
    print_success "SpotBugs пройден ✅"
else
    print_error "Найдены баги SpotBugs ❌"
    echo "$OUTPUT" | grep -o "[0-9]\+ bugs" | head -1
fi

# ============================================================
# 7. СБОРКА ПРОЕКТА
# ============================================================

print_header "7. СБОРКА ПРОЕКТА (БЕЗ ТЕСТОВ)"

print_info "Запуск mvn clean package -DskipTests..."
OUTPUT=$(mvn clean package -DskipTests 2>&1)
if echo "$OUTPUT" | grep -q "BUILD SUCCESS"; then
    print_success "Сборка успешна ✅"

    echo ""
    print_info "Собранные JAR файлы:"
    find . -name "*.jar" -path "*/target/*" -not -path "*/original-*" 2>/dev/null | while read jar; do
        echo "  $(du -h "$jar" 2>/dev/null | cut -f1) - $jar"
    done
else
    print_error "Ошибка сборки ❌"
    echo "$OUTPUT" | tail -10
fi

# ============================================================
# 8. СВОДНЫЙ ОТЧЕТ
# ============================================================

print_header "8. СВОДНЫЙ ОТЧЕТ"

echo ""
echo -e "${BLUE}┌─────────────────────────────────────────────────────────────┐${NC}"
echo -e "${BLUE}│${NC}  РЕЗУЛЬТАТЫ ПРОВЕРКИ                                      "
echo -e "${BLUE}├─────────────────────────────────────────────────────────────┤${NC}"
echo -e "${BLUE}│${NC}  1. Форматирование кода    - проверено"
echo -e "${BLUE}│${NC}  2. Сортировка импортов    - проверено"
echo -e "${BLUE}│${NC}  3. Компиляция             - проверено"
echo -e "${BLUE}│${NC}  4. Checkstyle             - проверено"
echo -e "${BLUE}│${NC}  5. PMD                    - проверено"
echo -e "${BLUE}│${NC}  6. SpotBugs               - проверено"
echo -e "${BLUE}│${NC}  7. Сборка                 - проверено"
echo -e "${BLUE}└─────────────────────────────────────────────────────────────┘${NC}"

# ============================================================
# 9. ИТОГИ
# ============================================================

print_header "ГОТОВО!"

echo ""
echo -e "${GREEN}✓ Полная проверка завершена!${NC}"
echo ""
echo "Команды для отдельных проверок:"
echo "  mvn com.spotify.fmt:fmt-maven-plugin:2.22:format   - форматирование"
echo "  mvn net.revelc.code:impsort-maven-plugin:1.12.0:sort - сортировка импортов"
echo ""
echo "  mvn clean compile -DskipTests      - компиляция"
echo "  mvn checkstyle:checkstyle          - стиль кода"
echo "  mvn pmd:check                      - анализ кода"
echo "  mvn spotbugs:check                 - поиск багов"
echo "  mvn clean package -DskipTests      - сборка"
echo ""

echo "Нажмите Enter для завершения..."
read

exit 0
EOF