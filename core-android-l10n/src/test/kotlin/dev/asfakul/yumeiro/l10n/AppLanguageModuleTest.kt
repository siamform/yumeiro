/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.l10n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-5: [AppLanguage] across the module line. The translated share comes from :core-common's [Coverage];
 * the restart is :app's to set (MTApplication, pinned by LanguageRestartWiringTest there). No Android calls.
 */
class AppLanguageModuleTest {
    @Test fun completeAndAvailableReadCoverage() {
        for (l in AppLanguage.SHIPPED) assertEquals(l.tag, Coverage.percent(l.tag) >= 100, l.complete)
        assertEquals(AppLanguage.SHIPPED.filter { it.family == "en" || Coverage.percent(it.tag) > 0 }, AppLanguage.available())
        assertTrue("English is always offered", AppLanguage.available().any { it.tag == "en" })
    }

    @Test fun everyShippedTagNormalizesToItself() {
        for (l in AppLanguage.SHIPPED) assertEquals(l.tag, AppLanguage.normalize(l.tag))
    }

    @Test fun noRestarterUntilTheAppSetsOne() {
        assertNull(AppLanguage.restarter)
    }
}
