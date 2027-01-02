/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.adchain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-14: the shortener walk is in `:feature-adchain` (its hook rules: AdChainHooksTest there). This keeps the
 * app's side: both hooks are set in MTApplication to the calls the code made before the move (the real walk with them
 * is AdChain28Test, in this module, since Robolectric runs MTApplication).
 */
class AdChainWiringTest {
    private val src = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test fun theAppSetsBothHooksToTheOriginalCalls() {
        val app = File(src, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        assertTrue(app.contains("dev.asfakul.yumeiro.adchain.AdChainDestinations.isAd = { url -> dev.asfakul.yumeiro.online.web.AdFilter.isAd(url) }"))
        val file = app.substringAfter("dev.asfakul.yumeiro.adchain.AdChainDestinations.isFileLink = { url ->", "").substringBefore("\n        }\n")
        assertTrue("isFileLink classifies with LinkHosts", file.contains("when (dev.asfakul.yumeiro.stream.LinkHosts.classify(url))"))
        for (k in listOf("LinkHosts.Direct", "LinkHosts.Browser", "LinkHosts.TelegramPost")) assertTrue("$k is a file host", file.contains("is dev.asfakul.yumeiro.stream.$k"))
        assertTrue(file.contains("-> true") && file.contains("else -> false"))
    }
}
