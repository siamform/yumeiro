/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import android.app.ActivityManager.RunningAppProcessInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** r48 item 34: background-only processes don't load plugins that build WebViews (freeze-1796958075974). */
class BackgroundLoadTest {
    private fun cs3(vararg classes: Pair<String, List<TestDex.Op>>): File {
        val f = File.createTempFile("ext", ".cs3"); f.deleteOnExit()
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("manifest.json")); z.write("{}".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("classes.dex")); z.write(TestDex.build(mapOf(*classes))); z.closeEntry()
        }
        return f
    }

    @Test fun streamPlayShapeBuildsWebViews() {
        val f = cs3("Lcom/phisher98/EnmaDecryptor\$startInit\$1;" to listOf(TestDex.Invoke("Landroid/webkit/WebView;", "<init>")))
        assertTrue(BackgroundLoad.referencesWebViewInit(f))
    }

    @Test fun ordinaryPluginLoadsInTheBackground() {
        val f = cs3("Lcom/x/Provider;" to listOf(TestDex.Invoke("Ljava/lang/String;", "length"), TestDex.Wide))
        assertFalse(BackgroundLoad.referencesWebViewInit(f))
    }

    @Test fun onlyBackgroundImportanceWaits() {
        assertFalse(BackgroundLoad.importanceIsBackground(RunningAppProcessInfo.IMPORTANCE_FOREGROUND))
        assertFalse(BackgroundLoad.importanceIsBackground(RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE))
        assertTrue(BackgroundLoad.importanceIsBackground(RunningAppProcessInfo.IMPORTANCE_SERVICE))
        assertTrue(BackgroundLoad.importanceIsBackground(RunningAppProcessInfo.IMPORTANCE_CACHED))
    }
}
