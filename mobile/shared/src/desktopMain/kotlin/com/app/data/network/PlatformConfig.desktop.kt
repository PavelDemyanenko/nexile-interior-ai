package com.app.data.network

actual fun getPlatformProperty(key: String): String? = System.getProperty(key)

actual fun getEnvVar(key: String): String? = System.getenv(key)
