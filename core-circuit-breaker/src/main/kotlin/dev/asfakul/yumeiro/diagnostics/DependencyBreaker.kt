/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

/**
 * Restructure Phase 1, P1-8 (D-018, owner prompt 006: wrap, do not rebuild): the contract a module depends on to
 * guard calls to one dependency. [CircuitBreaker] is the only implementation; [Breakers.of] hands one out per kind.
 * New code takes a [DependencyBreaker], so a test can pass a fake and no module needs the [Breakers] singleton.
 */
interface DependencyBreaker {
    /** True when a call to [key] may go through now (CLOSED, or the one HALF_OPEN probe). */
    fun allow(key: String): Boolean

    fun success(key: String)

    fun failure(key: String)

    /** Back to CLOSED for [key]; null = every key. */
    fun reset(key: String? = null)

    fun state(key: String): CircuitBreaker.State
}
