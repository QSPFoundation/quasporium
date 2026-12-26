package com.pixnpunk.common

object ColorUtil {

    private const val OPAQUE = 0xFF shl 24
    private const val BIT_COUNT = 8

    fun Int.toARGB(): Int =
        if (this == 0) 0 else Integer.reverseBytes(this) ushr BIT_COUNT or OPAQUE

    fun Int.toHexColorStr(): String {
        return String.format("#%06X", 0xFFFFFF and this)
    }
}
