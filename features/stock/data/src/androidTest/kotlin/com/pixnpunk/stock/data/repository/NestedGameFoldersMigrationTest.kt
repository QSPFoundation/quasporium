package com.pixnpunk.stock.data.repository

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixnpunk.database.AppDatabase
import com.pixnpunk.database.model.GameEntity
import com.pixnpunk.database.model.SaveEntity
import com.pixnpunk.storage.DirUtil.receiveGameSavesFromDir
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.io.File

@RunWith(AndroidJUnit4::class)
class NestedGameFoldersMigrationTest {

    private companion object {
        const val GAME_ID = 1L
        const val SAVE = "QuasporiumSaves/Save_1_.sav"
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("app_migrations", Context.MODE_PRIVATE)
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val root = File(context.filesDir, "migration-test")
    private val installDir = File(root, "Game_1")

    private fun write(path: String, text: String = "x"): File =
        File(installDir, path).apply {
            parentFile?.mkdirs()
            writeText(text)
        }

    private suspend fun addGame(gameDirPath: String = installDir.toUri().toString()) =
        database.gameDao().insert(GameEntity(id = GAME_ID, gameDirPath = gameDirPath))

    private suspend fun addSave(file: File) =
        database.saveDao().insert(
            SaveEntity(gameId = GAME_ID, userTitle = "Замок", filePath = file.toURI().toString(), timestamp = 7)
        )

    private suspend fun migrate() =
        NestedGameFoldersMigration(context, database.gameDao(), database.saveDao()).migrateIfNeeded()

    private suspend fun gameDirPath() = database.gameDao().getAll().single().gameDirPath

    private suspend fun save() = database.saveDao().getAllSaves(GAME_ID).single()

    @Before
    fun setUp() {
        startKoin { androidContext(context) }
        root.deleteRecursively()
        prefs.edit(commit = true) { clear() }
    }

    @After
    fun tearDown() {
        stopKoin()
        database.close()
        root.deleteRecursively()
        prefs.edit(commit = true) { clear() }
    }

    @Test
    fun movesAnInstalledGameToItsNestedFolder() = runBlocking {
        val gameDir = write("БУЛТЫХ/game.qsp").parentFile!!
        write("БУЛТЫХ/back.jpg")
        addGame()

        migrate()

        assertEquals(gameDir.toUri().toString(), gameDirPath())
    }

    @Test
    fun keepsTheSavesOfAMovedGame() = runBlocking {
        val gameDir = write("БУЛТЫХ/game.qsp").parentFile!!
        val oldSave = write(SAVE, "save")
        addGame()
        addSave(oldSave)

        migrate()

        val newSave = File(gameDir, SAVE)
        assertEquals("save", newSave.readText())
        assertFalse(oldSave.exists())
        assertEquals("Замок" to 7L, save().run { userTitle to timestamp })
        assertEquals(listOf(save().filePath), receiveGameSavesFromDir(gameDirPath()))
    }

    @Test
    fun continuesAfterAnInterruptedMove() = runBlocking {
        val gameDir = write("БУЛТЫХ/game.qsp").parentFile!!
        write("БУЛТЫХ/$SAVE", "save")
        addGame()
        addSave(File(installDir, SAVE))

        migrate()

        assertEquals(gameDir.toUri().toString(), gameDirPath())
        assertEquals(File(gameDir, SAVE).toURI().toString(), save().filePath)
    }

    @Test
    fun aSaveThatCannotBeMovedKeepsTheOldFolder() = runBlocking {
        write("БУЛТЫХ/game.qsp")
        write("БУЛТЫХ/$SAVE", "other")
        val oldSave = write(SAVE, "save")
        addGame()
        addSave(oldSave)

        migrate()

        assertEquals(installDir.toUri().toString(), gameDirPath())
        assertEquals(oldSave.toURI().toString(), save().filePath)
        assertEquals("save", oldSave.readText())
        assertFalse(prefs.contains("is_nested_game_folders_migrated_v1"))
    }

    @Test
    fun leavesOtherGamesAlone() = runBlocking {
        write("game.qsp")
        write("lib/lib.qsp")
        val save = write(SAVE)
        addGame()
        addSave(save)

        migrate()

        assertEquals(installDir.toUri().toString(), gameDirPath())
        assertEquals(save.toURI().toString(), save().filePath)
    }

    @Test
    fun leavesFoldersPickedByTheUserAlone() = runBlocking {
        val picked = "content://com.example.documents/tree/primary%3AGames%2FDungeon"
        addGame(picked)

        migrate()

        assertEquals(picked, gameDirPath())
    }

    @Test
    fun runsOnlyOnce() = runBlocking {
        migrate()
        write("БУЛТЫХ/game.qsp")
        addGame()

        migrate()

        assertEquals(installDir.toUri().toString(), gameDirPath())
    }
}
