package com.nuvio.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceUiEffectsPolicyTest {
    @Test
    fun `late trailer sources require the same active request even after policy recovery`() {
        val enabled = UiEffectsPolicy.Unrestricted
        assertTrue(enabled.acceptsTrailerPreview(true, "a", "a", 1, 1))
        assertFalse(enabled.acceptsTrailerPreview(false, "a", "a", 1, 1))
        assertFalse(enabled.copy(autoTrailerAllowed = false).acceptsTrailerPreview(true, "a", "a", 1, 1))
        assertFalse(enabled.acceptsTrailerPreview(true, "a", null, 1, 2))
        assertFalse(enabled.acceptsTrailerPreview(true, "a", "b", 1, 1))
        assertFalse(enabled.acceptsTrailerPreview(true, "a", "a", 1, 2))
    }

    private val mib = 1024L * 1024L
    private val gib = 1024L * mib

    private val strongFacts =
        DeviceFacts(
            totalRamBytes = 4L * gib,
            heapLimitBytes = 1024L * mib,
            memoryClassBytes = 1024L * mib,
            isLowRamDevice = false,
            cpuCores = 8,
            sdkInt = 30,
            abis = listOf("arm64-v8a"),
            display = DisplayFacts(3840, 2160, 320),
        )

    private val lowEndFacts =
        DeviceFacts(
            totalRamBytes = 934_536L * 1024L,
            heapLimitBytes = 256L * mib,
            memoryClassBytes = 256L * mib,
            isLowRamDevice = true,
            cpuCores = 2,
            sdkInt = 24,
            abis = listOf("armeabi-v7a"),
            display = DisplayFacts(1280, 720, 213),
        )

    private fun policyFor(
        tier: PerformanceTier,
        profile: PerformanceProfile = PerformanceProfile.AUTO,
        pressure: MemoryPressure = MemoryPressure.NONE,
    ): PerformancePolicy {
        val facts =
            when (tier) {
                PerformanceTier.PERFORMANCE -> {
                    strongFacts
                }

                PerformanceTier.BALANCED -> {
                    strongFacts.copy(
                        totalRamBytes = 934_536L * 1024L,
                        heapLimitBytes = 512L * mib,
                        memoryClassBytes = 512L * mib,
                    )
                }

                PerformanceTier.LITE -> {
                    strongFacts
                        .copy(
                            totalRamBytes = 2L * gib,
                            heapLimitBytes = 512L * mib,
                            memoryClassBytes = 512L * mib,
                        ).copy(
                            cpuCores = 3,
                            sdkInt = 27,
                            abis = listOf("armeabi-v7a"),
                            display = DisplayFacts(1600, 900, 240),
                        )
                }

                PerformanceTier.ULTRA_LITE -> {
                    lowEndFacts
                }
            }
        val deviceTier = PerformancePolicyTable.deviceTier(facts)
        return PerformancePolicyTable.buildPolicy(
            facts = facts,
            requestedProfile = profile,
            deviceTier = deviceTier,
            pressure = pressure,
        )
    }

    @Test
    fun `ULTRA_LITE disables automatic trailer blur effects and speculative prefetch`() {
        val policy = policyFor(PerformanceTier.ULTRA_LITE, PerformanceProfile.ULTRA_LITE)
        assertEquals(PerformanceTier.ULTRA_LITE, policy.effectiveTier)
        val effects = policy.effects
        assertEquals(EffectLevel.OFF, effects.level)
        assertFalse(effects.blurAllowed)
        assertFalse(effects.focusEffectsAllowed)
        assertEquals(0, effects.prefetchAheadItems)
        assertEquals(0, effects.nestedPrefetchItemCount)
        assertFalse(effects.adjacentRowPrefetchAllowed)
        assertFalse(policy.trailer.autoTrailerAllowed)

        val ui = policy.toUiEffectsPolicy()
        assertFalse(ui.autoTrailerEnabled(true))
        assertFalse(ui.speculativePrefetchEnabled)
        assertFalse(ui.artworkSamplingAllowed)
        assertFalse(ui.recommendationPrefetchAllowed)
        assertEquals(SpoilerMaskMode.OPAQUE, ui.spoilerMaskMode(preferenceActive = true))
        assertEquals(SpoilerMaskMode.NONE, ui.spoilerMaskMode(preferenceActive = false))
    }

    @Test
    fun `LITE reduces effects and prefetch while keeping blur and automatic trailers`() {
        val policy = policyFor(PerformanceTier.LITE, PerformanceProfile.LITE)
        assertEquals(PerformanceTier.LITE, policy.effectiveTier)
        val effects = policy.effects
        assertEquals(EffectLevel.REDUCED, effects.level)
        assertTrue(effects.blurAllowed)
        assertTrue(effects.focusEffectsAllowed)
        assertEquals(1, effects.prefetchAheadItems)
        assertEquals(1, effects.nestedPrefetchItemCount)
        assertFalse(effects.adjacentRowPrefetchAllowed)
        assertTrue(policy.trailer.autoTrailerAllowed)

        val ui = policy.toUiEffectsPolicy()
        assertTrue(ui.autoTrailerEnabled(true))
        assertFalse(ui.autoTrailerEnabled(false))
        assertTrue(ui.speculativePrefetchEnabled)
        assertFalse(ui.artworkSamplingAllowed)
        assertFalse(ui.recommendationPrefetchAllowed)
        assertEquals(SpoilerMaskMode.BLUR, ui.spoilerMaskMode(preferenceActive = true))
    }

    @Test
    fun `BALANCED and PERFORMANCE keep full effects capped by preferences`() {
        listOf(PerformanceTier.BALANCED, PerformanceTier.PERFORMANCE).forEach { tier ->
            val policy = policyFor(tier, PerformanceProfile.AUTO)
            assertEquals(EffectLevel.FULL, policy.effects.level)
            assertTrue(policy.effects.blurAllowed)
            assertTrue(policy.effects.focusEffectsAllowed)
            assertEquals(1, policy.effects.prefetchAheadItems)
            assertEquals(2, policy.effects.nestedPrefetchItemCount)
            assertTrue(policy.effects.adjacentRowPrefetchAllowed)
            assertTrue(policy.trailer.autoTrailerAllowed)

            val ui = policy.toUiEffectsPolicy()
            assertFalse("preference off must never be raised by policy", ui.autoTrailerEnabled(false))
            assertTrue(ui.artworkSamplingAllowed)
            assertTrue(ui.recommendationPrefetchAllowed)
            assertEquals(SpoilerMaskMode.BLUR, ui.spoilerMaskMode(preferenceActive = true))
            assertEquals(SpoilerMaskMode.NONE, ui.spoilerMaskMode(preferenceActive = false))
        }
    }

    @Test
    fun `AUTO on low-end hardware gets ULTRA_LITE UI budgets`() {
        val policy = policyFor(PerformanceTier.ULTRA_LITE, PerformanceProfile.AUTO)
        assertEquals(PerformanceTier.ULTRA_LITE, policy.effectiveTier)
        assertEquals(EffectLevel.OFF, policy.effects.level)
        assertFalse(policy.effects.blurAllowed)
        assertFalse(policy.trailer.autoTrailerAllowed)

        PerformanceProfile.entries.filter { it != PerformanceProfile.AUTO }.forEach { profile ->
            val explicit = policyFor(PerformanceTier.ULTRA_LITE, profile)
            assertEquals(policy.effects, explicit.effects)
            assertEquals(policy.trailer, explicit.trailer)
        }
    }

    @Test
    fun `CRITICAL pressure forces ULTRA_LITE UI budgets even for PERFORMANCE profile`() {
        val policy = policyFor(PerformanceTier.PERFORMANCE, PerformanceProfile.PERFORMANCE, MemoryPressure.CRITICAL)
        assertEquals(PerformanceTier.ULTRA_LITE, policy.effectiveTier)
        assertEquals(EffectLevel.OFF, policy.effects.level)
        assertFalse(policy.effects.blurAllowed)
        assertFalse(policy.trailer.autoTrailerAllowed)
        assertEquals(0, policy.effects.prefetchAheadItems)
    }

    @Test
    fun `UI budget never increases as effective tier drops`() {
        val tiers =
            listOf(
                PerformanceTier.ULTRA_LITE,
                PerformanceTier.LITE,
                PerformanceTier.BALANCED,
                PerformanceTier.PERFORMANCE,
            )
        val policies = tiers.map { policyFor(it, PerformanceProfile.AUTO) }
        policies.zipWithNext().forEach { (lower, higher) ->
            assertTrue(lower.effects.prefetchAheadItems <= higher.effects.prefetchAheadItems)
            assertTrue(lower.effects.nestedPrefetchItemCount <= higher.effects.nestedPrefetchItemCount)
            if (lower.effects.blurAllowed) assertTrue(higher.effects.blurAllowed)
            if (lower.effects.focusEffectsAllowed) assertTrue(higher.effects.focusEffectsAllowed)
            if (lower.trailer.autoTrailerAllowed) assertTrue(higher.trailer.autoTrailerAllowed)
            if (lower.effects.adjacentRowPrefetchAllowed) assertTrue(higher.effects.adjacentRowPrefetchAllowed)
        }
    }

    @Test
    fun `blur preference only enables blur when policy and platform allow it`() {
        val full = policyFor(PerformanceTier.PERFORMANCE, PerformanceProfile.AUTO).toUiEffectsPolicy()
        val lite = policyFor(PerformanceTier.LITE, PerformanceProfile.LITE).toUiEffectsPolicy()
        val ultra = policyFor(PerformanceTier.ULTRA_LITE, PerformanceProfile.ULTRA_LITE).toUiEffectsPolicy()

        assertTrue(full.effectiveBlurEnabled(preference = true, platformSupported = true))
        assertFalse(full.effectiveBlurEnabled(preference = false, platformSupported = true))
        assertFalse(full.effectiveBlurEnabled(preference = true, platformSupported = false))
        assertTrue(lite.effectiveBlurEnabled(preference = true, platformSupported = true))
        assertFalse(ultra.effectiveBlurEnabled(preference = true, platformSupported = true))
        assertEquals(1f, full.panelBlurScale)
        assertTrue(lite.panelBlurScale > 0f && lite.panelBlurScale < 1f)
        assertEquals(0f, ultra.panelBlurScale)
    }

    @Test
    fun `recovery keeps the current focus suppressed until the focus target changes`() {
        assertEquals(
            "item-1",
            nextTrailerFocusKeyAfterPolicyChange(
                currentFocusKey = "item-1",
                lastRequestedFocusKey = null,
                autoTrailerEnabled = false,
            ),
        )
        assertEquals(
            "item-1",
            nextTrailerFocusKeyAfterPolicyChange(
                currentFocusKey = "item-1",
                lastRequestedFocusKey = "item-1",
                autoTrailerEnabled = true,
            ),
        )
        assertEquals(
            null,
            nextTrailerFocusKeyAfterPolicyChange(
                currentFocusKey = "item-2",
                lastRequestedFocusKey = "item-1",
                autoTrailerEnabled = true,
            ),
        )
    }

    @Test
    fun `UI policy never contains video quality or codec controls`() {
        val fieldNames = UiEffectsPolicy::class.java.declaredFields.map { it.name.lowercase() }
        val forbidden = listOf("video", "bitrate", "height", "width", "codec", "largeheap", "quality")
        forbidden.forEach { token ->
            assertTrue(
                "UI policy must not contain '$token': $fieldNames",
                fieldNames.none { it.contains(token) },
            )
        }
    }
}
