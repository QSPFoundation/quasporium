package com.pixnpunk.webview.presentation

import android.content.Context
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewAssetLoader
import com.pixnpunk.common.Base64Util.encodeBase64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebViewClientTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val execValues = mutableListOf<String>()
    private val openedLinks = mutableListOf<String>()
    private val openedImages = mutableListOf<String>()
    private val gameFileRequests = mutableListOf<Pair<String, String?>>()
    private var renderProcessGoneCount = 0

    private val client = WebViewClient(
        assetLoader = lazy { WebViewAssetLoader.Builder().build() },
        loadGameFile = { path, range ->
            gameFileRequests += path to range
            null
        },
        onExecValue = { execValues += it },
        onOpenLink = { openedLinks += it },
        onOpenImage = { openedImages += it },
        onRenderProcessGone = { renderProcessGoneCount++ }
    )

    private fun request(
        url: String,
        hasGesture: Boolean = true,
        headers: Map<String, String> = emptyMap()
    ) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = hasGesture
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = headers
    }

    @Test
    fun linksWithoutAGestureAreNotOpened() = onMainThread { view ->
        for (url in listOf("https://example.org", "http://example.org")) {
            assertTrue(url, client.shouldOverrideUrlLoading(view, request(url, hasGesture = false)))
        }

        assertEquals(emptyList<String>(), openedLinks)
    }

    @Test
    fun tappedLinksAreReportedAsTheyAre() = onMainThread { view ->
        val urls = listOf(
            "https://example.org/a",
            "http://example.org/a%2Fb?q=%23c#d"
        )

        for (url in urls) {
            assertTrue(
                url,
                client.shouldOverrideUrlLoading(
                    view, request(url, hasGesture = true)
                )
            )
        }

        assertEquals(urls, openedLinks)
    }

    @Test
    fun execLinksRunTheirCode() = onMainThread { view ->
        val code = "gt 'start'"

        assertTrue(client.shouldOverrideUrlLoading(view, request("exec:${code.encodeBase64()}")))

        assertEquals(listOf(code), execValues)
    }

    @Test
    fun tappedImagesOpenInFullScreen() = onMainThread { view ->
        val src = "images/pic one.png"

        assertTrue(
            client.shouldOverrideUrlLoading(
                view, request("qspimg:${src.encodeBase64()}")
            )
        )
        assertTrue(
            client.shouldOverrideUrlLoading(
                view, request("qspimg:${src.encodeBase64()}", hasGesture = false)
            )
        )
        assertTrue(
            client.shouldOverrideUrlLoading(
                view, request("qspimg:${"https://example.org/a.png".encodeBase64()}")
            )
        )

        assertEquals(listOf(src), openedImages)
    }

    @Test
    fun otherSchemesAreNotLoaded() = onMainThread { view ->
        listOf(
            "file:///sdcard/a.txt",
            "intent://scan/#Intent;end",
            "javascript:alert(1)"
        ).forEach {
            assertTrue(
                it,
                client.shouldOverrideUrlLoading(
                    view, request(url = it, hasGesture = true)
                )
            )
        }

        assertEquals(emptyList<String>(), openedLinks)
        assertEquals(emptyList<String>(), execValues)
    }

    @Test
    fun gameFilesAreRequestedWithTheirRange() = onMainThread { view ->
        val base = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}$GAME_FILES_PATH"

        client.shouldInterceptRequest(view, request("${base}video/intro.mp4", headers = mapOf("range" to "bytes=0-")))
        client.shouldInterceptRequest(view, request("${base}pics/%D1%84%D0%BE%D0%BD.png"))
        client.shouldInterceptRequest(view, request("http://${WebViewAssetLoader.DEFAULT_DOMAIN}$GAME_FILES_PATH/a.png"))
        client.shouldInterceptRequest(view, request("https://example.org$GAME_FILES_PATH/a.png"))

        assertEquals(listOf("video/intro.mp4" to "bytes=0-", "pics/фон.png" to null), gameFileRequests)
    }

    @Test
    fun aCrashedRendererIsHandled() = onMainThread { view ->
        val detail = object : RenderProcessGoneDetail() {
            override fun didCrash() = true
            override fun rendererPriorityAtExit() = WebView.RENDERER_PRIORITY_IMPORTANT
        }

        assertTrue(client.onRenderProcessGone(view, detail))

        assertEquals(1, renderProcessGoneCount)
    }

    private fun onMainThread(block: (WebView) -> Unit) {
        var failure: Throwable? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val view = WebView(context)
            try {
                block(view)
            } catch (e: Throwable) {
                failure = e
            } finally {
                view.destroy()
            }
        }
        failure?.let { throw it }
    }
}
