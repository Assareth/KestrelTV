package com.nuvio.tv.core.performance

enum class PerformanceProfile {
    AUTO,
    ULTRA_LITE,
    LITE,
    BALANCED,
    PERFORMANCE,
    ;

    fun toTierOrNull(): PerformanceTier? =
        when (this) {
            AUTO -> null
            ULTRA_LITE -> PerformanceTier.ULTRA_LITE
            LITE -> PerformanceTier.LITE
            BALANCED -> PerformanceTier.BALANCED
            PERFORMANCE -> PerformanceTier.PERFORMANCE
        }
}

enum class PerformanceTier {
    ULTRA_LITE,
    LITE,
    BALANCED,
    PERFORMANCE,
    ;

    companion object {
        fun lower(
            a: PerformanceTier,
            b: PerformanceTier,
        ): PerformanceTier = if (a.ordinal <= b.ordinal) a else b

        fun higher(
            a: PerformanceTier,
            b: PerformanceTier,
        ): PerformanceTier = if (a.ordinal >= b.ordinal) a else b
    }
}
