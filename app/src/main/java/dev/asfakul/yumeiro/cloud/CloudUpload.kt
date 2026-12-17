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
import dev.asfakul.yumeiro.profiles.Profiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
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

    private val json = Json { ignoreUnknownKeys = true }

    /** Uploads the saved [file]; returns the index entry. The file itself is not deleted here. */
    suspend fun uploadFile(context: Context, file: File, meta: Meta, onProgress: (Long, Long) -> Unit): CloudEntry {
        if (file.length() <= 0) throw IOException("The file is empty")
        val single = !meta.encrypt && file.length() <= CloudSplit.MAX_OBJECT
        val maker = PartMaker { _, range, out -> if (single) file else slice(file, range, out) }
        return pipeline(context, meta, file.length(), CloudSplit.MAX_OBJECT, maker, onProgress, probe = file)
    }

    /** Streams a direct [url] (known length, byte ranges) into YTG Cloud without saving the whole file. */
    suspend fun uploadUrl(context: Context, http: OkHttpClient, url: String, headers: Map<String, String>, total: Long, meta: Meta, onProgress: (Long, Long) -> Unit): CloudEntry {
        val conns = CloudSettings.state.value.chunks
        val maker = PartMaker { _, range, out -> fetch(http, url, headers, range, out, conns); out }
        return pipeline(context, meta, total, STREAM_PART, maker, onProgress, probe = null)
    }

    /** Makes the plain bytes of one part as a file ([out] or, for a whole saved file, the file itself). */
    fun interface PartMaker { suspend fun make(index: Int, range: LongRange, out: File): File }

    private suspend fun pipeline(context: Context, meta: Meta, total: Long, partSize: Long, maker: PartMaker, onProgress: (Long, Long) -> Unit, probe: File?): CloudEntry {
        val client = client(context)
        CloudSettings.init(context); CloudIndex.init(context)
        val td = CloudTd(client)
        val pass = if (meta.encrypt) CloudSettings.jobPassphrase(meta.id) ?: CloudSettings.savedPassphrase() ?: throw NeedsPassphrase() else null
        // A retry of the same file goes on; a different file under the same id (a new link) starts clean.
        val account = dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)
        loadJob(context, meta.id)?.let { if (it.account != account && it.parts.isNotEmpty()) throw OtherAccount() }
        var job = loadJob(context, meta.id)?.takeIf { it.total == total && it.account == account }
            ?: run { discard(context, meta.id, keepPass = true); newJob(td, meta, total, partSize, account) }
        val header = if (meta.encrypt) CloudCrypt.readHeader(android.util.Base64.decode(job.header, android.util.Base64.NO_WRAP)) else null
        val key = if (header != null && pass != null) CloudCrypt.key(pass, header) else null
        val plan = CloudSplit.plan(total.coerceAtLeast(1), job.partSize)
        val tmp = File(context.cacheDir, "ytg_cloud_up/${meta.id}").apply { mkdirs() }
        try {
            coroutineScope {
                var next = plan.indices.firstOrNull { it >= job.parts.size }?.let { i -> async(Dispatchers.IO) { prepare(maker, i, plan, tmp, header, key, total) } }
                for (i in job.parts.size until plan.size) {
                    val part = next!!.await()
                    // One part ahead: the next is made while this one uploads.
                    next = if (i + 1 < plan.size) async(Dispatchers.IO) { prepare(maker, i + 1, plan, tmp, header, key, total) } else null
                    val done = job.parts.sumOf { it.size }
                    val caption = meta.name + "\n" + CloudSplit.caption(job.setId, i, plan.size, total)
                    val sent = CloudTd.withCooldown { td.sendFile(job.chatId, part.absolutePath, caption, CloudSplit.caption(job.setId, i, plan.size, total)) { up -> onProgress(done + up, total) } }
                    val size = part.length()
                    if (part.parentFile == tmp) part.delete()
                    job = job.copy(parts = job.parts + CloudPart(sent.messageId, sent.remoteFileId, size))
                    saveJob(context, job)
                }
            }
        } finally {
            tmp.deleteRecursively()
        }
        val facts = probe?.let { CloudThumbs.facts(context, it, meta.id) } ?: CloudThumbs.Facts()
        val entry = CloudEntry(
            id = meta.id, name = meta.name, folder = meta.folder, chatId = job.chatId, parts = job.parts, size = total,
            encrypted = meta.encrypt, mime = meta.mime, durationSec = facts.durationSec, width = facts.width, height = facts.height,
            titleKey = meta.titleKey, source = meta.source, addedAt = System.currentTimeMillis(), setId = job.setId, account = job.account,
        )
        CloudIndex.add(entry)
        jobFile(context, meta.id).delete()
        CloudSettings.dropJobPassphrase(meta.id)
        return entry
    }

    private suspend fun newJob(td: CloudTd, meta: Meta, total: Long, partSize: Long, account: String): Job {
        val dest = CloudSettings.destinationFor(CloudSettings.state.value, account)
        val chat = if (dest == CloudSettings.SAVED) td.savedMessages() else dest
        val header = if (meta.encrypt) android.util.Base64.encodeToString(CloudCrypt.newHeader().bytes(), android.util.Base64.NO_WRAP) else ""
        return Job(meta.id, UUID.randomUUID().toString().replace("-", "").take(16), chat, total, partSize, header = header, account = account)
    }

    /** Part [i]: its plain bytes, sealed when there is a key. */
    private suspend fun prepare(maker: PartMaker, i: Int, plan: List<LongRange>, tmp: File, header: CloudCrypt.Header?, key: ByteArray?, total: Long): File {
        val plain = maker.make(i, plan[i], File(tmp, "p$i"))
        if (header == null || key == null) return plain
        val sealed = File(tmp, "e$i")
        CloudStream.sealPart(plain, sealed, plan[i].first, i == 0, header, key, total)
        if (plain.parentFile == tmp) plain.delete()
        return sealed
    }

    internal suspend fun client(context: Context): TdClient {
        val s = TgAccounts.session(context) ?: throw NotSignedIn()
        val ready = withTimeoutOrNull(20_000) { s.state.first { it == TgAuthState.Ready || it == TgAuthState.WaitPhone } }
        if (ready != TgAuthState.Ready) throw NotSignedIn()
        return s.client
    }

    private fun slice(file: File, range: LongRange, out: File): File {
        RandomAccessFile(file, "r").use { src ->
            out.outputStream().buffered(1 shl 16).use { dst ->
                src.seek(range.first)
                val buf = ByteArray(1 shl 16)
                var left = range.last - range.first + 1
                while (left > 0) {
                    val n = src.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) throw IOException("File ended early")
                    dst.write(buf, 0, n); left -= n
                }
            }
        }
        return out
    }

    /** Fetches [range] of [url] into [out] over [conns] parallel ranged requests. */
    private suspend fun fetch(http: OkHttpClient, url: String, headers: Map<String, String>, range: LongRange, out: File, conns: Int) = withContext(Dispatchers.IO) {
        val len = range.last - range.first + 1
        RandomAccessFile(out, "rw").use { it.setLength(len) }
        val step = (len + conns - 1) / conns
        (0 until conns).mapNotNull { c -> (c * step).takeIf { it < len }?.let { a -> a until minOf(len, a + step) } }.map { sub ->
            async { fetchRange(http, url, headers, range.first + sub.first, range.first + sub.last, out, sub.first) }
        }.awaitAll()
    }

    private fun fetchRange(http: OkHttpClient, url: String, headers: Map<String, String>, from: Long, to: Long, out: File, at: Long) {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$from-$to").build()
        http.newCall(req).execute().use { r ->
            if (r.code != 206) throw IOException("Server answered HTTP ${r.code}")
            val body = r.body ?: throw IOException("Empty answer")
            RandomAccessFile(out, "rw").use { raf ->
                raf.seek(at)
                val buf = ByteArray(1 shl 16)
                var left = to - from + 1
                body.byteStream().use { input ->
                    while (left > 0) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) throw IOException("Connection closed early")
                        raf.write(buf, 0, n); left -= n
                    }
                }
            }
        }
    }

    /** The total size when [url] serves byte ranges (206 with a Content-Range); null when it doesn't. */
    fun rangeTotal(http: OkHttpClient, url: String, headers: Map<String, String>): Long? = runCatching {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=0-0").build()
        http.newCall(req).execute().use { r -> if (r.code == 206) r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() else null }
    }.getOrNull()

    private fun jobFile(context: Context, id: String) = File(Profiles.file(context, "ytg_cloud_jobs").apply { mkdirs() }, id.filter { it.isLetterOrDigit() || it == '@' } + ".json")
    private fun loadJob(context: Context, id: String): Job? = runCatching { json.decodeFromString(Job.serializer(), jobFile(context, id).readText()) }.getOrNull()
    private fun saveJob(context: Context, job: Job) { jobFile(context, job.id).writeText(json.encodeToString(Job.serializer(), job)) }

    /**
     * A cancelled upload: the parts already in Telegram are deleted (no orphans) and the record and temp parts go.
     */
    suspend fun discard(context: Context, id: String, keepPass: Boolean = false) {
        val job = loadJob(context, id)
        if (!keepPass) CloudSettings.dropJobPassphrase(id)
        File(context.cacheDir, "ytg_cloud_up/$id").deleteRecursively()
        jobFile(context, id).delete()
        if (job == null || job.parts.isEmpty()) return
        // Parts in another account can't be reached from this one's client (they stay; nothing is deleted by mistake).
        if (job.account != dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)) return
        runCatching { CloudTd(client(context)).delete(job.chatId, job.parts.map { it.messageId }) }
    }
}
