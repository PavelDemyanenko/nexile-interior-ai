package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.UpdateProfileRequest
import com.app.data.network.uiMessage
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.presentation.components.UiState
import com.app.presentation.push.PushNotificationService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileEditFormState(
    val username: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val emailNotificationsEnabled: Boolean = true,
    val marketingEmailsEnabled: Boolean = false,
    val pushNotificationsEnabled: Boolean = true,
    val isSaving: Boolean = false,
    val saveError: String? = null,
)

/**
 * ViewModel редактирования профиля. API (`updateProfile`) уже существовало в
 * [AuthRepository], но не было экрана, который бы его вызывал.
 */
class ProfileEditViewModel(
    private val authRepository: AuthRepository,
    private val pushNotificationService: PushNotificationService,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    val credits = billingRepository.balance
    private val _state = MutableStateFlow<UiState<ProfileEditFormState>>(UiState.Loading)
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                val profile = authRepository.getProfile()
                _state.value = UiState.Content(
                    ProfileEditFormState(
                        username = profile.username,
                        firstName = profile.firstName ?: "",
                        lastName = profile.lastName ?: "",
                        phoneNumber = profile.phoneNumber ?: "",
                        email = profile.email,
                        emailNotificationsEnabled = profile.emailNotificationsEnabled ?: true,
                        marketingEmailsEnabled = profile.marketingEmailsEnabled ?: false,
                        pushNotificationsEnabled = profile.pushNotificationsEnabled ?: true,
                    )
                )
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }

    fun updateForm(update: (ProfileEditFormState) -> ProfileEditFormState) {
        val current = _state.value
        if (current is UiState.Content) {
            _state.value = current.copy(data = update(current.data))
        }
    }

    /**
     * Persists the toggle immediately, independent of the "Сохранить" button (which only covers
     * the text fields below) - a preference switch should save on flip, not wait to be batched
     * with an unrelated form submit. Optimistically updates the UI, reverting with [saveError] set
     * if the request fails.
     */
    fun setEmailNotificationsEnabled(enabled: Boolean) {
        val current = (_state.value as? UiState.Content)?.data ?: return
        _state.value = UiState.Content(current.copy(emailNotificationsEnabled = enabled, saveError = null))
        viewModelScope.launch {
            try {
                authRepository.updateProfile(UpdateProfileRequest(emailNotificationsEnabled = enabled))
            } catch (e: Throwable) {
                val latest = (_state.value as? UiState.Content)?.data ?: return@launch
                _state.value = UiState.Content(
                    latest.copy(emailNotificationsEnabled = !enabled, saveError = e.uiMessage())
                )
            }
        }
    }

    /** Same instant-persist behavior as [setEmailNotificationsEnabled], for "Новости и акции". */
    fun setMarketingEmailsEnabled(enabled: Boolean) {
        val current = (_state.value as? UiState.Content)?.data ?: return
        _state.value = UiState.Content(current.copy(marketingEmailsEnabled = enabled, saveError = null))
        viewModelScope.launch {
            try {
                authRepository.updateProfile(UpdateProfileRequest(marketingEmailsEnabled = enabled))
            } catch (e: Throwable) {
                val latest = (_state.value as? UiState.Content)?.data ?: return@launch
                _state.value = UiState.Content(
                    latest.copy(marketingEmailsEnabled = !enabled, saveError = e.uiMessage())
                )
            }
        }
    }

    /**
     * Like [setEmailNotificationsEnabled]/[setMarketingEmailsEnabled], but with an extra OS-level
     * gate underneath the app-level one: turning push ON asks for the system notification
     * permission first (this is the moment the requirements chose - flipping this toggle, not an
     * upfront app-launch prompt), registers the device token, and only then persists the
     * preference server-side. A permission denial surfaces guidance instead of silently flipping
     * the switch back off with no explanation. Turning push OFF never touches OS permission - it
     * only gates future server-side sends.
     */
    fun setPushNotificationsEnabled(enabled: Boolean) {
        val current = (_state.value as? UiState.Content)?.data ?: return
        if (!enabled) {
            persistPushToggle(false)
            return
        }
        viewModelScope.launch {
            val granted = try {
                pushNotificationService.requestPermission()
            } catch (e: Throwable) {
                false
            }
            if (!granted) {
                val latest = (_state.value as? UiState.Content)?.data ?: return@launch
                _state.value = UiState.Content(
                    latest.copy(saveError = "Уведомления отключены в настройках системы — включите их для этого приложения")
                )
                return@launch
            }
            try {
                pushNotificationService.getToken()?.let {
                    authRepository.registerDevice(it, pushNotificationService.platform)
                }
            } catch (e: Throwable) {
                // Registration failing shouldn't block the preference itself from being saved -
                // the token will be retried on the next app start / token refresh.
            }
            persistPushToggle(true)
        }
    }

    private fun persistPushToggle(enabled: Boolean) {
        val current = (_state.value as? UiState.Content)?.data ?: return
        _state.value = UiState.Content(current.copy(pushNotificationsEnabled = enabled, saveError = null))
        viewModelScope.launch {
            try {
                authRepository.updateProfile(UpdateProfileRequest(pushNotificationsEnabled = enabled))
            } catch (e: Throwable) {
                val latest = (_state.value as? UiState.Content)?.data ?: return@launch
                _state.value = UiState.Content(
                    latest.copy(pushNotificationsEnabled = !enabled, saveError = e.uiMessage())
                )
            }
        }
    }

    fun save(onSaved: () -> Unit) {
        val current = (_state.value as? UiState.Content)?.data ?: return
        if (current.isSaving) return
        viewModelScope.launch {
            _state.value = UiState.Content(current.copy(isSaving = true, saveError = null))
            try {
                authRepository.updateProfile(
                    UpdateProfileRequest(
                        username = current.username.trim().takeIf { it.isNotBlank() },
                        firstName = current.firstName.trim().takeIf { it.isNotBlank() },
                        lastName = current.lastName.trim().takeIf { it.isNotBlank() },
                        phoneNumber = current.phoneNumber.trim().takeIf { it.isNotBlank() },
                    )
                )
                _state.value = UiState.Content(current.copy(isSaving = false))
                onSaved()
            } catch (e: Throwable) {
                _state.value = UiState.Content(current.copy(isSaving = false, saveError = e.uiMessage()))
            }
        }
    }
}
