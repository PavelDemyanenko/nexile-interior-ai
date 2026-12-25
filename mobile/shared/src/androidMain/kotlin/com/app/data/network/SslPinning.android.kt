package com.app.data.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.okhttp.OkHttpConfig

actual fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureSslPinning() {
    if (!ApiConfig.sslPinningEnabled) return
    @Suppress("UNCHECKED_CAST")
    this as HttpClientConfig<OkHttpConfig>
    engine {
        config {
            val pinner = okhttp3.CertificatePinner.Builder().apply {
                ApiConfig.pinnedHostHashes.forEach { (host, hash) ->
                    add(host, hash)
                }
            }.build()
            certificatePinner(pinner)
        }
    }
}
