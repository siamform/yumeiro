/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.testing.SourceTree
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
import java.io.File

/**
 * BUG-016 (prompt 031): the subtitles made from a video's speech (`filesDir/auto-subs/<id>/`) and the subtitle
 * translation's temporary files (`cacheDir/sub-tl/<id>/`) go with their profile. Old code: "delete profile" left
 * them on the device, because the wipe only knew `filesDir/profiles/<id>/` and the main profile's own files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileKeyedDirsTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private fun autoSubs(id: String) = File(File(ctx.filesDir, "auto-subs"), id)
    private fun subTl(id: String) = File(File(ctx.cacheDir, "sub-tl"), id)
    private fun seed(dir: File) = File(dir, "video1").apply { mkdirs() }.resolve("track.srt").apply { writeText("1\n00:00:01,000 --> 00:00:02,000\nhi\n") }

    @Before fun setUp() { Profiles.resetForTests(ctx); File(ctx.filesDir, "auto-subs").deleteRecursively(); File(ctx.cacheDir, "sub-tl").deleteRecursively() }
    @After fun tearDown() { Profiles.select(ctx, Profiles.DEFAULT); Profiles.resetForTests(ctx) }

    @Test fun aWipedProfileTakesItsSubtitleFolders() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.SAKURA)
        val other = Profiles.add(ctx, "Other", AccentTone.FUJI)
        listOf(kid.id, other.id, Profiles.DEFAULT).forEach { seed(autoSubs(it)); seed(subTl(it)) }

        ProfileData.wipeFiles(ctx, kid.id)
        assertFalse("its generated subtitles go", autoSubs(kid.id).exists())
        assertFalse("its translation files go", subTl(kid.id).exists())
        assertTrue("another profile's stay", autoSubs(other.id).isDirectory && subTl(other.id).isDirectory)
        assertTrue("the main profile's stay", autoSubs(Profiles.DEFAULT).isDirectory && subTl(Profiles.DEFAULT).isDirectory)

        ProfileData.wipeFiles(ctx, Profiles.DEFAULT)
        assertFalse("a main-profile reset empties its own", autoSubs(Profiles.DEFAULT).exists() || subTl(Profiles.DEFAULT).exists())
        assertTrue(autoSubs(other.id).isDirectory)
    }

    @Test fun leftoversOfAProfileThatIsGoneAreSwept() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.SAKURA)
        listOf(kid.id, "99", Profiles.DEFAULT).forEach { seed(autoSubs(it)); seed(subTl(it)) }
        ProfileData.sweepOrphans(ctx)
        assertFalse(autoSubs("99").exists() || subTl("99").exists())
        assertTrue(autoSubs(kid.id).isDirectory && subTl(kid.id).isDirectory)
        assertTrue(autoSubs(Profiles.DEFAULT).isDirectory && subTl(Profiles.DEFAULT).isDirectory)
    }

    /** A folder keyed by the open profile's id, built by hand, is one ProfileData knows (else it outlives the profile). */
    @Test fun everyProfileKeyedFolderIsOneTheWipeKnows() {
        val keyed = Regex("""currentId\([^)]*\)""")
        val disk = Regex("""File\(|filesDir|cacheDir|noBackupFilesDir""")
        val found = SourceTree.kotlinFiles().filter { f -> f.readLines().any { keyed.containsMatchIn(it) && disk.containsMatchIn(it) } }
            .map { SourceTree.rel(it).replace('\\', '/') }.toSet()
        assertEquals("a new profile-keyed folder: add it to ProfileData.keyedDirs and here", KNOWN.keys, found)
        KNOWN.forEach { (rel, const) ->
            val text = SourceTree.kotlinFiles().first { SourceTree.rel(it).replace('\\', '/') == rel }.readText()
            assertTrue("$rel uses ProfileData.$const for its root", "ProfileData.$const" in text)
        }
        assertEquals(listOf(File(ctx.filesDir, "auto-subs/5"), File(ctx.cacheDir, "sub-tl/5")), ProfileData.keyedDirs(ctx, "5"))
    }

    private companion object {
        val KNOWN = mapOf(
            "dev/asfakul/yumeiro/subtitles/auto/AutoSubs.kt" to "AUTO_SUBS",
            "dev/asfakul/yumeiro/subtitles/translate/SubtitleTemp.kt" to "SUB_TL",
        )
    }
}
