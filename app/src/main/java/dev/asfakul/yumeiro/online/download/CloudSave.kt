/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

import android.content.Context
import dev.asfakul.yumeiro.cloud.CloudNaming
import dev.asfakul.yumeiro.cloud.CloudSettings
import dev.asfakul.yumeiro.cloud.CloudTarget
import dev.asfakul.yumeiro.cloud.CloudUpload
import okhttp3.OkHttpClient
import java.io.File
import java.time.LocalDate

/**
 * r53 item 27 (6, 9): the download queue's side of YTG Cloud. A download that carries a [CloudTarget] is uploaded
 * when it is done (or streamed up straight from a direct link), then leaves the phone and the Downloads list; it is
 * in YTG Cloud's index from then on.
 */
internal object CloudSave {
    /** A single direct file: streamed up without saving it first. */
    fun streamable(item: OnlineDownloads.Item): Boolean =
        (item.kind == OnlineDownloads.Kind.LINK || item.kind == OnlineDownloads.Kind.EPISODE) && item.url.isNotBlank() &&
            !item.isHls && !item.isDash && item.audioUrl == null && item.moreAudio.isEmpty()

    fun total(client: OkHttpClient, item: OnlineDownloads.Item): Long? =
        dev.asfakul.yumeiro.cloud.CloudFetch.rangeTotal(client, item.url, item.headers)?.takeIf { it > 0 }

    suspend fun fromLink(context: Context, client: OkHttpClient, item: OnlineDownloads.Item, total: Long, onProgress: (Long, Long) -> Unit) {
        OnlineDownloads.resolved(item.id) { it.copy(stage = STAGE) }
        CloudUpload.uploadUrl(context, client, CloudUpload.Link(item.url, item.headers, total), meta(context, item, extOf(item.fileName.ifBlank { item.url.substringBefore('?') })), onProgress)
        OnlineDownloads.cloudDone(item.id)
    }

    suspend fun fromFile(context: Context, item: OnlineDownloads.Item, file: File, onProgress: (Long, Long) -> Unit) {
        OnlineDownloads.resolved(item.id) { it.copy(stage = STAGE) }
        CloudUpload.uploadFile(context, file, meta(context, item, file.extension), onProgress)
        OnlineDownloads.removeFiles(file)
        OnlineDownloads.cloudDone(item.id)
    }

    const val STAGE = "cloud"
    private val SE = Regex("""S(\d{1,3})\s*E(\d{1,4})""", RegexOption.IGNORE_CASE)
    private val NUM = Regex("""\d+""")

    private fun extOf(name: String) = name.substringAfterLast('/').substringAfterLast('.', "").takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) } ?: "mp4"

    internal fun meta(context: Context, item: OnlineDownloads.Item, ext: String): CloudUpload.Meta {
        CloudSettings.init(context)
        val t = CloudTarget.decode(item.cloud) ?: CloudTarget()
        val fields = CloudNaming.Fields(
            title = item.title, quality = item.quality.orEmpty(), source = item.api, ext = ext, date = LocalDate.now(),
            season = item.episodeLabel?.let { SE.find(it)?.groupValues?.get(1)?.toIntOrNull() },
            episode = item.episodeLabel?.let { SE.find(it)?.groupValues?.get(2)?.toIntOrNull() ?: NUM.find(it)?.value?.toIntOrNull() },
        )
        val name = if (t.name.isNotBlank()) CloudNaming.sanitize(t.name.substringBeforeLast('.').takeIf { t.name.contains('.') } ?: t.name, ext)
            else CloudNaming.render(CloudSettings.state.value.template, fields)
        val mime = when (ext.lowercase()) { "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "m4a" -> "audio/mp4"; "mp3" -> "audio/mpeg"; "ts" -> "video/mp2t"; else -> if (item.kind == OnlineDownloads.Kind.YT_AUDIO) "audio/mp4" else "video/mp4" }
        return CloudUpload.Meta(item.id, name, t.folder, item.api + "|" + item.titleUrl, mime, item.api, t.encrypt)
    }
}
