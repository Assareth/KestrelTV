package com.nuvio.tv.ui.screens.player

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkConstructor
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DelayedMatroskaAudioTest {
    private val player = mockk<ExoPlayer>()
    private var parameters = TrackSelectionParameters.DEFAULT
    private lateinit var listener: DelayedMatroskaAudio

    @Before fun setup() {
        mockkConstructor(Handler::class)
        every { anyConstructed<Handler>().post(any()) } answers {
            firstArg<Runnable>().run()
            true
        }
        val audio = Format.Builder().setId("2").setSampleMimeType("audio/vnd.dts").build()
        val group = Tracks.Group(TrackGroup(audio), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
        every { player.currentTracks } returns Tracks(listOf(group))
        every { player.playbackState } returns Player.STATE_BUFFERING
        every { player.currentPosition } returns 0L
        every { player.trackSelectionParameters } answers { parameters }
        every { player.trackSelectionParameters = any() } answers { parameters = firstArg() }
        listener = DelayedMatroskaAudio { player }
    }

    @After fun tearDown() = unmockkConstructor(Handler::class)

    @Test fun onlySelectedAudioEndsVideoOnlyIntro() {
        listener.onFirstSample(C.TRACK_TYPE_VIDEO, 1, 0)
        listener.onStarved()
        assertTrue(C.TRACK_TYPE_AUDIO in parameters.disabledTrackTypes)
        listener.onFirstSample(C.TRACK_TYPE_AUDIO, 3, 5_000_000)
        assertTrue(C.TRACK_TYPE_AUDIO in parameters.disabledTrackTypes)
        listener.onFirstSample(C.TRACK_TYPE_AUDIO, 2, 20_000_000)
        assertFalse(C.TRACK_TYPE_AUDIO in parameters.disabledTrackTypes)
    }

    @Test fun noInterventionWithoutVideoOrWithAudioAlreadyPresent() {
        listener.onStarved()
        assertFalse(C.TRACK_TYPE_AUDIO in parameters.disabledTrackTypes)
        listener.onFirstSample(C.TRACK_TYPE_VIDEO, 1, 0)
        listener.onFirstSample(C.TRACK_TYPE_AUDIO, 2, 0)
        listener.onStarved()
        assertFalse(C.TRACK_TYPE_AUDIO in parameters.disabledTrackTypes)
    }
}
