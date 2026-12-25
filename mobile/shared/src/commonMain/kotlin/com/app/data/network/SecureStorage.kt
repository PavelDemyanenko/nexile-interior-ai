package com.app.data.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface SecureStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun clear()
}

open class TokenStorage(private val secureStorage: SecureStorage) {

    private val _accessToken = MutableStateFlow(secureStorage.getString(KEY_ACCESS_TOKEN))
    val accessToken: StateFlow<String?> = _accessToken

    private val _refreshToken = MutableStateFlow(secureStorage.getString(KEY_REFRESH_TOKEN))
    val refreshToken: StateFlow<String?> = _refreshToken

    private val _userId = MutableStateFlow(secureStorage.getString(KEY_USER_ID))
    val userId: StateFlow<String?> = _userId

    private val _roles = MutableStateFlow(decodeRoles(secureStorage.getString(KEY_ROLES)))
    val roles: StateFlow<Set<String>> = _roles

    val isAuthorized: Boolean get() = _accessToken.value != null

    /**
     * A guest session gets a real access token (isAuthorized == true), but the account is
     * anonymous and temporary - anything gated on "is this a real registered user" (premium
     * features, 4K, trusting the profile email) must check this, not just isAuthorized.
     */
    val isGuest: Boolean get() = _roles.value.contains("GUEST")

    fun saveAuth(
        accessToken: String,
        refreshToken: String,
        userId: String? = null,
        roles: List<String> = emptyList(),
    ) {
        _accessToken.value = accessToken
        secureStorage.putString(KEY_ACCESS_TOKEN, accessToken)
        _refreshToken.value = refreshToken
        secureStorage.putString(KEY_REFRESH_TOKEN, refreshToken)
        if (userId != null) {
            _userId.value = userId
            secureStorage.putString(KEY_USER_ID, userId)
        }
        _roles.value = roles.toSet()
        secureStorage.putString(KEY_ROLES, roles.joinToString(","))
    }

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Эмитит, когда сервер окончательно отказал в обновлении сессии (refresh-токен отозван/истёк) - UI должен показать вход. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired

    /** Стирает локальную сессию и сообщает UI, что нужно войти заново. */
    fun expireSession() {
        clear()
        _sessionExpired.tryEmit(Unit)
    }

    /**
     * Stable id of this app installation (sent as `X-Device-Id`): lets the backend allow the free
     * generation once per device. It survives logout - clearing it with the session would hand every
     * new account on the same phone a fresh identity. Reinstalling the app creates a new one.
     */
    val installId: String
        get() = secureStorage.getString(KEY_INSTALL_ID) ?: newInstallId().also { secureStorage.putString(KEY_INSTALL_ID, it) }

    fun clear() {
        val keepInstallId = secureStorage.getString(KEY_INSTALL_ID)
        _accessToken.value = null
        _refreshToken.value = null
        _userId.value = null
        _roles.value = emptySet()
        secureStorage.clear()
        if (keepInstallId != null) secureStorage.putString(KEY_INSTALL_ID, keepInstallId)
    }

    private fun newInstallId(): String {
        val alphabet = "0123456789abcdef"
        return buildString { repeat(32) { append(alphabet[kotlin.random.Random.nextInt(alphabet.length)]) } }
    }

    private fun decodeRoles(raw: String?): Set<String> =
        raw?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    companion object {
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_ROLES = "roles"
    }
}
