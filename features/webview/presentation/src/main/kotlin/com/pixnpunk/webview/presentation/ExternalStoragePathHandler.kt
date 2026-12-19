package com.pixnpunk.webview.presentation

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.core.net.toUri
import androidx.webkit.WebViewAssetLoader
import com.anggrayudi.storage.extension.toDocumentFile
import com.anggrayudi.storage.file.MimeType
import com.anggrayudi.storage.file.child
import com.anggrayudi.storage.file.getAbsolutePath
import com.pixnpunk.common.PathUtil.getFilename
import com.pixnpunk.common.PathUtil.normalizeContentPath
import com.pixnpunk.common.PathUtil.toRootRelativePath
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup
import java.io.InputStream

internal class ExternalStoragePathHandler(
    private val context: Context,
    private val gameDirUriBox: String,
    private val gameFileIndex: GameFileIndex
) : WebViewAssetLoader.PathHandler {

    private val rootDir by lazy { gameDirUriBox.toUri().toDocumentFile(context) }
    private val rootDirPath by lazy { rootDir?.getAbsolutePath(context).orEmpty() }

    private fun openUri(uri: Uri): InputStream? =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    private fun openLocated(path: String): InputStream? {
        val file = rootDir?.child(context, path)?.takeIf { it.isFile } ?: return null
        return openUri(file.uri)?.also {
            gameFileIndex.remember(gameDirUriBox, path, file.uri.toString())
        }
    }

    private fun open(path: String): InputStream? =
        when (val lookup = gameFileIndex.find(gameDirUriBox, path)) {
            is GameFileLookup.Found -> openUri(lookup.uri.toUri()) ?: run {
                gameFileIndex.forget(gameDirUriBox, path)
                openLocated(path)
            }

            GameFileLookup.Missing -> null
            GameFileLookup.Unknown -> openLocated(path)
        }

    override fun handle(path: String): WebResourceResponse? {
        val relPath = path
            .normalizeContentPath()
            .toUri()
            .path
            ?.toRootRelativePath(rootDirPath)
            ?: return null
        return open(relPath)?.let { stream ->
            WebResourceResponse(
                MimeType.getMimeTypeFromFileName(relPath.getFilename()),
                null,
                200,
                "OK",
                mapOf("Cache-Control" to "public, max-age=3600, immutable"),
                stream
            )
        }
    }
}
