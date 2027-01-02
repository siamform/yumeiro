/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.scrobble

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restructure P2-19: LastFm reads the profile's secrets and the build facts only through its hooks. */
class ScrobbleHooksTest {
    private val before = listOf(LastFm.secret, LastFm.builtInKey, LastFm.cloudHost)

    @Suppress("UNCHECKED_CAST")
    @After fun restore() {
        LastFm.secret = before[0] as (String) -> String?
        LastFm.builtInKey = before[1] as String
        LastFm.cloudHost = before[2] as String
    }

    @Test fun unsetHooksAreSignedOutAndNotConfigured() {
        LastFm.secret = { null }; LastFm.builtInKey = ""; LastFm.cloudHost = ""
        assertFalse(LastFm.signedIn)
        assertNull(LastFm.user())
        assertFalse(LastFm.configured)
        assertEquals("", LastFm.apiKey())
    }

    @Test fun theBuiltInKeyNeedsTheCloudHostAndAnOwnKeyNeedsItsSecret() {
        LastFm.secret = { null }; LastFm.builtInKey = "built-in"; LastFm.cloudHost = ""
        assertFalse("built-in key without a signing host", LastFm.configured)
        LastFm.cloudHost = "api.yumeiro.click"
        assertTrue(LastFm.configured)
        assertEquals("built-in", LastFm.apiKey())
        LastFm.secret = { k -> if (k == "lastfm_key") "own" else null }
        assertEquals("own", LastFm.apiKey())
        assertFalse("own key without its secret", LastFm.configured)
        LastFm.secret = { k -> mapOf("lastfm_key" to "own", "lastfm_secret" to "s", "lastfm_session" to "sk", "lastfm_user" to "u")[k] }
        assertTrue(LastFm.configured)
        assertTrue(LastFm.signedIn)
        assertEquals("u", LastFm.user())
    }

    @Test fun messagesFallBackToEnglish() {
        assertTrue(LastFm.Message.OWN_KEY_NEEDED.english.contains("own API key"))
        assertEquals(LastFm.Message.BUSY.english, LastFm.message(LastFm.Message.BUSY))
    }
}
