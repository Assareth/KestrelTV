package com.nuvio.tv.core.performance

object PerformancePolicyTable {
    private const val MIB = 1024L * 1024L
    private const val GIB = 1024L * MIB
    private const val ONE_GB_CLASS_MAX_BYTES = (1.15 * 1024 * 1024 * 1024).toLong()
    private const val HIGH_HEAP_THRESHOLD_MB = 512L

    // Coil memory cache ceilings currently used by NuvioApplication.newImageLoader.
    private const val COIL_LOW_RAM_MAX_MB = 2048L
    private const val COIL_MID_RAM_MAX_MB = 3072L
    private const val COIL_LOW_RAM_CACHE_PERCENT = 0.15
    private const val COIL_MID_RAM_CACHE_PERCENT = 0.20
    private const val COIL_HIGH_RAM_CACHE_PERCENT = 0.25

    // The effective tier (hardware tier for AUTO, clamped explicit profile otherwise, then
    // memory-pressure cap) scales the legacy ceiling for every profile. Factors are provisional
    // pending the phase 11 benchmarks; legacyImageCacheBytes always stays the maximum ceiling.
    private const val ULTRA_LITE_FACTOR = 0.50
    private const val LITE_FACTOR = 0.65
    private const val BALANCED_FACTOR = 0.85
    private const val PERFORMANCE_FACTOR = 1.00

    private const val RAM_LOW_GIB = 1536L * MIB
    private const val RAM_HIGH_GIB = 2560L * MIB
    private const val HEAP_LOW_MIB = 256L * MIB
    private const val HEAP_HIGH_MIB = 512L * MIB
    private const val CORES_LOW = 2
    private const val CORES_HIGH = 4
    private const val SDK_MID = 26
    private const val SDK_HIGH = 29
    private const val DISPLAY_HD = 1920
    private const val DISPLAY_4K = 3840
    private const val PERFORMANCE_SCORE = 7
    private const val BALANCED_SCORE = 5
    private const val LITE_SCORE = 3

    private val GIB_SUFFIXES = listOf("arm64-v8a", "x86_64", "mips64", "riscv64")
    private const val MIN_RAM_FOR_SCORE = 1L

    fun legacyImageCacheBytes(facts: DeviceFacts): Long {
        val totalRamMb = if (facts.totalRamBytes > 0L) facts.totalRamBytes / MIB else 0L
        val percent =
            when {
                totalRamMb <= COIL_LOW_RAM_MAX_MB -> COIL_LOW_RAM_CACHE_PERCENT
                totalRamMb <= COIL_MID_RAM_MAX_MB -> COIL_MID_RAM_CACHE_PERCENT
                else -> COIL_HIGH_RAM_CACHE_PERCENT
            }
        val heapLimitMb = if (facts.heapLimitBytes > 0L) facts.heapLimitBytes / MIB else 0L
        val budgetHeapBytes = budgetHeapMb(heapLimitMb, facts.totalRamBytes) * MIB
        val baseBytes =
            when {
                budgetHeapBytes > 0L && budgetHeapBytes < facts.heapLimitBytes -> budgetHeapBytes
                facts.memoryClassBytes > 0L -> facts.memoryClassBytes
                budgetHeapBytes > 0L -> budgetHeapBytes
                else -> 0L
            }
        if (baseBytes <= 0L) return 0L
        return (baseBytes * percent).toLong().coerceAtLeast(0L)
    }

    fun deviceTier(facts: DeviceFacts): PerformanceTier {
        val memoryPoints = memoryPoints(facts)
        val computePoints = computePoints(facts.cpuCores)
        val platformPoints = platformPoints(facts)
        val displayPoints = displayPoints(facts.display)
        val score = memoryPoints + computePoints + platformPoints + displayPoints
        val resolved =
            when {
                score >= PERFORMANCE_SCORE -> PerformanceTier.PERFORMANCE
                score >= BALANCED_SCORE -> PerformanceTier.BALANCED
                score >= LITE_SCORE -> PerformanceTier.LITE
                else -> PerformanceTier.ULTRA_LITE
            }
        return if (facts.isLowRamDevice == true) {
            PerformanceTier.lower(resolved, PerformanceTier.LITE)
        } else {
            resolved
        }
    }

    fun buildPolicy(
        facts: DeviceFacts,
        requestedProfile: PerformanceProfile,
        deviceTier: PerformanceTier,
        pressure: MemoryPressure,
    ): PerformancePolicy {
        val legacyCeiling = legacyImageCacheBytes(facts)
        val requestedTier = requestedProfile.toTierOrNull()
        val baseTier =
            if (requestedTier == null) {
                deviceTier
            } else {
                PerformanceTier.lower(requestedTier, deviceTier)
            }
        val pressureCap = pressureCapTier(pressure) ?: PerformanceTier.PERFORMANCE
        val effectiveTier = PerformanceTier.lower(baseTier, pressureCap)
        val maxBytes = (legacyCeiling * factorFor(effectiveTier)).toLong().coerceIn(0L, legacyCeiling)
        return PerformancePolicy(
            requestedProfile = requestedProfile,
            effectiveTier = effectiveTier,
            deviceTier = deviceTier,
            memoryPressure = pressure,
            image = ImageBudget(legacyCeilingBytes = legacyCeiling, maxBytes = maxBytes),
            effects = effectsFor(effectiveTier),
            trailer = TrailerBudget(autoTrailerAllowed = effectiveTier != PerformanceTier.ULTRA_LITE),
        )
    }

    private fun effectsFor(tier: PerformanceTier): EffectsBudget =
        when (tier) {
            PerformanceTier.ULTRA_LITE -> {
                EffectsBudget(
                    level = EffectLevel.OFF,
                    blurAllowed = false,
                    focusEffectsAllowed = false,
                    prefetchAheadItems = 0,
                    nestedPrefetchItemCount = 0,
                    adjacentRowPrefetchAllowed = false,
                )
            }

            PerformanceTier.LITE -> {
                EffectsBudget(
                    level = EffectLevel.REDUCED,
                    blurAllowed = true,
                    focusEffectsAllowed = true,
                    prefetchAheadItems = 1,
                    nestedPrefetchItemCount = 1,
                    adjacentRowPrefetchAllowed = false,
                )
            }

            PerformanceTier.BALANCED,
            PerformanceTier.PERFORMANCE,
            -> {
                EffectsBudget(
                    level = EffectLevel.FULL,
                    blurAllowed = true,
                    focusEffectsAllowed = true,
                    prefetchAheadItems = 1,
                    nestedPrefetchItemCount = 2,
                    adjacentRowPrefetchAllowed = true,
                )
            }
        }

    private fun pressureCapTier(pressure: MemoryPressure): PerformanceTier? =
        when (pressure) {
            MemoryPressure.NONE -> null
            MemoryPressure.LOW -> PerformanceTier.BALANCED
            MemoryPressure.MODERATE -> PerformanceTier.LITE
            MemoryPressure.CRITICAL -> PerformanceTier.ULTRA_LITE
        }

    private fun factorFor(tier: PerformanceTier): Double =
        when (tier) {
            PerformanceTier.ULTRA_LITE -> ULTRA_LITE_FACTOR
            PerformanceTier.LITE -> LITE_FACTOR
            PerformanceTier.BALANCED -> BALANCED_FACTOR
            PerformanceTier.PERFORMANCE -> PERFORMANCE_FACTOR
        }

    private fun memoryPoints(facts: DeviceFacts): Int {
        if (facts.isLowRamDevice != false) return 0
        val ramPoints =
            when {
                facts.totalRamBytes < MIN_RAM_FOR_SCORE -> 0
                facts.totalRamBytes < RAM_LOW_GIB -> 0
                facts.totalRamBytes < RAM_HIGH_GIB -> 1
                else -> 2
            }
        val heapBytes = effectiveHeapBytes(facts)
        val heapPoints =
            when {
                heapBytes < HEAP_LOW_MIB -> 0
                heapBytes < HEAP_HIGH_MIB -> 1
                else -> 2
            }
        return minOf(ramPoints, heapPoints)
    }

    private fun effectiveHeapBytes(facts: DeviceFacts): Long {
        val heapLimitMb = if (facts.heapLimitBytes > 0L) facts.heapLimitBytes / MIB else 0L
        val budgetHeapBytes = budgetHeapMb(heapLimitMb, facts.totalRamBytes) * MIB
        val memoryClassBytes = facts.memoryClassBytes.coerceAtLeast(0L)
        return listOf(budgetHeapBytes, memoryClassBytes)
            .filter { it > 0L }
            .minOrNull()
            ?: 0L
    }

    private fun computePoints(cores: Int): Int =
        when {
            cores <= CORES_LOW -> 0
            cores <= CORES_HIGH -> 1
            else -> 2
        }

    private fun platformPoints(facts: DeviceFacts): Int {
        val sdkPoints =
            when {
                facts.sdkInt < SDK_MID -> 0
                facts.sdkInt < SDK_HIGH -> 1
                else -> 2
            }
        val abiPoints =
            when {
                facts.abis.isEmpty() -> 0
                facts.abis.any { it in GIB_SUFFIXES } -> 2
                else -> 1
            }
        return minOf(sdkPoints, abiPoints)
    }

    private fun displayPoints(display: DisplayFacts): Int {
        if (display.widthPx <= 0 || display.heightPx <= 0) return 0
        val longSide = maxOf(display.widthPx, display.heightPx)
        return when {
            longSide < DISPLAY_HD -> 0
            longSide < DISPLAY_4K -> 1
            else -> 2
        }
    }

    private fun budgetHeapMb(
        maxHeapMb: Long,
        physicalRamBytes: Long,
    ): Long =
        if (maxHeapMb >= HIGH_HEAP_THRESHOLD_MB && physicalRamBytes in 1 until ONE_GB_CLASS_MAX_BYTES) {
            maxHeapMb / 2
        } else {
            maxHeapMb
        }
}
