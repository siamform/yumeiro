/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.manga

/** A manga / manhwa / comic / webtoon item in a list. */
data class MangaItem(val providerId: String, val url: String, val title: String, val cover: String?)

data class MangaListPage(val items: List<MangaItem>, val hasNext: Boolean)

data class MangaDetails(
    val providerId: String,
    val url: String,
    val title: String,
    val cover: String?,
    val author: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val status: String? = null,
)

data class MangaChapter(
    val url: String,
    val name: String,
    val number: Float = -1f,
    val dateUpload: Long = 0,
    val scanlator: String? = null,
)

/** One page of a chapter. [imageUrl] may be null until [MangaProvider.resolve] is called. */
data class MangaPageRef(val index: Int, val url: String, val imageUrl: String?)

/** Image bytes for a page, plus its MIME type when known. */
class MangaImage(val bytes: ByteArray, val mime: String?)

/** r44: a title's web address from the source's address and the title's own (absolute or a path). */
object MangaWeb {
    fun join(baseUrl: String?, url: String): String? {
        val u = url.trim()
        if (u.startsWith("https://", true) || u.startsWith("http://", true)) return u
        val base = baseUrl?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) } ?: return null
        if (u.isEmpty()) return null
        return base + "/" + u.trimStart('/')
    }
}
