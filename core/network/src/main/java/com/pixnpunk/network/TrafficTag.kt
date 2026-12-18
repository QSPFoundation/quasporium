package com.pixnpunk.network

private const val TAG_BASE = 0x5153_0000

enum class TrafficTag {
    CATALOG,
    IMAGES,
    DOWNLOADS;

    val value: Int
        get() = TAG_BASE + ordinal + 1
}
