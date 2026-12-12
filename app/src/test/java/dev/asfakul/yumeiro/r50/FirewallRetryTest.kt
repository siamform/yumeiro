package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.online.web.BrowserCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r50 item 1: the "firewall" error on extensions that work in CloudStream. animepahe.pw (checked 12 Dec 2026) answers an
 * app's HTTP client with Cloudflare's "Sorry, you have been blocked" 403 while a browser on the same network gets a check
 * it passes. Such a page is classified BLOCKED (unchanged) but now earns one silent WebView pass, like CloudStream does
 * for every Cloudflare 403/503, and a block is never announced with a message.
 */
class FirewallRetryTest {
    private val blockPage = "<html><head><title>Attention Required! | Cloudflare</title></head><body><div id=\"cf-error-details\">" +
        "<h1>Sorry, you have been blocked</h1><script src=\"/cdn-cgi/challenge-platform/scripts/jsd/main.js\"></script></div></body></html>"

    @Test fun cloudflareBlockPageIsStillABlock() {
        assertEquals(BrowserCheck.Verdict.BLOCKED, BrowserCheck.classify(403, null, "cloudflare", true, blockPage))
    }

    @Test fun cloudflareBlocksGetOneWebViewPass() {
        assertTrue(BrowserCheck.retryBlocked(403, "cloudflare", true))
        assertTrue(BrowserCheck.retryBlocked(503, "cloudflare-nginx", false))
        assertTrue(BrowserCheck.retryBlocked(403, null, true))
    }

    @Test fun otherBlocksAreLeftAlone() {
        assertFalse(BrowserCheck.retryBlocked(403, "nginx", false))   // not Cloudflare
        assertFalse(BrowserCheck.retryBlocked(429, "cloudflare", true)) // rate limit: waiting helps, a WebView doesn't
        assertFalse(BrowserCheck.retryBlocked(200, "cloudflare", true))
    }

    @Test fun blocksAreNeverAnnounced() {
        assertTrue(BrowserCheck.QUIET_BLOCKS)
    }
}
