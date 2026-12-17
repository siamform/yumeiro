/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

// Precompiled once (never during composition, scrolling or per call): see docs/STABILITY-R15.md.
private val RX_PAGES_NUMBERED = Regex(
    """(?:^|[^\p{L}])(?:episodes?|eps?|chapters?|chap|ch|capitulo|capítulo|episodio|bölüm|পর্ব|এপিসোড)\s*\.?\s*[-#:]?\s*(\d{1,5}(?:\.\d{1,2})?)(?!\d)""",
    RegexOption.IGNORE_CASE,
)
private val RX_PAGES_URL_NUMBER = Regex("""(?<![a-z])(?:episode|ep|chapter|chap|ch)[-_]?(\d{1,5}(?:[.-]\d{1,2})?)(?![\d])|/c(\d{2,5}(?:\.\d)?)/?$""", RegexOption.IGNORE_CASE)
private val RX_PAGES_PAGE_PARAM = Regex("""([?&](?:page|p|pg)=)(\d+)|(/page/)(\d+)""", RegexOption.IGNORE_CASE)
private val RX_PAGES_SCRIPT_IMAGE = Regex("""https?:\\?/\\?/[^"'\s<>]+?\.(?:jpe?g|png|webp|avif)(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
private val RX_PAGES_NOT_PAGE_IMAGE = Regex("""logo|avatar|icon|banner|emoji|sprite|/ads?/|loading|spinner|placeholder|thumb_|-150x|-300x""", RegexOption.IGNORE_CASE)

/**
 * r55 item 33: the parts of a website page that are not title cards, shared by its video, manga and novel sources.
 *
 * - [numbered]: a list of links that each open one numbered episode or chapter ("Episode 6", "Chapter 264", `/c012/`).
 * - [images]: the pictures of one manga chapter, in reading order.
 * - [text]: the story text of one novel chapter.
 * - [next] / [lastPage] / [pageOf]: the site's own paging links.
 *
 * Every list is taken from the one part of the page that holds most of them (so a sidebar of other titles'
 * latest chapters never mixes in). Pure (Jsoup only), unit tested on saved pages.
 */
object SitePages {
    data class Numbered(val url: String, val name: String, val number: Float)

    private const val MIN_ITEMS = 2
    private const val UP = 6
    private const val SHARE = 0.8

    /** The episode / chapter links of a title page, in page order. */
    fun numbered(root: Element, pageUrl: String): List<Numbered> {
        val host = SiteText.host(pageUrl) ?: return emptyList()
        val self = pageUrl.substringBefore('#').trimEnd('/')
        val found = LinkedHashMap<Element, Numbered>()
        for (a in root.select("a[href]")) {
            val url = a.absUrl("href").substringBefore('#')
            if (url.trimEnd('/') == self || !sameSite(url, host) || !SiteCards.isTitlePage(url, host)) continue
            val label = SiteCards.cleanTitle(a.text().ifBlank { a.attr("title") })
            val n = numberIn(label) ?: numberIn(a.attr("title")) ?: urlNumber(url) ?: continue
            found[a] = Numbered(url, label.take(80).ifBlank { "#" + fmt(n) }, n)
        }
        if (found.size < MIN_ITEMS) return emptyList()
        // Links of this title only (their address holds the title page's name), when enough do.
        val slug = slugOf(pageUrl)
        val own = if (slug == null) found else found.filterValues { it.url.lowercase().contains(slug) }.takeIf { it.size >= MIN_ITEMS } ?: found
        val inside = mostOf(own.keys.toList())
        return own.filterKeys { k -> inside == null || k.parents().contains(inside) }.values
            .distinctBy { it.url }.distinctBy { it.number }.toList().takeIf { it.size >= MIN_ITEMS }.orEmpty()
    }

    /** The number of an episode / chapter label ("Made in Korea Episode 6 Soft Sub" → 6), or null. */
    fun numberIn(label: String): Float? = RX_PAGES_NUMBERED.find(label)?.groupValues?.get(1)?.toFloatOrNull()

    /** A link that opens one episode / chapter rather than a title. */
    fun chapterLike(a: Element): Boolean = numberIn(a.text()) != null || numberIn(a.attr("title")) != null || urlNumber(a.absUrl("href")) != null

    private fun urlNumber(url: String): Float? {
        val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
        val m = RX_PAGES_URL_NUMBER.find(path) ?: return null
        return (m.groupValues[1].ifEmpty { m.groupValues[2] }).replace('-', '.').toFloatOrNull()
    }

    /** The last path word of a title page (`/series/made-in-korea/` → `made-in-korea`), when long enough to mean it. */
    private fun slugOf(url: String): String? {
        val seg = runCatching { java.net.URI(url).path }.getOrNull().orEmpty().split('/').lastOrNull { it.isNotBlank() } ?: return null
        return seg.substringBeforeLast(".html").substringBeforeLast(".php").lowercase().takeIf { it.length >= 4 && it.any(Char::isLetter) }
    }

    private fun fmt(n: Float) = if (n % 1f == 0f) n.toInt().toString() else n.toString()

    /**
     * The deepest element that still holds most ([SHARE]) of [items]: the list itself, not the page around it.
     * Null when they share no element below the body.
     */
    private fun mostOf(items: List<Element>): Element? {
        val counts = HashMap<Element, Int>()
        for (e in items) e.parents().take(UP).forEach { p -> if (p.tagName() != "body" && p.tagName() != "html") counts[p] = (counts[p] ?: 0) + 1 }
        val best = counts.values.maxOrNull() ?: return null
        if (best < MIN_ITEMS) return null
        return counts.filterValues { it >= best * SHARE }.keys.maxByOrNull { it.parents().size }
    }

    /** The pictures of a manga chapter page, in order: its largest group of images, else image addresses in its scripts. */
    fun images(doc: Document): List<String> {
        val imgs = doc.select("img").mapNotNull { img -> SiteCards.posterOf(img)?.takeIf { !RX_PAGES_NOT_PAGE_IMAGE.containsMatchIn(it) }?.let { img to it } }
        val inside = mostOf(imgs.map { it.first })
        val grouped = imgs.filter { (img, _) -> inside != null && img.parents().contains(inside) }.map { it.second }.distinct()
        if (grouped.size >= MIN_ITEMS) return grouped
        val scripted = doc.select("script").flatMap { s -> RX_PAGES_SCRIPT_IMAGE.findAll(s.data()).map { it.value.replace("\\/", "/") }.toList() }
            .filter { !RX_PAGES_NOT_PAGE_IMAGE.containsMatchIn(it) }.distinct()
        return if (scripted.size >= 3) scripted else grouped
    }

    /** The story text of a novel chapter page: the block with the most paragraph text, as clean HTML. Null when none. */
    fun text(doc: Document): String? {
        val body = doc.body().clone()
        body.select("script, style, noscript, iframe, ins, form, button, nav, header, footer, aside, .ads, .adsbygoogle, [class*=advert], [id*=advert]").remove()
        val best = body.select("div, article, section, main").maxByOrNull { el ->
            el.children().filter { it.tagName() == "p" }.sumOf { it.text().length } + el.textNodes().sumOf { it.text().trim().length }
        } ?: return null
        val paras = best.children().filter { it.tagName() == "p" && it.text().isNotBlank() }
        val html = if (paras.size >= 3) paras.joinToString("") { "<p>" + it.html() + "</p>" }
        else best.html().takeIf { best.text().length >= MIN_TEXT }
        return html?.takeIf { it.isNotBlank() }
    }

    private const val MIN_TEXT = 200

    /** The address of the listing's page [page] + 1, from its own paging links; null on the last page. */
    fun next(doc: Document, pageUrl: String, page: Int): String? {
        val host = SiteText.host(pageUrl) ?: return null
        val self = pageUrl.trimEnd('/')
        fun ok(u: String?) = u?.takeIf { it.isNotBlank() && it.trimEnd('/') != self && sameSite(it, host) }
        ok(doc.selectFirst("link[rel=next], a[rel=next]")?.absUrl("href"))?.let { return it }
        val links = doc.select("a[href]")
        ok(links.firstOrNull { a -> a.className().contains("next", true) || a.text().trim().lowercase() in NEXT_WORDS }?.absUrl("href"))?.let { return it }
        val want = (page + 1).toString()
        return ok(links.firstOrNull { a -> a.text().trim() == want && a.parents().take(3).any { p -> p.className().contains("pag", true) || p.tagName() == "nav" } }?.absUrl("href"))
    }

    private val NEXT_WORDS = setOf("next", "next »", "next ›", "next page", "›", "»", ">", "older posts", "next >", "next>>")

    /** The highest page number the paging links of [doc] go to (1 when there are none) and one such link. */
    fun lastPage(doc: Document, pageUrl: String): Pair<Int, String?> {
        val host = SiteText.host(pageUrl) ?: return 1 to null
        var best = 1
        var link: String? = null
        for (a in doc.select("a[href]")) {
            val u = a.absUrl("href")
            if (!sameSite(u, host)) continue
            val m = RX_PAGES_PAGE_PARAM.find(u) ?: continue
            val n = (m.groupValues[2].ifEmpty { m.groupValues[4] }).toIntOrNull() ?: continue
            if (n > best && n < MAX_PAGES) { best = n; link = u }
        }
        return best to link
    }

    private const val MAX_PAGES = 5_000

    /** [link] (a paging link) turned into page [n]. */
    fun pageOf(link: String, n: Int): String = RX_PAGES_PAGE_PARAM.replace(link) { m ->
        if (m.groupValues[1].isNotEmpty()) m.groupValues[1] + n else m.groupValues[3] + n
    }

    private fun sameSite(url: String, host: String): Boolean = SiteText.host(url)?.let(SiteText::bare) == SiteText.bare(host)
}
