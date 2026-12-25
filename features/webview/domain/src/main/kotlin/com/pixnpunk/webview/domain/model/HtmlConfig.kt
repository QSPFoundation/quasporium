package com.pixnpunk.webview.domain.model

import com.pixnpunk.dto.FontTypeface
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class HtmlConfig(
    val typeface: FontTypeface = FontTypeface.DEFAULT,
    val fontSize: Int = 16,
    val textColor: Int = 0xFF000000.toInt(),
    val backColor: Int = 0xFFBDBDBD.toInt(),
    val linkColor: Int = 0xFF0000FF.toInt(),

    val isUseCustomFont: Boolean = false,
    val customFontPath: String = "",

    val isImgLoadDis: Boolean = false,
    val isAutoWidthImage: Boolean = true,
    val imageWidth: Int = 400,
    val isAutoHeightImage: Boolean = true,
    val imageHeight: Int = 400,
    val isUseFullscreenImages: Boolean = false,

    val isVideoMute: Boolean = true,

    val backImagePath: String = "",

    @Transient
    val isAutoscroll: Boolean = true,
    @Transient
    val isUseHtml: Boolean = false,
    @Transient
    val isMessage: Boolean = false
)
