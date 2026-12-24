/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** r73 item 56 (StreamLah #31): the text the title page's "Search all sources" searches for. */
class R73SearchAllTest {
    @Test fun query() {
        assertEquals("One Piece", searchAllQuery("One Piece"))
        assertEquals("edited, spaces tidied", "One Piece Film Red", searchAllQuery("  One  Piece\tFilm Red "))
        assertNull(searchAllQuery("   "))
        assertNull(searchAllQuery(""))
    }
}
