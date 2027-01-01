/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

/**
 * Restructure P2-10f: which owner (a feature) a caught error belongs to, from the place it was caught and its stack.
 * Moved unchanged from `FeatureContainment.classify` in `:app` (22-Dec item 72), made generic: each owner registers the
 * package strings it owns (rebuild diagnostics contract: "the package-string classification becomes a registry lookup").
 *
 * The frames are read in order: [where] first, then up to [MAX_CAUSES] throwables of the cause chain, [MAX_FRAMES] frames
 * each (`class.method`). The first frame that contains any registered string decides; within one frame the owners are
 * tried in registration order, except those in [last], which are tried after the others. Pure: no Android calls.
 */
class ErrorOwners<K : Any>(owners: List<Pair<K, List<String>>>, last: Set<K> = emptySet()) {
    private val order: List<Pair<K, List<String>>> = owners.sortedBy { if (it.first in last) 1 else 0 }

    /** Every owner and the strings it registered, in the order they are tried. */
    val registered: List<Pair<K, List<String>>> get() = order

    /** The owner named by the first matching frame, or null when no frame names one. */
    fun owner(where: String, error: Throwable?): K? =
        frames(where, error).firstNotNullOfOrNull { f -> order.firstOrNull { (_, packages) -> packages.any { p -> f.contains(p) } }?.first }

    companion object {
        const val MAX_CAUSES = 4
        const val MAX_FRAMES = 40

        /** [where], then `class.method` of the first [MAX_FRAMES] frames of the first [MAX_CAUSES] throwables. */
        fun frames(where: String, error: Throwable?): List<String> = buildList {
            add(where)
            generateSequence(error) { it.cause }.take(MAX_CAUSES).forEach { t -> t.stackTrace.take(MAX_FRAMES).forEach { add(it.className + "." + it.methodName) } }
        }
    }
}
