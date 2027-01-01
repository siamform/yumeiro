package dev.asfakul.yumeiro.online.download

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.online.download.OnlineDownloads.Item
import dev.asfakul.yumeiro.online.download.OnlineDownloads.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-007: [OnlineDownloads.ensureLoaded] marked the list loaded before reading the file. A second thread that
 * arrived while the first was still reading returned at once and saw an empty list (a worker then failed its job
 * with "not found"). The second caller must see the full list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Bug007EnsureLoadedRaceTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After fun tearDown() { OnlineDownloads.unloadForTests() }

    private fun item(id: String) = Item(
        id, "T", "Api", "u", "Ep $id", null, emptyMap(), "", false, emptyMap(), "f$id.mp4", status = Status.QUEUED,
        kind = OnlineDownloads.Kind.EPISODE,
    )

    @Test fun aSecondCallerWhileLoadingSeesTheFullList() {
        val n = 20_000 // big enough that reading the file takes a while
        val items = org.json.JSONArray().apply { (1..n).forEach { put(OnlineDownloads.json(item("d$it"))) } }
        java.io.File(ctx.filesDir, "online_downloads.json").writeText(org.json.JSONObject().put("items", items).toString())
        val loadedField = OnlineDownloads::class.java.getDeclaredField("loaded").apply { isAccessible = true }
        repeat(3) { round ->
            OnlineDownloads.unloadForTests()
            val first = Thread { OnlineDownloads.ensureLoaded(ctx) }
            first.start()
            // Second caller: arrives as soon as the first one has marked the list loaded.
            while (!(loadedField.get(OnlineDownloads) as Boolean) && first.isAlive) Thread.onSpinWait()
            OnlineDownloads.ensureLoaded(ctx)
            val seen = OnlineDownloads.items.value.size
            first.join()
            assertEquals("round $round: second caller's view of the list", n, seen)
            assertEquals(n, OnlineDownloads.items.value.size)
        }
    }
}
