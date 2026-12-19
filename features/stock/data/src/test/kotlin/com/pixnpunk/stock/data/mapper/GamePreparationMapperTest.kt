package com.pixnpunk.stock.data.mapper

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import com.pixnpunk.stock.data.workers.WorkerKeys.FILES_FOUND
import com.pixnpunk.stock.data.workers.WorkerKeys.PREPARE_DIR_TAG_PREFIX
import com.pixnpunk.stock.data.workers.WorkerKeys.PREPARE_TAG
import com.pixnpunk.stock.domain.model.GamePreparation
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class GamePreparationMapperTest {

    private fun info(
        dirPath: String,
        state: WorkInfo.State,
        progress: Data = Data.EMPTY
    ) = WorkInfo(
        UUID.randomUUID(),
        state,
        setOf(PREPARE_TAG, PREPARE_DIR_TAG_PREFIX + dirPath),
        Data.EMPTY,
        progress
    )

    @Test
    fun `queued and running folders are preparing`() {
        val preparations = listOf(
            info("content://one", WorkInfo.State.ENQUEUED),
            info("content://two", WorkInfo.State.RUNNING, workDataOf(FILES_FOUND to 120))
        ).toPreparations()

        assertEquals(
            mapOf(
                "content://one" to GamePreparation.Queued,
                "content://two" to GamePreparation.Scanning(120)
            ),
            preparations
        )
    }

    @Test
    fun `a running folder without progress has found nothing yet`() {
        assertEquals(
            mapOf("content://one" to GamePreparation.Scanning(0)),
            listOf(info("content://one", WorkInfo.State.RUNNING)).toPreparations()
        )
    }

    @Test
    fun `finished folders are not preparing`() {
        val preparations = listOf(
            info("content://one", WorkInfo.State.SUCCEEDED),
            info("content://two", WorkInfo.State.CANCELLED),
            info("content://three", WorkInfo.State.FAILED)
        ).toPreparations()

        assertEquals(emptyMap<String, GamePreparation>(), preparations)
    }
}
