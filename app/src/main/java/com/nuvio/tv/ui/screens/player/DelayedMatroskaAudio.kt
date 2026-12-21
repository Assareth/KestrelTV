package com.nuvio.tv.ui.screens.player

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.nuvio.tv.core.player.dvmkv.MatroskaExtractor

// Some remuxes have a video-only intro longer than the entire forward buffer.
// Let video drain while the selected audio track has no samples. The extractor
// keeps reading all tracks, including those currently disabled in Media3.
internal class DelayedMatroskaAudio(
    private val currentPlayer: () -> ExoPlayer?
) : MatroskaExtractor.FirstSampleListener {
    private val main = Handler(Looper.getMainLooper())
    private val audioTracks = mutableSetOf<Int>()
    private var videoStarted = false
    private var waitingFor: Int? = null

    override fun onFirstSample(type: Int, number: Int, timeUs: Long) {
        main.post {
            Log.d("LowRamLoadControl", "first sample type=$type track=$number timeUs=$timeUs")
            if (type == C.TRACK_TYPE_VIDEO) videoStarted = true
            if (type != C.TRACK_TYPE_AUDIO) return@post
            audioTracks.add(number)
            if (waitingFor != number) return@post
            waitingFor = null
            currentPlayer()?.setAudioDisabled(false)
        }
    }

    fun onStarved() {
        main.post {
            val player = currentPlayer() ?: return@post
            if (!videoStarted || waitingFor != null || player.playbackState != Player.STATE_BUFFERING ||
                player.currentPosition > 0L
            ) return@post
            val group = player.currentTracks.groups.firstOrNull {
                it.type == C.TRACK_TYPE_AUDIO && it.isSelected
            } ?: return@post
            val index = (0 until group.length).firstOrNull(group::isTrackSelected) ?: return@post
            val id = group.getTrackFormat(index).id?.toIntOrNull() ?: return@post
            if (id in audioTracks) return@post
            Log.d("LowRamLoadControl", "waiting for audio track=$id")
            waitingFor = id
            player.setAudioDisabled(true)
        }
    }

    private fun ExoPlayer.setAudioDisabled(disabled: Boolean) {
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, disabled)
            .build()
    }
}
