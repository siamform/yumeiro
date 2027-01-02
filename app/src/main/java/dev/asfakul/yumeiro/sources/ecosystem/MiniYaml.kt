/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.ecosystem

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * #109 item 6: the small YAML subset MiruTime repositories are written in (`index.yaml`): block mappings, block
 * lists of mappings, `[a, b]` flow lists, quoted and plain scalars, `#` comments. Anything else (anchors, multi-line
 * scalars, documents) is not part of that format and reads as nothing.
 */
object MiniYaml {
    private class Line(val indent: Int, val text: String)

    fun parse(text: String): JsonElement? = runCatching {
        val lines = text.replace("\r\n", "\n").split('\n').mapNotNull { raw ->
            val t = stripComment(raw).trimEnd()
            if (t.isBlank() || t.trim() == "---") null else Line(t.length - t.trimStart().length, t.trim())
        }
        if (lines.isEmpty()) return null
        val (v, end) = block(lines, 0, lines[0].indent)
        v.takeIf { end == lines.size }
    }.getOrNull()

    private fun stripComment(s: String): String {
        var q: Char? = null
        var cut = s.length
        for ((i, c) in s.withIndex()) {
            when {
                q != null -> if (c == q) q = null
                c == '"' || c == '\'' -> q = c
                c == '#' && (i == 0 || s[i - 1].isWhitespace()) -> { cut = i; break }
            }
        }
        return s.substring(0, cut)
    }

    private fun isItem(l: Line) = l.text.startsWith("- ") || l.text == "-"

    private fun block(ls: List<Line>, start: Int, indent: Int): Pair<JsonElement, Int> =
        if (isItem(ls[start])) list(ls, start, indent) else map(ls, start, indent)

    private fun list(ls: List<Line>, start: Int, indent: Int): Pair<JsonElement, Int> {
        val out = ArrayList<JsonElement>()
        var i = start
        while (i < ls.size && ls[i].indent == indent && isItem(ls[i])) {
            val rest = ls[i].text.removePrefix("-").trimStart()
            val inner = indent + (ls[i].text.length - rest.length)
            if (rest.isEmpty()) {
                if (i + 1 < ls.size && ls[i + 1].indent > indent) { val (v, e) = block(ls, i + 1, ls[i + 1].indent); out += v; i = e } else { out += JsonNull; i++ }
            } else if (keyOf(rest) != null) {
                // "- key: v" starts a mapping whose other keys sit at the column of "key".
                val sub = listOf(Line(inner, rest)) + ls.subList(i + 1, ls.size)
                val (v, used) = map(sub, 0, inner)
                out += v; i += used
            } else { out += scalar(rest); i++ }
        }
        return JsonArray(out) to i
    }

    private fun map(ls: List<Line>, start: Int, indent: Int): Pair<JsonElement, Int> {
        val out = LinkedHashMap<String, JsonElement>()
        var i = start
        while (i < ls.size && ls[i].indent == indent && !ls[i].text.startsWith("- ")) {
            val (k, rest) = keyOf(ls[i].text) ?: error("not a mapping")
            i++
            out[k] = when {
                rest.isNotEmpty() -> scalar(rest)
                i < ls.size && (ls[i].indent > indent || (ls[i].indent == indent && ls[i].text.startsWith("- "))) -> {
                    val (v, e) = block(ls, i, ls[i].indent); i = e; v
                }
                else -> JsonNull
            }
        }
        return JsonObject(out) to i
    }

    /** `key: value` → (key, value); a quoted key may hold `: `. Not a key line → null. */
    private fun keyOf(t: String): Pair<String, String>? {
        val q = t.firstOrNull()
        val split: Pair<String, String>? = if (q == '"' || q == '\'') {
            t.indexOf(q, 1).takeIf { it > 0 }?.let { end -> t.substring(1, end) to t.substring(end + 1) }
        } else {
            val c = t.indexOf(": ").takeIf { it > 0 } ?: if (t.endsWith(":")) t.length - 1 else -1
            if (c > 0) t.substring(0, c) to t.substring(c) else null
        }
        return split?.takeIf { it.second.startsWith(":") }?.let { (k, after) -> k.trim() to after.removePrefix(":").trim() }
    }

    private fun quoted(s: String, q: Char) = s.length >= 2 && s.first() == q && s.last() == q

    private fun scalar(s: String): JsonElement = when {
        s.startsWith("[") && s.endsWith("]") -> JsonArray(splitFlow(s.substring(1, s.length - 1)).map(::scalar))
        quoted(s, '"') -> JsonPrimitive(s.substring(1, s.length - 1).replace("\\\"", "\"").replace("\\\\", "\\"))
        quoted(s, '\'') -> JsonPrimitive(s.substring(1, s.length - 1).replace("''", "'"))
        s == "true" -> JsonPrimitive(true)
        s == "false" -> JsonPrimitive(false)
        s == "null" || s == "~" -> JsonNull
        else -> s.toLongOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(s)
    }

    private fun splitFlow(s: String): List<String> {
        val parts = ArrayList<String>()
        val cur = StringBuilder()
        var q: Char? = null
        for (c in s) {
            when {
                q != null -> { cur.append(c); if (c == q) q = null }
                c == '"' || c == '\'' -> { q = c; cur.append(c) }
                c == ',' -> { parts += cur.toString().trim(); cur.clear() }
                else -> cur.append(c)
            }
        }
        if (cur.isNotBlank()) parts += cur.toString().trim()
        return parts.filter { it.isNotEmpty() }
    }
}
