package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.core.performance.DeviceFacts
import com.nuvio.tv.core.performance.DisplayFacts
import com.nuvio.tv.core.performance.MemoryPressure
import com.nuvio.tv.core.performance.PerformancePolicy
import com.nuvio.tv.core.performance.PerformancePolicyTable
import com.nuvio.tv.core.performance.PerformanceProfile
import com.nuvio.tv.core.performance.PerformanceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceProfileUiStateTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib
    private val highFacts =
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
    private val midFacts =
        DeviceFacts(
            totalRamBytes = 2L * gib,
            heapLimitBytes = 512L * mib,
            memoryClassBytes = 512L * mib,
            isLowRamDevice = false,
            cpuCores = 4,
            sdkInt = 30,
            abis = listOf("arm64-v8a"),
            display = DisplayFacts(3840, 2160, 320),
        )

    @Test
    fun `auto reports device tier as applied level without temporary reduction`() {
        val state = uiState(midFacts, PerformanceProfile.AUTO, MemoryPressure.NONE)

        assertEquals(PerformanceProfile.AUTO, state.selectedProfile)
        assertEquals(PerformanceTier.BALANCED, state.effectiveTier)
        assertEquals(PerformanceTier.BALANCED, state.deviceTier)
        assertFalse(state.temporaryReduction)
        assertFalse(state.deviceLimited)
    }

    @Test
    fun `auto with active memory pressure explains a temporary reduction`() {
        val state = uiState(midFacts, PerformanceProfile.AUTO, MemoryPressure.CRITICAL)

        assertEquals(PerformanceProfile.AUTO, state.selectedProfile)
        assertEquals(PerformanceTier.ULTRA_LITE, state.effectiveTier)
        assertEquals(MemoryPressure.CRITICAL, state.memoryPressure)
        assertTrue(state.temporaryReduction)
        assertFalse(state.deviceLimited)
    }

    @Test
    fun `explicit lower profile is shown separately from auto device level`() {
        val state = uiState(highFacts, PerformanceProfile.LITE, MemoryPressure.NONE)

        assertEquals(PerformanceProfile.LITE, state.selectedProfile)
        assertEquals(PerformanceTier.LITE, state.effectiveTier)
        assertEquals(PerformanceTier.PERFORMANCE, state.deviceTier)
        assertFalse(state.temporaryReduction)
        assertFalse(state.deviceLimited)
    }

    @Test
    fun `profile above device tier is marked as device limited`() {
        val state = uiState(midFacts, PerformanceProfile.PERFORMANCE, MemoryPressure.NONE)

        assertEquals(PerformanceProfile.PERFORMANCE, state.selectedProfile)
        assertEquals(PerformanceTier.BALANCED, state.effectiveTier)
        assertFalse(state.temporaryReduction)
        assertTrue(state.deviceLimited)
    }

    @Test
    fun `pressure below device cap is marked temporary even when selected profile is capped`() {
        val state = uiState(midFacts, PerformanceProfile.PERFORMANCE, MemoryPressure.CRITICAL)

        assertEquals(PerformanceProfile.PERFORMANCE, state.selectedProfile)
        assertEquals(PerformanceTier.ULTRA_LITE, state.effectiveTier)
        assertTrue(state.temporaryReduction)
        assertFalse(state.deviceLimited)
    }

    @Test
    fun `pressure that does not lower the applied tier is not explained as a reduction`() {
        val alreadyLowest = uiState(highFacts, PerformanceProfile.ULTRA_LITE, MemoryPressure.CRITICAL)
        assertFalse(alreadyLowest.temporaryReduction)

        val cappedByPressure = uiState(midFacts, PerformanceProfile.LITE, MemoryPressure.MODERATE)
        assertEquals(PerformanceTier.LITE, cappedByPressure.effectiveTier)
        assertFalse(cappedByPressure.temporaryReduction)
    }

    @Test
    fun `pressure that lowers selected explicit profile is temporary`() {
        val state = uiState(highFacts, PerformanceProfile.LITE, MemoryPressure.CRITICAL)

        assertEquals(PerformanceProfile.LITE, state.selectedProfile)
        assertEquals(PerformanceTier.ULTRA_LITE, state.effectiveTier)
        assertTrue(state.temporaryReduction)
        assertFalse(state.deviceLimited)
    }

    private fun uiState(
        facts: DeviceFacts,
        requested: PerformanceProfile,
        pressure: MemoryPressure,
    ): PerformanceProfileUiState = performanceProfileUiState(requested, policy(facts, requested, pressure))

    private fun policy(
        facts: DeviceFacts,
        requested: PerformanceProfile,
        pressure: MemoryPressure,
    ): PerformancePolicy =
        PerformancePolicyTable.buildPolicy(
            facts = facts,
            requestedProfile = requested,
            deviceTier = PerformancePolicyTable.deviceTier(facts),
            pressure = pressure,
        )
}
