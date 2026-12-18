package com.nuvio.tv.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable

@Immutable
data class NuvioMotionDurations(
    val instant: Int,
    val quick: Int,
    val fast: Int,
    val medium: Int,
    val slow: Int,
    val overlay: Int,
    val sidebarLabelIn: Int,
    val sidebarLabelOut: Int,
    val sidebarPanelIn: Int,
    val sidebarPanelOut: Int,
    val sidebarBloomOut: Int,
    val sidebarEnter: Int,
    val sidebarExit: Int,
    val hero: Int,
    val shimmer: Int
)

@Immutable
data class NuvioMotionEasings(
    val standard: Easing,
    val emphasized: Easing,
    val decelerate: Easing,
    val accelerate: Easing
)

@Immutable
data class NuvioMotionTokens(
    val durations: NuvioMotionDurations,
    val easings: NuvioMotionEasings,
    val focusScale: Float,
    val selectedScale: Float,
    val pressedScale: Float,
    val reducedMotionScale: Float
)

@Immutable
data class NuvioFocusTokens(
    val scale: Float,
    val subtleScale: Float,
    val pressedScale: Float,
    val disabledScale: Float,
    val scrollViewportTarget: Float,
    val longPressInitialDelayMillis: Long,
    val longPressRepeatMillis: Long
)

object NuvioMotion {
    val tokens = NuvioMotionTokens(
        durations = NuvioMotionDurations(
            instant = 0,
            quick = 0,
            fast = 0,
            medium = 0,
            slow = 0,
            overlay = 0,
            sidebarLabelIn = 0,
            sidebarLabelOut = 0,
            sidebarPanelIn = 0,
            sidebarPanelOut = 0,
            sidebarBloomOut = 0,
            sidebarEnter = 0,
            sidebarExit = 0,
            hero = 0,
            shimmer = 0
        ),
        easings = NuvioMotionEasings(
            standard = FastOutSlowInEasing,
            emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f),
            decelerate = LinearOutSlowInEasing,
            accelerate = CubicBezierEasing(0.4f, 0f, 1f, 1f)
        ),
        focusScale = 1f,
        selectedScale = 1f,
        pressedScale = 1f,
        reducedMotionScale = 1f
    )

    fun <T> quickTween(): TweenSpec<T> = tween(0)

    fun <T> focusTween(): TweenSpec<T> = tween(0)

    fun <T> mediumTween(): TweenSpec<T> = tween(0)

    fun <T> slowTween(): TweenSpec<T> = tween(0)

    fun <T> focusSpring(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

object NuvioFocus {
    val tokens = NuvioFocusTokens(
        scale = 1f,
        subtleScale = 1f,
        pressedScale = 1f,
        disabledScale = 1f,
        scrollViewportTarget = 0.42f,
        longPressInitialDelayMillis = 360L,
        longPressRepeatMillis = 72L
    )
}
