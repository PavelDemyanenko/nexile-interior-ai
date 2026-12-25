# Локальный запуск DesignGen

**Дата:** 15 августа 2026
**Версия:** 0.1.0-SNAPSHOT
**Java:** 25
**Spring Boot:** 4.1.0

---

## 1. Предварительные требования

| Компонент | Версия | Проверка |
|-----------|--------|----------|
| JDK | 25+ | `java -version` |
| Maven | 3.9+ | `mvn -version` |
| Docker | 24+ | `docker --version` |
| Docker Compose | v2+ | `docker compose version` |
| curl | любой | `curl --version` |

> **WSL2:** если Docker Desktop проксирует через Unix-сокол и Testcontainers падают с `Status 400`, используйте TCP-прокси (см. `AGENTS.md` → Testcontainers Setup). Для локального запуска через `docker compose` это не требуется.

---

## 2. Варианты запуска

### Вариант A — Только инфраструктура в Docker, приложение локально (рекомендуется для разработки)

Инфраструктура (PostgreSQL, Redis, MinIO) в Docker, приложение запускается локально через Maven. Максимально быстрый iteration loop.

### Вариант B — Всё в Docker (включая приложение)

Полный стек через `docker compose up -d`. Приложение собирается в Docker-образ из `Dockerfile`.

### Вариант C — Только локально (без Docker)

Требуются локально установленные PostgreSQL 15, Redis 7 и MinIO. Не рекомендуется.

---

## 3. Вариант A — Инфраструктура в Docker + приложение локально

### Шаг 1. Запуск инфраструктуры

```bash
cd /home/pavel/repos/ai-designer/blueprint/designgen

# Запуск только БД, Redis и MinIO
docker compose up -d postgres redis minio minio-setup

# Проверка статуса
docker compose ps
```

**Что поднимается:**

| Сервис | Порт | Назначение |
|--------|------|------------|
| PostgreSQL 15 | `localhost:5432` | БД `design_gen`, user/pass `design`/`design123` |
| Redis 7 | `localhost:6379` | password `redis123` |
| MinIO | `localhost:9000` (API), `localhost:9090` (Console) | keys `minioadmin`/`minioadmin` |

MinIO buckets `designs`, `uploads`, `generated` создаются автоматически сервисом `minio-setup`.

### Шаг 2. Сборка проекта

```bash
mvn clean install -DskipTests
```

Сборка занимает ~30 секунд. Результат: `designgen-api/target/designgen-api-0.1.0-SNAPSHOT.jar`.

### Шаг 3. Запуск приложения

**Вариант 3a — через Maven (быстрее iteration, hot reload):**

```bash
mvn spring-boot:run -pl designgen-api
```

**Вариант 3b — через JAR (production-like):**

```bash
java -jar designgen-api/target/designgen-api-0.1.0-SNAPSHOT.jar
```

**Вариант 3c — с явным указанием профиля и переменных:**

```bash
SPRING_PROFILES_ACTIVE=local \
mvn spring-boot:run -pl designgen-api
```

> Профиль `local` активирован по умолчанию в `application.yml` (`spring.profiles.active: ${SPRING_PROFILES_ACTIVE:local}`). Если переменная `SPRING_PROFILES_ACTIVE` задана в `.env`, она имеет приоритет.

### Шаг 4. Проверка работоспособности

```bash
# Health check
curl http://localhost:8080/actuator/health

# Ожидаемый ответ: {"status":"UP"}
```

### Шаг 5. Остановка

```bash
# Остановить приложение: Ctrl+C (если через mvn spring-boot:run)

# Остановить инфраструктуру
docker compose down

# Остановить и удалить данные (⚠️ удаляет БД, Redis, MinIO)
docker compose down -v
```

---

## 4. Вариант B — Полный стек в Docker

### Шаг 1. Сборка JAR

```bash
mvn clean install -DskipTests
```

### Шаг 2. Запуск всего стека

```bash
docker compose up -d --build
```

Это соберёт Docker-образ приложения и запустит все сервисы.

**Все сервисы:**

| Сервис | Порт | Назначение |
|--------|------|------------|
| designgen-api | `8080` | REST API (профиль `local,api`) |
| designgen-worker | — | Worker (профиль `local,worker`, без web) |
| postgres | `5432` | БД |
| redis | `6379` | Кэш, сессии |
| minio | `9000`, `9090` | S3-совместимое хранилище + консоль |
| adminer | `8081` | Web-UI для PostgreSQL |
| grafana | `3000` | Дашборды (admin/admin) |
| prometheus | `9091` | Метрики |

### Шаг 3. Проверка

```bash
curl http://localhost:8080/actuator/health
docker compose logs designgen-api --tail 50
```

### Шаг 4. Остановка

```bash
docker compose down
docker compose down -v   # + удаление томов
```

---

## 5. Профиль `local` — что включено по умолчанию

При запуске с профилем `local` (единственный активный по умолчанию):

| Компонент | Значение | Описание |
|-----------|----------|----------|
| **LLM provider** | `mock` | Мок-реализация ChatModel, не вызывает Google Gemini |
| **Queue provider** | `mock` | Очередь в памяти, без Yandex MQ / SQS |
| **Security** | `disabled` | JWT-авторизация отключена, эндпоинты открыты |
| **Storage** | MinIO (`localhost:9000`) | S3-совместимое хранилище |
| **DB** | PostgreSQL (`localhost:5432/design_gen`) | Liquibase миграции включены (contexts: `dev,test`) |
| **Redis** | `localhost:6379` | password `redis123` |
| **Checkpoint saver** | `disabled` | PostgresSaver выключен (включается через `CHECKPOINT_ENABLED=true`) |

> Для включения checkpoint saver: `CHECKPOINT_ENABLED=true mvn spring-boot:run -pl designgen-api`

---

## 6. Запуск с реальным Google Gemini AI

### Шаг 1. Получить API-ключ

1. Перейдите на [Google AI Studio](https://aistudio.google.com/apikey)
2. Создайте API-ключ
3. Установите переменную окружения:

```bash
export GOOGLE_AI_API_KEY=your-api-key-here
```

### Шаг 2. Запуск с реальным LLM

```bash
SPRING_PROFILES_ACTIVE=local \
LLM_PROVIDER=google-genai \
GOOGLE_AI_API_KEY=your-api-key-here \
mvn spring-boot:run -pl designgen-api
```

> Модели по умолчанию: reasoning=`gemini-2.5-flash`, image=`gemini-2.5-flash-image`.

---

## 7. Запуск API + Worker (асинхронная обработка)

Для асинхронной обработки задач через очередь нужны два процесса:

### Вариант с mock-очередью (локально, без Yandex MQ)

В профиле `local` очередь `mock` — продюсер и консьюмер в одном процессе. Достаточно одного экземпляра API.

### Вариант с реальной очередью (Yandex MQ)

```bash
# Терминал 1 — API (принимает запросы, кладёт в очередь)
SPRING_PROFILES_ACTIVE=local,api \
QUEUE_PROVIDER=yandex-mq \
QUEUE_PRODUCER_ENABLED=true \
QUEUE_CONSUMER_ENABLED=false \
YC_MQ_ENDPOINT_DEV=https://message-queue.api.cloud.yandex.net \
YC_MQ_REGION_DEV=ru-central1 \
YC_MQ_ACCESS_KEY_DEV=your-key \
YC_MQ_SECRET_KEY_DEV=your-secret \
YC_MQ_QUEUE_NAME_DEV=designgen-dev-tasks \
mvn spring-boot:run -pl designgen-api

# Терминал 2 — Worker (читает из очереди, обрабатывает)
SPRING_PROFILES_ACTIVE=local,worker \
QUEUE_PROVIDER=yandex-mq \
QUEUE_PRODUCER_ENABLED=false \
QUEUE_CONSUMER_ENABLED=true \
YC_MQ_ENDPOINT_DEV=https://message-queue.api.cloud.yandex.net \
YC_MQ_REGION_DEV=ru-central1 \
YC_MQ_ACCESS_KEY_DEV=your-key \
YC_MQ_SECRET_KEY_DEV=your-secret \
YC_MQ_QUEUE_NAME_DEV=designgen-dev-tasks \
mvn spring-boot:run -pl designgen-api
```

---

## 8. Тестирование API

### Быстрая генерация (mock LLM, mock queue)

```bash
# Создать задачу генерации
curl -X POST http://localhost:8080/api/v1/design/generate \
  -H "Content-Type: application/json" \
  -d '{
    "imagePath": "/test/room.jpg",
    "resolution": "2K",
    "mode": "Fast"
  }'

# Ожидаемый ответ: 200 OK + taskId в JSON
```

### Основные эндпоинты

| Метод | Путь | Описание |
|-------|------|----------|
| `POST` | `/api/v1/design/generate` | Запуск генерации дизайна |
| `GET` | `/api/v1/design/task/{taskId}` | Статус задачи |
| `GET` | `/api/v1/design/task/{taskId}/status` | Краткий статус |
| `GET` | `/api/v1/design/gallery` | Галерея генераций |
| `GET` | `/api/v1/products` | Список товаров |
| `GET` | `/api/v1/products/search?keyword=диван` | Поиск товаров |
| `POST` | `/api/v1/auth/register` | Регистрация (если security включён) |
| `POST` | `/api/v1/auth/login` | Логин |
| `GET` | `/actuator/health` | Health check |
| `GET` | `/actuator/info` | Информация о приложении |
| `GET` | `/actuator/prometheus` | Метрики Prometheus |

### Postman / Newman коллекция

В проекте есть готовая коллекция: `postman/DesignGen-Collection.json` (85 запросов - все эндпоинты контроллеров на 2026-10-10; auto-saved variables для `accessToken`/`refreshToken`/`userId`/`taskId`/`imagePath`; секреты callback-ов - переменные `batchSecret`/`paymentCallbackSecret`).

```bash
# Импорт в Postman: File → Import → DesignGen-Collection.json
# Или запуск через Newman:
newman run postman/DesignGen-Collection.json --env-var "baseUrl=localhost:8080"
```

---

## 9. Мониторинг и observability

### Adminer (Web-UI для PostgreSQL)

```
http://localhost:8081
```
- Система: PostgreSQL
- Сервер: `postgres` (если через Docker) или `localhost`
- БД: `design_gen`
- Логин: `design`
- Пароль: `design123`

### MinIO Console

```
http://localhost:9090
```
- Логин: `minioadmin`
- Пароль: `minioadmin`
- Buckets: `designs`, `uploads`, `generated`

### Grafana

```
http://localhost:3000
```
- Логин: `admin`
- Пароль: `admin`
- DataSource: Prometheus (преднастроен)
- Дашборды: в `./grafana/dashboards/`

### Prometheus

```
http://localhost:9091
```

Дашборд «DesignGen API» (запросы, ошибки 5xx, p95 по URI, JVM, соединения БД) подхватывается автоматически;
метрики приложения отдаёт `/actuator/prometheus`. Логи приложения - только в stdout (`./scripts/docker-logs.sh`),
Zipkin/ELK из стека убраны (ничего не отправляло туда логи и трассировки).

---

## 10. Запуск тестов

### Unit-тесты (без Docker)

```bash
mvn test
# 158 тестов, ~10 секунд
```

### Интеграционные тесты (требуют Docker)

```bash
# WSL2: сначала запустите TCP-прокси для Docker
python3 /tmp/docker-proxy.py &

export HTTP_PROXY="" HTTPS_PROXY="" http_proxy="" https_proxy=""
export NO_PROXY="*" no_proxy="*"
export DOCKER_HOST=tcp://127.0.0.1:2375
export DOCKER_API_VERSION=1.41
export JAVA_TOOL_OPTIONS="-Ddocker.host=tcp://127.0.0.1:2375 -Dapi.version=1.41 -Dhttp.proxyHost= -Dhttps.proxyHost= -Dhttp.nonProxyHosts=*"

mvn verify -Pquality
# 77 интеграционных тестов, ~3 минуты
```

### Полная сборка с качеством (unit + integration + JaCoCo + Checkstyle + PMD + SpotBugs)

```bash
mvn clean install -Pquality
# ~5 минут
```

### Один интеграционный тест

```bash
mvn verify -Pquality -pl designgen-api \
  -Dit.test=DesignAgentFlowIntegrationTest \
  -DfailIfNoTests=false -DskipTests=false \
  -Dpmd.skip=true -Dcheckstyle.skip=true -Dspotbugs.skip=true -Djacoco.skip=true
```

---

## 11. Структура профилей

| Профиль | LLM | Queue | Security | Storage | Назначение |
|---------|-----|-------|----------|---------|------------|
| `local` (по умолчанию) | mock | mock | off | MinIO | Локальная разработка |
| `local,api` | mock | mock (producer) | off | MinIO | API-нода (принимает запросы) |
| `local,worker` | mock | mock (consumer) | off | MinIO | Worker-нода (обрабатывает задачи) |
| `test` | mock | mock | off | LocalStack | Интеграционные тесты |
| `yc-dev` | mock/google-genai | yandex-mq | on | Yandex Object Storage | Yandex Cloud Dev |
| `yc-test` | google-genai | yandex-mq | on | Yandex Object Storage | Yandex Cloud Test |
| `yc-prod` | google-genai | yandex-mq | on (Lockbox) | Yandex Object Storage (IAM) | Yandex Cloud Production |
| `loadtest` | google-genai (WireMock) | mock | off | MinIO | Нагрузочное тестирование k6 |

---

## 12. Переменные окружения

### Основные (профиль `local`)

| Переменная | Значение по умолчанию | Описание |
|------------|----------------------|----------|
| `SPRING_PROFILES_ACTIVE` | `local` | Активный профиль Spring |
| `SERVER_PORT` | `8080` | Порт HTTP-сервера |
| `LLM_PROVIDER` | `mock` | Провайдер LLM (`mock` / `google-genai` / `openrouter` - см. AGENTS.md, «Локальный запуск с OpenRouter») |
| `GOOGLE_AI_API_KEY` | (пусто) | API-ключ Google Gemini |
| `QUEUE_PROVIDER` | `mock` | Провайдер очереди (`mock` / `yandex-mq`) |
| `SECURITY_ENABLED` | `false` | JWT-авторизация |
| `CHECKPOINT_ENABLED` | `false` | PostgresSaver checkpoint persistence |
| `REDIS_HOST` | `localhost` | Хост Redis |
| `REDIS_PORT` | `6379` | Порт Redis |
| `REDIS_PASSWORD` | `redis123` | Пароль Redis |
| `REACT_MAX_ITERATIONS` | `10` | Максимум итераций ReAct-агента |

### Yandex Cloud (профили `yc-*`)

| Переменная | Описание |
|------------|----------|
| `YC_POSTGRES_URL_DEV` | JDBC URL PostgreSQL (dev) |
| `YC_POSTGRES_USER_DEV` | Пользователь БД (dev) |
| `YC_POSTGRES_PASSWORD_DEV` | Пароль БД (dev) |
| `YC_REDIS_HOST_DEV` | Хост Redis (dev) |
| `YC_REDIS_PORT_DEV` | Порт Redis (dev) |
| `YC_MQ_ENDPOINT_DEV` | Endpoint Yandex MQ |
| `YC_MQ_ACCESS_KEY_DEV` | Access key MQ |
| `YC_MQ_SECRET_KEY_DEV` | Secret key MQ |
| `YC_MQ_QUEUE_NAME_DEV` | Имя очереди |
| `YC_STORAGE_BUCKET_DEV` | Bucket Object Storage |
| `YC_STORAGE_ACCESS_KEY_DEV` | Access key S3 |
| `YC_STORAGE_SECRET_KEY_DEV` | Secret key S3 |
| `GOOGLE_AI_API_KEY_DEV` | Google Gemini API key |
| `LLM_PROVIDER_DEV` | `mock` или `google-genai` |

> Аналогичные переменные с суффиксом `_PROD` для production.

---

## 13. Типичные проблемы и решения

### «Port 8080 is already in use»

```bash
# Найти процесс
lsof -i :8080
# Или использовать другой порт
SERVER_PORT=8081 mvn spring-boot:run -pl designgen-api
```

### «Connection refused: localhost:5432»

PostgreSQL не запущен.

```bash
docker compose up -d postgres
# Проверка
docker compose logs postgres --tail 20
```

### «Connection refused: localhost:6379»

Redis не запущен.

```bash
docker compose up -d redis
```

### «MinIO: bucket does not exist»

```bash
docker compose up -d minio minio-setup
# Проверка создания buckets
docker compose logs minio-setup
```

### «Liquibase: checksum mismatch»

Миграция была изменена после выполнения. Liquibase хранит контрольные суммы.

```bash
# Удалить БД и пересоздать (⚠️ все данные потеряны)
docker compose down -v
docker compose up -d postgres
mvn spring-boot:run -pl designgen-api
```

> **Правило:** никогда не изменяйте уже выполненные changesets. Добавляйте новые (см. `AGENTS.md` → Database Migrations).

### «Stale JARs» в интеграционных тестах

После изменения `designgen-application` или `designgen-domain` пересоберите модули:

```bash
mvn clean install -pl designgen-application,designgen-domain -DskipTests
mvn verify -Pquality -pl designgen-api
```

### LSP-ошибки в IDE (`log cannot be resolved`, `builder() undefined`)

Это артефакты Lombok annotation processing, не реальные ошибки компиляции. `mvn compile` проходит успешно. Включите annotation processing в IDE.

---

## 14. Нагрузочное тестирование (k6)

### Быстрый старт

```bash
# 1. Сборка
mvn clean install -DskipTests

# 2. Запуск стека для нагрузочного тестирования
docker compose -f docker-compose.load-test.yml up -d

# 3. Запуск k6 (20 секунд, 3 req/s Fast)
docker compose -f docker-compose.load-test.yml run --rm k6

# 4. Остановка
docker compose -f docker-compose.load-test.yml down -v
```

### Параметры k6

| Переменная | По умолчанию | Описание |
|------------|-------------|----------|
| `DURATION` | `20s` | Длительность теста |
| `FAST_RATE` | `3` | Запросов/сек (Fast) |
| `RELAX_RATE` | `2` | Запросов/сек (Relax) |
| `MIXED_RATE` | `1` | Запросов/сек (Mixed) |

```bash
DURATION=60s FAST_RATE=5 docker compose -f docker-compose.load-test.yml run --rm k6
```

### Пороги

- `http_req_failed < 1%`
- `http_req_duration p(95) < 3000ms`

---

## 15. Полезные команды

```bash
# Логи приложения (Docker)
docker compose logs -f designgen-api

# Логи конкретного сервиса
docker compose logs -f postgres

# Подключение к PostgreSQL
docker compose exec postgres psql -U design -d design_gen

# Подключение к Redis
docker compose exec redis redis-cli -a redis123

# Пересборка одного модуля
mvn clean install -pl designgen-application -DskipTests

# Запуск с debug-логированием
LOGGING_LEVEL_COM_DESIGNGEN=DEBUG mvn spring-boot:run -pl designgen-api

# Remote debug (порт 5005)
mvn spring-boot:run -pl designgen-api -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
```
