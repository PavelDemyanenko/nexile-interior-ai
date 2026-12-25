package com.app.data.models

import kotlinx.serialization.Serializable

/**
 * Стандартная обёртка пагинации Spring Data Page<T>.
 * Возвращается эндпоинтами `/products`, `/presets`, `/design/history`, `/orders`, `/notifications`.
 *
 * @param content список элементов текущей страницы
 * @param totalPages общее число страниц
 * @param totalElements общее число элементов
 * @param last является ли страница последней
 * @param first является ли страница первой
 * @param size размер страницы
 * @param number номер текущей страницы (0-based)
 * @param numberOfElements число элементов на текущей странице
 * @param empty пуста ли страница
 */
@Serializable
data class Page<T>(
    val content: List<T> = emptyList(),
    val totalPages: Int = 0,
    val totalElements: Long = 0,
    val last: Boolean = false,
    val first: Boolean = true,
    val size: Int = 20,
    val number: Int = 0,
    val numberOfElements: Int = 0,
    val empty: Boolean = true,
)
