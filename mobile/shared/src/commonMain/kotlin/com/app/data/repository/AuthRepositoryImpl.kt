package com.app.data.repository

import com.app.data.models.LoginRequest
import com.app.data.models.RegisterRequest
import com.app.data.models.UpdateProfileRequest
import com.app.data.network.ApiService
import com.app.data.network.TokenStorage
import com.app.domain.repository.AuthRepository
import com.app.presentation.push.PushNotificationService

/**
 * Реализация [AuthRepository] поверх [ApiService].
 * Сохраняет токены в [TokenStorage] после успешной аутентификации.
 */
class AuthRepositoryImpl(
    private val api: ApiService,
    private val tokenStorage: TokenStorage,
    private val pushNotificationService: PushNotificationService,
) : AuthRepository {

    override val isAuthorized: Boolean get() = tokenStorage.isAuthorized
    override val isGuest: Boolean get() = tokenStorage.isGuest

    override suspend fun register(req: RegisterRequest) = saveAuth(api.register(req))
    override suspend fun login(req: LoginRequest) = saveAuth(api.login(req))
    override suspend fun guest() = saveAuth(api.guest())

    override suspend fun logout() {
        unregisterCurrentDevice()
        tokenStorage.refreshToken.value?.let { runCatching { api.logout(it) } }
        tokenStorage.clear()
    }

    /**
     * Сначала сервер: он отзывает все сессии и снимает все push-устройства. Если запрос не прошёл,
     * бросаем ошибку и локальную сессию НЕ стираем - иначе пользователь считал бы, что вышел
     * везде, хотя остальные устройства остались активны, и не мог бы повторить.
     */
    override suspend fun logoutAll() {
        api.logoutAll()
        tokenStorage.clear()
    }

    /**
     * Та же логика, что у [logoutAll]: сначала сервер (запрос удаления + отзыв всех сессий),
     * локальную сессию стираем только при успехе.
     */
    override suspend fun deleteAccount() {
        api.deleteAccount()
        tokenStorage.clear()
    }

    /**
     * A device that logged out shouldn't keep receiving push meant for whoever logs in next on
     * it. Best-effort: a failure here must never block logout itself.
     */
    private suspend fun unregisterCurrentDevice() {
        runCatching { pushNotificationService.getToken()?.let { api.unregisterDevice(it) } }
    }

    override suspend fun requestPasswordReset(email: String) =
        api.requestPasswordReset(com.app.data.models.PasswordResetRequest(email))

    override suspend fun confirmPasswordReset(token: String, newPassword: String) =
        api.confirmPasswordReset(com.app.data.models.PasswordResetConfirmRequest(token, newPassword))

    override suspend fun getProfile() = api.getMyProfile()
    override suspend fun updateProfile(req: UpdateProfileRequest) = api.updateMyProfile(req)

    override suspend fun registerDevice(token: String, platform: String) =
        api.registerDevice(token, platform)

    override suspend fun unregisterDevice(token: String) = api.unregisterDevice(token)

    private fun saveAuth(resp: com.app.data.models.AuthResponse): com.app.data.models.AuthResponse {
        tokenStorage.saveAuth(resp.accessToken, resp.refreshToken, resp.userId, resp.roles)
        return resp
    }
}
