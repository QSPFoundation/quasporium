package com.pixnpunk.stock.data.mapper

import androidx.work.WorkInfo
import com.pixnpunk.stock.data.workers.WorkerKeys.FILES_FOUND
import com.pixnpunk.stock.data.workers.WorkerKeys.PREPARE_DIR_TAG_PREFIX
import com.pixnpunk.stock.domain.model.GamePreparation

private fun WorkInfo.toPreparation(): GamePreparation =
    if (state == WorkInfo.State.RUNNING) GamePreparation.Scanning(progress.getInt(FILES_FOUND, 0))
    else GamePreparation.Queued

internal fun List<WorkInfo>.toPreparations(): Map<String, GamePreparation> =
    filterNot { it.state.isFinished }
        .mapNotNull { info ->
            info.tags
                .firstOrNull { it.startsWith(PREPARE_DIR_TAG_PREFIX) }
                ?.let { it.removePrefix(PREPARE_DIR_TAG_PREFIX) to info.toPreparation() }
        }
        .toMap()
