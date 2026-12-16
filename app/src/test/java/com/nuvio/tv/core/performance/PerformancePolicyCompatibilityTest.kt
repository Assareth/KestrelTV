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

    private fun balancedFacts() =
        strongFacts(
            totalRamBytes = 934_536L * 1024L,
            heapLimitBytes = 512L * mib,
            memoryClassBytes = 512L * mib,
        )

    private fun lowEndFacts() =
        strongFacts(
            totalRamBytes = 934_536L * 1024L,
            heapLimitBytes = 256L * mib,
            memoryClassBytes = 256L * mib,
        ).copy(
            isLowRamDevice = true,
            cpuCores = 2,
            sdkInt = 24,
            abis = listOf("armeabi-v7a"),
            display = DisplayFacts(1280, 720, 213),
        )

    private fun factorFor(tier: PerformanceTier): Double =
        when (tier) {
            PerformanceTier.ULTRA_LITE -> 0.50
            PerformanceTier.LITE -> 0.65
            PerformanceTier.BALANCED -> 0.85
            PerformanceTier.PERFORMANCE -> 1.00
        }

    @Test
    fun `legacyImageCacheBytes keeps the Coil cache ceiling formula`() {
        val oneGbWithLargeHeap = balancedFacts()
        val oneGbWithSmallHeap =
            strongFacts(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
            )
        val twoGb =
            strongFacts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            )
        val fourGb = strongFacts()
        val unknownRam =
            strongFacts(
                totalRamBytes = 0L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
            )

        assertEquals(40_265_318L, PerformancePolicyTable.legacyImageCacheBytes(oneGbWithLargeHeap))
        assertEquals(40_265_318L, PerformancePolicyTable.legacyImageCacheBytes(oneGbWithSmallHeap))
        assertEquals(80_530_636L, PerformancePolicyTable.legacyImageCacheBytes(twoGb))
        assertEquals(268_435_456L, PerformancePolicyTable.legacyImageCacheBytes(fourGb))
        assertEquals(40_265_318L, PerformancePolicyTable.legacyImageCacheBytes(unknownRam))
    }

    @Test
    fun `AUTO keeps legacy ceiling and applies the balanced factor on 1 GB TV with 512 MB largeHeap`() {
        val facts = balancedFacts()
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.BALANCED, state.deviceTier)
        assertEquals(40_265_318L, state.policy.image.legacyCeilingBytes)
        assertEquals(34_225_520L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO keeps legacy ceiling and applies the balanced factor on 1 GB device with 256 MB heap`() {
        val facts =
            strongFacts(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.BALANCED, state.deviceTier)
        assertEquals(40_265_318L, state.policy.image.legacyCeilingBytes)
        assertEquals(34_225_520L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO keeps legacy ceiling and applies the performance factor on 2 GB device with 512 MB heap`() {
        val facts =
            strongFacts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            )
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.PERFORMANCE, state.deviceTier)
        assertEquals(80_530_636L, state.policy.image.legacyCeilingBytes)
        assertEquals(80_530_636L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO keeps legacy ceiling and applies the performance factor on 4 GB device with 1024 MB heap`() {
        val facts = strongFacts()
        val state = PerformanceEngine().initial(facts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.PERFORMANCE, state.deviceTier)
        assertEquals(268_435_456L, state.policy.image.legacyCeilingBytes)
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
        assertEquals(PerformanceTier.BALANCED, state.deviceTier)
        assertEquals(40_265_318L, state.policy.image.legacyCeilingBytes)
        assertEquals(34_225_520L, state.policy.image.maxBytes)
    }

    @Test
    fun `AUTO low-end matches explicit profiles and never exceeds them`() {
        val facts = lowEndFacts()
        val legacy = 40_265_318L
        val ultraLiteBudget = (legacy * 0.50).toLong()
        val engine = PerformanceEngine()
        val auto = engine.initial(facts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.ULTRA_LITE, auto.deviceTier)
        assertEquals(PerformanceTier.ULTRA_LITE, auto.policy.effectiveTier)
        assertEquals(legacy, auto.policy.image.legacyCeilingBytes)
        assertEquals(ultraLiteBudget, auto.policy.image.maxBytes)

        PerformanceProfile.entries.filter { it != PerformanceProfile.AUTO }.forEach { profile ->
            val explicit = engine.initial(facts, profile)
            assertEquals("device tier for $profile", PerformanceTier.ULTRA_LITE, explicit.policy.effectiveTier)
            assertEquals("budget for $profile", ultraLiteBudget, explicit.policy.image.maxBytes)
            assertTrue("AUTO must not exceed $profile", auto.policy.image.maxBytes <= explicit.policy.image.maxBytes)
        }
    }

    @Test
    fun `explicit PERFORMANCE on balanced hardware matches AUTO instead of undercutting it`() {
        val facts = balancedFacts()
        val legacy = 40_265_318L
        val balancedBudget = (legacy * 0.85).toLong()
        val engine = PerformanceEngine()
        val auto = engine.initial(facts, PerformanceProfile.AUTO)
        val explicit = engine.initial(facts, PerformanceProfile.PERFORMANCE)
        assertEquals(PerformanceTier.BALANCED, auto.deviceTier)
        assertEquals(legacy, auto.policy.image.legacyCeilingBytes)
        assertEquals(balancedBudget, auto.policy.image.maxBytes)
        assertEquals(PerformanceTier.BALANCED, explicit.policy.effectiveTier)
        assertEquals(balancedBudget, explicit.policy.image.maxBytes)
        assertTrue(explicit.policy.image.maxBytes >= auto.policy.image.maxBytes)
    }

    @Test
    fun `budget is monotonic across all profiles and AUTO matches the device tier budget`() {
        val factMatrix =
            listOf(
                lowEndFacts(),
                strongFacts().copy(isLowRamDevice = true),
                balancedFacts(),
                strongFacts(totalRamBytes = 2L * gib, heapLimitBytes = 512L * mib, memoryClassBytes = 512L * mib),
                strongFacts(),
            )
        factMatrix.forEach { facts ->
            val engine = PerformanceEngine()
            val legacy = PerformancePolicyTable.legacyImageCacheBytes(facts)
            val deviceTier = PerformancePolicyTable.deviceTier(facts)
            val auto = engine.initial(facts, PerformanceProfile.AUTO)
            assertEquals("legacy ceiling for $facts", legacy, auto.policy.image.legacyCeilingBytes)
            assertEquals(
                "AUTO budget for $facts",
                (legacy * factorFor(deviceTier)).toLong(),
                auto.policy.image.maxBytes,
            )

            val explicitBudgets =
                listOf(
                    PerformanceProfile.ULTRA_LITE,
                    PerformanceProfile.LITE,
                    PerformanceProfile.BALANCED,
                    PerformanceProfile.PERFORMANCE,
                ).map { profile ->
                    val image = engine.initial(facts, profile).policy.image
                    assertEquals("legacy ceiling for $profile/$facts", legacy, image.legacyCeilingBytes)
                    assertTrue("$profile/$facts exceeds legacy", image.maxBytes in 0L..legacy)
                    image.maxBytes
                }
            assertTrue(
                "explicit budgets not monotonic for $facts: $explicitBudgets",
                explicitBudgets.zipWithNext().all { (lower, higher) -> lower <= higher },
            )
            assertEquals(
                "AUTO must match explicit PERFORMANCE clamped to device tier for $facts",
                explicitBudgets.last(),
                auto.policy.image.maxBytes,
            )
        }
    }

    @Test
    fun `budgets respect legacy ceiling and heap guards for extreme memory classes`() {
        val base = strongFacts()
        val cases =
            listOf(
                "zero heap and class" to base.copy(heapLimitBytes = 0L, memoryClassBytes = 0L),
                "zero heap with 1024 MB class" to base.copy(heapLimitBytes = 0L, memoryClassBytes = 1024L * mib),
                "1024 MB heap with unknown class" to base.copy(heapLimitBytes = 1024L * mib, memoryClassBytes = 0L),
                "16 MB class" to base.copy(heapLimitBytes = 1024L * mib, memoryClassBytes = 16L * mib),
                "64 MB class" to base.copy(heapLimitBytes = 1024L * mib, memoryClassBytes = 64L * mib),
                "2048 MB class with 512 MB heap" to base.copy(heapLimitBytes = 512L * mib, memoryClassBytes = 2048L * mib),
                "max long heap and class" to base.copy(heapLimitBytes = Long.MAX_VALUE, memoryClassBytes = Long.MAX_VALUE),
            )
        cases.forEach { (label, facts) ->
            val legacy = PerformancePolicyTable.legacyImageCacheBytes(facts)
            val deviceTier = PerformancePolicyTable.deviceTier(facts)
            assertTrue("$label legacy must be non-negative", legacy >= 0L)
            PerformanceProfile.entries.forEach { profile ->
                val image = PerformanceEngine().initial(facts, profile).policy.image
                assertEquals("$label legacy ceiling for $profile", legacy, image.legacyCeilingBytes)
                assertTrue(
                    "$label budget for $profile out of range: ${image.maxBytes} not in 0..$legacy",
                    image.maxBytes in 0L..legacy,
                )
            }
            if (legacy > 0L) {
                val auto = PerformanceEngine().initial(facts, PerformanceProfile.AUTO).policy.image
                assertEquals(
                    "$label AUTO budget",
                    (legacy * factorFor(deviceTier)).toLong(),
                    auto.maxBytes,
                )
            }
        }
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
