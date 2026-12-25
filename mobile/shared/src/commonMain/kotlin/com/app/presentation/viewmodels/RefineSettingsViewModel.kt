package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.domain.repository.PresetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PresetColorItem(
    val hex: String,
    val name: String,
)

data class RefineSettingsState(
    val colors: List<PresetColorItem> = emptyList(),
    val isLoading: Boolean = false,
)

class RefineSettingsViewModel(
    private val presetRepository: PresetRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(RefineSettingsState())
    val state = _state.asStateFlow()

    fun loadPreset(slug: String?) {
        if (slug.isNullOrBlank()) return
        _state.value = _state.value.copy(isLoading = true)
        viewModelScope.launch {
            try {
                val preset = presetRepository.getPreset(slug)
                val colors = preset.colorPalette.mapNotNull { parseColor(it) }
                _state.value = RefineSettingsState(colors = colors, isLoading = false)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(isLoading = false)
            }
        }
    }

    private fun parseColor(raw: String): PresetColorItem? {
        val parts = raw.split("—", limit = 2)
        val hex = parts.getOrNull(0)?.trim()?.takeIf { it.startsWith("#") } ?: return null
        val name = parts.getOrNull(1)?.trim() ?: hex
        return PresetColorItem(hex = hex, name = name)
    }
}
