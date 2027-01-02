/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.scrobble

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SC-01: the Last.fm errors the person sees go through the [LastFm.message] hook, with their placeholders filled. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LastFmMessagesTest {
    private val before = LastFm.message

    @After fun restore() { LastFm.message = before }

    private fun errorOf(body: String): String? = runCatching { LastFm.check(body) }.exceptionOrNull()?.message

    @Test fun englishWithoutTheHook() {
        assertEquals("Last.fm sent an unreadable answer", errorOf("not json"))
        assertEquals("Last.fm error 9", errorOf("""{"error":9}"""))
        assertEquals("Invalid session key", errorOf("""{"error":9,"message":"Invalid session key"}"""))
    }

    @Test fun translatedThroughTheHook() {
        LastFm.message = { "T-${it.name}-%1\$s" }
        assertEquals("T-UNREADABLE-%1\$s", errorOf("not json"))
        assertEquals("T-ERROR_N-9", errorOf("""{"error":9}"""))
    }
}
