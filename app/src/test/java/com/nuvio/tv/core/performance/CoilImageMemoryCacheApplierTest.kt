package com.nuvio.tv.core.performance

import android.graphics.Canvas
import coil3.Image
import coil3.memory.MemoryCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoilImageMemoryCacheApplierTest {
    private class FakeImage(
        override val size: Long,
    ) : Image {
        override val width: Int = 1
        override val height: Int = 1
        override val shareable: Boolean = false

        override fun draw(canvas: Canvas) = throw UnsupportedOperationException()
    }

    private class RecordingMemoryCache(
        private val delegate: MemoryCache,
    ) : MemoryCache {
        val setMaxSizeCalls = mutableListOf<Long>()
        var clearCalls = 0
        var removeCalls = 0

        override val size: Long get() = delegate.size

        override var maxSize: Long
            get() = delegate.maxSize
            set(value) {
                setMaxSizeCalls += value
                delegate.maxSize = value
            }

        override val initialMaxSize: Long get() = delegate.initialMaxSize
        override val keys: Set<MemoryCache.Key> get() = delegate.keys

        override fun get(key: MemoryCache.Key): MemoryCache.Value? = delegate.get(key)

        override fun set(
            key: MemoryCache.Key,
            value: MemoryCache.Value,
        ) = delegate.set(key, value)

        override fun remove(key: MemoryCache.Key): Boolean {
            removeCalls++
            return delegate.remove(key)
        }

        override fun trimToSize(size: Long) = delegate.trimToSize(size)

        override fun clear() {
            clearCalls++
            delegate.clear()
        }
    }

    private fun realCache(maxBytes: Long): RecordingMemoryCache {
        val cache =
            MemoryCache
                .Builder()
                .maxSizeBytes(maxBytes)
                .weakReferencesEnabled(false)
                .build()
        return RecordingMemoryCache(cache)
    }

    private fun put(
        cache: MemoryCache,
        key: String,
        bytes: Long,
    ) {
        cache[MemoryCache.Key(key)] = MemoryCache.Value(FakeImage(bytes))
    }

    @Test
    fun `pending budget is applied on attach and trims real Coil LRU entries`() {
        val cache = realCache(1_000L)
        put(cache, "a", 400L)
        put(cache, "b", 400L)
        assertEquals(800L, cache.size)

        val applier = CoilImageMemoryCacheApplier()
        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 600L))
        applier.attach(cache)

        assertEquals(listOf(600L), cache.setMaxSizeCalls)
        assertEquals(600L, cache.maxSize)
        assertTrue("size ${cache.size} should be trimmed to <= 600", cache.size <= 600L)
        assertEquals(1, cache.keys.size)
        assertEquals(0, cache.clearCalls)
        assertEquals(0, cache.removeCalls)
    }

    @Test
    fun `apply clamps to legacy ceiling and never increases above existing limit`() {
        val cache = realCache(1_000L)
        val applier = CoilImageMemoryCacheApplier()
        applier.attach(cache)

        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 5_000L))
        assertEquals(listOf(1_000L), cache.setMaxSizeCalls)
        assertEquals(1_000L, cache.maxSize)
        assertEquals(0, cache.clearCalls)
        assertEquals(0, cache.removeCalls)
    }

    @Test
    fun `repeated identical budget does not call setMaxSize again`() {
        val cache = realCache(1_000L)
        val applier = CoilImageMemoryCacheApplier()
        applier.attach(cache)

        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 600L))
        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 600L))

        assertEquals(listOf(600L), cache.setMaxSizeCalls)
    }

    @Test
    fun `successive lower budgets trim without clearing remaining entries`() {
        val cache = realCache(1_000L)
        put(cache, "a", 300L)
        put(cache, "b", 300L)
        put(cache, "c", 300L)
        val applier = CoilImageMemoryCacheApplier()
        applier.attach(cache)

        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 900L))
        assertTrue(cache.size <= 900L)
        applier.apply(ImageBudget(legacyCeilingBytes = 1_000L, maxBytes = 400L))
        assertTrue(cache.size <= 400L)
        assertTrue(cache.keys.isNotEmpty())
        assertEquals(0, cache.clearCalls)
        assertEquals(0, cache.removeCalls)
    }
}
