package com.pixnpunk.game.data

import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup

internal object NoGameFileIndex : GameFileIndex {
    override fun open(rootUri: String) = Unit

    override suspend fun refresh(rootUri: String, onProgress: suspend (filesFound: Int) -> Unit): Long? = null

    override fun find(rootUri: String, path: String) = GameFileLookup.Unknown

    override fun remember(rootUri: String, path: String, uri: String) = Unit

    override fun forget(rootUri: String, path: String) = Unit

    override fun delete(rootUri: String) = Unit
}
