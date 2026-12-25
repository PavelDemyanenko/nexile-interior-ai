package com.app.presentation.viewmodels

import com.app.data.models.AuthResponse
import com.app.data.models.LoginRequest
import com.app.data.models.RegisterRequest
import com.app.data.models.UpdateProfileRequest
import com.app.data.models.UserProfileResponse
import com.app.domain.models.DesignResult
import com.app.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class ResultViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var designRepo: FakeDesignRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var billingRepo: FakeBillingRepo
    private lateinit var viewModel: ResultViewModel

    private fun designResult() = DesignResult(
        taskId = "task-1",
        status = com.app.data.models.TaskStatus.COMPLETED,
        progress = 100,
        presetName = null, style = null, mood = null, roomType = null,
        colorPalette = emptyList(), keyElements = emptyList(),
        description = null, finalImagePath = "final.jpg", originalImagePath = null,
        products = emptyList(), mode = null, error = null, errorCode = null,
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        designRepo = FakeDesignRepository()
        authRepo = FakeAuthRepository()
        billingRepo = FakeBillingRepo()
        viewModel = ResultViewModel(designRepo, authRepo, billingRepo)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `guest never gets their placeholder profile email sent silently`() = runTest {
        authRepo.authorized = true
        authRepo.profile = UserProfileResponse(
            userId = "guest-1", email = "guest@designgen.local", username = "guest",
            roles = setOf("GUEST"),
        )

        viewModel.sendListToEmail("task-1")
        advanceUntilIdle()

        assertIs<ResultViewModel.SendState.EmailRequired>(viewModel.sendState.value)
        assertEquals(0, designRepo.sendProductListCallCount)
    }

    @Test
    fun `authenticated non-guest sends to their own profile email`() = runTest {
        authRepo.authorized = true
        authRepo.profile = UserProfileResponse(
            userId = "user-1", email = "user@example.com", username = "user1",
            roles = setOf("USER"),
        )

        viewModel.sendListToEmail("task-1")
        runCurrent()

        assertIs<ResultViewModel.SendState.Sent>(viewModel.sendState.value)
        assertEquals("user@example.com", designRepo.lastSendProductListEmail)
    }

    @Test
    fun `unauthenticated caller is asked for an email`() = runTest {
        authRepo.authorized = false

        viewModel.sendListToEmail("task-1")
        advanceUntilIdle()

        assertIs<ResultViewModel.SendState.EmailRequired>(viewModel.sendState.value)
    }

    @Test
    fun `malformed email override is rejected before hitting the network`() = runTest {
        viewModel.sendListToEmail("task-1", emailOverride = "not-an-email")
        advanceUntilIdle()

        val state = viewModel.sendState.value
        assertIs<ResultViewModel.SendState.Error>(state)
        assertEquals(0, designRepo.sendProductListCallCount)
    }

    @Test
    fun `network failure surfaces as an Error state instead of being silent`() = runTest {
        designRepo.sendProductListException = RuntimeException("Network error")

        viewModel.sendListToEmail("task-1", emailOverride = "buyer@example.com")
        advanceUntilIdle()

        assertIs<ResultViewModel.SendState.Error>(viewModel.sendState.value)
    }

    @Test
    fun `Sent state auto-resets to Idle after the cooldown`() = runTest {
        viewModel.sendListToEmail("task-1", emailOverride = "buyer@example.com")
        runCurrent()
        assertIs<ResultViewModel.SendState.Sent>(viewModel.sendState.value)

        advanceTimeBy(5000)
        runCurrent()

        assertEquals(ResultViewModel.SendState.Idle, viewModel.sendState.value)
    }

    @Test
    fun `resending while already Sending or Sent is a no-op`() = runTest {
        viewModel.sendListToEmail("task-1", emailOverride = "buyer@example.com")
        viewModel.sendListToEmail("task-1", emailOverride = "buyer@example.com")
        advanceUntilIdle()

        assertEquals(1, designRepo.sendProductListCallCount)
    }

    @Test
    fun `email button is hidden for a registered user with notifications enabled`() = runTest {
        authRepo.authorized = true
        authRepo.profile = UserProfileResponse(
            userId = "user-1", email = "user@example.com", username = "user1",
            emailNotificationsEnabled = true,
        )

        viewModel.load("task-1")
        advanceUntilIdle()

        assertEquals(false, viewModel.showEmailButton.value)
    }

    @Test
    fun `email button is shown for a registered user with notifications disabled`() = runTest {
        authRepo.authorized = true
        authRepo.profile = UserProfileResponse(
            userId = "user-1", email = "user@example.com", username = "user1",
            emailNotificationsEnabled = false,
        )

        viewModel.load("task-1")
        advanceUntilIdle()

        assertEquals(true, viewModel.showEmailButton.value)
    }

    @Test
    fun `email button stays shown for a guest regardless of the placeholder profile`() = runTest {
        authRepo.authorized = true
        authRepo.profile = UserProfileResponse(
            userId = "guest-1", email = "guest@designgen.local", username = "guest",
            roles = setOf("GUEST"), emailNotificationsEnabled = true,
        )

        viewModel.load("task-1")
        advanceUntilIdle()

        assertEquals(true, viewModel.showEmailButton.value)
    }

    @Test
    fun `email button fails open when the profile fetch throws`() = runTest {
        authRepo.authorized = true
        authRepo.profileException = RuntimeException("Network error")

        viewModel.load("task-1")
        advanceUntilIdle()

        assertEquals(true, viewModel.showEmailButton.value)
    }
}

class FakeAuthRepository : AuthRepository {
    var authorized: Boolean = false
    var profile: UserProfileResponse = UserProfileResponse(
        userId = "user-1", email = "user@example.com", username = "user1",
    )
    var updateProfileException: Throwable? = null
    var profileException: Throwable? = null
    var lastUpdateProfileRequest: UpdateProfileRequest? = null
    var logoutAllCallCount: Int = 0
    var logoutAllException: Throwable? = null
    var deleteAccountCallCount: Int = 0
    var deleteAccountException: Throwable? = null

    override val isAuthorized: Boolean get() = authorized
    override val isGuest: Boolean get() = profile.roles.contains("GUEST")

    override suspend fun register(req: RegisterRequest): AuthResponse = throw NotImplementedError()
    override suspend fun login(req: LoginRequest): AuthResponse = throw NotImplementedError()
    override suspend fun guest(): AuthResponse = throw NotImplementedError()
    override suspend fun logout() {}
    override suspend fun logoutAll() {
        logoutAllCallCount++
        logoutAllException?.let { throw it }
    }
    override suspend fun deleteAccount() {
        deleteAccountCallCount++
        deleteAccountException?.let { throw it }
    }
    var requestPasswordResetException: Throwable? = null
    var requestPasswordResetCalls: Int = 0
    override suspend fun requestPasswordReset(email: String) {
        requestPasswordResetCalls++
        requestPasswordResetException?.let { throw it }
    }
    override suspend fun confirmPasswordReset(token: String, newPassword: String) {}
    override suspend fun getProfile(): UserProfileResponse {
        profileException?.let { throw it }
        return profile
    }
    override suspend fun updateProfile(req: UpdateProfileRequest): UserProfileResponse {
        lastUpdateProfileRequest = req
        updateProfileException?.let { throw it }
        profile = profile.copy(
            username = req.username ?: profile.username,
            firstName = req.firstName ?: profile.firstName,
            lastName = req.lastName ?: profile.lastName,
            phoneNumber = req.phoneNumber ?: profile.phoneNumber,
            emailNotificationsEnabled = req.emailNotificationsEnabled ?: profile.emailNotificationsEnabled,
            marketingEmailsEnabled = req.marketingEmailsEnabled ?: profile.marketingEmailsEnabled,
            pushNotificationsEnabled = req.pushNotificationsEnabled ?: profile.pushNotificationsEnabled,
        )
        return profile
    }

    var registeredToken: String? = null
    var unregisteredToken: String? = null
    override suspend fun registerDevice(token: String, platform: String) { registeredToken = token }
    override suspend fun unregisterDevice(token: String) { unregisteredToken = token }
}
