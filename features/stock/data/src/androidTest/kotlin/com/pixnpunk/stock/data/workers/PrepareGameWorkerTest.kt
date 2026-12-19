package com.pixnpunk.stock.data.workers

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.pixnpunk.database.AppDatabase
import com.pixnpunk.database.model.GameEntity
import com.pixnpunk.notification.NotificationProvider
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_DIR_PATH
import com.pixnpunk.stock.data.workers.WorkerKeys.GAME_TITLE
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class PrepareGameWorkerTest {

    private companion object {
        const val GAME_DIR = "content://com.example.documents/tree/primary%3AGames%2FDungeon"
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val index = FakeIndex()
    private val notifications = RecordingNotifications()

    private val allowedForeground = ForegroundUpdater { _, _, _ ->
        CallbackToFutureAdapter.getFuture { it.set(null) }
    }

    private val workerFactory = object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ) = PrepareGameWorker(appContext, workerParameters, index, database.gameDao(), notifications)
    }

    private fun worker() =
        TestListenableWorkerBuilder<PrepareGameWorker>(
            context,
            workDataOf(GAME_DIR_PATH to GAME_DIR, GAME_TITLE to "Dungeon")
        )
            .setForegroundUpdater(allowedForeground)
            .setWorkerFactory(workerFactory)
            .build()

    private suspend fun fileSize() = database.gameDao().getAll().single().fileSize

    @Before
    fun setUp() {
        startKoin { androidContext(context) }
    }

    @After
    fun tearDown(): Unit = runBlocking {
        stopKoin()
        database.close()
    }

    @Test
    fun fillsTheSizeOfAnAddedGame() = runBlocking {
        database.gameDao().insert(GameEntity(gameDirPath = GAME_DIR))
        index.size = 42

        val result = worker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(GAME_DIR), index.refreshed)
        assertEquals(42L, fileSize())
    }

    @Test
    fun keepsAKnownSize() = runBlocking {
        database.gameDao().insert(GameEntity(gameDirPath = GAME_DIR, fileSize = 7))
        index.size = 42

        worker().doWork()

        assertEquals(7L, fileSize())
    }

    @Test
    fun aFailedScanLeavesTheSizeUnknown() = runBlocking {
        database.gameDao().insert(GameEntity(gameDirPath = GAME_DIR))
        index.size = null

        val result = worker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(0L, fileSize())
    }

    @Test
    fun aQuickScanShowsNoNotification() = runBlocking {
        database.gameDao().insert(GameEntity(gameDirPath = GAME_DIR))

        worker().doWork()

        assertEquals(emptyList<String>(), notifications.titles)
    }

    @Test
    fun aLongScanShowsANotification() = runBlocking {
        database.gameDao().insert(GameEntity(gameDirPath = GAME_DIR))
        index.scanTime = 3.seconds

        worker().doWork()

        assertEquals(listOf("Dungeon"), notifications.titles)
    }

    private class FakeIndex : GameFileIndex {
        val refreshed = CopyOnWriteArrayList<String>()
        var size: Long? = 0
        var scanTime = Duration.ZERO

        override suspend fun refresh(rootUri: String, onProgress: suspend (filesFound: Int) -> Unit): Long? {
            refreshed += rootUri
            onProgress(1)
            delay(scanTime)
            return size
        }

        override fun open(rootUri: String) = Unit
        override fun find(rootUri: String, path: String) = GameFileLookup.Unknown
        override fun remember(rootUri: String, path: String, uri: String) = Unit
        override fun forget(rootUri: String, path: String) = Unit
        override fun delete(rootUri: String) = Unit
    }

    private inner class RecordingNotifications : NotificationProvider {
        val titles = CopyOnWriteArrayList<String>()

        override fun createPreparingForegroundInfo(
            workId: UUID,
            title: String,
            text: String
        ): ForegroundInfo {
            titles += title
            val notification = Notification.Builder(context, "test")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .build()
            return ForegroundInfo(1, notification)
        }

        override fun createForegroundInfo(
            workId: UUID,
            title: String,
            text: String,
            progress: Float
        ): ForegroundInfo = error("Not used by the prepare worker")

        override fun showPaused(
            workId: UUID,
            title: String,
            text: String,
            progress: Float,
            cancelIntent: PendingIntent
        ) = Unit

        override fun showResult(workId: UUID, title: String, text: String) = Unit
        override fun cancel(workId: UUID) = Unit
    }
}
