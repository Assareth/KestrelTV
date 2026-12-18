package com.nuvio.tv.core.performance

import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals

internal class ResultCacheRuntimeFixture {
    private val facts =
        DeviceFacts(
            totalRamBytes = 4L shl 30,
            heapLimitBytes = 1L shl 30,
            memoryClassBytes = 1L shl 30,
            isLowRamDevice = false,
            cpuCores = 8,
            sdkInt = 30,
            abis = listOf("arm64-v8a"),
            display = DisplayFacts(3840, 2160, 320),
        )

    private val signals = PerformanceRuntimeTest.FakeSignalSource(
        facts, MemorySnapshot(totalRamBytes = facts.totalRamBytes, availableRamBytes = facts.totalRamBytes / 2L)
    )
    private val clock = PerformanceRuntimeTest.FakeClock()
    private val scheduler = PerformanceRuntimeTest.FakeScheduler(clock)
    private val runtime = PerformanceRuntime(
        preferences = mockk { every { read() } returns PerformanceProfile.AUTO },
        signalSource = signals,
        imageCacheApplier = PerformanceRuntimeTest.FakeApplier(),
        clock = clock,
        scheduler = scheduler,
    ).apply { start() }
    val caches = runtime.resultCaches

    fun critical() {
        signals.emit(MemoryPressure.CRITICAL)
        assertEquals(MemoryPressure.CRITICAL, runtime.effectivePolicy.value.memoryPressure)
    }

    fun recover() {
        clock.now = scheduler.activeJobs().single().dueAtMs
        scheduler.fireDue()
        assertEquals(MemoryPressure.NONE, runtime.effectivePolicy.value.memoryPressure)
    }
}
