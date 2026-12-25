# ИИ-конвейер

Техническое описание того, как устроена генерация. Код — в `backend/designgen-application`.

## ReAct-агент на LangGraph4j

Граф (`DesignGraph`, `GraphFlowBuilder`, `GraphNodes`) оперирует общим состоянием `DesignState`.
Центральный узел — `ReActNode` (`NodeAction<DesignState>`): цикл «рассуждение → вызов инструмента →
наблюдение» на Spring AI (`ChatModel` с квалификатором `reasoningChatModel`, `ToolCallingChatOptions`,
`ChatMemory`, регистрация инструментов через `ToolCallbacks`). Потолок — `maxIterations` (по умолчанию 10).

Инструменты (`@Tool`): `PresetTool` (пресет стиля), `ProductTool` (подбор товаров),
`ImageGenerationTool` (генерация), `CacheTool` (кэш), `PostProcessingTool` (апскейл/кроп/улучшение).
Контекст задачи (id, пользователь, разрешение, режим, кредиты) пробрасывается в инструменты через
`ThreadLocal`, а не через аргументы вызова.

`FormatResponseNode` завершает граф: успех определяется наличием `finalImagePath` в состоянии,
а не фактом ответа модели.

**Чекпоинты:** `CheckpointSaverConfiguration` + `GraphStateSerializer` сохраняют состояние графа в
PostgreSQL, поэтому зависшую задачу подхватывает `StuckTaskReaper` и продолжает с последнего шага.

## Анализ комнаты: голосование

`RoomAnalyzer` (vision через `OpenRouterRoomAnalyzer`) описывает комнату: тип, окна, крупная мебель,
свободные зоны пола. Один вызов шумит даже при `temperature=0`, поэтому анализ повторяется и сводится
`RoomAnalysisConsensus`:

- факт принимается только **большинством** валидных голосов (`need = n/2 + 1`);
- при `< 2` валидных голосов анализ отбрасывается — система работает без знаний о комнате (fail-open);
- `wardrobe`/`cabinet` нормализуются в `storage` (модель разделяет их нестабильно).

## Детерминированный слой: роли и зоны

`SlotPlanner` назначает каждому подобранному товару `SlotAssignment(role, category, zone)`:

- `RefRole.REPLACE` — перестилить существующий крупный предмет на месте;
- `RefRole.ADD` — добавить в свободную зону пола (например `front-left`), ничего не сдвигая;
- `RefRole.DECOR` — мелкий декор/свет/текстиль;
- `RefRole.RECOMMEND` — только предложение пользователю; фото **не** уходит в image-модель.

`HybridPromptContext` собирает для gateway: anchor-товары (фото уходят в модель вместе с фото комнаты),
context-товары (декор/свет/текстиль — фото тоже уходят), recommended (фото не уходят), текст-дополнение
и карту ролей, чтобы подпись к каждому фото формулировалась по его роли. Флаг
`IMAGE_PROMPT_DETERMINISTIC` фиксирует промпт, оставляя модели только стилизацию.

## Подбор товаров

`ProductEmbeddingService` считает эмбеддинги и хранит их в **pgvector** (HNSW-индекс),
`ProductMatchingService` ищет по ним с изоляцией по группам категорий. В подборке — реальные позиции
каталога, а не выдуманные названия.

## Проверка видимости товаров

`ProductVisibilityChecker` / `OpenRouterProductVisibilityChecker`: один vision-запрос — сгенерированный
интерьер плюс все фото товаров — со строгим JSON-ответом (`visibleInImage` + `evidence` до 12 слов).
Image-модель трактует референсы как подсказку и может что-то пропустить, поэтому:

- **ничего не удаляется** — каждый товар остаётся в подборке, помеченный `visibleInImage`;
- порядок: видимые → не оценённые → невидимые;
- при сбое проверки входной список возвращается без изменений (fail-open).

## Верификация геометрии

`RoomLayoutVerifier` анализирует исходное фото и результат (каждое — через несколько голосов) и
сравнивает, остались ли на местах окно и крупная мебель (`storage`, `bed`, `tv_unit`, `table`; диван
отдельно). Итог — `PASS`/`FAIL: …` в metadata ответа. Это **метрика**: ничего не перегенерируется и не
блокируется; при ошибке анализа проверка пропускается (fail-open).

## Провайдеры, троттлинг, batch

- `AiGateway` + `OpenRouterAiGateway`/`GoogleGenAiGateway`/`MockAiGateway`; декоратор `ThrottledAiGateway`
  бросает `RateLimitExhaustedException` при исчерпании лимитов.
- Reasoning- и image-модели разделены (разные температура/стоимость).
- Batch-режим RELAX: `BatchAggregator` собирает задачи в пачки, `RelaxTaskConsumer` обрабатывает через
  batch-API, `BatchFallbackScheduler` возвращает задачу в обычный поток, если пачка не собралась.
- Идемпотентность повторных доставок — `IdempotencyService`.
