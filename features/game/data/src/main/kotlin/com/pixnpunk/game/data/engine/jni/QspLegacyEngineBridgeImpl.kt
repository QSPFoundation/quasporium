package com.pixnpunk.game.data.engine.jni

import android.content.Context
import androidx.core.net.toUri
import com.libqsplegacy.jni.QSPLegacyLib
import com.pixnpunk.common.ColorUtil.toARGB
import com.pixnpunk.game.data.model.RawItem
import com.pixnpunk.game.data.vfs.VirtualFile
import com.pixnpunk.game.data.vfs.impl.DirectVirtualFile
import com.pixnpunk.game.data.vfs.impl.DocumentVirtualFile
import com.pixnpunk.game.domain.model.LibUIConfig
import com.pixnpunk.game.domain.model.WindowType

internal class QspLegacyEngineBridgeImpl(
    private val context: Context
) : QSPLegacyLib(), NativeEngineBridge {

    private var engineListener: NativeEngineListener? = null

    private var gameStartTime: Long = 0L
    private var lastMsCountCallTime: Long = 0L

    override fun initializeEngine() = init()

    override fun destroyEngine() = terminate()

    override fun setListener(listener: NativeEngineListener) {
        this.engineListener = listener
    }

    override fun executeAction(index: Int): Boolean =
        executeCommand { setSelActionIndex(index, false) }.let {
            executeCommand { executeSelActionCode(true) }
        }

    override fun executeCounter(): Boolean =
        executeCommand { execCounter(true) }

    override fun executeString(input: String): Boolean =
        executeCommand { execString(input, true) }

    private inline fun executeCommand(block: () -> Boolean): Boolean {
        val isSuccess = block()
        if (!isSuccess) {
            val errorData = lastErrorData ?: return false
            val desc = getErrorDesc(errorData.errorNum) ?: "Unknown error"

            val errorMsg = """
                Location: ${errorData.locName ?: ""}
                Action: ${errorData.index}
                Line: ${errorData.line}
                Error number: ${errorData.errorNum}
                Description: $desc
            """.trimIndent()

            engineListener?.onError(errorMsg)
        }
        return isSuccess
    }

    override suspend fun loadGame(
        file: VirtualFile,
        isGame: Boolean
    ): Boolean =
        when (file) {
            is DirectVirtualFile ->
                executeCommand { loadGameWorldFromPath(file.absPath.value, !isGame) }

            is DocumentVirtualFile ->
                context.contentResolver.openFileDescriptor(
                    file.uriPath.value.toUri(),
                    "r"
                )?.use { pfd ->
                    executeCommand { loadGameWorldFromFD(pfd.fd, !isGame) }
                } ?: false

            else -> {
                val data = file.readBytes().getOrElse { return false }
                executeCommand { loadGameWorldFromData(data, !isGame) }
            }
        }

    override suspend fun loadGameState(
        file: VirtualFile
    ): Boolean =
        when (file) {
            is DirectVirtualFile ->
                executeCommand { openSavedGameFromPath(file.absPath.value, true) }

            is DocumentVirtualFile ->
                context.contentResolver.openFileDescriptor(
                    file.uriPath.value.toUri(),
                    "r"
                )?.use { pfd ->
                    executeCommand { openSavedGameFromFD(pfd.fd, true) }
                } ?: false

            else -> {
                val data = file.readBytes().getOrElse { return false }
                executeCommand { openSavedGameFromData(data, true) }
            }
        }

    override suspend fun saveGameState(
        file: VirtualFile
    ): Boolean =
        when (file) {
            is DirectVirtualFile ->
                saveGameByPath(file.absPath.value, false)

            is DocumentVirtualFile ->
                context.contentResolver.openFileDescriptor(
                    file.uriPath.value.toUri(),
                    "w"
                )?.use { pfd ->
                    saveGameByFD(pfd.fd, false)
                } ?: false

            else -> {
                val data: ByteArray = saveGameAsData(false) ?: return false
                file.writeBytes(data).isSuccess
            }
        }

    override fun restartGame(): Boolean =
        executeCommand {
            gameStartTime = System.nanoTime()
            lastMsCountCallTime = 0L

            restartGame(true)
        }

    override fun selectObject(index: Int): Boolean =
        executeCommand { setSelObjectIndex(index, true) }

    override fun onInputAreaClicked(text: String): Unit =
        setInputStrText(text).let {
            executeCommand { execUserInput(true) }
        }

    private fun isUseHtml() = getVarValues("USEHTML", 0)?.intValue != 0

    private fun loadUIConfiguration() =
        LibUIConfig(
            isNoSave = getVarValues("NOSAVE", 0)?.intValue != 0,
            isUseHtml = isUseHtml(),
            isYesScrollMain = getVarValues("DISABLESCROLL", 0)?.intValue == 0,
            isYesScrollExtra = getVarValues("DISABLESCROLL", 0)?.intValue == 0,
            fontSize = getVarValues("FSIZE", 0)?.intValue ?: 0,
            backColor = getVarValues("BCOLOR", 0)?.intValue?.toARGB() ?: 0,
            backImage = getVarValues("BACKIMAGE", 0)?.stringValue ?: "",
            fontColor = getVarValues("FCOLOR", 0)?.intValue?.toARGB() ?: 0,
            linkColor = getVarValues("LCOLOR", 0)?.intValue?.toARGB() ?: 0
        )

    override fun onRefreshInt(isRedraw: Boolean) {
        val listener = engineListener ?: return

        val mainDesc = mainDesc ?: ""
        val varsDesc = varsDesc ?: ""
        val actions = actions?.mapNotNull { it.toRawItem() }.orEmpty()
        val objects = objects?.mapNotNull { it.toRawItem() }.orEmpty()

        listener.onStateRefreshed(
            mainDesc,
            varsDesc,
            loadUIConfiguration(),
            actions,
            objects
        )
    }

    override fun onSetTimer(msecs: Int) {
        engineListener?.onSetTimer(msecs)
    }

    override fun onGetMsCount(): Int {
        val now = System.nanoTime()
        if (lastMsCountCallTime == 0L) {
            lastMsCountCallTime = gameStartTime
        }
        val dt = (now - lastMsCountCallTime) / 1_000_000L
        lastMsCountCallTime = now
        return dt.toInt()
    }

    override fun onSleep(msecs: Int) {
        if (msecs <= 0) return
        try {
            Thread.sleep(msecs.toLong())
        } catch (e: InterruptedException) {
            engineListener?.onError("Sleep interrupted: ${e.message}")
        }
    }

    override fun onShowMessage(message: String?) {
        engineListener?.onShowMessage(message ?: return, isUseHtml())
    }

    override fun onShowImage(path: String?) {
        if (!path.isNullOrBlank()) {
            engineListener?.onShowImage(path)
        }
    }

    override fun onInputBox(prompt: String?): String =
        engineListener?.onInputBox(prompt ?: "") ?: ""

    override fun onShowMenu(items: Array<out ListItem>?): Int {
        if (items.isNullOrEmpty()) return super.onShowMenu(items)
        val mappedItems = items.mapNotNull { it.toRawItem() }
        return engineListener?.onShowMenu(mappedItems) ?: super.onShowMenu(items)
    }

    override fun onShowWindow(type: Int, isShow: Boolean) {
        engineListener?.onShowWindow(
            mapSdhWindowType(type) ?: return,
            isShow
        )
    }

    override fun onOpenGame(
        file: String?,
        isAddLocs: Boolean
    ) {
        engineListener?.onOpenGame(
            path = file ?: return,
            isGame = !isAddLocs
        )
    }

    override fun onOpenGameStatus(filename: String?) {
        engineListener?.onLoadSave(filename ?: return)
    }

    override fun onSaveGameStatus(filename: String?) {
        engineListener?.onSaveGame(filename ?: return)
    }

    override fun onCloseFile(path: String?) {
        engineListener?.onCloseAudio(path)
    }

    override fun onIsPlayingFile(path: String?): Boolean =
        !path.isNullOrBlank() && engineListener?.onCheckAudioPlaying(path) ?: false

    override fun onPlayFile(path: String?, volume: Int) {
        if (!path.isNullOrBlank()) {
            engineListener?.onPlayAudio(path, volume)
        }
    }

    private fun mapSdhWindowType(type: Int): WindowType? =
        when (type) {
            0 -> WindowType.ACTS
            1 -> WindowType.OBJS
            2 -> WindowType.VARS
            3 -> WindowType.INPUT
            else -> WindowType.MAIN
        }

    private fun ListItem?.toRawItem(): RawItem? =
        if (this == null) {
            null
        } else {
            RawItem(
                text() ?: return null,
                image() ?: ""
            )
        }
}
