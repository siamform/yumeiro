/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.imageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import dev.asfakul.yumeiro.diagnostics.DiagLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Restructure P2-11a: the widget's poster, moved out of [ContinueWidget]. */
internal object WidgetPoster {
    /** Poster size in pixels (width, height) and the longest a poster may take. */
    const val WIDTH = 192
    const val HEIGHT = 288
    private const val TIMEOUT_MS = 8_000L

    /**
     * BUG-004: the app's own image loader (MTApplication.newImageLoader: its HTTP client, caches and SVG decoder),
     * not a new loader with its own caches and thread pools on every render. SVG posters now show (intended).
     */
    fun loader(context: Context): ImageLoader = context.imageLoader

    /** The request: widget size, software bitmap (RemoteViews needs one), the source's headers. */
    fun request(context: Context, url: String, headers: Map<String, String>): ImageRequest =
        ImageRequest.Builder(context).data(url).size(WIDTH, HEIGHT).allowHardware(false)
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()

    /** The poster as a bitmap, or null (the widget shows the logo). As before, nothing escapes. */
    suspend fun load(context: Context, url: String, headers: Map<String, String>): Bitmap? = withTimeoutOrNull(TIMEOUT_MS) {
        runCatching {
            when (val result = loader(context).execute(request(context, url, headers))) {
                is SuccessResult -> (result.drawable as? BitmapDrawable)?.bitmap
                is ErrorResult -> { failed(result.throwable); null }
            }
        }.onFailure { if (it !is CancellationException) failed(it) }.getOrNull() // the time-out's cancellation is not logged
    }

    /** A poster that fails is a network note (throttled, no URL), not a feature error. */
    private fun failed(e: Throwable) {
        DiagLog.log(DiagLog.Cat.NETWORK, "widget: poster", e.javaClass.simpleName, key = "widget: poster|" + e.javaClass.name)
    }
}
