package com.pixnpunk.webview.presentation

import java.io.FilterInputStream
import java.io.InputStream

internal sealed interface ByteRange {
    data object Whole : ByteRange

    data class Part(val start: Long, val end: Long) : ByteRange {
        val length: Long get() = end - start + 1
    }

    data object Unsatisfiable : ByteRange
}

private val singleRange = Regex("""bytes\s*=\s*(\d*)\s*-\s*(\d*)\s*""", RegexOption.IGNORE_CASE)

private fun suffixRange(length: Long, size: Long): ByteRange =
    if (length == 0L || size == 0L) ByteRange.Unsatisfiable else ByteRange.Part(maxOf(0, size - length), size - 1)

private fun openRange(start: Long, end: Long?, size: Long): ByteRange =
    when {
        end != null && end < start -> ByteRange.Whole
        start >= size -> ByteRange.Unsatisfiable
        else -> ByteRange.Part(start, minOf(end ?: Long.MAX_VALUE, size - 1))
    }

internal fun byteRange(header: String?, size: Long): ByteRange {
    val (first, last) = header?.let(singleRange::matchEntire)?.destructured ?: return ByteRange.Whole
    val start = first.toLongOrNull()
    val end = last.toLongOrNull()
    return when {
        start != null -> openRange(start, end, size)
        end != null && first.isEmpty() -> suffixRange(end, size)
        else -> ByteRange.Whole
    }
}

internal class RangeInputStream(
    source: InputStream,
    private var remaining: Long
) : FilterInputStream(source) {

    override fun read(): Int {
        if (remaining <= 0) return -1
        return super.read().also { if (it >= 0) remaining-- }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0) return -1
        return super.read(b, off, minOf(len.toLong(), remaining).toInt()).also { if (it > 0) remaining -= it }
    }

    override fun skip(n: Long): Long = super.skip(minOf(n, remaining)).also { remaining -= it }

    override fun available(): Int = minOf(super.available().toLong(), remaining).toInt()

    override fun markSupported(): Boolean = false
}
