package com.app.data.repository

import com.app.data.cache.LocalCache
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.TaskStatusResponse
import com.app.data.models.toDomain
import com.app.data.models.toResult
import com.app.data.network.ApiService
import com.app.data.network.isNetworkError
import com.app.domain.models.Design
import com.app.domain.models.DesignResult
import com.app.domain.repository.DesignRepository

/** Реализация [DesignRepository] поверх [ApiService] с маппингом Data → Domain. */
class DesignRepositoryImpl(private val api: ApiService) : DesignRepository {
    private val historyCache = LocalCache<Int, List<Design>>(ttlMillis = 10 * 60 * 1000L)

    override suspend fun generate(
        imagePath: String,
        presetSlug: String?,
        customPrompt: String?,
        resolution: Resolution,
        mode: GenerationMode,
    ): DesignResult = api.generateDesign(
        com.app.data.models.DesignRequest(
            imagePath = imagePath,
            presetSlug = presetSlug,
            customPrompt = customPrompt,
            resolution = resolution,
            mode = mode,
        )
    ).toResult()

    override suspend fun getTaskStatus(taskId: String): TaskStatusResponse = api.getTaskStatus(taskId)

    override suspend fun getTask(taskId: String): DesignResult = api.getTask(taskId).toResult()

    override suspend fun getHistory(page: Int, size: Int): List<Design> {
        return try {
            val result = api.getDesignHistory(page, size).content.map { it.toDomain() }
            historyCache.put(page, result)
            result
        } catch (e: Throwable) {
            if (e.isNetworkError()) historyCache.get(page) ?: throw e
            else throw e
        }
    }

    override suspend fun getGeneration(generationId: String): Design =
        api.getGeneration(generationId).toDomain()

    override suspend fun deleteGeneration(generationId: String) = api.deleteGeneration(generationId)

    override suspend fun boostTask(taskId: String) = api.boostTask(taskId)

    override suspend fun sendProductList(taskId: String, email: String?) =
        api.sendProductList(taskId, email)
}
