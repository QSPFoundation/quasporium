package com.pixnpunk.storage.index

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

internal class GameFileIndexImpl(
    private val tree: GameFileTree,
    private val cache: GameFileIndexCache,
    dispatcher: CoroutineDispatcher = Dispatchers.IO
) : GameFileIndex {

    private data class Snapshot(
        val key: String,
        val rootUri: String,
        val files: Map<String, String>,
        val isFresh: Boolean,
        val extra: MutableMap<String, String> = ConcurrentHashMap(),
        val gone: MutableSet<String> = ConcurrentHashMap.newKeySet()
    ) {
        private val byLowercase: Map<String, String> by lazy {
            files.entries.associate { (path, id) -> path.lowercase(Locale.ROOT) to id }
        }

        fun idOf(path: String): String? = files[path] ?: byLowercase[path.lowercase(Locale.ROOT)]
    }

    private companion object {
        const val NO_KEY = ""
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val current = AtomicReference<Snapshot?>()
    private val keys = ConcurrentHashMap<String, String>()
    private val scans = HashMap<String, Deferred<Unit>>()

    private fun keyOf(rootUri: String): String? =
        keys.getOrPut(rootUri) { tree.rootKey(rootUri) ?: NO_KEY }.takeUnless { it == NO_KEY }

    private fun snapshotFor(rootUri: String): Snapshot? =
        current.get()?.takeIf { it.rootUri == rootUri || it.key == keyOf(rootUri) }

    private fun publish(key: String, files: Map<String, String>) {
        current.getAndUpdate { old ->
            if (old?.key != key) old else Snapshot(key, old.rootUri, files, isFresh = true, extra = old.extra)
        }
    }

    private fun scan(key: String, rootUri: String): Deferred<Unit> =
        synchronized(scans) {
            scans.getOrPut(key) {
                scope.async(start = CoroutineStart.LAZY) {
                    val files = tree.scan(rootUri) ?: return@async
                    publish(key, files)
                    cache.write(key, files)
                }.apply {
                    invokeOnCompletion { synchronized(scans) { scans.remove(key, this) } }
                }
            }
        }.apply { start() }

    override fun open(rootUri: String) {
        val key = keyOf(rootUri) ?: return
        val previous = current.getAndUpdate { old ->
            if (old?.key == key) old.copy(isFresh = false) else Snapshot(key, rootUri, emptyMap(), isFresh = false)
        }
        scope.launch {
            if (previous?.key != key) {
                val cached = cache.read(key)
                if (cached != null) {
                    current.getAndUpdate { old ->
                        if (old?.key == key && !old.isFresh) old.copy(files = cached) else old
                    }
                }
            }
            scan(key, rootUri).await()
        }
    }

    override suspend fun refresh(rootUri: String) {
        val key = keyOf(rootUri) ?: return
        scan(key, rootUri).await()
    }

    override fun find(rootUri: String, path: String): GameFileLookup {
        val snapshot = snapshotFor(rootUri)?.takeUnless { path in it.gone } ?: return GameFileLookup.Unknown
        val uri = snapshot.extra[path] ?: snapshot.idOf(path)?.let { tree.documentUri(snapshot.rootUri, it) }
        return when {
            uri != null -> GameFileLookup.Found(uri)
            snapshot.isFresh -> GameFileLookup.Missing
            else -> GameFileLookup.Unknown
        }
    }

    override fun remember(rootUri: String, path: String, uri: String) {
        val snapshot = snapshotFor(rootUri) ?: return
        snapshot.extra[path] = uri
        snapshot.gone.remove(path)
    }

    override fun forget(rootUri: String, path: String) {
        val snapshot = snapshotFor(rootUri) ?: return
        snapshot.extra.remove(path)
        snapshot.gone.add(path)
    }

    override fun delete(rootUri: String) {
        val key = keyOf(rootUri) ?: return
        current.getAndUpdate { old -> old.takeUnless { it?.key == key } }
        synchronized(scans) { scans[key] }?.cancel()
        scope.launch { cache.delete(key) }
    }
}
