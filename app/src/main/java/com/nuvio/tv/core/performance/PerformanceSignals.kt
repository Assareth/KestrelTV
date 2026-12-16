package com.nuvio.tv.core.performance

import android.content.ComponentCallbacks2

data class DisplayFacts(
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val densityDpi: Int = 0,
) {
    companion object {
        val Unknown = DisplayFacts()
    }
}

data class DeviceFacts(
    val totalRamBytes: Long = 0L,
    val heapLimitBytes: Long = 0L,
    val memoryClassBytes: Long = 0L,
    val isLowRamDevice: Boolean? = null,
    val cpuCores: Int = 0,
    val sdkInt: Int = 0,
    val abis: List<String> = emptyList(),
    val display: DisplayFacts = DisplayFacts.Unknown,
)

enum class MemoryPressure {
    NONE,
    LOW,
    MODERATE,
    CRITICAL,
}

data class PerformanceObservation(
    val availableRamBytes: Long? = null,
    val lowMemory: Boolean = false,
    val memoryPressure: MemoryPressure = MemoryPressure.NONE,
)

object MemoryPressureMapper {
    fun fromTrimLevel(level: Int): MemoryPressure =
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> MemoryPressure.NONE
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> MemoryPressure.LOW
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> MemoryPressure.MODERATE
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> MemoryPressure.CRITICAL
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> MemoryPressure.LOW
            ComponentCallbacks2.TRIM_MEMORY_MODERATE -> MemoryPressure.MODERATE
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> MemoryPressure.CRITICAL
            else -> if (level <= 0) MemoryPressure.NONE else MemoryPressure.MODERATE
        }

    fun fromLowMemory(): MemoryPressure = MemoryPressure.CRITICAL
}
