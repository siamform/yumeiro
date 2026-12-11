/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.upcoming.ReleaseReminders
import dev.asfakul.yumeiro.online.upcoming.ReleaseReminders.Reminder
import dev.asfakul.yumeiro.online.upcoming.Upcoming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** r48 item 28: release reminders (pure part: times, dedupe, next episode, countdown, storage). */
class ReleaseRemindersTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private val day = LocalDate.of(2026, 12, 14)

    private fun entry(title: String, d: LocalDate, ep: Int, time: LocalTime? = null) =
        Upcoming.Entry(title, d, 1, null, 1, ep, ep, 0L, time = time)

    @Test fun fireTimeUsesAirTimeElseNineInTheMorningInThePhoneZone() {
        val withTime = ReleaseReminders.fromEntry(entry("Show", day, 3, LocalTime.of(21, 30)), Upcoming.Kind.SERIES)
        assertEquals(ZonedDateTime.of(day, LocalTime.of(21, 30), dhaka).toInstant(), ReleaseReminders.fireAt(withTime, dhaka))
        val noTime = ReleaseReminders.fromEntry(entry("Show", day, 3), Upcoming.Kind.SERIES)
        assertEquals(ZonedDateTime.of(day, LocalTime.of(9, 0), dhaka).toInstant(), ReleaseReminders.fireAt(noTime, dhaka))
        // Same reminder, another zone: the wall-clock time of the phone's zone.
        val utc = ZoneId.of("UTC")
        assertEquals(ZonedDateTime.of(day, LocalTime.of(9, 0), utc).toInstant(), ReleaseReminders.fireAt(noTime, utc))
    }

    @Test fun dueOnceThenNotAgain() {
        val r = ReleaseReminders.fromEntry(entry("Show", day, 3), Upcoming.Kind.SERIES)
        val before = ZonedDateTime.of(day, LocalTime.of(8, 59), dhaka).toInstant()
        val after = ZonedDateTime.of(day, LocalTime.of(9, 1), dhaka).toInstant()
        assertFalse(ReleaseReminders.due(r, before, dhaka))
        assertTrue(ReleaseReminders.due(r, after, dhaka))
        val fired = r.copy(lastFired = ReleaseReminders.fireKey(r))
        assertFalse("no duplicate notice for the same episode", ReleaseReminders.due(fired, after, dhaka))
    }

    @Test fun seriesMovesToItsNextListedEpisode() {
        val r = ReleaseReminders.fromEntry(entry("Frieren: Beyond", day, 3), Upcoming.Kind.ANIME)
        val fired = r.copy(lastFired = ReleaseReminders.fireKey(r))
        val list = listOf(
            entry("Frieren Beyond", day, 3), // the same episode (different punctuation): already sent
            entry("Frieren: Beyond", day.plusDays(14), 5),
            entry("Frieren: Beyond", day.plusDays(7), 4),
            entry("Other", day.plusDays(1), 1),
        )
        val next = ReleaseReminders.advance(fired, list, day.plusDays(1))
        assertEquals(day.plusDays(7), next.day)
        assertEquals("S1 E4", next.label)
        assertTrue(ReleaseReminders.due(next, ZonedDateTime.of(day.plusDays(7), LocalTime.of(10, 0), dhaka).toInstant(), dhaka))
        // Nothing listed: keeps what it has.
        assertEquals(fired, ReleaseReminders.advance(fired, emptyList(), day))
    }

    @Test fun nextWakeSkipsSentAndUndated() {
        val a = ReleaseReminders.fromEntry(entry("A", day, 1), Upcoming.Kind.SERIES)
        val b = ReleaseReminders.fromEntry(entry("B", day.plusDays(2), 1), Upcoming.Kind.SERIES)
        val undated = Reminder("MOVIES:c", Upcoming.Kind.MOVIES, "C", null, null, null, null)
        val now = ZonedDateTime.of(day.minusDays(1), LocalTime.NOON, dhaka).toInstant()
        assertEquals(ReleaseReminders.fireAt(a, dhaka), ReleaseReminders.nextWake(listOf(b, a, undated), now, dhaka))
        val sentA = a.copy(lastFired = ReleaseReminders.fireKey(a))
        assertEquals(ReleaseReminders.fireAt(b, dhaka), ReleaseReminders.nextWake(listOf(b, sentA, undated), now, dhaka))
        assertNull(ReleaseReminders.wakeDelayMs(emptyList(), now, dhaka))
        // Far away or undated: checks again within 12 h; never sooner than 15 min.
        assertEquals(12L * 3600_000, ReleaseReminders.wakeDelayMs(listOf(undated), now, dhaka))
        assertEquals(15L * 60_000, ReleaseReminders.wakeDelayMs(listOf(a), ReleaseReminders.fireAt(a, dhaka)!!.minusSeconds(60), dhaka))
    }

    @Test fun countdownLabels() {
        val r = ReleaseReminders.fromEntry(entry("A", day, 1), Upcoming.Kind.SERIES)
        val at = ReleaseReminders.fireAt(r, dhaka)!!
        assertEquals("in 2 d 3 h", ReleaseReminders.countdown(r, at.minusSeconds((2 * 24 + 3) * 3600L), dhaka))
        assertEquals("in 3 h 20 min", ReleaseReminders.countdown(r, at.minusSeconds(200 * 60L), dhaka))
        assertEquals("in 12 min", ReleaseReminders.countdown(r, at.minusSeconds(12 * 60L), dhaka))
        assertEquals("Out now", ReleaseReminders.countdown(r, at.plusSeconds(5), dhaka))
        assertEquals("Date not announced", ReleaseReminders.countdown(r.copy(day = null), at, dhaka))
    }

    @Test fun toggleAndStorageRoundTrip() {
        val a = ReleaseReminders.fromEntry(entry("A", day, 1, LocalTime.of(20, 0)), Upcoming.Kind.SERIES)
        val m = ReleaseReminders.fromEntry(entry("A", day, 1), Upcoming.Kind.MOVIES)
        val list = ReleaseReminders.toggle(ReleaseReminders.toggle(emptyList(), a), m)
        assertEquals("series and movie of one name are two reminders", 2, list.size)
        assertEquals(listOf(m), ReleaseReminders.toggle(list, a))
        val withFired = list.map { it.copy(lastFired = "x|y") } + Reminder("ANIME:z", Upcoming.Kind.ANIME, "Z", "https://p", null, null, null)
        assertEquals(withFired, ReleaseReminders.decode(ReleaseReminders.encode(withFired)))
        assertEquals(emptyList<Reminder>(), ReleaseReminders.decode("not json"))
        assertEquals(emptyList<Reminder>(), ReleaseReminders.decode(null))
    }

    @Test fun followedTitlesGetTheirReminderOnTheirOwnUnlessTurnedOff() {
        fun bm(name: String, st: dev.asfakul.yumeiro.online.OnlineBookmarks.Status, type: String? = "tv", notify: Boolean = true) =
            dev.asfakul.yumeiro.online.OnlineBookmarks.Bookmark("api", "u/$name", name, null, emptyMap(), type, st, 0L, notify = notify)
        val S = dev.asfakul.yumeiro.online.OnlineBookmarks.Status
        val followed = ReleaseReminders.followed(listOf(
            bm("Frieren: Beyond", S.WATCHING), bm("Done Show", S.COMPLETED), bm("Muted", S.WATCHING, notify = false),
            bm("Dune Three", S.PLAN, type = "movie"), bm("Seen Movie", S.WATCHING, type = "movie"), bm("Fav only", S.NONE),
        ))
        assertEquals(listOf("frieren beyond", "dune three"), followed.map { it.folded })
        val byKind = mapOf(
            Upcoming.Kind.ANIME to listOf(entry("Frieren Beyond", day.plusDays(7), 5), entry("Frieren: Beyond", day, 4), entry("Done Show", day, 9)),
            Upcoming.Kind.MOVIES to listOf(entry("Dune: Three", day.plusDays(30), 1)),
        )
        val out = ReleaseReminders.autoAdd(emptyList(), followed, byKind, day, emptySet())
        assertEquals(2, out.size)
        val anime = out.first { it.kind == Upcoming.Kind.ANIME }
        assertTrue(anime.auto); assertEquals(day, anime.day); assertEquals("S1 E4", anime.label)
        // Already there, or turned off: not added again.
        assertEquals(out, ReleaseReminders.autoAdd(out, followed, byKind, day, emptySet()))
        assertEquals(listOf(Upcoming.Kind.MOVIES), ReleaseReminders.autoAdd(emptyList(), followed, byKind, day, setOf(anime.key)).map { it.kind })
        assertEquals(out, ReleaseReminders.decode(ReleaseReminders.encode(out)))
    }
}
