/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.backup.Backup
import dev.asfakul.yumeiro.backup.PendingRestore
import dev.asfakul.yumeiro.backup.PrefSections
import kotlinx.coroutines.runBlocking
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.ui.theme.AccentTone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** r48 item 29: tracker data (title links, MAL links, the tracking queue) is part of Library in Backup & Restore. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackerBackupTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun clean() {
        PendingRestore.discard(ctx)
        ctx.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        Profiles.resetForTests(ctx)
    }

    @After fun tearDown() {
        Profiles.resetForTests(ctx)
        ctx.getSharedPreferences("online_secrets", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun titleLinksAreLibraryNotSettings() {
        assertEquals(Backup.Section.LIBRARY, PrefSections.sectionOf("title_track_v1", "online|anime|https://x/frieren"))
        assertEquals(Backup.Section.LIBRARY, Backup.sectionOf("files/mal_links.json"))
        assertEquals(Backup.Section.LIBRARY, Backup.sectionOf("files/tracking_v2.json"))
    }

    @Test fun libraryOnlyBackupRestoresTrackerData() = runBlocking {
        val links = ctx.getSharedPreferences("title_track_v1", Context.MODE_PRIVATE)
        links.edit().clear().putString("online|anime|https://x/frieren", """{"ANILIST":{"id":"154587","title":"Frieren"}}""").commit()
        File(ctx.filesDir, "mal_links.json").writeText("""{"v|a|b":52991}""")
        File(ctx.filesDir, "tracking_v2.json").writeText("""[{"key":"k","unit":5}]""")

        val bytes = ByteArrayOutputStream().also { Backup.export(ctx, it, setOf(Backup.Section.LIBRARY)) }.toByteArray()

        links.edit().clear().commit()
        File(ctx.filesDir, "mal_links.json").delete()
        File(ctx.filesDir, "tracking_v2.json").delete()

        val info = Backup.inspect({ bytes.inputStream() })
        Backup.stage(ctx, { bytes.inputStream() }, info.sections)
        assertTrue(PendingRestore.applyIfAny(ctx))
        assertEquals("""{"ANILIST":{"id":"154587","title":"Frieren"}}""",
            ctx.getSharedPreferences("title_track_v1", Context.MODE_PRIVATE).getString("online|anime|https://x/frieren", null))
        assertEquals("""{"v|a|b":52991}""", File(ctx.filesDir, "mal_links.json").readText())
        assertEquals("""[{"key":"k","unit":5}]""", File(ctx.filesDir, "tracking_v2.json").readText())
    }

    @Test fun restoreWithoutSignInsSaysToSignInAgain() {
        val meta = dev.asfakul.yumeiro.backup.BackupMeta
        assertTrue(meta.needsTrackerSignIn(hasTrackerData = true, anySignedIn = false))
        org.junit.Assert.assertFalse(meta.needsTrackerSignIn(hasTrackerData = true, anySignedIn = true))
        org.junit.Assert.assertFalse(meta.needsTrackerSignIn(hasTrackerData = false, anySignedIn = false))
        ctx.getSharedPreferences("online_secrets", Context.MODE_PRIVATE).edit().clear().commit()
        File(ctx.filesDir, "mal_links.json").writeText("""{"v|a|b":52991}""")
        assertTrue(meta.trackerDataOnDevice(ctx))
        org.junit.Assert.assertFalse(meta.trackerSignedIn(ctx))
        ctx.getSharedPreferences("online_secrets", Context.MODE_PRIVATE).edit().putString("secret:anilist_token", "sealed").commit()
        assertTrue(meta.trackerSignedIn(ctx))
    }

    /** BK-02 (prompt 031): the restore note looks at the open profile's tracker files and sign-ins, not the main one's. */
    @Test fun theSignInNoteReadsTheOpenProfile() {
        val meta = dev.asfakul.yumeiro.backup.BackupMeta
        val secrets = ctx.getSharedPreferences("online_secrets", Context.MODE_PRIVATE)
        secrets.edit().clear().putString("secret:anilist_token", "sealed").commit()
        File(ctx.filesDir, "mal_links.json").writeText("""{"v|a|b":52991}""")
        val kid = Profiles.add(ctx, "Kid", AccentTone.entries.last()).id
        Profiles.select(ctx, kid)
        assertFalse("the main profile's links are not the kid's", meta.trackerDataOnDevice(ctx))
        assertFalse("the main profile's sign-in is not the kid's", meta.trackerSignedIn(ctx))
        Profiles.file(ctx, "tracking_v2.json").writeText("""[{"key":"k","unit":5}]""")
        assertTrue(meta.trackerDataOnDevice(ctx))
        secrets.edit().putString("secret:anilist_token@p$kid", "sealed").commit()
        assertTrue(meta.trackerSignedIn(ctx))
    }
}
