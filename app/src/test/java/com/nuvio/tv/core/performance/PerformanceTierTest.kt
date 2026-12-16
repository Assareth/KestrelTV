package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceTierTest {
    private val mib = 1024L * 1024L
    private val gib = 1024L * mib

    private fun facts(
        totalRamBytes: Long = 4L * gib,
        heapLimitBytes: Long = 1024L * mib,
        memoryClassBytes: Long = 1024L * mib,
        isLowRamDevice: Boolean? = false,
        cpuCores: Int = 8,
        sdkInt: Int = 30,
        abis: List<String> = listOf("arm64-v8a"),
        display: DisplayFacts = DisplayFacts(3840, 2160, 320),
    ) = DeviceFacts(
        totalRamBytes = totalRamBytes,
        heapLimitBytes = heapLimitBytes,
        memoryClassBytes = memoryClassBytes,
        isLowRamDevice = isLowRamDevice,
        cpuCores = cpuCores,
        sdkInt = sdkInt,
        abis = abis,
        display = display,
    )

    @Test
    fun `strong multi-signal device resolves to PERFORMANCE`() {
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(facts()))
    }

    @Test
    fun `2 GB TV resolves to BALANCED`() {
        val twoGb =
            facts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
                cpuCores = 4,
                display = DisplayFacts(1920, 1080, 320),
            )
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(twoGb))
    }

    @Test
    fun `1 GB low-end 32-bit device resolves to ULTRA_LITE`() {
        val low =
            facts(
                totalRamBytes = 934_536L * 1024L,
                heapLimitBytes = 256L * mib,
                memoryClassBytes = 256L * mib,
                isLowRamDevice = true,
                cpuCores = 2,
                sdkInt = 24,
                abis = listOf("armeabi-v7a"),
                display = DisplayFacts(1280, 720, 213),
            )
        assertEquals(PerformanceTier.ULTRA_LITE, PerformancePolicyTable.deviceTier(low))
    }

    @Test
    fun `RAM alone cannot raise a device above ULTRA_LITE`() {
        val highRamOnly =
            DeviceFacts(
                totalRamBytes = 8L * gib,
                heapLimitBytes = 1024L * mib,
                memoryClassBytes = 1024L * mib,
                isLowRamDevice = false,
            )
        assertEquals(PerformanceTier.ULTRA_LITE, PerformancePolicyTable.deviceTier(highRamOnly))
    }

    @Test
    fun `low RAM alone does not force ULTRA_LITE when other signals are strong`() {
        val lowRamStrongOther =
            facts(
                totalRamBytes = 1L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
                isLowRamDevice = false,
                cpuCores = 8,
                sdkInt = 30,
                abis = listOf("arm64-v8a"),
                display = DisplayFacts(3840, 2160, 320),
            )
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(lowRamStrongOther))
    }

    @Test
    fun `isLowRamDevice caps strong hardware at LITE`() {
        val lowRamFlag = facts(isLowRamDevice = true)
        assertEquals(PerformanceTier.LITE, PerformancePolicyTable.deviceTier(lowRamFlag))
    }

    @Test
    fun `unknown values fall back conservatively`() {
        assertEquals(PerformanceTier.ULTRA_LITE, PerformancePolicyTable.deviceTier(DeviceFacts()))
        val unknownLowRam = facts(isLowRamDevice = null)
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(unknownLowRam))
    }

    @Test
    fun `unknown lowRam flag gives no memory credit`() {
        val unknownLowRam = facts(isLowRamDevice = null)
        val knownLowRam = facts(isLowRamDevice = false)
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(unknownLowRam))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(knownLowRam))
    }

    @Test
    fun `RAM boundary at 1_5 GiB changes memory points`() {
        val below =
            facts(
                totalRamBytes = 1536L * mib - 1L,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
                cpuCores = 8,
                display = DisplayFacts(3840, 2160, 320),
            )
        val exact = below.copy(totalRamBytes = 1536L * mib)
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(below))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(exact))
    }

    @Test
    fun `RAM boundary at 2_5 GiB changes memory points`() {
        val below =
            facts(
                totalRamBytes = 2560L * mib - 1L,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
                cpuCores = 8,
                display = DisplayFacts(1920, 1080, 320),
            )
        val exact = below.copy(totalRamBytes = 2560L * mib)
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(below))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(exact))
    }

    @Test
    fun `heap boundary at 256 and 512 MiB changes memory points`() {
        val base =
            facts(
                totalRamBytes = 4L * gib,
                heapLimitBytes = 255L * mib,
                memoryClassBytes = 255L * mib,
                cpuCores = 8,
                display = DisplayFacts(1920, 1080, 320),
            )
        val at256 = base.copy(heapLimitBytes = 256L * mib, memoryClassBytes = 256L * mib)
        val at512 = base.copy(heapLimitBytes = 512L * mib, memoryClassBytes = 512L * mib)
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(base))
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(at256))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(at512))
    }

    @Test
    fun `core boundary distinguishes 2 4 and 5 cores`() {
        val base =
            facts(
                totalRamBytes = 4L * gib,
                heapLimitBytes = 1024L * mib,
                memoryClassBytes = 1024L * mib,
                cpuCores = 2,
                sdkInt = 30,
                abis = listOf("arm64-v8a"),
                display = DisplayFacts(1920, 1080, 320),
            )
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(base))
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(base.copy(cpuCores = 4)))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(base.copy(cpuCores = 5)))
    }

    @Test
    fun `API ABI and display boundaries are conservative`() {
        val base =
            facts(
                totalRamBytes = 2L * gib,
                heapLimitBytes = 512L * mib,
                memoryClassBytes = 512L * mib,
                cpuCores = 4,
                sdkInt = 25,
                abis = listOf("armeabi-v7a"),
                display = DisplayFacts(1280, 720, 213),
            )
        assertEquals(PerformanceTier.ULTRA_LITE, PerformancePolicyTable.deviceTier(base))
        assertEquals(PerformanceTier.LITE, PerformancePolicyTable.deviceTier(base.copy(sdkInt = 26, abis = listOf("arm64-v8a"))))
        assertEquals(
            PerformanceTier.LITE,
            PerformancePolicyTable.deviceTier(base.copy(sdkInt = 26, abis = listOf("arm64-v8a"), display = DisplayFacts(1920, 1080, 320))),
        )
        assertEquals(
            PerformanceTier.BALANCED,
            PerformancePolicyTable.deviceTier(base.copy(sdkInt = 29, abis = listOf("arm64-v8a"), display = DisplayFacts(1920, 1080, 320))),
        )
    }

    @Test
    fun `display boundary distinguishes 720p 1080p and 4K`() {
        val base =
            facts(
                totalRamBytes = 4L * gib,
                heapLimitBytes = 1024L * mib,
                memoryClassBytes = 1024L * mib,
                cpuCores = 4,
                sdkInt = 30,
                abis = listOf("arm64-v8a"),
                display = DisplayFacts(1280, 720, 213),
            )
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(base))
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(base.copy(display = DisplayFacts(1920, 1080, 320))))
        assertEquals(PerformanceTier.PERFORMANCE, PerformancePolicyTable.deviceTier(base.copy(display = DisplayFacts(3840, 2160, 320))))
    }

    @Test
    fun `low memory class overrides high raw heap`() {
        val lowClass =
            facts(
                heapLimitBytes = 1024L * mib,
                memoryClassBytes = 128L * mib,
            )
        assertEquals(PerformanceTier.BALANCED, PerformancePolicyTable.deviceTier(lowClass))
    }
}
