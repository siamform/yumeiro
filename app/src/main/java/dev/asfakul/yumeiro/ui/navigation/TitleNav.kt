/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.navigation

import dev.asfakul.yumeiro.continuewatching.OpenTitle
import dev.asfakul.yumeiro.online.OnlineItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One-shot "open this title" requests from outside Compose (widget, shortcuts). Restructure P2-11b: moved here from the
 * widget (the shell owns navigation, ADR-0001); the same behaviour.
 */
object TitleNav {
    private val _pending = MutableStateFlow<OnlineItem?>(null)
    val pending: StateFlow<OnlineItem?> = _pending.asStateFlow()
    fun open(item: OnlineItem) { _pending.value = item }
    fun consumed() { _pending.value = null }
}

/** The widget's title as the app's online item (no poster headers: the intent never carried them). */
fun OpenTitle.toOnlineItem(): OnlineItem = OnlineItem(name, url, api, posterUrl, emptyMap(), type)
