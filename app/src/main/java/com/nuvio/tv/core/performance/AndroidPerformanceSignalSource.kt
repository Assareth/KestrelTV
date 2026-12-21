package com.nuvio.tv.core.performance

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Only a successful ActivityManager read can skip the facts probe, never a /proc fallback.
internal object PhysicalRam {
    @Volatile
    var activityManagerTotalBytes = 0L
}

@Singleton
class AndroidPerformanceSignalSource
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : PerformanceSignalSource,
        ComponentCallbacks2 {
        @Volatile
        private var listener: PerformanceSignalListener? = null

        @Volatile
        private var registered: Boolean = false

        override fun readDeviceFacts(): DeviceFacts {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            var totalRamBytes = PhysicalRam.activityManagerTotalBytes
            var isLowRamDevice: Boolean? = null
            var memoryClassBytes = 0L
            if (activityManager != null) {
                if (totalRamBytes <= 0L) {
                    val memoryInfo = ActivityManager.MemoryInfo()
                    runCatching {
                        activityManager.getMemoryInfo(memoryInfo)
                        totalRamBytes = memoryInfo.totalMem
                    }
                }
                isLowRamDevice = runCatching { activityManager.isLowRamDevice }.getOrNull()
                val usesLargeHeap =
                    runCatching {
                        (context.applicationInfo.flags and ApplicationInfo.FLAG_LARGE_HEAP) != 0
                    }.getOrDefault(false)
                val memoryClassMb =
                    runCatching {
                        if (usesLargeHeap) activityManager.largeMemoryClass else activityManager.memoryClass
                    }.getOrDefault(0)
                memoryClassBytes = memoryClassMb.coerceAtLeast(0).toLong() * BYTES_PER_MB
            }
            if (totalRamBytes <= 0L) {
                totalRamBytes = readProcMemInfoTotalBytes()
            }
            return DeviceFacts(
                totalRamBytes = totalRamBytes.coerceAtLeast(0L),
                heapLimitBytes = Runtime.getRuntime().maxMemory().coerceAtLeast(0L),
                memoryClassBytes = memoryClassBytes,
                isLowRamDevice = isLowRamDevice,
                cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(0),
                sdkInt = Build.VERSION.SDK_INT,
                abis = Build.SUPPORTED_ABIS.orEmpty().toList(),
                display = readDisplayFacts(),
            )
        }

        override fun readMemorySnapshot(): MemorySnapshot {
            val activityManager =
                context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    ?: return MemorySnapshot(totalRamBytes = readProcMemInfoTotalBytes())
            val memoryInfo = ActivityManager.MemoryInfo()
            return runCatching {
                activityManager.getMemoryInfo(memoryInfo)
                MemorySnapshot(
                    totalRamBytes = if (memoryInfo.totalMem > 0L) memoryInfo.totalMem else readProcMemInfoTotalBytes(),
                    availableRamBytes = memoryInfo.availMem.takeIf { it > 0L },
                    lowMemory = memoryInfo.lowMemory,
                )
            }.getOrElse {
                MemorySnapshot(totalRamBytes = readProcMemInfoTotalBytes())
            }
        }

        override fun register(listener: PerformanceSignalListener) {
            this.listener = listener
            if (registered) return
            val application = context.applicationContext ?: context
            runCatching { application.registerComponentCallbacks(this) }
                .onSuccess { registered = true }
        }

        override fun unregister() {
            listener = null
            if (!registered) return
            val application = context.applicationContext ?: context
            runCatching { application.unregisterComponentCallbacks(this) }
            registered = false
        }

        override fun onTrimMemory(level: Int) {
            val pressure = MemoryPressureMapper.fromTrimLevel(level)
            if (pressure == MemoryPressure.NONE) return
            listener?.onMemoryPressure(pressure)
        }

        override fun onLowMemory() {
            listener?.onMemoryPressure(MemoryPressureMapper.fromLowMemory())
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        private fun readDisplayFacts(): DisplayFacts {
            val metrics = context.resources?.displayMetrics ?: return DisplayFacts.Unknown
            if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) return DisplayFacts.Unknown
            return DisplayFacts(
                widthPx = metrics.widthPixels,
                heightPx = metrics.heightPixels,
                densityDpi = metrics.densityDpi,
            )
        }

        private fun readProcMemInfoTotalBytes(): Long =
            runCatching {
                File("/proc/meminfo").useLines { lines ->
                    val firstLine = lines.firstOrNull() ?: return@useLines 0L
                    val kilobytes = firstLine.filter { it.isDigit() }.toLongOrNull() ?: return@useLines 0L
                    kilobytes * 1024L
                }
            }.getOrDefault(0L)

        private companion object {
            const val BYTES_PER_MB = 1024L * 1024L
        }
    }

class HandlerPerformanceDeadlineScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : PerformanceDeadlineScheduler {
    override fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): PerformanceScheduled {
        val runnable = Runnable { action() }
        handler.postDelayed(runnable, delayMs.coerceAtLeast(0L))
        return PerformanceScheduled { handler.removeCallbacks(runnable) }
    }
}
