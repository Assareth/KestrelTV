package com.nuvio.tv.ui.screens.player

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.Log
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowRamLoadControlTest {
    private val allocator = mockk<DefaultAllocator>(relaxed = true)
    private val control = LowRamLoadControl(allocator, 384L * 1024 * 1024).apply { onPrepared(PlayerId.UNSET) }

    private fun parameters(bufferedUs: Long, rebuffering: Boolean = false) =
        LoadControl.Parameters(
            PlayerId.UNSET, Timeline.EMPTY, MediaSource.MediaPeriodId(Any()),
            0L, bufferedUs, 1f, true, rebuffering, C.TIME_UNSET, C.TIME_UNSET
        )

    @Test fun lowRamDoesNotRetainPreviousGop() {
        assertEquals(0L, control.getBackBufferDurationUs(PlayerId.UNSET))
        assertFalse(control.retainBackBufferFromKeyframe(PlayerId.UNSET))
    }

    @Test fun smallerHeapLimitsRecoveryToOneThird() {
        val smaller = LowRamLoadControl(allocator, 192L * 1024 * 1024).apply { onPrepared(PlayerId.UNSET) }
        every { allocator.totalBytesAllocated } returns 48 * 1024 * 1024
        assertFalse(smaller.shouldContinueLoading(parameters(STARVATION_THRESHOLD_US)))
        assertTrue(smaller.shouldContinueLoading(parameters(0)))
        every { allocator.totalBytesAllocated } returns 64 * 1024 * 1024
        mockkStatic(Log::class) {
            every { Log.w(any(), any<String>()) } returns Unit
            assertFalse(smaller.shouldContinueLoading(parameters(0)))
        }
    }

    @Test fun normalLoadingStopsAtTargetWhenNotStarved() {
        every { allocator.totalBytesAllocated } returns TARGET_BYTES
        assertFalse(control.shouldContinueLoading(parameters(STARVATION_THRESHOLD_US)))
        assertFalse(control.shouldContinueLoading(parameters(2_000_000)))
    }

    @Test fun highBitrateRemuxCanLoadPastTargetUntilPlayable() {
        every { allocator.totalBytesAllocated } returns TARGET_BYTES
        assertTrue(control.shouldContinueLoading(parameters(0)))
        assertTrue(control.shouldContinueLoading(parameters(STARVATION_THRESHOLD_US - 1, rebuffering = true)))
        assertFalse(control.shouldContinueLoading(parameters(STARVATION_THRESHOLD_US)))
        assertTrue(control.shouldStartPlayback(parameters(STARVATION_THRESHOLD_US)))
    }

    @Test fun starvationCannotOverrideRecoveryLimit() {
        every { allocator.totalBytesAllocated } returns RECOVERY_LIMIT_BYTES - 1
        assertTrue(control.shouldContinueLoading(parameters(0)))
        every { allocator.totalBytesAllocated } returns RECOVERY_LIMIT_BYTES
        // The JVM Android stub returns null when Media3 formats its warning.
        mockkStatic(Log::class) {
            every { Log.w(any(), any<String>()) } returns Unit
            assertFalse(control.shouldContinueLoading(parameters(0)))
        }
    }

    @Test fun belowTargetPreservesNormalStartupAndRebufferThresholds() {
        every { allocator.totalBytesAllocated } returns 32 * 1024 * 1024
        assertTrue(control.shouldContinueLoading(parameters(1_000_000)))
        assertFalse(control.shouldStartPlayback(parameters(1_999_999)))
        assertTrue(control.shouldStartPlayback(parameters(2_000_000)))
        assertFalse(control.shouldStartPlayback(parameters(2_000_000, rebuffering = true)))
        assertTrue(control.shouldStartPlayback(parameters(4_000_000, rebuffering = true)))
    }
}
