package com.app.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.authProviders
import io.ktor.client.plugins.auth.providers.BearerAuthProvider
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

fun createHttpClient(tokenStorage: TokenStorage, json: Json): HttpClient {
val client = HttpClient {
    configureSslPinning()

    install(ContentNegotiation) {
        json(json, contentType = ContentType.Any)
    }

    install(WebSockets)

    install(HttpTimeout) {
        requestTimeoutMillis = ApiConfig.REQUEST_TIMEOUT_MS
        connectTimeoutMillis = ApiConfig.CONNECT_TIMEOUT_MS
        socketTimeoutMillis = ApiConfig.SOCKET_TIMEOUT_MS
    }

    install(Logging) {
        level = LogLevel.INFO
    }

    val refreshMutex = Mutex()

    install(Auth) {
        bearer {
            loadTokens {
                val access = tokenStorage.accessToken.value
                val refresh = tokenStorage.refreshToken.value
                if (access != null && refresh != null) BearerTokens(access, refresh) else null
            }
            refreshTokens {
                refreshMutex.withLock {
                    val refresh = tokenStorage.refreshToken.value
                        ?: return@withLock null
                    // Сетевая ошибка - сессия остаётся, запрос просто упадёт и его можно повторить.
                    val response = runCatching {
                        client.post("${ApiConfig.baseUrl}${ApiConfig.API_PREFIX}/auth/refresh") {
                            contentType(ContentType.Application.Json)
                            setBody(com.app.data.models.RefreshTokenRequest(refresh))
                        }
                    }.getOrNull() ?: return@withLock null
                    if (!response.status.isSuccess()) {
                        // Сервер отказал окончательно (токен отозван: выход со всех устройств,
                        // сброс пароля, истёк срок) - остаток сессии бесполезен, нужен вход.
                        if (response.status.value in 400..499) tokenStorage.expireSession()
                        return@withLock null
                    }
                    val resp = runCatching { response.body<com.app.data.models.AuthResponse>() }.getOrNull()
                    if (resp == null) {
                        // 2xx, но тело не разобралось как AuthResponse - обновить сессию нечем.
                        // Раньше это молча проваливалось: sessionExpired никогда не срабатывал,
                        // и экраны вечно показывали общую ошибку/«Повторить» вместо перехода на вход.
                        tokenStorage.expireSession()
                        return@withLock null
                    }
                    // roles обязательно сохраняем: без них isGuest после первого обновления токена был бы false.
                    tokenStorage.saveAuth(resp.accessToken, resp.refreshToken, resp.userId, resp.roles)
                    BearerTokens(resp.accessToken, resp.refreshToken)
                }
            }
            // true = attach the Bearer token preemptively, before any 401. Was inverted (returned
            // true only for these four paths) - the opposite of the intent described above and in
            // defaultRequest's comment: business endpoints never got a token on the first try, so
            // every authenticated call forced a 401 -> refresh -> retry round trip, hammering
            // /auth/refresh on every request. Two concurrent calls doing that (e.g. GalleryViewModel
            // firing getCreditBalance()+getHistory() together) could race on the single-use refresh
            // token and trip expireSession(), after which refreshTokens short-circuits locally with
            // no network call - matching the dead "Повторить" that never recovers. Found live
            // 2026-10-04: Gallery got stuck on a retry loop once the access token's 1h TTL passed.
            sendWithoutRequest { request ->
                !(request.url.toString().contains("/auth/login") ||
                    request.url.toString().contains("/auth/register") ||
                    request.url.toString().contains("/auth/guest") ||
                    request.url.toString().contains("/auth/refresh"))
            }
        }
    }

    defaultRequest {
        header(HttpHeaders.ContentType, ContentType.Application.Json)
        header("X-Device-Id", tokenStorage.installId)
        // Authorization уже ставит плагин Auth (bearer { loadTokens {...} }) выше - он же обновляет
        // токен и повторяет запрос при 401. Раньше здесь ЕЩЁ РАЗ вручную ставился Bearer из сырого
        // tokenStorage.accessToken.value - это не только дублировало заголовок, но и обходило
        // sendWithoutRequest: на /auth/login, /auth/register, /auth/guest и /auth/refresh уходил
        // протухший токен, хотя эти пути специально исключены именно для того, чтобы Spring
        // Security не отклонял их 401 ещё до контроллера (permitAll не спасает: ресурс-сервер
        // проверяет Bearer-токен раньше, чем правило доступа, и обрывает запрос на невалидной
        // подписи независимо от того, что путь публичный).
    }
}

    // Плагин Auth кеширует BearerTokens из loadTokens и читает хранилище заново только после 401.
    // При входе поверх гостевой сессии гостевой access-токен ещё валиден, сервер отвечал на него
    // не 401, а 404 (`/users/me` -> USER_1005) - и клиент продолжал слать токен гостя после входа.
    // Поэтому при любой смене access-токена в хранилище сбрасываем кеш провайдера.
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        tokenStorage.accessToken.drop(1).collect {
            client.authProviders.filterIsInstance<BearerAuthProvider>().forEach { it.clearToken() }
        }
    }
    return client
}

val appJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = false
    explicitNulls = false
}
