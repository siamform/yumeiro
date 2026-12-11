package dev.asfakul.yumeiro.player

import androidx.media3.ui.AspectRatioFrameLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** r48 item 42: the Fill screen choice (ZOOM = cover, shape kept, edges cropped) is named and remembered. */
class R48FillScreenTest {
    @Test fun savedModesComeBackAndJunkFallsBackToFit() {
        listOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL, AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH, AspectRatioFrameLayout.RESIZE_MODE_FIT)
            .forEach { assertEquals(it, PlayerSettings.resizeModeFrom(it)) }
        listOf(-1, 42, AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT).forEach { assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, PlayerSettings.resizeModeFrom(it)) }
    }

    @Test fun dialogNamesZoomFillScreen() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "src/main").isDirectory || File(it, "app/src/main").isDirectory }
        val base = if (File(root, "src/main").isDirectory) root else File(root, "app")
        val src = File(base, "src/main/java/dev/asfakul/yumeiro/ui/screens/video/VideoPlayerDialogs.kt").readText()
        assert(src.contains("RESIZE_MODE_ZOOM, tr(R.string.fill_screen, \"Fill screen\")")) { "ZOOM row must be labelled Fill screen" }
        val strings = File(base, "src/main/res/values/strings.xml").readText()
        assert(strings.contains("name=\"fill_screen\">Fill screen<")) { "fill_screen string missing" }
    }
}
