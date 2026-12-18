package com.nuvio.tv.ui.screens.player

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DelayedPlaybackRetryTest {
    private val player = mockk<ExoPlayer>(relaxed = true) { every { currentPosition } returns 5000L }
    private val background = MutableStateFlow(false)
    private var paused = false
    private var url = "A"
    private var retry: Job? = null
    private val controller = mockk<PlayerRuntimeController>(relaxed = true) {
        every { _uiState } returns MutableStateFlow(PlayerUiState(currentStreamName = "test"))
        every { errorRetryJob } answers { retry }
        every { errorRetryJob = any() } answers { retry = firstArg() }
        every { _exoPlayer } returns player
        every { currentStreamUrl } answers { url }
        every { userPausedManually } answers { paused }
        every { lifecycleBackground } returns background
    }

    private fun TestScope.schedule() {
        every { controller.scope } returns this
        val error = PlaybackException("IO", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        assertTrue(controller.attemptAutoRetry(error, "IO"))
    }

    @Test fun waitsForResumeAndRestoresPositionPausedOnlyOnce() = runTest {
        schedule()
        advanceTimeBy(500)
        paused = true
        background.value = true
        advanceTimeBy(2000)
        verify(exactly = 0) { player.prepare(); player.playWhenReady = true }
        background.value = false
        runCurrent()
        verifyOrder { player.seekTo(4999); player.prepare(); player.playWhenReady = false }
        background.value = true
        background.value = false
        runCurrent()
        verify(exactly = 1) { player.prepare() }
    }

    @Test fun quickResumeUsesCurrentPause() = runTest {
        schedule()
        advanceTimeBy(500)
        background.value = true
        paused = true
        background.value = false
        advanceTimeBy(1001)
        verify { player.playWhenReady = false }
    }

    @Test fun replacedPlayerWithSameUrlCannotRetry() = runTest {
        schedule()
        advanceTimeBy(500)
        val replacement = mockk<ExoPlayer>(relaxed = true)
        every { controller._exoPlayer } returns replacement
        advanceTimeBy(2000)
        verify(exactly = 0) { player.prepare(); replacement.prepare() }
    }

    @Test fun changedStreamOrCancelledReleaseCannotRetry() = runTest {
        schedule()
        advanceTimeBy(500)
        url = "B"
        advanceTimeBy(2000)
        schedule()
        advanceTimeBy(500)
        background.value = true
        advanceTimeBy(2000)
        retry?.cancel()
        background.value = false
        runCurrent()
        verify(exactly = 0) { player.prepare() }
    }
}
