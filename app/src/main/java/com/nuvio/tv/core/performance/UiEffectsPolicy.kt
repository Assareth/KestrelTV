package com.nuvio.tv.core.performance

enum class SpoilerMaskMode {
    NONE,
    BLUR,
    OPAQUE,
}

data class UiEffectsPolicy(
    val effectLevel: EffectLevel = EffectLevel.FULL,
    val blurAllowed: Boolean = true,
    val focusEffectsAllowed: Boolean = true,
    val autoTrailerAllowed: Boolean = true,
    val prefetchAheadItems: Int = 1,
    val nestedPrefetchItemCount: Int = 2,
    val adjacentRowPrefetchAllowed: Boolean = true,
) {
    val artworkSamplingAllowed: Boolean get() = effectLevel == EffectLevel.FULL
    val speculativePrefetchEnabled: Boolean get() = prefetchAheadItems > 0
    val recommendationPrefetchAllowed: Boolean get() = speculativePrefetchEnabled && effectLevel == EffectLevel.FULL
    val panelBlurScale: Float
        get() =
            when (effectLevel) {
                EffectLevel.OFF -> 0f
                EffectLevel.REDUCED -> 0.67f
                EffectLevel.FULL -> 1f
            }

    fun autoTrailerEnabled(preference: Boolean): Boolean = preference && autoTrailerAllowed

    fun acceptsTrailerPreview(
        preference: Boolean,
        itemId: String,
        activeItemId: String?,
        requestVersion: Long,
        activeVersion: Long,
    ): Boolean = autoTrailerEnabled(preference) && itemId == activeItemId && requestVersion == activeVersion

    fun effectiveBlurEnabled(
        preference: Boolean,
        platformSupported: Boolean,
    ): Boolean = preference && platformSupported && blurAllowed

    fun spoilerMaskMode(preferenceActive: Boolean): SpoilerMaskMode =
        when {
            !preferenceActive -> SpoilerMaskMode.NONE
            blurAllowed -> SpoilerMaskMode.BLUR
            else -> SpoilerMaskMode.OPAQUE
        }

    companion object {
        val Unrestricted = UiEffectsPolicy()
    }
}

/**
 * Keeps automatic trailer requests suppressed across a policy recovery: while autoplay is off the
 * current focus target is recorded as already handled, so re-enabling does not start it without
 * a new focus interaction. Once the focus key differs, the request is allowed again (null).
 */
fun nextTrailerFocusKeyAfterPolicyChange(
    currentFocusKey: String?,
    lastRequestedFocusKey: String?,
    autoTrailerEnabled: Boolean,
): String? =
    if (autoTrailerEnabled) {
        lastRequestedFocusKey?.takeIf { it == currentFocusKey }
    } else {
        currentFocusKey ?: lastRequestedFocusKey
    }

fun PerformancePolicy.toUiEffectsPolicy(): UiEffectsPolicy =
    UiEffectsPolicy(
        effectLevel = effects.level,
        blurAllowed = effects.blurAllowed,
        focusEffectsAllowed = effects.focusEffectsAllowed,
        autoTrailerAllowed = trailer.autoTrailerAllowed,
        prefetchAheadItems = effects.prefetchAheadItems,
        nestedPrefetchItemCount = effects.nestedPrefetchItemCount,
        adjacentRowPrefetchAllowed = effects.adjacentRowPrefetchAllowed,
    )
