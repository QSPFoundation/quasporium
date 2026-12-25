package com.pixnpunk.game.data.engine

import com.pixnpunk.game.data.engine.GameEngineInteractorImpl.ScriptThresholds
import com.pixnpunk.game.data.engine.jni.NativeEngineBridge
import com.pixnpunk.game.data.engine.jni.NativeEngineListener
import com.pixnpunk.game.data.vfs.FileSystemProvider
import com.pixnpunk.game.data.vfs.VirtualFile
import com.pixnpunk.game.data.vfs.VirtualFileStream
import com.pixnpunk.game.domain.model.EngineDialog
import com.pixnpunk.game.domain.model.GameState
import com.pixnpunk.game.domain.model.LibUIConfig
import com.pixnpunk.game.domain.model.ScriptState
import com.pixnpunk.game.domain.model.VfsPath
import com.pixnpunk.game.domain.repository.AudioPlayerInteractor
import com.pixnpunk.game.domain.repository.EngineCommand
import com.pixnpunk.logger.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class GameEngineInteractorImplTest {

    private class FakeBridge(val log: MutableList<String>) : NativeEngineBridge {
        lateinit var engineListener: NativeEngineListener
        val counterTicks = AtomicInteger()
        val release = CountDownLatch(1)

        override fun initializeEngine() {
            log += "init"
        }

        override fun destroyEngine() {
            log += "destroy@" + Thread.currentThread().name.substringBefore('-')
        }

        override fun executeAction(index: Int): Boolean {
            log += "action$index"
            when (index) {
                ACTION_INPUT -> log += "input=" + engineListener.onInputBox("Your name?")
                ACTION_MENU -> log += "menu=" + engineListener.onShowMenu(emptyList())
                ACTION_LONG_SCRIPT -> {
                    Thread.sleep(500)
                    log += "longScriptDone"
                }
                ACTION_TWO_INPUTS -> {
                    log += "input=" + engineListener.onInputBox("1")
                    log += "input2=" + engineListener.onInputBox("2")
                }
                ACTION_TWO_MESSAGES -> {
                    engineListener.onShowMessage("hi", isHtml = true)
                    engineListener.onShowMessage("hi", isHtml = true)
                    log += "messagesDone"
                }
                ACTION_FAILING -> throw IllegalStateException("native call failed")
                ACTION_BLOCKING -> release.await(3, TimeUnit.SECONDS)
            }
            return true
        }

        override fun executeCounter(): Boolean {
            counterTicks.incrementAndGet()
            return true
        }

        override fun executeString(input: String): Boolean {
            log += "exec:$input"
            return true
        }

        override suspend fun loadGame(file: VirtualFile, isGame: Boolean): Boolean {
            log += "loadGame"
            return true
        }

        override suspend fun saveGameState(file: VirtualFile): Boolean {
            log += "saveGame"
            return true
        }

        override suspend fun loadGameState(file: VirtualFile): Boolean {
            log += "loadSave"
            return true
        }

        override fun restartGame(): Boolean {
            log += "restart"
            return true
        }

        override fun selectObject(index: Int) = true
        override fun onInputAreaClicked(text: String) {}

        override fun setListener(listener: NativeEngineListener) {
            engineListener = listener
        }
    }

    private object NoFiles : FileSystemProvider {
        override fun setGameRoot(rootPath: VfsPath) {}
        override fun resolve(path: VfsPath): VirtualFile? = null
        override fun resolveRelative(path: String): VirtualFile? = null
    }

    private object AnyFiles : FileSystemProvider {
        override fun setGameRoot(rootPath: VfsPath) {}
        override fun resolve(path: VfsPath): VirtualFile = FakeFile(path)
        override fun resolveRelative(path: String): VirtualFile = FakeFile(VfsPath(path))
    }

    private class FakeFile(override val uriPath: VfsPath) : VirtualFile {
        override val absPath = uriPath
        override val name = uriPath.value.substringAfterLast('/')
        override val isDirectory = false
        override val isWritable = true
        override suspend fun readBytes() = Result.success(ByteArray(0))
        override suspend fun writeBytes(data: ByteArray) = Result.success(Unit)
        override fun getChild(name: String): VirtualFile? = null
        override fun getParent(): VirtualFile? = null
        override fun makeDir(name: String): VirtualFile? = null
        override fun makeFile(name: String, mimeType: String): VirtualFile? = null
        override fun delete() = false
        override fun openStream(): Result<VirtualFileStream> = Result.failure(UnsupportedOperationException())
    }

    private class FakeAudio(val log: MutableList<String>) : AudioPlayerInteractor {
        override var isSoundEnabled = false
        override fun isPlayingFile(path: String) = false
        override fun playFile(path: String, volume: Int) {}
        override fun closeFile(path: String) {}
        override fun closeAllFiles() {
            log += "audioClosed"
        }

        override fun pauseAll() {}
        override fun resumeAll() {}
    }

    private val log = CopyOnWriteArrayList<String>()
    private val bridge = FakeBridge(log)
    private val reported = CopyOnWriteArrayList<Throwable>()
    private val logger = object : AppLogger {
        override fun recordBreadcrumb(message: String) {}
        override fun recordNonFatalException(throwable: Throwable) {
            reported += throwable
        }
    }
    private val engines = mutableListOf<GameEngineInteractorImpl>()
    private val watchers = mutableListOf<Job>()
    private val fastThresholds = ScriptThresholds(busy = 300.milliseconds, runningLong = 900.milliseconds)

    private fun newEngine(
        files: FileSystemProvider = NoFiles,
        releaseTimeout: Duration = 5.seconds,
        thresholds: ScriptThresholds = ScriptThresholds()
    ) =
        GameEngineInteractorImpl(
            lazyOf(bridge),
            files,
            FakeAudio(log),
            logger,
            releaseTimeout,
            thresholds
        ).also { engines += it }

    private fun GameEngineInteractorImpl.recordActivity(): List<ScriptState> {
        val seen = CopyOnWriteArrayList<ScriptState>()
        watchers += CoroutineScope(Dispatchers.Default).launch { scriptState.collect { seen += it } }
        return seen
    }

    private fun waitUntil(timeoutMs: Long = 3000, condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return true
            Thread.sleep(10)
        }
        return condition()
    }

    private fun callsAfterBusyEngine(vararg commands: EngineCommand, lastCall: String): List<String> {
        val engine = newEngine(AnyFiles)
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_BLOCKING))
        assertTrue(waitUntil { "action$ACTION_BLOCKING" in log })

        commands.forEach(engine::submitCommand)
        bridge.release.countDown()

        assertTrue("$log", waitUntil { lastCall in log })
        return log.dropWhile { it != "action$ACTION_BLOCKING" }.drop(1).filter { it != "audioClosed" }
    }

    private fun GameEngineInteractorImpl.dialogId(): Long =
        requireNotNull(state.value.activeDialog).id

    private fun GameEngineInteractorImpl.inputPrompt(): String? =
        (state.value.activeDialog?.dialog as? EngineDialog.Input)?.prompt

    private companion object {
        const val ACTION_INPUT = 0
        const val ACTION_SIMPLE = 1
        const val ACTION_MENU = 2
        const val ACTION_LONG_SCRIPT = 3
        const val ACTION_TWO_INPUTS = 4
        const val ACTION_FAILING = 5
        const val ACTION_BLOCKING = 6
        const val ACTION_TWO_MESSAGES = 7
    }

    @After
    fun shutdownEngines() {
        // The engine thread is shared by all instances: leave it free for the next test
        watchers.forEach { it.cancel() }
        engines.forEach { it.shutdown() }
        waitUntil { log.count { it.startsWith("destroy") } >= log.count { it == "init" } }
    }

    @Test
    fun dismissingInputReturnsEmptyStringAndReleasesEngine() {
        val engine = newEngine()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_INPUT))
        assertTrue(waitUntil { engine.state.value.activeDialog?.dialog is EngineDialog.Input })

        engine.submitCommand(EngineCommand.DismissDialog(engine.dialogId()))
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_SIMPLE))

        assertTrue("engine continues after dismiss: $log", waitUntil { "action$ACTION_SIMPLE" in log })
        assertEquals(listOf("init", "action0", "input=", "action1"), log.toList())
    }

    @Test
    fun answerToAPreviousDialogLeavesTheNextOneOpen() {
        val engine = newEngine()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_TWO_INPUTS))
        assertTrue(waitUntil { engine.inputPrompt() == "1" })
        val firstId = engine.dialogId()

        engine.submitCommand(EngineCommand.SubmitInput(firstId, "a"))
        assertTrue(waitUntil { engine.inputPrompt() == "2" })
        val secondId = engine.dialogId()
        assertNotEquals(firstId, secondId)

        // A late answer from the first dialog, e.g. its window being dismissed after the reply
        engine.submitCommand(EngineCommand.DismissDialog(firstId))
        engine.submitCommand(EngineCommand.SubmitInput(firstId, "stale"))
        assertEquals(secondId, engine.state.value.activeDialog?.id)

        engine.submitCommand(EngineCommand.SubmitInput(secondId, "b"))
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_SIMPLE))

        assertTrue("$log", waitUntil { "action$ACTION_SIMPLE" in log })
        assertEquals(listOf("init", "action4", "input=a", "input2=b", "action1"), log.toList())
    }

    @Test
    fun identicalDialogsInARowAreShownSeparately() {
        val engine = newEngine()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_TWO_MESSAGES))
        assertTrue(waitUntil { engine.state.value.activeDialog?.dialog is EngineDialog.Message })
        val firstId = engine.dialogId()

        engine.submitCommand(EngineCommand.DismissDialog(firstId))
        assertTrue(waitUntil { engine.state.value.activeDialog.let { it != null && it.id != firstId } })
        assertEquals(EngineDialog.Message("hi", isHtml = true), engine.state.value.activeDialog?.dialog)

        engine.submitCommand(EngineCommand.DismissDialog(engine.dialogId()))

        assertTrue("$log", waitUntil { "messagesDone" in log })
        assertNull(engine.state.value.activeDialog)
    }

    @Test
    fun dismissingMenuReturnsMinusOne() {
        val engine = newEngine()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_MENU))
        assertTrue(waitUntil { engine.state.value.activeDialog?.dialog is EngineDialog.Menu })

        engine.submitCommand(EngineCommand.DismissDialog(engine.dialogId()))

        assertTrue("$log", waitUntil { "menu=-1" in log })
    }

    @Test
    fun failedCommandIsReportedAndLoopContinues() {
        val engine = newEngine()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_FAILING))
        assertTrue("error shown: $log", waitUntil { engine.state.value.activeDialog?.dialog is EngineDialog.Error })
        assertEquals("native call failed", reported.single().message)

        engine.submitCommand(EngineCommand.DismissDialog(engine.dialogId()))
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_SIMPLE))

        assertTrue("engine loop still runs: $log", waitUntil { "action$ACTION_SIMPLE" in log })
    }

    @Test
    fun timerDoesNotTickWhilePaused() {
        val engine = newEngine()
        engine.onSetTimer(20)
        engine.onStateRefreshed("", "", LibUIConfig(), emptyList(), emptyList())
        assertTrue("timer runs", waitUntil { bridge.counterTicks.get() >= 3 })

        engine.setTimerPaused(true)
        Thread.sleep(60)
        val ticksWhenPaused = bridge.counterTicks.get()
        Thread.sleep(300)
        assertEquals(ticksWhenPaused, bridge.counterTicks.get())

        engine.setTimerPaused(false)
        assertTrue("timer resumes", waitUntil { bridge.counterTicks.get() >= ticksWhenPaused + 3 })
    }

    @Test
    fun shutdownWithOpenDialogDestroysEngineBeforeNextInit() {
        val first = newEngine()
        first.submitCommand(EngineCommand.ExecuteAction(ACTION_TWO_INPUTS))
        assertTrue(waitUntil { first.state.value.activeDialog?.dialog is EngineDialog.Input })

        first.shutdown()
        first.shutdown() // idempotent
        newEngine()

        assertTrue("$log", waitUntil { log.count { it == "init" } == 2 })
        // After shutdown the script's second INPUT returns at once instead of blocking the engine thread
        assertEquals(
            listOf("init", "action4", "input=", "input2=", "destroy@DefaultDispatcher", "init"),
            log.filter { it != "audioClosed" }
        )
        assertTrue("audioClosed" in log)
    }

    @Test
    fun shutdownDuringLongScriptWaitsForIt() {
        val first = newEngine()
        first.submitCommand(EngineCommand.ExecuteAction(ACTION_LONG_SCRIPT))
        assertTrue(waitUntil { "action$ACTION_LONG_SCRIPT" in log })

        first.shutdown()
        newEngine()

        assertTrue("$log", waitUntil { log.count { it == "init" } == 2 })
        val order = log.toList()
        val destroyIndex = order.indexOfFirst { it.startsWith("destroy") }
        assertTrue("$order", order.indexOf("longScriptDone") < destroyIndex)
        assertTrue("$order", destroyIndex < order.lastIndexOf("init"))
    }

    @Test
    fun newEngineReportsAPreviousGameThatDoesNotFinish() {
        val first = newEngine()
        first.submitCommand(EngineCommand.ExecuteAction(ACTION_BLOCKING))
        assertTrue(waitUntil { "action$ACTION_BLOCKING" in log })
        first.shutdown()

        val second = newEngine(releaseTimeout = 200.milliseconds)
        second.submitCommand(EngineCommand.LoadGame(VfsPath("/game.qsp")))

        assertTrue(
            "$log",
            waitUntil(1000) { second.state.value.activeDialog?.dialog == EngineDialog.PreviousGameRunning }
        )
        assertTrue(second.state.value is GameState.Idle)

        bridge.release.countDown()
        assertTrue("$log", waitUntil { log.any { it.startsWith("destroy") } })
        second.shutdown()
        newEngine()

        assertTrue("$log", waitUntil { log.count { it == "init" } == 2 })

        assertEquals(
            listOf("init", "action$ACTION_BLOCKING", "destroy@DefaultDispatcher", "init"),
            log.filter { it != "audioClosed" }
        )
    }

    @Test
    fun longScriptIsReportedAndPlayerInputIsNotQueuedBehindIt() {
        val engine = newEngine(thresholds = fastThresholds)
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_BLOCKING))

        assertTrue(waitUntil { engine.scriptState.value == ScriptState.BUSY })
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_SIMPLE))
        engine.submitCommand(EngineCommand.ExecuteString("tap"))
        assertTrue(waitUntil { engine.scriptState.value == ScriptState.RUNNING_LONG })

        bridge.release.countDown()
        assertTrue(waitUntil { engine.scriptState.value == ScriptState.IDLE })
        engine.submitCommand(EngineCommand.ExecuteString("after"))

        assertTrue("$log", waitUntil { "exec:after" in log })
        assertEquals(listOf("init", "action$ACTION_BLOCKING", "exec:after"), log.toList())
    }

    @Test
    fun waitingForThePlayerIsNotALongScript() {
        val engine = newEngine(thresholds = fastThresholds)
        val activity = engine.recordActivity()
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_INPUT))
        assertTrue(waitUntil { engine.state.value.activeDialog?.dialog is EngineDialog.Input })

        Thread.sleep(1200)
        engine.submitCommand(EngineCommand.SubmitInput(engine.dialogId(), "name"))

        assertTrue("$log", waitUntil { "input=name" in log })
        assertEquals(listOf(ScriptState.IDLE), activity.toList())
    }

    @Test
    fun shortScriptIsNotReported() {
        val engine = newEngine()
        val activity = engine.recordActivity()

        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_LONG_SCRIPT))
        engine.submitCommand(EngineCommand.ExecuteAction(ACTION_SIMPLE))

        assertTrue("$log", waitUntil { "action$ACTION_SIMPLE" in log })
        assertEquals(listOf(ScriptState.IDLE), activity.toList())
    }

    @Test
    fun loadedSaveIsInPlaceForTheNextCommand() {
        val calls = callsAfterBusyEngine(
            EngineCommand.LoadSave(VfsPath("/game.sav")),
            EngineCommand.ExecuteString("check"),
            lastCall = "exec:check"
        )

        assertEquals(listOf("loadSave", "exec:check"), calls)
    }

    @Test
    fun loadedGameIsStartedBeforeTheNextCommand() {
        val calls = callsAfterBusyEngine(
            EngineCommand.LoadGame(VfsPath("/game.qsp")),
            EngineCommand.ExecuteAction(ACTION_SIMPLE),
            lastCall = "action$ACTION_SIMPLE"
        )

        assertEquals(listOf("loadGame", "restart", "action$ACTION_SIMPLE"), calls)
    }

    @Test
    fun gameIsSavedBeforeTheNextCommand() {
        val calls = callsAfterBusyEngine(
            EngineCommand.SaveGame(VfsPath("/game.sav")),
            EngineCommand.ExecuteAction(ACTION_SIMPLE),
            lastCall = "action$ACTION_SIMPLE"
        )

        assertEquals(listOf("saveGame", "action$ACTION_SIMPLE"), calls)
    }

    @Test
    fun gameIsRestartedBeforeTheNextCommand() {
        val calls = callsAfterBusyEngine(
            EngineCommand.RestartGame,
            EngineCommand.ExecuteString("check"),
            lastCall = "exec:check"
        )

        assertEquals(listOf("restart", "exec:check"), calls)
    }
}
