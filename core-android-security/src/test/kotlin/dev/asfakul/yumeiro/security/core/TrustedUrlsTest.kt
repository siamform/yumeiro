/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-6: the trust-boundary allowlist moved from the app's TrustedSources, unchanged. The inputs are parsed
 * URLs (the app parses with OkHttp; `UpdaterLogicTest` there covers the same rules through the URL strings).
 */
class TrustedUrlsTest {
    private val raw = "raw.githubusercontent.com"
    private fun seg(path: String) = path.trim('/').split('/')
    private fun cat(path: String, https: Boolean = true, host: String = raw, port: Int = 443) =
        TrustedUrls.isOfficialCatalog(url(host, path, https, port))
    private fun url(host: String, path: String, https: Boolean = true, port: Int = 443) =
        TrustedUrls.ParsedUrl(https, host, port, seg(path))
    private fun rel(host: String, path: String, https: Boolean = true, port: Int = 443) =
        TrustedUrls.isOfficialReleaseAsset(url(host, path, https, port))

    @Test fun catalogsOnlyFromTheBotBranchesOfTheRepository() {
        for (b in listOf("market", "streams", "extensions", "feed")) {
            assertTrue(b, cat("siamform/yumeiro/$b/index.json"))
        }
        assertFalse("main is not a catalog branch", cat("siamform/yumeiro/main/x.json"))
        assertFalse("http", cat("siamform/yumeiro/market/x.json", https = false))
        assertFalse("port", cat("siamform/yumeiro/market/x.json", port = 8443))
        assertFalse("host", cat("siamform/yumeiro/market/x.json", host = "raw.githubusercontent.com.evil.io"))
        assertFalse("owner", cat("attacker/yumeiro/market/x.json"))
        assertFalse("owner case", cat("Siamform/yumeiro/market/x.json"))
        assertFalse("repo", cat("siamform/other/market/x.json"))
        assertFalse("no file", cat("siamform/yumeiro/market"))
        assertFalse("dot-dot", cat("siamform/yumeiro/market/../x.json"))
        assertFalse("dot", cat("siamform/yumeiro/market/./x.json"))
    }

    @Test fun releaseAssetsFromBothGitHubForms() {
        val browser = "siamform/yumeiro/releases/download/v2.7.3/yumeiro.apk"
        assertTrue(rel("github.com", browser))
        assertTrue("owner and repo ignore case on github.com",
            rel("github.com", "SiamForm/Yumeiro/releases/download/v1/a.apk"))
        assertTrue(rel("api.github.com", "repos/siamform/yumeiro/releases/assets/123"))
        assertFalse("http", rel("github.com", browser, https = false))
        assertFalse("port", rel("github.com", browser, port = 444))
        assertFalse("host", rel("github.com.evil.io", browser))
        assertFalse("owner", rel("github.com", "attacker/yumeiro/releases/download/v1/a.apk"))
        assertFalse("not a download", rel("github.com", "siamform/yumeiro/releases/tag/v1/a"))
        assertFalse("too short", rel("github.com", "siamform/yumeiro/releases/download/v1"))
        assertFalse("asset id", rel("api.github.com", "repos/siamform/yumeiro/releases/assets/1a"))
        assertFalse("api extra segment", rel("api.github.com", "repos/siamform/yumeiro/releases/assets/1/x"))
        val fork = url("github.com", "me/fork/releases/download/v1/a.apk")
        assertTrue("another repo when asked", TrustedUrls.isOfficialReleaseAsset(fork, "me", "fork"))
        assertFalse("the default repo rejects the fork", TrustedUrls.isOfficialReleaseAsset(fork))
    }

    @Test fun downloadHostsAreGitHubOverHttpsOnly() {
        assertTrue(TrustedUrls.isGitHubDownloadHost(true, "github.com"))
        assertTrue(TrustedUrls.isGitHubDownloadHost(true, "api.github.com"))
        assertTrue(TrustedUrls.isGitHubDownloadHost(true, "release-assets.githubusercontent.com"))
        assertFalse(TrustedUrls.isGitHubDownloadHost(false, "objects.githubusercontent.com"))
        assertFalse(TrustedUrls.isGitHubDownloadHost(true, "githubusercontent.com.evil.io"))
        assertFalse(TrustedUrls.isGitHubDownloadHost(true, "evilgithub.com"))
        assertFalse("a subdomain, not a suffix", TrustedUrls.isGitHubDownloadHost(true, "evilgithubusercontent.com"))
    }
}
