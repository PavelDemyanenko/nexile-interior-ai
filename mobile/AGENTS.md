# AGENTS.md — mobile

Руководство по модулю `mobile/` (Kotlin Multiplatform + Compose Multiplatform). Самодостаточно.

## Стек

Kotlin 2.x, Compose Multiplatform, Koin (DI), Ktor (сеть), SQLDelight (локальная БД), Coil (изображения). Цели: Android (`androidApp`), desktop (`desktopApp`), iOS-заготовки (`iosMain`).

## Структура

- `shared/` — общий код: `commonMain` (интерфейсы, модели, viewmodels, экраны) + платформенные `androidMain` / `iosMain` / `desktopMain` (actual'ы).
- `androidApp/` — Android-приложение (Compose).
- `desktopApp/` — desktop-приложение.

## Платформенные швы (expect/actual)

- `PurchaseService` (`presentation/purchase`) — покупки. В открытой сборке все платформы возвращают no-op (покупки отключены); реальный провайдер подключается actual-фабрикой.
- `PushNotificationService` (`presentation/push`) — push. В открытой сборке — logging/no-op; реальный транспорт подключается actual-фабрикой.

Не протаскивайте платформенные конструкторные зависимости (Context и т.п.) в сигнатуры, видимые из `commonMain`/Koin — используйте фабрики.

## Сборка и тесты

```bash
./gradlew :shared:testDebugUnitTest     # unit-тесты общего кода
./gradlew :androidApp:assembleDebug     # debug APK
./gradlew :androidApp:assembleRelease   # release (подпись — через RELEASE_STORE_FILE и т.д., см. androidApp/build.gradle.kts)
```

## Конфигурация

- URL бэкенда для Android задаётся в `androidApp/build.gradle.kts` (`API_BASE_URL`, по умолчанию loopback эмулятора `http://10.0.2.2:8080`); для desktop — через окружение.
- Никаких секретов и ключей подписи в репозитории — только через CI-secrets/gradle-свойства.

## Стиль

Kotlin-конвенции, Compose-компоненты переиспользовать из `presentation/components`. Коммиты — Conventional Commits. Тесты viewmodels — с `FakeApiService`/`NoOpApi` из `commonTest`.
