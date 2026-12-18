package com.nuvio.tv.ui.screens.player

import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ReleaseLoadControlTest {
    private val a = mockk<DefaultAllocator>()
    private val b = mockk<DefaultAllocator>()
    private val loadControl = mockk<DefaultLoadControl> { every { allocator } returns a }
    private var currentLoadControl: DefaultLoadControl? = loadControl
    private var generation = 0L
    private val gate = AfrPreflightGate()
    private val controller =
        mockk<PlayerRuntimeController>(relaxed = true) {
            every { _uiState } returns MutableStateFlow(PlayerUiState())
            every { _exoPlayer } returns null
            every { _loadControl } answers { currentLoadControl }
            every { _loadControl = any() } answers { currentLoadControl = firstArg() }
            every { afrPreflightGate } returns gate
            every { mediaSourceGeneration } answers { generation }
            every { mediaSourceGeneration = any() } answers { generation = firstArg() }
        }

    @After fun reset() {
        NuvioExoPlayerPerformanceHelper.liveAllocator = null
    }

    @Test fun earlyReleaseClearsOwnedAllocator() {
        NuvioExoPlayerPerformanceHelper.liveAllocator = a
        controller.releaseLoadControl()
        verify { controller._loadControl = null }
        assertNull(NuvioExoPlayerPerformanceHelper.liveAllocator)
    }

    @Test fun olderReleaseDoesNotClearReplacement() {
        NuvioExoPlayerPerformanceHelper.liveAllocator = a
        NuvioExoPlayerPerformanceHelper.liveAllocator = b
        controller.releaseLoadControl()
        assertSame(b, NuvioExoPlayerPerformanceHelper.liveAllocator)
    }

    @Test fun releasePlayerClearsOwnedLiveAllocator() {
        NuvioExoPlayerPerformanceHelper.liveAllocator = a
        controller.releasePlayer(flushPlaybackState = false)
        assertNull(currentLoadControl)
        assertNull(NuvioExoPlayerPerformanceHelper.liveAllocator)
    }

    @Test fun releasePlayerDoesNotClearReplacementLiveAllocator() {
        NuvioExoPlayerPerformanceHelper.liveAllocator = a
        NuvioExoPlayerPerformanceHelper.liveAllocator = b
        controller.releasePlayer(flushPlaybackState = false)
        assertNull(currentLoadControl)
        assertSame(b, NuvioExoPlayerPerformanceHelper.liveAllocator)
    }
}
