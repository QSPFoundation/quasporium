package com.pixnpunk.storage.di

import com.pixnpunk.storage.ArchiveExtractor
import com.pixnpunk.storage.GameFileStorage
import com.pixnpunk.storage.SafGameFileStorage
import com.pixnpunk.storage.SevenZipArchiveExtractor
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileIndexCache
import com.pixnpunk.storage.index.GameFileIndexImpl
import com.pixnpunk.storage.index.SafGameFileTree
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import java.io.File

val storageModule = module {
    single<GameFileStorage> { SafGameFileStorage() }
    single<ArchiveExtractor> { SevenZipArchiveExtractor(androidContext()) }
    single<GameFileIndex> {
        GameFileIndexImpl(
            tree = SafGameFileTree(androidContext()),
            cache = GameFileIndexCache(File(
                androidContext().cacheDir, "game_file_index")
            )
        )
    }
}
