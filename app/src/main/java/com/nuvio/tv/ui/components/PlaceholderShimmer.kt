package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color

@Composable
fun rememberPlaceholderShimmerOffsetState(label: String): State<Float> =
    remember(label) { mutableFloatStateOf(0f) }

@Suppress("UNUSED_PARAMETER")
fun Modifier.placeholderCardShimmer(
    shimmerOffsetState: State<Float>,
    backgroundColor: Color? = null
): Modifier = if (backgroundColor == null) {
    this
} else {
    drawWithCache {
        onDrawBehind {
            drawRect(color = backgroundColor)
        }
    }
}
