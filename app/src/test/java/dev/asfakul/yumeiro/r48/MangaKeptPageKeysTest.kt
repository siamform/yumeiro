/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.sources.manga.MangaChapter
import dev.asfakul.yumeiro.sources.manga.MangaDetails
import dev.asfakul.yumeiro.sources.manga.MangaOfflineBook
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 manga chapter-list re-hunt: a kept page never gives the URL-keyed chapter list the same URL twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MangaKeptPageKeysTest {
    @Test fun aKeptPageWithARepeatedChapterComesBackOncePerUrl() {
        val d = MangaDetails("p", "/m", "T", null, null, null, emptyList(), null)
        val ch = listOf(MangaChapter("/c2", "Ch 2", 2f, 0L, null), MangaChapter("/c1", "Ch 1", 1f, 0L, null), MangaChapter("/c2", "Ch 2", 2f, 0L, "B"))
        val back = MangaOfflineBook.decode(MangaOfflineBook.encode(MangaOfflineBook.Book(d, ch)))!!
        assertEquals(listOf("/c2", "/c1"), back.chapters.map { it.url })
    }
}
