package com.app.data.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineConfig

expect fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureSslPinning()
