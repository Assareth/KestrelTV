package com.nuvio.tv.core.performance

data class MemorySnapshot(
    val totalRamBytes: Long = 0L,
    val availableRamBytes: Long? = null,
    val lowMemory: Boolean = false,
)

fun interface PerformanceClock {
    fun nowMs(): Long
}

fun interface PerformanceScheduled {
    fun cancel()
}

fun interface PerformanceDeadlineScheduler {
    fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): PerformanceScheduled
}

fun interface PerformanceSignalListener {
    fun onMemoryPressure(pressure: MemoryPressure)
}

interface PerformanceSignalSource {
    fun readDeviceFacts(): DeviceFacts

    fun readMemorySnapshot(): MemorySnapshot

    fun register(listener: PerformanceSignalListener)

    fun unregister()
}

fun interface PerformanceImageCacheApplier {
    fun apply(budget: ImageBudget)
}
