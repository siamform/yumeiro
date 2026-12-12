/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.tracking.Simkl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r48 item 27: Simkl writes that match (shapes from api.simkl.org "Add to History"). */
class SimklFixTest {
    @Test fun laterAnimeSeasonUsesItsOwnIdAndFlatNumbering() {
        // Season 2 of a series: TMDB/IMDb point at the whole show, MAL at the season-2 entry.
        val b = Simkl.historyBody(Simkl.Match("Frieren S2", 2026, mal = 59978, imdb = "tt22248376", tmdb = 209867), 2, 3)
        val a = b.getJSONArray("anime").getJSONObject(0)
        val ids = a.getJSONObject("ids")
        assertEquals(59978, ids.getInt("mal"))
        assertFalse("TMDB would win over MAL and pick the whole show", ids.has("tmdb"))
        assertFalse(ids.has("imdb"))
        val season = a.getJSONArray("seasons").getJSONObject(0)
        assertEquals(1, season.getInt("number"))
        assertEquals(3, season.getJSONArray("episodes").getJSONObject(0).getInt("number"))
        assertFalse(b.has("shows"))
    }

    @Test fun nonAnimeShowKeepsSeasonAndIds() {
        val s = Simkl.historyBody(Simkl.Match("Show", 2020, imdb = "tt1", tmdb = 5), 2, 4).getJSONArray("shows").getJSONObject(0)
        assertEquals(2, s.getJSONArray("seasons").getJSONObject(0).getInt("number"))
        assertEquals(5, s.getJSONObject("ids").getInt("tmdb"))
    }

    @Test fun alreadyWatchedIsNotNotFound() {
        // Re-sending a watched episode adds nothing but matches.
        assertTrue(Simkl.added("""{"added":{"movies":0,"shows":0,"episodes":0,"statuses":[]},"not_found":{"movies":[],"shows":[],"episodes":[]}}"""))
        assertFalse(Simkl.added("""{"added":{"movies":0,"shows":0,"episodes":0},"not_found":{"movies":[],"shows":[{"title":"x"}],"episodes":[]}}"""))
        assertFalse(Simkl.added("""{"error":"id_err"}"""))
    }
}
