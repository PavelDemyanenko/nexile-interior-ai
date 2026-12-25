package com.app.presentation.viewmodels

import com.app.data.models.DesignRequest
import com.app.data.models.DesignResponse
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.TaskStatusResponse
import com.app.domain.models.Design
import com.app.domain.models.DesignResult
import com.app.domain.repository.DesignRepository

class FakeDesignRepository : DesignRepository {
    var generateResult: DesignResult = DesignResult(
        taskId = "fake-task",
        status = com.app.data.models.TaskStatus.PENDING,
        progress = 0,
        presetName = null, style = null, mood = null, roomType = null,
        colorPalette = emptyList(), keyElements = emptyList(),
        description = null, finalImagePath = null, originalImagePath = null,
        products = emptyList(), mode = null, error = null, errorCode = null,
    )
    var generateException: Throwable? = null
    var lastGenerateImagePath: String? = null

    var taskResult: DesignResult = generateResult
    var sendProductListException: Throwable? = null
    var lastSendProductListEmail: String? = null
    var sendProductListCallCount: Int = 0

    override suspend fun generate(
        imagePath: String,
        presetSlug: String?,
        customPrompt: String?,
        resolution: Resolution,
        mode: GenerationMode,
    ): DesignResult {
        generateException?.let { throw it }
        lastGenerateImagePath = imagePath
        return generateResult
    }

    override suspend fun getTaskStatus(taskId: String): TaskStatusResponse = throw NotImplementedError()
    override suspend fun getTask(taskId: String): DesignResult = taskResult
    override suspend fun getHistory(page: Int, size: Int): List<Design> = emptyList()
    override suspend fun getGeneration(generationId: String): Design = throw NotImplementedError()
    override suspend fun deleteGeneration(generationId: String) {}
    override suspend fun boostTask(taskId: String) {}
    override suspend fun sendProductList(taskId: String, email: String?) {
        sendProductListCallCount++
        lastSendProductListEmail = email
        sendProductListException?.let { throw it }
    }
}
