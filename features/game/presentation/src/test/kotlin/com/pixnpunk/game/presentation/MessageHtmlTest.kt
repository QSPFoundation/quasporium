package com.pixnpunk.game.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageHtmlTest {
    @Test
    fun `images, tables and videos need a web view`() {
        val messages = listOf(
            "text <img src='a.png'>",
            "<IMG\nSRC=a.png>",
            "<table border=0><tr><th>text</th></tr></table>",
            "<video src='a.mp4'></video>"
        )
        for (message in messages) assertTrue(message, message.needsWebView())
    }

    @Test
    fun `text with simple markup does not`() {
        val messages = listOf("img", "<center>???</center>\n<b>text</b>", "a < b, table > c", "<image>", "")
        for (message in messages) assertFalse(message, message.needsWebView())
    }
}
