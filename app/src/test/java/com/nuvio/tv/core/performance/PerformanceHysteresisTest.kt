package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceHysteresisTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib
    private val legacy = 268_435_456L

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

    private val tuning =
        PerformanceTuning(
            downshiftConfirmMs = 2_000L,
            recoveryHoldMs = 10_000L,
        )
    private val engine = PerformanceEngine(tuning)

    private fun pressure(value: MemoryPressure) = PerformanceObservation(memoryPressure = value)

    private fun activeLow(engine: PerformanceEngine = this.engine): PerformanceState {
        val pending = engine.reduce(engine.initial(facts, PerformanceProfile.AUTO), pressure(MemoryPressure.LOW), 1_000L)
        return engine.onDeadline(pending, PerformanceObservation(), 3_000L)
    }

    @Test
    fun `stable state schedules no deadline and does not poll`() {
        val state = engine.initial(facts, PerformanceProfile.AUTO)
        assertNull(engine.nextDeadlineMs(state))
        assertEquals(MemoryPressure.NONE, state.activePressure)
        assertEquals(legacy, state.policy.image.maxBytes)
    }

    @Test
    fun `critical pressure applies immediately and schedules recovery`() {
        val initial = engine.initial(facts, PerformanceProfile.AUTO)
        val reduced = engine.reduce(initial, pressure(MemoryPressure.CRITICAL), 1_000L)

        assertEquals(MemoryPressure.CRITICAL, reduced.activePressure)
        assertEquals(PerformanceTier.ULTRA_LITE, reduced.policy.effectiveTier)
        assertEquals((legacy * 0.50).toLong(), reduced.policy.image.maxBytes)
        assertEquals(11_000L, engine.nextDeadlineMs(reduced))
    }

    @Test
    fun `moderate pressure waits for confirmation before downshifting`() {
        val initial = engine.initial(facts, PerformanceProfile.AUTO)
        val pending = engine.reduce(initial, pressure(MemoryPressure.MODERATE), 1_000L)

        assertEquals(MemoryPressure.NONE, pending.activePressure)
        assertEquals(MemoryPressure.MODERATE, pending.pendingDownshift)
        assertEquals(3_000L, engine.nextDeadlineMs(pending))
        assertEquals(legacy, pending.policy.image.maxBytes)

        val confirmed = engine.onDeadline(pending, PerformanceObservation(), 3_000L)
        assertEquals(MemoryPressure.MODERATE, confirmed.activePressure)
        assertEquals(PerformanceTier.LITE, confirmed.policy.effectiveTier)
        assertEquals((legacy * 0.65).toLong(), confirmed.policy.image.maxBytes)
        assertEquals(11_000L, engine.nextDeadlineMs(confirmed))
    }

    @Test
    fun `deadline before confirmation time is a no-op`() {
        val pending =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.MODERATE),
                1_000L,
            )
        val early = engine.onDeadline(pending, PerformanceObservation(), 2_999L)
        assertEquals(pending, early)
        assertEquals(3_000L, engine.nextDeadlineMs(early))
    }

    @Test
    fun `opposite observation resets pending candidate`() {
        val first =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.LOW),
                1_000L,
            )
        val cancelled = engine.reduce(first, pressure(MemoryPressure.NONE), 1_500L)

        assertNull(cancelled.pendingDownshift)
        assertNull(cancelled.pendingDownshiftSinceMs)
        assertEquals(MemoryPressure.NONE, cancelled.activePressure)
        assertNull(engine.nextDeadlineMs(cancelled))
        assertEquals(legacy, cancelled.policy.image.maxBytes)
    }

    @Test
    fun `repeated pressure keeps original confirmation deadline`() {
        val first =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.LOW),
                1_000L,
            )
        val second = engine.reduce(first, pressure(MemoryPressure.LOW), 1_500L)
        assertEquals(3_000L, engine.nextDeadlineMs(second))
    }

    @Test
    fun `upgraded pending pressure restarts the confirmation window`() {
        val low = engine.reduce(engine.initial(facts, PerformanceProfile.AUTO), pressure(MemoryPressure.LOW), 0L)
        val upgraded = engine.reduce(low, pressure(MemoryPressure.MODERATE), 1_900L)

        assertEquals(MemoryPressure.NONE, upgraded.activePressure)
        assertEquals(MemoryPressure.MODERATE, upgraded.pendingDownshift)
        assertEquals(1_900L, upgraded.pendingDownshiftSinceMs)
        assertEquals(3_900L, engine.nextDeadlineMs(upgraded))

        val oldDeadline = engine.onDeadline(upgraded, PerformanceObservation(), 2_000L)
        assertEquals(upgraded, oldDeadline)
        assertEquals(3_900L, engine.nextDeadlineMs(oldDeadline))

        val confirmed = engine.onDeadline(upgraded, PerformanceObservation(), 3_900L)
        assertEquals(MemoryPressure.MODERATE, confirmed.activePressure)
        assertNull(confirmed.pendingDownshift)
    }

    @Test
    fun `downgraded pending pressure restarts the confirmation window`() {
        val moderate = engine.reduce(engine.initial(facts, PerformanceProfile.AUTO), pressure(MemoryPressure.MODERATE), 0L)
        val downgraded = engine.reduce(moderate, pressure(MemoryPressure.LOW), 1_900L)

        assertEquals(MemoryPressure.LOW, downgraded.pendingDownshift)
        assertEquals(1_900L, downgraded.pendingDownshiftSinceMs)
        assertEquals(3_900L, engine.nextDeadlineMs(downgraded))

        val oldDeadline = engine.onDeadline(downgraded, PerformanceObservation(), 2_000L)
        assertEquals(downgraded, oldDeadline)

        val confirmed = engine.onDeadline(downgraded, PerformanceObservation(), 3_900L)
        assertEquals(MemoryPressure.LOW, confirmed.activePressure)
    }

    @Test
    fun `critical pressure during confirmation promotes immediately and clears pending`() {
        val pending = engine.reduce(engine.initial(facts, PerformanceProfile.AUTO), pressure(MemoryPressure.LOW), 0L)
        val critical = engine.reduce(pending, pressure(MemoryPressure.CRITICAL), 1_000L)

        assertEquals(MemoryPressure.CRITICAL, critical.activePressure)
        assertNull(critical.pendingDownshift)
        assertNull(critical.pendingDownshiftSinceMs)
        assertEquals(11_000L, engine.nextDeadlineMs(critical))
    }

    @Test
    fun `recovery deadline does not promote higher noncritical pressure without confirmation`() {
        val low = activeLow()
        assertEquals(MemoryPressure.LOW, low.activePressure)
        assertEquals(11_000L, engine.nextDeadlineMs(low))
        val moderateRam = PerformanceObservation(availableRamBytes = facts.totalRamBytes * 7L / 100L)

        val evaluated = engine.onDeadline(low, moderateRam, 11_000L)

        assertEquals(MemoryPressure.LOW, evaluated.activePressure)
        assertEquals(MemoryPressure.MODERATE, evaluated.pendingDownshift)
        assertEquals(11_000L, evaluated.pendingDownshiftSinceMs)
        assertEquals(13_000L, engine.nextDeadlineMs(evaluated))
        assertEquals(PerformanceTier.BALANCED, evaluated.policy.effectiveTier)

        val early = engine.onDeadline(evaluated, moderateRam, 12_999L)
        assertEquals(evaluated, early)

        val confirmed = engine.onDeadline(evaluated, moderateRam, 13_000L)
        assertEquals(MemoryPressure.MODERATE, confirmed.activePressure)
        assertNull(confirmed.pendingDownshift)
        assertEquals(PerformanceTier.LITE, confirmed.policy.effectiveTier)
        assertEquals(21_000L, engine.nextDeadlineMs(confirmed))
    }

    @Test
    fun `recovery deadline applies critical pressure immediately`() {
        val low = activeLow()
        val critical = engine.onDeadline(low, PerformanceObservation(lowMemory = true), 11_000L)

        assertEquals(MemoryPressure.CRITICAL, critical.activePressure)
        assertNull(critical.pendingDownshift)
        assertEquals(PerformanceTier.ULTRA_LITE, critical.policy.effectiveTier)
        assertEquals(21_000L, engine.nextDeadlineMs(critical))
    }

    @Test
    fun `recovery deadline with no pressure clears a stale pending candidate`() {
        val engine = PerformanceEngine(PerformanceTuning(downshiftConfirmMs = 5_000L, recoveryHoldMs = 2_000L))
        val pendingLow = engine.reduce(engine.initial(facts, PerformanceProfile.AUTO), pressure(MemoryPressure.LOW), 0L)
        val low = engine.onDeadline(pendingLow, pressure(MemoryPressure.LOW), 5_000L)
        assertEquals(MemoryPressure.LOW, low.activePressure)
        val stalePending = engine.reduce(low, pressure(MemoryPressure.MODERATE), 6_000L)
        assertEquals(MemoryPressure.MODERATE, stalePending.pendingDownshift)
        assertEquals(8_000L, engine.nextDeadlineMs(stalePending))

        val cleared = engine.onDeadline(stalePending, PerformanceObservation(), 8_000L)

        assertEquals(MemoryPressure.NONE, cleared.activePressure)
        assertNull(cleared.pendingDownshift)
        assertNull(cleared.pendingDownshiftSinceMs)
        assertNull(engine.nextDeadlineMs(cleared))
    }

    @Test
    fun `AUTO recovery restores the device tier budget instead of the legacy ceiling`() {
        val balancedFacts =
            facts.copy(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
            )
        val balancedLegacy = PerformancePolicyTable.legacyImageCacheBytes(balancedFacts)
        val balancedBudget = (balancedLegacy * 0.85).toLong()
        val initial = engine.initial(balancedFacts, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.BALANCED, initial.deviceTier)
        assertEquals(40_265_318L, balancedLegacy)
        assertEquals(balancedBudget, initial.policy.image.maxBytes)

        val critical = engine.reduce(initial, pressure(MemoryPressure.CRITICAL), 1_000L)
        assertEquals(PerformanceTier.ULTRA_LITE, critical.policy.effectiveTier)
        assertEquals((balancedLegacy * 0.50).toLong(), critical.policy.image.maxBytes)
        assertEquals(11_000L, engine.nextDeadlineMs(critical))

        val recovered = engine.onDeadline(critical, PerformanceObservation(), 11_000L)
        assertEquals(MemoryPressure.NONE, recovered.activePressure)
        assertEquals(PerformanceTier.BALANCED, recovered.policy.effectiveTier)
        assertEquals(balancedBudget, recovered.policy.image.maxBytes)
        assertTrue(recovered.policy.image.maxBytes < balancedLegacy)

        val explicitPerformance = engine.initial(balancedFacts, PerformanceProfile.PERFORMANCE)
        assertEquals(balancedBudget, explicitPerformance.policy.image.maxBytes)
        val explicitCritical = engine.reduce(explicitPerformance, pressure(MemoryPressure.CRITICAL), 1_000L)
        assertEquals((balancedLegacy * 0.50).toLong(), explicitCritical.policy.image.maxBytes)
        val explicitRecovered = engine.onDeadline(explicitCritical, PerformanceObservation(), 11_000L)
        assertEquals(PerformanceProfile.PERFORMANCE, explicitRecovered.requestedProfile)
        assertEquals(PerformanceTier.BALANCED, explicitRecovered.policy.effectiveTier)
        assertEquals(balancedBudget, explicitRecovered.policy.image.maxBytes)
    }

    @Test
    fun `recovery happens at monotonic deadline without further pressure observations`() {
        val critical =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.CRITICAL),
                1_000L,
            )
        val recovered = engine.onDeadline(critical, PerformanceObservation(), 11_000L)

        assertEquals(MemoryPressure.NONE, recovered.activePressure)
        assertEquals(PerformanceTier.PERFORMANCE, recovered.policy.effectiveTier)
        assertEquals(legacy, recovered.policy.image.maxBytes)
        assertNull(engine.nextDeadlineMs(recovered))
    }

    @Test
    fun `new pressure event during hold extends recovery deadline`() {
        val critical =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.CRITICAL),
                1_000L,
            )
        val extended = engine.reduce(critical, pressure(MemoryPressure.LOW), 5_000L)
        assertEquals(MemoryPressure.CRITICAL, extended.activePressure)
        assertEquals(15_000L, engine.nextDeadlineMs(extended))

        val stillLow = engine.onDeadline(extended, PerformanceObservation(), 15_000L)
        assertEquals(MemoryPressure.NONE, stillLow.activePressure)
        assertNull(engine.nextDeadlineMs(stillLow))
    }

    @Test
    fun `recovery remains blocked while available RAM is still critical`() {
        val critical =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.CRITICAL),
                1_000L,
            )
        val lowAvailable = PerformanceObservation(availableRamBytes = facts.totalRamBytes / 100L)
        val stillPressed = engine.onDeadline(critical, lowAvailable, 11_000L)

        assertEquals(MemoryPressure.CRITICAL, stillPressed.activePressure)
        assertEquals(21_000L, engine.nextDeadlineMs(stillPressed))
        assertEquals((legacy * 0.50).toLong(), stillPressed.policy.image.maxBytes)
    }

    @Test
    fun `requested and effective profiles stay separate under pressure`() {
        val critical =
            engine.reduce(
                engine.initial(facts, PerformanceProfile.AUTO),
                pressure(MemoryPressure.CRITICAL),
                1_000L,
            )
        val selected = engine.selectProfile(critical, PerformanceProfile.PERFORMANCE, 1_500L)

        assertEquals(PerformanceProfile.PERFORMANCE, selected.requestedProfile)
        assertEquals(PerformanceTier.ULTRA_LITE, selected.policy.effectiveTier)
        assertEquals((legacy * 0.50).toLong(), selected.policy.image.maxBytes)

        val recovered = engine.onDeadline(selected, PerformanceObservation(), 11_000L)
        assertEquals(PerformanceProfile.PERFORMANCE, recovered.requestedProfile)
        assertEquals(PerformanceTier.PERFORMANCE, recovered.policy.effectiveTier)
        assertEquals(legacy, recovered.policy.image.maxBytes)
    }

    @Test
    fun `selecting AUTO keeps legacy budget when no pressure is active`() {
        val lite = engine.initial(facts, PerformanceProfile.LITE)
        assertEquals((legacy * 0.65).toLong(), lite.policy.image.maxBytes)

        val auto = engine.selectProfile(lite, PerformanceProfile.AUTO, 500L)
        assertEquals(PerformanceProfile.AUTO, auto.requestedProfile)
        assertEquals(legacy, auto.policy.image.maxBytes)
    }

    @Test
    fun `pressure available RAM boundaries map to monotonic pressure levels`() {
        val total = 1_000L
        val initial =
            PerformanceEngine().initial(
                DeviceFacts(totalRamBytes = total, heapLimitBytes = 128L * mib, memoryClassBytes = 128L * mib),
                PerformanceProfile.AUTO,
            )
        assertEquals(
            MemoryPressure.CRITICAL,
            PerformanceEngine().reduce(initial, PerformanceObservation(availableRamBytes = 49L), 10L).activePressure,
        )
        assertEquals(
            MemoryPressure.MODERATE,
            PerformanceEngine().reduce(initial, PerformanceObservation(availableRamBytes = 50L), 10L).pendingDownshift,
        )
        assertEquals(
            MemoryPressure.LOW,
            PerformanceEngine().reduce(initial, PerformanceObservation(availableRamBytes = 100L), 10L).pendingDownshift,
        )
        assertNull(
            PerformanceEngine().reduce(initial, PerformanceObservation(availableRamBytes = 150L), 10L).pendingDownshift,
        )
    }

    @Test
    fun `lowMemory observation is treated as critical even with plenty available RAM`() {
        val initial = engine.initial(facts, PerformanceProfile.AUTO)
        val reduced =
            engine.reduce(
                initial,
                PerformanceObservation(availableRamBytes = facts.totalRamBytes / 2L, lowMemory = true),
                1_000L,
            )
        assertEquals(MemoryPressure.CRITICAL, reduced.activePressure)
    }
}
