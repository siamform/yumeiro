/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.data.model.VideoItem
import dev.asfakul.yumeiro.ui.image.VideoThumb
import dev.asfakul.yumeiro.ui.screens.video.upNextArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** r48 item 9: the Up next card carries the next episode's artwork. */
class UpNextArtworkTest {
    private fun v(uri: String, thumb: String?) = VideoItem(id = "x", title = "Ep 2", durationMs = 0, uri = uri, thumbnailUri = thumb)

    @Test fun onlineEpisodeUsesItsStillOrPoster() = assertEquals("https://img/e2.jpg", upNextArtwork(v("", "https://img/e2.jpg")))
    @Test fun localFileUsesItsFrame() = assertEquals(VideoThumb("content://media/1"), upNextArtwork(v("content://media/1", null)))
    @Test fun nothingKnownShowsNoArtwork() = assertNull(upNextArtwork(v("https://stream/x.m3u8", null)))
}
