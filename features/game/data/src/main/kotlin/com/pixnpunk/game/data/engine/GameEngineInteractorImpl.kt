package com.pixnpunk.game.data.engine

import com.pixnpunk.game.data.engine.jni.NativeEngineBridge
import com.pixnpunk.game.data.engine.jni.NativeEngineListener
import com.pixnpunk.game.data.model.RawItem
import com.pixnpunk.game.data.vfs.FileSystemProvider
import com.pixnpunk.game.domain.model.ActiveDialog
import com.pixnpunk.game.domain.model.EngineDialog
import com.pixnpunk.game.domain.model.GameId
import com.pixnpunk.game.domain.model.GameState
import com.pixnpunk.game.domain.model.InteractableItem
import com.pixnpunk.game.domain.model.LibUIConfig
import com.pixnpunk.game.domain.model.ScriptState
import com.pixnpunk.game.domain.model.VfsPath
import com.pixnpunk.game.domain.model.WindowType
import com.pixnpunk.game.domain.repository.AudioPlayerInteractor
import com.pixnpunk.game.domain.repository.EngineCommand
import com.pixnpunk.game.domain.repository.GameEngineInteractor
import com.pixnpunk.logger.AppLogger
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class GameEngineInteractorImpl(
    bridgeProvider: Lazy<NativeEngineBridge>,
    private val vfsProvider: FileSystemProvider,
    private val audioService: AudioPlayerInteractor,
    private val logger: AppLogger,
    private val engineReleaseTimeout: Duration = 5.seconds,
    private val scriptThresholds: ScriptThresholds = ScriptThresholds()
) : GameEngineInteractor, NativeEngineListener {

    private val bridge by bridgeProvider

    private val engineScope = CoroutineScope(
        engineDispatcher
                + SupervisorJob()
                + CoroutineExceptionHandler { _, e -> reportFailure(e) }
    )

    private val commandChannel = Channel<EngineCommand>(Channel.UNLIMITED)

    private val _state = MutableStateFlow<GameState>(GameState.Idle())
    override val state = _state.asStateFlow()

    private val _scriptState = MutableStateFlow(ScriptState.IDLE)
    override val scriptState = _scriptState.asStateFlow()

    private val isUiBlocked = atomic(false)
    private val isShutdown = atomic(false)
    private val isInitialized = atomic(false)
    private val releaseJob = atomic<Job?>(null)
    private val isTimerPaused = atomic(false)
    private val counterIntervalMs = atomic(500L)

    private val pendingDialog = atomic<PendingDialog?>(null)
    private val lastDialogId = atomic(0L)
    private val busySince = atomic<TimeMark?>(null)

    private val EngineCommand.isPlayerInput: Boolean
        get() = this is EngineCommand.ExecuteAction ||
                this is EngineCommand.SelectObject ||
                this is EngineCommand.ExecuteString ||
                this is EngineCommand.SubmitInputArea

    private companion object {
        val engineDispatcher = Dispatchers.IO.limitedParallelism(1)
        val WATCHDOG_PERIOD = 250.milliseconds
    }

    data class ScriptThresholds(
        val busy: Duration = 1500.milliseconds,
        val runningLong: Duration = 10.seconds
    )

    private sealed interface DialogResult {
        data object Dismissed : DialogResult
        data class Input(val text: String) : DialogResult
        data class MenuItem(val index: Int) : DialogResult
    }

    private class PendingDialog(
        val id: Long,
        val result: CompletableDeferred<DialogResult> = CompletableDeferred()
    )

    init {
        engineScope.launch(Dispatchers.Default) {
            if (!awaitEngineThread()) {
                _state.value = GameState.Idle(newDialog(EngineDialog.PreviousGameRunning))
                return@launch
            }

            withContext(engineDispatcher) {
                bridge.setListener(this@GameEngineInteractorImpl)
                bridge.initializeEngine()
                isInitialized.value = true
            }

            startActorLoop()
            startGameLoopTimer()
            startScriptWatchdog()
        }
    }

    private fun startStopwatch() {
        busySince.value = TimeSource.Monotonic.markNow()
    }

    private fun stopStopwatch() {
        busySince.value = null
        _scriptState.value = ScriptState.IDLE
    }

    private inline fun tracked(block: () -> Unit) {
        startStopwatch()
        try {
            block()
        } finally {
            stopStopwatch()
        }
    }

    private fun startScriptWatchdog() =
        engineScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(WATCHDOG_PERIOD)

                val since = busySince.value
                val elapsed = since?.elapsedNow() ?: Duration.ZERO

                if (busySince.value === since) {
                    _scriptState.value = when {
                        elapsed >= scriptThresholds.runningLong -> ScriptState.RUNNING_LONG
                        elapsed >= scriptThresholds.busy -> ScriptState.BUSY
                        else -> ScriptState.IDLE
                    }
                }
            }
        }

    private suspend fun awaitEngineThread(): Boolean =
        CompletableDeferred<Unit>().let {
            engineScope.launch { it.complete(Unit) }
            withTimeoutOrNull(engineReleaseTimeout) { it.await() } != null
        }

    override fun shutdown() {
        if (!isShutdown.compareAndSet(expect = false, update = true)) return

        commandChannel.close()
        pendingDialog.getAndSet(null)?.result?.complete(DialogResult.Dismissed)
        engineScope.cancel()
        audioService.closeAllFiles()

        releaseJob.value = CoroutineScope(engineDispatcher).launch {
            if (isInitialized.value) bridge.destroyEngine()
        }
    }

    internal suspend fun awaitRelease() {
        releaseJob.value?.join()
    }

    private fun startActorLoop() = engineScope.launch {
        for (command in commandChannel) {
            runGuarded { tracked { processCommand(command) } }
        }
    }

    private fun startGameLoopTimer() = engineScope.launch {
        while (isActive) {
            val delayMs = counterIntervalMs.value
            if (delayMs <= 0) {
                delay(100.milliseconds)
            } else {
                delay(delayMs.milliseconds)
                if (_state.value is GameState.Running && !isUiBlocked.value && !isTimerPaused.value) {
                    runGuarded { tracked { bridge.executeCounter() } }
                }
            }
        }
    }

    override fun setTimerPaused(isPaused: Boolean) {
        isTimerPaused.value = isPaused
    }

    override fun onSetTimer(msecs: Int) {
        counterIntervalMs.value = msecs.toLong()
    }

    override fun submitCommand(command: EngineCommand) {
        when (command) {
            is EngineCommand.SubmitInput ->
                completeDialog(command.dialogId, DialogResult.Input(command.text))

            is EngineCommand.SelectMenuItem ->
                completeDialog(command.dialogId, DialogResult.MenuItem(command.index))

            is EngineCommand.DismissDialog ->
                completeDialog(command.dialogId, DialogResult.Dismissed)

            else ->
                if (!command.isPlayerInput || _scriptState.value == ScriptState.IDLE) {
                    commandChannel.trySend(command)
                }
        }
    }

    private suspend fun processCommand(command: EngineCommand) {
        when (command) {
            is EngineCommand.ExecuteAction -> bridge.executeAction(command.index)
            is EngineCommand.ExecuteString -> bridge.executeString(command.input)
            is EngineCommand.SelectObject -> bridge.selectObject(command.index)
            is EngineCommand.SubmitInputArea -> bridge.onInputAreaClicked(command.text)

            is EngineCommand.RestartGame -> {
                _state.value = GameState.Loading()
                audioService.closeAllFiles()

                bridge.restartGame()
            }

            is EngineCommand.LoadGame -> {
                val file = vfsProvider.resolve(command.file) ?: return
                val unResolveDir = command.dir
                val dir =
                    if (unResolveDir == null) {
                        null
                    } else {
                        vfsProvider.resolve(unResolveDir) ?: return
                    }

                _state.value = GameState.Loading()
                audioService.closeAllFiles()

                if (dir != null) {
                    vfsProvider.setGameRoot(dir.uriPath)
                } else {
                    vfsProvider.setGameRoot(file.uriPath)
                }

                val isLoaded = bridge.loadGame(file, isGame = true)
                if (isLoaded) {
                    bridge.restartGame()
                } else {
                    _state.value = GameState.Idle()
                    onError("Failed to load game!")
                }
            }

            is EngineCommand.SaveGame -> {
                val saveFile = vfsProvider.resolve(command.path) ?: return

                bridge.saveGameState(saveFile)
            }

            is EngineCommand.LoadSave -> {
                val saveFile = vfsProvider.resolve(command.path) ?: return

                bridge.loadGameState(saveFile)
                bridge.executeCounter()
            }

            else -> Unit
        }
    }

    override fun onStateRefreshed(
        mainDesc: String,
        varsDesc: String,
        uiConfig: LibUIConfig,
        actions: List<RawItem>,
        objects: List<RawItem>
    ) {
        _state.update { current ->
            val currentRunning = current as? GameState.Running

            GameState.Running(
                gameId = currentRunning?.gameId ?: GameId(1),
                mainDescription = mainDesc,
                varsDescription = varsDesc,
                uiConfig = uiConfig,
                actions = actions.map { InteractableItem(it.text, resolveVfs(it.imagePath)) },
                objects = objects.map { InteractableItem(it.text, resolveVfs(it.imagePath)) },
                activeDialog = currentRunning?.activeDialog,
                activeWindows =
                    currentRunning?.activeWindows ?: setOf(
                        WindowType.MAIN, WindowType.INPUT, WindowType.ACTS
                    )
            )
        }
    }

    private fun newDialog(dialog: EngineDialog) =
        ActiveDialog(id = lastDialogId.incrementAndGet(), dialog = dialog)

    private fun updateDialogState(transform: (ActiveDialog?) -> ActiveDialog?) {
        _state.update { current ->
            val dialog = transform(current.activeDialog)
            when (current) {
                is GameState.Idle -> current.copy(activeDialog = dialog)
                is GameState.Loading -> current.copy(activeDialog = dialog)
                is GameState.Running -> current.copy(activeDialog = dialog)
            }
        }
    }

    private inline fun runGuarded(block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportFailure(e)
        }
    }

    private fun reportFailure(e: Throwable) {
        logger.recordNonFatalException(e)
        if (!isShutdown.value) {
            updateDialogState {
                newDialog(EngineDialog.Error(e.message ?: e::class.java.simpleName))
            }
        }
    }

    private fun completeDialog(dialogId: Long, result: DialogResult) {
        updateDialogState { current -> current.takeUnless { it?.id == dialogId } }

        val pending = pendingDialog.value ?: return
        if (pending.id == dialogId && pendingDialog.compareAndSet(pending, null)) {
            pending.result.complete(result)
        }
    }

    private fun awaitDialog(dialog: EngineDialog): DialogResult =
        runBlocking {
            isUiBlocked.value = true
            val active = newDialog(dialog)
            val pending = PendingDialog(active.id)
            pendingDialog.value = pending

            if (isShutdown.value) {
                isUiBlocked.value = false
                return@runBlocking DialogResult.Dismissed
            }

            updateDialogState { active }

            val isTracked = busySince.value != null
            stopStopwatch()
            val result = pending.result.await()
            if (isTracked) startStopwatch()
            isUiBlocked.value = false
            result
        }

    private fun showBlockingDialog(dialog: EngineDialog) {
        awaitDialog(dialog)
    }

    override fun onError(details: String) = showBlockingDialog(EngineDialog.Error(details))

    override fun onShowMessage(text: String, isHtml: Boolean) =
        showBlockingDialog(EngineDialog.Message(text, isHtml))

    override fun onShowImage(path: String): Unit = showBlockingDialog(
        EngineDialog.Picture(resolveVfs(path) ?: return)
    )

    override fun onInputBox(prompt: String): String =
        when (val result = awaitDialog(EngineDialog.Input(prompt))) {
            is DialogResult.Input -> result.text
            else -> ""
        }

    override fun onShowMenu(items: List<RawItem>): Int {
        val menu = EngineDialog.Menu(
            items.map {
                InteractableItem(it.text, resolveVfs(it.imagePath))
            }
        )
        return when (val result = awaitDialog(menu)) {
            is DialogResult.MenuItem -> result.index
            else -> -1
        }
    }

    override fun onShowWindow(type: WindowType, isVisible: Boolean) {
        _state.update { current ->
            if (current !is GameState.Running) return@update current

            val newWindows = if (isVisible) {
                current.activeWindows + type
            } else {
                current.activeWindows - type
            }

            current.copy(activeWindows = newWindows)
        }
    }

    override fun onOpenGame(
        path: String,
        isGame: Boolean
    ) = runBlocking {
        val file = if (isGame) {
            vfsProvider.resolve(VfsPath(path))
        } else {
            vfsProvider.resolveRelative(path)
        }

        if (file == null) {
            onError("File not found: $path")
            return@runBlocking
        }

        if (!isGame) {
            val isLoaded = bridge.loadGame(file, isGame = false)
            if (!isLoaded) {
                onError("Failed to load extension: $path")
            }
        } else {
            _state.value = GameState.Loading()
            audioService.closeAllFiles()
            vfsProvider.setGameRoot(file.uriPath)

            val isLoaded = bridge.loadGame(file, isGame = true)
            if (isLoaded) {
                bridge.restartGame()
            } else {
                _state.value = GameState.Idle()
                onError("Failed to load game: $path")
            }
        }
    }

    override fun onSaveGame(
        path: String
    ) = runBlocking {
        bridge.saveGameState(
            vfsProvider.resolveRelative(path) ?: return@runBlocking
        )
    }

    override fun onLoadSave(
        path: String
    ) = runBlocking {
        bridge.loadGameState(
            vfsProvider.resolveRelative(path) ?: return@runBlocking
        )
    }

    override fun onCloseAudio(path: String?) {
        if (path.isNullOrBlank()) {
            audioService.closeAllFiles()
        } else {
            resolveVfs(path)?.let { audioService.closeFile(it.value) }
        }
    }

    override fun onCheckAudioPlaying(path: String): Boolean {
        val vfsPath = resolveVfs(path) ?: return false
        return audioService.isPlayingFile(vfsPath.value)
    }

    override fun onPlayAudio(path: String, volume: Int) {
        if (isShutdown.value) return
        resolveVfs(path)?.let { audioService.playFile(it.value, volume) }
    }

    private fun resolveVfs(rawPath: String): VfsPath? {
        if (rawPath.isBlank()) return null
        return vfsProvider.resolveRelative(rawPath)?.uriPath
    }
}
