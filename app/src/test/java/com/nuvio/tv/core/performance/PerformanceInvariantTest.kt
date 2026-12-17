package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceInvariantTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib

    private val facts =
        DeviceFacts(
            totalRamBytes = 4L * gib,
            heapLimitBytes = 1024L * mib,
            memoryClassBytes = 1024L * mib,
            isLowRamDevice = false,
            cpuCores = 8,
            sdkInt = 30,
            abis = listOf("arm64-v8a"),
            display = DisplayFacts(3840, 2160, 320),
        )

    @Test
    fun `policy does not manage video quality largeHeap or codec settings`() {
        val fieldNames = PerformancePolicy::class.java.declaredFields.map { it.name.lowercase() }
        val forbidden = listOf("video", "bitrate", "height", "width", "codec", "largeheap", "quality")
        forbidden.forEach { token ->
            assertTrue(
                "policy must not contain '$token': $fieldNames",
                fieldNames.none { it.contains(token) },
            )
        }
    }

    @Test
    fun `effects and trailer budgets derive from the effective tier`() {
        val state = PerformanceEngine().initial(facts, PerformanceProfile.PERFORMANCE)
        assertEquals(EffectLevel.FULL, state.policy.effects.level)
        assertTrue(state.policy.effects.blurAllowed)
        assertTrue(state.policy.effects.focusEffectsAllowed)
        assertTrue(state.policy.trailer.autoTrailerAllowed)
    }

    @Test
    fun `image budget invariant holds across profiles and pressure levels`() {
        val engine = PerformanceEngine()
        PerformanceProfile.entries.forEach { profile ->
            MemoryPressure.entries.forEach { pressure ->
                val initial = engine.initial(facts, profile)
                val state =
                    if (pressure == MemoryPressure.NONE) {
                        initial
                    } else {
                        engine.reduce(initial, PerformanceObservation(memoryPressure = pressure), 1_000L)
                    }
                val image = state.policy.image
                assertTrue(image.legacyCeilingBytes >= 0L)
                assertTrue(image.maxBytes in 0L..image.legacyCeilingBytes)
                val belowFull = state.policy.effectiveTier != PerformanceTier.PERFORMANCE
                if (belowFull) {
                    assertTrue(state.policy.effects.prefetchAheadItems <= 1)
                }
                if (state.policy.effectiveTier == PerformanceTier.ULTRA_LITE) {
                    assertEquals(EffectLevel.OFF, state.policy.effects.level)
                    assertTrue(!state.policy.effects.blurAllowed)
                    assertTrue(!state.policy.trailer.autoTrailerAllowed)
                }
            }
        }
    }
}
