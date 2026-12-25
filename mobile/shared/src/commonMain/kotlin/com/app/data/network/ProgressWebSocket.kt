package com.app.data.network

import com.app.data.models.ProgressMessage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * WebSocket-клиент для получения прогресса генерации в реальном времени.
 * Подключается к `/ws/progress?taskId={taskId}`.
 * Fallback: при недоступности WS, [ProcessingViewModel] использует REST polling.
 */
open class ProgressWebSocket(
    private val httpClient: HttpClient,
    private val json: Json,
    private val tokenStorage: TokenStorage,
) {
    private val _messages = MutableSharedFlow<ProgressMessage>(extraBufferCapacity = 16)
    val messages: SharedFlow<ProgressMessage> = _messages.asSharedFlow()

    private val _connectionState = MutableSharedFlow<WsState>(extraBufferCapacity = 4)
    val connectionState: SharedFlow<WsState> = _connectionState.asSharedFlow()

    private var listenJob: Job? = null

    open fun connect(taskId: String, scope: CoroutineScope) {
        disconnect()
        listenJob = scope.launch {
            var attempts = 0
            while (scope.isActive && attempts < 5) {
                try {
                    _connectionState.tryEmit(WsState.Connecting)
                    val token = tokenStorage.accessToken.value
                    val url = buildString {
                        append(ApiConfig.wsBaseUrl)
                        append(ApiConfig.WS_PROGRESS_PATH)
                        append("?taskId=")
                        append(taskId)
                    }
                    httpClient.webSocket(
                        urlString = url,
                        request = {
                            token?.let {
                                header(HttpHeaders.Authorization, "Bearer $it")
                            }
                        },
                    ) {
                        _connectionState.tryEmit(WsState.Connected)
                        attempts = 0
                        try {
                            for (frame in incoming) {
                                if (frame is Frame.Text) {
                                    val text = frame.readText()
                                    parseMessage(text)?.let { _messages.tryEmit(it) }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            println("[ProgressWebSocket] frame read error: ${e.message}")
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("[ProgressWebSocket] connect error: ${e.message}")
                }
                _connectionState.tryEmit(WsState.Disconnected)
                attempts++
                delay(3_000)
            }
        }
    }

    open fun disconnect() {
        listenJob?.cancel()
        listenJob = null
    }

    private fun parseMessage(text: String): ProgressMessage? = try {
        json.decodeFromString(ProgressMessage.serializer(), text)
    } catch (_: Exception) {
        null
    }
}

enum class WsState { Disconnected, Connecting, Connected }
