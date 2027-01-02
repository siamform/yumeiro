/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

/**
 * SO-16: Jellyfin, Emby and Plex posters saved before the fix (and stream addresses in history) carry the server's
 * sign-in token in the address. Sign-ins only travel inside a password-locked backup (B20 S7), so a backup without a
 * password takes `X-Plex-Token=`, `ApiKey=` and `api_key=` out of the addresses of the saved home servers. Other links
 * (an add-on address with its own key, for example) stay as they are. After a restore the posters load again:
 * `HomeServerArt.Mapper` adds the token for a saved server. Pure, no regex.
 */
internal object UrlTokenScrub {
    private val NAMES = listOf("X-Plex-Token", "ApiKey", "api_key")

    /** [s] without token parameters in addresses that start with one of [bases]; the same instance when there is none. */
    fun scrub(s: String, bases: List<String>): String {
        if (bases.isEmpty() || NAMES.none { s.contains("$it=") }) return s
        // Android's org.json writes "/" as "\/" inside JSON text, so a base is looked for in both forms.
        val forms = bases.flatMap { listOf("$it/", it.replace("/", "\\/") + "\\/") }.distinct()
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val form = forms.firstOrNull { s.startsWith(it, i) }
            if (form == null) { out.append(s[i]); i++; continue }
            var end = i + form.length
            while (end < s.length && !endsLink(s[end])) end++
            out.append(clean(s.substring(i, end)))
            i = end
        }
        return out.toString()
    }

    /** One address without its token parameters: "?t=x&a=1" → "?a=1", "&t=x" → "", "?t=x" → "". */
    internal fun clean(link: String): String {
        val out = StringBuilder(link.length)
        var i = 0
        while (i < link.length) {
            val c = link[i]
            val len = if (c == '?' || c == '&') tokenAt(link, i + 1) else 0
            if (len == 0) { out.append(c); i++; continue }
            var end = i + 1 + len
            while (end < link.length && !endsValue(link[end])) end++
            if (c == '?' && end < link.length && link[end] == '&') { out.append('?'); end++ }
            i = end
        }
        return out.toString()
    }

    private fun tokenAt(s: String, at: Int): Int = NAMES.firstOrNull { s.startsWith("$it=", at) }?.let { it.length + 1 } ?: 0

    private fun endsLink(c: Char) = c == '"' || c == '\'' || c == '<' || c.isWhitespace()

    private fun endsValue(c: Char) = c == '&' || c == '#' || c == '\\' || endsLink(c)
}
