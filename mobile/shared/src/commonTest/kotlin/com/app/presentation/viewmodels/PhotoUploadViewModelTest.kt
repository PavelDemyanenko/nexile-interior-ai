package com.app.presentation.viewmodels

import app.cash.turbine.test
import com.app.data.models.DesignResponse
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.TaskStatus
import com.app.data.models.UploadResponse
import com.app.data.network.ApiService
import com.app.domain.models.DesignResult
import com.app.domain.models.Preset
import com.app.domain.repository.DesignRepository
import com.app.domain.repository.PresetRepository
import com.app.presentation.components.DropZoneState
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoUploadViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var designRepo: FakeDesignRepository
    private lateinit var apiService: FakeApiService
    private lateinit var billingRepo: FakeBillingRepo
    private lateinit var presetRepo: FakePresetRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var viewModel: PhotoUploadViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        designRepo = FakeDesignRepository()
        apiService = FakeApiService()
        billingRepo = FakeBillingRepo()
        presetRepo = FakePresetRepository()
        authRepo = FakeAuthRepository()
        viewModel = PhotoUploadViewModel(designRepo, apiService, billingRepo, presetRepo, authRepo)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has defaults`() {
        assertEquals(Resolution.RES_2K, viewModel.state.value.resolution)
        assertEquals(GenerationMode.FAST, viewModel.state.value.mode)
        assertFalse(viewModel.state.value.canGenerate)
        assertFalse(viewModel.state.value.isGenerating)
        assertNull(viewModel.state.value.errorMessage)
        assertIs<DropZoneState.Empty>(viewModel.state.value.dropZone)
    }

    @Test
    fun `setImage with bytes enables generate`() {
        viewModel.setImage("path/to/img", byteArrayOf(1, 2, 3), "image/jpeg")
        val state = viewModel.state.value
        assertTrue(state.canGenerate)
        assertIs<DropZoneState.Loaded>(state.dropZone)
        assertEquals("path/to/img", (state.dropZone as DropZoneState.Loaded).imagePath)
    }

    @Test
    fun `setImage without bytes disables generate`() {
        viewModel.setImage("https://example.com/room.jpg")
        assertFalse(viewModel.state.value.canGenerate)
    }

    @Test
    fun `setResolution updates state`() {
        viewModel.setResolution(Resolution.RES_4K)
        assertEquals(Resolution.RES_4K, viewModel.state.value.resolution)
    }

    @Test
    fun `setMode updates state`() {
        viewModel.setMode(GenerationMode.RELAX)
        assertEquals(GenerationMode.RELAX, viewModel.state.value.mode)
    }

    @Test
    fun `generate uploads then calls design repo and returns taskId`() = runTest {
        apiService.uploadResult = UploadResponse(imagePath = "uploads/user/test-uuid.jpg", url = "https://s3/presigned")
        designRepo.generateResult = DesignResult(
            taskId = "task-123",
            status = TaskStatus.PENDING,
            progress = 0,
            presetName = null, style = null, mood = null, roomType = null,
            colorPalette = emptyList(), keyElements = emptyList(),
            description = null, finalImagePath = null, originalImagePath = null,
            products = emptyList(), mode = null, error = null, errorCode = null,
        )

        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")

        var successTaskId: String? = null
        var errorMessage: String? = null

        viewModel.generate(
            onSuccess = { successTaskId = it },
            onError = { msg, _ -> errorMessage = msg },
        )

        advanceUntilIdle()

        assertEquals("task-123", successTaskId)
        assertNull(errorMessage)
        assertNotNull(apiService.lastUploadedBytes)
        assertEquals("uploads/user/test-uuid.jpg", designRepo.lastGenerateImagePath)
        assertFalse(viewModel.state.value.isGenerating)
        assertFalse(viewModel.state.value.isUploading)
    }

    @Test
    fun `after the server accepted a generation the form is reset so back cannot submit it twice`() = runTest {
        apiService.uploadResult = UploadResponse(imagePath = "uploads/user/test-uuid.jpg", url = "https://s3/presigned")
        designRepo.generateResult = DesignResult(
            taskId = "task-1", status = TaskStatus.PENDING, progress = 0,
            presetName = null, style = null, mood = null, roomType = null,
            colorPalette = emptyList(), keyElements = emptyList(),
            description = null, finalImagePath = null, originalImagePath = null,
            products = emptyList(), mode = null, error = null, errorCode = null,
        )
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")
        viewModel.setCustomPrompt("добавить растения")

        var accepted = 0
        viewModel.generate(onSuccess = { accepted++ }, onError = { _, _ -> })
        advanceUntilIdle()
        assertEquals(1, accepted)

        val state = viewModel.state.value
        assertFalse(state.canGenerate)
        assertFalse(state.isGenerating)
        assertIs<DropZoneState.Empty>(state.dropZone)
        assertNull(state.customPrompt)
        assertNull(state.refineSettings)

        // «назад» с экрана ожидания и повторное нажатие «Сгенерировать»: форма пуста, второй отправки нет
        viewModel.generate(onSuccess = { accepted++ }, onError = { _, _ -> })
        advanceUntilIdle()
        assertEquals(1, accepted)
    }

    @Test
    fun `after a paid manual generation is accepted the paid choice is cleared and the form is empty`() = runTest {
        apiService.uploadResult = UploadResponse(imagePath = "uploads/user/test-uuid.jpg", url = "https://s3/presigned")
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")
        viewModel.togglePaidManualGeneration(true)

        var taskId: String? = null
        viewModel.generate(onSuccess = { taskId = it }, onError = { _, _ -> })
        advanceUntilIdle()

        assertEquals("manual-task", taskId)
        val state = viewModel.state.value
        assertFalse(state.usePaidManualGeneration)
        assertFalse(state.useFreeManualGeneration)
        assertFalse(state.canGenerate)
        assertIs<DropZoneState.Empty>(state.dropZone)
    }

    @Test
    fun `a failed generation keeps the form so the user can retry`() = runTest {
        apiService.uploadResult = UploadResponse(imagePath = "uploads/user/test-uuid.jpg", url = "https://s3/presigned")
        apiService.generateManualException = RuntimeException("boom")
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")
        viewModel.togglePaidManualGeneration(true)

        var error: String? = null
        viewModel.generate(onSuccess = { }, onError = { msg, _ -> error = msg })
        advanceUntilIdle()

        assertNotNull(error)
        val state = viewModel.state.value
        assertTrue(state.canGenerate)
        assertTrue(state.usePaidManualGeneration)
        assertIs<DropZoneState.Loaded>(state.dropZone)
    }

    @Test
    fun `generate without canGenerate does nothing`() = runTest {
        viewModel.generate(
            onSuccess = { },
            onError = { _, _ -> },
        )
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isGenerating)
        assertNull(designRepo.lastGenerateImagePath)
    }

    @Test
    fun `generate on upload error sets error message`() = runTest {
        apiService.uploadException = RuntimeException("Network error")
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")

        var errorMessage: String? = null
        viewModel.generate(
            onSuccess = { },
            onError = { msg, _ -> errorMessage = msg },
        )

        advanceUntilIdle()

        assertTrue(errorMessage!!.isNotBlank())
        assertFalse(viewModel.state.value.isGenerating)
        assertFalse(viewModel.state.value.isUploading)
    }

    @Test
    fun `buildParams returns null when no image loaded`() {
        assertNull(viewModel.buildParams())
    }

    @Test
    fun `buildParams returns params with preset slug`() {
        viewModel.setPresetSlug("scandinavian")
        viewModel.setImage("local://img", byteArrayOf(1, 2), "image/jpeg")
        val params = viewModel.buildParams()
        assertEquals("scandinavian", params?.presetSlug)
        assertEquals("local://img", params?.imagePath)
    }

    @Test
    fun `guest selecting 4K sees the soft-wall instead of the resolution being applied`() {
        authRepo.authorized = true
        authRepo.profile = authRepo.profile.copy(roles = setOf("GUEST"))

        viewModel.setResolution(Resolution.RES_4K)

        assertTrue(viewModel.state.value.showGuestSoftWall)
        assertEquals(Resolution.RES_2K, viewModel.state.value.resolution)
    }

    @Test
    fun `non-guest selecting 4K is unaffected by the soft-wall`() {
        viewModel.setResolution(Resolution.RES_4K)

        assertFalse(viewModel.state.value.showGuestSoftWall)
        assertEquals(Resolution.RES_4K, viewModel.state.value.resolution)
    }

    @Test
    fun `guest generating sees the registration wall - nothing is uploaded or generated`() = runTest {
        authRepo.authorized = true
        authRepo.profile = authRepo.profile.copy(roles = setOf("GUEST"))
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")

        viewModel.generate(onSuccess = { }, onError = { _, _ -> })
        advanceUntilIdle()

        assertTrue(viewModel.state.value.showGuestSoftWall)
        assertNull(designRepo.lastGenerateImagePath)
    }

    @Test
    fun `a guest can never generate - dismissing the wall and retrying shows it again`() = runTest {
        authRepo.authorized = true
        authRepo.profile = authRepo.profile.copy(roles = setOf("GUEST"))
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")

        viewModel.generate(onSuccess = { }, onError = { _, _ -> })
        advanceUntilIdle()
        viewModel.dismissGuestSoftWall()
        assertFalse(viewModel.state.value.showGuestSoftWall)

        var successTaskId: String? = null
        viewModel.generate(onSuccess = { successTaskId = it }, onError = { _, _ -> })
        advanceUntilIdle()

        assertTrue(viewModel.state.value.showGuestSoftWall)
        assertNull(successTaskId)
    }

    @Test
    fun `togglePaidManualGeneration is mutually exclusive with free manual and mode selection`() {
        viewModel.toggleFreeManualGeneration(true)
        assertTrue(viewModel.state.value.useFreeManualGeneration)

        viewModel.togglePaidManualGeneration(true)

        assertTrue(viewModel.state.value.usePaidManualGeneration)
        assertFalse(viewModel.state.value.useFreeManualGeneration)

        viewModel.setMode(GenerationMode.FAST)
        assertFalse(viewModel.state.value.usePaidManualGeneration)
    }

    @Test
    fun `guest toggling paid manual generation sees the soft-wall instead`() {
        authRepo.authorized = true
        authRepo.profile = authRepo.profile.copy(roles = setOf("GUEST"))

        viewModel.togglePaidManualGeneration(true)

        assertTrue(viewModel.state.value.showGuestSoftWall)
        assertFalse(viewModel.state.value.usePaidManualGeneration)
    }

    @Test
    fun `generate with paid manual generation calls generateManual with the selected resolution`() = runTest {
        billingRepo.balanceValue = 100
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")
        viewModel.setResolution(Resolution.RES_4K)
        viewModel.togglePaidManualGeneration(true)

        var successTaskId: String? = null
        viewModel.generate(onSuccess = { successTaskId = it }, onError = { _, _ -> })
        advanceUntilIdle()

        assertEquals("manual-task", successTaskId)
        assertEquals(Resolution.RES_4K, apiService.lastGenerateManualRequest?.resolution)
        assertNull(designRepo.lastGenerateImagePath)
        assertFalse(viewModel.state.value.isGenerating)
    }

    @Test
    fun `generate with paid manual generation and insufficient credits shows the credits paywall`() = runTest {
        billingRepo.balanceValue = 0
        viewModel.loadCredits()
        advanceUntilIdle()
        viewModel.setImage("local://img", byteArrayOf(1, 2, 3), "image/jpeg")
        viewModel.togglePaidManualGeneration(true)

        viewModel.generate(onSuccess = { }, onError = { _, _ -> })
        advanceUntilIdle()

        assertTrue(viewModel.state.value.showCreditsPaywall)
        assertNull(apiService.lastGenerateManualRequest)
    }
}

class FakePresetRepository : PresetRepository {
    var presetResult: Preset = Preset(
        slug = "test-preset", name = "Test", style = "Test", description = null,
        colorPalette = emptyList(), mood = null, roomType = null, categoryGroup = null,
        imageUrl = null, philosophy = null, keyElements = emptyList(), galleryImages = emptyList(),
        premium = false, usageCount = 0,
    )

    override suspend fun getPresets(page: Int, size: Int): List<Preset> = emptyList()
    override suspend fun getAllPresets(): List<Preset> = emptyList()
    override suspend fun getPopularPresets(size: Int): List<Preset> = emptyList()
    override suspend fun getPreset(slug: String): Preset = presetResult
    override suspend fun searchPresets(query: String): List<Preset> = emptyList()
    override suspend fun getPresetsByStyle(style: String): List<Preset> = emptyList()
    override suspend fun getCategories(): List<String> = emptyList()
    override suspend fun getPresetsByCategory(categoryGroup: String): List<Preset> = emptyList()
}
