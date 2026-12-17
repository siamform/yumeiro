/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * r55 SEC: the YouTube sign-in (Settings > YouTube account) leaves the user's Google session in the WebView cookie
 * store, which script sources (SkyStream / Vega / Mangayomi JS, run through ScriptHost and JsBridge) can reach:
 * `getCookies(url)` read it and every script request carried it. A script must never see or use that session, so
 * Google and YouTube hosts get no cookies from (and give none to) the store on a script's behalf. The app's own
 * YouTube code is unaffected: it uses its sealed copy ([dev.asfakul.yumeiro.youtube.YtAccount]), not this path.
 */
object AccountCookies {
    /** youtube.com and its subdomains; google.<tld>, google.co.<cc>, google.com.<cc> and their subdomains. */
    fun isAccountHost(host: String?): Boolean {
        val h = host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        val labels = h.split('.')
        val g = labels.lastIndexOf("google")
        // google.com, google.de, google.co.uk, google.com.bd: one or two short public-suffix labels after "google".
        val suffix = if (g < 0) emptyList() else labels.drop(g + 1)
        return h == "youtube.com" || h.endsWith(".youtube.com") ||
            (suffix.size in 1..2 && suffix.all { it.length in 2..3 && it.all(Char::isLetter) })
    }

    fun isAccountUrl(url: String): Boolean = isAccountHost(runCatching { java.net.URI(url.trim()).host }.getOrNull())

    /** [inner] for every host except the account hosts, which neither read nor write cookies. */
    class ScriptJar(private val inner: CookieJar) : CookieJar {
        override fun loadForRequest(url: HttpUrl): List<Cookie> = if (isAccountHost(url.host)) emptyList() else inner.loadForRequest(url)
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (!isAccountHost(url.host)) inner.saveFromResponse(url, cookies)
        }
    }
}
