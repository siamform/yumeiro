/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.backup.Backup
import dev.asfakul.yumeiro.backup.PendingRestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipInputStream

/**
 * r53 item 3 (lossless own backup): a Library backup → files lost → restore, through the Settings screen's own
 * export / stage / apply steps. Saved titles' chapter counts (reading/chapter_counts.json, new-chapter alerts) and
 * the covers picked for the phone's own titles (local_covers/) were never in a backup. Log tag YuR53i3.
 */
@RunWith(AndroidJUnit4::class)
class R53Item3DeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    @Test fun libraryBackupKeepsChapterCountsAndLocalCovers() = runBlocking<Unit> {
        val counts = File(ctx.filesDir, "reading/chapter_counts.json").apply { parentFile?.mkdirs() }
        val cover = File(ctx.filesDir, "local_covers/r53_item3_probe.img").apply { parentFile?.mkdirs() }
        val hadCounts = counts.takeIf { it.exists() }?.readBytes()
        val countsText = "{\"m|r53-item3\":42}"
        counts.writeText(countsText)
        cover.writeBytes(ByteArray(2048) { (it % 251).toByte() })
        val file = File(ctx.cacheDir, "r53-item3-backup.zip")
        try {
            file.outputStream().use { Backup.export(ctx, it, setOf(Backup.Section.LIBRARY), kind = "test") }
            val names = ZipInputStream(file.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
            counts.delete(); cover.delete()
            val staged = Backup.stage(ctx, { file.inputStream() }, setOf(Backup.Section.LIBRARY))
            val applied = PendingRestore.applyIfAny(ctx)
            val line = "R53_I3 inZip(counts)=${"files/reading/chapter_counts.json" in names} inZip(cover)=${"files/local_covers/r53_item3_probe.img" in names} " +
                "staged=$staged applied=$applied counts=${counts.takeIf { it.exists() }?.readText()} cover=${cover.takeIf { it.exists() }?.length()}"
            Log.i("YuR53i3", line)
            assertTrue(line, applied)
            assertEquals("chapter counts lost by backup + restore · $line", countsText, counts.takeIf { it.exists() }?.readText())
            assertEquals("local title cover lost by backup + restore · $line", 2048L, cover.takeIf { it.exists() }?.length() ?: -1L)
            Log.i("YuR53i3", "R53_I3_RESULT PASS")
        } finally {
            file.delete(); cover.delete()
            if (hadCounts != null) counts.writeBytes(hadCounts) else counts.delete()
        }
    }
}
