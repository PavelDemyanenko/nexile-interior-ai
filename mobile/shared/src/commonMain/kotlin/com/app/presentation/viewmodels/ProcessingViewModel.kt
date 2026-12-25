package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.TaskStatus
import com.app.data.network.ProgressWebSocket
import com.app.data.network.TaskStorage
import com.app.data.network.isNetworkError
import com.app.data.network.uiMessage
import com.app.data.models.ProgressMessage
import com.app.domain.models.DesignResult
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Состояние экрана Processing.
 */
sealed interface ProcessingState {
    data object Idle : ProcessingState
    data class Progress(val result: DesignResult, val status: TaskStatus) : ProcessingState
    data class Completed(val result: DesignResult) : ProcessingState
    data class Failed(
        val error: String,
        val errorCode: String?,
        val creditsRefunded: Boolean,
        val taskId: String,
    ) : ProcessingState
    data class NetworkError(val error: String, val taskId: String) : ProcessingState
}

/**
 * Экран генерации (Processing): WebSocket + REST polling fallback.
 * Обрабатывает PENDING, PROCESSING, RELAX, AWAITING_OPERATOR, COMPLETED, FAILED.
 * При FAILED — обновляет баланс кредитов (бэкенд возвращает кредиты автоматически).
 */
class ProcessingViewModel(
    private val designRepository: DesignRepository,
    private val billingRepository: BillingRepository,
    private val progressWebSocket: ProgressWebSocket,
    private val taskStorage: TaskStorage,
) : ViewModel() {
    private val _state = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val state = _state.asStateFlow()

    val credits = billingRepository.balance

    private var pollJob: Job? = null
    private var wsJob: Job? = null
    private var taskId: String? = null
    private var wsConnected = false

    fun start(taskId: String) {
        this.taskId = taskId
        taskStorage.saveActiveTask(taskId)
        stop()
        _state.value = ProcessingState.Idle
        viewModelScope.launch { try { billingRepository.getCreditBalance() } catch (_: Throwable) {} }
        startWebSocket(taskId)
        startPolling(taskId)
    }

    private fun startWebSocket(id: String) {
        progressWebSocket.connect(id, viewModelScope)
        wsJob = viewModelScope.launch {
            progressWebSocket.messages.collect { msg ->
                handleWsMessage(id, msg)
            }
        }
    }

    private suspend fun handleWsMessage(id: String, msg: ProgressMessage) {
        when (msg.status) {
            TaskStatus.COMPLETED.name -> {
                taskStorage.clearActiveTask()
                val result = designRepository.getTask(id)
                _state.value = ProcessingState.Completed(result)
                stop()
            }
            TaskStatus.FAILED.name -> {
                taskStorage.clearActiveTask()
                val result = designRepository.getTask(id)
                val creditsRefunded = refreshBalanceAfterFailure()
                _state.value = ProcessingState.Failed(
                    error = msg.error ?: result.error ?: "Генерация не удалась",
                    errorCode = result.errorCode,
                    creditsRefunded = creditsRefunded,
                    taskId = id,
                )
                stop()
            }
            TaskStatus.PROCESSING.name,
            TaskStatus.PENDING.name,
            TaskStatus.RELAX.name,
            TaskStatus.AWAITING_OPERATOR.name -> {
                wsConnected = true
                pollJob?.cancel()
                val progressValue = msg.progress.takeIf { it > 0 } ?: 0
                val result = DesignResult(
                    taskId = id,
                    status = TaskStatus.valueOf(msg.status),
                    progress = progressValue,
                    presetName = null,
                    style = null,
                    mood = null,
                    roomType = null,
                    colorPalette = emptyList(),
                    keyElements = emptyList(),
                    description = msg.message,
                    finalImagePath = msg.finalImagePath,
                    originalImagePath = null,
                    products = emptyList(),
                    mode = null,
                    error = msg.error,
                    errorCode = null,
                )
                _state.value = ProcessingState.Progress(
                    result = result,
                    status = TaskStatus.valueOf(msg.status),
                )
                // RELAX and AWAITING_OPERATOR both rely on the WS channel for their
                // (much longer) completion notification instead of re-polling REST.
                if (msg.status != TaskStatus.RELAX.name && msg.status != TaskStatus.AWAITING_OPERATOR.name) {
                    startPolling(id)
                }
            }
        }
    }

    private fun startPolling(id: String) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            var consecutiveErrors = 0
            var pollDelay = 2_000L
            while (kotlin.coroutines.coroutineContext[Job]?.isActive == true) {
                delay(if (wsConnected) 10_000L else pollDelay)
                try {
                    val status = designRepository.getTaskStatus(id)
                    consecutiveErrors = 0
                    if (!wsConnected) {
                        pollDelay = (pollDelay * 1.5).toLong().coerceAtMost(10_000L)
                    }
                    when (status.status) {
                        TaskStatus.COMPLETED.name -> {
                            taskStorage.clearActiveTask()
                            val result = designRepository.getTask(id)
                            _state.value = ProcessingState.Completed(result)
                            stop()
                            return@launch
                        }
                        TaskStatus.FAILED.name -> {
                            taskStorage.clearActiveTask()
                            val result = designRepository.getTask(id)
                            val creditsRefunded = refreshBalanceAfterFailure()
                            _state.value = ProcessingState.Failed(
                                error = result.error ?: status.error ?: "Генерация не удалась",
                                errorCode = result.errorCode ?: status.errorCode,
                                creditsRefunded = creditsRefunded,
                                taskId = id,
                            )
                            stop()
                            return@launch
                        }
                        TaskStatus.PENDING.name,
                        TaskStatus.PROCESSING.name,
                        TaskStatus.RELAX.name,
                        TaskStatus.AWAITING_OPERATOR.name -> {
                            if (!wsConnected) {
                                val result = DesignResult(
                                    taskId = id,
                                    status = TaskStatus.valueOf(status.status),
                                    progress = status.progress,
                                    presetName = null,
                                    style = null,
                                    mood = null,
                                    roomType = null,
                                    colorPalette = emptyList(),
                                    keyElements = emptyList(),
                                    description = null,
                                    finalImagePath = null,
                                    originalImagePath = null,
                                    products = emptyList(),
                                    mode = null,
                                    error = status.error,
                                    errorCode = status.errorCode,
                                )
                                _state.value = ProcessingState.Progress(
                                    result = result,
                                    status = TaskStatus.valueOf(status.status),
                                )
                            }
                        }
                    }
                } catch (e: Throwable) {
                    consecutiveErrors++
                    if (e.isNetworkError() && consecutiveErrors >= 3 && !wsConnected) {
                        _state.value = ProcessingState.NetworkError(
                            error = e.uiMessage(),
                            taskId = id,
                        )
                        return@launch
                    }
                    if (consecutiveErrors >= 5 && !wsConnected) {
                        _state.value = ProcessingState.Failed(
                            error = e.uiMessage(),
                            errorCode = null,
                            creditsRefunded = false,
                            taskId = id,
                        )
                        return@launch
                    }
                    pollDelay = (pollDelay * 1.5).toLong().coerceAtMost(10_000L)
                    val jitter = (pollDelay * 0.1).toLong()
                    delay(pollDelay + (0..jitter).random())
                }
            }
        }
    }

    private suspend fun refreshBalanceAfterFailure(): Boolean = try {
        billingRepository.getCreditBalance()
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    fun boostTask() {
        val id = taskId ?: return
        viewModelScope.launch {
            try {
                designRepository.boostTask(id)
                billingRepository.getCreditBalance()
                start(id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun retry() {
        val id = taskId ?: return
        start(id)
    }

    fun stop() {
        progressWebSocket.disconnect()
        wsJob?.cancel()
        wsJob = null
        pollJob?.cancel()
        pollJob = null
        wsConnected = false
    }

    /** Завершить задачу (очистить storage после Completed/Failed/Cancel). */
    fun clearTask() {
        taskStorage.clearActiveTask()
    }

    override fun onCleared() {
        super.onCleared()
        stop()
    }
}
