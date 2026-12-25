package com.app.presentation.viewmodels

import com.app.data.models.NotificationResponse
import com.app.domain.repository.NotificationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var billingRepo: FakeBillingRepo
    private lateinit var notificationRepo: FakeNotificationRepository
    private lateinit var viewModel: ProfileViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authRepo = FakeAuthRepository()
        billingRepo = FakeBillingRepo()
        notificationRepo = FakeNotificationRepository()
        viewModel = ProfileViewModel(authRepo, billingRepo, notificationRepo)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `logoutAll clears every session, not just the current device`() = runTest {
        advanceUntilIdle()

        var doneCalled = false
        viewModel.logoutAll { doneCalled = true }
        advanceUntilIdle()

        assertEquals(1, authRepo.logoutAllCallCount)
        assertTrue(doneCalled)
        assertNull(viewModel.logoutAllError.value)
    }

    @Test
    fun `logoutAll failure keeps the session, shows an error and does not navigate away`() = runTest {
        advanceUntilIdle()
        authRepo.logoutAllException = RuntimeException("network down")

        var doneCalled = false
        viewModel.logoutAll { doneCalled = true }
        advanceUntilIdle()

        assertFalse(doneCalled)
        assertNotNull(viewModel.logoutAllError.value)
    }

    @Test
    fun `a retry after a failed logoutAll clears the error`() = runTest {
        advanceUntilIdle()
        authRepo.logoutAllException = RuntimeException("network down")
        viewModel.logoutAll { }
        advanceUntilIdle()
        authRepo.logoutAllException = null

        var doneCalled = false
        viewModel.logoutAll { doneCalled = true }
        advanceUntilIdle()

        assertTrue(doneCalled)
        assertNull(viewModel.logoutAllError.value)
    }

    @Test
    fun `deleteAccount ends the session and calls onDone`() = runTest {
        advanceUntilIdle()

        var doneCalled = false
        viewModel.deleteAccount { doneCalled = true }
        advanceUntilIdle()

        assertEquals(1, authRepo.deleteAccountCallCount)
        assertTrue(doneCalled)
        assertNull(viewModel.deleteAccountError.value)
    }

    @Test
    fun `deleteAccount failure keeps the account active, shows an error and does not navigate away`() = runTest {
        advanceUntilIdle()
        authRepo.deleteAccountException = RuntimeException("network down")

        var doneCalled = false
        viewModel.deleteAccount { doneCalled = true }
        advanceUntilIdle()

        assertFalse(doneCalled)
        assertNotNull(viewModel.deleteAccountError.value)
    }

    @Test
    fun `a retry after a failed deleteAccount clears the error`() = runTest {
        advanceUntilIdle()
        authRepo.deleteAccountException = RuntimeException("network down")
        viewModel.deleteAccount { }
        advanceUntilIdle()
        authRepo.deleteAccountException = null

        var doneCalled = false
        viewModel.deleteAccount { doneCalled = true }
        advanceUntilIdle()

        assertTrue(doneCalled)
        assertNull(viewModel.deleteAccountError.value)
    }
}

class FakeNotificationRepository : NotificationRepository {
    override val unreadCount: StateFlow<Long?> = MutableStateFlow(0L)
    override suspend fun getNotifications(page: Int, size: Int): List<NotificationResponse> = emptyList()
    override suspend fun getUnreadCount(): Long = 0L
    override suspend fun markRead(notificationId: String) {}
    override suspend fun markAllRead() {}
}
