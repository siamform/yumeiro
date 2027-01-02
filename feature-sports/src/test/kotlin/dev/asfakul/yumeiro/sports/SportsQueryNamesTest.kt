/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sports

import dev.asfakul.yumeiro.sports.SportsScores.Sport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * BUG-014: [Sport.sportsDb] is the sport name sent to TheSportsDB (eventsday.php `s=`) and the league name when an
 * event has none, so it is the English name TheSportsDB uses in every app language. The F19 sweep had routed two of
 * them through tr(), and the fallback then asked for "Eishockey" or "アイスホッケー". Plain JUnit: no resources, no
 * locale, nothing to translate (the module has no strings).
 */
class SportsQueryNamesTest {
    @Test fun everySportAsksTheSportsDbInEnglish() {
        val expected = mapOf(
            Sport.FOOTBALL to "Soccer", Sport.CRICKET to "Cricket", Sport.BASKETBALL to "Basketball",
            Sport.VOLLEYBALL to "Volleyball", Sport.AMERICAN_FOOTBALL to "American Football", Sport.HOCKEY to "Ice Hockey",
            Sport.BASEBALL to "Baseball", Sport.TENNIS to "Tennis", Sport.RUGBY to "Rugby", Sport.HANDBALL to "Handball",
        )
        assertEquals("every sport is listed", Sport.entries.toSet(), expected.keys)
        Sport.entries.forEach { assertEquals(it.name, expected[it], it.sportsDb) }
    }

    @Test fun theFallbackUrlCarriesTheEnglishName() {
        val day = LocalDate.of(2026, 11, 27)
        assertTrue(SportsScores.sportsDbUrl(Sport.AMERICAN_FOOTBALL, day).endsWith("d=2026-11-27&s=American%20Football"))
        assertTrue(SportsScores.sportsDbUrl(Sport.HOCKEY, day).endsWith("d=2026-11-27&s=Ice%20Hockey"))
    }
}
