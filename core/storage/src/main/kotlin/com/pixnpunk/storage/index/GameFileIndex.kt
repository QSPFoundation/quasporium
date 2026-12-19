package com.pixnpunk.storage.index

sealed interface GameFileLookup {
    data class Found(val uri: String) : GameFileLookup

    data object Missing : GameFileLookup

    data object Unknown : GameFileLookup
}

interface GameFileIndex {
    fun open(rootUri: String)

    suspend fun refresh(rootUri: String, onProgress: suspend (filesFound: Int) -> Unit = {}): Long?

    fun find(rootUri: String, path: String): GameFileLookup

    fun remember(rootUri: String, path: String, uri: String)

    fun forget(rootUri: String, path: String)

    fun delete(rootUri: String)
}
