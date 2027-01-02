/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-22a: motion reaches the app only through [MotionHooks]. This checks the app sets both hooks before
 * the restore (next to the theme's) and that no motion file names `:app` code.
 */
class MotionWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val motion = File(app, "dev/asfakul/yumeiro/ui/motion")

    @Test fun theAppSetsBothHooksBeforeTheRestore() {
        val src = File(app, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        val restore = src.indexOf("dev.asfakul.yumeiro.startup.AppStartup.restore(this)")
        assertTrue("the restore is there", restore > 0)
        val hooks = listOf(
            "MotionHooks.isHot = { dev.asfakul.yumeiro.player.HeatGuard.level.value != dev.asfakul.yumeiro.player.HeatGuard.Level.COOL }",
            "MotionHooks.isDebugBuild = { dev.asfakul.yumeiro.BuildConfig.DEBUG }",
        )
        for (h in hooks) {
            val at = src.indexOf(h)
            assertTrue("set: $h", at >= 0)
            assertTrue("before the restore: $h", at < restore)
        }
    }

    @Test fun noMotionFileNamesTheAppsCode() {
        val files = motion.listFiles { f -> f.name.endsWith(".kt") }!!.map { it.name }.sorted()
        assertEquals(listOf("FluidMotion.kt", "MotionHooks.kt", "PerfMode.kt"), files)
        val gone = listOf(
            "dev.asfakul.yumeiro.player.", "HeatGuard.level", "HeatGuard.Level", "PictureLook.Interp.",
            "BuildConfig.", "import dev.asfakul.yumeiro.R\n",
        )
        for (name in listOf("FluidMotion.kt", "PerfMode.kt")) {
            val t = File(motion, name).readText()
            for (g in gone) assertFalse("$name names $g", t.contains(g))
        }
    }
}
