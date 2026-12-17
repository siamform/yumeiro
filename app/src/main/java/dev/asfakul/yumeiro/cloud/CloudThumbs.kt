/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cloud

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import dev.asfakul.yumeiro.profiles.Profiles
import java.io.File

/** r53 item 27 (5, 8): a video's duration, size and a small picture for the YTG Cloud browser (kept on the phone). */
object CloudThumbs {
    data class Facts(val durationSec: Int = 0, val width: Int = 0, val height: Int = 0)

    fun file(context: Context, id: String): File = File(Profiles.file(context, "ytg_cloud_thumbs").apply { mkdirs() }, id.filter { it.isLetterOrDigit() || it == '@' } + ".jpg")

    /** Reads [video]'s facts and saves its picture; empty facts for anything that isn't a readable video. */
    fun facts(context: Context, video: File, id: String): Facts = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(video.absolutePath)
            val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (w > 0) r.getFrameAtTime(minOf(ms * 1000 / 10, 60_000_000L))?.let { save(it, file(context, id)) }
            Facts((ms / 1000).toInt(), w, h)
        } finally {
            r.release()
        }
    }.getOrDefault(Facts())

    private fun save(bmp: Bitmap, out: File) {
        val scale = 320f / maxOf(bmp.width, 1)
        val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, 320, (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
        out.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        if (small !== bmp) small.recycle()
        bmp.recycle()
    }
}
