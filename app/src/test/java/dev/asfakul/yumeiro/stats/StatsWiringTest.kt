/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stats

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-12: ActivityLog is in `:feature-stats` (its own rules: ActivityLogHooksTest there). This test keeps
 * the app's side: the open profile's file and "may it record" (incognito, the PROFILE_STATS flag) are set before the
 * warm-up can load the log, and the two callers that record still do.
 */
class StatsWiringTest {
    private val src = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private fun read(p: String) = File(src, p).readText()

    @Test fun theAppSetsBothHooksBeforeTheWarmUp() {
        val app = read("dev/asfakul/yumeiro/MTApplication.kt")
        val name = app.indexOf("ActivityLog.prefsName = { c, name -> dev.asfakul.yumeiro.profiles.Profiles.prefsName(c, name) }")
        val paused = app.indexOf("dev.asfakul.yumeiro.security.Privacy.incognito.value || !FeatureFlags.on(c, FeatureFlags.Flag.PROFILE_STATS)")
        val warm = app.indexOf("PrefsWarmup.start(this)")
        assertTrue("the file-name hook is set", name > 0)
        assertTrue("the pause hook reads incognito and the flag", paused > 0)
        assertTrue("both before the warm-up", warm > name && warm > paused)
    }

    @Test fun theLogIsStillPerProfileAndWarmed() {
        val profiles = read("dev/asfakul/yumeiro/profiles/Profiles.kt")
        assertTrue("activity_log stays a per-profile file", profiles.contains("\"activity_log\""))
        assertTrue(read("dev/asfakul/yumeiro/startup/PrefsWarmup.kt").contains("ActivityLog.ensureLoaded"))
    }
}
