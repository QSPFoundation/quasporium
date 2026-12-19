package com.pixnpunk.stock.data.repository

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pixnpunk.dto.GameEntry
import com.pixnpunk.stock.data.mapper.toPreparations
import com.pixnpunk.stock.data.workers.PrepareGameWorker
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_DIR_PATH
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_TITLE
import com.pixnpunk.stock.data.workers.WorkerKeys.PREPARE_DIR_TAG_PREFIX
import com.pixnpunk.stock.data.workers.WorkerKeys.PREPARE_TAG
import com.pixnpunk.stock.data.workers.WorkerKeys.prepareWorkName
import com.pixnpunk.stock.domain.model.GamePreparation
import com.pixnpunk.stock.domain.repository.PreparationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class PreparationRepositoryImpl(
    private val workManager: WorkManager
) : PreparationRepository {

    fun start(entry: GameEntry) {
        val dirPath = entry.gameDirPath
        val request =
            OneTimeWorkRequestBuilder<PrepareGameWorker>()
                .setInputData(workDataOf(GAME_DIR_PATH to dirPath, GAME_TITLE to entry.title))
                .addTag(PREPARE_TAG)
                .addTag(PREPARE_DIR_TAG_PREFIX + dirPath)
                .build()
        workManager.enqueueUniqueWork(prepareWorkName(dirPath), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(gameDirPath: String) {
        workManager.cancelUniqueWork(prepareWorkName(gameDirPath))
    }

    override fun observePreparingGames(): Flow<Map<String, GamePreparation>> =
        workManager.getWorkInfosByTagFlow(PREPARE_TAG).map { it.toPreparations() }.distinctUntilChanged()
}
