package com.nuvio.tv.core.performance

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors

class ResultCachesTest {
    @Test fun oversizedLongCostIsNotTruncatedToOne() {
        val cache = ResultCaches().create<Long>(ResultKind.METADATA) { it }
        cache["large"] = Int.MAX_VALUE.toLong() + 1
        assertNull(cache["large"])
        assertEquals(0, cache.weight)
    }

    @Test fun weightedLruAndPressure() {
        val policy = ResultCaches()
        policy.resize(PerformanceTier.ULTRA_LITE, MemoryPressure.NONE)
        val cache = policy.create<Int>(ResultKind.TRAILER) { it.toLong() }
        cache["a"] = 8
        cache["b"] = 8
        assertEquals(8, cache["a"])
        cache["huge"] = Int.MAX_VALUE
        assertNull(cache["huge"])
        assertEquals(16, cache.weight)
        cache["c"] = 8
        assertNull(cache["b"])
        policy.resize(PerformanceTier.ULTRA_LITE, MemoryPressure.MODERATE)
        assertEquals(8, cache.weight)
        policy.resize(PerformanceTier.PERFORMANCE, MemoryPressure.CRITICAL)
        cache["new"] = 1
        assertEquals(0, cache.weight)
    }

    @Test fun concurrentWritesRemainBounded() {
        val cache = ResultCaches().create<Int>(ResultKind.TRAILER)
        val pool = Executors.newFixedThreadPool(4)
        try {
            (1..4).map { worker -> pool.submit {
                repeat(1000) { cache["$worker:$it"] = it }
            } }.forEach { it.get() }
            assertEquals(64, cache.weight)
        } finally {
            pool.shutdownNow()
        }
    }
}
