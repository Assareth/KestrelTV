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

    fun autoTrailerEnabled(preference: Boolean): Boolean = preference && autoTrailerAllowed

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
