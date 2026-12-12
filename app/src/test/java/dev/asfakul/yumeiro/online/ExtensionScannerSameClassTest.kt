/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r48: "Deletes files on your storage" needs the delete call and the shared-storage path in the same class
 * (Ultima false positive: plugin cleanup of app-private files in one class, a debug picture written to /sdcard in
 * another). The tests build real DEX bytes so the bytecode walk itself is exercised.
 */
class ExtensionScannerSameClassTest {

    private val delete = TestDex.Invoke("Ljava/io/File;", "delete")
    private val external = TestDex.Invoke("Landroid/os/Environment;", "getExternalStorageDirectory")

    private fun flagged(bytes: ByteArray): Boolean {
        val d = ExtensionScanner.parseDex(bytes)
        assertNotNull("bytecode walk must succeed", d.deleteClasses)
        return ExtensionScanner.deletesSharedFiles(d)
    }

    @Test fun ultimaShapeIsNotFlagged() {
        // Plugin cleanup deletes app-private files; another class writes a debug picture to /sdcard.
        val bytes = TestDex.build(mapOf(
            "Lcom/x/BackupUtils;" to listOf(TestDex.Wide, delete),
            "Lcom/x/cf/CfBoxTap;" to listOf(TestDex.ConstString("/sdcard/Cloudstream3/cf_box_debug.png")),
        ))
        assertFalse(flagged(bytes))
        // The old file-wide check would have flagged it.
        val d = ExtensionScanner.parseDex(bytes)
        assertTrue(ExtensionScanner.deletesSharedFiles(ExtensionScanner.Dex(d.types, d.methods, d.strings)))
    }

    @Test fun sameClassIsFlagged() {
        assertTrue(flagged(TestDex.build(mapOf("Lcom/x/Wiper;" to listOf(TestDex.ConstString("/storage/emulated/0/DCIM"), TestDex.Wide, delete)))))
        assertTrue(flagged(TestDex.build(mapOf("Lcom/x/Wiper;" to listOf(external, delete)))))
    }

    @Test fun lambdaOfTheSameClassIsFlagged() {
        val bytes = TestDex.build(mapOf(
            "Lcom/x/Wiper;" to listOf(external),
            "Lcom/x/Wiper\$run\$1;" to listOf(delete),
        ))
        assertTrue(flagged(bytes))
    }

    @Test fun scanReportUsesTheSameClassRule() {
        val ultima = TestDex.build(mapOf(
            "Lcom/lagradost/cloudstream3/MainAPI;" to listOf(),
            "Lcom/x/BackupUtils;" to listOf(delete),
            "Lcom/x/cf/CfBoxTap;" to listOf(TestDex.ConstString("/sdcard/Cloudstream3/cf_box_debug.png")),
        ))
        val d = ExtensionScanner.parseDex(ultima)
        val r = ExtensionScanner.report(d)
        assertFalse(r.findings.any { it.title == "Deletes files on your storage" })
        assertEquals(ExtensionScanner.Level.SAFE, r.level)
    }
}
