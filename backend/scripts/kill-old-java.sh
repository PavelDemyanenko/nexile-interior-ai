#!/bin/bash
# scripts/kill-old-java.sh
# Завершает все старые Java-процессы, связанные с приложением

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${GREEN}Поиск и завершение старых Java-процессов...${NC}"

# 1. Находим все процессы Java, связанные с дизайн-генератором
PIDS=$(ps aux | grep -E 'java.*designgen-api|DesignGeneratorApplication' | grep -v grep | awk '{print $2}' || true)

if [ -n "$PIDS" ]; then
    echo -e "${YELLOW}Найдены процессы: $PIDS${NC}"
    for PID in $PIDS; do
        echo -e "${YELLOW}Завершение процесса $PID...${NC}"
        kill -9 $PID 2>/dev/null && echo -e "${GREEN}✓ Процесс $PID завершён${NC}" || echo -e "${RED}✗ Не удалось завершить $PID${NC}"
    done
else
    echo -e "${GREEN}Нет запущенных процессов приложения.${NC}"
fi

# 2. Дополнительно проверяем порт 5005
PID5005=$(lsof -ti :5005 2>/dev/null || true)
if [ -n "$PID5005" ]; then
    echo -e "${YELLOW}Найден процесс на порту 5005: $PID5005. Завершаем...${NC}"
    kill -9 $PID5005 2>/dev/null && echo -e "${GREEN}✓ Процесс $PID5005 завершён${NC}" || echo -e "${RED}✗ Не удалось завершить $PID5005${NC}"
else
    echo -e "${GREEN}Порт 5005 свободен.${NC}"
fi

echo -e "${GREEN}Готово. Теперь можно запустить приложение заново: ./scripts/run-local-debug.sh${NC}"