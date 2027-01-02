/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

/**
 * Restructure Phase 2, P2-3 (text level-2 map): one package's (later one module's) classes whose static initialiser
 * compiles pattern constants. The owner lists its own classes, so the list moves with the code and no central file
 * names another feature's classes.
 */
interface PatternHolders {
    /** The owning package or module, for example `online`. */
    val owner: String

    /**
     * JVM binary names (`a.b.C`, `a.b.C$D`, `a.b.FileKt`). A minified build renames classes, so each name must also be
     * kept by a `-keepnames` rule, or [PatternWarmup.run] can't find it (BUG-008).
     */
    val classNames: List<String>
}

/**
 * Restructure Phase 2, P2-3: the pattern warm-up registry. Initialising a holder class compiles its patterns; doing
 * that on a background thread at start keeps the one-time cost off the main thread (R15).
 *
 * The contract:
 * - [register] is idempotent by [PatternHolders.owner]: registering an owner again replaces its list in place.
 * - [run] initialises every registered class once each, in registration order (a name listed twice is loaded once).
 *   Each class is guarded: a name that is not found goes to [Report.missing], and a class whose initialiser throws goes
 *   to [Report.failed]. Neither stops the rest.
 * - The registry holds no class names of its own (core modules name no app class, scripts/ci/module_rules.sh).
 */
class PatternWarmup {
    /** What one [run] did. */
    class Report(val initialized: Int, val missing: List<String>, val failed: List<String>) {
        val clean: Boolean get() = missing.isEmpty() && failed.isEmpty()
    }

    private val lock = Any()
    private val lists = ArrayList<PatternHolders>()

    /** Adds [holders], or replaces the list already registered for the same owner, in place. */
    fun register(holders: PatternHolders) {
        require(holders.owner.isNotBlank()) { "a pattern holder list needs an owner" }
        synchronized(lock) {
            val i = lists.indexOfFirst { it.owner == holders.owner }
            if (i >= 0) lists[i] = holders else lists += holders
        }
    }

    /** The registered owners, in registration order. */
    fun owners(): List<String> = synchronized(lock) { lists.map { it.owner } }

    /** Every registered class name, in registration order, each once. */
    fun classNames(): List<String> = synchronized(lock) { lists.flatMap { it.classNames } }.distinct()

    /** Initialises every registered class through [loader] on this thread, guarded per class. */
    fun run(loader: ClassLoader?): Report {
        var initialized = 0
        val missing = ArrayList<String>()
        val failed = ArrayList<String>()
        for (name in classNames()) {
            when (runCatching { Class.forName(name, true, loader) }.exceptionOrNull()) {
                null -> initialized++
                is ClassNotFoundException -> missing += name
                else -> failed += name
            }
        }
        return Report(initialized, missing, failed)
    }
}
