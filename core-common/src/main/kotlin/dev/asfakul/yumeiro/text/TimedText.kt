/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

/**
 * SO-29: text for a regex that came from outside (a Legado `##pattern##` rule). Java's regex engine reads its input only
 * through [get], so a pattern that backtracks for a very long time reads it very many times; after [budgetMs] the next
 * reads throw [TooSlow] and the match stops. Parts handed out by [subSequence] (the groups of a match) are plain text.
 */
class TimedText(private val text: CharSequence, budgetMs: Long) : CharSequence {
    /** The regex ran out of time. */
    class TooSlow : RuntimeException("The pattern took too long")

    private val deadline = System.nanoTime() + budgetMs * NANOS_PER_MS
    private var reads = 0

    override val length: Int get() = text.length

    override fun get(index: Int): Char {
        if (++reads and CHECK_EVERY == 0 && System.nanoTime() > deadline) throw TooSlow()
        return text[index]
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = text.subSequence(startIndex, endIndex)

    override fun toString(): String = text.toString()

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
        /** The clock is read once per this many + 1 reads (a power of two minus one, used as a mask). */
        const val CHECK_EVERY = 0xFFF
    }
}
