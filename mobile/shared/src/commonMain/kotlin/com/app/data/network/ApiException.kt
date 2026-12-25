package com.app.data.network

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.TimeoutCancellationException

/**
 * Доменная ошибка сетевого слоя. [code] — строковый код бэкенда (например "SEC_5001")
 * или HTTP-статус; [httpStatus] — числовой HTTP-код.
 */
class ApiException(
    message: String,
    val code: String,
    val httpStatus: Int,
    val isConnectivity: Boolean = false,
    cause: Throwable? = null,
) : Exception(message, cause) {
    val isAuth: Boolean get() = httpStatus == HttpStatusCode.Unauthorized.value
    val isNotFound: Boolean get() = httpStatus == HttpStatusCode.NotFound.value
    val isNetwork: Boolean get() = httpStatus in 500..599
    val isForbidden: Boolean get() = httpStatus == HttpStatusCode.Forbidden.value
    val isRateLimited: Boolean get() = httpStatus == HttpStatusCode.TooManyRequests.value
}

/**
 * Коды бэкенда (`ErrorCodes.java`), для которых нужен конкретный русский текст вместо сырого
 * сообщения сервера (которое часто на английском - "Access denied", "Rate limit exceeded...").
 */
private object BackendErrorCode {
    /** Роль не позволяет действие - в первую очередь гость (`GUEST`) на защищённых путях. */
    const val AUTHORIZATION_FAILED = "SEC_5002"
    /** Действие требует зарегистрированного аккаунта. */
    const val ACCOUNT_REQUIRED = "USER_1006"
    const val RATE_LIMITED = "SEC_5004"
    const val FREE_GENERATION_LIMIT_REACHED = "PROC_3012"
    /** Бесплатная ручная генерация на этом аккаунте уже использована (`MANUAL_GENERATION_ALREADY_USED`). */
    const val MANUAL_GENERATION_ALREADY_USED = "PROC_3010"
}

/**
 * Проверяет, является ли throwable сетевой ошибкой (нет соединения, таймаут, сервер недоступен).
 * Использует имя класса, т.к. java.net.* недоступны в commonMain KMP.
 */
fun Throwable.isNetworkError(): Boolean {
    if (this is ApiException && (isConnectivity || isNetwork)) return true
    val className = this::class.simpleName ?: ""
    return className in setOf(
        "ConnectException", "SocketTimeoutException", "UnknownHostException",
        "ConnectTimeoutException", "HttpRequestTimeoutException", "IOException",
        "SocketException", "EOFException", "UnresolvedAddressException",
    ) || this is TimeoutCancellationException
}

/** Человекочитаемое сообщение об ошибке для UI. */
fun Throwable.uiMessage(): String {
    if (this is ApiException) {
        if (isConnectivity) return "Нет соединения с сервером"
        // Конкретный текст для кодов, под которые сервер обычно не пишет понятного пользователю
        // сообщения (403 у гостя/незарегистрированного, 429 от общего лимита или от лимита
        // бесплатных генераций) - см. AGENTS.md, "Отказы rate limit и 403 для гостя".
        when (code) {
            BackendErrorCode.AUTHORIZATION_FAILED, BackendErrorCode.ACCOUNT_REQUIRED ->
                return "Это действие доступно только зарегистрированным пользователям. Войдите или создайте аккаунт."
            BackendErrorCode.FREE_GENERATION_LIMIT_REACHED ->
                return "Бесплатные генерации на сегодня закончились. Попробуйте завтра или используйте платную генерацию."
            BackendErrorCode.MANUAL_GENERATION_ALREADY_USED ->
                return "Бесплатная генерация уже использована. Воспользуйтесь быстрой или платной генерацией."
            BackendErrorCode.RATE_LIMITED ->
                return "Слишком много запросов. Подождите немного и попробуйте снова."
        }
        if (isForbidden) return "Действие недоступно для вашей учётной записи."
        if (isRateLimited) return "Слишком много запросов. Подождите немного и попробуйте снова."
        return message ?: "Ошибка сервера"
    }
    val className = this::class.simpleName ?: ""
    return when {
        className in setOf("ConnectException", "UnknownHostException", "IOException", "SocketException", "EOFException", "UnresolvedAddressException") -> "Нет соединения с сервером"
        className in setOf("SocketTimeoutException", "ConnectTimeoutException", "HttpRequestTimeoutException") -> "Превышено время ожидания"
        this is TimeoutCancellationException -> "Превышено время ожидания"
        else -> message ?: "Неизвестная ошибка"
    }
}
