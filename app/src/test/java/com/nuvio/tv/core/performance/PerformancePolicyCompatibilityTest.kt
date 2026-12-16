package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformancePolicyCompatibilityTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib

    private fun strongFacts(
        totalRamBytes: Long = 4L * gib,
        heapLimitBytes: Long = 1024L * mib,
        memoryClassBytes: Long = 1024L * mib,
    ) = DeviceFacts(
        totalRamBytes = totalRamBytes,
        heapLimitBytes = heapLimitBytes,
        memoryClassBytes = memoryClassBytes,
        isLowRamDevice = false,
        cpuCores = 8,
        sdkInt = 30,
        abis = listOf("arm64-v8a"),
        display = DisplayFacts(widthPx = 3840, heightPx = 2160, densityDpi = 320),
    )

    @Test
    fun `AUTO reproduces legacy Coil ceiling on 1 GB TV with 512 MB largeHeap`() {
        val facts =
            strongFacts(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(40_265_318L, state.policy.image.legacyCeilingBytes)
        assertEquals(40_265_318L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO reproduces legacy Coil ceiling on 1 GB device with 256 MB heap`() {
        val facts =
            strongFacts(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(40_265_318L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO reproduces legacy Coil ceiling on 2 GB device with 512 MB heap`() {
        val facts =
            strongFacts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(80_530_636L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO reproduces legacy Coil ceiling on 4 GB device with 1024 MB heap`() {
        val facts = strongFacts()
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(268_435_456L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO uses conservative legacy percent with unknown physical RAM`() {
        val facts =
            strongFacts(
                totalRamBytes = 0L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(40_265_318L, state.policy.image.maxBytes)
    }

    @Test
    fun `explicit profiles are bounded fractions of the legacy ceiling on a strong device`() {
        val facts = strongFacts()
        val legacy = 268_435_456L
        val expected =
            mapOf(
                PerformanceProfile.ULTRA_LITE to 134_217_728L,
                PerformanceProfile.LITE to 174_483_046L,
                PerformanceProfile.BALANCED to 228_170_137L,
                PerformanceProfile.PERFORMANCE to legacy,
            )
        expected.forEach { (profile, bytes) ->
            val state = PerformanceEngine().initial(facts, profile)
            assertEquals("legacy ceiling for $profile", legacy, state.policy.image.legacyCeilingBytes)
            assertEquals("budget for $profile", bytes, state.policy.image.maxBytes)
        }
    }

    @Test
    fun `explicit profiles never exceed the legacy ceiling on any device`() {
        val factMatrix =
            listOf(
                strongFacts(),
                strongFacts(totalRamBytes = 2L * gib, heapLimitBytes = 512L * mib, memoryClassBytes = 512L * mib),
                strongFacts(totalRamBytes = 934_536L * 1024L, heapLimitBytes = 512L * mib, memoryClassBytes = 512L * mib),
                strongFacts(totalRamBytes = 0L, heapLimitBytes = 256L * mib, memoryClassBytes = 256L * mib),
                DeviceFacts(),
            )
        factMatrix.forEach { facts ->
            val legacy = PerformancePolicyTable.legacyImageCacheBytes(facts)
            PerformanceProfile.entries.forEach { profile ->
                val state = PerformanceEngine().initial(facts, profile)
                val budget = state.policy.image
                assertEquals(legacy, budget.legacyCeilingBytes)
                assertTrue(
                    "budget ${budget.maxBytes} exceeds legacy $legacy for $profile/$facts",
                    budget.maxBytes in 0L..legacy,
                )
            }
        }
    }

    @Test
    fun `explicit PERFORMANCE is clamped by the device tier`() {
        val twoGb =
            strongFacts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            ).copy(
                cpuCores = 4,
                display = DisplayFacts(1920, 1080, 320),
            )
        val state = PerformanceEngine().initial(twoGb, PerformanceProfile.PERFORMANCE)
        assertEquals(PerformanceTier.BALANCED, state.deviceTier)
        assertEquals(PerformanceTier.BALANCED, state.policy.effectiveTier)
        assertEquals(68_451_040L, state.policy.image.maxBytes)
    }
}
