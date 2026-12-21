package com.nuvio.tv.ui.screens.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

private const val MIB = 1024 * 1024
internal const val TARGET_BYTES = 72 * MIB
internal const val RECOVERY_LIMIT_BYTES = 128 * MIB
internal const val STARVATION_THRESHOLD_US = 1_000_000L

@UnstableApi
internal class LowRamLoadControl(
    allocator: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
    maxHeapBytes: Long = Runtime.getRuntime().maxMemory(),
    private val targetBytes: Int = (maxHeapBytes / 4).coerceIn(40L * MIB, TARGET_BYTES.toLong()).toInt()
) : DefaultLoadControl(
    allocator,
    /* minBufferMs = */ 15_000,
    /* maxBufferMs = */ 25_000,
    /* bufferForPlaybackMs = */ 2_000,
    /* bufferForPlaybackAfterRebufferMs = */ 4_000,
    targetBytes,
    /* prioritizeTimeOverSizeThresholds = */ false,
    /* backBufferDurationMs = */ 0,
    /* retainBackBufferFromKeyframe = */ false
) {
    // Leave room for the rest of the app on devices with a smaller Java heap.
    private val recoveryLimitBytes = (maxHeapBytes / 3)
        .coerceIn(targetBytes.toLong(), RECOVERY_LIMIT_BYTES.toLong()).toInt()
    private var recovering = false
    var onStarved: (() -> Unit)? = null

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        // A remux can fill the allocator before all renderers have playable samples.
        // Allow forward progress only below Media3's starvation threshold. Keep the
        // normal byte target for shouldStartPlayback and for trimming the allocator.
        if (parameters.bufferedDurationUs < STARVATION_THRESHOLD_US || recovering) {
            val bytes = allocator.totalBytesAllocated
            val recover = parameters.bufferedDurationUs < STARVATION_THRESHOLD_US &&
                bytes in targetBytes until recoveryLimitBytes
            if (recover != recovering) {
                recovering = recover
                if (recover && parameters.bufferedDurationUs == 0L) onStarved?.invoke()
                android.util.Log.d("LowRamLoadControl", "recovering=$recover bytes=$bytes bufferedUs=${parameters.bufferedDurationUs}")
            }
            if (recover) return true
        }
        return super.shouldContinueLoading(parameters)
    }
}
