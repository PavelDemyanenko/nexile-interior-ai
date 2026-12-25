package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.Plan
import com.app.data.models.UsageStatsResponse
import com.app.data.network.uiMessage
import com.app.domain.repository.BillingRepository
import com.app.presentation.components.UiState
import com.app.presentation.purchase.PurchaseResult
import com.app.presentation.purchase.PurchaseService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * store productId для каждого покупаемого тарифа/пакета - должно совпадать с
 * `StoreProduct` на бэкенде (`designgen-billing/.../model/StoreProduct.java`) и с реальными
 * продуктами, заведёнными в магазине приложений Console. START теперь тоже платный (plan_start); FREE - отсутствие подписки, не продаётся.
 */
object StoreProductIds {
    const val CREDITS_50 = "credits_50"
    const val CREDITS_150 = "credits_150"
    const val CREDITS_500 = "credits_500"

    val ALL_PRODUCTS = listOf(
        CREDITS_50, CREDITS_150, CREDITS_500, "plan_start", "plan_profi", "plan_studio",
    )

    fun forPlan(plan: Plan): String? = when (plan) {
        Plan.PROFI -> "plan_profi"
        Plan.STUDIO -> "plan_studio"
        Plan.START -> "plan_start"
        Plan.FREE -> null
    }
}

/**
 * Состояние экрана тарифов.
 */
data class SubscriptionsState(
    val usage: UiState<UsageStatsResponse> = UiState.Loading,
    val purchaseLoading: Boolean = false,
    /** Цены из store SDK (productId -> подпись); пусто - экраны показывают фолбэк-цены. */
    val prices: Map<String, String> = emptyMap(),
    val error: String? = null,
)

/**
 * Экран тарифов и кредитов. Покупка (пакета кредитов или тарифа) всегда идёт через Оплата в магазине
 * SDK ([PurchaseService]) - сервер никогда не начисляет кредиты/меняет тариф по прямому запросу
 * клиента, только по verified `invoiceId` (см. [BillingRepository.confirmPurchase]).
 */
class SubscriptionsViewModel(
    private val billingRepository: BillingRepository,
    private val purchaseService: PurchaseService,
) : ViewModel() {
    private val _state = MutableStateFlow(SubscriptionsState())
    val state = _state.asStateFlow()

    /** Общий кэшированный баланс — тот же источник, что использует Home/Result/Gallery. */
    val credits = billingRepository.balance

    init { load() }

    fun load() {
        viewModelScope.launch {
            launch {
                val prices = runCatching { purchaseService.getProductPrices(StoreProductIds.ALL_PRODUCTS) }
                    .getOrDefault(emptyMap())
                if (prices.isNotEmpty()) _state.value = _state.value.copy(prices = prices)
            }
            _state.value = _state.value.copy(usage = UiState.Loading, error = null)
            launch {
                try { billingRepository.getCreditBalance() }
                catch (_: Throwable) {}
            }
            launch {
                try { _state.value = _state.value.copy(usage = UiState.Content(billingRepository.getUsageStats())) }
                catch (e: Throwable) { _state.value = _state.value.copy(usage = UiState.Error(e.uiMessage())) }
            }
        }
    }

    fun purchaseCreditsPack(productId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(purchaseLoading = true, error = null)
            val userId = currentUserId()
            if (userId == null) {
                _state.value = _state.value.copy(purchaseLoading = false, error = "Не удалось определить аккаунт. Попробуйте ещё раз")
                return@launch
            }
            when (val result = purchaseService.purchase(productId, userId)) {
                is PurchaseResult.Success -> confirmPurchase(result.invoiceId)
                is PurchaseResult.Cancelled -> _state.value = _state.value.copy(purchaseLoading = false)
                is PurchaseResult.Failure ->
                    _state.value = _state.value.copy(purchaseLoading = false, error = result.message)
            }
        }
    }

    /** @return true если оплата прошла и подтверждена бэкендом. */
    suspend fun upgrade(plan: Plan): Boolean {
        val productId = StoreProductIds.forPlan(plan) ?: return false
        _state.value = _state.value.copy(purchaseLoading = true, error = null)
        val userId = currentUserId()
        if (userId == null) {
            _state.value = _state.value.copy(purchaseLoading = false, error = "Не удалось определить аккаунт. Попробуйте ещё раз")
            return false
        }
        return when (val result = purchaseService.purchase(productId, userId)) {
            is PurchaseResult.Success -> {
                val confirmed = confirmPurchase(result.invoiceId)
                confirmed
            }
            is PurchaseResult.Cancelled -> {
                _state.value = _state.value.copy(purchaseLoading = false)
                false
            }
            is PurchaseResult.Failure -> {
                _state.value = _state.value.copy(purchaseLoading = false, error = result.message)
                false
            }
        }
    }

    fun downgrade(plan: Plan) {
        viewModelScope.launch {
            try { billingRepository.downgradePlan(plan.name) ; load() }
            catch (e: Throwable) { _state.value = _state.value.copy(error = e.uiMessage()) }
        }
    }

    /** Id аккаунта на нашем сервере - передаётся в магазине приложений как appUserId, чтобы инвойс был привязан к пользователю. */
    private suspend fun currentUserId(): String? =
        try { billingRepository.getCreditBalance().userId } catch (_: Throwable) { null }

    private suspend fun confirmPurchase(invoiceId: String): Boolean {
        return try {
            billingRepository.confirmPurchase(invoiceId)
            _state.value = _state.value.copy(purchaseLoading = false)
            load()
            true
        } catch (e: Throwable) {
            _state.value = _state.value.copy(purchaseLoading = false, error = e.uiMessage())
            false
        }
    }
}
