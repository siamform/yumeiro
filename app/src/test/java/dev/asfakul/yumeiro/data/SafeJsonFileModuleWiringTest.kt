/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.data

import dev.asfakul.yumeiro.diagnostics.DiagLog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Restructure P2-8: SafeJsonFile moved to `:core-storage` (pure Kotlin), which can see neither Android's log nor
 * [DiagLog]. MTApplication hands it [SafeJsonFileLog.write] before anything reads a store. This checks the hand-over
 * and that a recovered file still lands in the diagnostics log as before (STORAGE, "saved file").
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeJsonFileModuleWiringTest {
    private val wired = SafeJsonFile.logger

    @After fun tearDown() { SafeJsonFile.logger = wired }

    private fun file(vararg paths: String) = paths.map(::File).first { it.isFile }.readText()

    @Test fun theAppSetsTheLoggerOnceBeforeTheRestore() {
        val src = file("src/main/java/dev/asfakul/yumeiro/MTApplication.kt", "app/src/main/java/dev/asfakul/yumeiro/MTApplication.kt")
        val wire = "dev.asfakul.yumeiro.data.SafeJsonFile.logger = dev.asfakul.yumeiro.data.SafeJsonFileLog::write"
        val restore = src.indexOf("dev.asfakul.yumeiro.startup.AppStartup.restore(this)")
        assertTrue("the restore is in onCreate", restore > 0)
        assertEquals("one hand-over", 1, src.split(wire).size - 1)
        assertTrue("set before the restore", src.indexOf(wire) in 1 until restore)
    }

    @Test fun aRecoveredFileIsInTheDiagnosticsLog() {
        SafeJsonFile.logger = SafeJsonFileLog::write
        val dir = kotlin.io.path.createTempDirectory("safejson-wiring").toFile()
        val name = "wiring" + (1..8).map { ('a'..'z').random() }.joinToString("") + ".json"
        val f = File(dir, name).apply { writeText("not a number") }
        SafeJsonFile.tmpOf(f).writeText("3")
        val r = SafeJsonFile.read(f) { it.trim().toInt() }
        assertEquals(3, r.value)
        val mine = DiagLog.events().filter { it.cat == DiagLog.Cat.STORAGE && it.where == "saved file" && it.msg.startsWith(name) }
        assertEquals(listOf("$name unreadable: NumberFormatException: For input string: \"not a number\"", "$name: recovered from $name.tmp"), mine.map { it.msg })
        dir.deleteRecursively()
    }
}
