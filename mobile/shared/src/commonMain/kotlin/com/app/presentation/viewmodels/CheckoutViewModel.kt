package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.OrderRepository
import com.app.presentation.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Состояние оформления заказа. */
data class CheckoutState(
    val orderId: String? = null,
    val shippingAddress: String = "",
    val paymentMethod: PaymentMethod = PaymentMethod.CARD,
    val loading: Boolean = false,
    val error: String? = null,
    val confirmed: Boolean = false,
)

enum class PaymentMethod { CARD, APPLE_PAY, CRYPTO }

/**
 * Экран оформления заказа (Checkout) + Payment Processing.
 */
class CheckoutViewModel(
    private val orderRepository: OrderRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CheckoutState())
    val state = _state.asStateFlow()
    val credits = billingRepository.balance

    fun setOrderId(id: String) { _state.value = _state.value.copy(orderId = id) }
    fun onAddressChange(v: String) { _state.value = _state.value.copy(shippingAddress = v) }
    fun onPaymentMethod(m: PaymentMethod) { _state.value = _state.value.copy(paymentMethod = m) }

    fun confirmAndPay() {
        viewModelScope.launch {
            val id = _state.value.orderId ?: return@launch
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                orderRepository.checkout(id)
                orderRepository.pay(id)
                _state.value = _state.value.copy(loading = false, confirmed = true)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(loading = false, error = e.uiMessage())
            }
        }
    }
}