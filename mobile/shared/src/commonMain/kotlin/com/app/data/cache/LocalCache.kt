package com.app.data.cache

import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory кэш с TTL для пресетов и товаров.
 * Fallback при отсутствии сети. Для production — заменить на Room/SQLDelight.
 */
class LocalCache<K, V>(
    private val ttlMillis: Long = 5 * 60 * 1000L,
) {
    private val cache = mutableMapOf<K, CacheEntry<V>>()
    private val _flow = MutableStateFlow<Map<K, V>>(emptyMap())
    val flow: StateFlow<Map<K, V>> = _flow.asStateFlow()

    fun put(key: K, value: V) {
        cache[key] = CacheEntry(value, Clock.System.now().toEpochMilliseconds() + ttlMillis)
        _flow.value = cache.mapValues { it.value.value }
    }

    fun putAll(entries: Map<K, V>) {
        val now = Clock.System.now().toEpochMilliseconds()
        entries.forEach { (k, v) -> cache[k] = CacheEntry(v, now + ttlMillis) }
        _flow.value = cache.mapValues { it.value.value }
    }

    fun get(key: K): V? {
        val entry = cache[key] ?: return null
        if (Clock.System.now().toEpochMilliseconds() > entry.expiresAt) {
            cache.remove(key)
            _flow.value = cache.mapValues { it.value.value }
            return null
        }
        return entry.value
    }

    fun getAll(): List<V> = cache.values.map { it.value }

    fun isFresh(key: K): Boolean {
        val entry = cache[key] ?: return false
        return Clock.System.now().toEpochMilliseconds() <= entry.expiresAt
    }

    fun clear() {
        cache.clear()
        _flow.value = emptyMap()
    }

    val size: Int get() = cache.size

    private data class CacheEntry<V>(val value: V, val expiresAt: Long)
}
