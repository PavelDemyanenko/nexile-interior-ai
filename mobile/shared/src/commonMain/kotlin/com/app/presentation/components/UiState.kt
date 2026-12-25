package com.app.presentation.components

/**
 * Базовое состояние экрана с тремя ветвями: Loading, Error, Content.
 * @param T тип данных успешного состояния
 */
sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Error(val message: String, val retryable: Boolean = true) : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
}

/**
 * Пустое состояние для списков (помимо Loading/Error/Content).
 */
sealed interface ListState<out T> {
    data object Loading : ListState<Nothing>
    data object Empty : ListState<Nothing>
    data class Error(val message: String) : ListState<Nothing>
    data class Loaded<T>(val items: List<T>) : ListState<T>
}

/** Типизированный конструктор пустого состояния списка (обходит проблему вывода `ListState.Empty`). */
fun <T> emptyListState(): ListState<T> = ListState.Empty as ListState<T>

/** Типизированный конструктор loading-состояния списка. */
fun <T> loadingListState(): ListState<T> = ListState.Loading as ListState<T>