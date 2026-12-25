package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.models.Product
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.ProductRepository
import com.app.presentation.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Экран товара (Product Show).
 */
class ProductViewModel(
    private val productRepository: ProductRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<Product>>(UiState.Loading)
    val state = _state.asStateFlow()

    val credits = billingRepository.balance

    fun load(productId: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            viewModelScope.launch { try { billingRepository.getCreditBalance() } catch (_: Throwable) {} }
            try {
                _state.value = UiState.Content(productRepository.getProduct(productId))
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }
}