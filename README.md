**[🇷 Русский](#ru)** · **[🇬🇧 English](#en)**

<a id="ru"></a>

# Interior AI — генератор дизайна интерьера на основе ReAct-агента

[![CI](https://github.com/PavelDemyanenko/nexile-interior-ai/actions/workflows/ci.yml/badge.svg)](https://github.com/PavelDemyanenko/nexile-interior-ai/actions/workflows/ci.yml)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL%20v3-blue.svg)](https://www.gnu.org/licenses/agpl-3.0)
[![Release](https://img.shields.io/github/v/release/PavelDemyanenko/nexile-interior-ai)](https://github.com/PavelDemyanenko/nexile-interior-ai/releases)

**Interior AI** превращает фотографию комнаты в готовый дизайн-проект: перекрашивает и переставляет мебель в выбранном стиле, подбирает **реальные товары** из каталога и возвращает их списком с ценами и ссылками. Ядро — ReAct-агент на LangGraph4j с детерминированным слоем планирования и двумя независимыми проверками результата.

> English version below / [Русская версия выше](#interior-ai--генератор-дизайна-интерьера-на-основе-react-агента)

---

## Почему не «просто сгенерировать картинку»

Обычный генератор рисует «красиво», но не сохраняет геометрию комнаты и не даёт реальных товаров. Interior AI решает обе проблемы:

- **Геометрия сохраняется.** Окно и крупная мебель остаются на своих местах — это контролируется анализом комнаты и проверяется отдельной метрикой после генерации.
- **Товары реальные.** В подборке — позиции из каталога (с ценой и ссылкой), а не выдуманные названия. Их фотографии уходят в image-модель как референсы, а после генерации vision-проверка помечает, какие из них действительно попали в кадр.

## Возможности

- **ReAct-агент** (LangGraph4j + Spring AI): рассуждение → вызов инструмента → наблюдение, до 10 итераций, состояние сохраняется в PostgreSQL (чекпоинты) и возобновляется.
- **Анализ комнаты с голосованием:** несколько vision-вызовов сводятся консенсусом по большинству — одиночный анализ шумит даже при `temperature=0`.
- **Детерминированное планирование:** роли товаров (`REPLACE` / `ADD` / `DECOR` / `RECOMMEND`) и зоны свободного пола (`front-left`, …) считаются кодом, а не моделью.
- **Подбор товаров:** векторный поиск по эмбеддингам в **pgvector** (HNSW-индекс) с изоляцией по группам категорий.
- **Две проверки результата:** «что реально видно в кадре» (`visibleInImage`) и «не переехала ли мебель» (`PASS`/`FAIL` в metadata) — обе fail-open и ничего не блокируют.
- **Провайдер-агностик:** LLM (`openrouter` / `google-genai` / `mock`), хранилище (любой S3-совместимый, в dev — MinIO), очередь (`yandex-mq` / `mock`), платежи и push — за интерфейсами с mock-реализациями.
- **Batch-режим RELAX** для удешевления массовых генераций.
- **Android-клиент** на Kotlin Multiplatform + Compose Multiplatform.

## Быстрый старт (Docker)

Поднимает PostgreSQL (pgvector), Redis, MinIO, API и worker. Работает **без внешних API-ключей** в mock-режиме (плейсхолдер-картинки и скриптованные ответы):

```bash
docker compose up -d
curl http://localhost:8080/actuator/health   # -> {"status":"UP"}
```

С реальным LLM задайте ключ и провайдера:

```bash
LLM_PROVIDER=openrouter OPENROUTER_API_KEY=sk-or-... docker compose up -d
```

Конфигурация — через переменные окружения (см. `.env.example` и `docs/SELF_HOSTING.md`).

## Как это устроено

```
Фото комнаты → RoomAnalyzer (N голосов) → Consensus (большинство)
            → SlotPlanner (роли + зоны) + ProductMatching (pgvector/HNSW)
            → HybridPromptContext → ReActNode (инструменты) → ImageGeneration
            → RoomLayoutVerifier (PASS/FAIL) + ProductVisibilityChecker (visibleInImage)
            → картинка + подборка товаров + metadata
```

Подробности — в [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) и [`docs/AI_PIPELINE.md`](docs/AI_PIPELINE.md).

## Структура репозитория

| Каталог | Назначение |
|---|---|
| `backend/` | Spring Boot 4 / Java 25 API + worker (модули `shared`, `domain`, `infrastructure`, `application`, `billing`, `api`) |
| `mobile/` | Kotlin Multiplatform + Compose Multiplatform (Android, desktop; iOS-заготовки) |
| `deploy/` | Ansible-роли и скрипты развёртывания (обезличенные) |
| `docs/` | Архитектура, ИИ-конвейер, self-hosting, модель данных, безопасность |
| `catalog/` | Синтетические демо-данные (пресеты, товары) и скрипт сидинга |
| `scripts/` | Вспомогательные скрипты (сидинг, плейсхолдеры, dev-запуск) |

## Мобильное приложение

Android-клиент собирается из того же репозитория (`mobile/`). Готовые APK публикуются в [Releases](https://github.com/PavelDemyanenko/nexile-interior-ai/releases); сборка из исходников — `./gradlew :androidApp:assembleRelease`. Покупки и push в открытой сборке отключены (провайдер-агностичные интерфейсы с mock-реализациями).

## Конфигурация

Все настройки — переменные окружения (см. `.env.example`). Ключевые:

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `LLM_PROVIDER` | `mock` | `mock` / `openrouter` / `google-genai` |
| `OPENROUTER_API_KEY` | — | ключ OpenRouter (для `openrouter`) |
| `OPENROUTER_REASONING_MODEL` | `google/gemini-3.5-flash` | reasoning-модель ReAct-агента |
| `STORAGE_PROVIDER` / `STORAGE_ENDPOINT` | `s3` / MinIO | S3-совместимое хранилище |
| `QUEUE_PROVIDER` | `mock` | `mock` / `yandex-mq` |
| `BILLING_ENABLED` / `PUSH_ENABLED` | `false` | платежи / push (mock по умолчанию) |

## Документация

- [Архитектура](docs/ARCHITECTURE.md)
- [ИИ-конвейер](docs/AI_PIPELINE.md)
- [Self-hosting](docs/SELF_HOSTING.md)
- [Модель данных](docs/DATA_MODEL.md)
- [Безопасность](docs/SECURITY.md)
- [Мобильное приложение](docs/MOBILE.md)

## Вклад

См. [CONTRIBUTING.md](CONTRIBUTING.md). Баги и идеи — в [Issues](https://github.com/PavelDemyanenko/nexile-interior-ai/issues).

## Лицензия

Код распространяется под **GNU Affero General Public License v3.0** — см. [LICENSE](LICENSE).

---

<a id="en"></a>

**[🇷 Русский](#ru)** · **🇬 English**

# Interior AI — an AI interior designer built on a ReAct agent

**Interior AI** turns a photo of a room into a finished design: it restyles and repositions furniture in a chosen style, picks **real products** from a catalog and returns them as a priced, linked list. The core is a ReAct agent on LangGraph4j with a deterministic planning layer and two independent result checks.

## Why not "just generate a picture"

- **Geometry is preserved.** The window and the big furniture stay where they were — enforced by room analysis and verified by a dedicated metric after generation.
- **Products are real.** The selection contains actual catalog items (with price and link), not invented names. Their photos go to the image model as references, and a vision check afterwards marks which of them actually made it into the frame.

## Features

- **ReAct agent** (LangGraph4j + Spring AI): reason → tool call → observe, up to 10 iterations, state checkpointed in PostgreSQL and resumable.
- **Room analysis with voting:** several vision calls merged by majority consensus — a single analysis is noisy even at `temperature=0`.
- **Deterministic planning:** product roles (`REPLACE` / `ADD` / `DECOR` / `RECOMMEND`) and free-floor zones (`front-left`, …) are computed by code, not by the model.
- **Product matching:** embedding search in **pgvector** (HNSW index), isolated per category group.
- **Two result checks:** "what is actually visible" (`visibleInImage`) and "did the furniture move" (`PASS`/`FAIL` in metadata) — both fail-open and never block.
- **Provider-agnostic:** LLM (`openrouter` / `google-genai` / `mock`), storage (any S3-compatible, MinIO in dev), queue (`yandex-mq` / `mock`), payments and push behind interfaces with mock implementations.
- **RELAX batch mode** for cheaper bulk generation.
- **Android client** on Kotlin Multiplatform + Compose Multiplatform.

## Quick start (Docker)

Brings up PostgreSQL (pgvector), Redis, MinIO, the API and a worker. Runs **without any external API keys** in mock mode:

```bash
docker compose up -d
curl http://localhost:8080/actuator/health   # -> {"status":"UP"}
```

With a real LLM, set the provider and a key:

```bash
LLM_PROVIDER=openrouter OPENROUTER_API_KEY=sk-or-... docker compose up -d
```

All configuration is via environment variables (see `.env.example` and `docs/SELF_HOSTING.md`).

## How it works

```
Room photo -> RoomAnalyzer (N votes) -> Consensus (majority)
            -> SlotPlanner (roles + zones) + ProductMatching (pgvector/HNSW)
            -> HybridPromptContext -> ReActNode (tools) -> ImageGeneration
            -> RoomLayoutVerifier (PASS/FAIL) + ProductVisibilityChecker (visibleInImage)
            -> image + product selection + metadata
```

Details in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) and [`docs/AI_PIPELINE.md`](docs/AI_PIPELINE.md).

## Repository layout

| Directory | Purpose |
|---|---|
| `backend/` | Spring Boot 4 / Java 25 API + worker (modules `shared`, `domain`, `infrastructure`, `application`, `billing`, `api`) |
| `mobile/` | Kotlin Multiplatform + Compose Multiplatform (Android, desktop; iOS scaffolding) |
| `deploy/` | Ansible roles and deployment scripts (sanitized) |
| `docs/` | Architecture, AI pipeline, self-hosting, data model, security |
| `catalog/` | Synthetic demo data (presets, products) and a seeding script |
| `scripts/` | Helper scripts (seeding, placeholders, dev run) |

## Mobile app

The Android client builds from the same repository (`mobile/`). Signed APKs are published in [Releases](https://github.com/PavelDemyanenko/nexile-interior-ai/releases); build from source with `./gradlew :androidApp:assembleRelease`. Purchases and push are disabled in the open build (provider-agnostic interfaces with mock implementations).

## Configuration

Everything is configured through environment variables (see `.env.example`). The key ones:

| Variable | Default | Purpose |
|---|---|---|
| `LLM_PROVIDER` | `mock` | `mock` / `openrouter` / `google-genai` |
| `OPENROUTER_API_KEY` | — | OpenRouter key (for `openrouter`) |
| `OPENROUTER_REASONING_MODEL` | `google/gemini-3.5-flash` | reasoning model for the ReAct agent |
| `STORAGE_PROVIDER` / `STORAGE_ENDPOINT` | `s3` / MinIO | any S3-compatible storage |
| `QUEUE_PROVIDER` | `mock` | `mock` / `yandex-mq` |
| `BILLING_ENABLED` / `PUSH_ENABLED` | `false` | payments / push (mock by default) |

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [AI pipeline](docs/AI_PIPELINE.md)
- [Self-hosting](docs/SELF_HOSTING.md)
- [Data model](docs/DATA_MODEL.md)
- [Security](docs/SECURITY.md)
- [Mobile app](docs/MOBILE.md)

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Bugs and ideas go to [Issues](https://github.com/PavelDemyanenko/nexile-interior-ai/issues).

## License

The code is distributed under the **GNU Affero General Public License v3.0** — see [LICENSE](LICENSE).
