package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
