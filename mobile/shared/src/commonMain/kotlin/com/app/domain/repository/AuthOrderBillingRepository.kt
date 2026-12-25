package com.app.domain.repository

import com.app.data.models.AuthResponse
import com.app.data.models.CreditBalanceResponse
import com.app.data.models.LoginRequest
import com.app.data.models.OrderRequest
import com.app.data.models.OrderResponse
import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.models.RegisterRequest
import com.app.data.models.PurchaseResultResponse
import com.app.data.models.SubscriptionResponse
import com.app.data.models.UpdateProfileRequest
import com.app.data.models.UpgradePlanRequest
import com.app.data.models.UsageStatsResponse
import com.app.data.models.UserProfileResponse
import kotlinx.coroutines.flow.StateFlow

/** Репозиторий аутентификации и профиля. */
interface AuthRepository {
    suspend fun register(req: RegisterRequest): AuthResponse
    suspend fun login(req: LoginRequest): AuthResponse
    suspend fun guest(): AuthResponse
    suspend fun logout()
    suspend fun logoutAll()
    suspend fun deleteAccount()
    suspend fun requestPasswordReset(email: String)
    suspend fun confirmPasswordReset(token: String, newPassword: String)
    suspend fun getProfile(): UserProfileResponse
    suspend fun updateProfile(req: UpdateProfileRequest): UserProfileResponse
    suspend fun registerDevice(token: String, platform: String)
    suspend fun unregisterDevice(token: String)
    val isAuthorized: Boolean

    /** True for an anonymous guest session (see [com.app.data.network.TokenStorage.isGuest]). */
    val isGuest: Boolean
}

/** Репозиторий биллинга (кредиты + подписки). */
interface BillingRepository {
    val balance: StateFlow<Int?>
    suspend fun getCreditBalance(): CreditBalanceResponse
    suspend fun purchaseCredits(amount: Int): PurchaseCreditsResponse
    suspend fun getSubscription(): SubscriptionResponse
    suspend fun upgradePlan(planName: String): SubscriptionResponse
    suspend fun downgradePlan(planName: String): SubscriptionResponse
    suspend fun getUsageStats(): UsageStatsResponse

    /** Верифицирует провайдер-покупку на бэкенде и начисляет кредиты/меняет тариф. */
    suspend fun confirmPurchase(invoiceId: String): PurchaseResultResponse
}

/** Репозиторий заказов и корзины. */
interface OrderRepository {
    suspend fun createOrder(req: OrderRequest): OrderResponse
    suspend fun createCartFromTask(taskId: String): OrderResponse
    suspend fun getCartByTask(taskId: String): OrderResponse?
    suspend fun addOrderItem(orderId: String, item: com.app.data.models.OrderItemRequest): OrderResponse
    suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int): OrderResponse
    suspend fun removeOrderItem(orderId: String, itemId: String): OrderResponse
    suspend fun getOrders(page: Int = 0, size: Int = 20): List<OrderResponse>
    suspend fun getOrder(orderId: String): OrderResponse
    suspend fun checkout(orderId: String): OrderResponse
    suspend fun pay(orderId: String): OrderResponse
    suspend fun cancelOrder(orderId: String)
    suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?): OrderResponse
}
