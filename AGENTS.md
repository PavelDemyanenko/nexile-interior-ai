# AGENTS.md — руководство для агентов и контрибьюторов

Самодостаточный гайд по репозиторию **Interior AI** (публичный OSS-монорепо, AGPL-3.0). Не ссылается на внешние/приватные репозитории.

## Что это

Interior AI — генератор дизайна интерьера: фото комнаты → редизайн в выбранном стиле с **реальными товарами** из каталога и подборкой с ценами/ссылками. Ядро — ReAct-агент на LangGraph4j с детерминированным слоем планирования и двумя проверками результата.

## Компоненты

- `backend/` — Spring Boot 4 / Java 25, модульный монолит:
  - `designgen-shared` — утилиты/ошибки; `designgen-domain` — модели и enum'ы; `designgen-infrastructure` — хранилище (S3), очередь (SQS-совместимая), LLM-gateway, pay/push; `designgen-application` — LangGraph4j-граф, ReAct-узел, инструменты, сервисы; `designgen-billing` — кредиты/подписки/заказы; `designgen-api` — REST-контроллеры, security, Liquibase-чейнджлоги.
- `mobile/` — Kotlin Multiplatform + Compose Multiplatform (Android, desktop; iOS-заготовки). `shared` (common/android/ios/desktop), `androidApp`, `desktopApp`.
- `deploy/` — Ansible-роли (`base`, `caddy`, `designgen`, `secrets`, `openrouter_tunnel`) и скрипты; инвентарь генерируется из gitignored `.state/<env>.json`.
- `docs/` — архитектура, ИИ-конвейер, self-hosting, модель данных, безопасность.
- `catalog/` + `scripts/` — синтетические демо-данные и сидинг.

## Быстрый старт (демо, без внешних ключей)

```bash
docker compose up -d                 # PostgreSQL+pgvector, Redis, MinIO, API, worker (mock LLM)
curl localhost:8080/actuator/health  # {"status":"UP"}
./scripts/seed-demo-data.sh          # синтетические товары (пресеты уже из Liquibase)
```

С реальным LLM: `LLM_PROVIDER=openrouter OPENROUTER_API_KEY=... docker compose up -d`.

## Сборка и тесты

```bash
cd backend && mvn test               # unit
cd backend && mvn verify -Pquality   # + интеграционные (Testcontainers) и PMD/Checkstyle/SpotBugs
cd mobile  && ./gradlew :shared:testDebugUnitTest :androidApp:assembleDebug
```

## Ключевые инварианты (не ломать)

- **Провайдер-агностик:** LLM (`AiGateway`: openrouter/google-genai/mock), хранилище (`StorageService`, S3-совместимое), очередь (`QueueClient`: yandex-mq/mock), платежи (`PaymentVerificationService` + mock), push (`PushService` + logging). Реальные провайдеры подключаются бинами; mock — дефолт и отказывается стартовать в prod.
- **Liquibase:** ids чейнджлогов v001–v035 не менять (совместимость с уже развёрнутыми БД); новые изменения — новыми changeset'ами. Данные каталога в проде не сидятся из репо (см. `docs/DATA_MODEL.md`).
- **Секреты** — только через env/секрет-стор, никогда в коде и в git (см. `.gitignore`, `deploy/ansible/roles/secrets`).
- **`/api/v1/files/**`** открыт (`permitAll`) и вне rate-limit — объекты считаются «устойчивыми к подбору, но не секретными» (см. `docs/SECURITY.md`).

## Стиль

- Java: форматирование и статика через `mvn verify -Pquality` (PMD/Checkstyle/SpotBugs). Модульная зависимость: shared → domain → infrastructure → application/billing → api.
- Kotlin: детект-правила в `mobile/`, expect/actual для платформенных швов (`PurchaseService`, `PushNotificationService`).
- Коммиты: Conventional Commits (`feat:`, `fix:`, `docs:`, …).
