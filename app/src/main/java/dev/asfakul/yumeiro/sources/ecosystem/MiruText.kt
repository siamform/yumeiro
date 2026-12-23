/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.ecosystem

import dev.asfakul.yumeiro.sources.ecosystem.MiruLua.fn
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.Charset
import java.text.Normalizer

private val SPACES = Regex("\\s+")
private val BLANKS = Regex("\n{3,}")
private val BACKREF = Regex("\\\\(\\d)")
private val UESC = Regex("\\\\u([0-9a-fA-F]{4})")

/** #109 item 6: MiruTime's HTML, text, regex, URL and JSON functions (behaviour from the public plugin guide). */
object MiruText {
    const val MAX_BODY = 5L * 1024 * 1024

    fun capped(r: okhttp3.Response): ByteArray {
        val src = r.body.source()
        src.request(MAX_BODY + 1)
        return src.buffer.readByteArray(minOf(src.buffer.size, MAX_BODY))
    }

    fun decode(b: ByteArray, wanted: String?, declared: Charset?): String {
        val cs = wanted?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: declared ?: Charsets.UTF_8
        return String(b, cs)
    }

    fun install(t: LuaTable, baseUrl: String) {
        html(t, baseUrl)
        strings(t)
        urls(t)
        json(t)
    }

    // region HTML

    private fun parse(html: String, base: String) = Jsoup.parse(html, base)

    /** The element table of the guide: text, html, href, src, title, class, id + attr/select/get_text/get_html/remove. */
    fun element(e: Element, base: String): LuaTable {
        val t = LuaTable()
        t.set("text", e.text())
        t.set("html", e.html())
        t.set("outer_html", e.outerHtml())
        t.set("href", e.absUrl("href").ifEmpty { e.attr("href") })
        t.set("src", e.absUrl("src").ifEmpty { e.attr("src") })
        t.set("title", e.attr("title"))
        t.set("class", e.className())
        t.set("id", e.id())
        t.set("tag", e.tagName())
        t.fn("attr") { a -> LuaValue.valueOf(a.checkjstring(2).let { n -> if (n.startsWith("abs:")) e.absUrl(n.removePrefix("abs:")) else e.attr(n) }) }
        t.fn("select") { a -> list(e.select(a.checkjstring(2)), base) }
        t.fn("get_text") { LuaValue.valueOf(e.text()) }
        t.fn("get_html") { LuaValue.valueOf(e.html()) }
        t.fn("remove") { e.remove(); LuaValue.NIL }
        return t
    }

    private fun list(es: List<Element>, base: String) = LuaTable().also { out -> es.forEachIndexed { i, e -> out.set(i + 1, element(e, base)) } }

    private fun select(html: String, sel: String, base: String): List<Element> =
        runCatching { parse(html, base).select(sel) }.getOrElse { throw LuaError("Bad selector '$sel': ${it.message}") }

    private fun html(t: LuaTable, base: String) {
        t.fn("html_parse") { a ->
            val d = parse(a.checkjstring(1), base)
            LuaTable().also { it.set("text", d.text()); it.set("html", d.html()); it.set("title", d.title()); it.set("body", d.body().html()) }
        }
        t.fn("html_select") { a -> list(select(a.optjstring(1, ""), a.checkjstring(2), base), base) }
        t.fn("html_select_first") { a -> select(a.optjstring(1, ""), a.checkjstring(2), base).firstOrNull()?.let { element(it, base) } ?: LuaValue.NIL }
        t.fn("html_attr") { a ->
            val e = select(a.optjstring(1, ""), a.checkjstring(2), base).firstOrNull()
            val n = a.checkjstring(3)
            LuaValue.valueOf(e?.let { if (n.startsWith("abs:")) it.absUrl(n.removePrefix("abs:")) else it.attr(n) }.orEmpty())
        }
        t.fn("html_text") { a -> LuaValue.valueOf(text(parse(a.optjstring(1, ""), base).body())) }
        t.fn("html_remove") { a ->
            val d = parse(a.optjstring(1, ""), base)
            (2..a.narg()).forEach { i -> runCatching { d.select(a.checkjstring(i)).remove() } }
            LuaValue.valueOf(d.body().html())
        }
        t.fn("detect_pagination") { a ->
            val d = parse(a.optjstring(1, ""), base)
            val next = d.selectFirst("a[rel=next], link[rel=next], .pagination .next a, a.next, li.next a")
            LuaTable().also { it.set("hasNext", LuaValue.valueOf(next != null)); it.set("next_url", next?.absUrl("href").orEmpty()) }
        }
    }

    private val blocks = setOf("p", "div", "br", "h1", "h2", "h3", "h4", "h5", "h6", "li", "tr", "blockquote", "section", "article", "hr")

    /** Text with paragraphs kept: a line break after each block element and `<br>`, at most one blank line. */
    fun text(root: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            when (n) {
                is TextNode -> sb.append(n.text())
                is Element -> {
                    val block = n.tagName().lowercase() in blocks
                    if (block && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                    n.childNodes().forEach(::walk)
                    if (block && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                }
            }
        }
        root.childNodes().forEach(::walk)
        return sb.toString().lines().joinToString("\n") { it.trim() }.replace(BLANKS, "\n\n").trim()
    }

    // endregion

    // region strings

    fun clean(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).replace('\u00A0', ' ').replace(SPACES, " ").trim()

    private fun strings(t: LuaTable) {
        t.fn("string_clean") { a -> LuaValue.valueOf(clean(a.optjstring(1, ""))) }
        t.fn("string_trim") { a -> LuaValue.valueOf(a.optjstring(1, "").trim()) }
        t.fn("string_normalize") { a -> LuaValue.valueOf(Normalizer.normalize(a.optjstring(1, ""), Normalizer.Form.NFKC)) }
        t.fn("string_lower") { a -> LuaValue.valueOf(a.optjstring(1, "").lowercase()) }
        t.fn("string_split") { a ->
            val parts = a.optjstring(1, "").split(a.optjstring(2, ","))
            LuaTable().also { out -> parts.forEachIndexed { i, p -> out.set(i + 1, p) } }
        }
        t.fn("string_starts_with") { a -> LuaValue.valueOf(a.optjstring(1, "").startsWith(a.optjstring(2, ""))) }
        t.fn("string_ends_with") { a -> LuaValue.valueOf(a.optjstring(1, "").endsWith(a.optjstring(2, ""))) }
        t.fn("regex_replace") { a -> LuaValue.valueOf(regex(a.checkjstring(2)).replace(a.optjstring(1, ""), javaReplacement(a.optjstring(3, "")))) }
        t.fn("regex_match") { a ->
            val ms = regex(a.checkjstring(2)).findAll(a.optjstring(1, "")).toList()
            LuaTable().also { out ->
                ms.forEachIndexed { i, m -> out.set(i + 1, if (m.groupValues.size > 1) LuaTable().also { g -> m.groupValues.forEachIndexed { j, v -> g.set(j + 1, v) } } else LuaValue.valueOf(m.value)) }
            }
        }
        t.fn("unescape_unicode") { a -> LuaValue.valueOf(UESC.replace(a.optjstring(1, "")) { it.groupValues[1].toInt(16).toChar().toString() }) }
    }

    private fun regex(p: String) = runCatching { dev.asfakul.yumeiro.text.RegexCache.get(p) }.getOrElse { throw LuaError("Bad pattern: ${it.message}") }

    /** `$1` and `\1` both mean group 1 (Lua-style plugins use either). */
    private fun javaReplacement(r: String) = r.replace(BACKREF, "\\$$1")

    // endregion

    // region URL + JSON

    private fun urls(t: LuaTable) {
        t.fn("url_encode") { a -> LuaValue.valueOf(URLEncoder.encode(a.optjstring(1, ""), "UTF-8").replace("+", "%20")) }
        t.fn("url_encode_charset") { a -> LuaValue.valueOf(URLEncoder.encode(a.optjstring(1, ""), a.optjstring(2, "UTF-8")).replace("+", "%20")) }
        t.fn("url_decode") { a -> LuaValue.valueOf(runCatching { URLDecoder.decode(a.optjstring(1, ""), "UTF-8") }.getOrDefault(a.optjstring(1, ""))) }
        t.fn("url_resolve") { a -> LuaValue.valueOf(resolve(a.optjstring(1, ""), a.optjstring(2, ""))) }
    }

    fun resolve(base: String, href: String): String = runCatching { URI(base).resolve(href.trim().replace(" ", "%20")).toString() }.getOrDefault(href)

    private fun json(t: LuaTable) {
        val j = RepoFormats.json
        t.fn("json_parse") { a -> runCatching { MiruLua.fromJson(j.parseToJsonElement(a.optjstring(1, ""))) }.getOrDefault(LuaValue.NIL) }
        t.fn("json_stringify") { a -> runCatching { LuaValue.valueOf(MiruLua.toJson(a.arg1()).toString()) }.getOrDefault(LuaValue.NIL) }
        t.fn("json_encode") { a -> LuaValue.valueOf(MiruLua.toJson(a.arg1(), strict = true).toString()) }
    }

    // endregion
}
