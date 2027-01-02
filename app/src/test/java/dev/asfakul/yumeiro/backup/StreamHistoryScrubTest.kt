/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.stream.StreamRepository
import dev.asfakul.yumeiro.stream.StreamRequest
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ST-02 (prompt 031): Play Link and Live TV history keep site cookies, sign-in headers and ClearKey keys. A backup
 * without a password carries the history without them, and "Clear cookies" drops the cookies kept there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamHistoryScrubTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun request(url: String) = StreamRequest(
        url = url, title = "Channel", cookie = "session=abc",
        headers = mapOf("Authorization" to "Bearer t", "X-Custom" to "keep"), clearKeys = "{\"k\":\"v\"}",
    )

    @Test fun scrubDropsCookiesHeadersAndKeysOnly() {
        val raw = StreamRequest.listToJson(listOf(request("https://cdn.example/st02-a.m3u8")))
        val o = JSONArray(StreamHistoryScrub.scrub(raw)).getJSONObject(0)
        assertFalse(o.has("cookie"))
        assertFalse(o.has("clearkeys"))
        assertFalse(o.getJSONObject("headers").has("Authorization"))
        assertEquals("keep", o.getJSONObject("headers").getString("X-Custom"))
        assertEquals("https://cdn.example/st02-a.m3u8", o.getString("url"))
        assertEquals("[]", StreamHistoryScrub.scrub("not json"))
        assertTrue(StreamHistoryScrub.applies("mt_streams@p3", "live_history"))
        assertFalse(StreamHistoryScrub.applies("mt_streams", "recents_split_v1"))
    }

    @Test fun aBackupWithoutPasswordCarriesNoStreamCookies() {
        val raw = StreamRequest.listToJson(listOf(request("https://cdn.example/st02-b.m3u8")))
        ctx.getSharedPreferences("mt_streams", Context.MODE_PRIVATE).edit().putString("history", raw).commit()
        val plain = Backup.prefsSnapshot(ctx, Backup.Section.entries.toSet() - Backup.Section.SECRETS).toString()
        assertTrue("the history is in the backup", "st02-b" in plain)
        assertFalse("no cookie without a password", "session=abc" in plain)
        assertFalse("no sign-in header without a password", "Bearer t" in plain)
        val locked = Backup.prefsSnapshot(ctx, Backup.Section.entries.toSet()).toString()
        assertTrue("a password-locked backup keeps them", "session=abc" in locked)
    }

    @Test fun clearCookiesDropsTheCookiesKeptWithStreams() {
        val url = "https://cdn.example/st02-c-${System.nanoTime()}.m3u8"
        StreamRepository.addToHistory(ctx, request(url))
        StreamRepository.dropCookies(ctx)
        val kept = StreamRepository.history.value.first { it.url == url }
        assertEquals(null, kept.cookie)
        assertEquals(mapOf("X-Custom" to "keep"), kept.headers)
        val saved = ctx.getSharedPreferences(dev.asfakul.yumeiro.profiles.Profiles.prefsName(ctx, "mt_streams"), Context.MODE_PRIVATE)
            .getString("history", "").orEmpty()
        assertFalse("session=abc" in saved)
    }
}
