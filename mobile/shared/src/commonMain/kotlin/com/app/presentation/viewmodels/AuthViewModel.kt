package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.AuthResponse
import com.app.data.models.LoginRequest
import com.app.data.models.RegisterRequest
import com.app.data.network.TokenStorage
import com.app.data.network.uiMessage
import com.app.domain.repository.AuthRepository
import com.app.presentation.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** События экрана аутентификации. */
sealed interface AuthEvent {
    data class Login(val email: String, val password: String) : AuthEvent
    data class SignUp(val email: String, val username: String, val password: String) : AuthEvent
    data object Guest : AuthEvent
    data class ResetPassword(val email: String) : AuthEvent
}

/**
 * ViewModel экрана входа/регистрации/сброса пароля.
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val tokenStorage: TokenStorage,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<AuthResponse>>(UiState.Idle)
    val state = _state.asStateFlow()

    /**
     * `true` только когда сервер реально ответил на запрос сброса пароля. Раньше экран считал письмо отправленным уже
     * в состоянии Loading (запрос ещё шёл) и не показывал ошибку, если он не прошёл.
     */
    private val _resetSent = MutableStateFlow(false)
    val resetSent = _resetSent.asStateFlow()

    /** Скрывает подтверждение «ссылка отправлена», когда пользователь меняет email. */
    fun clearResetSent() {
        _resetSent.value = false
    }

    fun onEvent(event: AuthEvent) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            if (event is AuthEvent.ResetPassword) _resetSent.value = false
            try {
                val result = when (event) {
                    is AuthEvent.Login -> authRepository.login(LoginRequest(event.email, event.password))
                    is AuthEvent.SignUp -> authRepository.register(
                        RegisterRequest(event.email, event.username, event.password)
                    )
                    is AuthEvent.Guest -> authRepository.guest()
                    is AuthEvent.ResetPassword -> {
                        authRepository.requestPasswordReset(event.email)
                        _resetSent.value = true
                        _state.value = UiState.Idle
                        return@launch
                    }
                }
                _state.value = UiState.Content(result)
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }
}

/**
 * Splash-экран: проверка сессии + активной фоновой задачи (RELAX).
 */
class SplashViewModel(
    private val authRepository: AuthRepository,
    private val taskStorage: com.app.data.network.TaskStorage,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<Boolean>>(UiState.Loading)
    val state = _state.asStateFlow()

    fun checkSession() {
        viewModelScope.launch {
            try {
                _state.value = UiState.Loading
                val authorized = authRepository.isAuthorized
                _state.value = UiState.Content(authorized)
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }

    /** Проверяет наличие активной фоновой задачи (RELAX mode). */
    fun hasActiveBackgroundTask(): Boolean = taskStorage.hasActiveTask
    fun getActiveTaskId(): String? = taskStorage.activeTaskId.value
}

/**
 * Onboarding (3 шага, без API).
 */
class OnboardingViewModel : ViewModel() {
    private val _step = MutableStateFlow(0)
    val step = _step.asStateFlow()
    fun next() { _step.value = (_step.value + 1).coerceAtMost(2) }
    fun setStep(s: Int) { _step.value = s.coerceIn(0, 2) }
}