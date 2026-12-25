package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.models.DesignResult
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.presentation.components.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ResultViewModel(
    private val designRepository: DesignRepository,
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<DesignResult>>(UiState.Loading)
    val state = _state.asStateFlow()

    val credits = billingRepository.balance

    private val _sendState = MutableStateFlow<SendState>(SendState.Idle)
    val sendState = _sendState.asStateFlow()

    /**
     * Whether to show the "Список на почту" button. Users with email notifications enabled
     * already get the same content automatically (see NotificationManager on the backend), so the
     * button only needs to be offered to accounts that opted out - or to guests/unauthenticated
     * callers, who have no persisted preference to check and keep today's always-shown behavior.
     * Defaults to `true` (shown) and only flips to `false` once a registered, non-guest profile
     * positively confirms notifications are enabled - any fetch failure fails open.
     */
    private val _showEmailButton = MutableStateFlow(true)
    val showEmailButton = _showEmailButton.asStateFlow()

    fun load(taskId: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            viewModelScope.launch { try { billingRepository.getCreditBalance() } catch (_: Throwable) {} }
            viewModelScope.launch {
                try {
                    _showEmailButton.value = if (authRepository.isAuthorized && !authRepository.isGuest) {
                        when (authRepository.getProfile().emailNotificationsEnabled) {
                            true -> false
                            false -> true
                            null -> true
                        }
                    } else {
                        true
                    }
                } catch (_: Throwable) {
                    _showEmailButton.value = true
                }
            }
            try {
                _state.value = UiState.Content(designRepository.getTask(taskId))
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }

    fun retry(taskId: String) = load(taskId)

    fun sendListToEmail(taskId: String, emailOverride: String? = null) {
        viewModelScope.launch {
            if (_sendState.value is SendState.Sending || _sendState.value is SendState.Sent) return@launch
            _sendState.value = SendState.Sending
            try {
                val email = resolveEmail(emailOverride)
                if (email == null) {
                    _sendState.value = SendState.EmailRequired
                    return@launch
                }
                if (!isValidEmail(email)) {
                    _sendState.value = SendState.Error("Некорректный email: $email")
                    return@launch
                }
                designRepository.sendProductList(taskId, email)
                _sendState.value = SendState.Sent
                viewModelScope.launch {
                    delay(SEND_COOLDOWN_MS)
                    if (_sendState.value is SendState.Sent) {
                        _sendState.value = SendState.Idle
                    }
                }
            } catch (e: Throwable) {
                _sendState.value = SendState.Error(e.uiMessage())
            }
        }
    }

    val isGuest: Boolean get() = authRepository.isGuest

    /**
     * Guests get a real access token, so `isAuthorized` is true for them too - but their
     * profile email is a non-functional placeholder ("guest@designgen.local"), not something
     * the user can actually read. Always ask a guest to type an email explicitly.
     */
    private suspend fun resolveEmail(emailOverride: String?): String? {
        if (!emailOverride.isNullOrBlank()) return emailOverride
        if (!authRepository.isAuthorized || authRepository.isGuest) return null
        val profile = authRepository.getProfile()
        return profile.email.takeIf { it.isNotBlank() }
    }

    fun resetSendState() {
        _sendState.value = SendState.Idle
    }

    sealed interface SendState {
        data object Idle : SendState
        data object Sending : SendState
        data object Sent : SendState
        data object EmailRequired : SendState
        data class Error(val message: String) : SendState
    }

    companion object {
        private const val SEND_COOLDOWN_MS = 4000L
    }
}

private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

internal fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email)