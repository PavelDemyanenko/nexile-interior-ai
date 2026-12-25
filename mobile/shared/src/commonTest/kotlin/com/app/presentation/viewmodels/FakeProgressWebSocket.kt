package com.app.presentation.viewmodels

import com.app.data.models.ProgressMessage
import com.app.data.network.ProgressWebSocket
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json

class FakeProgressWebSocket : ProgressWebSocket(
    httpClient = HttpClient {},
    json = Json { ignoreUnknownKeys = true },
    tokenStorage = FakeTokenStorage(),
) {
    var connectCalled = false
    var disconnectCalled = false
    var lastTaskId: String? = null

    override fun connect(taskId: String, scope: CoroutineScope) {
        connectCalled = true
        lastTaskId = taskId
    }

    override fun disconnect() {
        disconnectCalled = true
    }
}

class FakeTokenStorage : com.app.data.network.TokenStorage(
    secureStorage = object : com.app.data.network.SecureStorage {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun clear() { map.clear() }
    }
)
