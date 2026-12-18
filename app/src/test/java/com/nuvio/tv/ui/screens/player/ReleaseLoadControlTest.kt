package com.nuvio.tv.ui.screens.player

import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ReleaseLoadControlTest {
    private val a = mockk<DefaultAllocator>()
    private val b = mockk<DefaultAllocator>()
    private val loadControl = mockk<DefaultLoadControl> { every { allocator } returns a }
    private val controller =
        mockk<PlayerRuntimeController>(relaxed = true) {
            every { _loadControl } returns loadControl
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
}
