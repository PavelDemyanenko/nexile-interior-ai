package com.app.data.network

/**
 * Конфигурация сети.
 * [baseUrl] — переопределяется через JVM property `designgen.base.url` или переменную окружения,
 * по умолчанию指向 локальный бэкенд Spring Boot (порт 8080).
 */
object ApiConfig {
    const val API_PREFIX = "/api/v1"

    val baseUrl: String = getPlatformProperty("designgen.base.url")
        ?: getEnvVar("DESIGNGEN_BASE_URL")
        ?: "http://localhost:8080"

    val wsBaseUrl: String = baseUrl
        .replace("http://", "ws://")
        .replace("https://", "wss://")

    const val DEFAULT_PAGE_SIZE = 20
    const val REQUEST_TIMEOUT_MS = 30_000L
    const val CONNECT_TIMEOUT_MS = 30_000L
    const val SOCKET_TIMEOUT_MS = 30_000L
    const val WS_PROGRESS_PATH = "/ws/progress"

    val sslPinningEnabled: Boolean = getPlatformProperty("designgen.ssl.pinning")
        ?.equals("true", ignoreCase = true)
        ?: getEnvVar("DESIGNGEN_SSL_PINNING")?.equals("true", ignoreCase = true)
        ?: false

    val pinnedHostHashes: List<Pair<String, String>> = listOf(
        "api.designgen.app" to "sha256/47DEQPk8kc7No9Ft5kYfBQ==",
    )
}
