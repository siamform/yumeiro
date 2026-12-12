/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.online

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * r31 §3 (C2a): the floating Yumix header (logo + name + greeting left; Search, Notifications,
 * Extensions right). The top bar lives in MTPlayerApp and the feed in OnlineHomeScreen; this object
 * is the small shared state between them, plus the pure rules the tests pin.
 */
object YumixHeader {
    /** The TV feed's category chip bar: kept across Stream Details so Back finds it hidden or shown as it was. */
    val chipBar = dev.asfakul.yumeiro.ui.components.HideOnScrollState()
    /** True once the feed scrolled down; the header comes back only at the very top (corrections item 1). */
    val hidden = MutableStateFlow(false)
    /** The feed is away from its top, so the header needs a solid backing to stay readable over posters. */
    val scrolled = MutableStateFlow(false)
    /** Extensions other than the built-in Yumeiro one that are on (the header icon shows only when there is one). */
    val pickable = MutableStateFlow(0)
    /** The feed shows the built-in Yumeiro extension on its own page (that page has its own switcher). */
    val yumeiroSelected = MutableStateFlow(false)
    /** The feed narrowed to one extension (the icon shows a dot). */
    val narrowed = MutableStateFlow(false)
    /** Bumped by the header Extensions icon; the feed opens its "Show videos from" sheet. */
    val pickerAsks = MutableStateFlow(0)

    fun askPicker() { pickerAsks.value = pickerAsks.value + 1 }

    /** r31 corrections item 15: bumped when Yumix is tapped again while its feed is on screen (scroll to top). */
    val topAsks = MutableStateFlow(0)
    fun askTop() { topAsks.value = topAsks.value + 1; hidden.value = false }

    /**
     * r48 item 33: "Turn on the Yumeiro extension" fills Yumix only when Yumeiro is off and no other extension is on
     * (once the engine has finished loading, so a slow start doesn't flash it). It used to block the whole feed
     * whenever Yumeiro was off, even with other extensions on.
     */
    fun needsYumeiro(yumeiroOn: Boolean, otherExtensionsOn: Int, engineSettled: Boolean): Boolean =
        !yumeiroOn && otherExtensionsOn == 0 && engineSettled

    /**
     * The Extensions icon rule (spec §3, reading recorded in AUDIT_R31_C): only on the Yumix online
     * page, never on Music or another link (YouTube, Gallery, Live TV opened in the Yumix slot);
     * hidden only when no extension besides the built-in Yumeiro one is on and nothing is narrowed.
     * r48 item 32: it used to hide while the Yumeiro extension was selected, which left no way back to
     * the other extensions; it now stays while Yumeiro (or anything else) is picked.
     */
    fun showExtensions(onYumixOnline: Boolean, pickable: Int, yumeiroSelected: Boolean): Boolean =
        onYumixOnline && (pickable > 0 || yumeiroSelected)

    /**
     * r31 corrections item 1 (replaces r31 §3 "back when scrolling stops"): the header hides as soon as
     * the feed moves down and stays hidden until the feed is back at its very top.
     */
    fun nextHidden(scrolling: Boolean, movedDown: Boolean, atTop: Boolean, wasHidden: Boolean): Boolean = when {
        atTop -> false
        movedDown && scrolling -> true
        else -> wasHidden
    }

    /** Called when Yumix leaves the screen, so another page never opens under a hidden header. */
    fun reset() { hidden.value = false; scrolled.value = false }

    /** r50 items 21/32: what "Show videos from" can pick among [names] (every extension, the built-in Yumeiro one too). */
    fun pickableCount(names: List<String>): Int = names.distinct().size

    /** Extensions besides the built-in Yumeiro one among [names]. */
    fun thirdParty(names: List<String>): Int = names.count { it != dev.asfakul.yumeiro.sources.hub.YumeiroHub.NAME }
}
