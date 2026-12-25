# Архитектура

Interior AI — модульный монолит на Spring Boot 4 (Java 25) + отдельный мобильный клиент на Kotlin
Multiplatform. Всё, что зависит от внешних провайдеров, спрятано за интерфейсами с mock-реализациями,
поэтому система поднимается и работает без единого внешнего ключа.

## Компоненты

```
┌────────────┐   REST/JSON    ┌───────────────────────────────┐
│  mobile/   │ ─────────────► │  backend (Spring Boot)        │
│ KMP+Compose│                │  designgen-api (контроллеры,  │
└────────────┘                │   security, Liquibase)        │
                              │  designgen-application (граф, │
                              │   ReAct, инструменты)         │
                              │  designgen-billing (кредиты,  │
                              │   подписки, заказы)           │
                              │  designgen-infrastructure     │
                              │   (S3, очередь, LLM, pay/push)│
                              └──────┬───────────┬────────────┘
                                     │           │
                              PostgreSQL+pgvector  Redis
                              Object Storage (S3)  Очередь (SQS-совм.)
```

### backend (модули)

Зависимости идут снизу вверх: `shared → domain → infrastructure → application / billing → api`.

- **designgen-shared** — общие утилиты, ошибки, константы.
- **designgen-domain** — модели и enum'ы (`DesignTask`, `Product`, `GenerationMode`, `Resolution`, `RefRole`…), без Spring.
- **designgen-infrastructure** — адаптеры: `StorageService`/`S3StorageClient` (любой S3-совместимый, в dev MinIO), `QueueClient`/`SqsQueueClient`/`NoOpQueueClient`, `AiGateway` (`OpenRouterAiGateway`/`GoogleGenAiGateway`/`MockAiGateway` + `ThrottledAiGateway`), `PaymentVerificationService` (+ mock), `PushService` (+ logging).
- **designgen-application** — LangGraph4j-граф (`DesignGraph`, `DesignState`, `GraphFlowBuilder`), узлы (`ReActNode`, `FormatResponseNode`), инструменты (`PresetTool`, `ProductTool`, `ImageGenerationTool`, `CacheTool`, `PostProcessingTool`), анализ комнаты (`RoomAnalyzer`, `RoomAnalysisConsensus`, `SlotPlanner`, `RoomLayoutVerifier`), подбор товаров (`ProductMatchingService`, `ProductEmbeddingService`), обработка очереди (`TaskHandler`, `BatchAggregator`, `StuckTaskReaper`).
- **designgen-billing** — кредиты, подписки, заказы, покупки (`CreditService`, `SubscriptionService`, `PurchaseService`).
- **designgen-api** — REST-контроллеры, Spring Security, JWT, Liquibase-чейнджлоги, rate-limit.

### mobile

Kotlin Multiplatform: `shared` (common + android/ios/desktop actual'ы), `androidApp`, `desktopApp`.
Платформенные швы — `expect/actual`: `PurchaseService` и `PushNotificationService` (в открытой сборке — no-op/logging).

## Поток генерации

1. Задача попадает в очередь (`TaskProducer` → `QueueClient`); в mock-режиме очередь локальная.
2. `TaskProcessor` запускает граф; состояние сериализуется в PostgreSQL (чекпоинты) — прерванную задачу можно возобновить.
3. `RoomAnalyzer` делает N vision-вызовов, `RoomAnalysisConsensus` сводит их большинством голосов.
4. `SlotPlanner` назначает товарам роли и зоны, `ProductMatchingService` подбирает товары (pgvector/HNSW).
5. `ReActNode` ведёт цикл «рассуждение → инструмент → наблюдение» (до 10 итераций) и вызывает `ImageGenerationTool`.
6. После генерации — `RoomLayoutVerifier` (геометрия) и `ProductVisibilityChecker` (что попало в кадр).
7. `FormatResponseNode` собирает ответ; без `finalImagePath` задача = FAILED.

Подробности ИИ-части — в [AI_PIPELINE.md](AI_PIPELINE.md). Развёртывание — в [SELF_HOSTING.md](SELF_HOSTING.md).
