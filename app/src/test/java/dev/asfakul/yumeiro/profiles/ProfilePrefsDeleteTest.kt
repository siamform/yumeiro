/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.sources.js.JsSources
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
import java.io.File

/**
 * BUG-020 (prompt 031): an extension's "Clear data" clears the open profile's copy only. Old code: in another
 * profile it emptied that profile's copy and then deleted the main profile's file by its plain name, so the main
 * profile's extension settings were gone after the next start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfilePrefsDeleteTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private fun file(name: String) = File(File(ctx.applicationInfo.dataDir, "shared_prefs"), "$name.xml")
    private fun js() = ctx.getSharedPreferences("js_source_alpha", Context.MODE_PRIVATE)

    @Before fun setUp() { Profiles.resetForTests(ctx) }
    @After fun tearDown() { Profiles.select(ctx, Profiles.DEFAULT); Profiles.resetForTests(ctx) }

    @Test fun clearDataInAnotherProfileLeavesTheMainProfilesFile() {
        js().edit().putString("login", "main").commit()
        val kid = Profiles.add(ctx, "Kid", AccentTone.SAKURA)
        Profiles.select(ctx, kid.id)
        js().edit().putString("login", "kid").commit()
        assertTrue(file("js_source_alpha@p${kid.id}").isFile)

        JsSources.clearData(ctx, "alpha")
        assertNull("the kid's copy is empty", js().getString("login", null))
        assertFalse("and its file is gone", file("js_source_alpha@p${kid.id}").isFile)
        assertTrue("the main profile's file stays on disk", file("js_source_alpha").isFile)
        assertEquals("main", ProfilePrefs.raw(ctx, "js_source_alpha").getString("login", null))
        assertTrue("main".toRegex().containsMatchIn(file("js_source_alpha").readText()))

        Profiles.select(ctx, Profiles.DEFAULT)
        JsSources.clearData(ctx, "alpha")
        assertFalse("in the main profile its own file goes", file("js_source_alpha").isFile)
    }

    @Test fun deleteFollowsTheRoute() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.SAKURA)
        ProfilePrefs.raw(ctx, "source_42").edit().putInt("k", 1).commit()
        Profiles.select(ctx, kid.id)
        ctx.getSharedPreferences("source_42", Context.MODE_PRIVATE).edit().putInt("k", 2).commit()
        ProfilePrefs.delete(ctx, "source_42")
        assertFalse(file("source_42@p${kid.id}").isFile)
        assertEquals(1, ProfilePrefs.raw(ctx, "source_42").getInt("k", 0))
        assertEquals("the open copy stays empty", 0, ctx.getSharedPreferences("source_42", Context.MODE_PRIVATE).getInt("k", 0))
    }
}
