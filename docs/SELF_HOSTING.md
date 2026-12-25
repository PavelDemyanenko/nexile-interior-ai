# Self-hosting

## Требования

- Docker + Docker Compose v2.
- Для реальной генерации — ключ LLM-провайдера (OpenRouter или Google GenAI). Без ключа работает
  mock-режим (плейсхолдер-картинки, скриптованные ответы).

## Запуск

```bash
cp .env.example .env          # все значения имеют рабочие дефолты
docker compose up -d          # PostgreSQL+pgvector, Redis, MinIO(+бакеты), API, worker
curl localhost:8080/actuator/health
./scripts/seed-demo-data.sh   # синтетические товары (пресеты уже из Liquibase)
```

С реальным LLM:

```bash
LLM_PROVIDER=openrouter OPENROUTER_API_KEY=sk-or-... docker compose up -d
```

## Переменные окружения

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `LLM_PROVIDER` | `mock` | `mock` / `openrouter` / `google-genai` |
| `OPENROUTER_API_KEY` | — | ключ OpenRouter |
| `OPENROUTER_REASONING_MODEL` | `google/gemini-3.5-flash` | reasoning-модель ReAct-агента (нужна поддержка tool calling) |
| `GOOGLE_AI_API_KEY` | — | ключ Google GenAI |
| `STORAGE_PROVIDER` / `STORAGE_ENDPOINT` | `s3` / MinIO | любой S3-совместимый endpoint |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | MinIO | статические ключи (`STORAGE_AUTH_MODE=static-key`) |
| `QUEUE_PROVIDER` | `mock` | `mock` / `yandex-mq` (SQS-совместимая) |
| `BILLING_ENABLED` | `false` | платежи: mock по умолчанию; реальный провайдер — отдельным бином |
| `PUSH_ENABLED` | `false` | push: logging по умолчанию; реальный транспорт — отдельным бином |
| `SECURITY_ENABLED` | `false` | JWT-аутентификация (в dev выключена) |
| `PRODUCT_EMBEDDINGS_ENABLED` | `false` | эмбеддинги товаров (pgvector) |
| `ROOM_ANALYSIS_ENABLED` | `true` | анализ комнаты + верификация раскладки |
| `IMAGE_PROMPT_DETERMINISTIC` | `true` | детерминированный промпт изображения |

## Развёртывание на сервере

`deploy/` содержит Ansible-роли (`base`, `caddy`, `designgen`, `secrets`, `openrouter_tunnel`) и
скрипты. Инвентарь генерируется из gitignored `.state/<env>.json` (см. `deploy/yc/state-example-external.json`):
реальные хосты/IP/идентификаторы в репозиторий не попадают.

- **Секреты** на хосте лежат в root-only `/etc/designgen/secret-store` и публикуются в tmpfs
  `/run/designgen` юнитом `designgen-secrets` (Ansible секретами не управляет).
- **OpenRouter из РФ** требует нелокального egress: роль `openrouter_tunnel` поднимает SSH-форвард
  `127.0.0.2:443 → openrouter.ai:443` через зарубежный VPS (адрес — dyn-DNS-имя в `vps_host`).
- **TLS/роутинг** — Caddy (роль `caddy`); образы тянутся из контейнер-реестра (GHCR по умолчанию).

## Резервные копии

Приложение не делает бэкапов само по себе. Рекомендуемый минимум — ежедневный
`pg_dump` базы `design_gen` и объектов Object Storage; пример systemd-таймера легко собрать поверх
`docker exec designgen-postgres pg_dump`.
