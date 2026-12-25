package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.OrderItemRequest
import com.app.data.models.SuggestedProduct
import com.app.data.models.toDomain
import com.app.data.network.uiMessage
import com.app.domain.models.CartItem
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.OrderRepository
import com.app.presentation.components.ListState
import com.app.presentation.components.emptyListState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Состояние корзины.
 */
data class CartState(
    val items: ListState<CartItem> = ListState.Loading,
    val orderId: String? = null,
    val taskId: String? = null,
    val totalAmount: Double = 0.0,
    val showRemoveDialog: Pair<String, String>? = null,
    val isProcessing: Boolean = false,
    val error: String? = null,
)

/**
 * Экран корзины.
 * Полная интеграция с orders API: createCartFromTask, addOrderItem, updateQuantity, removeItem, checkout, pay.
 */
class CartViewModel(
    private val orderRepository: OrderRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CartState())
    val state = _state.asStateFlow()
    val credits = billingRepository.balance

    /**
     * Загружает корзину по taskId. Если корзина не существует — создаёт новую.
     */
    fun loadFromTask(taskId: String) {
        _state.value = _state.value.copy(taskId = taskId)
        viewModelScope.launch {
            _state.value = _state.value.copy(items = ListState.Loading, error = null)
            try {
                val order = orderRepository.getCartByTask(taskId)?.toDomain()
                if (order == null) {
                    val newOrder = orderRepository.createCartFromTask(taskId).toDomain()
                    _state.value = _state.value.copy(
                        items = emptyListState(),
                        orderId = newOrder.orderId,
                        totalAmount = newOrder.totalAmount,
                    )
                } else {
                    _state.value = _state.value.copy(
                        items = if (order.items.isEmpty()) emptyListState() else ListState.Loaded(order.items),
                        orderId = order.orderId,
                        totalAmount = order.totalAmount,
                    )
                }
            } catch (e: Throwable) {
                _state.value = _state.value.copy(items = ListState.Error(e.uiMessage()))
            }
        }
    }

    /**
     * Добавляет товар в корзину (из результата генерации).
     */
    fun addProduct(product: SuggestedProduct, quantity: Int = 1) {
        val orderId = _state.value.orderId ?: return
        val taskId = _state.value.taskId ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isProcessing = true)
            try {
                val updated = orderRepository.addOrderItem(
                    orderId, OrderItemRequest(
                        productId = product.productId,
                        productName = product.name,
                        quantity = quantity,
                        price = product.price ?: 0.0,
                    )
                ).toDomain()
                _state.value = _state.value.copy(
                    items = if (updated.items.isEmpty()) emptyListState() else ListState.Loaded(updated.items),
                    totalAmount = updated.totalAmount,
                    isProcessing = false,
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(isProcessing = false, error = e.uiMessage())
            }
        }
    }

    /**
     * Обновляет количество товара. Если quantity <= 0 — удаляет товар.
     * NOTE: itemId не возвращается в OrderResponse, используется productId как fallback.
     */
    fun updateQuantity(productId: String, quantity: Int) {
        val orderId = _state.value.orderId ?: return
        viewModelScope.launch {
            try {
                val updated = orderRepository.updateOrderItemQuantity(orderId, productId, quantity).toDomain()
                _state.value = _state.value.copy(
                    items = if (updated.items.isEmpty()) emptyListState() else ListState.Loaded(updated.items),
                    totalAmount = updated.totalAmount,
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(error = e.uiMessage())
            }
        }
    }

    fun showRemoveDialog(orderId: String, itemId: String) {
        _state.value = _state.value.copy(showRemoveDialog = orderId to itemId)
    }

    fun hideRemoveDialog() {
        _state.value = _state.value.copy(showRemoveDialog = null)
    }

    fun removeItem(orderId: String, itemId: String) {
        viewModelScope.launch {
            try {
                val updated = orderRepository.removeOrderItem(orderId, itemId).toDomain()
                _state.value = _state.value.copy(
                    items = if (updated.items.isEmpty()) emptyListState() else ListState.Loaded(updated.items),
                    totalAmount = updated.totalAmount,
                    showRemoveDialog = null,
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(
                    items = ListState.Error(e.uiMessage()),
                    showRemoveDialog = null,
                )
            }
        }
    }

    /**
     * Оформление заказа: checkout + pay. Возвращает orderId через [onSuccess].
     */
    fun checkoutAndPay(onSuccess: (orderId: String) -> Unit, onError: (String) -> Unit) {
        val orderId = _state.value.orderId ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isProcessing = true, error = null)
            try {
                orderRepository.checkout(orderId)
                orderRepository.pay(orderId)
                _state.value = _state.value.copy(isProcessing = false)
                onSuccess(orderId)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(isProcessing = false, error = e.uiMessage())
                onError(e.uiMessage())
            }
        }
    }
}
