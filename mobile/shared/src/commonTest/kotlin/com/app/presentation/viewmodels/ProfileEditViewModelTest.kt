package com.app.presentation.viewmodels

import com.app.data.models.UpdateProfileRequest
import com.app.data.models.UserProfileResponse
import com.app.presentation.components.UiState
import com.app.presentation.push.PushNotificationService
import com.app.presentation.push.PushPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakePushNotificationService : PushNotificationService {
    override val platform: String = "ANDROID"
    var permissionGranted: Boolean = true
    var token: String? = "fake-token"
    var getTokenException: Throwable? = null
    override fun initialize() {}
    override suspend fun getToken(): String? {
        getTokenException?.let { throw it }
        return token
    }
    override suspend fun requestPermission(): Boolean = permissionGranted
    override val incomingPush: MutableSharedFlow<PushPayload> = MutableSharedFlow(extraBufferCapacity = 1)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEditViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var pushService: FakePushNotificationService
    private lateinit var viewModel: ProfileEditViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepo = FakeAuthRepository()
        authRepo.profile = UserProfileResponse(
            userId = "user-1", email = "user@example.com", username = "user1",
            firstName = "Иван", lastName = "Иванов", phoneNumber = "+70000000000",
        )
        pushService = FakePushNotificationService()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `load populates the form from the current profile`() = runTest {
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertEquals("user1", content.data.username)
        assertEquals("Иван", content.data.firstName)
        assertEquals("user@example.com", content.data.email)
    }

    @Test
    fun `save sends the edited fields and clears the saving flag`() = runTest {
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()
        viewModel.updateForm { it.copy(firstName = "Пётр") }

        var savedCallbackFired = false
        viewModel.save { savedCallbackFired = true }
        advanceUntilIdle()

        assertEquals(UpdateProfileRequest(
            username = "user1", firstName = "Пётр", lastName = "Иванов", phoneNumber = "+70000000000",
        ), authRepo.lastUpdateProfileRequest)
        assertTrue(savedCallbackFired)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.isSaving)
        assertNull(content.data.saveError)
    }

    @Test
    fun `save surfaces an error instead of silently failing`() = runTest {
        authRepo.updateProfileException = RuntimeException("Network error")
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        var savedCallbackFired = false
        viewModel.save { savedCallbackFired = true }
        advanceUntilIdle()

        assertFalse(savedCallbackFired)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.isSaving)
        assertEquals(true, content.data.saveError?.isNotBlank())
    }

    @Test
    fun `toggling notifications persists immediately, independent of the save button`() = runTest {
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setEmailNotificationsEnabled(false)
        advanceUntilIdle()

        assertEquals(UpdateProfileRequest(emailNotificationsEnabled = false), authRepo.lastUpdateProfileRequest)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.emailNotificationsEnabled)
        assertNull(content.data.saveError)
    }

    @Test
    fun `failed toggle reverts the optimistic update and surfaces an error`() = runTest {
        authRepo.updateProfileException = RuntimeException("Network error")
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setEmailNotificationsEnabled(false)
        advanceUntilIdle()

        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertTrue(content.data.emailNotificationsEnabled)
        assertEquals(true, content.data.saveError?.isNotBlank())
    }

    @Test
    fun `toggling marketing emails persists immediately, independent of the save button`() = runTest {
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setMarketingEmailsEnabled(true)
        advanceUntilIdle()

        assertEquals(UpdateProfileRequest(marketingEmailsEnabled = true), authRepo.lastUpdateProfileRequest)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertTrue(content.data.marketingEmailsEnabled)
        assertNull(content.data.saveError)
    }

    @Test
    fun `failed marketing toggle reverts the optimistic update and surfaces an error`() = runTest {
        authRepo.updateProfileException = RuntimeException("Network error")
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setMarketingEmailsEnabled(true)
        advanceUntilIdle()

        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.marketingEmailsEnabled)
        assertEquals(true, content.data.saveError?.isNotBlank())
    }

    @Test
    fun `enabling push requests permission, registers the device and persists the flag`() = runTest {
        pushService.permissionGranted = true
        pushService.token = "device-token-1"
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setPushNotificationsEnabled(true)
        advanceUntilIdle()

        assertEquals("device-token-1", authRepo.registeredToken)
        assertEquals(UpdateProfileRequest(pushNotificationsEnabled = true), authRepo.lastUpdateProfileRequest)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertTrue(content.data.pushNotificationsEnabled)
        assertNull(content.data.saveError)
    }

    @Test
    fun `enabling push does not persist when the OS denies permission`() = runTest {
        authRepo.profile = authRepo.profile.copy(pushNotificationsEnabled = false)
        pushService.permissionGranted = false
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setPushNotificationsEnabled(true)
        advanceUntilIdle()

        assertNull(authRepo.lastUpdateProfileRequest)
        assertNull(authRepo.registeredToken)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.pushNotificationsEnabled)
        assertEquals(true, content.data.saveError?.isNotBlank())
    }

    @Test
    fun `enabling push still persists the preference when device registration fails`() = runTest {
        pushService.permissionGranted = true
        pushService.getTokenException = RuntimeException("Token error")
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setPushNotificationsEnabled(true)
        advanceUntilIdle()

        assertNull(authRepo.registeredToken)
        assertEquals(UpdateProfileRequest(pushNotificationsEnabled = true), authRepo.lastUpdateProfileRequest)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertTrue(content.data.pushNotificationsEnabled)
        assertNull(content.data.saveError)
    }

    @Test
    fun `disabling push persists immediately without touching OS permission`() = runTest {
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setPushNotificationsEnabled(false)
        advanceUntilIdle()

        assertNull(authRepo.registeredToken)
        assertEquals(UpdateProfileRequest(pushNotificationsEnabled = false), authRepo.lastUpdateProfileRequest)
        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.pushNotificationsEnabled)
        assertNull(content.data.saveError)
    }

    @Test
    fun `failed push toggle persist reverts the optimistic update and surfaces an error`() = runTest {
        authRepo.updateProfileException = RuntimeException("Network error")
        viewModel = ProfileEditViewModel(authRepo, pushService, FakeBillingRepo())
        advanceUntilIdle()

        viewModel.setPushNotificationsEnabled(true)
        advanceUntilIdle()

        val content = assertIs<UiState.Content<ProfileEditFormState>>(viewModel.state.value)
        assertFalse(content.data.pushNotificationsEnabled)
        assertEquals(true, content.data.saveError?.isNotBlank())
    }
}
