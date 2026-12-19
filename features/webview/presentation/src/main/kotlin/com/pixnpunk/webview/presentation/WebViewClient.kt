package com.pixnpunk.webview.presentation

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import com.pixnpunk.common.Base64Util.decodeBase64

internal const val GAME_FILES_PATH = "/game_files/"

@SuppressLint("MissingOnRenderProcessGone")
internal class WebViewClient(
    private val assetLoader: Lazy<WebViewAssetLoader>,
    private val loadGameFile: (path: String, range: String?) -> WebResourceResponse?,
    private val onExecValue: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onOpenImage: (String) -> Unit,
    private val onRenderProcessGone: () -> Unit
) : WebViewClient() {

    private fun Uri.gameFilePath(): String? =
        path?.takeIf {
            scheme == "https" && authority == WebViewAssetLoader.DEFAULT_DOMAIN && it.startsWith(GAME_FILES_PATH)
        }?.removePrefix(GAME_FILES_PATH)

    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail
    ): Boolean {
        onRenderProcessGone()
        return true
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest
    ): Boolean {
        val uriScheme = request.url.scheme ?: return false
        val uriDecode = Uri.decode(request.url.toString())

        when (uriScheme) {
            "exec" ->
                uriDecode.substring(5)
                    .let {
                        onExecValue(
                            runCatching {
                                it.decodeBase64()
                            }.getOrDefault(it)
                        )
                    }

            "https", "http" ->
                if (request.hasGesture()) onOpenLink(request.url.toString())

            "qspimg" ->
                if (request.hasGesture()) {
                    runCatching { request.url.schemeSpecificPart.decodeBase64() }
                        .getOrNull()
                        ?.let(::gameImagePath)
                        ?.let(onOpenImage)
                }
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ) = runCatching {
        val url = request.url ?: throw NullPointerException()
        val gameFilePath = url.gameFilePath()
        if (gameFilePath != null) {
            val range = request.requestHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }
            loadGameFile(gameFilePath, range?.value)
        } else {
            assetLoader.value.shouldInterceptRequest(url)
        }
    }.getOrElse { super.shouldInterceptRequest(view, request) }
}
