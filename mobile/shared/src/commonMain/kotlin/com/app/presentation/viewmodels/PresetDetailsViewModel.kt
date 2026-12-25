package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.domain.models.Preset
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.PresetRepository
import com.app.presentation.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PresetDetailsState(
    val presetName: String? = null,
    val uiState: UiState<Preset> = UiState.Loading,
    val credits: Int = 0,
)

class PresetDetailsViewModel(
    private val presetRepository: PresetRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(PresetDetailsState())
    val state = _state.asStateFlow()

    fun load(slug: String) {
        _state.value = PresetDetailsState(uiState = UiState.Loading)
        billingRepository.balance.value?.let { cached ->
            _state.value = _state.value.copy(credits = cached)
        }
        viewModelScope.launch {
            try {
                val balance = billingRepository.getCreditBalance().balance
                _state.value = _state.value.copy(credits = balance)
            } catch (_: Throwable) {}
        }
        viewModelScope.launch {
            try {
                val preset = presetRepository.getPreset(slug)
                _state.value = _state.value.copy(
                    presetName = preset.name,
                    uiState = UiState.Content(preset),
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(
                    uiState = UiState.Error(e.message ?: "Не удалось загрузить пресет"),
                )
            }
        }
    }
}
