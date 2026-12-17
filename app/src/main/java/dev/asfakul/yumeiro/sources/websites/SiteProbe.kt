/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import kotlinx.serialization.Serializable
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

/** Adult menu groups are not made into home rows (their titles still show in the site's own listing). */
private val RX_PROBE_ADULT = Regex("""18\+|\badult|\bxxx|\bporn|\berotic""", RegexOption.IGNORE_CASE)

/**
 * Item 33: what kind of website a home page belongs to, and how to page, search and group it.
 *
 * - WordPress (any theme: `generator` WordPress or `wp-content/` links): search `/?s=…`, pages `/page/N/`,
 *   groups from its category / genre menu links.
 * - Any other site: search from its own search form (`<form>` with a search box), first page only.
 *
 * A site becomes a source only when its home page shows at least [MIN_CARDS] title cards. Pure.
 */
object SiteProbe {
    const val MIN_CARDS = 4
    private const val MAX_GROUPS = 6

    enum class Kind { WORDPRESS, GENERIC }

    @Serializable
    data class Group(val name: String, val url: String)

    /** How the engine reads one site. [search] holds `%s` for the words; null = the site can't be searched. */
    @Serializable
    data class Profile(
        val base: String,
        val name: String,
        val kind: Kind,
        val search: String? = null,
        val groups: List<Group> = emptyList(),
        val icon: String? = null,
    )

    sealed interface Result {
        data class Ok(val profile: Profile, val cards: Int) : Result
        data class NotASite(val why: Why) : Result
    }

    enum class Why { BROWSER_CHECK, NO_TITLES }

    fun probe(html: String, pageUrl: String): Result {
        val doc = Jsoup.parse(html, pageUrl)
        val cards = SiteCards.parse(doc, pageUrl).size
        return when {
            challenge(doc) -> Result.NotASite(Why.BROWSER_CHECK)
            cards < MIN_CARDS -> Result.NotASite(Why.NO_TITLES)
            else -> Result.Ok(profileOf(doc, pageUrl), cards)
        }
    }

    /** Cloudflare / DDoS-Guard "checking your browser" pages carry no titles. */
    fun challenge(doc: Document): Boolean =
        doc.title().let { it.contains("Just a moment", true) || it.contains("Attention Required", true) || it.contains("DDoS-Guard", true) } ||
            doc.selectFirst("#challenge-form, #cf-challenge-running, script[src*=challenge-platform]") != null

    private fun profileOf(doc: Document, pageUrl: String): Profile {
        val base = SiteText.origin(doc.location().ifBlank { pageUrl })
        val wp = doc.selectFirst("meta[name=generator][content^=WordPress]") != null || doc.html().contains("/wp-content/")
        val icon = doc.selectFirst("link[rel~=(?i)apple-touch-icon], link[rel~=(?i)icon]")?.absUrl("href")?.takeIf { it.isNotBlank() }
        return Profile(base, nameOf(doc, base), if (wp) Kind.WORDPRESS else Kind.GENERIC, if (wp) "$base/?s=%s" else searchForm(doc), groups(doc, base), icon)
    }

    fun nameOf(doc: Document, base: String): String {
        val og = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim().orEmpty()
        val title = doc.title().split(" | ", " – ", " - ", " — ", " :: ").first().trim()
        return listOf(og, title).firstOrNull { it.length in 2..40 } ?: SiteText.bare(SiteText.host(base) ?: base)
    }

    /** The site's own search box: its form action with the box's name, or null. */
    private fun searchForm(doc: Document): String? {
        val input = doc.selectFirst("form input[type=search][name], form input[name=s], form input[name=q], form input[name=query], form input[name=keyword], form input[name=search]")
        return input?.closest("form")?.let { form ->
            val action = form.absUrl("action").ifBlank { SiteText.origin(doc.location()) + "/" }
            action + (if (action.contains('?')) "&" else "?") + input.attr("name") + "=%s"
        }
    }

    /** Menu links to categories / genres (WordPress and most video themes), as extra home rows. */
    private fun groups(doc: Document, base: String): List<Group> = doc.select("nav a[href], .menu a[href], header a[href]")
        .map { Group(SiteCards.cleanTitle(it.text()), it.absUrl("href")) }
        .filter { g -> g.name.length in 2..30 && sameSite(g.url, base) && (g.url.contains("/category/") || g.url.contains("/genre/")) && !RX_PROBE_ADULT.containsMatchIn(g.name + " " + g.url) }
        .distinctBy { it.url }.take(MAX_GROUPS)

    private fun sameSite(url: String, base: String): Boolean =
        SiteText.host(url)?.let(SiteText::bare).let { it != null && it == SiteText.host(base)?.let(SiteText::bare) }

    /** The search link for [query]. */
    fun searchUrl(p: Profile, query: String): String? = p.search?.replace("%s", URLEncoder.encode(query.trim(), "UTF-8"))

    /** Page [page] (1-based) of a listing; null when the site has no pages beyond the first. */
    fun pageUrl(p: Profile, listing: String, page: Int): String? = when {
        page <= 1 -> listing
        p.kind != Kind.WORDPRESS -> null
        listing.contains("?s=") -> listing.replaceFirst("/?s=", "/page/$page/?s=")
        else -> listing.trimEnd('/') + "/page/$page/"
    }
}
