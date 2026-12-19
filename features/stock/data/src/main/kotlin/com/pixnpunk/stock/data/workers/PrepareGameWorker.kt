package com.pixnpunk.stock.data.workers

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.pixnpunk.database.dao.GameDao
import com.pixnpunk.notification.NotificationProvider
import com.pixnpunk.stock.data.R
import com.pixnpunk.stock.data.workers.WorkerKeys.FILES_FOUND
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_DIR_PATH
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_TITLE
import com.pixnpunk.storage.DirUtil.tryReceiveDirSize
import com.pixnpunk.storage.index.GameFileIndex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

internal class PrepareGameWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val gameFileIndex: GameFileIndex,
    private val gameDao: GameDao,
    private val notificationProvider: NotificationProvider
) : CoroutineWorker(appContext, workerParams) {

    private companion object {
        val NOTIFICATION_DELAY = 1500.milliseconds
        val PROGRESS_INTERVAL = 300.milliseconds
    }

    private suspend fun showNotification(title: String) {
        delay(NOTIFICATION_DELAY)
        val text = ContextCompat.getContextForLanguage(applicationContext).getString(R.string.stock_prepare_game)
        trySetForeground(notificationProvider.createPreparingForegroundInfo(id, title, text))
    }

    private suspend fun reportProgress(filesFound: Int) {
        setProgress(workDataOf(FILES_FOUND to filesFound))
        delay(PROGRESS_INTERVAL)
    }

    override suspend fun doWork(): Result {
        val dirPath = inputData.getString(GAME_DIR_PATH) ?: return Result.failure()
        val title = inputData.getString(GAME_TITLE).orEmpty()

        coroutineScope {
            val notification = launch { showNotification(title) }
            val size = gameFileIndex.refresh(dirPath, ::reportProgress) ?: tryReceiveDirSize(dirPath)
            notification.cancel()
            if (size > 0) gameDao.updateMissingFileSize(dirPath, size)
        }
        return Result.success()
    }
}
