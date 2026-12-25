package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.models.Design
import com.app.domain.models.Preset
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.domain.repository.PresetRepository
import com.app.presentation.components.ListState
import com.app.presentation.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Состояние главного экрана (Home).
 */
data class HomeState(
    val credits: Int = 0,
    val recentDesigns: ListState<Design> = ListState.Loading,
    val popularPresets: ListState<Preset> = ListState.Loading,
)

/**
 * Главный экран: последние дизайны + популярные стили + баланс CR.
 */
class HomeViewModel(
    private val designRepository: DesignRepository,
    private val presetRepository: PresetRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                recentDesigns = ListState.Loading,
                popularPresets = ListState.Loading,
            )
            launch { loadCredits() }
            launch { loadRecentDesigns() }
            launch { loadPopularPresets() }
        }
    }

    private suspend fun loadCredits() {
        billingRepository.balance.value?.let { cached ->
            _state.value = _state.value.copy(credits = cached)
        }
        try {
            val balance = billingRepository.getCreditBalance().balance
            _state.value = _state.value.copy(credits = balance)
        } catch (_: Throwable) {}
    }

    private suspend fun loadRecentDesigns() {
        try {
            val designs = designRepository.getHistory()
            _state.value = _state.value.copy(
                recentDesigns = if (designs.isEmpty()) ListState.Empty else ListState.Loaded(designs)
            )
        } catch (e: Throwable) {
            _state.value = _state.value.copy(recentDesigns = ListState.Error(e.uiMessage()))
        }
    }

    private suspend fun loadPopularPresets() {
        try {
            val presets = presetRepository.getPopularPresets()
            _state.value = _state.value.copy(
                popularPresets = if (presets.isEmpty()) ListState.Empty else ListState.Loaded(presets)
            )
        } catch (e: Throwable) {
            _state.value = _state.value.copy(popularPresets = ListState.Error(e.uiMessage()))
        }
    }
}