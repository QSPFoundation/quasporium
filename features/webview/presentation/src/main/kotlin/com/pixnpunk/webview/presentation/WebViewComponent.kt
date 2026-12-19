package com.pixnpunk.webview.presentation

import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.webview.presentation.model.WebViewState
import kotlinx.coroutines.flow.StateFlow

sealed interface WebViewComponent {
    fun onUserTouched()
    val model: StateFlow<WebViewState>
    val gameDirUriBox: String
    val gameFileIndex: GameFileIndex
    val onExecValue: (String) -> Unit
    val onOpenLink: (String) -> Unit
    val onOpenImage: (String) -> Unit
}
