package com.pixnpunk.settings.presentation

import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.pixnpunk.dto.ColorPickerState
import com.pixnpunk.dto.InputState
import kotlinx.coroutines.flow.MutableStateFlow
import me.zhanghai.compose.preference.Preferences

sealed interface SettingsComponent {
    val childStack: Value<ChildStack<*, Child>>
    val onDismissed: () -> Unit

    val preferencesState: MutableStateFlow<Preferences>

    val showColorDialog: (ColorPickerState) -> Unit
    val resetToDefault: (ColorPickerState) -> Unit
    val showInputDialog: (InputState) -> Unit
    val showFontDialog: () -> Unit

    val isLocalSettings: Boolean

    val isTelemetryAvailable: Boolean

    val gameTitle: String

    fun moveToChild(config: RealSettingsComponent.ChildConfig)
    fun backToRoot()

    sealed class Child {
        data object AboutChild : Child()
        data object AudioChild : Child()
        data object GeneralChild : Child()
        data object PicturesChild : Child()
        data object RootChild : Child()
        data object TextChild : Child()
        data class LegalChild(val document: LegalDocument) : Child()
    }
}
