/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r32

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** r32 item 19: the one sheet draws its rim from inside (it moves with the sheet), never on Material's modifier. */
class GroupR32ModalTest {
    @Test fun sheetRimMovesWithTheSheet() {
        // Restructure P2-23c-2: YuSheet is in :core-android-design-system (same package).
        val s = File(listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }, "dev/asfakul/yumeiro/ui/components/YuSheet.kt").readText()
        val call = s.substringAfter("ModalBottomSheet(").substringBefore("sheetState = sheetState")
        assertFalse("no border on the ModalBottomSheet modifier (it stays at the screen top)", call.contains(".border("))
        assertTrue("the rim is drawn inside the sheet", s.contains(".sheetRim("))
        // No other code opens a Material sheet directly (each would need the same care).
        // Restructure P2-23c-2: the app's and every module's sources (SourceTree), so the sheet's new home is read too.
        val others = dev.asfakul.yumeiro.testing.SourceTree.kotlinFiles().filter { it.name != "YuSheet.kt" }
            .filter { f -> f.readText().contains("ModalBottomSheet(") }.map { it.name }.toList()
        assertTrue("only YuSheet calls ModalBottomSheet: $others", others.isEmpty())
    }
}
