# AGENTS.md — backend

Руководство по модулю `backend/` (Spring Boot 4 / Java 25). Самодостаточно, без ссылок на внешние репозитории.

## Стек

Java 25, Spring Boot 4.1, Maven (multi-module). PostgreSQL + **pgvector** (HNSW), Redis, S3-совместимое хранилище (в dev — MinIO). LangGraph4j (граф агента), Spring AI (tool calling, chat memory). Очередь: SQS-совместимая (`yandex-mq`) или `mock`. LLM: `openrouter` / `google-genai` / `mock`.

## Модули (зависимости снизу вверх)

`designgen-shared` → `designgen-domain` → `designgen-infrastructure` → `designgen-application` / `designgen-billing` → `designgen-api`.

- **shared** — утилиты, ошибки.
- **domain** — модели/enum'ы без Spring (`DesignTask`, `Product`, `RefRole`, `GenerationMode`, `Resolution`).
- **infrastructure** — адаптеры: `StorageService`/`S3StorageClient`, `QueueClient`/`SqsQueueClient`/`NoOpQueueClient`, `AiGateway` (+`ThrottledAiGateway`), `PaymentVerificationService` (+mock), `PushService` (+logging).
- **application** — граф (`DesignGraph`, `DesignState`), `ReActNode`, `FormatResponseNode`, инструменты, анализ комнаты (`RoomAnalyzer`, `RoomAnalysisConsensus`, `SlotPlanner`, `RoomLayoutVerifier`), подбор товаров (`ProductMatchingService`, `ProductEmbeddingService`), очередь (`TaskHandler`, `BatchAggregator`, `StuckTaskReaper`).
- **billing** — кредиты, подписки, заказы, покупки.
- **api** — REST-контроллеры, Spring Security (JWT), Liquibase, rate-limit.

## Сборка и тесты

```bash
mvn test                 # unit
mvn verify -Pquality     # + интеграционные (Testcontainers) и PMD/Checkstyle/SpotBugs
```

## Локальный запуск

```bash
docker compose up -d     # инфраструктура + API + worker (mock LLM по умолчанию)
curl localhost:8080/actuator/health
```

## Инварианты (не ломать)

- **Провайдер-агностик:** каждый внешний сервис — за интерфейсом с mock/logging по умолчанию (`@ConditionalOnMissingBean`); mock-платёж отказывается стартовать в prod-профиле.
- **Liquibase:** ids чейнджлогов не менять; новые изменения — новыми changeset'ами; данные каталога в проде не сидятся из репо.
- **Секреты** — только env/секрет-стор, никогда в коде и в git.
- **`/api/v1/files/**`** открыт (`permitAll`) и вне rate-limit.
- Успех генерации = наличие `finalImagePath` в состоянии графа.

## Стиль

Статика через `mvn verify -Pquality` (правила не отключать, чинить код). Коммиты — Conventional Commits. Тесты рядом с кодом (JUnit 5 + AssertJ + Mockito; интеграционные наследуют `BaseIntegrationTest`).
