package com.nuvio.tv.core.performance

data class ImageBudget(
    val legacyCeilingBytes: Long,
    val maxBytes: Long,
)

enum class EffectLevel {
    OFF,
    REDUCED,
    FULL,
}

data class EffectsBudget(
    val level: EffectLevel,
    val blurAllowed: Boolean,
    val focusEffectsAllowed: Boolean,
    val prefetchAheadItems: Int,
    val nestedPrefetchItemCount: Int,
    val adjacentRowPrefetchAllowed: Boolean,
)

data class TrailerBudget(
    val autoTrailerAllowed: Boolean,
)

data class PerformancePolicy(
    val requestedProfile: PerformanceProfile,
    val effectiveTier: PerformanceTier,
    val deviceTier: PerformanceTier,
    val memoryPressure: MemoryPressure,
    val image: ImageBudget,
    val effects: EffectsBudget,
    val trailer: TrailerBudget,
)
