package com.app.presentation.viewmodels

import com.app.data.models.CreditBalanceResponse
import com.app.data.models.DesignResponse
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.TaskStatus
import com.app.data.models.TaskStatusResponse
import com.app.data.network.ProgressWebSocket
import com.app.data.network.TaskStorage
import com.app.domain.models.DesignResult
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.models.SubscriptionResponse
import com.app.data.models.UpgradePlanRequest
import com.app.data.models.UsageStatsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProcessingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var designRepo: FakeProcessingDesignRepo
    private lateinit var billingRepo: FakeBillingRepo
    private lateinit var ws: FakeProgressWebSocket
    private lateinit var taskStorage: TaskStorage
    private lateinit var viewModel: ProcessingViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        designRepo = FakeProcessingDesignRepo()
        billingRepo = FakeBillingRepo()
        ws = FakeProgressWebSocket()
        taskStorage = TaskStorage()
        viewModel = ProcessingViewModel(designRepo, billingRepo, ws, taskStorage)
    }

    @AfterTest
    fun tearDown() {
        viewModel.stop()
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is Idle`() {
        assertTrue(viewModel.state.value is ProcessingState.Idle)
    }

    @Test
    fun `start saves taskId to TaskStorage and connects WebSocket`() {
        assertFalse(taskStorage.hasActiveTask)
        viewModel.start("task-1")
        assertTrue(taskStorage.hasActiveTask)
        assertEquals("task-1", taskStorage.activeTaskId.value)
        assertTrue(ws.connectCalled)
        assertEquals("task-1", ws.lastTaskId)
        viewModel.stop()
    }

    @Test
    fun `stop disconnects WebSocket`() = runTest {
        viewModel.start("task-1")

        viewModel.stop()

        assertTrue(ws.disconnectCalled)
    }

    @Test
    fun `retry restarts with same taskId`() {
        viewModel.start("task-1")
        ws.connectCalled = false

        viewModel.retry()

        assertTrue(ws.connectCalled)
        assertEquals("task-1", ws.lastTaskId)
        viewModel.stop()
    }

    @Test
    fun `clearTask removes task from storage`() {
        viewModel.start("task-1")
        assertTrue(taskStorage.hasActiveTask)

        viewModel.clearTask()
        assertFalse(taskStorage.hasActiveTask)
        viewModel.stop()
    }

    @Test
    fun `polling detects COMPLETED and sets Completed state`() = runTest {
        designRepo.taskStatusResponse = TaskStatusResponse("task-1", TaskStatus.COMPLETED.name, 100, null, null)
        designRepo.taskResult = DesignResult(
            taskId = "task-1",
            status = TaskStatus.COMPLETED,
            progress = 100,
            presetName = null,
            style = "Modern",
            mood = null, roomType = null,
            colorPalette = emptyList(), keyElements = emptyList(),
            description = null,
            finalImagePath = "s3://result.jpg", originalImagePath = null,
            products = emptyList(), mode = null, error = null, errorCode = null,
        )

        viewModel.start("task-1")
        advanceTimeBy(3_000)
        advanceUntilIdle()

        assertTrue(viewModel.state.value is ProcessingState.Completed)
        assertFalse(taskStorage.hasActiveTask)
    }

    @Test
    fun `polling detects FAILED and sets Failed state with refund`() = runTest {
        designRepo.taskStatusResponse = TaskStatusResponse("task-1", TaskStatus.FAILED.name, 0, null, "AI error")
        designRepo.taskResult = DesignResult(
            taskId = "task-1",
            status = TaskStatus.FAILED,
            progress = 0,
            presetName = null, style = null, mood = null, roomType = null,
            colorPalette = emptyList(), keyElements = emptyList(),
            description = null, finalImagePath = null, originalImagePath = null,
            products = emptyList(), mode = null, error = "AI service unavailable", errorCode = null,
        )
        billingRepo.balanceValue = 100

        viewModel.start("task-1")
        advanceTimeBy(3_000)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state is ProcessingState.Failed)
        assertEquals("AI service unavailable", state.error)
        assertTrue(state.creditsRefunded)
        assertFalse(taskStorage.hasActiveTask)
    }

    @Test
    fun `polling shows Progress state for PROCESSING when WS not connected`() = runTest {
        designRepo.taskStatusResponse = TaskStatusResponse("task-1", TaskStatus.PROCESSING.name, 50, null, null)
        designRepo.taskResult = DesignResult(
            taskId = "task-1",
            status = TaskStatus.PROCESSING,
            progress = 50,
            presetName = null, style = null, mood = null, roomType = null,
            colorPalette = emptyList(), keyElements = emptyList(),
            description = null, finalImagePath = null, originalImagePath = null,
            products = emptyList(), mode = null, error = null, errorCode = null,
        )

        viewModel.start("task-1")
        advanceTimeBy(3_000)

        val state = viewModel.state.value
        assertTrue(state is ProcessingState.Progress)
        assertEquals(TaskStatus.PROCESSING, (state as ProcessingState.Progress).status)

        viewModel.stop()
    }
}

class FakeProcessingDesignRepo : DesignRepository {
    var taskStatusResponse: TaskStatusResponse = TaskStatusResponse("task-1", TaskStatus.PENDING.name, 0, null, null)
    var taskResult: DesignResult = DesignResult(
        taskId = "task-1",
        status = TaskStatus.PENDING,
        progress = 0,
        presetName = null, style = null, mood = null, roomType = null,
        colorPalette = emptyList(), keyElements = emptyList(),
        description = null, finalImagePath = null, originalImagePath = null,
        products = emptyList(), mode = null, error = null, errorCode = null,
    )

    override suspend fun generate(
        imagePath: String,
        presetSlug: String?,
        customPrompt: String?,
        resolution: Resolution,
        mode: GenerationMode,
    ): DesignResult = throw NotImplementedError()

    override suspend fun getTaskStatus(taskId: String): TaskStatusResponse = taskStatusResponse

    override suspend fun getTask(taskId: String): DesignResult = taskResult

    override suspend fun getHistory(page: Int, size: Int): List<com.app.domain.models.Design> = emptyList()
    override suspend fun getGeneration(generationId: String): com.app.domain.models.Design = throw NotImplementedError()
    override suspend fun deleteGeneration(generationId: String) {}
    override suspend fun boostTask(taskId: String) {}
    override suspend fun sendProductList(taskId: String, email: String?) {}
}

class FakeBillingRepo : BillingRepository {
    var balanceValue: Int? = null
    private val _balance = MutableStateFlow<Int?>(null)
    override val balance: StateFlow<Int?> = _balance

    override suspend fun getCreditBalance(): CreditBalanceResponse {
        val v = balanceValue ?: 0
        _balance.value = v
        return CreditBalanceResponse(userId = "user-1", balance = v)
    }

    override suspend fun purchaseCredits(amount: Int): PurchaseCreditsResponse = throw NotImplementedError()
    override suspend fun getSubscription(): SubscriptionResponse = throw NotImplementedError()
    override suspend fun upgradePlan(planName: String): SubscriptionResponse = throw NotImplementedError()
    override suspend fun downgradePlan(planName: String): SubscriptionResponse = throw NotImplementedError()
    override suspend fun getUsageStats(): UsageStatsResponse = throw NotImplementedError()
    override suspend fun confirmPurchase(invoiceId: String): com.app.data.models.PurchaseResultResponse =
        throw NotImplementedError()
}
