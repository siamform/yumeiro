/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cloud

import android.content.Context
import dev.asfakul.yumeiro.online.telegram.td.TdClient
import dev.asfakul.yumeiro.online.telegram.td.TgAccounts
import dev.asfakul.yumeiro.online.telegram.td.TgAuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * r53 item 27 (2, 3, 9, 11): puts one finished-or-streamed download into YTG Cloud, part by part.
 *
 * A part is made in the app's private cache (a slice of a saved file, or fetched straight from a direct link with
 * [CloudSettings.State.chunks] connections), sealed with TDENC2 when asked, uploaded through TDLib, then deleted at
 * once; the next part is made while one uploads (never more than one ahead, so the phone holds at most two parts).
 * Done parts are written to a job record, so a retry (network back, app restarted, signed in again) goes on from
 * the next part. Telegram's "wait N seconds" is waited out. Nothing partial stays on the phone.
 */
object CloudUpload {
    /** Parts made from a link: small, so the phone never holds much (D53-14). */
    const val STREAM_PART = 256L * 1024 * 1024
    /** r54: the part size of a streamed upload; device tests make it 1 MiB so a few-MB file has several parts. */
    @Volatile internal var streamPart = STREAM_PART

    class NotSignedIn : IOException("Sign in to Telegram in Settings → YTG Cloud, then tap retry")
    class NeedsPassphrase : IOException("This encrypted upload has no passphrase: delete it and save it to YTG Cloud again")

    /** What the uploaded file is. */
    data class Meta(
        val id: String,
        val name: String,
        val folder: String,
        val titleKey: String,
        val mime: String,
        val source: String,
        val encrypt: Boolean,
    )

    @Serializable
    data class Job(
        val id: String,
        val setId: String,
        val chatId: Long,
        val total: Long,
        val partSize: Long,
        val parts: List<CloudPart> = emptyList(),
        val header: String = "",
        /** The Telegram account slot the parts go to. */
        val account: String = "",
    )

    /** A half-done upload belongs to another of the person's accounts; it goes on once that one is the default. */
    class OtherAccount : IOException("This upload belongs to another Telegram account: make it the default in YTG Cloud settings, then tap retry")

    /** A direct link that serves byte ranges, and its size. */
    data class Link(val url: String, val headers: Map<String, String>, val total: Long)

    /** Where the parts' plain bytes come from: [total] bytes cut into [partSize] parts by [maker]. */
    private class Source(val total: Long, val partSize: Long, val maker: PartMaker, val probe: File?)

    /** Uploads the saved [file]; returns the index entry. The file itself is not deleted here. */
    suspend fun uploadFile(context: Context, file: File, meta: Meta, onProgress: (Long, Long) -> Unit): CloudEntry {
        if (file.length() <= 0) throw IOException("The file is empty")
        val single = !meta.encrypt && file.length() <= CloudSplit.MAX_OBJECT
        val maker = PartMaker { _, range, out -> if (single) file else CloudFetch.slice(file, range, out) }
        return pipeline(context, meta, Source(file.length(), CloudSplit.MAX_OBJECT, maker, probe = file), onProgress)
    }

    /** Streams a direct [link] (known length, byte ranges) into YTG Cloud without saving the whole file. */
    suspend fun uploadUrl(context: Context, http: OkHttpClient, link: Link, meta: Meta, onProgress: (Long, Long) -> Unit): CloudEntry {
        val conns = CloudSettings.state.value.chunks
        val maker = PartMaker { _, range, out -> CloudFetch.fetch(http, link, range, out, conns); out }
        return pipeline(context, meta, Source(link.total, streamPart, maker, probe = null), onProgress)
    }

    /** Makes the plain bytes of one part as a file ([out] or, for a whole saved file, the file itself). */
    fun interface PartMaker { suspend fun make(index: Int, range: LongRange, out: File): File }

    private suspend fun pipeline(context: Context, meta: Meta, src: Source, onProgress: (Long, Long) -> Unit): CloudEntry {
        val td = CloudTd(client(context))
        CloudSettings.init(context); CloudIndex.init(context)
        // Asked before anything changes, so a missing passphrase never drops a half-done upload.
        val pass = if (meta.encrypt) CloudJobs.passphrase(meta.id) ?: CloudSettings.savedPassphrase() ?: throw NeedsPassphrase() else null
        var job = openJob(context, td, meta, src)
        val seal = pass?.let { CloudJobs.seal(job, it) }
        val plan = CloudSplit.plan(src.total.coerceAtLeast(1), job.partSize)
        val tmp = File(context.cacheDir, "ytg_cloud_up/${meta.id}").apply { mkdirs() }
        try {
            coroutineScope {
                var next = plan.indices.firstOrNull { it >= job.parts.size }?.let { i -> async(Dispatchers.IO) { prepare(src.maker, plan, i, tmp, seal) } }
                for (i in job.parts.size until plan.size) {
                    val part = next!!.await()
                    // One part ahead: the next is made while this one uploads.
                    next = if (i + 1 < plan.size) async(Dispatchers.IO) { prepare(src.maker, plan, i + 1, tmp, seal) } else null
                    job = sendPart(td, job, part, PartAt(i, plan.size, src.total, meta.name), onProgress)
                    if (part.parentFile == tmp) part.delete()
                    CloudJobs.save(context, job)
                }
            }
        } finally {
            tmp.deleteRecursively()
        }
        return finish(context, meta, job, src)
    }

    /** Part [index] of [count] in a [total]-byte file called [name]. */
    private class PartAt(val index: Int, val count: Int, val total: Long, val name: String)

    private suspend fun sendPart(td: CloudTd, job: Job, part: File, at: PartAt, onProgress: (Long, Long) -> Unit): Job {
        val done = job.parts.sumOf { it.size }
        val tag = CloudSplit.caption(job.setId, at.index, at.count, at.total)
        val sent = CloudTd.withCooldown { td.sendFile(job.chatId, part.absolutePath, at.name + "\n" + tag, tag) { up -> onProgress(done + up, at.total) } }
        return job.copy(parts = job.parts + CloudPart(sent.messageId, sent.remoteFileId, part.length()))
    }

    /** The job to go on with: a retry of the same file goes on; a different file under the same id starts clean. */
    private suspend fun openJob(context: Context, td: CloudTd, meta: Meta, src: Source): Job {
        val account = dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)
        val old = CloudJobs.load(context, meta.id)
        if (old != null && old.account != account && old.parts.isNotEmpty()) throw OtherAccount()
        return old?.takeIf { it.total == src.total && it.account == account }
            ?: run { discard(context, meta.id, keepPass = true); newJob(td, meta, src, account) }
    }

    private fun finish(context: Context, meta: Meta, job: Job, src: Source): CloudEntry {
        val facts = src.probe?.let { CloudThumbs.facts(context, it, meta.id) } ?: CloudThumbs.Facts()
        val entry = CloudEntry(
            id = meta.id, name = meta.name, folder = meta.folder, chatId = job.chatId, parts = job.parts, size = src.total,
            encrypted = meta.encrypt, mime = meta.mime, durationSec = facts.durationSec, width = facts.width, height = facts.height,
            titleKey = meta.titleKey, source = meta.source, addedAt = System.currentTimeMillis(), setId = job.setId, account = job.account,
        )
        CloudIndex.add(entry)
        CloudJobs.file(context, meta.id).delete()
        CloudJobs.dropPassphrase(meta.id)
        return entry
    }

    private suspend fun newJob(td: CloudTd, meta: Meta, src: Source, account: String): Job {
        val dest = CloudSettings.destinationFor(CloudSettings.state.value, account)
        val chat = if (dest == CloudSettings.SAVED) td.savedMessages() else dest
        val header = if (meta.encrypt) android.util.Base64.encodeToString(CloudCrypt.newHeader().bytes(), android.util.Base64.NO_WRAP) else ""
        return Job(meta.id, UUID.randomUUID().toString().replace("-", "").take(16), chat, src.total, src.partSize, header = header, account = account)
    }

    /** Part [i]: its plain bytes, sealed when there is a [seal]. */
    private suspend fun prepare(maker: PartMaker, plan: List<LongRange>, i: Int, tmp: File, seal: CloudStream.Seal?): File {
        val plain = maker.make(i, plan[i], File(tmp, "p$i"))
        if (seal == null) return plain
        val sealed = File(tmp, "e$i")
        CloudStream.sealPart(plain, sealed, plan[i].first, seal)
        if (plain.parentFile == tmp) plain.delete()
        return sealed
    }

    internal suspend fun client(context: Context): TdClient {
        val s = TgAccounts.session(context) ?: throw NotSignedIn()
        val ready = withTimeoutOrNull(20_000) { s.state.first { it == TgAuthState.Ready || it == TgAuthState.WaitPhone } }
        if (ready != TgAuthState.Ready) throw NotSignedIn()
        return s.client
    }

    /**
     * A cancelled upload: the parts already in Telegram are deleted (no orphans) and the record and temp parts go.
     */
    suspend fun discard(context: Context, id: String, keepPass: Boolean = false) {
        val job = CloudJobs.load(context, id)
        if (!keepPass) CloudJobs.dropPassphrase(id)
        File(context.cacheDir, "ytg_cloud_up/$id").deleteRecursively()
        CloudJobs.file(context, id).delete()
        if (job == null || job.parts.isEmpty()) return
        // Parts in another account can't be reached from this one's client (they stay; nothing is deleted by mistake).
        if (job.account != dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)) return
        runCatching { CloudTd(client(context)).delete(job.chatId, job.parts.map { it.messageId }) }
    }
}
