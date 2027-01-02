/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.startup

import android.content.Context
import dev.asfakul.yumeiro.performance.startup.StartupPhase
import dev.asfakul.yumeiro.performance.startup.StartupRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-2: the start-up registry wiring. The warm-up moved from one thread body into registered tasks; these
 * tests pin the order the old body had and the order of the phases in [dev.asfakul.yumeiro.MTApplication.onCreate].
 */
class StartupRegistryWiringTest {
    private val registered = StartupRegistry<Context> { _, _ -> }.also { PrefsWarmup.register(it) }

    @Test fun warmUpTasksKeepTheOldOrder() {
        assertEquals(listOf(PrefsWarmup.WARM_FILES), registered.names(StartupPhase.WARM))
        assertEquals(
            listOf(
                "FeatureFlags.warm",
                "notify.Inbox.ensureLoaded",
                "library.TitleArt.warm",
                "stats.ActivityLog.ensureLoaded",
                "online.OnlineSettings.warmSecrets",
                "ui.theme.BackdropSettings.init",
                "online.OnlineBookmarks.ensureLoaded",
                "online.download.OnlineDownloads.ensureLoaded",
                "network.NetworkSettings.init",
                "ui.screens.extras.PermissionCenter.readSetupPerms",
                "stream.YumeiroRenderersFactory.ffmpegAvailable",
            ),
            registered.names(StartupPhase.FIRST_FRAME),
        )
        assertTrue("PrefsWarmup registers no restore", registered.names(StartupPhase.RESTORE).isEmpty())
    }

    @Test fun theDeadWhatsNewNoteIsNotPosted() {
        // Startup audit I-1: shouldPost matches 1.9./2.0./2.1. only; the app is past them, so the call was dead.
        val version = File("../version.properties").readLines().first { it.startsWith("VERSION_NAME=") }.substringAfter('=')
        assertTrue("version $version", !dev.asfakul.yumeiro.notify.WhatsNew.shouldPost(firstInstall = 1L, lastUpdate = 2L, version = version))
        val src = File("src/main/java/dev/asfakul/yumeiro/startup/PrefsWarmup.kt").readText()
        assertEquals(-1, src.indexOf("WhatsNew.postOnce(app)"))
    }

    @Test fun thePerProfileListIsTheProfilesOne() {
        assertSame(dev.asfakul.yumeiro.profiles.ProfilePrefs.PER_PROFILE_TOO, PrefsWarmup.PER_PROFILE_TOO)
    }

    @Test fun theRestoreIsTheOnlyRestoreTask() {
        val src = File("src/main/java/dev/asfakul/yumeiro/startup/AppStartup.kt").readText()
        assertEquals(1, Regex("""StartupPhase\.RESTORE""").findAll(src).count())
        assertTrue(src.contains("tasks.register(StartupPhase.RESTORE, \"backup.PendingRestore.applyIfAny\") { dev.asfakul.yumeiro.backup.PendingRestore.applyIfAny(it) }"))
        assertTrue("the warm-up thread keeps its name", src.contains("PrefsWarmup.THREAD, Thread.NORM_PRIORITY"))
        assertEquals("yu-prefs", PrefsWarmup.THREAD)
    }

    @Test fun onCreateRunsTheRestoreBeforeTheGraphAndTheWarmUp() {
        val src = File("src/main/java/dev/asfakul/yumeiro/MTApplication.kt").readText()
        val restartCheck = src.indexOf("Restart.isRestartProcess(this)) return")
        val restore = src.indexOf("startup.AppStartup.restore(this)")
        val graph = src.indexOf("di.AppGraph.start(this)")
        val warm = src.indexOf("startup.PrefsWarmup.start(this)")
        assertTrue("every call is in onCreate: $restartCheck $restore $graph $warm", listOf(restartCheck, restore, graph, warm).all { it >= 0 })
        assertTrue("the restart helper process returns before the restore", restartCheck < restore)
        assertTrue("the restore runs before the DI graph", restore < graph)
        assertTrue("the restore runs before the warm-up", restore < warm)
        assertEquals("PendingRestore is only called through the registry", -1, src.indexOf("PendingRestore.applyIfAny"))
    }
}
