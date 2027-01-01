/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.event

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filterIsInstance

/**
 * An event one feature tells others about (rebuild ADR-0001 §1: features never call each other; they talk through
 * core contracts and this bus). Each event type is an immutable class (or object) owned by the contract that
 * publishes it, for example a `ContinueChanged` in the widget's contract.
 */
interface YuEvent

/**
 * Restructure Phase 2, P2-1: the typed event bus.
 *
 * Semantics (the contract every feature relies on):
 * - **Fire and forget.** [publish] never suspends, never blocks and never throws, so it is safe from any thread,
 *   the main thread included.
 * - **No replay.** Only subscribers collecting at the moment of [publish] get the event. Events are signals
 *   ("something changed"), never state: state stays in the owning feature's `StateFlow`, which a late reader can
 *   read at any time.
 * - **Bounded.** A slow subscriber never holds up a publisher. When more than [bufferCapacity] events wait for
 *   one, the oldest waiting event is dropped, so a handler must be idempotent ("refresh", not "add 1").
 * - **Typed.** [events] delivers only the events of the asked type (and its subtypes), in publish order.
 *
 * One instance is shared by the app (made in the DI graph); tests make their own.
 */
class EventBus(val bufferCapacity: Int = DEFAULT_BUFFER) {
    init {
        require(bufferCapacity > 0) { "bufferCapacity must be > 0, was $bufferCapacity" }
    }

    private val flow = MutableSharedFlow<YuEvent>(
        replay = 0,
        extraBufferCapacity = bufferCapacity,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Every event, for the rare subscriber that handles several types; prefer [events]. */
    val all: SharedFlow<YuEvent> = flow.asSharedFlow()

    /** Sends [event] to the current subscribers. With `DROP_OLDEST` the emit always succeeds at once. */
    fun publish(event: YuEvent) {
        flow.tryEmit(event)
    }

    /** The events of type [T] (and its subtypes), in publish order, from the moment of collection on. */
    inline fun <reified T : YuEvent> events(): Flow<T> = all.filterIsInstance<T>()

    /** Number of subscribers collecting right now (diagnostics and tests). */
    val subscriberCount: Int get() = flow.subscriptionCount.value

    companion object {
        /** Enough for a burst of changes on one frame; a handler that falls this far behind only needs the newest. */
        const val DEFAULT_BUFFER: Int = 64
    }
}
