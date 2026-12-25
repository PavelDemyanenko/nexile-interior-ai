# Модель данных

Схема управляется Liquibase (`backend/designgen-api/src/main/resources/db/changelog`, схема `designgen`).
Ids чейнджлогов v001–v035 не меняются ради совместимости с уже развёрнутыми базами; новые изменения —
новыми changeset'ами.

## Основные таблицы

**Пользователи и сессии**
- `app_user` — `user_id`, `email`, `username`, `active`, `email_verified`, `password_hash`, `last_login_at`, `deletion_requested_at`, `anonymized_at`.
- `user_roles` — `user_id`, `role` (`USER`/`ADMIN`).
- `refresh_token` — долгоживущие токены (отзыв при смене пароля/выходе со всех устройств).

**Задачи генерации**
- `design_task` — `task_id` (UUID), `user_id`, `status`, `mode` (FAST/RELAX/MANUAL), `preset_slug`, `resolution`, `image_path` (входное фото), `generated_image_path`, `final_image_path` (результат), `products` (JSON-подборка), `credits_spent`, `processing_time_ms`, `started_at`, `completed_at`.
- `task_metadata` — `task_id` (→ `design_task.id`), `key`, `value` (например `roomLayoutCheck` = `PASS`/`FAIL: …`).
- `task_step_timings` — тайминги шагов конвейера.

**Каталог**
- `design_preset` — `name`, `slug`, `description`, `prompt`, `negative_prompt`, `style`, `mood`, `room_type`, `category_group`, `image_url`, `philosophy`, `usage_count`, `active`, `priority`.
- `preset_color_palette`, `preset_key_elements`, `preset_gallery_images` — палитра/ключевые элементы/галерея пресета.
- `product` — `product_id`, `name`, `description`, `category`, `style`, `color`, `material`, `price`, `image_url`, `purchase_url`, `relevance_score`, `popularity`, `in_stock`.
- `product_embedding` — векторы товаров (pgvector, HNSW-индекс) для семантического подбора.

**Биллинг**
- `credit_account`, `credit_transaction` — кошелёк и история списаний/начислений.
- `subscription` — план, период, статус.
- `purchase` — подтверждённые покупки (invoice_id уникален; провайдер-агностичная таблица, переименована из `rustore_purchase` в v035).
- `customer_order` — заказы ручной генерации.

**Уведомления и граф**
- `app_notification` — пуш/внутренние уведомления (`task_id` — UUID, без FK).
- Таблицы чекпоинтов LangGraph4j — сериализованное состояние графа для возобновления задач.

## Политика данных в open-source

Репозиторий **не содержит живого каталога**. В схему через Liquibase попадают только три синтетических
демо-пресета (v001); синтетические товары — в `catalog/products.csv` и загружаются
`scripts/seed-demo-data.sh`. Продакшен-каталог (стили, товары, изображения) хранится вне репозитория.
