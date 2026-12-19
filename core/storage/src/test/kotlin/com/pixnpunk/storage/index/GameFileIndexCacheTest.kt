package com.pixnpunk.storage.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameFileIndexCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val key = "content://games/tree/root"

    @Test
    fun `a written index reads back`() {
        val cache = GameFileIndexCache(folder.newFolder())
        val files = mapOf("pics/фон.png" to "primary:Игры/pics/фон.png", "a b/c.mp3" to "id")

        cache.write(key, files)

        assertEquals(files, cache.read(key))
    }

    @Test
    fun `a missing, foreign or broken file reads as nothing`() {
        val dir = folder.newFolder()
        val cache = GameFileIndexCache(dir)
        assertNull(cache.read(key))

        cache.write(key, mapOf("a" to "b"))
        dir.listFiles()!!.single().writeBytes(byteArrayOf(0, 0, 0, 1, 0))

        assertNull(cache.read(key))
    }

    @Test
    fun `the cache does not mix up two folders`() {
        val cache = GameFileIndexCache(folder.newFolder())

        cache.write(key, mapOf("a" to "1"))
        cache.write("$key/other", mapOf("a" to "2"))

        assertEquals(mapOf("a" to "1"), cache.read(key))
    }
}
