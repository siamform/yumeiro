/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.data

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-8: the file contract every personal-data store relies on (My List, online history, reading library,
 * online downloads, inbox and the rest: 28 write and 24 read call sites in `:app`). Golden bytes and golden log lines,
 * so the move to `:core-storage` can't change what is on disk or in the diagnostics log.
 */
class SafeJsonFileGoldenTest {
    private val logged = mutableListOf<String>()
    private val dir = kotlin.io.path.createTempDirectory("safejson-core").toFile()
    private val parseInt: (String) -> Int = { it.trim().toInt() }

    init { SafeJsonFile.logger = { logged += it } }

    @After fun tearDown() {
        SafeJsonFile.logger = null
        dir.deleteRecursively()
    }

    @Test fun writeIsExactUtf8BytesWithNoLeftovers() {
        val f = File(dir, "sub/dir/list.json")
        val text = "{\"t\":\"日本語 — é \uD83C\uDF38\",\"n\":[1,2]}"
        SafeJsonFile.write(f, text)
        assertArrayEquals(text.toByteArray(Charsets.UTF_8), f.readBytes())
        assertFalse(SafeJsonFile.tmpOf(f).exists())
        assertFalse(SafeJsonFile.badOf(f).exists())
        SafeJsonFile.write(f, "[]")
        assertArrayEquals("[]".toByteArray(Charsets.UTF_8), f.readBytes()) // a shorter copy leaves no old bytes
        assertTrue(logged.isEmpty())
    }

    @Test fun renameFallbackCopiesThenRemovesTheTemp() {
        // An empty directory in the file's place makes rename(2) fail (EISDIR), the "odd file system" branch.
        val f = File(dir, "odd.json").apply { mkdirs() }
        SafeJsonFile.write(f, "{\"k\":1}")
        assertTrue(f.isFile)
        assertEquals("{\"k\":1}", f.readText())
        assertFalse(SafeJsonFile.tmpOf(f).exists())
    }

    @Test fun sideFileNames() {
        val f = File(dir, "online_history.json")
        assertEquals(File(dir, "online_history.json.tmp"), SafeJsonFile.tmpOf(f))
        assertEquals(File(dir, "online_history.json.bad"), SafeJsonFile.badOf(f))
    }

    @Test fun missingIsNullAndSilent() {
        val r = SafeJsonFile.read(File(dir, "x.json"), parseInt)
        assertEquals(SafeJsonFile.Result<Int>(null), r)
        assertEquals(0, dir.listFiles()!!.size)
        assertTrue(logged.isEmpty())
    }

    @Test fun goodMainWinsOverTmp() {
        val f = File(dir, "x.json")
        f.writeText("7")
        SafeJsonFile.tmpOf(f).writeText("8")
        assertEquals(SafeJsonFile.Result(7), SafeJsonFile.read(f, parseInt))
        assertTrue(logged.isEmpty())
    }

    @Test fun brokenMainRecoversFromTmpAndKeepsBadCopy() {
        val f = File(dir, "x.json")
        f.writeText("oops")
        SafeJsonFile.tmpOf(f).writeText("8")
        assertEquals(SafeJsonFile.Result(8, recoveredFrom = "x.json.tmp", keptBadCopy = true), SafeJsonFile.read(f, parseInt))
        assertEquals("oops", SafeJsonFile.badOf(f).readText())
        assertEquals("oops", f.readText()) // never deleted by read
        assertEquals(
            listOf(
                "x.json unreadable: NumberFormatException: For input string: \"oops\"",
                "x.json: recovered from x.json.tmp",
            ),
            logged,
        )
    }

    @Test fun onlyTmpLeftIsRecovered() {
        val f = File(dir, "x.json")
        SafeJsonFile.tmpOf(f).writeText("9")
        assertEquals(SafeJsonFile.Result(9, recoveredFrom = "x.json.tmp"), SafeJsonFile.read(f, parseInt))
        assertEquals(listOf("x.json: recovered from x.json.tmp"), logged)
    }

    @Test fun brokenMainWithoutTmpStartsEmptyAndKeepsBadCopy() {
        val f = File(dir, "x.json")
        f.writeText("")
        SafeJsonFile.tmpOf(f).writeText("also bad")
        assertEquals(SafeJsonFile.Result<Int>(null, keptBadCopy = true), SafeJsonFile.read(f, parseInt))
        assertEquals("", SafeJsonFile.badOf(f).readText())
        assertEquals(
            listOf(
                "x.json unreadable: NumberFormatException: For input string: \"\"",
                "x.json: kept as x.json.bad = true; starting empty",
            ),
            logged,
        )
    }

    @Test fun noLoggerOrAFailingLoggerNeverBreaksARead() {
        val f = File(dir, "x.json")
        f.writeText("bad")
        SafeJsonFile.logger = null
        assertEquals(SafeJsonFile.Result<Int>(null, keptBadCopy = true), SafeJsonFile.read(f, parseInt))
        SafeJsonFile.logger = { error("log down") }
        SafeJsonFile.tmpOf(f).writeText("5")
        assertEquals(SafeJsonFile.Result(5, recoveredFrom = "x.json.tmp", keptBadCopy = true), SafeJsonFile.read(f, parseInt))
    }
}
