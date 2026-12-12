package dev.asfakul.yumeiro.watch

import dev.asfakul.yumeiro.watch.WatchTogether.RoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 item 41: when a phone's own player counts as a person's change (sent to the room) and which room states win. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class R48WatchTogetherRulesTest {
    private val ep1 = RoomState(api = "Hub", url = "https://x/show", version = "sub", index = 0, title = "Ep 1", positionMs = 60_000, playing = true, at = 10_000, seq = 5)

    @Test fun theRoomsOwnEchoIsNotAChange() {
        // 4 s later the room is at 64 s; this phone too (it followed): nothing to send.
        assertFalse(WatchTogether.isOwnChange(ep1.copy(positionMs = 64_200, at = 0, seq = 0), ep1, roomNow = 14_000))
        // Another version (dub) of the same episode does not move the others.
        assertFalse(WatchTogether.isOwnChange(ep1.copy(version = "dub", positionMs = 64_000), ep1, 14_000))
    }

    @Test fun pauseSeekAndEpisodeArePeoplesChanges() {
        assertTrue("pause", WatchTogether.isOwnChange(ep1.copy(playing = false, positionMs = 64_000), ep1, 14_000))
        assertTrue("seek forward", WatchTogether.isOwnChange(ep1.copy(positionMs = 120_000), ep1, 14_000))
        assertTrue("seek back", WatchTogether.isOwnChange(ep1.copy(positionMs = 30_000), ep1, 14_000))
        assertTrue("next episode", WatchTogether.isOwnChange(ep1.copy(index = 1, positionMs = 0), ep1, 14_000))
        assertTrue("other title", WatchTogether.isOwnChange(ep1.copy(url = "https://x/other"), ep1, 14_000))
        assertTrue("a room with nothing yet takes what this phone plays", WatchTogether.isOwnChange(ep1, RoomState(), 0))
        assertFalse("nothing playing here: nothing to send", WatchTogether.isOwnChange(RoomState(), ep1, 14_000))
    }

    @Test fun whileTheRoomsEpisodeOpensTheOldOneIsNotAChange() {
        val room = ep1.copy(index = 3, positionMs = 0)
        assertFalse("still showing the episode being left", WatchTogether.isOwnChange(ep1.copy(positionMs = 70_000), room, 14_000, leaving = ep1))
        assertTrue("picked a third one meanwhile", WatchTogether.isOwnChange(ep1.copy(index = 7), room, 14_000, leaving = ep1))
    }

    @Test fun newerSeqWins() {
        assertTrue(WatchTogether.isNewer(ep1.copy(seq = 6), ep1))
        assertFalse("an older poll that crossed this phone's own change", WatchTogether.isNewer(ep1.copy(seq = 4, index = 9), ep1))
        assertFalse(WatchTogether.isNewer(ep1, ep1))
        assertTrue("the room restarted", WatchTogether.isNewer(ep1.copy(seq = 1), ep1))
    }

    @Test fun codesAreTypedLoosely() {
        assertEquals("ABC234", WatchTogether.normalizeCode(" abc-234 "))
        assertEquals("", WatchTogether.normalizeCode("0O1IL"))
        assertEquals(6, WatchTogether.ROOM_CODE_LENGTH)
    }

    @Test fun stateRoundTripsWithTheServersFields() {
        val o = org.json.JSONObject("""{"api":"Hub","url":"u","version":"sub","index":2,"title":"T","positionMs":5000,"playing":true,"at":99,"seq":7,"by":"abc"}""")
        val s = RoomState.from(o)
        assertEquals(RoomState("Hub", "u", "sub", 2, "T", 5000, true, 99, 7), s)
        assertEquals(s, RoomState.from(s.toJson()))
    }
}
