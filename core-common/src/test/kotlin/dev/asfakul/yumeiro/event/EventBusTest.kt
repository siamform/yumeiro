/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.event

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
class EventBusTest {
    private sealed interface Library : YuEvent
    private data class Added(val id: Int) : Library
    private data class Removed(val id: Int) : Library
    private data class Played(val id: Int) : YuEvent

    @Test fun deliversOnlyTheAskedTypeInPublishOrder() = runTest(UnconfinedTestDispatcher()) {
        val bus = EventBus()
        val got = mutableListOf<Added>()
        backgroundScope.launch { bus.events<Added>().collect { got += it } }
        bus.publish(Added(1))
        bus.publish(Played(9))
        bus.publish(Removed(1))
        bus.publish(Added(2))
        assertEquals(listOf(Added(1), Added(2)), got)
    }

    @Test fun aSupertypeGetsEverySubtype() = runTest(UnconfinedTestDispatcher()) {
        val bus = EventBus()
        val got = mutableListOf<Library>()
        backgroundScope.launch { bus.events<Library>().collect { got += it } }
        bus.publish(Added(1))
        bus.publish(Played(9))
        bus.publish(Removed(1))
        assertEquals(listOf(Added(1), Removed(1)), got)
    }

    @Test fun noReplayForALateSubscriber() = runTest(UnconfinedTestDispatcher()) {
        val bus = EventBus()
        bus.publish(Added(1)) // nobody listens: dropped, and it must not throw
        val got = mutableListOf<Added>()
        backgroundScope.launch { bus.events<Added>().collect { got += it } }
        bus.publish(Added(2))
        assertEquals(listOf(Added(2)), got)
    }

    @Test fun everySubscriberGetsEachEvent() = runTest(UnconfinedTestDispatcher()) {
        val bus = EventBus()
        val a = mutableListOf<Played>()
        val b = mutableListOf<Played>()
        backgroundScope.launch { bus.events<Played>().collect { a += it } }
        backgroundScope.launch { bus.events<Played>().collect { b += it } }
        assertEquals(2, bus.subscriberCount)
        bus.publish(Played(1))
        assertEquals(listOf(Played(1)), a)
        assertEquals(listOf(Played(1)), b)
    }

    @Test fun aSlowSubscriberNeverBlocksThePublisherAndKeepsTheNewest() {
        val bus = EventBus(bufferCapacity = 4)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val got = java.util.Collections.synchronizedList(mutableListOf<Int>())
        val done = CountDownLatch(1)
        val collector = thread(isDaemon = true) {
            kotlinx.coroutines.runBlocking {
                // UNDISPATCHED: subscribed before the first publish below.
                launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    // 0 (held in the handler) + the newest 4 = 5 events, then the collection ends.
                    bus.events<Played>().take(5).collect {
                        got += it.id
                        if (it.id == 0) { started.countDown(); release.await() }
                        if (it.id == LAST) done.countDown()
                    }
                }
                bus.publish(Played(0))
            }
        }
        assertTrue("collector started", started.await(5, TimeUnit.SECONDS))
        // The subscriber is stuck in its handler; 100 more events must not block this thread.
        val t0 = System.nanoTime()
        for (i in 1..LAST) bus.publish(Played(i))
        assertTrue("publish blocked", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0) < 2_000)
        release.countDown()
        assertTrue("newest event delivered", done.await(5, TimeUnit.SECONDS))
        collector.join(5_000)
        assertTrue("collection ended", !collector.isAlive)
        // The oldest waiting events were dropped: 0 (in the handler), then only the newest 4.
        assertEquals(listOf(0, LAST - 3, LAST - 2, LAST - 1, LAST), got.toList())
    }

    @Test fun publishFromManyThreadsLosesNothingWithinTheBuffer() = runTest(UnconfinedTestDispatcher()) {
        val bus = EventBus(bufferCapacity = 1_000)
        val got = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
        val job = backgroundScope.launch { bus.events<Played>().take(800).toList().forEach { got += it.id } }
        val threads = (0 until 8).map { t -> thread { for (i in 0 until 100) bus.publish(Played(t * 100 + i)) } }
        threads.forEach { it.join() }
        job.join()
        assertEquals((0 until 800).toSet(), got.toSet())
    }

    @Test fun bufferMustBePositive() {
        try {
            EventBus(bufferCapacity = 0)
            fail("0 accepted")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("bufferCapacity"))
        }
    }

    private companion object {
        const val LAST = 100
    }
}
