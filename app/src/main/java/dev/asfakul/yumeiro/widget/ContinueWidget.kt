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
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.continuewatching.ContinueEntry
import dev.asfakul.yumeiro.continuewatching.ContinueStateChanged
import dev.asfakul.yumeiro.continuewatching.OpenTitle
import dev.asfakul.yumeiro.diagnostics.DiagLog
import dev.asfakul.yumeiro.event.EventBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Home-screen widget: the last title you watched online, its episode and progress, one tap to open
 * it. Plain RemoteViews (no Glance dependency). Hidden while incognito or app lock is on, or while the
 * open profile is locked, so the home screen never reveals what you watch.
 *
 * Restructure P2-11a: the rules are in [WidgetRules], [RenderThrottle] and [RenderGenerations]; failures that were
 * silent go to the diagnostics log (ADR-0006); posters load in [WidgetPoster]; BUG-002, BUG-004 and BUG-005 are fixed.
 * P2-11b: nothing calls the widget any more. The history, privacy, profile and 18+ code publish
 * [ContinueStateChanged] on the app's [EventBus] ([attach] subscribes), and the widget reads the contracts in
 * [WidgetDeps] (the app's DI graph), not the app's objects.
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
        private val subscribed = AtomicBoolean()

        /** The application the event handler renders for (the newest [attach]). */
        @Volatile private var app: Context? = null

        /**
         * P2-11b: called once per start from MTApplication.onCreate, right after Privacy.load. Subscribes to [bus]
         * (once per process; the subscription is in place when this returns, so an event published next is not
         * missed), then re-renders once (BUG-005: controls changed before this start, a profile switch restarts the
         * app). The re-render runs off the main thread: the widget-id lookup is a call into the system.
         */
        fun attach(context: Context, bus: EventBus) {
            val a = context.applicationContext
            app = a
            if (subscribed.compareAndSet(false, true)) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    bus.events<ContinueStateChanged>().collect { e ->
                        val c = app ?: return@collect
                        // One failing event must not end the subscription (every later change would be missed).
                        runCatching { on(c, e) }.onFailure { DiagLog.error("widget: event", it) }
                    }
                }
            }
            scope.launch { refresh(a) }
        }

        /** One event: a forced change re-renders now, a progress save through the throttle. */
        internal fun on(context: Context, e: ContinueStateChanged) {
            val key = e.key
            if (e.force || key == null) refresh(context) else maybeRefresh(context, key)
        }

        /**
         * Called on every progress save: re-render when the title or episode changes, or every
         * 2 minutes. [key] is the title key plus the episode (OnlineHistory.record).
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
            // Without its contracts the widget paints nothing (the last paint stays); WidgetDeps logs why.
            val deps = WidgetDeps.current() ?: return
            val hidden = WidgetRules.hidden(
                deps.privacy.incognito.value, deps.privacy.lockEnabled.value,
                profileHidden = deps.profileLock::currentProfileLocked, // PR-1
                onProfileError = { DiagLog.error("widget: profile check", it) },
            )
            // P2-11b: the history is read only when something may be shown.
            val entry = if (hidden) null else runCatching { deps.source.latest() }.onFailure { DiagLog.error("widget: history", it) }.getOrNull()
            val views = RemoteViews(context.packageName, R.layout.widget_continue)
            if (entry == null) empty(context, deps.host, views, hidden) else shown(context, deps.host, views, entry)
            // A poster can take up to 8 s; a newer request (removal, incognito, next title) may have
            // rendered meanwhile. Painting this older state would bring it back.
            generations.paintIfNewest(gen) {
                runCatching { manager.updateAppWidget(ids, views) }.onFailure { DiagLog.error("widget: update", it) }
            }
        }

        private fun empty(context: Context, host: WidgetHost, views: RemoteViews, hidden: Boolean) {
            val openApp = PendingIntent.getActivity(context, 0, host.mainIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty_title))
            // BUG-002: the hidden note is a translated string (it was an English literal).
            views.setTextViewText(R.id.widget_subtitle, context.getString(if (hidden) R.string.widget_hidden else R.string.widget_empty_body))
            views.setViewVisibility(R.id.widget_progress, View.GONE)
            views.setTextViewText(R.id.widget_action, context.getString(dev.asfakul.yumeiro.designsystem.R.string.widget_open))
            views.setImageViewResource(R.id.widget_poster, dev.asfakul.yumeiro.designsystem.R.drawable.ic_app_logo)
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            views.setOnClickPendingIntent(R.id.widget_action, openApp)
        }

        private suspend fun shown(context: Context, host: WidgetHost, views: RemoteViews, entry: ContinueEntry) {
            views.setTextViewText(R.id.widget_title, entry.name)
            views.setTextViewText(R.id.widget_subtitle, listOfNotNull(entry.episodeLabel, entry.api).joinToString(" · "))
            val pct = WidgetRules.progress(entry.positionMs, entry.durationMs)
            views.setViewVisibility(R.id.widget_progress, if (pct > 0) View.VISIBLE else View.GONE)
            views.setProgressBar(R.id.widget_progress, WidgetRules.PROGRESS_MAX, pct, false)
            views.setTextViewText(R.id.widget_action, context.getString(dev.asfakul.yumeiro.designsystem.R.string.widget_resume))
            val pi = PendingIntent.getActivity(context, 1, openIntent(context, host, entry), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            views.setOnClickPendingIntent(R.id.widget_action, pi)
            val bmp = entry.posterUrl?.let { WidgetPoster.load(context, it, entry.posterHeaders) }
            if (bmp != null) views.setImageViewBitmap(R.id.widget_poster, bmp) else views.setImageViewResource(R.id.widget_poster, dev.asfakul.yumeiro.designsystem.R.drawable.ic_app_logo)
        }

        /** The intent a tap on a shown title sends; [itemFrom] reads it back. */
        internal fun openIntent(context: Context, host: WidgetHost, entry: ContinueEntry): Intent =
            host.mainIntent(context).setAction(ACTION_OPEN_TITLE)
                .putExtra(EXTRA_API, entry.api).putExtra(EXTRA_URL, entry.url).putExtra(EXTRA_NAME, entry.name)
                .putExtra(EXTRA_POSTER, entry.posterUrl).putExtra(EXTRA_TYPE, entry.type)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Parses the widget's open intent back into a title (P2-11b: the core [OpenTitle], not the app's item). */
        fun itemFrom(intent: Intent?): OpenTitle? {
            val i = intent?.takeIf { it.action == ACTION_OPEN_TITLE }
            val api = i?.getStringExtra(EXTRA_API)
            val url = i?.getStringExtra(EXTRA_URL)
            return if (i == null || api == null || url == null) null
            else OpenTitle(i.getStringExtra(EXTRA_NAME).orEmpty(), url, api, i.getStringExtra(EXTRA_POSTER), i.getStringExtra(EXTRA_TYPE))
        }
    }
}
