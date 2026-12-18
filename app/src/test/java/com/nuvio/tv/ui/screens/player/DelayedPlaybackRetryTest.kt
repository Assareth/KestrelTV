package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import com.nuvio.tv.domain.model.Subtitle
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DelayedPlaybackRetryTest {
    private val player = mockk<ExoPlayer>(relaxed = true) {
        every { currentPosition } returns 5000L
        every { playWhenReady } returns true
        every { currentTracks } returns Tracks.EMPTY
        every { trackSelectionParameters } returns TrackSelectionParameters.DEFAULT
    }
    private val background = MutableStateFlow(false)
    private val uiState = MutableStateFlow(PlayerUiState(currentStreamName = "test"))
    private val gate = AfrPreflightGate()
    private val mediaFactory = mockk<PlayerMediaSourceFactory>(relaxed = true) {
        every {
            createMediaSource(
                context = any(),
                url = any(),
                headers = any(),
                subtitleConfigurations = any(),
                subtitleRoutes = any(),
                filename = any(),
                responseHeaders = any(),
                mimeTypeOverride = any(),
                audioDelayUsProvider = any(),
                mediaMetadata = any(),
                cacheKey = any()
            )
        } returns mockk<MediaSource>(relaxed = true)
    }
    private val appContext = mockk<Context>(relaxed = true)

    private var currentPlayer: ExoPlayer? = player
    private var paused = false
    private var enforceAutoplay = true
    private var url = "A"
    private var retry: Job? = null
    private var retryCount = 0
    private var startupCount = 0
    private var firstFrameRendered = true
    private var generation = 0L
    private var releaseOnBackground = false
    private var pendingCrashRecovery = false

    private val controller = mockk<PlayerRuntimeController>(relaxed = true) {
        every { context } returns appContext
        every { mediaSourceFactory } returns mediaFactory
        every { _uiState } returns this@DelayedPlaybackRetryTest.uiState
        every { errorRetryJob } answers { retry }
        every { errorRetryJob = any() } answers { retry = firstArg() }
        every { _exoPlayer } answers { currentPlayer }
        every { _exoPlayer = any() } answers { currentPlayer = firstArg() }
        every { currentStreamUrl } answers { url }
        every { currentHeaders } returns emptyMap()
        every { userPausedManually } answers { paused }
        every { userPausedManually = any() } answers { paused = firstArg() }
        every { shouldEnforceAutoplayOnFirstReady } answers { enforceAutoplay }
        every { shouldEnforceAutoplayOnFirstReady = any() } answers { enforceAutoplay = firstArg() }
        every { lifecycleBackground } returns background
        every { isInBackground } answers { background.value }
        every { isInBackground = any() } answers { background.value = firstArg() }
        every { releaseDecoderOnBackground } answers { releaseOnBackground }
        every { releaseDecoderOnBackground = any() } answers { releaseOnBackground = firstArg() }
        every { pendingBackgroundCrashRecovery } answers { pendingCrashRecovery }
        every { pendingBackgroundCrashRecovery = any() } answers { pendingCrashRecovery = firstArg() }
        every { afrPreflightGate } returns gate
        every { mediaSourceGeneration } answers { generation }
        every { mediaSourceGeneration = any() } answers { generation = firstArg() }
        every { errorRetryCount } answers { retryCount }
        every { errorRetryCount = any() } answers { retryCount = firstArg() }
        every { startupRetryCount } answers { startupCount }
        every { startupRetryCount = any() } answers { startupCount = firstArg() }
        every { hasRenderedFirstFrame } answers { firstFrameRendered }
        every { hasRenderedFirstFrame = any() } answers { firstFrameRendered = firstArg() }
    }

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } answers {
            val raw = firstArg<String>()
            val built = mockk<Uri>(relaxed = true) {
                every { this@mockk.toString() } returns "$raw?nuvio_type=subtitle"
            }
            val builder = mockk<Uri.Builder>(relaxed = true) {
                every { appendQueryParameter(any(), any()) } returns this
                every { build() } returns built
            }
            mockk(relaxed = true) {
                every { buildUpon() } returns builder
                every { this@mockk.toString() } returns raw
            }
        }
    }

    @After
    fun tearDown() {
        unmockkStatic(Uri::class)
        unmockkStatic("com.nuvio.tv.ui.screens.player.PlayerRuntimeControllerInitializationKt")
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
        currentPlayer = replacement
        advanceTimeBy(2000)
        verify(exactly = 0) { player.prepare(); replacement.prepare() }
    }

    @Test fun changedStreamOrRealReleaseCannotRetry() = runTest {
        every { controller.scope } returns this
        schedule()
        advanceTimeBy(500)
        url = "B"
        advanceTimeBy(2000)

        retryCount = 0
        schedule()
        advanceTimeBy(500)
        background.value = true
        advanceTimeBy(2000)
        controller.releasePlayer(flushPlaybackState = false)
        assertNull(retry)
        background.value = false
        runCurrent()
        verify(exactly = 0) { player.prepare() }
    }

    @Test fun startupAndSecondRetryRequireForegroundOnFullRebuild() = runTest {
        every { controller.scope } returns this
        mockkStatic("com.nuvio.tv.ui.screens.player.PlayerRuntimeControllerInitializationKt")
        every { controller.reinitializeCurrentStream(any(), any()) } returns Unit

        firstFrameRendered = false
        val error = PlaybackException("IO", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        assertTrue(controller.attemptStartupRecovery(error, "IO"))
        advanceTimeBy(500)
        background.value = true
        advanceTimeBy(2000)
        verify(exactly = 0) { controller.reinitializeCurrentStream(any(), any()) }

        paused = true
        background.value = false
        runCurrent()
        assertEquals(5000L, uiState.value.pendingSeekPosition)
        verify(exactly = 1) { controller.reinitializeCurrentStream(startPaused = true, requireForeground = true) }

        currentPlayer = player
        firstFrameRendered = true
        retryCount = 1
        paused = false
        uiState.value = uiState.value.copy(pendingSeekPosition = null)
        assertTrue(controller.attemptAutoRetry(error, "IO"))
        advanceTimeBy(500)
        background.value = true
        advanceTimeBy(2000)
        verify(exactly = 1) { controller.reinitializeCurrentStream(any(), any()) }

        background.value = false
        runCurrent()
        assertEquals(5000L, uiState.value.pendingSeekPosition)
        verify(exactly = 1) { controller.reinitializeCurrentStream(startPaused = false, requireForeground = true) }
    }

    @Test fun initializationPrepareGateWaitsForForegroundEvenWhenReleaseDecoderDisabled() = runTest {
        releaseOnBackground = false
        background.value = true
        paused = true
        enforceAutoplay = true
        val token = gate.token()
        val expectedGen = generation

        val gateJob = async {
            controller.awaitForegroundBeforePlayerPrepare(
                afrPreflightToken = token,
                expectedUrl = url,
                expectedGeneration = expectedGen,
                initialStartPaused = false,
                requireForeground = true
            )
        }
        runCurrent()
        assertFalse(gateJob.isCompleted)
        assertFalse(pendingCrashRecovery)

        background.value = false
        runCurrent()
        val result = gateJob.await()
        assertTrue(result.proceed)
        assertTrue(result.startPaused)
        assertTrue(paused)
        assertFalse(enforceAutoplay)
    }

    @Test fun initializationPrepareGateAbortsIfReleasedWhileWaitingInBackground() = runTest {
        every { controller.scope } returns this
        releaseOnBackground = false
        background.value = true
        val token = gate.token()
        val expectedGen = generation

        val gateJob = async {
            controller.awaitForegroundBeforePlayerPrepare(
                afrPreflightToken = token,
                expectedUrl = url,
                expectedGeneration = expectedGen,
                initialStartPaused = false,
                requireForeground = true
            )
        }
        runCurrent()
        assertFalse(gateJob.isCompleted)

        controller.releasePlayer(flushPlaybackState = false)
        background.value = false
        runCurrent()

        val result = gateJob.await()
        assertFalse(result.proceed)
    }

    @Test fun initializationPrepareGateDefersWhenReleaseDecoderOnBackgroundEnabled() = runTest {
        releaseOnBackground = true
        background.value = true
        val token = gate.token()

        val result = controller.awaitForegroundBeforePlayerPrepare(
            afrPreflightToken = token,
            expectedUrl = url,
            expectedGeneration = generation,
            initialStartPaused = false,
            requireForeground = true
        )
        assertFalse(result.proceed)
        assertTrue(pendingCrashRecovery)
    }

    @Test fun subtitleReloadOnSamePlayerAndUrlInvalidatesPendingRetry() = runTest {
        schedule()
        advanceTimeBy(500)
        val genBeforeReload = generation

        controller.attachAddonSubtitleViaMediaReload(
            Subtitle(
                id = "sub-1",
                url = "https://example.com/sub.srt",
                lang = "en",
                addonName = "OpenSubtitles",
                addonLogo = null
            )
        )
        assertEquals(genBeforeReload + 1L, generation)

        advanceTimeBy(2000)
        verify(exactly = 1) { player.prepare() }
        verify(exactly = 0) { player.seekTo(4999) }
    }

    @Test fun mediaSourceGenerationChangeAloneAbortsWaitingRetry() = runTest {
        schedule()
        advanceTimeBy(500)
        generation += 1L
        advanceTimeBy(2000)
        verify(exactly = 0) { player.prepare() }
    }
}
