package com.pixnpunk.storage.index

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.time.Duration.Companion.milliseconds

internal class GameFolder(val files: Map<String, String>, val size: Long)

internal interface GameFileTree {
    fun rootKey(rootUri: String): String?

    fun documentUri(rootUri: String, documentId: String): String

    suspend fun scan(rootUri: String, onProgress: (filesFound: Int) -> Unit): GameFolder?
}

internal class SafGameFileTree(
    private val context: Context
) : GameFileTree {

    private data class Child(val id: String, val name: String, val isDirectory: Boolean, val size: Long)

    private companion object {
        const val QUERIES_BEFORE_PAUSE = 30
        const val DOCUMENT_IN_TREE_SEGMENTS = 4
        const val ID = 0
        const val NAME = 1
        const val MIME_TYPE = 2
        const val SIZE = 3
        val PAUSE = 10.milliseconds
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE
        )
    }

    private fun Uri.rootDocumentId(): String {
        val segments = pathSegments
        val isDocumentInTree = segments.size >= DOCUMENT_IN_TREE_SEGMENTS &&
            segments[0] == "tree" &&
            segments[2] == "document"
        return if (isDocumentInTree) {
            DocumentsContract.getDocumentId(this)
        } else {
            DocumentsContract.getTreeDocumentId(this)
        }
    }

    private fun listChildren(root: Uri, dirId: String): List<Child>? =
        runCatching {
            context.contentResolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(root, dirId),
                COLUMNS,
                null,
                null,
                null
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(ID)
                        val name = cursor.getString(NAME)
                        if (id != null && name != null) {
                            val isDirectory = cursor.getString(MIME_TYPE) == Document.MIME_TYPE_DIR
                            val size = if (cursor.isNull(SIZE)) 0L else cursor.getLong(SIZE)
                            add(Child(id, name, isDirectory, size))
                        }
                    }
                }
            }
        }.getOrNull()

    override fun rootKey(rootUri: String): String? {
        val uri = rootUri.toUri()
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || !DocumentsContract.isTreeUri(uri)) return null
        return runCatching {
            DocumentsContract.buildDocumentUriUsingTree(uri, uri.rootDocumentId()).toString()
        }.getOrNull()
    }

    override fun documentUri(rootUri: String, documentId: String): String =
        DocumentsContract.buildDocumentUriUsingTree(rootUri.toUri(), documentId).toString()

    override suspend fun scan(rootUri: String, onProgress: (filesFound: Int) -> Unit): GameFolder? {
        val root = rootUri.toUri()
        val rootId = runCatching { root.rootDocumentId() }.getOrNull() ?: return null
        val files = HashMap<String, String>()
        var size = 0L
        val visited = hashSetOf(rootId)
        val dirs = ArrayDeque(listOf(rootId to ""))
        var queries = 0
        var isComplete = true

        while (isComplete && dirs.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            if (++queries % QUERIES_BEFORE_PAUSE == 0) delay(PAUSE)

            val (dirId, prefix) = dirs.removeFirst()
            val children = listChildren(root, dirId)
            isComplete = children != null
            children?.forEach { child ->
                val path = prefix + child.name
                if (!child.isDirectory) {
                    files[path] = child.id
                    size += child.size
                } else if (visited.add(child.id)) {
                    dirs.addLast(child.id to "$path/")
                }
            }
            onProgress(files.size)
        }

        return GameFolder(files, size).takeIf { isComplete }
    }
}
