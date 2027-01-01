/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.adchain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-14: the ad list and the file hosts are `:app` code, so AdChainDestinations reads them through two hooks
 * MTApplication sets. Unwired, a walk must open nothing; wired, the hooks decide (the refusal, the end of the chain and
 * AdChainPages' "Continue" link). The walk itself is AdChain28Test in `:app`, with the real lists.
 */
class AdChainHooksTest {
    private val ad = AdChainDestinations.isAd
    private val file = AdChainDestinations.isFileLink
    @After fun tearDown() { AdChainDestinations.isAd = ad; AdChainDestinations.isFileLink = file }

    private val page = """<p>Your link is almost ready</p><a href="https://next.example/step">Continue</a>"""

    @Test fun untilTheAppWiresThemEveryAddressIsRefusedAndNothingIsAFileHost() {
        assertEquals("ad", AdChainDestinations.refusal("https://shrinkme.click/alwf74z"))
        assertFalse(AdChainDestinations.isMediaOrFileHost("https://pixeldrain.com/u/AbCdEf12"))
        assertTrue("a media file is still a media file", AdChainDestinations.isMediaOrFileHost("https://cdn.example/a.mp4"))
        assertNull("no Continue link is followed", AdChainPages.classify("https://gate.example/x", page).next)
        assertEquals("local address", AdChainDestinations.refusal("http://192.168.1.1/admin")) // checked before the hook
    }

    @Test fun onceWiredTheHooksDecide() {
        AdChainDestinations.isAd = { "ads.example" in it }
        AdChainDestinations.isFileLink = { "files.example" in it }
        assertEquals("ad", AdChainDestinations.refusal("https://ads.example/click"))
        assertNull(AdChainDestinations.refusal("https://shrinkme.click/alwf74z"))
        assertTrue(AdChainDestinations.isMediaOrFileHost("https://files.example/d/1"))
        assertFalse(AdChainDestinations.isMediaOrFileHost("https://other.example/d/1"))
        assertEquals("https://next.example/step", AdChainPages.classify("https://gate.example/x", page).next)
        AdChainDestinations.isAd = { "next.example" in it }
        assertNull("an ad Continue link is not followed", AdChainPages.classify("https://gate.example/x", page).next)
    }
}
