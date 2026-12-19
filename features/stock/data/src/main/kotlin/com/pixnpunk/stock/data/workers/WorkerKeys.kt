package com.pixnpunk.stock.data.workers

internal object WorkerKeys {
    const val DOWNLOAD_URL = "url"
    const val GAME_DIR_NAME = "gameDirName"
    const val GAME_DATA_JSON = "gameDataJson"
    const val GAME_DIR_PATH = "gameDirPath"
    const val GAME_TITLE = "gameTitle"

    const val PROGRESS_STEP = "step"
    const val PROGRESS_VALUE = "progress"
    const val FILES_FOUND = "filesFound"

    const val INSTALL_TAG = "GameInstall"
    const val GAME_DIR_PREFIX = "Game_"
    const val GAME_DIR_TAG_PREFIX = "gameDir:"
    const val PREPARE_TAG = "GamePrepare"
    const val PREPARE_DIR_TAG_PREFIX = "prepareDir:"

    fun installWorkName(fileUrl: String) = "GameDownload_$fileUrl"

    fun prepareWorkName(gameDirPath: String) = "GamePrepare_$gameDirPath"
}

internal enum class InstallStep { DOWNLOAD, UNPACK }

internal class UnpackException(cause: Throwable) : Exception(cause.message, cause)
