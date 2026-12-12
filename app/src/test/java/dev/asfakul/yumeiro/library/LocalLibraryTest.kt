package dev.asfakul.yumeiro.library

import dev.asfakul.yumeiro.data.model.VideoItem
import dev.asfakul.yumeiro.ui.screens.video.PlayerOrientationRule
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Issue #91: the local library's pure parts (episode numbers, titles, details.json, AniList / MAL answers). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalLibraryTest {
    @Test fun episodeNumbersFromCommonFileNames() {
        val cases = mapOf(
            "Show S01E02.mkv" to 2f, "Show.s02e10.1080p.WEB.x264.mkv" to 10f, "Show 1x07.mp4" to 7f,
            "[SubsPlease] Frieren - 05 (1080p) [ABCD1234].mkv" to 5f, "[Group] Title - 12v2 [720p].mkv" to 12f,
            "Episode 3.mp4" to 3f, "Ep.04 The Name.mp4" to 4f, "E09.mkv" to 9f, "第8話.mp4" to 8f,
            "Title 06.mp4" to 6f, "Title_2019_07.mp4" to 7f, "Title - 13.5 Recap.mkv" to 13.5f,
        )
        cases.forEach { (name, n) -> assertEquals(name, n, LocalLibrary.episodeNumber(name)) }
        assertNull(LocalLibrary.episodeNumber("Movie (2019) [1080p].mkv"))
        assertNull(LocalLibrary.episodeNumber("Holiday clip.mp4"))
    }

    private fun v(id: String, title: String, folder: String) = VideoItem(id = id, title = title, durationMs = 1000, uri = "content://v/$id", folderPath = folder, folderName = folder.substringAfterLast('/'))

    @Test fun libraryFoldersBecomeTitlesByThemselves() {
        assertTrue(LocalLibrary.isAutoFolder("/storage/emulated/0/Movies/Yumeiro/Library/Frieren"))
        assertTrue(LocalLibrary.isAutoFolder("/storage/emulated/0/Movies/yumeiro/library/Frieren/"))
        assertFalse("the root itself is not a title", LocalLibrary.isAutoFolder("/storage/emulated/0/Movies/Yumeiro/Library"))
        assertFalse("only one level down", LocalLibrary.isAutoFolder("/storage/emulated/0/Movies/Yumeiro/Library/A/Extras"))
        val vids = listOf(v("1", "Ep 2", "/s/Movies/Yumeiro/Library/Show"), v("2", "Ep 1", "/s/Movies/Yumeiro/Library/Show"), v("3", "x", "/s/DCIM"))
        val all = LocalLibrary.withAuto(emptyList(), vids)
        assertEquals(1, all.size)
        assertEquals("Show", all[0].name); assertTrue(all[0].auto)
        // A stored title for the folder replaces the auto one.
        val stored = listOf(LocalLibrary.Title(id = "lt_1", name = "My Show", folder = "/s/Movies/Yumeiro/Library/Show"))
        assertEquals(listOf("lt_1"), LocalLibrary.withAuto(stored, vids).map { it.id })
    }

    @Test fun episodesComeInOrderFromFolderAndLinks() {
        val vids = listOf(v("1", "Show - 02", "/f"), v("2", "Show - 10", "/f"), v("3", "Show - 01", "/f"), v("4", "other 03", "/g"))
        val t = LocalLibrary.Title(id = "t", name = "Show", folder = "/f",
            files = listOf(LocalLibrary.Linked("download:9", "file:///d/Show - 03.mp4", "Show - 03"), LocalLibrary.Linked("4", "content://v/4", "other 03")),
            episodeNames = mapOf(1 to "Start"))
        val eps = LocalLibrary.episodes(t, vids)
        assertEquals(listOf(1f, 2f, 3f, 3f, 10f), eps.map { it.number })
        assertEquals("Episode 1 · Start", eps[0].label)
        assertEquals("a linked device video keeps its own id (progress)", "4", eps.first { it.video.uri == "content://v/4" }.video.id)
        assertEquals("download:9", eps.first { it.video.uri.startsWith("file:") }.video.id)
        // One file = a movie: its own name.
        val movie = LocalLibrary.episodes(LocalLibrary.Title(id = "m", name = "Film", files = listOf(LocalLibrary.Linked("x", "file:///Film 2019.mp4", "Film 2019"))), emptyList())
        assertEquals("Film 2019", movie.single().label)
    }

    @Test fun storedTitlesSurviveARoundTrip() {
        val t = LocalLibrary.Title(id = "lt_a", name = "Name \"q\"", folder = "/f", files = listOf(LocalLibrary.Linked("i", "file:///x.mp4", "x")),
            cover = "file:///c.img", description = "d", genres = listOf("Action", "Drama"), year = 2020, status = "Completed", anilistId = 5, malId = 7,
            episodeNames = mapOf(2 to "Two"), addedAt = 42)
        val auto = LocalLibrary.Title(id = "auto:/x", name = "x", folder = "/x", auto = true)
        assertEquals(listOf(t), LocalLibrary.decode(LocalLibrary.encode(listOf(t, auto))))
        assertEquals(emptyList<LocalLibrary.Title>(), LocalLibrary.decode("not json"))
    }

    @Test fun aniyomiDetailsJsonFillsOnlyTheGaps() {
        val d = LocalLibrary.parseDetails("""{"title":"Real Name","description":"About","genre":["Action","Comedy"],"status":"2","author":"A"}""")!!
        assertEquals("Real Name", d.name); assertEquals(listOf("Action", "Comedy"), d.genres); assertEquals("Completed", d.status)
        val auto = LocalLibrary.Title(id = "auto:/f", name = "folder", folder = "/f", auto = true)
        val m = LocalLibrary.merged(auto, d, "file:///f/cover.jpg")
        assertEquals("Real Name", m.name); assertEquals("About", m.description); assertEquals("file:///f/cover.jpg", m.cover)
        val own = LocalLibrary.Title(id = "lt", name = "Mine", description = "my words", cover = "file:///mine.img")
        val m2 = LocalLibrary.merged(own, d, "file:///f/cover.jpg")
        assertEquals("Mine", m2.name); assertEquals("my words", m2.description); assertEquals("file:///mine.img", m2.cover)
        assertEquals(listOf("A", "B"), LocalLibrary.parseDetails("""{"title":"t","genre":"A, B"}""")!!.genres)
        assertNull(LocalLibrary.parseDetails("{broken"))
    }

    @Test fun aniListAndMalAnswersBecomeMatches() {
        val a = JSONObject("""{"Page":{"media":[{"id":154587,"title":{"romaji":"Sousou no Frieren","english":"Frieren: Beyond Journey's End"},
            "coverImage":{"large":"https://img/c.jpg"},"bannerImage":null,"description":"An elf<br>mage &amp; friends","genres":["Adventure","Drama"],
            "seasonYear":2023,"status":"FINISHED","episodes":28,"streamingEpisodes":[{"title":"Episode 1 - The Journey's End"},{"title":"Episode 2 - It Didn't Have to Be Magic"}]}]}}""")
        val m = LocalDetails.parseAniList(a).single()
        assertEquals("Frieren: Beyond Journey's End", m.title); assertNull(m.banner); assertEquals("An elf\nmage & friends", m.description)
        assertEquals("Completed", m.status); assertEquals(2023, m.year); assertEquals(28, m.episodes)
        assertEquals(mapOf(1 to "The Journey's End", 2 to "It Didn't Have to Be Magic"), m.episodeNames)
        val mal = JSONObject("""{"data":[{"node":{"id":52991,"title":"Sousou no Frieren","main_picture":{"medium":"m","large":"l"},"synopsis":"S",
            "genres":[{"id":2,"name":"Adventure"}],"start_date":"2023-09-29","status":"finished_airing","num_episodes":28}}]}""")
        val n = LocalDetails.parseMal(mal).single()
        assertEquals(52991, n.id); assertEquals("l", n.cover); assertEquals(2023, n.year); assertEquals(listOf("Adventure"), n.genres)
        val t = LocalDetails.apply(LocalLibrary.Title(id = "lt", name = "Mine", folder = "/f"), m)
        assertEquals("Mine", t.name); assertEquals(154587, t.anilistId); assertEquals("https://img/c.jpg", t.cover); assertEquals("/f", t.folder)
    }

    @Test fun startInFullScreenRule() {
        assertTrue("TV always", PlayerOrientationRule.startFullscreen(tv = true, minimized = false, setting = false))
        assertFalse("phone default: docked", PlayerOrientationRule.startFullscreen(tv = false, minimized = false, setting = false))
        assertTrue("phone with the setting", PlayerOrientationRule.startFullscreen(tv = false, minimized = false, setting = true))
        assertFalse("never while floating", PlayerOrientationRule.startFullscreen(tv = false, minimized = true, setting = true))
    }
}
