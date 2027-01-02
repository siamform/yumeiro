/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import dev.asfakul.yumeiro.online.ExtensionScanner.Level
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * BUG-023: `scan` unpacked every `classes*.dex` whole (`readBytes()`) before its size check, so a small zip holding a
 * huge all-zero dex ran the phone out of memory (an Error, not caught). Now each code entry is read up to its cap and
 * a file over a cap is DANGER and not readable, so it is never installed or run on its own.
 */
class ExtensionScannerBoundsTest {
    private val mb = 1024 * 1024

    /** A zip whose entries are [sizes] bytes of zeros each, written in 1 MB pieces (the test never holds one whole). */
    private fun zeroZip(vararg entries: Pair<String, Int>): ByteArray {
        val out = ByteArrayOutputStream()
        val piece = ByteArray(mb)
        ZipOutputStream(out).use { z ->
            for ((name, size) in entries) {
                z.putNextEntry(ZipEntry(name))
                var left = size
                while (left > 0) { val n = minOf(left, piece.size); z.write(piece, 0, n); left -= n }
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun tooLarge(r: ExtensionScanner.Report) =
        r.level == Level.DANGER && !r.readable && r.findings.any { it.title == "Code too large to check" }

    @Test fun hugeZeroDexIsDangerWithoutReadingItAll() {
        val bytes = zeroZip("classes.dex" to 64 * mb)
        assertTrue("64 MB of zeros packs small", bytes.size < 2 * mb)
        val r = ExtensionScanner.scan(bytes)
        assertTrue(r.toString(), tooLarge(r))
        assertFalse(ExtensionReview.autoDecision(r))
    }

    @Test fun oneDexOverItsCapIsNoLongerSkippedSilently() {
        // Before, a dex over MAX_DEX was dropped and the other one alone decided the level.
        val r = ExtensionScanner.scan(zeroZip("classes.dex" to 16, "classes2.dex" to ExtensionScanner.MAX_DEX + 1))
        assertTrue(r.toString(), tooLarge(r))
    }

    @Test fun codeOverTheTotalCapIsDanger() {
        val each = 40 * mb
        assertTrue(each <= ExtensionScanner.MAX_DEX && 3L * each > ExtensionScanner.MAX_CODE)
        val r = ExtensionScanner.scan(zeroZip("classes.dex" to each, "classes2.dex" to each, "classes3.dex" to each))
        assertTrue(r.toString(), tooLarge(r))
    }

    @Test fun tooManyEntriesIsDanger() {
        val names = (0..ExtensionScanner.MAX_ENTRIES).map { "res/$it.txt" to 1 }
        val r = ExtensionScanner.scan(zeroZip("classes.dex" to 16, *names.toTypedArray()))
        assertTrue(r.toString(), tooLarge(r))
    }

    @Test fun smallDexIsStillCheckedAsBefore() {
        val r = ExtensionScanner.scan(zeroZip("classes.dex" to 16))
        assertFalse("not the new finding", r.findings.any { it.title == "Code too large to check" })
    }

    @Test fun readAtMostStopsRightAfterTheLimit() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read(): Int { served++; return 0 }
            override fun read(b: ByteArray, off: Int, len: Int): Int { served += len; return len }
        }
        assertNull(ExtensionScanner.readAtMost(endless, 10 * mb))
        assertTrue("read $served bytes", served <= 10L * mb + 64 * 1024)
    }

    @Test fun readAtMostKeepsBytesUpToTheLimit() {
        val data = ByteArray(200_000) { (it % 251).toByte() }
        assertArrayEquals(data, ExtensionScanner.readAtMost(ByteArrayInputStream(data), data.size))
        assertNull(ExtensionScanner.readAtMost(ByteArrayInputStream(data), data.size - 1))
        assertArrayEquals(ByteArray(0), ExtensionScanner.readAtMost(ByteArrayInputStream(ByteArray(0)), 0))
    }

    @Test fun scanNeverUnpacksAnEntryWhole() {
        val src = File("src/main/java/dev/asfakul/yumeiro/online/ExtensionScanner.kt").readText()
        assertFalse("zip.readBytes() is back in scan", src.contains("zip.readBytes()"))
        assertTrue(src.contains("readAtMost(zip, minOf(MAX_DEX, MAX_CODE - codeBytes))"))
    }
}
