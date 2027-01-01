/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import dev.asfakul.yumeiro.MainActivity
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.diagnostics.DiagLog
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineItem
import dev.asfakul.yumeiro.security.Privacy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Home-screen widget: the last title you watched online, its episode and progress, one tap to open
 * it. Plain RemoteViews (no Glance dependency). Hidden while incognito or app lock is on, or while the
 * open profile is locked, so the home screen never reveals what you watch.
 *
 * Restructure P2-11a: the rules are in [WidgetRules], [RenderThrottle] and [RenderGenerations]; failures that were
 * silent go to the diagnostics log (ADR-0006); posters load in [WidgetPoster]; BUG-002, BUG-004 and BUG-005 are fixed.
 */
class ContinueWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch { try { render(context.applicationContext, manager, ids) } finally { pending.finish() } }
    }

    companion object {
        const val ACTION_OPEN_TITLE = "dev.asfakul.yumeiro.OPEN_TITLE"
        const val EXTRA_API = "api"; const val EXTRA_URL = "url"; const val EXTRA_NAME = "name"
        const val EXTRA_POSTER = "poster"; const val EXTRA_TYPE = "type"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val throttle = RenderThrottle()
        private val generations = RenderGenerations()

        /**
         * Called on every progress save: re-render when the title or episode changes, or every
         * 2 minutes. [key] is the title key plus the episode ([OnlineHistory.record]).
         */
        fun maybeRefresh(context: Context, key: String) {
            val now = System.currentTimeMillis()
            if (!throttle.due(key, now)) return
            renderAll(context)
            throttle.rendered(key, now)
        }

        /**
         * Re-render every placed widget (cheap no-op when none are placed). Called when the shown
         * state changes outside progress saves (removed, cleared, incognito, lock, a profile's lock,
         * 18+ settings), so the next save re-renders even for the same title: before, a title played again
         * within 2 minutes of being removed stayed off the widget.
         */
        fun refresh(context: Context) {
            throttle.reset()
            renderAll(context)
        }

        /**
         * BUG-005: once per start, after [Privacy.load] (MTApplication.onCreate), so the widget follows a control that
         * changed before the restart (a profile switch restarts the app). Off the main thread: the widget-id lookup
         * is a call into the system.
         */
        fun refreshAtStart(context: Context) {
            val app = context.applicationContext
            scope.launch { refresh(app) }
        }

        private fun renderAll(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, ContinueWidget::class.java)) }
                .onFailure { DiagLog.error("widget: widget ids", it) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            val gen = generations.next()
            scope.launch { render(app, manager, ids, gen) }
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray, gen: Long = generations.next()) {
            OnlineHistory.ensureLoaded(context)
            val hidden = WidgetRules.hidden(
                Privacy.incognito.value, Privacy.lockEnabled.value,
                profileHidden = { dev.asfakul.yumeiro.profiles.Profiles.hideFromWidget(context) }, // PR-1
                onProfileError = { DiagLog.error("widget: profile check", it) },
            )
            val entry = if (hidden) null else OnlineHistory.forFeed(OnlineHistory.entries.value).firstOrNull()
            val views = RemoteViews(context.packageName, R.layout.widget_continue)
            if (entry == null) empty(context, views, hidden) else shown(context, views, entry)
            // A poster can take up to 8 s; a newer request (removal, incognito, next title) may have
            // rendered meanwhile. Painting this older state would bring it back.
            generations.paintIfNewest(gen) {
                runCatching { manager.updateAppWidget(ids, views) }.onFailure { DiagLog.error("widget: update", it) }
            }
        }

        private fun empty(context: Context, views: RemoteViews, hidden: Boolean) {
            val openApp = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty_title))
            // BUG-002: the hidden note is a translated string (it was an English literal).
            views.setTextViewText(R.id.widget_subtitle, context.getString(if (hidden) R.string.widget_hidden else R.string.widget_empty_body))
            views.setViewVisibility(R.id.widget_progress, View.GONE)
            views.setTextViewText(R.id.widget_action, context.getString(R.string.widget_open))
            views.setImageViewResource(R.id.widget_poster, R.drawable.ic_app_logo)
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            views.setOnClickPendingIntent(R.id.widget_action, openApp)
        }

        private suspend fun shown(context: Context, views: RemoteViews, entry: OnlineHistory.Entry) {
            views.setTextViewText(R.id.widget_title, entry.name)
            views.setTextViewText(R.id.widget_subtitle, listOfNotNull(entry.episodeLabel, entry.api).joinToString(" · "))
            val pct = WidgetRules.progress(entry.positionMs, entry.durationMs)
            views.setViewVisibility(R.id.widget_progress, if (pct > 0) View.VISIBLE else View.GONE)
            views.setProgressBar(R.id.widget_progress, WidgetRules.PROGRESS_MAX, pct, false)
            views.setTextViewText(R.id.widget_action, context.getString(R.string.widget_resume))
            val pi = PendingIntent.getActivity(context, 1, openIntent(context, entry), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            views.setOnClickPendingIntent(R.id.widget_action, pi)
            val bmp = entry.posterUrl?.let { WidgetPoster.load(context, it, entry.posterHeaders) }
            if (bmp != null) views.setImageViewBitmap(R.id.widget_poster, bmp) else views.setImageViewResource(R.id.widget_poster, R.drawable.ic_app_logo)
        }

        /** The intent a tap on a shown title sends; [itemFrom] reads it back. */
        internal fun openIntent(context: Context, entry: OnlineHistory.Entry): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_TITLE)
                .putExtra(EXTRA_API, entry.api).putExtra(EXTRA_URL, entry.url).putExtra(EXTRA_NAME, entry.name)
                .putExtra(EXTRA_POSTER, entry.posterUrl).putExtra(EXTRA_TYPE, entry.type)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Parses the widget's open intent back into a title. */
        fun itemFrom(intent: Intent?): OnlineItem? {
            if (intent?.action != ACTION_OPEN_TITLE) return null
            val api = intent.getStringExtra(EXTRA_API) ?: return null
            val url = intent.getStringExtra(EXTRA_URL) ?: return null
            return OnlineItem(intent.getStringExtra(EXTRA_NAME).orEmpty(), url, api, intent.getStringExtra(EXTRA_POSTER), emptyMap(), intent.getStringExtra(EXTRA_TYPE))
        }
    }
}

/** One-shot "open this title" requests from outside Compose (widget, shortcuts). */
object TitleNav {
    private val _pending = MutableStateFlow<OnlineItem?>(null)
    val pending: StateFlow<OnlineItem?> = _pending.asStateFlow()
    fun open(item: OnlineItem) { _pending.value = item }
    fun consumed() { _pending.value = null }
}
