package com.pixnpunk.webview.data.repository

import com.pixnpunk.common.Base64Util.decodeBase64
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameHtmlTest {

    private fun body(html: String) =
        Jsoup.parseBodyFragment(html).apply { outputSettings().prettyPrint(false) }

    @Test
    fun `plain text keeps markup, spaces and line breaks as text`() {
        val raw = "a < b && c > d\n<b>bold</b>  'quoted' \"too\"\n\tend"
        val document = body(raw.plainTextBody())

        assertEquals(raw, document.body().wholeText())
        assertTrue(document.body().select("b").isEmpty())
    }

    @Test
    fun `plain text cannot add a script or an event handler`() {
        assertTrue(
            body(
                "<script>alert(1)</script><img src=x onerror=alert(2)>".plainTextBody()
            ).select("script, img").isEmpty()
        )
    }

    @Test
    fun `page scripts are forbidden before anything else in the head`() {
        val document = Jsoup.parse("<html><head><script>1</script></head><body></body></html>")

        document.forbidPageScripts()

        val first = document.head().child(0)
        assertEquals("meta", first.tagName())
        assertEquals("Content-Security-Policy", first.attr("http-equiv"))
        assertEquals("script-src 'none'", first.attr("content"))
    }

    @Test
    fun `an image outside a link opens in full screen`() {
        val document = body("""<p><img src="images/pic one.png" style="x"></p>""")

        document.body().linkImagesToFullscreen()

        val link = document.selectFirst("a.$IMAGE_LINK_CLASS")!!
        val href = link.attr("href")
        assertTrue(href, href.startsWith("$IMAGE_LINK_SCHEME:"))
        assertEquals("images/pic one.png", href.substringAfter(':').decodeBase64())
        assertEquals("images/pic one.png", link.selectFirst("img")!!.attr("src"))
    }

    @Test
    fun `images in game links, with handlers or without a source are left alone`() {
        val html = """
            <a href="exec:Z3QgJ2EnCg=="><span><img src="in-link.png"></span></a>
            <img src="handled.png" onclick="go()">
            <img alt="no source">
        """.trimIndent()
        val document = body(html)

        document.body().linkImagesToFullscreen()

        assertNull(document.selectFirst("a.$IMAGE_LINK_CLASS"))
        assertEquals(3, document.select("img").size)
    }

    private fun messageStyles(html: String, isAutoWidth: Boolean = true): List<String> =
        body(html).body().run {
            fitImagesToMessage(isAutoWidth)
            select("img").map { it.attr("style") }
        }

    @Test
    fun `images of a table row share the width of the message`() {
        val styles = messageStyles(
            """<table><tr><th><img src="l.png" style="max-width: 100%;"></th><th>text</th>""" +
                """<th><img src="r.png"></th></tr></table>"""
        )

        assertEquals(
            listOf(
                "max-width: 100%; content-visibility: visible; max-width: calc((100vw - 1em) / 2);",
                "content-visibility: visible; max-width: calc((100vw - 1em) / 2);"
            ),
            styles
        )
    }

    @Test
    fun `images of nested rows share the width of the outer row`() {
        val row = """<table><tr><td><img src="a.png"></td><td><img src="b.png"></td></tr></table>"""

        val styles = messageStyles("<table><tr><td>$row</td><td>$row</td></tr></table>")

        assertEquals(List(4) { "content-visibility: visible; max-width: calc((100vw - 1em) / 4);" }, styles)
    }

    @Test
    fun `message images outside tables or with a chosen width keep it`() {
        val style = "max-width: 100%;"
        val expected = listOf("$style content-visibility: visible;")

        assertEquals(expected, messageStyles("""<img src="a.png" style="$style">"""))
        assertEquals(
            expected,
            messageStyles("""<table><tr><td><img src="a.png" style="$style"></td></tr></table>""", isAutoWidth = false)
        )
    }

    @Test
    fun `background path becomes a css url`() {
        val images = mapOf(
            "" to "none",
            " " to "none",
            "back.jpg" to "url('back.jpg')",
            "content/фон 1 (2).png" to "url('content/фон 1 (2).png')",
            "content\\back.jpg" to "url('content/back.jpg')",
            "it's.png" to "url('it%27s.png')",
            "a\r\nb.png" to "url('a%0D%0Ab.png')"
        )

        for ((path, expected) in images) {
            assertEquals(expected, path.toCssImage())
        }
    }

    @Test
    fun `background path cannot leave the style of the page`() {
        val path = "x'); } </style><script>alert(1)</script>"
        val document = Jsoup.parse("<html><head><style>${path.toCssImage()}</style></head><body></body></html>")

        assertTrue(document.select("script").isEmpty())
        assertEquals("url('x%27); } %3C/style>%3Cscript>alert(1)%3C/script>')", document.selectFirst("style")?.data())
    }
}
