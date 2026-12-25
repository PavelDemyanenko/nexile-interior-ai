package com.app.data.cache

import com.app.data.cache.db.DesignGenDatabase
import com.app.domain.models.Product
import kotlin.time.Clock

class ProductCache(
    private val database: DesignGenDatabase,
    private val ttlMillis: Long = 10 * 60 * 1000L,
) {
    private val queries get() = database.productQueries

    fun get(productId: String): Product? {
        val now = Clock.System.now().toEpochMilliseconds()
        return queries.selectFreshById(productId, now).executeAsOneOrNull()?.toDomain()
    }

    fun put(product: Product) {
        val now = Clock.System.now().toEpochMilliseconds()
        queries.insertProduct(
            product.id,
            product.name,
            product.category,
            product.style,
            product.color,
            product.material,
            product.price,
            product.imageUrl,
            product.purchaseUrl,
            if (product.inStock) 1L else 0L,
            now,
            ttlMillis,
        )
    }

    fun putAll(products: List<Product>) {
        products.forEach { put(it) }
    }

    fun getAll(): List<Product> {
        val now = Clock.System.now().toEpochMilliseconds()
        return queries.selectAllFresh(now).executeAsList().map { it.toDomain() }
    }

    fun search(keyword: String): List<Product> {
        val now = Clock.System.now().toEpochMilliseconds()
        return queries.searchByName("%$keyword%", now).executeAsList().map { it.toDomain() }
    }

    fun getByCategory(category: String): List<Product> {
        val now = Clock.System.now().toEpochMilliseconds()
        return queries.selectByCategory(category, now).executeAsList().map { it.toDomain() }
    }

    fun getByStyle(style: String): List<Product> {
        val now = Clock.System.now().toEpochMilliseconds()
        return queries.selectByStyle(style, now).executeAsList().map { it.toDomain() }
    }

    fun filter(category: String?, minPrice: Double?, maxPrice: Double?): List<Product> {
        val now = Clock.System.now().toEpochMilliseconds()
        val products = if (category != null) {
            queries.selectByCategory(category, now).executeAsList()
        } else {
            queries.selectAllFresh(now).executeAsList()
        }
        return products.map { it.toDomain() }
            .filter { p ->
                (minPrice == null || (p.price != null && p.price >= minPrice)) &&
                (maxPrice == null || (p.price != null && p.price <= maxPrice))
            }
    }

    fun clear() {
        queries.clearAll()
    }

    fun clearExpired() {
        val now = Clock.System.now().toEpochMilliseconds()
        queries.clearExpired(now)
    }

    private fun com.app.data.cache.db.Product_cache.toDomain(): Product = Product(
        id = product_id,
        name = name,
        category = category,
        style = style,
        color = color,
        material = material,
        price = price,
        imageUrl = image_url,
        purchaseUrl = purchase_url,
        inStock = (in_stock ?: 1L) != 0L,
    )
}
