#!/bin/bash
# scripts/dev-up.sh
# Запуск в dev режиме: инфраструктура в Docker, приложение локально с отладкой (mock LLM и очередь).

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

echo "🚀 Starting DesignGen in dev mode..."

# 1. Инфраструктура
docker compose up -d postgres redis minio minio-setup

# 2. Подождать
echo "Waiting for services..."
sleep 10

# 3. Приложение локально (не в Docker); mock-режим выставляет run-local.sh
echo "Starting application locally..."
./scripts/run-local-debug.sh
