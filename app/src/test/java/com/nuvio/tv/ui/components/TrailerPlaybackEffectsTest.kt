package com.nuvio.tv.ui.components

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verifyOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrailerPlaybackEffectsTest {
    @Test fun muteOnlyPreservesPreparedSourceAndPosition() =
        runTest {
            val recomposer = Recomposer(coroutineContext)
            val composition =
                Composition(
                    object : AbstractApplier<Unit>(Unit) {
                        override fun insertTopDown(
                            index: Int,
                            instance: Unit,
                        ) = Unit

                        override fun insertBottomUp(
                            index: Int,
                            instance: Unit,
                        ) = Unit

                        override fun move(
                            from: Int,
                            to: Int,
                            count: Int,
                        ) = Unit

                        override fun remove(
                            index: Int,
                            count: Int,
                        ) = Unit

                        override fun onClear() = Unit
                    },
                    recomposer,
                )
            val player = mockk<ExoPlayer>(relaxed = true)
            var position = 0L
            var prepares = 0
            every { player.prepare() } answers {
                position = 0
                prepares++
                Unit
            }

            fun render(
                muted: Boolean,
                url: String,
            ) {
                composition.setContent {
                    TrailerPlaybackEffects(player, muted, true, url, null) { player.prepare() }
                }
                runCurrent()
            }
            try {
                render(false, "A")
                position = 5000
                render(true, "A")
                render(false, "A")
                verifyOrder {
                    player.volume = 1f
                    player.volume = 0f
                    player.volume = 1f
                }
                assertEquals(1, prepares)
                assertEquals(5000, position)
                render(false, "B")
                assertEquals(2, prepares)
            } finally {
                composition.dispose()
                recomposer.cancel()
            }
        }
}
