package com.pixnpunk.stock.data.repository

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import com.pixnpunk.database.dao.GameDao
import com.pixnpunk.database.dao.SaveDao
import com.pixnpunk.database.model.GameEntity
import com.pixnpunk.storage.DirUtil.receiveGameDirFromFile
import com.pixnpunk.storage.FileUtil.toLocalFile
import java.io.File

class NestedGameFoldersMigration(
    private val context: Context,
    private val gameDao: GameDao,
    private val saveDao: SaveDao
) {
    private companion object {
        const val PREFS_NAME = "app_migrations"
        const val MIGRATED_KEY = "is_nested_game_folders_migrated_v1"
        const val SAVES_DIR = "QuasporiumSaves"
    }

    suspend fun migrateIfNeeded() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATED_KEY, false)) return

        val failures = gameDao.getAll().count { !migrate(it) }
        if (failures == 0) prefs.edit { putBoolean(MIGRATED_KEY, true) }
    }

    private suspend fun migrate(game: GameEntity): Boolean {
        val oldDir = game.gameDirPath.toLocalFile()
        val newDir = oldDir?.let { receiveGameDirFromFile(game.gameDirPath) }?.uri?.toString()?.toLocalFile()
        if (newDir == null || newDir == oldDir) return true

        val isMoved = moveSaves(game.id, File(oldDir, SAVES_DIR), File(newDir, SAVES_DIR))
        if (isMoved) gameDao.updateGamePath(game.id, newDir.toUri().toString())
        return isMoved
    }

    private suspend fun moveSaves(gameId: Long, from: File, to: File): Boolean {
        val files = from.listFiles().orEmpty()
        val isMoved = files.isEmpty() ||
            (to.isDirectory || to.mkdirs()) &&
            files.count { !it.moveTo(File(to, it.name)) } == 0

        saveDao.getAllSaves(gameId).forEach { save ->
            val old = save.filePath.toLocalFile()
            val new = old?.let { File(to, it.name) }
            if (old?.parentFile == from && !old.exists() && new?.exists() == true) {
                saveDao.update(save.copy(filePath = new.toURI().toString()))
            }
        }
        if (isMoved) from.delete()
        return isMoved
    }

    private fun File.moveTo(target: File): Boolean = !target.exists() && renameTo(target)
}
