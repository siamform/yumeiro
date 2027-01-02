/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P2-6: the allowlist rules of the app's `security.TrustedSources`, moved unchanged. They decide which URLs
 * count as the project's own GitHub repository: the Playlist Market, Extension Market and default-streams catalogs
 * (bot-only branches) and the self-updater (GitHub Releases).
 *
 * The rules take a URL already parsed ([ParsedUrl]: scheme, host, port, path segments), so the app's OkHttp parsing stays
 * exactly as it was, and this module needs no HTTP library. The fetch itself stays in the app until the network
 * module moves (P2-9).
 */
object TrustedUrls {
    const val OWNER = "siamform"
    const val REPO = "yumeiro"

    private const val RAW_HOST = "raw.githubusercontent.com"

    /** Bot-only branches the app reads catalogs from. */
    private val CATALOG_BRANCHES = setOf("market", "streams", "extensions", "feed")

    /** A URL already parsed by the caller: scheme is HTTPS, lower-case host, effective port, decoded path segments. */
    data class ParsedUrl(val https: Boolean, val host: String, val port: Int, val segments: List<String>)

    /** True for `https://raw.githubusercontent.com/siamform/yumeiro/{market|streams|extensions|feed}/…` on port 443. */
    fun isOfficialCatalog(url: ParsedUrl): Boolean {
        if (!url.https || url.host != RAW_HOST || url.port != 443) return false
        val s = url.segments
        return s.size >= 4 && s[0] == OWNER && s[1] == REPO && s[2] in CATALOG_BRANCHES && s.none { it == ".." || it == "." }
    }

    /**
     * Release asset URLs as published by the GitHub API for [owner]/[repo], HTTPS on port 443:
     *  - `https://github.com/{owner}/{repo}/releases/download/{tag}/{file}` (browser URL)
     *  - `https://api.github.com/repos/{owner}/{repo}/releases/assets/{id}` (API URL)
     */
    fun isOfficialReleaseAsset(url: ParsedUrl, owner: String = OWNER, repo: String = REPO): Boolean {
        if (!url.https || url.port != 443) return false
        return when (url.host) {
            "github.com" -> isBrowserAsset(url.segments, owner, repo)
            "api.github.com" -> isApiAsset(url.segments, owner, repo)
            else -> false
        }
    }

    private fun isBrowserAsset(s: List<String>, owner: String, repo: String): Boolean =
        s.size >= 6 && s[0].equals(owner, true) && s[1].equals(repo, true) && s[2] == "releases" && s[3] == "download"

    private fun isApiAsset(s: List<String>, owner: String, repo: String): Boolean =
        s.size == 6 && s[0] == "repos" && s[1].equals(owner, true) && s[2].equals(repo, true) &&
            s[3] == "releases" && s[4] == "assets" && s[5].all(Char::isDigit)

    /** Hosts GitHub redirects release downloads to (signed, short-lived URLs), HTTPS only. */
    fun isGitHubDownloadHost(https: Boolean, host: String): Boolean {
        if (!https) return false
        return host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com")
    }
}
