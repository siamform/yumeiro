/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/** TK-04 (prompt 031): every Refract movie log uses one key per film and day, so a retried save is not logged twice. */
class RefractMovieKeyTest {
    private val day = LocalDate.of(2027, 1, 2)

    @Test fun theSameFilmOnTheSameDayHasOneKey() {
        assertEquals(RefractApi.movieLogKey("m-1", day), RefractApi.movieLogKey("m-1", day))
        // The player's log used this key before; the manual save now sends the same one.
        assertEquals(UUID.nameUUIDFromBytes("m-1|$day".toByteArray()).toString(), RefractApi.movieLogKey("m-1", day))
    }

    @Test fun anotherFilmOrDayIsANewPlay() {
        assertNotEquals(RefractApi.movieLogKey("m-1", day), RefractApi.movieLogKey("m-2", day))
        assertNotEquals(RefractApi.movieLogKey("m-1", day), RefractApi.movieLogKey("m-1", day.plusDays(1)))
    }

    @Test fun bothWritersUseTheSharedKey() {
        val src = dev.asfakul.yumeiro.testing.SourceTree.kotlinFiles()
            .filter { it.name == "Refract.kt" || it.name == "RefractWrite.kt" }
        assertEquals(2, src.size)
        src.forEach { f ->
            val t = f.readText()
            assertTrue("${f.name} sends a random Idempotency-Key", "randomUUID" !in t)
            assertTrue("${f.name} does not use RefractApi.movieLogKey", "RefractApi.movieLogKey(" in t)
        }
    }
}
