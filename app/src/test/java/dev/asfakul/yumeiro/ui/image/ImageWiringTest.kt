/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-20: image loading is in `:core-android-image` (its own rules: ImageHttpTest and YtThumbsTest there).
 * This keeps the app's side: the loader sets the version hook right before it asks for the picture client, and no
 * copy of the package is left in `:app`.
 */
class ImageWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test fun theLoaderSetsTheVersionBeforeItMakesTheClient() {
        val src = File(app, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        val hook = src.indexOf("dev.asfakul.yumeiro.ui.image.ImageHttp.versionName = BuildConfig.VERSION_NAME")
        val client = src.indexOf("dev.asfakul.yumeiro.ui.image.ImageHttp.client(this)")
        assertTrue("the hook is set", hook >= 0)
        assertTrue("in the client factory, right before the client", client > hook && src.substring(hook, client).count { it == '\n' } == 1)
    }

    @Test fun thePackageLeftTheApp() {
        assertFalse(File(app, "dev/asfakul/yumeiro/ui/image").exists())
    }
}
