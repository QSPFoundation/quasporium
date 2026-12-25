package com.pixnpunk.game.presentation

private val WEB_VIEW_TAG = Regex("""<(img|table|video)\b""", RegexOption.IGNORE_CASE)

internal fun String.needsWebView(): Boolean = WEB_VIEW_TAG.containsMatchIn(this)
