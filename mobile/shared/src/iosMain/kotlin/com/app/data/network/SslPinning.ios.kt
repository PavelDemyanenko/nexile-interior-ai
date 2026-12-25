package com.app.data.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.darwin.DarwinClientEngineConfig
import io.ktor.client.engine.darwin.certificates.CertificatePinner

actual fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureSslPinning() {
    if (!ApiConfig.sslPinningEnabled) return
    @Suppress("UNCHECKED_CAST")
    this as HttpClientConfig<DarwinClientEngineConfig>
    engine {
        val builder = CertificatePinner.Builder()
        ApiConfig.pinnedHostHashes.forEach { (host, hash) ->
            builder.add(host, hash)
        }
        handleChallenge(builder.build())
    }
}
