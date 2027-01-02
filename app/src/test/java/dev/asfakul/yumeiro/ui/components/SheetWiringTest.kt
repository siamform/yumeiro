/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-23c-1: [YuSheet] reaches the app only through [SheetHooks]. This checks the app sets both hooks to
 * r48's `ExtensionPopups` counters before the restore (next to the theme's and motion's), that the sheet calls the
 * hooks in and out of the composition and names no `:app` code for it, and that the hooks run what is set.
 */
class SheetWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val ds = listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }

    /** YuSheet.kt wherever it is now (`:app` until P2-23c-2, then the design-system module; same package). */
    private fun file(name: String): File =
        listOf(app, ds).map { File(it, "dev/asfakul/yumeiro/ui/components/$name") }.single { it.isFile }

    @Test fun theAppSetsBothHooksBeforeTheRestore() {
        val src = File(app, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        val restore = src.indexOf("dev.asfakul.yumeiro.startup.AppStartup.restore(this)")
        assertTrue("the restore is there", restore > 0)
        val motion = src.indexOf("MotionHooks.isDebugBuild = ")
        assertTrue("motion's hooks are there", motion > 0)
        val hooks = listOf(
            "SheetHooks.onOpened = { dev.asfakul.yumeiro.online.ExtensionPopups.sheetOpened() }",
            "SheetHooks.onClosed = { dev.asfakul.yumeiro.online.ExtensionPopups.sheetClosed() }",
        )
        for (h in hooks) {
            assertEquals("set once: $h", 1, src.split(h).size - 1)
            val at = src.indexOf(h)
            assertTrue("after motion's: $h", at > motion)
            assertTrue("before the restore: $h", at < restore)
        }
    }

    @Test fun theSheetCallsTheHooksInAndOut() {
        val t = file("YuSheet.kt").readText()
        assertFalse("YuSheet names no :app extension code", t.contains("dev.asfakul.yumeiro.online."))
        assertFalse("YuSheet names no ExtensionPopups", t.contains("ExtensionPopups."))
        val effect = t.indexOf("DisposableEffect(Unit) {\n        SheetHooks.onOpened()\n        onDispose { SheetHooks.onClosed() }\n    }")
        assertTrue("opened on entry, closed on dispose", effect > 0)
        assertEquals("one open call", 1, t.split("SheetHooks.onOpened()").size - 1)
        assertEquals("one close call", 1, t.split("SheetHooks.onClosed()").size - 1)
        val hooks = file("SheetHooks.kt").readText()
        assertFalse("SheetHooks names no :app code", hooks.contains("import dev.asfakul.yumeiro."))
    }

    @Test fun theHooksRunWhatIsSet() {
        val opened = SheetHooks.onOpened
        val closed = SheetHooks.onClosed
        try {
            SheetHooks.onOpened = {}
            SheetHooks.onClosed = {}
            SheetHooks.onOpened()
            SheetHooks.onClosed()
            var n = 0
            SheetHooks.onOpened = { n += 1 }
            SheetHooks.onClosed = { n += 10 }
            SheetHooks.onOpened()
            SheetHooks.onClosed()
            assertEquals(11, n)
        } finally {
            SheetHooks.onOpened = opened
            SheetHooks.onClosed = closed
        }
    }
}
