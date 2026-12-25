package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.OrderResponse
import com.app.data.network.uiMessage
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.OrderRepository
import com.app.presentation.components.ListState
import com.app.presentation.components.emptyListState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Экран истории заказов.
 */
class OrderHistoryViewModel(
    private val orderRepository: OrderRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ListState<OrderResponse>>(ListState.Loading)
    val state = _state.asStateFlow()
    val credits = billingRepository.balance

    fun load() {
        viewModelScope.launch {
            _state.value = ListState.Loading
            try {
                val orders = orderRepository.getOrders(0, 50)
                _state.value = if (orders.isEmpty()) emptyListState() else ListState.Loaded(orders)
            } catch (e: Throwable) {
                _state.value = ListState.Error(e.uiMessage())
            }
        }
    }
}
