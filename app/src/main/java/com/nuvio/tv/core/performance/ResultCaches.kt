package com.nuvio.tv.core.performance

import java.util.WeakHashMap

// Provisional per-cache units at Ultra Lite: nested items for metadata, entries for trailers.
internal enum class ResultKind(val base: Int) {
    METADATA(384), EPISODES(512), HEADER(32), TRAILER(16)
}

class ResultCaches {
    private val caches = WeakHashMap<ResultCache<*>, ResultKind>()
    private var scale = 4
    private var pressurePercent = 100

    private fun limit(kind: ResultKind) = kind.base * scale * pressurePercent / 100

    @Synchronized
    internal fun <V : Any> create(kind: ResultKind, cost: (V) -> Long = { 1 }): ResultCache<V> =
        ResultCache(limit(kind), cost).also { caches[it] = kind }

    @Synchronized
    internal fun resize(tier: PerformanceTier, pressure: MemoryPressure) {
        scale = when (tier) {
            PerformanceTier.ULTRA_LITE -> 1
            PerformanceTier.LITE -> 2
            PerformanceTier.BALANCED -> 4
            PerformanceTier.PERFORMANCE -> 8
        }
        pressurePercent = when (pressure) {
            MemoryPressure.NONE -> 100
            MemoryPressure.LOW -> 75
            MemoryPressure.MODERATE -> 50
            MemoryPressure.CRITICAL -> 0
        }
        caches.forEach { (cache, kind) -> cache.resize(limit(kind)) }
    }
}

internal class ResultCache<V : Any>(private var limit: Int, private val cost: (V) -> Long) {
    private class Entry<V>(val value: V, val weight: Int)
    private val entries = LinkedHashMap<String, Entry<V>>(16, 0.75f, true)
    @Volatile var weight = 0
        private set

    @Synchronized operator fun get(key: String): V? = entries[key]?.value

    @Synchronized fun firstWithPrefix(prefix: String, matches: (V) -> Boolean): V? {
        val key = entries.entries.firstOrNull { (key, entry) ->
            key.startsWith(prefix) && matches(entry.value)
        }?.key ?: return null
        return entries[key]?.value
    }

    operator fun set(key: String, value: V) {
        val size = cost(value).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        synchronized(this) {
            weight -= entries.remove(key)?.weight ?: 0
            if (size > limit) return
            entries[key] = Entry(value, size)
            weight += size
            trim()
        }
    }

    @Synchronized fun remove(key: String, expected: V) {
        if (entries[key]?.value === expected) weight -= entries.remove(key)!!.weight
    }

    @Synchronized fun clear() {
        entries.clear()
        weight = 0
    }

    @Synchronized fun resize(newLimit: Int) {
        limit = newLimit
        trim()
    }

    private fun trim() {
        if (weight <= limit) return
        val iterator = entries.values.iterator()
        while (weight > limit) {
            weight -= iterator.next().weight
            iterator.remove()
        }
    }
}
