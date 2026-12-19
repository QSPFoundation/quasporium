package com.pixnpunk.webview.presentation

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebResourceResponse
import androidx.core.net.toUri
import com.anggrayudi.storage.extension.toDocumentFile
import com.anggrayudi.storage.file.MimeType
import com.anggrayudi.storage.file.child
import com.anggrayudi.storage.file.getAbsolutePath
import com.pixnpunk.common.PathUtil.getFilename
import com.pixnpunk.common.PathUtil.normalizeContentPath
import com.pixnpunk.common.PathUtil.toRootRelativePath
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup
import java.io.ByteArrayInputStream

internal class ExternalStoragePathHandler(
    private val context: Context,
    private val gameDirUriBox: String,
    private val gameFileIndex: GameFileIndex
) {

    private companion object {
        const val PARTIAL_CONTENT = 206
        const val RANGE_NOT_SATISFIABLE = 416
        val CACHE_HEADERS = mapOf("Cache-Control" to "public, max-age=3600, immutable")
    }

    private val rootDir by lazy { gameDirUriBox.toUri().toDocumentFile(context) }
    private val rootDirPath by lazy { rootDir?.getAbsolutePath(context).orEmpty() }

    private fun openUri(uri: Uri): ParcelFileDescriptor? =
        runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()

    private fun openLocated(path: String): ParcelFileDescriptor? {
        val file = rootDir?.child(context, path)?.takeIf { it.isFile } ?: return null
        return openUri(file.uri)?.also {
            gameFileIndex.remember(gameDirUriBox, path, file.uri.toString())
        }
    }

    private fun open(path: String): ParcelFileDescriptor? =
        when (val lookup = gameFileIndex.find(gameDirUriBox, path)) {
            is GameFileLookup.Found -> openUri(lookup.uri.toUri()) ?: run {
                gameFileIndex.forget(gameDirUriBox, path)
                openLocated(path)
            }

            GameFileLookup.Missing -> null
            GameFileLookup.Unknown -> openLocated(path)
        }

    private fun respond(file: ParcelFileDescriptor, path: String, range: String?): WebResourceResponse {
        val mimeType = MimeType.getMimeTypeFromFileName(path.getFilename())
        val size = file.statSize
        val stream = ParcelFileDescriptor.AutoCloseInputStream(file)
        if (size < 0) return WebResourceResponse(mimeType, null, 200, "OK", CACHE_HEADERS, stream)

        val headers = CACHE_HEADERS + ("Accept-Ranges" to "bytes")
        return when (val part = byteRange(range, size)) {
            ByteRange.Whole ->
                WebResourceResponse(
                    mimeType, null, 200, "OK",
                    headers + ("Content-Length" to "$size"),
                    stream
                )

            is ByteRange.Part -> {
                stream.channel.position(part.start)
                WebResourceResponse(
                    mimeType, null, PARTIAL_CONTENT, "Partial Content",
                    headers + mapOf(
                        "Content-Length" to "${part.length}",
                        "Content-Range" to "bytes ${part.start}-${part.end}/$size"
                    ),
                    RangeInputStream(stream, part.length)
                )
            }

            ByteRange.Unsatisfiable -> {
                stream.close()
                WebResourceResponse(
                    mimeType, null, RANGE_NOT_SATISFIABLE, "Range Not Satisfiable",
                    headers + ("Content-Range" to "bytes */$size"),
                    ByteArrayInputStream(ByteArray(0))
                )
            }
        }
    }

    fun handle(path: String, range: String? = null): WebResourceResponse? {
        val relPath = path
            .normalizeContentPath()
            .toUri()
            .path
            ?.toRootRelativePath(rootDirPath)
            ?: return null
        return open(relPath)?.let { file ->
            runCatching { respond(file, relPath, range) }
                .onFailure { file.close() }
                .getOrNull()
        }
    }
}
