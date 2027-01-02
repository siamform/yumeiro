/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sports

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * r36 C1 (Form 1): Sports › Where to watch reads each country's broadcasters (ESPN geoBroadcasts and the match page).
 * Moved from :app's SportsWhereToWatchTest in restructure P2-17 (it calls the internal [SportsScores.broadcasts]);
 * the screen tests stay there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SportsBroadcastsTest {
    @Test fun geoBroadcastsAndTheMatchPageAreRead() {
        val e = JSONObject("""{"broadcasts":[{"type":"TV","name":"USA Net"}],
            "geoBroadcasts":[{"type":{"shortName":"TV"},"media":{"shortName":"Sky Sports"}},{"type":{"shortName":"Streaming"},"media":{"shortName":"Peacock"}},{"type":{"shortName":"TV"},"media":{"shortName":"usa net"}}]}""")
        assertEquals(listOf(SportsScores.Broadcast("USA Net", false), SportsScores.Broadcast("Sky Sports", false), SportsScores.Broadcast("Peacock", true)),
            SportsScores.broadcasts(e))
        val summary = """{"header":{"competitions":[{"broadcasts":[{"names":["NBC","Telemundo"]}]}]},
            "broadcasts":[{"type":{"shortName":"TV"},"media":{"shortName":"beIN SPORTS"}}]}"""
        val d = SportsScores.parseDetail(summary, "1", 0L)
        assertEquals(listOf("beIN SPORTS", "NBC", "Telemundo"), d.watch.map { it.name })
        assertEquals(listOf("USA Net", "beIN SPORTS"), SportsScores.merge(listOf(SportsScores.Broadcast("USA Net", false)), d.watch.take(1) + SportsScores.Broadcast("usa net", false)).map { it.name })
    }
}
