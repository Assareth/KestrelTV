package com.nuvio.tv.ui.screens.home

import org.junit.Assert.*
import org.junit.Test

class CollectionHeroPlaybackTest {
    @Test fun downgradeStopsCurrentVideoUntilAnotherFocus() {
        val playback = CollectionHeroPlayback()
        val key = "folder::1::video"
        assertTrue(playback.canPlay(key, true))
        assertFalse(playback.canPlay(key, false))
        playback.onPolicyChanged(key, false)
        playback.onPolicyChanged(key, true)
        assertFalse(playback.canPlay(key, true))
        assertTrue(playback.canPlay("folder::2::video", true))
        assertFalse(playback.canPlay(null, true))
    }
}
