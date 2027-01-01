/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.discord

import dev.asfakul.yumeiro.backup.SecretsBackup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * r76 DRP: the Discord session never goes into a backup. This was PresenceRulesTest's last test; it reads SecretsBackup
 * (app code), so it stayed in :app when discord moved to :feature-discord (restructure P2-18).
 */
@RunWith(RobolectricTestRunner::class)
class DiscordSecretsBackupTest {
    @Test fun discordSessionNeverGoesIntoABackup() {
        assertFalse(SecretsBackup.nameOk("secret:discord_token"))
        assertFalse(SecretsBackup.nameOk("secret:discord_token@p2"))
        assertFalse(SecretsBackup.nameOk("secret:discord_user"))
        assertTrue(SecretsBackup.nameOk("secret:lastfm_session"))
    }
}
