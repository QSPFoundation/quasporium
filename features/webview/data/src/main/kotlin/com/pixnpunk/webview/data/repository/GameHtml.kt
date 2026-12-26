package com.pixnpunk.webview.data.repository

import com.pixnpunk.common.Base64Util.encodeBase64
import com.pixnpunk.common.escapeHtml
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

internal const val PLAIN_TEXT_CLASS = "qsp-plain"
internal const val IMAGE_LINK_CLASS = "qsp-image"
internal const val IMAGE_LINK_SCHEME = "qspimg"

private val UNSAFE_IN_CSS_URL = Regex("""[\p{Cntrl}'<]""")

internal fun String.plainTextBody(): String = escapeHtml()

internal fun String.toCssImage(): String =
    if (isBlank()) {
        "none"
    } else {
        val path = replace('\\', '/')
            .replace(UNSAFE_IN_CSS_URL) { "%%%02X".format(it.value.single().code) }
        "url('$path')"
    }

internal fun Document.forbidPageScripts() {
    head().prependElement("meta")
        .attr("http-equiv", "Content-Security-Policy")
        .attr("content", "script-src 'none'")
}

internal fun Element.linkImagesToFullscreen() =
    select("img").forEach { img ->
        img.attr("src").let {
            if (it.isBlank()
                || img.hasAttr("onclick")
                || img.closest("a") != null
            ) return@forEach

            img.wrap(
                "<a class=\"$IMAGE_LINK_CLASS\" href=\"$IMAGE_LINK_SCHEME:${it.encodeBase64()}\"></a>"
            )
        }
    }

internal fun Element.fitImagesToMessage(isAutoWidth: Boolean) =
    select("img").forEach { img ->
        val imagesInRow = img.parents()
            .filter { it.normalName() == "tr" }
            .fold(1) { count, row -> count * row.children().count { it.selectFirst("img") != null } }
        val maxWidth =
            if (isAutoWidth && img.closest("tr") != null) " max-width: calc((100vw - 1em) / $imagesInRow);" else ""

        img.attr("style", "${img.attr("style")} content-visibility: visible;$maxWidth".trim())
    }
