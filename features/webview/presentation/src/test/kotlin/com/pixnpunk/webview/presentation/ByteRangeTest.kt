package com.pixnpunk.webview.presentation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class ByteRangeTest {

    private val size = 1000L

    @Test
    fun `a request without a usable range gets the whole file`() {
        listOf(null, "", "bytes=", "bytes=-", "items=0-9", "bytes=0-1,5-9", "bytes=9-1", "bytes=x-9")
            .forEach { assertEquals(it, ByteRange.Whole, byteRange(it, size)) }
    }

    @Test
    fun `a range is cut to the end of the file`() {
        assertEquals(ByteRange.Part(0, 999), byteRange("bytes=0-", size))
        assertEquals(ByteRange.Part(10, 19), byteRange("bytes=10-19", size))
        assertEquals(ByteRange.Part(990, 999), byteRange("Bytes = 990 - 5000", size))
    }

    @Test
    fun `a suffix range takes the last bytes`() {
        assertEquals(ByteRange.Part(900, 999), byteRange("bytes=-100", size))
        assertEquals(ByteRange.Part(0, 999), byteRange("bytes=-5000", size))
    }

    @Test
    fun `a range past the end cannot be served`() {
        assertEquals(ByteRange.Unsatisfiable, byteRange("bytes=1000-", size))
        assertEquals(ByteRange.Unsatisfiable, byteRange("bytes=-0", size))
        assertEquals(ByteRange.Unsatisfiable, byteRange("bytes=-10", 0))
    }

    @Test
    fun `a range stream stops at its length`() {
        val stream = RangeInputStream(ByteArrayInputStream(ByteArray(10) { it.toByte() }), 3)

        assertEquals(0, stream.read())
        assertArrayEquals(byteArrayOf(1, 2), stream.readBytes())
        assertEquals(-1, stream.read())
    }
}
