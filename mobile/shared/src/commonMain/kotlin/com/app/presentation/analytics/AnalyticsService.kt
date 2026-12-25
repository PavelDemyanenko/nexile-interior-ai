package com.app.presentation.analytics

/**
 * Платформенный интерфейс аналитики.
 * expect/actual: Android — Firebase Analytics, iOS — Yandex Metrica.
 * TODO: реализовать actual для каждой платформы.
 */
interface AnalyticsService {
    fun trackEvent(name: String, params: Map<String, Any> = emptyMap())
    fun trackScreen(screenName: String, params: Map<String, Any> = emptyMap())
    fun trackError(error: Throwable, params: Map<String, Any> = emptyMap())
}

/**
 * Стандартные события аналитики приложения.
 */
object AnalyticsEvents {
    const val SCREEN_VIEW = "screen_view"
    const val STYLE_SELECTED = "style_selected"
    const val GENERATION_STARTED = "generation_started"
    const val GENERATION_COMPLETED = "generation_completed"
    const val GENERATION_FAILED = "generation_failed"
    const val PRODUCT_ADDED_TO_CART = "product_added_to_cart"
    const val CHECKOUT_STARTED = "checkout_started"
    const val PAYMENT_COMPLETED = "payment_completed"
    const val CREDITS_PURCHASED = "credits_purchased"
    const val PLAN_UPGRADED = "plan_upgraded"
    const val LOGIN = "login"
    const val SIGNUP = "signup"
    const val GUEST_LOGIN = "guest_login"
}

/**
 * No-op реализация для testing/desktop.
 * Не отправляет данные — просто логирует в stdout.
 */
class NoOpAnalyticsService : AnalyticsService {
    override fun trackEvent(name: String, params: Map<String, Any>) {
        println("[Analytics] event: $name, params: $params")
    }

    override fun trackScreen(screenName: String, params: Map<String, Any>) {
        println("[Analytics] screen: $screenName, params: $params")
    }

    override fun trackError(error: Throwable, params: Map<String, Any>) {
        println("[Analytics] error: ${error.message}, params: $params")
    }
}
