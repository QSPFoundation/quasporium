package com.pixnpunk.webview.presentation

import android.content.Context
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExternalStoragePathHandlerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private lateinit var root: File
    private lateinit var gameDir: File
    private lateinit var handler: ExternalStoragePathHandler
    private val index = FakeIndex()

    private class FakeIndex : GameFileIndex {
        val answers = mutableMapOf<String, GameFileLookup>()
        val remembered = mutableMapOf<String, String>()
        val forgotten = mutableListOf<String>()

        override fun open(rootUri: String) = Unit

        override suspend fun refresh(rootUri: String, onProgress: suspend (filesFound: Int) -> Unit): Long? = null

        override fun find(rootUri: String, path: String) = answers[path] ?: GameFileLookup.Unknown

        override fun remember(rootUri: String, path: String, uri: String) {
            remembered[path] = uri
        }

        override fun forget(rootUri: String, path: String) {
            forgotten += path
        }

        override fun delete(rootUri: String) = Unit
    }

    private companion object {
        val IMAGE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    }

    private fun ExternalStoragePathHandler.bytes(path: String) = handle(path)?.data?.use { it.readBytes() }

    @Before
    fun setUp() {
        root = File(context.filesDir, "path-handler-test").apply {
            deleteRecursively()
            mkdirs()
        }
        gameDir = File(root, "game").apply { mkdirs() }
        File(gameDir, "images").mkdirs()
        File(gameDir, "images/logo.png").writeBytes(IMAGE)
        File(root, "outside.txt").writeText("secret")

        handler = ExternalStoragePathHandler(context, gameDir.toUri().toString(), index)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun servesFilesInsideTheGameFolder() {
        for (path in listOf("images/logo.png", "./images/logo.png", "images\\logo.png")) {
            val response = handler.handle(path)

            assertNotNull(path, response)
            assertArrayEquals(path, IMAGE, response!!.data.use { it.readBytes() })
        }
    }

    @Test
    fun doesNotServeFilesOutsideTheGameFolder() {
        val paths = listOf(
            "../outside.txt",
            "images/../../outside.txt",
            "..\\outside.txt",
            "%2e%2e/outside.txt",
            "images/missing.png"
        )
        for (path in paths) {
            assertNull(path, handler.handle(path))
        }
    }

    @Test
    fun remembersFilesFoundOnDisk() {
        handler.handle("images/logo.png")

        assertEquals(
            File(gameDir, "images/logo.png").toUri().toString(),
            index.remembered["images/logo.png"]
        )
    }

    @Test
    fun servesWhatTheIndexFound() {
        index.answers["pics/Logo.PNG"] = GameFileLookup.Found(File(gameDir, "images/logo.png").toUri().toString())

        assertArrayEquals(IMAGE, handler.bytes("pics/Logo.PNG"))
    }

    @Test
    fun doesNotLookForFilesTheIndexKnowsAreMissing() {
        index.answers["images/logo.png"] = GameFileLookup.Missing

        assertNull(handler.handle("images/logo.png"))
    }

    @Test
    fun looksAgainWhenAnIndexedFileIsGone() {
        index.answers["images/logo.png"] = GameFileLookup.Found(File(gameDir, "images/gone.png").toUri().toString())

        assertArrayEquals(IMAGE, handler.bytes("images/logo.png"))
        assertEquals(listOf("images/logo.png"), index.forgotten)
    }

    @Test
    fun servesTheWholeFileWithItsLength() {
        val response = handler.handle("images/logo.png")!!

        assertEquals(200, response.statusCode)
        assertEquals("4", response.responseHeaders["Content-Length"])
        assertEquals("bytes", response.responseHeaders["Accept-Ranges"])
    }

    @Test
    fun servesTheRequestedRange() {
        val response = handler.handle("images/logo.png", "bytes=1-2")!!

        assertEquals(206, response.statusCode)
        assertEquals("bytes 1-2/4", response.responseHeaders["Content-Range"])
        assertEquals("2", response.responseHeaders["Content-Length"])
        assertArrayEquals(IMAGE.copyOfRange(1, 3), response.data.use { it.readBytes() })
    }

    @Test
    fun refusesARangePastTheEnd() {
        val response = handler.handle("images/logo.png", "bytes=4-")!!

        assertEquals(416, response.statusCode)
        assertEquals("bytes */4", response.responseHeaders["Content-Range"])
    }
}
