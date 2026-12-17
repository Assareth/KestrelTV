package com.nuvio.tv.ui.screens.detail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerBackPressTest {
    @Test
    fun `back from full-screen trailer continues in background when play in background is on`() {
        assertTrue(
            shouldContinueTrailerInBackgroundOnBack(
                isTrailerPlaying = true,
                autoplayEnabled = true,
                playInBackground = true
            )
        )
    }

    @Test
    fun `back from full-screen trailer stops when play in background is off`() {
        assertFalse(
            shouldContinueTrailerInBackgroundOnBack(
                isTrailerPlaying = true,
                autoplayEnabled = true,
                playInBackground = false
            )
        )
    }

    @Test
    fun `back from full-screen trailer stops when autoplay is off`() {
        // Play in background is only offered under autoplay, so a stale value is ignored.
        assertFalse(
            shouldContinueTrailerInBackgroundOnBack(
                isTrailerPlaying = true,
                autoplayEnabled = false,
                playInBackground = true
            )
        )
    }

    @Test
    fun `back does nothing to background playback when no full-screen trailer is showing`() {
        assertFalse(
            shouldContinueTrailerInBackgroundOnBack(
                isTrailerPlaying = false,
                autoplayEnabled = true,
                playInBackground = true
            )
        )
    }

    @Test
    fun `automatic trailer starts only when preference and policy allow it`() {
        assertTrue(
            shouldAutoStartTrailer(
                autoplayEnabled = true,
                autoTrailerPolicyAllowed = true,
                trailerUrl = "https://example.com/trailer.mp4",
                isTrailerPlaying = false,
                isBackgroundTrailerPlaying = false,
                hasPlayed = false,
                isPlayButtonFocused = true,
            )
        )
        assertFalse(
            shouldAutoStartTrailer(
                autoplayEnabled = true,
                autoTrailerPolicyAllowed = false,
                trailerUrl = "https://example.com/trailer.mp4",
                isTrailerPlaying = false,
                isBackgroundTrailerPlaying = false,
                hasPlayed = false,
                isPlayButtonFocused = true,
            )
        )
        assertFalse(
            shouldAutoStartTrailer(
                autoplayEnabled = false,
                autoTrailerPolicyAllowed = true,
                trailerUrl = "https://example.com/trailer.mp4",
                isTrailerPlaying = false,
                isBackgroundTrailerPlaying = false,
                hasPlayed = false,
                isPlayButtonFocused = true,
            )
        )
    }

    @Test
    fun `policy downgrade stops only automatic trailer playback`() {
        assertFalse(shouldStopAutoTrailerOnPolicyDowngrade(false, false, true, manualTrailer = true))
        assertTrue(
            shouldStopAutoTrailerOnPolicyDowngrade(
                isTrailerPlaying = true,
                showControls = false,
                isBackgroundTrailerPlaying = false,
            )
        )
        assertTrue(
            shouldStopAutoTrailerOnPolicyDowngrade(
                isTrailerPlaying = false,
                showControls = false,
                isBackgroundTrailerPlaying = true,
            )
        )
        assertFalse(
            shouldStopAutoTrailerOnPolicyDowngrade(
                isTrailerPlaying = true,
                showControls = true,
                isBackgroundTrailerPlaying = false,
            )
        )
    }
}

