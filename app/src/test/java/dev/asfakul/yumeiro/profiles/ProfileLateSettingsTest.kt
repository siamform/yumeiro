/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.online.SourceStatusLog
import dev.asfakul.yumeiro.ui.theme.AccentTone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-017 / BUG-022 (prompt 031): the settings that were one file for the whole device are each profile's own now.
 * Old code: a site blocked in a child profile's Web safety list was blocked for every profile, and "tell me when this
 * source works again" in one profile notified every profile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileLateSettingsTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private fun safety() = ctx.getSharedPreferences("yu_web_safety", Context.MODE_PRIVATE)
    private fun player() = ctx.getSharedPreferences("mt_player", Context.MODE_PRIVATE)
    private fun seeded() = ProfilePrefs.raw(ctx, ProfilePrefs.SEEDED)

    @Before fun setUp() { Profiles.resetForTests(ctx); seeded().edit().clear().commit(); SourceStatusLog.resetForTests() }
    @After fun tearDown() { Profiles.select(ctx, Profiles.DEFAULT); Profiles.resetForTests(ctx); SourceStatusLog.resetForTests() }

    @Test fun anOlderProfileKeepsItsChoiceOnceANewOneStartsAtTheDefaults() {
        safety().edit().putString("blocklist", "a.example").commit()
        player().edit().putFloat("speed", 1.5f).commit()
        val old = Profiles.add(ctx, "Old", AccentTone.SAKURA)
        // Made before this update: fresh (22-Dec item 21) but with no late mark yet.
        seeded().edit().remove(ProfilePrefs.LATE + "@p${old.id}").commit()
        val kid = Profiles.add(ctx, "Kid", AccentTone.FUJI)

        Profiles.select(ctx, old.id)
        assertEquals("an older profile saw the shared file, so it keeps what it had", "a.example", safety().getString("blocklist", null))
        assertEquals("other settings of a fresh profile still start at the defaults", 1f, player().getFloat("speed", 1f))
        safety().edit().putString("blocklist", "old.example").commit()

        val later = Profiles.add(ctx, "Later", AccentTone.SAKURA)
        Profiles.select(ctx, kid.id)
        assertNull("a profile made with this update starts at the defaults", safety().getString("blocklist", null))
        safety().edit().putString("blocklist", "kid.example").commit()
        Profiles.select(ctx, later.id)
        assertNull("so does one made after the marks were set", safety().getString("blocklist", null))

        Profiles.select(ctx, Profiles.DEFAULT)
        assertEquals("nothing changed for the main profile", "a.example", safety().getString("blocklist", null))
        Profiles.select(ctx, old.id)
        assertEquals("copied once, then its own", "old.example", safety().getString("blocklist", null))
    }

    @Test fun theNewFilesAreRoutedAndTheDeviceOnesAreNot() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.FUJI)
        Profiles.select(ctx, kid.id)
        (ProfilePrefs.LATE_SETTINGS + listOf("yu_find2", "mirutime_plugin", "sea_prefs_store")).forEach {
            assertEquals("$it is the profile's own", "$it@p${kid.id}", ProfilePrefs.route(ctx, it))
        }
        listOf("yu_source_status", "telegram_keys", "tachiyomi_bridge", "yu_ext_speed").forEach {
            assertEquals("$it stays device-wide", it, ProfilePrefs.route(ctx, it))
        }
    }

    @Test fun theNotifyMarksMoveOutOfTheSharedLogOnce() {
        ProfilePrefs.raw(ctx, "yu_source_status").edit().putStringSet("notify", setOf("Alpha")).putString("log", "{}").commit()
        val old = Profiles.add(ctx, "Old", AccentTone.SAKURA)
        seeded().edit().remove(ProfilePrefs.LATE + "@p${old.id}").commit()
        val kid = Profiles.add(ctx, "Kid", AccentTone.FUJI)

        SourceStatusLog.init(ctx)
        assertEquals(setOf("Alpha"), SourceStatusLog.notify.value)
        assertFalse("the marks left the device-wide log", ProfilePrefs.raw(ctx, "yu_source_status").contains("notify"))
        assertTrue("the log stays", ProfilePrefs.raw(ctx, "yu_source_status").contains("log"))
        assertEquals(setOf("Alpha"), ProfilePrefs.raw(ctx, SourceStatusLog.NOTIFY_PREFS).getStringSet("notify", null))

        Profiles.select(ctx, kid.id); SourceStatusLog.resetForTests(); SourceStatusLog.init(ctx)
        assertEquals("a new profile has no marks", emptySet<String>(), SourceStatusLog.notify.value)
        SourceStatusLog.setNotify(ctx, "Beta", true)
        assertEquals(setOf("Beta"), ProfilePrefs.raw(ctx, SourceStatusLog.NOTIFY_PREFS + "@p${kid.id}").getStringSet("notify", null))

        Profiles.select(ctx, old.id); SourceStatusLog.resetForTests(); SourceStatusLog.init(ctx)
        assertEquals("an older profile keeps the marks it had", setOf("Alpha"), SourceStatusLog.notify.value)
        Profiles.select(ctx, Profiles.DEFAULT); SourceStatusLog.resetForTests(); SourceStatusLog.init(ctx)
        assertEquals("the kid's mark stays in the kid's profile", setOf("Alpha"), SourceStatusLog.notify.value)
    }
}
