package com.pixnpunk.storage.index

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class GameFileIndexImplTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class FakeTree(
        var files: Map<String, String>? = mapOf("pics/bg.png" to "id-bg", "music.mp3" to "id-music")
    ) : GameFileTree {
        var scans = 0
        var gate: CompletableDeferred<Unit>? = null
        var size = 42L

        override fun rootKey(rootUri: String) = rootUri.takeIf { it.startsWith("content://") }

        override fun documentUri(rootUri: String, documentId: String) = "$rootUri#$documentId"

        override suspend fun scan(rootUri: String, onProgress: (filesFound: Int) -> Unit): GameFolder? {
            scans++
            files?.keys?.indices?.forEach { onProgress(it + 1) }
            gate?.await()
            return files?.let { GameFolder(it, size) }
        }
    }

    private val root = "content://games/tree/root"
    private val tree = FakeTree()
    private val cache by lazy { GameFileIndexCache(folder.newFolder("cache")) }

    private fun TestScope.index() = GameFileIndexImpl(tree, cache, StandardTestDispatcher(testScheduler))

    private fun found(id: String) = GameFileLookup.Found("$root#$id")

    @Test
    fun `nothing is known before the folder is opened`() = runTest {
        assertEquals(GameFileLookup.Unknown, index().find(root, "pics/bg.png"))
    }

    @Test
    fun `after a scan files are found and anything else is missing`() = runTest {
        val index = index()

        index.open(root)
        advanceUntilIdle()

        assertEquals(found("id-bg"), index.find(root, "pics/bg.png"))
        assertEquals(GameFileLookup.Missing, index.find(root, "pics/nope.png"))
    }

    @Test
    fun `paths match regardless of letter case`() = runTest {
        val index = index()

        index.open(root)
        advanceUntilIdle()

        assertEquals(found("id-bg"), index.find(root, "Pics/BG.png"))
    }

    @Test
    fun `the cached index answers while the folder is scanned again`() = runTest {
        cache.write(root, mapOf("pics/old.png" to "id-old"))
        tree.gate = CompletableDeferred()
        val index = index()

        index.open(root)
        runCurrent()

        assertEquals(found("id-old"), index.find(root, "pics/old.png"))
        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/bg.png"))

        tree.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(found("id-bg"), index.find(root, "pics/bg.png"))
        assertEquals(GameFileLookup.Missing, index.find(root, "pics/old.png"))
    }

    @Test
    fun `an index built when the game is added is used when it starts`() = runTest {
        index().refresh(root)
        tree.gate = CompletableDeferred()
        val index = index()

        index.open(root)
        runCurrent()

        assertEquals(found("id-music"), index.find(root, "music.mp3"))
        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/nope.png"))
    }

    @Test
    fun `a failed scan leaves the cached index unconfirmed`() = runTest {
        cache.write(root, mapOf("pics/old.png" to "id-old"))
        tree.files = null
        val index = index()

        index.open(root)
        advanceUntilIdle()

        assertEquals(found("id-old"), index.find(root, "pics/old.png"))
        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/bg.png"))
    }

    @Test
    fun `a forgotten file is looked up again and a remembered one is found`() = runTest {
        val index = index()
        index.open(root)
        advanceUntilIdle()

        index.forget(root, "pics/bg.png")
        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/bg.png"))

        index.remember(root, "pics/new.png", "$root#id-new")
        assertEquals(found("id-new"), index.find(root, "pics/new.png"))
    }

    @Test
    fun `opening the folder again rescans it and keeps the old answers meanwhile`() = runTest {
        val index = index()
        index.open(root)
        advanceUntilIdle()
        tree.files = mapOf("pics/added.png" to "id-added")
        tree.gate = CompletableDeferred()

        index.open(root)
        runCurrent()

        assertEquals(found("id-bg"), index.find(root, "pics/bg.png"))
        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/added.png"))

        tree.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(found("id-added"), index.find(root, "pics/added.png"))
        assertEquals(GameFileLookup.Missing, index.find(root, "pics/bg.png"))
    }

    @Test
    fun `a folder is scanned once however many times it is asked for`() = runTest {
        tree.gate = CompletableDeferred()
        val index = index()

        index.open(root)
        launch { index.refresh(root) }
        runCurrent()
        tree.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, tree.scans)
    }

    @Test
    fun `folders outside the document tree are not indexed`() = runTest {
        val index = index()
        val fileRoot = "file:///data/games/one"

        index.open(fileRoot)
        index.refresh(fileRoot)
        advanceUntilIdle()

        assertEquals(0, tree.scans)
        assertEquals(GameFileLookup.Unknown, index.find(fileRoot, "pics/bg.png"))
    }

    @Test
    fun `deleting a game drops its index and the cache`() = runTest {
        val index = index()
        index.open(root)
        advanceUntilIdle()

        index.delete(root)
        advanceUntilIdle()

        assertEquals(GameFileLookup.Unknown, index.find(root, "pics/bg.png"))
        assertNull(cache.read(root))
    }

    @Test
    fun `a refresh reports the files found and returns the folder size`() = runTest {
        val progress = mutableListOf<Int>()

        val size = index().refresh(root) { progress += it }

        assertEquals(42L, size)
        assertEquals(2, progress.last())
    }

    @Test
    fun `a refresh joining a running scan gets its size too`() = runTest {
        tree.gate = CompletableDeferred()
        val index = index()
        index.open(root)
        runCurrent()

        val size = async { index.refresh(root) }
        runCurrent()
        tree.gate!!.complete(Unit)

        assertEquals(42L, size.await())
        assertEquals(1, tree.scans)
    }

    @Test
    fun `a refresh returns nothing when the scan fails or the game is deleted`() = runTest {
        tree.files = null
        assertNull(index().refresh(root))

        tree.files = mapOf("music.mp3" to "id-music")
        tree.gate = CompletableDeferred()
        val index = index()
        val size = async { index.refresh(root) }
        runCurrent()
        index.delete(root)

        assertNull(size.await())
        assertTrue(size.isCompleted)
    }
}
