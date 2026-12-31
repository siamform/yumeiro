/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance

/** Hardware tier of the device (rebuild ADR-0008). */
enum class DeviceTier { LOW, MID, HIGH }

/** Performance profile: the tier's default, the user's choice, or TV. */
enum class PerformanceProfile { NORMAL, BALANCED, PERFORMANCE, TV }

/** What the tier was decided from; shown next to the profile in Settings ("why this profile"). */
data class DeviceFacts(val memoryClassMb: Int, val cores: Int, val sdkInt: Int, val isTv: Boolean)

/**
 * Restructure Phase 1 (rebuild ADR-0008, owner prompts 005 and 006). Pure rules, no Android calls, so every case is unit-tested.
 *
 * | Tier | Criteria (any one triggers it) |
 * |---|---|
 * | Low  | memoryClass < 192 MB, or ≤ 4 cores, or API ≤ 28 |
 * | Mid  | memoryClass 192–384 MB, or 4–6 cores, or API 29–32 |
 * | High | memoryClass > 384 MB, or 6+ cores, or API 33+ |
 *
 * Order of evaluation: Low, then Mid, then High; first match wins. The TV profile takes precedence over all tiers.
 * Thresholds are recalibrated once the runtime baseline exists (ADR-0011).
 */
object TierRules {
    const val LOW_MEMORY_CLASS_MB = 192
    const val HIGH_MEMORY_CLASS_MB = 384
    const val LOW_MAX_CORES = 4
    const val MID_MAX_CORES = 6
    const val LOW_MAX_SDK = 28
    const val MID_MAX_SDK = 32

    fun tier(facts: DeviceFacts): DeviceTier = tier(facts.memoryClassMb, facts.cores, facts.sdkInt)

    fun tier(memoryClassMb: Int, cores: Int, sdkInt: Int): DeviceTier = when {
        memoryClassMb < LOW_MEMORY_CLASS_MB || cores <= LOW_MAX_CORES || sdkInt <= LOW_MAX_SDK -> DeviceTier.LOW
        memoryClassMb <= HIGH_MEMORY_CLASS_MB || cores <= MID_MAX_CORES || sdkInt <= MID_MAX_SDK -> DeviceTier.MID
        else -> DeviceTier.HIGH
    }

    /** The tier's default profile: Low → Normal, Mid → Balanced, High → Performance. */
    fun defaultProfile(tier: DeviceTier): PerformanceProfile = when (tier) {
        DeviceTier.LOW -> PerformanceProfile.NORMAL
        DeviceTier.MID -> PerformanceProfile.BALANCED
        DeviceTier.HIGH -> PerformanceProfile.PERFORMANCE
    }

    /**
     * The profile in effect. TV always gets [PerformanceProfile.TV] (it takes precedence over tiers, and the phone
     * profiles' touch/motion budgets don't apply to a remote). Elsewhere the user's override wins over the tier default.
     */
    fun profile(facts: DeviceFacts, userOverride: PerformanceProfile? = null): PerformanceProfile = when {
        facts.isTv -> PerformanceProfile.TV
        userOverride != null && userOverride != PerformanceProfile.TV -> userOverride
        else -> defaultProfile(tier(facts))
    }
}
