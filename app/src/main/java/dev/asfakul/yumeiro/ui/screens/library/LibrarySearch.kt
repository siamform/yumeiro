/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.library

import java.text.Normalizer

/**
 * r53 item 22: one search rule for every library shelf (Video My List, Manga, Novels). Case, accents and
 * punctuation are ignored and every typed word has to appear, so "re zero" finds "Re:Zero" and
 * "kimetsu yaiba" finds "Kimetsu no Yaiba".
 */
internal object LibrarySearch {
    /** The search field shows once a shelf holds this many titles (one title needs no search). */
    const val FROM = 2

    private val MARKS = Regex("\\p{M}+")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    fun words(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
            .split(NON_WORD).filter { it.isNotEmpty() }

    fun matches(name: String, query: String): Boolean {
        val want = words(query)
        if (want.isEmpty()) return true
        val joined = words(name).joinToString("")
        val have = words(name)
        return want.all { w -> have.any { it.contains(w) } } || joined.contains(want.joinToString(""))
    }

    fun <T> filter(items: List<T>, query: String, name: (T) -> String): List<T> =
        if (words(query).isEmpty()) items else items.filter { matches(name(it), query) }
}
