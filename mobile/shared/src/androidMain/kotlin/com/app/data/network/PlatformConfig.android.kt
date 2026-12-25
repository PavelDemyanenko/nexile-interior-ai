package com.app.data.network

actual fun getPlatformProperty(key: String): String? = when (key) {
    // androidApp sets this system property at startup from BuildConfig.API_BASE_URL (per build type).
    "designgen.base.url" -> System.getProperty("designgen.base.url")
        ?: System.getenv("DESIGNGEN_BASE_URL")
        ?: "http://127.0.0.1:8080"
    else -> null
}

actual fun getEnvVar(key: String): String? = System.getenv(key)?.takeIf { it.isNotBlank() }
