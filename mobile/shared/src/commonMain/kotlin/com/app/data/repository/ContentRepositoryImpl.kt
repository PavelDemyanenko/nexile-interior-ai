package com.app.data.repository

import com.app.data.cache.LocalCache
import com.app.data.cache.ProductCache
import com.app.data.models.toDomain
import com.app.data.network.ApiService
import com.app.data.network.isNetworkError
import com.app.domain.models.Preset
import com.app.domain.repository.PresetRepository
import com.app.domain.models.Product
import com.app.domain.repository.ProductRepository

/** Реализация [PresetRepository] с in-memory кэшем. */
class PresetRepositoryImpl(private val api: ApiService) : PresetRepository {
    private val allPresetsCache = LocalCache<String, Preset>(ttlMillis = 10 * 60 * 1000L)
    private val presetCache = LocalCache<String, Preset>(ttlMillis = 10 * 60 * 1000L)
    private val popularPresetsCache = LocalCache<Int, List<Preset>>(ttlMillis = 10 * 60 * 1000L)

    override suspend fun getPresets(page: Int, size: Int): List<Preset> {
        return try {
            val result = api.getPresets(page, size).content.map { it.toDomain() }
            if (page == 0) allPresetsCache.putAll(result.associateBy { it.slug })
            result
        } catch (e: Throwable) {
            if (e.isNetworkError() && allPresetsCache.size > 0) allPresetsCache.getAll()
            else throw e
        }
    }

    override suspend fun getAllPresets(): List<Preset> {
        return if (allPresetsCache.isFresh("all")) {
            allPresetsCache.getAll()
        } else {
            try {
                val result = api.getAllPresets().map { it.toDomain() }
                allPresetsCache.putAll(result.associateBy { it.slug })
                result
            } catch (e: Throwable) {
                if (e.isNetworkError() && allPresetsCache.size > 0) allPresetsCache.getAll()
                else throw e
            }
        }
    }

    override suspend fun getPopularPresets(size: Int): List<Preset> {
        return try {
            val result = api.getPopularPresets(size).map { it.toDomain() }
            popularPresetsCache.put(size, result)
            result
        } catch (e: Throwable) {
            if (e.isNetworkError()) popularPresetsCache.get(size) ?: throw e
            else throw e
        }
    }

    override suspend fun getPreset(slug: String): Preset {
        presetCache.get(slug)?.let { return it }
        return try {
            val result = api.getPreset(slug).toDomain()
            presetCache.put(slug, result)
            result
        } catch (e: Throwable) {
            if (e.isNetworkError()) presetCache.get(slug) ?: throw e
            else throw e
        }
    }

    override suspend fun searchPresets(query: String): List<Preset> =
        api.searchPresets(query).map { it.toDomain() }

    override suspend fun getPresetsByStyle(style: String): List<Preset> =
        api.getPresetsByStyle(style).map { it.toDomain() }

    override suspend fun getCategories(): List<String> =
        api.getPresetCategories()

    override suspend fun getPresetsByCategory(categoryGroup: String): List<Preset> =
        api.getPresetsByCategory(categoryGroup).map { it.toDomain() }
}

/** Реализация [ProductRepository] с SQLDelight-backed персистентным кэшем. */
class ProductRepositoryImpl(
    private val api: ApiService,
    private val productCache: ProductCache,
) : ProductRepository {

    override suspend fun getProducts(page: Int, size: Int): List<Product> {
        return try {
            val result = api.getProducts(page, size).content.map { it.toDomain() }
            if (page == 0) productCache.putAll(result)
            result
        } catch (e: Throwable) {
            if (e.isNetworkError()) productCache.getAll().ifEmpty { throw e }
            else throw e
        }
    }

    override suspend fun getProduct(productId: String): Product {
        productCache.get(productId)?.let { return it }
        return try {
            val result = api.getProduct(productId).toDomain()
            productCache.put(result)
            result
        } catch (e: Throwable) {
            if (e.isNetworkError()) productCache.get(productId) ?: throw e
            else throw e
        }
    }

    override suspend fun searchProducts(keyword: String): List<Product> {
        return try {
            api.searchProducts(keyword).map { it.toDomain() }
        } catch (e: Throwable) {
            if (e.isNetworkError()) productCache.search(keyword).ifEmpty { throw e }
            else throw e
        }
    }

    override suspend fun getPopularProducts(size: Int): List<Product> =
        api.getPopularProducts(size).map { it.toDomain() }

    override suspend fun filterProducts(category: String?, minPrice: Double?, maxPrice: Double?): List<Product> {
        return try {
            api.filterProducts(category, minPrice, maxPrice).map { it.toDomain() }
        } catch (e: Throwable) {
            if (e.isNetworkError()) productCache.filter(category, minPrice, maxPrice).ifEmpty { throw e }
            else throw e
        }
    }
}
