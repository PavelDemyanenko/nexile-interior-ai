package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.models.Design
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.presentation.components.ListState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Экран галереи дизайнов.
 */
class GalleryViewModel(
    private val designRepository: DesignRepository,
    private val billingRepository: BillingRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ListState<Design>>(ListState.Loading)
    val state = _state.asStateFlow()

    val credits = billingRepository.balance

    /** Гость не может иметь дизайнов (генерация только для зарегистрированных) - вместо истории показываем приглашение войти. */
    val isGuest: Boolean get() = authRepository.isGuest

    init { load() }

    fun load() {
        if (isGuest) return
        viewModelScope.launch {
            _state.value = ListState.Loading
            viewModelScope.launch { try { billingRepository.getCreditBalance() } catch (_: Throwable) {} }
            try {
                val designs = designRepository.getHistory()
                _state.value = if (designs.isEmpty()) ListState.Empty else ListState.Loaded(designs)
            } catch (e: Throwable) {
                _state.value = ListState.Error(e.uiMessage())
            }
        }
    }

    fun delete(generationId: String) {
        viewModelScope.launch {
            try {
                designRepository.deleteGeneration(generationId)
                load()
            } catch (e: Throwable) {
                _state.value = ListState.Error(e.uiMessage())
            }
        }
    }
}