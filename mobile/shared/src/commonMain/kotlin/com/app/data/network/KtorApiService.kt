package com.app.data.network

import com.app.data.models.AuthResponse
import com.app.data.models.CreditBalanceResponse
import com.app.data.models.DesignRequest
import com.app.data.models.DesignResponse
import com.app.data.models.ErrorResponse
import com.app.data.models.GenerationResponse
import com.app.data.models.LoginRequest
import com.app.data.models.ManualEligibilityResponse
import com.app.data.models.ManualGenerationRequest
import com.app.data.models.ManualGenerationResponse
import com.app.data.models.NotificationResponse
import com.app.data.models.OrderItemRequest
import com.app.data.models.OrderRequest
import com.app.data.models.OrderResponse
import com.app.data.models.Page
import com.app.data.models.PasswordResetConfirmRequest
import com.app.data.models.PasswordResetRequest
import com.app.data.models.PresetResponse
import com.app.data.models.PricingResponse
import com.app.data.models.ProductResponse
import com.app.data.models.SendProductListRequest
import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.models.ConfirmPurchaseRequest
import com.app.data.models.RegisterDeviceRequest
import com.app.data.models.RegisterRequest
import com.app.data.models.PurchaseResultResponse
import com.app.data.models.SubscriptionResponse
import com.app.data.models.TaskStatusResponse
import com.app.data.models.UnreadCountResponse
import com.app.data.models.UpdateProfileRequest
import com.app.data.models.UpgradePlanRequest
import com.app.data.models.UploadResponse
import com.app.data.models.UsageStatsResponse
import com.app.data.models.UserProfileResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.ContentDisposition
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.Json

/**
 * Ktor-реализация [ApiService]. Использует полный [ApiConfig.baseUrl] для каждого запроса.
 * Бросает [ApiException] при ошибках сети/сервера с распарсенным [ErrorResponse].
 */
class KtorApiService(
    private val client: HttpClient,
    private val json: Json,
) : ApiService {

    private val base = "${ApiConfig.baseUrl}${ApiConfig.API_PREFIX}"

    // ===================== Auth =====================

    override suspend fun register(req: RegisterRequest): AuthResponse =
        post("$base/auth/register", req)

    override suspend fun login(req: LoginRequest): AuthResponse =
        post("$base/auth/login", req)

    override suspend fun guest(): AuthResponse =
        client.post("$base/auth/guest").bodyOrThrow()

    override suspend fun refreshToken(refreshToken: String): AuthResponse =
        post("$base/auth/refresh", com.app.data.models.RefreshTokenRequest(refreshToken))

    override suspend fun logout(refreshToken: String) {
        client.post("$base/auth/logout") {
            setBody(com.app.data.models.RefreshTokenRequest(refreshToken))
        }.ensureSuccess()
    }

    override suspend fun logoutAll() {
        client.post("$base/auth/logout-all").ensureSuccess()
    }

    override suspend fun deleteAccount() {
        client.delete("$base/users/me").ensureSuccess()
    }

    override suspend fun requestPasswordReset(req: PasswordResetRequest) {
        postUnit("$base/auth/password-reset", req)
    }

    override suspend fun confirmPasswordReset(req: PasswordResetConfirmRequest) {
        postUnit("$base/auth/password-reset/confirm", req)
    }

    // ===================== Design =====================

    override suspend fun generateDesign(req: DesignRequest): DesignResponse =
        post("$base/design/generate", req)

    override suspend fun getPricing(): PricingResponse =
        client.get("$base/design/pricing").bodyOrThrow()

    override suspend fun getTaskStatus(taskId: String): TaskStatusResponse =
        client.get("$base/design/task/$taskId/status").bodyOrThrow()

    override suspend fun getTask(taskId: String): DesignResponse =
        client.get("$base/design/task/$taskId").bodyOrThrow()

    override suspend fun getDesignHistory(page: Int, size: Int): Page<GenerationResponse> =
        client.get("$base/design/history") {
            parameter("page", page)
            parameter("size", size)
        }.bodyOrThrow()

    override suspend fun getGeneration(generationId: String): GenerationResponse =
        client.get("$base/design/generation/$generationId").bodyOrThrow()

    override suspend fun deleteGeneration(generationId: String) {
        client.delete("$base/design/generation/$generationId").ensureSuccess()
    }

    override suspend fun boostTask(taskId: String) {
        client.post("$base/design/task/$taskId/boost").ensureSuccess()
    }

    override suspend fun getFreeManualGenerationEligibility(): ManualEligibilityResponse =
        client.get("$base/design/generate-free-manual/eligibility").bodyOrThrow()

    override suspend fun generateFreeManual(req: ManualGenerationRequest): ManualGenerationResponse =
        post("$base/design/generate-free-manual", req)

    override suspend fun generateManual(req: ManualGenerationRequest): ManualGenerationResponse =
        post("$base/design/generate-manual", req)

    // ===================== Presets =====================

    override suspend fun getPresets(page: Int, size: Int): Page<PresetResponse> =
        client.get("$base/presets") {
            parameter("page", page)
            parameter("size", size)
        }.bodyOrThrow()

    override suspend fun getAllPresets(): List<PresetResponse> =
        client.get("$base/presets/all").bodyOrThrow()

    override suspend fun getPreset(slug: String): PresetResponse =
        client.get("$base/presets/$slug").bodyOrThrow()

    override suspend fun searchPresets(q: String): List<PresetResponse> =
        client.get("$base/presets/search") { parameter("keyword", q) }.bodyOrThrow()

    override suspend fun getPresetsByStyle(style: String): List<PresetResponse> =
        client.get("$base/presets/style/$style").bodyOrThrow()

    override suspend fun getPopularPresets(size: Int): List<PresetResponse> =
        client.get("$base/presets/popular") { parameter("size", size) }.bodyOrThrow()

    override suspend fun getPresetCategories(): List<String> =
        client.get("$base/presets/categories").bodyOrThrow()

    override suspend fun getPresetsByCategory(categoryGroup: String): List<PresetResponse> =
        client.get("$base/presets/category/$categoryGroup").bodyOrThrow()

    // ===================== Products =====================

    override suspend fun getProducts(page: Int, size: Int): Page<ProductResponse> =
        client.get("$base/products") {
            parameter("page", page)
            parameter("size", size)
        }.bodyOrThrow()

    override suspend fun getProduct(productId: String): ProductResponse =
        client.get("$base/products/$productId").bodyOrThrow()

    override suspend fun searchProducts(keyword: String): List<ProductResponse> =
        client.get("$base/products/search") { parameter("keyword", keyword) }.bodyOrThrow()

    override suspend fun getProductsByCategory(category: String): List<ProductResponse> =
        client.get("$base/products/category/$category").bodyOrThrow()

    override suspend fun getProductsByStyle(style: String): List<ProductResponse> =
        client.get("$base/products/style/$style").bodyOrThrow()

    override suspend fun getPopularProducts(size: Int): List<ProductResponse> =
        client.get("$base/products/popular") { parameter("size", size) }.bodyOrThrow()

    override suspend fun filterProducts(category: String?, minPrice: Double?, maxPrice: Double?): List<ProductResponse> =
        client.get("$base/products/filter") {
            category?.let { parameter("category", it) }
            minPrice?.let { parameter("minPrice", it) }
            maxPrice?.let { parameter("maxPrice", it) }
        }.bodyOrThrow()

    override suspend fun sendProductList(taskId: String, email: String?) {
        postUnit("$base/products/send-list", SendProductListRequest(taskId, email))
    }

    // ===================== Orders =====================

    override suspend fun createOrder(req: OrderRequest): OrderResponse =
        post("$base/orders", req)

    override suspend fun createCartFromTask(taskId: String): OrderResponse =
        client.post("$base/orders/cart") { parameter("taskId", taskId) }.bodyOrThrow()

    override suspend fun addOrderItem(orderId: String, item: OrderItemRequest): OrderResponse =
        post("$base/orders/$orderId/items", item)

    override suspend fun removeOrderItem(orderId: String, itemId: String): OrderResponse =
        client.delete("$base/orders/$orderId/items/$itemId").bodyOrThrow()

    override suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int): OrderResponse =
        client.patch("$base/orders/$orderId/items/$itemId") { parameter("quantity", quantity) }.bodyOrThrow()

    override suspend fun checkoutOrder(orderId: String): OrderResponse =
        client.post("$base/orders/$orderId/checkout").bodyOrThrow()

    override suspend fun getOrders(page: Int, size: Int): Page<OrderResponse> =
        client.get("$base/orders") {
            parameter("page", page)
            parameter("size", size)
        }.bodyOrThrow()

    override suspend fun getOrder(orderId: String): OrderResponse =
        client.get("$base/orders/$orderId").bodyOrThrow()

    override suspend fun getCartByTask(taskId: String): OrderResponse? =
        safeGet("$base/orders/task/$taskId/cart")

    override suspend fun payOrder(orderId: String): OrderResponse =
        client.patch("$base/orders/$orderId/pay").bodyOrThrow()

    override suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?): OrderResponse =
        client.post("$base/orders/from-task/$taskId") {
            val body = buildMap {
                shippingAddress?.let { put("shippingAddress", it) }
                notes?.let { put("notes", it) }
            }
            if (body.isNotEmpty()) setBody(body)
        }.bodyOrThrow()

    override suspend fun cancelOrder(orderId: String) {
        client.delete("$base/orders/$orderId").ensureSuccess()
    }

    // ===================== Credits & Subscription =====================

    override suspend fun getCreditBalance(): CreditBalanceResponse =
        client.get("$base/credits/balance").bodyOrThrow()

    override suspend fun purchaseCredits(req: PurchaseCreditsRequest): PurchaseCreditsResponse =
        post("$base/credits/purchase", req)

    override suspend fun getSubscription(): SubscriptionResponse =
        client.get("$base/subscription/plan").bodyOrThrow()

    override suspend fun upgradePlan(req: UpgradePlanRequest): SubscriptionResponse =
        post("$base/subscription/upgrade", req)

    override suspend fun downgradePlan(req: UpgradePlanRequest): SubscriptionResponse =
        post("$base/subscription/downgrade", req)

    override suspend fun getUsageStats(): UsageStatsResponse =
        client.get("$base/subscription/usage").bodyOrThrow()

    override suspend fun confirmPurchase(invoiceId: String): PurchaseResultResponse =
        post("$base/billing/purchases", ConfirmPurchaseRequest(invoiceId))

    // ===================== Notifications =====================

    override suspend fun getNotifications(page: Int, size: Int): Page<NotificationResponse> =
        client.get("$base/notifications") {
            parameter("page", page)
            parameter("size", size)
        }.bodyOrThrow()

    override suspend fun getUnreadCount(): UnreadCountResponse =
        client.get("$base/notifications/unread-count").bodyOrThrow()

    override suspend fun markNotificationRead(notificationId: String) {
        client.put("$base/notifications/$notificationId/read").ensureSuccess()
    }

    override suspend fun markAllNotificationsRead() {
        client.put("$base/notifications/read-all").ensureSuccess()
    }

    // ===================== User =====================

    override suspend fun getMyProfile(): UserProfileResponse =
        client.get("$base/users/me").bodyOrThrow()

    override suspend fun updateMyProfile(req: UpdateProfileRequest): UserProfileResponse =
        put("$base/users/me", req)

    override suspend fun registerDevice(token: String, platform: String) {
        postUnit("$base/users/me/devices", RegisterDeviceRequest(token, platform))
    }

    override suspend fun unregisterDevice(token: String) {
        client.delete("$base/users/me/devices/$token").ensureSuccess()
    }

    override suspend fun uploadFile(bytes: ByteArray, contentType: String, fileName: String): UploadResponse {
        return client.post("$base/uploads") {
            contentType(ContentType.MultiPart.FormData)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("file", bytes, Headers.build {
                            append(HttpHeaders.ContentType, contentType)
                            append(HttpHeaders.ContentDisposition, "filename=$fileName")
                        })
                        append("contentType", contentType)
                    },
                ),
            )
        }.bodyOrThrow()
    }

    // ===================== Helpers =====================

    private suspend inline fun <reified Req, reified Res> post(url: String, body: Req): Res =
        client.post(url) { setBody(body) }.bodyOrThrow()

    private suspend inline fun <reified Req, reified Res> put(url: String, body: Req): Res =
        client.put(url) { setBody(body) }.bodyOrThrow()

    private suspend inline fun <reified Req> postUnit(url: String, body: Req) {
        client.post(url) { setBody(body) }.ensureSuccess()
    }

    private suspend inline fun <reified T> safeGet(url: String): T? = try {
        client.get(url).bodyOrThrow<T>()
    } catch (e: ApiException) {
        if (e.isNotFound) null else throw e
    }

    private suspend inline fun <reified T> HttpResponse.bodyOrThrow(): T {
        ensureSuccess()
        return body<T>()
    }

    private suspend fun HttpResponse.ensureSuccess() {
        if (status.value !in 200..299) {
            val error: ErrorResponse? = try { body() } catch (_: Throwable) { null }
            throw ApiException(
                message = error?.message ?: status.description,
                code = error?.code ?: status.value.toString(),
                httpStatus = status.value,
            )
        }
    }
}
