package com.nuvio.tv.core.performance

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

private val testMib = 1024L * 1024L
private val testGib = 1024L * testMib

private val fullTestFacts =
    DeviceFacts(
        totalRamBytes = 4L * testGib,
        heapLimitBytes = 1024L * testMib,
        memoryClassBytes = 1024L * testMib,
        isLowRamDevice = false,
        cpuCores = 8,
        sdkInt = 30,
        abis = listOf("arm64-v8a"),
        display = DisplayFacts(3840, 2160, 320),
    )

fun fullPerformancePolicy(): PerformancePolicy =
    PerformancePolicyTable.buildPolicy(
        facts = fullTestFacts,
        requestedProfile = PerformanceProfile.AUTO,
        deviceTier = PerformancePolicyTable.deviceTier(fullTestFacts),
        pressure = MemoryPressure.NONE,
    )

fun testPerformanceRuntime(policy: PerformancePolicy = fullPerformancePolicy()): PerformanceRuntime {
    val runtime = mockk<PerformanceRuntime>(relaxed = true)
    every { runtime.effectivePolicy } returns MutableStateFlow(policy)
    every { runtime.selectedProfile } returns MutableStateFlow(policy.requestedProfile)
    return runtime
}
