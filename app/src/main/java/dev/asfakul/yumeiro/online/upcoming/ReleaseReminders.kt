/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.upcoming

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * r48 item 28: per-title release reminders on the Upcoming page (anime, series, movies).
 *
 * The bell on an Upcoming title keeps it here (per profile, backed up with the Library). [ReleaseReminderWorker]
 * wakes once at the next air time (WorkManager, no exact alarm, no polling loop), posts one notification per
 * episode or release (the inbox id is the episode's, so a second run never repeats it), moves a series or anime to
 * its next listed episode from the calendars Upcoming already loads (Simkl, free), and schedules itself again.
 * A movie's reminder ends after its release notice. A title with no next date stays, shown as "Date not announced".
 * Respects Settings → Notifications → new episodes (the same switch and channel as tracker episode alerts).
 * Times: the calendar's air time when it has one, otherwise 09:00 on the day, both in the phone's current zone.
 */
object ReleaseReminders {
    data class Reminder(
        val key: String, val kind: Upcoming.Kind, val title: String, val poster: String?,
        /** Next air day, or null when no date is listed now. */
        val day: LocalDate?, val time: LocalTime?, val label: String?,
        /** The fire key of the last notice sent (dedupe). */
        val lastFired: String? = null,
    )

    const val MAX = 200
    private const val TAG = "ReleaseReminders"
    private const val KEY = "list"
    private const val WORK = "release_reminders"
    val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)
    private const val MIN_WAKE_MS = 15L * 60 * 1000
    private const val MAX_WAKE_MS = 12L * 60 * 60 * 1000

    private val _all = MutableStateFlow<List<Reminder>>(emptyList())
    val all: StateFlow<List<Reminder>> = _all.asStateFlow()
    @Volatile private var loadedFor: String? = null

    private fun prefsName(c: Context) = dev.asfakul.yumeiro.profiles.Profiles.prefsName(c, "release_reminders")
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(prefsName(c), Context.MODE_PRIVATE)

    fun load(c: Context) {
        val n = prefsName(c)
        if (loadedFor == n) return
        _all.value = decode(prefs(c).getString(KEY, null))
        loadedFor = n
    }

    private fun save(c: Context, list: List<Reminder>) {
        _all.value = list
        prefs(c).edit().putString(KEY, encode(list)).apply()
    }

    // ---- pure ----

    /**
     * One title of one kind, by its folded title: Upcoming lists come from several sources (Simkl, TMDB, TVmaze,
     * Wikidata) whose ids don't match, and the worker reads the free Simkl calendars to find the next episode.
     */
    fun keyOf(e: Upcoming.Entry, kind: Upcoming.Kind): String = kind.name + ":" + UpcomingFilter.fold(e.title)

    fun fromEntry(e: Upcoming.Entry, kind: Upcoming.Kind) = Reminder(keyOf(e, kind), kind, e.title, e.posterUrl, e.day, e.time, e.episodeLabel)

    fun fireAt(r: Reminder, zone: ZoneId): Instant? = r.day?.atTime(r.time ?: DEFAULT_TIME)?.atZone(zone)?.toInstant()

    fun fireKey(r: Reminder): String? = r.day?.let { "${r.key}|$it|${r.label.orEmpty()}" }

    fun due(r: Reminder, now: Instant, zone: ZoneId): Boolean {
        val at = fireAt(r, zone) ?: return false
        return !at.isAfter(now) && fireKey(r) != r.lastFired
    }

    /** Pure: the next time any reminder needs a run, or null. */
    fun nextWake(list: List<Reminder>, now: Instant, zone: ZoneId): Instant? =
        list.filter { fireKey(it) != it.lastFired }.mapNotNull { fireAt(it, zone) }.filter { it.isAfter(now) }.minOrNull()

    /**
     * Pure: [r] moved to its next listed release in [entries] (the calendars of its kind). A series or anime that was
     * already announced keeps waiting for the soonest episode on or after today that wasn't notified; nothing listed
     * keeps the date it has (or none).
     */
    fun advance(r: Reminder, entries: List<Upcoming.Entry>, today: LocalDate): Reminder {
        val next = entries.asSequence().filter { keyOf(it, r.kind) == r.key && !it.day.isBefore(today) }
            .map { fromEntry(it, r.kind).copy(lastFired = r.lastFired, poster = it.posterUrl ?: r.poster) }
            .filter { fireKey(it) != r.lastFired }
            .minByOrNull { it.day!! }
        return next ?: r
    }

    /** "in 2 d 3 h", "in 3 h 20 min", "in 12 min", "Out now", "Date not announced". */
    fun countdown(r: Reminder, now: Instant, zone: ZoneId): String {
        val at = fireAt(r, zone) ?: return tr(R.string.rr_no_date, "Date not announced")
        val mins = (at.epochSecond - now.epochSecond) / 60
        if (mins <= 0) return tr(R.string.rr_out_now, "Out now")
        val d = mins / (24 * 60); val h = (mins / 60) % 24; val m = mins % 60
        return when {
            d > 0 -> tr(R.string.rr_in_dh, "in %1\$d d %2\$d h", d.toInt(), h.toInt())
            h > 0 -> tr(R.string.rr_in_hm, "in %1\$d h %2\$d min", h.toInt(), m.toInt())
            else -> tr(R.string.rr_in_m, "in %1\$d min", m.toInt().coerceAtLeast(1))
        }
    }

    fun toggle(list: List<Reminder>, r: Reminder): List<Reminder> =
        if (list.any { it.key == r.key }) list.filterNot { it.key == r.key } else (listOf(r) + list).take(MAX)

    fun encode(list: List<Reminder>): String = JSONArray().also { a ->
        list.forEach { r ->
            a.put(JSONObject().put("k", r.key).put("kind", r.kind.name).put("t", r.title).put("p", r.poster ?: "")
                .put("d", r.day?.toString() ?: "").put("tm", r.time?.toString() ?: "").put("l", r.label ?: "").put("f", r.lastFired ?: ""))
        }
    }.toString()

    fun decode(s: String?): List<Reminder> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val kind = Upcoming.Kind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
            Reminder(
                o.optString("k").ifBlank { return@mapNotNull null }, kind, o.optString("t"), o.optString("p").ifBlank { null },
                o.optString("d").ifBlank { null }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                o.optString("tm").ifBlank { null }?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
                o.optString("l").ifBlank { null }, o.optString("f").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    // ---- device ----

    fun isOn(key: String) = _all.value.any { it.key == key }

    /** The bell: adds or removes [e]; schedules the next wake. */
    fun toggle(c: Context, e: Upcoming.Entry, kind: Upcoming.Kind): Boolean {
        load(c)
        val r = fromEntry(e, kind)
        val next = toggle(_all.value, r)
        save(c, next)
        schedule(c)
        return next.any { it.key == r.key }
    }

    fun remove(c: Context, key: String) { load(c); save(c, _all.value.filterNot { it.key == key }); schedule(c) }

    /** One run: refresh the next dates, notify what is out, schedule the next wake. Returns how many were sent. */
    suspend fun run(c: Context, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Int = withContext(Dispatchers.IO) {
        load(c)
        var list = _all.value
        if (list.isEmpty()) { schedule(c, fromWorker = true); return@withContext 0 }
        val today = now.atZone(zone).toLocalDate()
        val client = dev.asfakul.yumeiro.network.NetworkClient.get(c)
        val byKind = list.map { it.kind }.distinct().associateWith { k ->
            (if (Upcoming.isFresh(c, k)) Upcoming.cached(c, k, today) else null)
                ?: runCatching { Upcoming.refresh(c, client, k, today, zone) }.getOrNull()
                ?: Upcoming.cached(c, k, today).orEmpty()
        }
        list = list.map { advance(it, byKind[it.kind].orEmpty(), today) }
        var sent = 0
        list = list.mapNotNull { r ->
            if (!due(r, now, zone)) return@mapNotNull r
            val fk = fireKey(r)!!
            val title = when (r.kind) {
                Upcoming.Kind.MOVIES -> tr(R.string.rr_movie_out, "%1\$s is out", r.title)
                else -> r.label?.let { tr(R.string.rr_episode_out, "%1\$s: %2\$s is out", r.title, it) } ?: tr(R.string.rr_new_episode, "%1\$s has a new episode", r.title)
            }
            runCatching {
                val ok = dev.asfakul.yumeiro.notify.AppNotifier.post(c, dev.asfakul.yumeiro.notify.Inbox.Item(
                    id = "rel-$fk", kind = dev.asfakul.yumeiro.notify.Inbox.Kind.EPISODE, title = title,
                    body = tr(R.string.rr_body, "Your reminder from Upcoming. Tap to open Yumeiro."), at = now.toEpochMilli(),
                ), notificationId = 0x6800 + (r.key.hashCode() and 0x7ff))
                if (ok) sent += 1
                Unit
            }.onFailure { Log.w(TAG, "notify", it) }
            // A movie's reminder ends with its release notice; a series waits for its next episode.
            if (r.kind == Upcoming.Kind.MOVIES) null else r.copy(lastFired = fk)
        }
        save(c, list)
        schedule(c, now, zone, fromWorker = true)
        sent
    }

    /** The next wake, between 15 min and 12 h away (12 h also picks up newly listed episodes); none when empty. */
    fun wakeDelayMs(list: List<Reminder>, now: Instant, zone: ZoneId): Long? {
        if (list.isEmpty()) return null
        val at = nextWake(list, now, zone) ?: return MAX_WAKE_MS
        return (at.toEpochMilli() - now.toEpochMilli()).coerceIn(MIN_WAKE_MS, MAX_WAKE_MS)
    }

    /** [fromWorker]: the run itself schedules the next one after it (REPLACE would cancel the running run). */
    fun schedule(c: Context, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault(), fromWorker: Boolean = false) {
        runCatching {
            load(c)
            val wm = WorkManager.getInstance(c.applicationContext)
            val delay = wakeDelayMs(_all.value, now, zone)
            if (delay == null) { wm.cancelUniqueWork(WORK); return }
            val req = OneTimeWorkRequestBuilder<ReleaseReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.NOT_REQUIRED).build()).build()
            wm.enqueueUniqueWork(WORK, if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, req)
        }.onFailure { Log.w(TAG, "schedule", it) }
    }
}

class ReleaseReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { ReleaseReminders.run(applicationContext) }.onFailure { ReleaseReminders.schedule(applicationContext, fromWorker = true) }
        return Result.success()
    }
}
