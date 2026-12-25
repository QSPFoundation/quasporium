package com.pixnpunk.game.presentation

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.ContextCompat
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.child
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.router.slot.navigate
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.coroutines.coroutineScope
import com.arkivanov.essenty.lifecycle.doOnCreate
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.doOnStop
import com.pixnpunk.common.PathUtil.normalizeContentPath
import com.pixnpunk.common.makeLinkPrompt
import com.pixnpunk.dialogs.presentation.DialogsComponent
import com.pixnpunk.dialogs.presentation.DialogsConfig
import com.pixnpunk.dialogs.presentation.DialogsState
import com.pixnpunk.dialogs.presentation.RealDialogsComponent
import com.pixnpunk.dto.InputState
import com.pixnpunk.dto.LibSaveItem
import com.pixnpunk.dto.OutputState
import com.pixnpunk.dto.OutputStateValue
import com.pixnpunk.dto.SettingsEntity
import com.pixnpunk.extra.presentation.RealExtraComponent
import com.pixnpunk.game.domain.model.ActiveDialog
import com.pixnpunk.game.domain.model.EngineDialog
import com.pixnpunk.game.domain.model.GameId
import com.pixnpunk.game.domain.model.GameState
import com.pixnpunk.game.domain.model.InteractableItem
import com.pixnpunk.game.domain.model.LibTypeDialog
import com.pixnpunk.game.domain.model.LibUIConfig
import com.pixnpunk.game.domain.model.ScriptState
import com.pixnpunk.game.domain.model.VfsPath
import com.pixnpunk.game.domain.model.WindowType
import com.pixnpunk.game.domain.repository.AudioPlayerInteractor
import com.pixnpunk.game.domain.repository.EngineCommand
import com.pixnpunk.game.domain.repository.GameEngineInteractor
import com.pixnpunk.game.domain.repository.SaveGameInteractor
import com.pixnpunk.game.presentation.model.BadgesHashes
import com.pixnpunk.game.presentation.model.BadgesState
import com.pixnpunk.game.presentation.model.GameUIState
import com.pixnpunk.main.presentation.MainComponent
import com.pixnpunk.main.presentation.RealMainComponent
import com.pixnpunk.`object`.presentation.RealObjectComponent
import com.pixnpunk.settings.domain.repository.SettingsRepository
import com.pixnpunk.storage.DirUtil.isGameDirIsInternal
import com.pixnpunk.storage.StoragePathUtil.getImageUriFromPath
import com.pixnpunk.ui.ViewUtil.loadCustomFontFamily
import com.pixnpunk.webview.presentation.RealWebViewComponent
import com.pixnpunk.webview.presentation.WebViewComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.serializer
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

class RealGameComponent(
    private val componentContext: ComponentContext,
    private val gameId: Long = -1L,
    private val gameTitle: String = "Title",
    private val gameDirUriBox: String = "",
    private val gameFileUriBox: String = "",
    private val gameSaveUriBox: String = ""
) : ComponentContext by componentContext, GameComponent, KoinComponent {

    private val componentScope = coroutineScope()

    internal val audioPlayer: AudioPlayerInteractor = get()
    private val settingsRepository: SettingsRepository = get { parametersOf(gameId) }
    private val engineInteractor: GameEngineInteractor by inject {
        parametersOf(settingsRepository.settingsFlow.value.nativeLib)
    }
    private val saveGameInteractor: SaveGameInteractor by inject { parametersOf(engineInteractor) }

    override val settingsState: StateFlow<SettingsEntity> = settingsRepository.settingsFlow

    override val customFontFamily: StateFlow<FontFamily?> =
        settingsState
            .customFont(::loadCustomFontFamily)
            .flowOn(Dispatchers.IO)
            .stateIn(componentScope, SharingStarted.Eagerly, null)

    override val engineState: StateFlow<GameState> = engineInteractor.state
    override val scriptState: StateFlow<ScriptState> = engineInteractor.scriptState

    private val _uiState = MutableStateFlow(
        GameUIState(
            gameId = GameId(gameId),
            gameTitle = gameTitle,
            gameDirUriBox = VfsPath(gameDirUriBox),
            gameFileUriBox = VfsPath(gameFileUriBox)
        )
    )
    override val model: StateFlow<GameUIState> = _uiState.asStateFlow()

    private val lastHashes = MutableStateFlow(BadgesHashes())
    override val badgesState: StateFlow<BadgesState> = combine(
        engineState.filterIsInstance<GameState.Running>(),
        lastHashes
    ) { engine, hashes ->
        BadgesState(
            hasNewMain = engine.mainDescription.hashCode() != hashes.mainHash,
            hasNewActions = engine.actions.hashCode() != hashes.actionsHash,
            hasNewExtra = engine.varsDescription.hashCode() != hashes.extraHash,
            hasNewObjects = engine.objects.hashCode() != hashes.objectsHash
        )
    }.stateIn(
        componentScope,
        SharingStarted.Eagerly,
        BadgesState()
    )

    private val _events = Channel<GameEvent>(Channel.BUFFERED)
    override val events: Flow<GameEvent> = _events.receiveAsFlow()

    private val isRestoredAfterProcessDeath =
        stateKeeper.consume(KEY_SESSION, Boolean.serializer()) == true

    private val dialogNavigation = SlotNavigation<DialogsConfig>()
    private val extraNavigation = SlotNavigation<Unit>()
    private val objectNavigation = SlotNavigation<Unit>()

    override val dialogSlot: Value<ChildSlot<*, DialogsComponent>> =
        childSlot(
            source = dialogNavigation,
            serializer = null
        ) { config, context ->
            var isAnswered = false
            val dialogId = config.engineDialogId
            RealDialogsComponent(
                componentContext = context,
                settingsEntity = settingsState.value,
                dialogsConfig = config,
                messageWebView = if (config.isWebPage) messageWebView(context, config.outputValue) else null,
                onCleanError = ::onCleanError,
                inputValue = {
                    isAnswered = true
                    onInputValue(it, dialogId)
                },
                confirmMessage = {
                    isAnswered = true
                    onConfirmMessage(it, dialogId)
                },
                declineMessage = {
                    isAnswered = true
                    onDeclineMessage(it)
                },
                onDismissed = {
                    if (!isAnswered && dialogId != null) {
                        engineInteractor.submitCommand(EngineCommand.DismissDialog(dialogId))
                    }
                    dialogNavigation.navigate { current ->
                        if (current != config) current
                        else if (dialogId == null) engineState.value.activeDialog?.let(::engineDialogConfig)
                        else null
                    }
                }
            )
        }

    override val extraSlot: Value<ChildSlot<*, RealExtraComponent>> =
        childSlot(
            key = "ExtraChildStack",
            source = extraNavigation,
            serializer = serializer(),
            handleBackButton = true
        ) { _, ctx ->
            RealExtraComponent(
                componentContext = ctx,
                engineInteractor = engineInteractor,
                settingsState = settingsState,
                gameDirUriBox = gameDirUriBox,
                onExecValue = ::onExecValue,
                onOpenLink = ::onOpenLink,
                onOpenImage = ::onOpenImage
            )
        }

    override val objectSlot: Value<ChildSlot<*, RealObjectComponent>> =
        childSlot(
            key = "ObjectChildStack",
            source = objectNavigation,
            serializer = serializer(),
            handleBackButton = true
        ) { _, ctx ->
            RealObjectComponent(
                componentContext = ctx,
                engineInteractor = engineInteractor,
                settingsState = settingsState
            )
        }

    override val mainComponent: MainComponent = RealMainComponent(
        componentContext = childContext("MainComponent"),
        engineInteractor = engineInteractor,
        settingsState = settingsState,
        gameDirUriBox = gameDirUriBox,
        onExecValue = ::onExecValue,
        onOpenLink = ::onOpenLink,
        onOpenImage = ::onOpenImage
    )

    private companion object {
        const val KEY_SESSION = "GameSession"
    }

    init {
        stateKeeper.register(KEY_SESSION, Boolean.serializer()) { true }

        lifecycle.doOnCreate {
            if (engineState.value is GameState.Idle) {
                engineInteractor.submitCommand(
                    EngineCommand.LoadGame(
                        VfsPath(gameFileUriBox),
                        VfsPath(gameDirUriBox)
                    )
                )
                componentScope.launch {
                    val autosave = if (isRestoredAfterProcessDeath) {
                        saveGameInteractor.findAutosave(_uiState.value.gameFileUriBox)
                    } else {
                        null
                    }
                    val save = autosave ?: gameSaveUriBox.takeIf { it.isNotBlank() }?.let(::VfsPath)
                    if (save != null) {
                        engineInteractor.submitCommand(EngineCommand.LoadSave(save))
                    }
                }
            }
        }

        lifecycle.doOnStop {
            if (_uiState.value.isFinishRequested) return@doOnStop
            val running = engineState.value as? GameState.Running ?: return@doOnStop
            if (running.uiConfig.isNoSave) return@doOnStop

            componentScope.launch { saveGameInteractor.autosave(VfsPath(gameFileUriBox)) }
        }

        lifecycle.doOnDestroy {
            engineInteractor.shutdown()
            settingsRepository.cancel()
        }

        settingsState
            .onEach { settings ->
                _uiState.update {
                    it.copy(
                        isExecutorEnabled = settings.isUseExecString
                    )
                }
            }
            .launchIn(componentScope)

        settingsState
            .applySoundSetting(audioPlayer)
            .launchIn(componentScope)

        engineState
            .filterIsInstance<GameState.Running>()
            .onEach { state ->
                _uiState.update { current ->
                    current.copy(
                        isSaveDisable = state.uiConfig.isNoSave,
                        isObjectsEnabled = state.activeWindows.contains(WindowType.OBJS),
                        isExtraEnabled = state.activeWindows.contains(WindowType.VARS),
                        isInputEnabled = state.activeWindows.contains(WindowType.INPUT)
                    )
                }
            }
            .launchIn(componentScope)

        engineState
            .map { it.activeDialog }
            .distinctUntilChanged()
            .onEach { active ->
                if (active == null) {
                    dialogNavigation.navigate { current ->
                        current.takeUnless { it?.engineDialogId != null }
                    }
                } else {
                    dialogNavigation.activate(engineDialogConfig(active))
                }
            }
            .launchIn(componentScope)
    }

    private fun string(@StringRes id: Int, vararg args: Any): String =
        ContextCompat.getContextForLanguage(get<Context>()).getString(id, *args)

    internal fun setGameVisible(isVisible: Boolean) = engineInteractor.setTimerPaused(!isVisible)

    private suspend fun isGameDirInternal(): Boolean =
        withContext(Dispatchers.IO) { isGameDirIsInternal(gameDirUriBox) }

    override fun doSaveFile() {
        componentScope.launch {
            if (!isGameDirInternal()) {
                _uiState.update { it.copy(isUserChooseSave = true) }
            } else {
                val savesCount =
                    saveGameInteractor.getSavesCount(gameId)
                doShowDialog(
                    inputString = string(R.string.game_default_save_name, savesCount + 1),
                    dialogState = LibTypeDialog.DIALOG_SAVEGAME
                )
            }
        }
    }

    override fun doLoadFile() {
        componentScope.launch {
            if (!isGameDirInternal()) {
                _uiState.update { it.copy(isUserChooseLoad = true) }
            } else {
                saveGameInteractor.getAllSaves(gameId).let {
                    if (it.isEmpty()) {
                        _events.send(GameEvent.ShowSnackbar(R.string.game_no_saves))
                    } else {
                        doShowDialog(it)
                    }
                }
            }
        }
    }

    override fun onSaveFilePicked(path: VfsPath?) {
        _uiState.update { it.copy(isUserChooseSave = false) }
        if (path != null) {
            engineInteractor.submitCommand(EngineCommand.SaveGame(path))
        }
    }

    override fun onLoadFilePicked(path: VfsPath?) {
        _uiState.update { it.copy(isUserChooseLoad = false) }
        if (path != null) {
            engineInteractor.submitCommand(EngineCommand.LoadSave(path))
        }
    }

    private fun dialogConfig(
        dialogState: LibTypeDialog,
        inputString: String = "",
        inputListItems: List<InteractableItem> = emptyList(),
    ): DialogsConfig =
        when (dialogState) {
            LibTypeDialog.DIALOG_SAVEGAME ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_INPUT_VALUE,
                    inputState = InputState.INPUT_SAVE_NAME,
                    initialValue = inputString
                )

            LibTypeDialog.DIALOG_MESSAGE,
            LibTypeDialog.DIALOG_ERROR ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                    outputState = OutputState.OUTPUT_SIMPLE_MSG,
                    outputValue = inputString
                )

            LibTypeDialog.DIALOG_INPUT_BOX,
            LibTypeDialog.DIALOG_INPUT_AREA,
            LibTypeDialog.DIALOG_INPUT_EXEC ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_INPUT_VALUE,
                    inputState =
                        when (dialogState) {
                            LibTypeDialog.DIALOG_INPUT_BOX -> InputState.INPUT_WITH_MESSAGE_BOX
                            LibTypeDialog.DIALOG_INPUT_AREA -> InputState.INPUT_WITH_MESSAGE_AREA
                            else -> InputState.INPUT_WITH_MESSAGE_EXEC
                        },
                    supportValue = inputString
                )

            LibTypeDialog.DIALOG_PICTURE ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                    outputState = OutputState.OUTPUT_IMAGE,
                    outputValue = inputString
                )

            LibTypeDialog.DIALOG_MENU ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                    outputState = OutputState.OUTPUT_LIST_MENU,
                    menuItems = inputListItems
                )
        }

    private fun messageWebView(context: ComponentContext, message: String): WebViewComponent =
        RealWebViewComponent(
            componentContext = context.childContext("MessageWebViewComponent"),
            htmlContentFlow = flowOf(message),
            settingsStateFlow = settingsState,
            engineSettingsStateFlow =
                engineState.map { state ->
                    ((state as? GameState.Running)?.uiConfig ?: LibUIConfig())
                        .copy(isUseHtml = true, backImage = "")
                }.distinctUntilChanged(),
            isMessage = true,
            gameDirUriBox = gameDirUriBox,
            onExecValue = ::onExecValue,
            onOpenLink = ::onOpenLink,
            onOpenImage = ::onOpenImage
        )

    private fun engineDialogConfig(active: ActiveDialog): DialogsConfig =
        when (val dialog = active.dialog) {
            is EngineDialog.Message ->
                dialogConfig(LibTypeDialog.DIALOG_MESSAGE, dialog.text)
                    .copy(
                        isPlainText = !dialog.isHtml,
                        isWebPage = dialog.isHtml && dialog.text.needsWebView()
                    )
            is EngineDialog.Input -> dialogConfig(LibTypeDialog.DIALOG_INPUT_BOX, dialog.prompt)
            is EngineDialog.Picture -> dialogConfig(LibTypeDialog.DIALOG_PICTURE, dialog.imagePath.value)
            is EngineDialog.Error -> dialogConfig(LibTypeDialog.DIALOG_ERROR, dialog.details)
            is EngineDialog.Menu -> dialogConfig(LibTypeDialog.DIALOG_MENU, inputListItems = dialog.items)
            EngineDialog.PreviousGameRunning ->
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                    outputState = OutputState.OUTPUT_ENGINE_BUSY,
                    outputValue = string(R.string.game_previous_still_finishing)
                )
        }.copy(engineDialogId = active.id)

    private fun onConfirmMessage(value: OutputStateValue, dialogId: Long?) {
        when (value.state) {
            OutputState.OUTPUT_RESTART_GAME ->
                engineInteractor.submitCommand(EngineCommand.RestartGame)

            OutputState.OUTPUT_LIST_MENU ->
                if (dialogId != null) {
                    engineInteractor.submitCommand(
                        EngineCommand.SelectMenuItem(dialogId, value.menuIndex)
                    )
                }

            OutputState.OUTPUT_LIST_SAVES ->
                engineInteractor.submitCommand(EngineCommand.LoadSave(VfsPath(value.selFileBox)))

            OutputState.OUTPUT_SIMPLE_MSG ->
                if (dialogId != null) {
                    engineInteractor.submitCommand(EngineCommand.DismissDialog(dialogId))
                }

            OutputState.OUTPUT_ENGINE_BUSY ->
                _uiState.update { it.copy(isAppRestartRequested = true) }

            OutputState.OUTPUT_OPEN_LINK -> {
                val url =
                    dialogSlot.child?.instance?.dialogsConfig?.link ?: return

                if (value.isChecked) {
                    componentScope.launch {
                        settingsRepository.toggleLinkConfirm(
                            isEnabled = false
                        )
                    }
                }

                _events.trySend(GameEvent.OpenLink(url))
            }

            else -> {}
        }
    }

    private fun onDeclineMessage(value: OutputStateValue) {
        if (value.state == OutputState.OUTPUT_ENGINE_BUSY) {
            _uiState.update { it.copy(isFinishRequested = true) }
        }
    }

    private fun onInputValue(msg: Pair<InputState, String>, dialogId: Long?) {
        val (state, inputString) = msg
        when (state) {
            InputState.INPUT_WITH_MESSAGE_AREA ->
                engineInteractor.submitCommand(EngineCommand.SubmitInputArea(inputString))

            InputState.INPUT_WITH_MESSAGE_BOX ->
                if (dialogId != null) {
                    engineInteractor.submitCommand(EngineCommand.SubmitInput(dialogId, inputString))
                }

            InputState.INPUT_SAVE_NAME ->
                componentScope.launch {
                    saveGameInteractor.createAndSaveSlot(
                        gameId,
                        inputString,
                        _uiState.value.gameDirUriBox
                    )

                    _events.send(GameEvent.ShowSnackbar(R.string.game_saved))
                }

            else -> engineInteractor.submitCommand(EngineCommand.ExecuteString(inputString))
        }
    }

    private fun onExecValue(inputString: String) =
        engineInteractor.submitCommand(EngineCommand.ExecuteString(inputString))

    private fun onOpenImage(path: String) =
        componentScope.launch {
            val uri = withContext(Dispatchers.IO) {
                path.normalizeContentPath().getImageUriFromPath(
                    context = get(),
                    rootDirUriBox = gameDirUriBox
                )
            }
            if (uri != Uri.EMPTY) {
                doShowDialog(
                    dialogState = LibTypeDialog.DIALOG_PICTURE,
                    inputString = uri.toString()
                )
            }
        }

    private fun onOpenLink(url: String) =
        if (!settingsState.value.isLinkConfirmEnabled) {
            _events.trySend(GameEvent.OpenLink(url))
        } else {
            dialogNavigation.activate(
                DialogsConfig(
                    dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                    outputState = OutputState.OUTPUT_OPEN_LINK,
                    outputValue = url.makeLinkPrompt(),
                    link = url
                )
            )
        }

    private fun onCleanError() {
        val oldConfig = dialogSlot.child?.configuration as DialogsConfig
        dialogNavigation.activate(
            configuration = oldConfig.copy(
                isError = false,
                supportErrorValue = ""
            )
        )
    }

    override fun doShowDialog() {
        val currentState = _uiState.value
        dialogNavigation.activate(
            when {
                currentState.isInputEnabled ->
                    DialogsConfig(
                        dialogsState = DialogsState.DIALOG_INPUT_VALUE,
                        inputState = InputState.INPUT_WITH_MESSAGE_AREA
                    )

                currentState.isExecutorEnabled ->
                    DialogsConfig(
                        dialogsState = DialogsState.DIALOG_INPUT_VALUE,
                        inputState = InputState.INPUT_WITH_MESSAGE_EXEC
                    )

                else -> return
            }
        )
    }

    override fun doShowDialog(
        listSaves: List<LibSaveItem>
    ) = dialogNavigation.activate(
        configuration = DialogsConfig(
            dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
            outputState = OutputState.OUTPUT_LIST_SAVES,
            saveItems = listSaves
        )
    )

    override fun doShowDialog(
        dialogState: LibTypeDialog,
        inputString: String,
        inputListItems: List<InteractableItem>
    ) = dialogNavigation.activate(dialogConfig(dialogState, inputString, inputListItems))

    override fun stateSwitchExtraSlot() {
        extraNavigation.dismiss()
        objectNavigation.dismiss()
        extraNavigation.activate(Unit)
    }

    override fun stateSwitchObjectSlot() {
        extraNavigation.dismiss()
        objectNavigation.dismiss()
        objectNavigation.activate(Unit)
    }

    override fun clearAllSlot() {
        extraNavigation.dismiss()
        objectNavigation.dismiss()
    }

    override fun cleanMainUpdates() {
        val currentEngine = engineState.value as? GameState.Running ?: return
        lastHashes.update { it.copy(mainHash = currentEngine.mainDescription.hashCode()) }
    }

    override fun cleanActionsUpdates() {
        val currentEngine = engineState.value as? GameState.Running ?: return
        lastHashes.update { it.copy(actionsHash = currentEngine.actions.hashCode()) }
    }

    override fun cleanExtraUpdates() {
        val currentEngine = engineState.value as? GameState.Running ?: return
        lastHashes.update { it.copy(extraHash = currentEngine.varsDescription.hashCode()) }
    }

    override fun cleanObjectsUpdates() {
        val currentEngine = engineState.value as? GameState.Running ?: return
        lastHashes.update { it.copy(objectsHash = currentEngine.objects.hashCode()) }
    }

    override fun doRestartGame() {
        dialogNavigation.activate(
            configuration = DialogsConfig(
                dialogsState = DialogsState.DIALOG_OUTPUT_VALUE,
                outputState = OutputState.OUTPUT_RESTART_GAME,
                outputValue = string(R.string.game_restart_confirm)
            )
        )
    }

    override fun doRestartApp() = _uiState.update { it.copy(isAppRestartRequested = true) }

    override fun doFinishGame() {
        engineInteractor.shutdown()
        componentScope.launch { saveGameInteractor.deleteAutosave(VfsPath(gameFileUriBox)) }
        _uiState.update { it.copy(isFinishRequested = true) }
    }
}
