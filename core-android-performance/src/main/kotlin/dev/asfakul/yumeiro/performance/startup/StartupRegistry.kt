/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance.startup

import java.util.WeakHashMap

/**
 * Restructure Phase 2, P2-2 (startup level-2 map): the phases of app start-up, in the order they run.
 */
enum class StartupPhase {
    /** A staged restore or reset is applied. Nothing may read a setting or a file before it. Runs on the caller. */
    RESTORE,

    /** Settings files are opened and parsed off the main thread, so the first screen finds them loaded. */
    WARM,

    /** Other data the first screen reads (inbox, bookmarks, flags, …), loaded off the main thread. */
    FIRST_FRAME,
}

/**
 * Restructure Phase 2, P2-2: the start-up task registry. A feature registers what it needs warmed at start
 * instead of the application class calling it directly.
 *
 * The contract:
 * - Tasks run phase by phase ([StartupPhase] order), and in registration order within a phase.
 * - [register] is idempotent by name: registering a name again replaces the task and keeps its place.
 * - [StartupPhase.RESTORE] tasks run on the caller's thread and are **not** guarded: an exception reaches the
 *   caller, as before the registry. [runRestore] runs them once per argument.
 * - [StartupPhase.WARM] and [StartupPhase.FIRST_FRAME] tasks run on one background thread, each guarded:
 *   a failure goes to [onFailure] (name and exception) and the next task still runs.
 * - [startBackground] always runs the restore first when it has not run for that argument yet, so no warm-up
 *   can load a file a restore is about to replace. It starts the background thread once per argument; a later call
 *   returns the first call's thread (startup audit R-3: a second start no longer loads everything twice).
 *
 * No Android calls, so the rules are tested with plain JUnit.
 */
class StartupRegistry<C : Any>(private val onFailure: (name: String, error: Throwable) -> Unit) {
    private class Entry<C>(val phase: StartupPhase, val name: String, val task: (C) -> Unit)

    private val lock = Any()
    private val entries = ArrayList<Entry<C>>()
    private val restored = WeakHashMap<C, Boolean>()
    private val started = WeakHashMap<C, Thread>()

    /** Adds [task] to [phase] under [name], or replaces the task already registered under [name] in place. */
    fun register(phase: StartupPhase, name: String, task: (C) -> Unit) {
        require(name.isNotBlank()) { "a start-up task needs a name" }
        synchronized(lock) {
            val i = entries.indexOfFirst { it.name == name }
            val entry = Entry(phase, name, task)
            if (i >= 0) entries[i] = entry else entries += entry
        }
    }

    /** The names registered for [phase], in the order they run. */
    fun names(phase: StartupPhase): List<String> = snapshot(phase).map { it.name }

    /** Runs the [StartupPhase.RESTORE] tasks for [arg] on this thread, once per [arg]. Exceptions propagate. */
    fun runRestore(arg: C) {
        synchronized(lock) {
            if (restored[arg] == true) return
            // Marked first: a restore that throws is not retried by a later start, as before the registry.
            restored[arg] = true
        }
        for (e in snapshot(StartupPhase.RESTORE)) e.task(arg)
    }

    /** True once [runRestore] has run (or started) for [arg]. */
    fun restoreRan(arg: C): Boolean = synchronized(lock) { restored[arg] == true }

    /**
     * Runs the restore for [arg] if it has not run yet, then starts a thread named [threadName] at [priority]
     * that runs [StartupPhase.WARM], then [StartupPhase.FIRST_FRAME]. Once per [arg]: a later call starts nothing
     * and returns the thread the first call started.
     */
    fun startBackground(arg: C, threadName: String, priority: Int = Thread.NORM_PRIORITY): Thread {
        runRestore(arg)
        synchronized(lock) {
            started[arg]?.let { return it }
            val tasks = entries.filter { it.phase == StartupPhase.WARM } + entries.filter { it.phase == StartupPhase.FIRST_FRAME }
            val thread = Thread({ runGuarded(tasks, arg) }, threadName).apply { this.priority = priority }
            started[arg] = thread
            thread.start()
            return thread
        }
    }

    private fun runGuarded(tasks: List<Entry<C>>, arg: C) {
        for (e in tasks) {
            // Every Throwable, as the old code's runCatching per call; now the failure is reported.
            runCatching { e.task(arg) }.onFailure { t -> runCatching { onFailure(e.name, t) } }
        }
    }

    private fun snapshot(phase: StartupPhase): List<Entry<C>> = synchronized(lock) { entries.filter { it.phase == phase } }
}
