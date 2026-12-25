#!/bin/bash
# scripts/run-local.sh
# Запуск приложения локально (без Docker): инфраструктура - в docker compose, API - java -jar.
# Учётные данные берутся из .env (MINIO_ROOT_USER / MINIO_ROOT_PASSWORD, POSTGRES_*, REDIS_PASSWORD),
# в самом скрипте секретов нет. LLM и очередь - mock (см. application-local.yml).

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

# Значение переменной из .env (пусто, если файла/ключа нет).
env_val() { [ -f .env ] && grep -E "^$1=" .env | head -1 | cut -d= -f2- || true; }

echo "🚀 Running DesignGen locally..."
echo ""

# 1. Инфраструктура
echo -e "${BLUE}Checking infrastructure...${NC}"
if ! nc -z localhost 5432 2>/dev/null; then
    echo -e "${YELLOW}⚠️ PostgreSQL not running. Starting infrastructure...${NC}"
    docker compose up -d postgres redis minio minio-setup
    echo "Waiting for services..."
    sleep 10
fi

# 2. Переменные окружения (имена - как в application-local.yml)
echo -e "${BLUE}Setting environment variables...${NC}"
export SPRING_PROFILES_ACTIVE=local,api
export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/$(env_val POSTGRES_DB)"
[ "$SPRING_DATASOURCE_URL" = "jdbc:postgresql://localhost:5432/" ] && export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/design_gen"
export SPRING_DATASOURCE_USERNAME="${POSTGRES_USER:-$(env_val POSTGRES_USER)}"
export SPRING_DATASOURCE_USERNAME="${SPRING_DATASOURCE_USERNAME:-design}"
export SPRING_DATASOURCE_PASSWORD="${POSTGRES_PASSWORD:-$(env_val POSTGRES_PASSWORD)}"
export SPRING_DATASOURCE_PASSWORD="${SPRING_DATASOURCE_PASSWORD:-design123}"
export REDIS_HOST=localhost
export SPRING_DATA_REDIS_PASSWORD="${REDIS_PASSWORD:-$(env_val REDIS_PASSWORD)}"
export SPRING_DATA_REDIS_PASSWORD="${SPRING_DATA_REDIS_PASSWORD:-redis123}"
export STORAGE_PROVIDER=s3
export STORAGE_ENDPOINT=http://localhost:9000
export STORAGE_ACCESS_KEY="${MINIO_ROOT_USER:-$(env_val MINIO_ROOT_USER)}"
export STORAGE_ACCESS_KEY="${STORAGE_ACCESS_KEY:-minioadmin}"
export STORAGE_SECRET_KEY="${MINIO_ROOT_PASSWORD:-$(env_val MINIO_ROOT_PASSWORD)}"
export STORAGE_SECRET_KEY="${STORAGE_SECRET_KEY:-minioadmin}"
export STORAGE_BUCKET="${MINIO_BUCKET:-$(env_val MINIO_BUCKET)}"
export STORAGE_BUCKET="${STORAGE_BUCKET:-designs}"
export QUEUE_PROVIDER=mock
export LLM_PROVIDER=mock

# 3. JAR (версия берётся из target/, а не зашита в скрипт)
JAR="$(ls designgen-api/target/designgen-api-*.jar 2>/dev/null | grep -v -- '-sources\|-javadoc\|\.original' | head -1 || true)"
if [ -z "$JAR" ]; then
    echo -e "${YELLOW}⚠️ JAR not found. Building...${NC}"
    ./scripts/build-local.sh
    JAR="$(ls designgen-api/target/designgen-api-*.jar | grep -v -- '-sources\|-javadoc\|\.original' | head -1)"
fi

# 4. Запуск
echo ""
echo -e "${GREEN}Starting DesignGen API ($JAR)...${NC}"
echo ""

exec java -jar "$JAR"
