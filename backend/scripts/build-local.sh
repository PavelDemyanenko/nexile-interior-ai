#!/bin/bash
# scripts/build-local.sh
# Сборка для локального запуска

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$(dirname "$SCRIPT_DIR")" && pwd)"
cd "$PROJECT_ROOT"

set -e

echo "🔨 Building application for local run..."
echo ""

# 1. Очистка
echo "Cleaning..."
mvn clean

# 2. Компиляция
echo "Compiling..."
mvn compile -DskipTests

# 3. Сборка JAR
echo "Packaging..."
mvn package -DskipTests

# 4. Проверка JAR
echo ""
echo "📦 Built artifacts:"
ls -lh designgen-api/target/*.jar

echo ""
echo "✅ Build complete!"
echo ""
echo "🚀 To run locally:"
echo "  ./scripts/run-local.sh"