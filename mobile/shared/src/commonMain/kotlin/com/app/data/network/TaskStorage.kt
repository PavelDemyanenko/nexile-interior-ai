package com.app.data.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Хранилище активных фоновых задач генерации (RELAX mode).
 * Хранит taskId задач, которые выполняются в фоне.
 * При перезапуске приложения — проверяем статус и перенаправляем на результат.
 * TODO: заменить на платформенное хранилище (SharedPreferences/UserDefaults).
 */
class TaskStorage {
    private val _activeTaskId = MutableStateFlow<String?>(null)
    val activeTaskId: StateFlow<String?> = _activeTaskId.asStateFlow()

    fun saveActiveTask(taskId: String) {
        _activeTaskId.value = taskId
    }

    fun clearActiveTask() {
        _activeTaskId.value = null
    }

    val hasActiveTask: Boolean get() = _activeTaskId.value != null
}
