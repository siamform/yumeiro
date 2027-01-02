/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.metrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Restructure P2-10a: the failure metrics tested in their own module (before, only `:app`'s R74CoreMetricsTest,
 * which also needs FeatureContainment and StartupGuard, and stays there). Plain JUnit.
 */
class HealthWindowTest {
    private val w = 600_000L
    private val now = 10 * w

    @Test fun onlyTimesInsideTheWindowCount() {
        // Exactly one window ago is outside; now is inside; a time in the future never counts.
        assertEquals(0, HealthWindow.count(emptyList(), now, w))
        assertEquals(0, HealthWindow.count(listOf(now - w, now - w - 1, now + 1), now, w))
        assertEquals(1, HealthWindow.count(listOf(now - w + 1), now, w))
        assertEquals(2, HealthWindow.count(listOf(now, now - 1), now, w))
        assertEquals(3, HealthWindow.count(listOf(now, now, now), now, w))
    }

    @Test fun levelsFollowTheFailingThreshold() {
        assertEquals(HealthWindow.Level.HEALTHY, HealthWindow.level(emptyList(), now, w, 3))
        assertEquals(HealthWindow.Level.HEALTHY, HealthWindow.level(listOf(now - w), now, w, 3))
        assertEquals(HealthWindow.Level.DEGRADED, HealthWindow.level(listOf(now), now, w, 3))
        assertEquals(HealthWindow.Level.DEGRADED, HealthWindow.level(listOf(now, now - 1), now, w, 3))
        assertEquals(HealthWindow.Level.FAILING, HealthWindow.level(listOf(now, now - 1, now - 2), now, w, 3))
        assertEquals(HealthWindow.Level.FAILING, HealthWindow.level(listOf(now, now, now, now), now, w, 3))
        // A threshold of 1: the first error in the window already fails.
        assertEquals(HealthWindow.Level.FAILING, HealthWindow.level(listOf(now), now, w, 1))
    }

    @Test fun theLevelsKeepTheirOrder() {
        assertEquals(listOf("HEALTHY", "DEGRADED", "FAILING"), HealthWindow.Level.entries.map { it.name })
    }

    @Test fun safeModeTurnsOnAtTheCrashedStartLimit() {
        assertEquals(1 to false, CrashStreak.next(0, 3))
        assertEquals(2 to false, CrashStreak.next(1, 3))
        assertEquals(3 to true, CrashStreak.next(2, 3))
        assertEquals(6 to true, CrashStreak.next(5, 3))
        assertEquals(1 to true, CrashStreak.next(0, 1))
    }
}
