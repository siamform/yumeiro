/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.MTApplication
import dev.asfakul.yumeiro.diagnostics.FeatureContainment.Feature
import dev.asfakul.yumeiro.diagnostics.FeatureContainment.Health
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restructure P2-10c: DiagLog is in :core-android-diagnostics and reaches FeatureContainment only through the error
 * sink MTApplication sets. Pins the wiring: a logged error still counts against its own feature (22-Dec item 72 B).
 * Old code (no sink set in MTApplication): the errors wait in DiagLog and the feature stays Healthy (this test fails).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagLogFeatureHealthWiringTest {
    @After fun clean() = FeatureContainment.resetForTest()

    private fun err(cls: String) = RuntimeException("x").apply { stackTrace = arrayOf(StackTraceElement(cls, "run", "F.kt", 1)) }

    @Test fun aLoggedErrorCountsAgainstItsFeatureThroughTheSink() {
        assertTrue(ApplicationProvider.getApplicationContext<android.content.Context>() is MTApplication)
        assertEquals(0, DiagLog.pendingErrorCount())
        repeat(3) { DiagLog.error("init", err("dev.asfakul.yumeiro.cloud.CloudTd")) }
        assertEquals(0, DiagLog.pendingErrorCount())
        assertEquals(Health.FAILING, FeatureContainment.health(Feature.YTG_CLOUD))
        assertEquals(Health.HEALTHY, FeatureContainment.health(Feature.PLAYER))
    }
}
