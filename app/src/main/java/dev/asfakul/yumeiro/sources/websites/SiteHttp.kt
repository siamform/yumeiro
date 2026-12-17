/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import dev.asfakul.yumeiro.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Item 33: reads website pages through Yumeiro's network client, as a phone browser asks for them. */
object SiteHttp {
    private const val MAX_BYTES = 6L * 1024 * 1024

    /** The page's text. */
    suspend fun fetch(url: String, referer: String?): String = page(url, referer).first

    /**
     * The page's text and the address it ended at (after redirects). A 403 / 503 answer is returned too:
     * that is how a browser check looks, and the probe says so instead of "not a site".
     */
    suspend fun page(url: String, referer: String?): Pair<String, String> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", com.lagradost.cloudstream3.USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .apply { referer?.let { header("Referer", it) } }.build()
        NetworkClient.get(WebsiteSources.contextOrNull()).newCall(req).execute().use { r ->
            if (!r.isSuccessful && r.code != 403 && r.code != 503) throw java.io.IOException("HTTP ${r.code}")
            if (r.body.contentLength() > MAX_BYTES) throw java.io.IOException("Page too large")
            // r55 SEC: a page sent without a length (chunked) is capped too, so a hostile site can't fill memory.
            val src = r.body.source()
            src.request(MAX_BYTES + 1)
            if (src.buffer.size > MAX_BYTES) throw java.io.IOException("Page too large")
            src.buffer.readString(r.body.contentType()?.charset() ?: Charsets.UTF_8) to r.request.url.toString()
        }
    }
}
