package com.pixnpunk.dialogs.presentation

import androidx.compose.ui.graphics.Color
import com.pixnpunk.dto.ColorPickerState
import com.pixnpunk.dto.GameEntry
import com.pixnpunk.dto.InputState
import com.pixnpunk.dto.OutputStateValue
import com.pixnpunk.dto.SettingsEntity
import com.pixnpunk.webview.presentation.WebViewComponent

sealed interface DialogsComponent {
    val dialogsConfig: DialogsConfig
    val settingsEntity: SettingsEntity
    val messageWebView: WebViewComponent?
    val addNewEntry: (GameEntry) -> Unit
    val editEntry: (GameEntry) -> Unit
    val downloadNewEntry: (GameEntry) -> Unit
    val selectFolder: () -> Unit
    val deselectDir: () -> Unit
    val selectCover: () -> Unit
    val deselectCover: () -> Unit
    val selectColor: (Pair<ColorPickerState, Color>) -> Unit
    val confirmMessage: (OutputStateValue) -> Unit
    val declineMessage: (OutputStateValue) -> Unit
    val inputValue: (Pair<InputState, String>) -> Unit
    val onCleanError: () -> Unit
    val onDismissed: () -> Unit
}
