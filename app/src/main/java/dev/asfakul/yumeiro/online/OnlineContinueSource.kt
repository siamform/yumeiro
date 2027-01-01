/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import android.content.Context
import dev.asfakul.yumeiro.continuewatching.ContinueEntry
import dev.asfakul.yumeiro.continuewatching.ContinueSource

/**
 * Restructure P2-11b: the Continue Watching contract over the online history. The first title the home feed would show
 * ([OnlineHistory.forFeed]: the 18+ settings, finished titles left out), as the widget read it before.
 */
class OnlineContinueSource(context: Context) : ContinueSource {
    private val app = context.applicationContext

    override fun latest(): ContinueEntry? {
        OnlineHistory.ensureLoaded(app)
        val e = OnlineHistory.forFeed(OnlineHistory.entries.value).firstOrNull() ?: return null
        return ContinueEntry(e.api, e.url, e.name, e.posterUrl, e.posterHeaders, e.type, e.episodeLabel, e.positionMs, e.durationMs)
    }
}
