/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.discord

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restructure P2-18: signed-in state comes only from the secret hook, and an unset hook means signed out. */
class DiscordHooksTest {
    private val before = DiscordPresence.secret

    @After fun restore() { DiscordPresence.secret = before }

    @Test fun unsetSecretHookIsSignedOut() {
        DiscordPresence.secret = { null }
        assertFalse(DiscordPresence.signedIn())
    }

    @Test fun signedInReadsTheTokenKeyThroughTheHook() {
        val asked = mutableListOf<String>()
        DiscordPresence.secret = { k -> asked += k; if (k == DiscordPresence.TOKEN) "t" else null }
        assertTrue(DiscordPresence.signedIn())
        assertEquals(listOf("discord_token"), asked)
        DiscordPresence.secret = { " " }
        assertFalse("a blank token is not a session", DiscordPresence.signedIn())
    }
}
