/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.diagnostics.MainThreadWatchdog
import dev.asfakul.yumeiro.online.BackgroundLoad
import dev.asfakul.yumeiro.online.ExtensionPopups
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r50 item 49 (v2.6.2, TECNO KC2 · Android 9: first screen after 13435 ms, main thread not responding 6748 ms and
 * 2518 ms · extension · framework only). WebView-building plugins wait for the first screen to settle, and a freeze
 * names the extension's code.
 */
class StartupWebViewHoldTest {
    @After fun reset() { ExtensionPopups.testExtensionPrefix = null }

    @Test fun webViewPluginWaitsUntilTheFirstScreenSettles() {
        assertTrue(BackgroundLoad.holdBack(background = false, settled = false) { true })
        assertFalse(BackgroundLoad.holdBack(background = false, settled = true) { true })
        assertTrue(BackgroundLoad.holdBack(background = true, settled = true) { true })
    }

    @Test fun ordinaryPluginNeverWaitsAndItsFileIsNotReadOnceSettled() {
        assertFalse(BackgroundLoad.holdBack(background = false, settled = false) { false })
        var read = false
        assertFalse(BackgroundLoad.holdBack(background = false, settled = true) { read = true; true })
        assertFalse("the file is read only when the answer depends on it", read)
    }

    @Test fun lowEndPhonesSettleLater() {
        assertEquals(2_000L, BackgroundLoad.settleDelayMs(false))
        assertEquals(6_000L, BackgroundLoad.settleDelayMs(true))
    }

    @Test fun aFreezeInExtensionCodeNamesTheExtension() {
        ExtensionPopups.testExtensionPrefix = "com.phisher98."
        val t = arrayOf(
            StackTraceElement("android.webkit.WebViewFactory", "getProvider", "W.java", 1),
            StackTraceElement("android.webkit.WebView", "<init>", "W.java", 2),
            StackTraceElement("com.phisher98.EnmaDecryptor\$startInit\$1", "run", "E.kt", 3),
            StackTraceElement("android.os.Handler", "dispatchMessage", "H.java", 4),
        )
        assertEquals("extension", MainThreadWatchdog.kindOf(t))
        val ext = MainThreadWatchdog.extensionFrames(t)
        assertEquals("com.phisher98.EnmaDecryptor\$startInit\$1.run", ext)
        assertEquals("extension code: $ext", MainThreadWatchdog.stallWhere(MainThreadWatchdog.appFrames(t), ext))
        // Our own frames still come first when there are any.
        assertEquals("HomeOnline.x:9", MainThreadWatchdog.stallWhere("HomeOnline.x:9", ext))
    }
}
