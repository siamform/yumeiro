/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance

import org.junit.Assert.assertEquals
import org.junit.Test

class TierRulesTest {
    private fun t(mem: Int, cores: Int, sdk: Int) = TierRules.tier(mem, cores, sdk)

    @Test fun lowByEachCriterion() {
        assertEquals(DeviceTier.LOW, t(191, 8, 35)) // heap < 192
        assertEquals(DeviceTier.LOW, t(512, 4, 35)) // <= 4 cores
        assertEquals(DeviceTier.LOW, t(512, 8, 28)) // API <= 28
    }

    @Test fun midByEachCriterion() {
        assertEquals(DeviceTier.MID, t(192, 8, 35)) // heap 192..384 (lower edge)
        assertEquals(DeviceTier.MID, t(384, 8, 35)) // heap 192..384 (upper edge)
        assertEquals(DeviceTier.MID, t(512, 5, 35)) // 5 cores
        assertEquals(DeviceTier.MID, t(512, 6, 35)) // 6 cores: Mid row comes before High
        assertEquals(DeviceTier.MID, t(512, 8, 29)) // API 29
        assertEquals(DeviceTier.MID, t(512, 8, 32)) // API 32
    }

    @Test fun highOnlyWhenNothingEarlierMatches() {
        assertEquals(DeviceTier.HIGH, t(385, 7, 33))
        assertEquals(DeviceTier.HIGH, t(512, 8, 36))
    }

    @Test fun overlappingRowsFirstMatchWins() {
        assertEquals(DeviceTier.LOW, t(128, 8, 34)) // Low heap + High API -> Low
        assertEquals(DeviceTier.LOW, t(512, 4, 36)) // 4 cores is in Low and Mid -> Low
    }

    @Test fun ciEmulators() {
        assertEquals(DeviceTier.LOW, t(192, 2, 33)) // api33-lowram profile: 192M heap; cores here are an example input
        assertEquals(DeviceTier.HIGH, t(512, 8, 36)) // api36 pixel_6, 512M heap
    }

    @Test fun profiles() {
        assertEquals(PerformanceProfile.NORMAL, TierRules.defaultProfile(DeviceTier.LOW))
        assertEquals(PerformanceProfile.BALANCED, TierRules.defaultProfile(DeviceTier.MID))
        assertEquals(PerformanceProfile.PERFORMANCE, TierRules.defaultProfile(DeviceTier.HIGH))
        val phone = DeviceFacts(512, 8, 36, isTv = false)
        assertEquals(PerformanceProfile.PERFORMANCE, TierRules.profile(phone))
        assertEquals(PerformanceProfile.NORMAL, TierRules.profile(phone, PerformanceProfile.NORMAL))
        assertEquals(PerformanceProfile.PERFORMANCE, TierRules.profile(phone, PerformanceProfile.TV)) // TV is not a phone choice
    }

    @Test fun tvTakesPrecedence() {
        val tv = DeviceFacts(128, 4, 24, isTv = true)
        assertEquals(PerformanceProfile.TV, TierRules.profile(tv))
        assertEquals(PerformanceProfile.TV, TierRules.profile(tv, PerformanceProfile.PERFORMANCE))
        assertEquals(DeviceTier.LOW, TierRules.tier(tv)) // the tier is still known (budgets within the TV profile)
    }
}
