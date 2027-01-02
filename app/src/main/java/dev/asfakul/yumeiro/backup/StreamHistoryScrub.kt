/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import org.json.JSONArray
import org.json.JSONObject

/**
 * ST-02 (prompt 031): Play Link and Live TV history (`mt_streams`, keys `history` and `live_history`) keep each stream's
 * site cookie, sign-in headers and ClearKey keys. Sign-ins only travel inside a password-locked backup (B20 S7), so a
 * backup without a password carries this history without them. Pure.
 */
internal object StreamHistoryScrub {
    private const val FILE = "mt_streams"
    private val KEYS = setOf("history", "live_history")
    private val SECRET_FIELDS = listOf("cookie", "clearkeys")
    private val SECRET_HEADERS = setOf("cookie", "authorization", "proxy-authorization", "x-api-key")

    /** Whether [key] of prefs file [file] (a profile's `name@pN` too) holds stream history. */
    fun applies(file: String, key: String): Boolean = file.substringBefore("@p") == FILE && key in KEYS

    /** [json] (a history list) without cookies, sign-in headers and keys. A list that does not parse goes as empty. */
    fun scrub(json: String): String {
        val list = runCatching { JSONArray(json) }.getOrNull() ?: return "[]"
        val out = JSONArray()
        for (i in 0 until list.length()) list.optJSONObject(i)?.let { out.put(clean(it)) }
        return out.toString()
    }

    private fun clean(o: JSONObject): JSONObject {
        val copy = JSONObject(o.toString())
        SECRET_FIELDS.forEach { copy.remove(it) }
        val h = copy.optJSONObject("headers") ?: return copy
        val kept = JSONObject()
        h.keys().forEach { k -> if (k.lowercase() !in SECRET_HEADERS) kept.put(k, h.opt(k)) }
        if (kept.length() > 0) copy.put("headers", kept) else copy.remove("headers")
        return copy
    }
}
