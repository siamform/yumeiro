/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Collections

/** P2-2: the start-up registry's contract (see [StartupRegistry]). */
class StartupRegistryTest {
    private val failures = Collections.synchronizedList(ArrayList<String>())
    private fun registry() = StartupRegistry<Any> { name, e -> failures += "$name:${e.javaClass.simpleName}" }

    private fun StartupRegistry<Any>.runAll(arg: Any): Thread = startBackground(arg, "test-start").also { it.join(5_000) }

    @Test fun phasesRunInOrderAndTasksInRegistrationOrder() {
        val log = Collections.synchronizedList(ArrayList<String>())
        val r = registry()
        // Registered out of phase order on purpose.
        r.register(StartupPhase.FIRST_FRAME, "f1") { log += "f1" }
        r.register(StartupPhase.WARM, "w1") { log += "w1" }
        r.register(StartupPhase.RESTORE, "r1") { log += "r1" }
        r.register(StartupPhase.FIRST_FRAME, "f2") { log += "f2" }
        r.register(StartupPhase.WARM, "w2") { log += "w2" }
        r.runAll(Any())
        assertEquals(listOf("r1", "w1", "w2", "f1", "f2"), log)
        assertEquals(listOf("f1", "f2"), r.names(StartupPhase.FIRST_FRAME))
    }

    @Test fun registeringANameAgainReplacesItInPlace() {
        val log = Collections.synchronizedList(ArrayList<String>())
        val r = registry()
        r.register(StartupPhase.FIRST_FRAME, "a") { log += "a-old" }
        r.register(StartupPhase.FIRST_FRAME, "b") { log += "b" }
        r.register(StartupPhase.FIRST_FRAME, "a") { log += "a-new" }
        r.runAll(Any())
        assertEquals(listOf("a-new", "b"), log)
        assertEquals(listOf("a", "b"), r.names(StartupPhase.FIRST_FRAME))
    }

    @Test fun restoreRunsOncePerArgument() {
        var runs = 0
        val r = registry()
        r.register(StartupPhase.RESTORE, "restore") { runs++ }
        val app = Any()
        assertFalse(r.restoreRan(app))
        r.runRestore(app)
        r.runRestore(app)
        r.runAll(app)
        assertEquals(1, runs)
        assertTrue(r.restoreRan(app))
        r.runRestore(Any())
        assertEquals("another argument gets its own restore", 2, runs)
    }

    @Test fun backgroundStartRunsTheRestoreFirstWhenItHasNotRun() {
        val log = Collections.synchronizedList(ArrayList<String>())
        val r = registry()
        r.register(StartupPhase.RESTORE, "restore") { log += "restore@" + Thread.currentThread().name }
        r.register(StartupPhase.WARM, "warm") { log += "warm@" + Thread.currentThread().name }
        val caller = Thread.currentThread().name
        r.runAll(Any())
        assertEquals(listOf("restore@$caller", "warm@test-start"), log)
    }

    @Test fun aFailingBackgroundTaskIsReportedAndTheNextOneStillRuns() {
        val log = Collections.synchronizedList(ArrayList<String>())
        val r = registry()
        r.register(StartupPhase.WARM, "warm-bad") { error("x") }
        r.register(StartupPhase.FIRST_FRAME, "ff-bad") { throw LinkageError("y") }
        r.register(StartupPhase.FIRST_FRAME, "ff-ok") { log += "ok" }
        r.runAll(Any())
        assertEquals(listOf("ok"), log)
        assertEquals(listOf("warm-bad:IllegalStateException", "ff-bad:LinkageError"), failures)
    }

    @Test fun aFailingReporterDoesNotStopTheTasks() {
        val log = Collections.synchronizedList(ArrayList<String>())
        val r = StartupRegistry<Any> { _, _ -> throw UnsupportedOperationException("reporter") }
        r.register(StartupPhase.WARM, "bad") { error("bad") }
        r.register(StartupPhase.WARM, "ok") { log += "ok" }
        r.runAll(Any())
        assertEquals(listOf("ok"), log)
    }

    @Test fun aFailingRestoreReachesTheCallerAndIsNotRetried() {
        var runs = 0
        val r = registry()
        r.register(StartupPhase.RESTORE, "restore") { runs++; error("bad backup") }
        val app = Any()
        try {
            r.runRestore(app)
            fail("the restore's exception must reach the caller")
        } catch (e: IllegalStateException) {
            assertEquals("bad backup", e.message)
        }
        r.runRestore(app)
        assertEquals(1, runs)
        assertTrue("restore failures are not background failures", failures.isEmpty())
    }

    @Test fun theBackgroundThreadHasTheAskedNameAndPriority() {
        val seen = Collections.synchronizedList(ArrayList<Any>())
        val r = registry()
        r.register(StartupPhase.WARM, "who") { seen += Thread.currentThread().name; seen += Thread.currentThread().priority }
        val t = r.startBackground(Any(), "yu-prefs", Thread.NORM_PRIORITY - 1)
        t.join(5_000)
        assertFalse(t.isAlive)
        assertEquals(listOf<Any>("yu-prefs", Thread.NORM_PRIORITY - 1), seen)
    }

    @Test fun theBackgroundStartRunsOncePerArgument() {
        val runs = Collections.synchronizedList(ArrayList<Any>())
        val r = registry()
        r.register(StartupPhase.WARM, "count") { runs += it }
        val app = Any()
        val first = r.startBackground(app, "yu-prefs")
        val second = r.startBackground(app, "yu-prefs")
        assertSame("a second start returns the first thread", first, second)
        first.join(5_000)
        assertEquals(listOf(app), runs)
        val other = Any()
        r.startBackground(other, "yu-prefs").join(5_000)
        assertEquals("another argument gets its own start", listOf(app, other), runs)
    }

    @Test fun aTaskNeedsAName() {
        try {
            registry().register(StartupPhase.WARM, " ") {}
            fail("a blank name must be refused")
        } catch (_: IllegalArgumentException) {
        }
    }
}
