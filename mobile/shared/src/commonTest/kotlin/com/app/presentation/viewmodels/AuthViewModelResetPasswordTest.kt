package com.app.presentation.viewmodels

import com.app.data.network.ApiException
import com.app.presentation.components.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * «Ссылка для сброса отправлена» показывается только после ответа сервера: раньше экран считал письмо
 * отправленным уже в состоянии Loading и молчал, если запрос не прошёл.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelResetPasswordTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var viewModel: AuthViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepo = FakeAuthRepository()
        viewModel = AuthViewModel(authRepo, FakeTokenStorage())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `not marked as sent while the request is still running`() = runTest {
        viewModel.onEvent(AuthEvent.ResetPassword("user@example.com"))

        // корутина ещё не выполнялась: запроса к серверу не было
        assertFalse(viewModel.resetSent.value)
        advanceUntilIdle()
        assertEquals(1, authRepo.requestPasswordResetCalls)
    }

    @Test
    fun `marked as sent only after the server accepted the request, spinner stops`() = runTest {
        viewModel.onEvent(AuthEvent.ResetPassword("user@example.com"))
        advanceUntilIdle()

        assertTrue(viewModel.resetSent.value)
        assertIs<UiState.Idle>(viewModel.state.value)
    }

    @Test
    fun `a failed request is not reported as sent and shows the error`() = runTest {
        authRepo.requestPasswordResetException = ApiException("Too many requests", code = "SEC_5004", httpStatus = 429)

        viewModel.onEvent(AuthEvent.ResetPassword("user@example.com"))
        advanceUntilIdle()

        assertFalse(viewModel.resetSent.value)
        val error = assertIs<UiState.Error>(viewModel.state.value)
        assertEquals("Слишком много запросов. Подождите немного и попробуйте снова.", error.message)
    }

    @Test
    fun `changing the email hides the confirmation`() = runTest {
        viewModel.onEvent(AuthEvent.ResetPassword("user@example.com"))
        advanceUntilIdle()
        assertTrue(viewModel.resetSent.value)

        viewModel.clearResetSent()

        assertFalse(viewModel.resetSent.value)
    }
}
