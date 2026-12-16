package com.nuvio.tv.core.performance

data class ImageBudget(
    val legacyCeilingBytes: Long,
    val maxBytes: Long,
)

sealed interface EffectsBudget {
    data object Unchanged : EffectsBudget
}

sealed interface TrailerBudget {
    data object Unchanged : TrailerBudget
}

data class PerformancePolicy(
    val requestedProfile: PerformanceProfile,
    val effectiveTier: PerformanceTier,
    val deviceTier: PerformanceTier,
    val memoryPressure: MemoryPressure,
    val image: ImageBudget,
    val effects: EffectsBudget = EffectsBudget.Unchanged,
    val trailer: TrailerBudget = TrailerBudget.Unchanged,
)
