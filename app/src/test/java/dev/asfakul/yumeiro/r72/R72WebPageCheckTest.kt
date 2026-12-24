/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r72

import dev.asfakul.yumeiro.online.download.WebPageCheck
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** r72 item 42: a web page saved in place of a video is recognised; real media files are not. */
class R72WebPageCheckTest {
    private fun file(bytes: ByteArray) = File.createTempFile("r72wp", ".part").apply { writeBytes(bytes); deleteOnExit() }

    @Test fun pagesAreRefused() {
        listOf(
            "<!DOCTYPE html><html><head><title>MP4Upload</title>",
            "\uFEFF\n  <html lang=\"en\">",
            "\r\n<HEAD><meta charset=utf-8>",
        ).forEach { assertTrue(it, WebPageCheck.isWebPage(file(it.toByteArray()))) }
    }

    @Test fun mediaIsKept() {
        val res = File("src/test/resources/r72dl")
        res.listFiles()!!.filter { it.isFile }.forEach { assertFalse(it.name, WebPageCheck.isWebPage(it)) }
        assertFalse(WebPageCheck.isWebPage(file(byteArrayOf(0, 0, 0, 0x20) + "ftypisom".toByteArray())))
        assertFalse(WebPageCheck.isWebPage(file("#EXTM3U\n".toByteArray())))
        assertFalse(WebPageCheck.isWebPage(file(ByteArray(0))))
    }
}
