#!/bin/bash
# scripts/check-local-env.sh
# Проверка локального окружения для запуска без Docker

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

echo "🔍 Checking local environment..."
echo ""

# Цвета
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

# 1. Проверка Java
echo -n "Java version: "
if command -v java &> /dev/null; then
    JAVA_VERSION=$(java -version 2>&1 | head -1 | cut -d'"' -f2)
    echo -e "${GREEN}$JAVA_VERSION${NC}"

    # Проверяем, что версия 21+
    JAVA_MAJOR="${JAVA_VERSION%%.*}"
    if [[ "$JAVA_MAJOR" =~ ^[0-9]+$ ]] && [ "$JAVA_MAJOR" -ge 21 ]; then
        echo -e "${GREEN}✅ Java 21+ found${NC}"
    else
        echo -e "${YELLOW}⚠️ Java 21+ recommended, found: $JAVA_VERSION${NC}"
    fi
else
    echo -e "${RED}❌ Java not found${NC}"
    echo "Install Java 21+: https://adoptium.net/"
    exit 1
fi

# 2. Проверка Maven
echo -n "Maven version: "
if command -v mvn &> /dev/null; then
    MVN_VERSION=$(mvn -version 2>&1 | head -1 | cut -d' ' -f3)
    echo -e "${GREEN}$MVN_VERSION${NC}"
else
    echo -e "${RED}❌ Maven not found${NC}"
    echo "Install Maven: https://maven.apache.org/install.html"
    exit 1
fi

# 3. Проверка Docker (для инфраструктуры)
echo -n "Docker: "
if command -v docker &> /dev/null; then
    echo -e "${GREEN}✅ Installed${NC}"
else
    echo -e "${YELLOW}⚠️ Docker not found (needed for infrastructure)${NC}"
fi

# 4. Порты инфраструктуры (docker compose up -d postgres redis minio)
echo ""
echo "📋 Infrastructure ports:"
for pair in "PostgreSQL:5432" "Redis:6379" "MinIO API:9000"; do
    name="${pair%%:*}"; port="${pair##*:}"
    if nc -z localhost "$port" 2>/dev/null; then
        echo -e "  ${GREEN}✅ $name (localhost:$port)${NC}"
    else
        echo -e "  ${YELLOW}⚠️ $name not reachable on localhost:$port${NC}"
    fi
done

echo ""
echo "📋 Environment (from .env or defaults):"
echo "  STORAGE_ENDPOINT: ${STORAGE_ENDPOINT:-http://localhost:9000}"
echo "  REDIS_HOST: ${REDIS_HOST:-localhost}"
[ -f .env ] && echo "  .env: found" || echo -e "  ${YELLOW}.env: not found (defaults from application-local.yml)${NC}"

echo ""
echo "✅ Local environment check complete!"
