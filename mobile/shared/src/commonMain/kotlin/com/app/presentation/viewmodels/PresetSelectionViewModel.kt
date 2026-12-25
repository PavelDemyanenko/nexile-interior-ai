package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.models.Preset
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.PresetRepository
import com.app.presentation.components.ListState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Состояние экрана выбора пресета.
 */
data class PresetSelectionState(
    val presets: ListState<Preset> = ListState.Loading,
    val query: String = "",
    val selectedSlug: String? = null,
    val filter: String = "all",
    val credits: Int = 0,
    val categories: List<String> = emptyList(),
)

/** Русские названия для category_group из БД. */
val CATEGORY_LABELS: Map<String, String> = mapOf(
    "scandinavian" to "Скандинавский",
    "loft" to "Лофт",
    "classic" to "Классика",
    "bohemian" to "Богемный",
    "japanese" to "Японский",
    "eco" to "Эко",
    "provence" to "Прованс",
    "midcentury" to "Мидвек",
    "mediterranean" to "Средиземноморский",
    "art-deco" to "Арт-деко",
    "futurism" to "Футуризм",
    "maximalism" to "Максимализм",
    "neoclassic" to "Неоклассика",
)

/**
 * Экран выбора стиля (Presets): сетка StyleCards + поиск + фильтры.
 */
class PresetSelectionViewModel(
    private val presetRepository: PresetRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(PresetSelectionState())
    val state = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        loadPresets()
        loadCredits()
        loadCategories()
    }

    private fun loadCategories() {
        viewModelScope.launch {
            try {
                _state.value = _state.value.copy(categories = presetRepository.getCategories())
            } catch (_: Throwable) {}
        }
    }

    private fun loadCredits() {
        billingRepository.balance.value?.let { cached ->
            _state.value = _state.value.copy(credits = cached)
        }
        viewModelScope.launch {
            try {
                val balance = billingRepository.getCreditBalance().balance
                _state.value = _state.value.copy(credits = balance)
            } catch (_: Throwable) {}
        }
    }

    fun loadPresets() {
        viewModelScope.launch {
            _state.value = _state.value.copy(presets = ListState.Loading)
            try {
                val presets = presetRepository.getAllPresets()
                _state.value = _state.value.copy(
                    presets = if (presets.isEmpty()) ListState.Empty else ListState.Loaded(presets)
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(presets = ListState.Error(e.uiMessage()))
            }
        }
    }

    fun onQueryChange(q: String) {
        _state.value = _state.value.copy(query = q, filter = "all")
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(400)
            try {
                val presets = if (q.isBlank()) presetRepository.getAllPresets() else presetRepository.searchPresets(q)
                _state.value = _state.value.copy(
                    presets = if (presets.isEmpty()) ListState.Empty else ListState.Loaded(presets)
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                throw kotlinx.coroutines.CancellationException()
            } catch (e: Throwable) {
                _state.value = _state.value.copy(presets = ListState.Error(e.uiMessage()))
            }
        }
    }

    fun onFilterChange(filter: String) {
        _state.value = _state.value.copy(filter = filter, query = "")
        viewModelScope.launch {
            try {
                val presets = when (filter) {
                    "all" -> presetRepository.getAllPresets()
                    "popular" -> presetRepository.getPopularPresets()
                    "premium" -> presetRepository.getAllPresets().filter { it.premium }
                    else -> presetRepository.getPresetsByCategory(filter)
                }
                _state.value = _state.value.copy(
                    presets = if (presets.isEmpty()) ListState.Empty else ListState.Loaded(presets)
                )
            } catch (e: Throwable) {
                _state.value = _state.value.copy(presets = ListState.Error(e.uiMessage()))
            }
        }
    }

    fun selectPreset(slug: String) {
        _state.value = _state.value.copy(selectedSlug = slug)
    }
}