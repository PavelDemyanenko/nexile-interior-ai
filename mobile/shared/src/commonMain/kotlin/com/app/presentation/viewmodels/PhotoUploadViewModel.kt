package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.GenerationMode
import com.app.data.models.GenerationPricing
import com.app.data.models.ManualGenerationRequest
import com.app.data.models.Resolution
import com.app.data.models.computeGenerationCost
import com.app.data.models.limitCompiledPrompt
import com.app.data.network.ApiService
import com.app.data.network.isNetworkError
import com.app.data.network.uiMessage
import com.app.domain.models.GenerationParams
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.domain.repository.PresetRepository
import com.app.presentation.components.DropZoneState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RefineSettingsData(
    val keepFlooring: Boolean = true,
    val keepWallColor: Boolean = false,
    val selectedColorIndex: Int = 0,
    val vegetationDensity: Float = 40f,
    val lightingIntensity: Float = 85f,
    val customPrompt: String = "",
)

data class PhotoUploadState(
    val dropZone: DropZoneState = DropZoneState.Empty,
    val resolution: Resolution = Resolution.RES_2K,
    val mode: GenerationMode = GenerationMode.FAST,
    val canGenerate: Boolean = false,
    val isGenerating: Boolean = false,
    val isUploading: Boolean = false,
    val uploadProgress: Float = 0f,
    val errorMessage: String? = null,
    val credits: Int = 0,
    val customPrompt: String? = null,
    val refineSettings: RefineSettingsData? = null,
    val maxResolution: String? = null,
    val showUpgradePaywall: Boolean = false,
    val showCreditsPaywall: Boolean = false,
    val isPresetPremium: Boolean = false,
    val showGuestSoftWall: Boolean = false,
    val freeManualGenerationAvailable: Boolean = false,
    val useFreeManualGeneration: Boolean = false,
    val usePaidManualGeneration: Boolean = false,
    val showFreeResolutionUnavailable: Boolean = false,
    val pricing: GenerationPricing = GenerationPricing(),
)

class PhotoUploadViewModel(
    private val designRepository: DesignRepository,
    private val apiService: ApiService,
    private val billingRepository: BillingRepository,
    private val presetRepository: PresetRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(PhotoUploadState())
    val state = _state.asStateFlow()

    private var presetSlug: String? = null
    private var uploadedImagePath: String? = null
    private var pendingBytes: ByteArray? = null
    private var pendingContentType: String? = null

    fun setPresetSlug(slug: String?) {
        presetSlug = slug
        _state.value = _state.value.copy(isPresetPremium = false)
        if (slug == null) return
        viewModelScope.launch {
            try {
                val premium = presetRepository.getPreset(slug).premium
                _state.value = _state.value.copy(isPresetPremium = premium)
            } catch (_: Throwable) {
                // best-effort — цена всё равно будет верной на бэкенде
            }
        }
    }

    fun setCustomPrompt(prompt: String?) {
        _state.value = _state.value.copy(customPrompt = limitCompiledPrompt(prompt))
    }

    fun setRefineSettings(settings: RefineSettingsData) {
        _state.value = _state.value.copy(refineSettings = settings)
    }

    fun clearCustomPrompt() {
        _state.value = _state.value.copy(customPrompt = null, refineSettings = null)
    }

    fun resetImage() {
        uploadedImagePath = null
        pendingBytes = null
        pendingContentType = null
        _state.value = _state.value.copy(
            dropZone = DropZoneState.Empty,
            canGenerate = false,
            errorMessage = null,
        )
    }

    /**
     * Вызывается сразу после того, как сервер ПРИНЯЛ генерацию (любого вида). Этот ViewModel живёт в back stack,
     * и без сброса кнопка «назад» с экрана ожидания возвращала на форму в том же состоянии: фото, режим и
     * «бесплатно» оставались выбранными, а кнопка «Сгенерировать» - активной. Повторное нажатие отправляло вторую
     * генерацию: бесплатная получала отказ `PROC_3010`, платные пути списывали кредиты второй раз.
     * Поэтому форма возвращается в исходное состояние (разрешение и уже выбранный стиль остаются).
     */
    private fun resetAfterSubmit() {
        uploadedImagePath = null
        pendingBytes = null
        pendingContentType = null
        _state.value = _state.value.copy(
            dropZone = DropZoneState.Empty,
            canGenerate = false,
            isGenerating = false,
            isUploading = false,
            uploadProgress = 0f,
            errorMessage = null,
            customPrompt = null,
            refineSettings = null,
            useFreeManualGeneration = false,
            usePaidManualGeneration = false,
        )
        // права на бесплатную генерацию и баланс после отправки изменились - перечитываем
        loadFreeManualGenerationEligibility()
        loadCredits()
    }

    fun loadCredits() {
        billingRepository.balance.value?.let { cached ->
            _state.value = _state.value.copy(credits = cached)
        }
        viewModelScope.launch {
            try {
                val balance = billingRepository.getCreditBalance().balance
                _state.value = _state.value.copy(credits = balance)
            } catch (e: Throwable) {
                // ignore — balance is best-effort
            }
        }
    }

    fun setImage(path: String, bytes: ByteArray? = null, contentType: String? = null) {
        uploadedImagePath = null
        pendingBytes = bytes
        pendingContentType = contentType
        _state.value = _state.value.copy(
            dropZone = DropZoneState.Loaded(path, contentType),
            canGenerate = bytes != null,
            errorMessage = null,
        )
    }

    fun setAnalyzing() { _state.value = _state.value.copy(dropZone = DropZoneState.Analyzing) }

    fun setAnalyzed(roomType: String, imagePath: String) {
        _state.value = _state.value.copy(dropZone = DropZoneState.Analyzed(roomType, imagePath))
    }

    fun setError(message: String) {
        _state.value = _state.value.copy(dropZone = DropZoneState.Error(message))
    }

    fun loadLimits() {
        viewModelScope.launch {
            try {
                val usage = billingRepository.getUsageStats()
                _state.value = _state.value.copy(maxResolution = usage.maxResolution)
            } catch (_: Throwable) {
                // best-effort — резервный барьер на бэкенде всё равно сработает
            }
        }
    }

    /** Подтягивает реальные константы стоимости с бэкенда — до загрузки/при сбое остаётся дефолт [GenerationPricing]. */
    fun loadPricing() {
        viewModelScope.launch {
            try {
                val pricing = GenerationPricing.from(apiService.getPricing())
                _state.value = _state.value.copy(pricing = pricing)
            } catch (_: Throwable) {
                // best-effort — превью цены останется на дефолтных константах
            }
        }
    }

    fun setResolution(res: Resolution) {
        if (res == Resolution.RES_4K && authRepository.isGuest) {
            _state.value = _state.value.copy(showGuestSoftWall = true)
            return
        }
        val maxResolution = _state.value.maxResolution
        if (res == Resolution.RES_4K && maxResolution != null && maxResolution != Resolution.RES_4K.code) {
            _state.value = _state.value.copy(showUpgradePaywall = true)
            return
        }
        _state.value = _state.value.copy(resolution = res)
    }

    fun dismissPaywall() {
        _state.value = _state.value.copy(showUpgradePaywall = false)
    }

    fun dismissCreditsPaywall() {
        _state.value = _state.value.copy(showCreditsPaywall = false)
    }

    fun dismissGuestSoftWall() {
        _state.value = _state.value.copy(showGuestSoftWall = false)
    }

    fun onLockedResolutionTapped() {
        _state.value = _state.value.copy(showFreeResolutionUnavailable = true)
    }

    fun dismissFreeResolutionUnavailable() {
        _state.value = _state.value.copy(showFreeResolutionUnavailable = false)
    }

    // Бесплатная и платная ручные генерации — по сути ещё два варианта в той же
    // радио-группе, что и Быстро, просто реализованы отдельными флагами — выбор
    // обычного режима должен снимать выбор с обоих, как в обычной радио-группе.
    fun setMode(mode: GenerationMode) {
        _state.value = _state.value.copy(mode = mode, useFreeManualGeneration = false, usePaidManualGeneration = false)
    }

    /** Best-effort — карточка бесплатной генерации просто не показывается при ошибке/недоступности. */
    fun loadFreeManualGenerationEligibility() {
        viewModelScope.launch {
            try {
                val eligibility = apiService.getFreeManualGenerationEligibility()
                _state.value = _state.value.copy(freeManualGenerationAvailable = eligibility.available)
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * У гостя нет строки в app_user на бэкенде — использовать бесплатную ручную
     * генерацию нельзя в принципе, не только "нежелательно", как для 4K/премиум-пресета.
     * Показываем тот же soft-wall, но, в отличие от [generate], не даём продолжить
     * гостем: переключатель просто не включаем.
     */
    fun toggleFreeManualGeneration(use: Boolean) {
        if (use && authRepository.isGuest) {
            _state.value = _state.value.copy(showGuestSoftWall = true)
            return
        }
        // Бесплатная генерация всегда 1K — если до включения был выбран 2K/4K,
        // тот чип иначе остаётся "выбранным" одновременно с замочком на нём,
        // а 1K выглядит невыбранным, хотя кликабелен — сломанный вид радио-группы.
        _state.value = if (use) {
            _state.value.copy(useFreeManualGeneration = true, usePaidManualGeneration = false, resolution = Resolution.RES_1K)
        } else {
            _state.value.copy(useFreeManualGeneration = false)
        }
    }

    /**
     * Платная ручная генерация — RELAX's замена, пока нельзя подключить Google Cloud Billing.
     * В отличие от бесплатной, не ограничена одним разом на аккаунт и не блокирует 2K/4K — цена
     * считается обычным [computeGenerationCost] по той же формуле, что была у RELAX.
     */
    fun togglePaidManualGeneration(use: Boolean) {
        if (use && authRepository.isGuest) {
            _state.value = _state.value.copy(showGuestSoftWall = true)
            return
        }
        _state.value = _state.value.copy(
            usePaidManualGeneration = use,
            useFreeManualGeneration = if (use) false else _state.value.useFreeManualGeneration,
        )
    }

    fun generate(onSuccess: (taskId: String) -> Unit, onError: (message: String, isNetwork: Boolean) -> Unit) {
        val current = _state.value
        if (!current.canGenerate || current.isGenerating || current.isUploading) return
        val loaded = current.dropZone as? DropZoneState.Loaded ?: return

        // Гость - только «витрина»: у него нет кредитов, нет строки в app_user и нет бесплатной
        // генерации, а сервер отвечает ему 403 на загрузку и генерацию. Вместо ошибки после
        // загрузки фото сразу предлагаем зарегистрироваться (первая ручная генерация бесплатна).
        if (authRepository.isGuest) {
            _state.value = current.copy(showGuestSoftWall = true)
            return
        }

        if (current.useFreeManualGeneration) {
            _state.value = current.copy(isGenerating = true, errorMessage = null)
            viewModelScope.launch {
                try {
                    val imagePath = resolveImagePath(loaded)
                    val response = apiService.generateFreeManual(
                        ManualGenerationRequest(
                            imagePath = imagePath,
                            presetSlug = presetSlug,
                            customPrompt = current.customPrompt,
                        )
                    )
                    resetAfterSubmit()
                    onSuccess(response.taskId)
                } catch (e: Throwable) {
                    _state.value = _state.value.copy(
                        isGenerating = false, isUploading = false, errorMessage = e.uiMessage(),
                    )
                    onError(e.uiMessage(), e.isNetworkError())
                }
            }
            return
        }

        // Бесплатный путь выше пропускает этот гард целиком — computeGenerationCost
        // никогда не возвращает 0, так что для useFreeManualGeneration он бы сработал
        // ошибочно, показав paywall для генерации, которая ничего не стоит.
        // Платная ручная генерация считается по RELAX-формуле — так же, как обычный RELAX
        // считался бы, если бы остался в UI.
        val effectiveMode = if (current.usePaidManualGeneration) GenerationMode.RELAX else current.mode
        val cost = computeGenerationCost(current.resolution, effectiveMode, current.isPresetPremium, current.pricing)
        if (current.credits < cost) {
            _state.value = current.copy(showCreditsPaywall = true)
            return
        }

        if (current.usePaidManualGeneration) {
            _state.value = current.copy(isGenerating = true, errorMessage = null)
            viewModelScope.launch {
                try {
                    val imagePath = resolveImagePath(loaded)
                    val response = apiService.generateManual(
                        ManualGenerationRequest(
                            imagePath = imagePath,
                            presetSlug = presetSlug,
                            customPrompt = current.customPrompt,
                            resolution = current.resolution,
                        )
                    )
                    resetAfterSubmit()
                    onSuccess(response.taskId)
                } catch (e: Throwable) {
                    _state.value = _state.value.copy(
                        isGenerating = false, isUploading = false, errorMessage = e.uiMessage(),
                    )
                    onError(e.uiMessage(), e.isNetworkError())
                }
            }
            return
        }

        _state.value = current.copy(isGenerating = true, errorMessage = null)
        viewModelScope.launch {
            try {
                val imagePath = resolveImagePath(loaded)
                val result = designRepository.generate(
                    imagePath = imagePath,
                    presetSlug = presetSlug,
                    customPrompt = current.customPrompt,
                    resolution = current.resolution,
                    mode = current.mode,
                )
                resetAfterSubmit()
                onSuccess(result.taskId)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(isGenerating = false, isUploading = false, errorMessage = e.uiMessage())
                onError(e.uiMessage(), e.isNetworkError())
            }
        }
    }

    private suspend fun resolveImagePath(loaded: DropZoneState.Loaded): String {
        val bytes = pendingBytes
        return when {
            uploadedImagePath != null -> uploadedImagePath!!
            bytes != null -> {
                _state.value = _state.value.copy(isUploading = true)
                val ct = pendingContentType ?: "image/jpeg"
                val fileName = "upload.${ct.substringAfter('/')}"
                val resp = apiService.uploadFile(bytes, ct, fileName)
                _state.value = _state.value.copy(isUploading = false)
                uploadedImagePath = resp.imagePath
                resp.imagePath
            }
            else -> loaded.imagePath
        }
    }

    fun buildParams(): GenerationParams? {
        val current = _state.value
        val imagePath = uploadedImagePath ?: (current.dropZone as? DropZoneState.Loaded)?.imagePath
            ?: return null
        return GenerationParams(
            imagePath = imagePath,
            presetSlug = presetSlug,
            customPrompt = _state.value.customPrompt,
            resolution = current.resolution,
            mode = current.mode,
        )
    }
}
