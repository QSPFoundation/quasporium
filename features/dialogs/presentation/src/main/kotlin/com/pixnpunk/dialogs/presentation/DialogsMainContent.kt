package com.pixnpunk.dialogs.presentation

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.DialogProperties
import com.pixnpunk.dialogs.presentation.content.DialogInputValueContent
import com.pixnpunk.dialogs.presentation.content.DialogOutputListValueContent
import com.pixnpunk.dialogs.presentation.content.DialogOutputValueContent
import com.pixnpunk.dialogs.presentation.content.DialogSelectColorContent
import com.pixnpunk.dialogs.presentation.content.add.DialogAddGameContent
import com.pixnpunk.dialogs.presentation.content.edit.DialogEditGameContent
import com.pixnpunk.dto.InputState
import com.pixnpunk.dto.OutputState
import com.pixnpunk.dto.OutputStateValue
import com.pixnpunk.dto.colorOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogsMainContent(
    component: DialogsComponent
) {
    val config = component.dialogsConfig
    val settings = component.settingsEntity

    when (val state = config.dialogsState) {
        DialogsState.DIALOG_ADD_GAME,
        DialogsState.DIALOG_EDIT_GAME -> {
            BasicAlertDialog(
                onDismissRequest = component.onDismissed
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    tonalElevation = AlertDialogDefaults.TonalElevation
                ) {
                    when (state) {
                        DialogsState.DIALOG_ADD_GAME ->
                            DialogAddGameContent(
                                entry = config.unfilledEntry,
                                onCoverSelect = component.selectCover,
                                onCoverClear = component.deselectCover,
                                selectDir = component.selectFolder,
                                addGame = { entry ->
                                    component.addNewEntry(entry)
                                    component.onDismissed()
                                },
                                onDismiss = component.onDismissed,
                                isAddLocalGame = true,
                                buttonText = stringResource(R.string.add_button_description)
                            )

                        DialogsState.DIALOG_EDIT_GAME ->
                            DialogEditGameContent(
                                entry = component.dialogsConfig.unfilledEntry,
                                selectCover = component.selectCover,
                                deselectCover = component.deselectCover,
                                editGame = {
                                    component.editEntry(it)
                                    component.onDismissed()
                                },
                                onDismiss = component.onDismissed
                            )
                    }
                }
            }
        }

        DialogsState.DIALOG_OUTPUT_VALUE -> config.outputState.let {
            if (it == null) {
                LaunchedEffect(Unit) { component.onDismissed() }
            } else {
                val isConsent = it == OutputState.OUTPUT_CONSENT
                val isEngineBusy = it == OutputState.OUTPUT_ENGINE_BUSY
                val isOpenLink = it == OutputState.OUTPUT_OPEN_LINK
                BasicAlertDialog(
                    onDismissRequest = {
                        if (!isConsent && !isEngineBusy) component.onDismissed()
                    },
                    properties =
                        when (it) {
                            OutputState.OUTPUT_IMAGE -> DialogProperties(
                                usePlatformDefaultWidth = false,
                                dismissOnBackPress = true,
                                dismissOnClickOutside = false
                            )

                            OutputState.OUTPUT_CONSENT,
                            OutputState.OUTPUT_ENGINE_BUSY -> DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false
                            )

                            else -> DialogProperties()
                        }
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = AlertDialogDefaults.containerColor,
                        tonalElevation = AlertDialogDefaults.TonalElevation
                    ) {
                        when {
                            config.outputValue.isNotBlank() -> {
                                DialogOutputValueContent(
                                    message = config.outputValue,
                                    isPlainText = config.isPlainText,
                                    webView = component.messageWebView,
                                    isImage = it == OutputState.OUTPUT_IMAGE,
                                    isMsg = it == OutputState.OUTPUT_SIMPLE_MSG,
                                    confirmLabel = stringResource(
                                        when {
                                            isConsent -> R.string.allow_button_description
                                            isEngineBusy -> R.string.restart_app_button_description
                                            isOpenLink -> R.string.open_button_description
                                            else -> R.string.confirm_button_description
                                        }
                                    ),
                                    cancelLabel = stringResource(
                                        when {
                                            isConsent -> R.string.deny_button_description
                                            isEngineBusy -> R.string.dialogs_close_button_description
                                            else -> R.string.cancel_button_description
                                        }
                                    ),
                                    checkboxLabel =
                                        when {
                                            isOpenLink -> stringResource(R.string.link_dont_ask_checkbox)
                                            else -> null
                                        },
                                    onConfirm = { isChecked ->
                                        component.confirmMessage(
                                            OutputStateValue(
                                                state = it,
                                                isChecked = isChecked
                                            )
                                        )
                                    },
                                    onCancel = {
                                        component.declineMessage(
                                            OutputStateValue(it)
                                        )
                                    },
                                    onDismiss = component.onDismissed
                                )
                            }

                            config.menuItems.isNotEmpty() -> {
                                DialogOutputListValueContent(
                                    menuItems = config.menuItems,
                                    onConfirm = { i ->
                                        component.confirmMessage(
                                            OutputStateValue(
                                                state = it,
                                                menuIndex = i
                                            )
                                        )
                                    },
                                    onDismiss = component.onDismissed
                                )
                            }

                            config.saveItems.isNotEmpty() -> {
                                DialogOutputListValueContent(
                                    saveItems = config.saveItems,
                                    onConfirmFile = { f ->
                                        component.confirmMessage(
                                            OutputStateValue(
                                                state = it,
                                                selFileBox = f
                                            )
                                        )
                                    },
                                    onDismiss = component.onDismissed
                                )
                            }

                            else -> LaunchedEffect(Unit) { component.onDismissed() }
                        }
                    }
                }
            }
        }

        else -> {
            BasicAlertDialog(
                onDismissRequest = component.onDismissed,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = AlertDialogDefaults.TonalElevation
                ) {
                    when (state) {
                        DialogsState.DIALOG_DOWNLOAD_GAME ->
                            DialogAddGameContent(
                                entry = config.unfilledEntry,
                                onCoverSelect = component.selectCover,
                                onCoverClear = component.deselectCover,
                                selectDir = component.selectFolder,
                                addGame = { entry ->
                                    component.downloadNewEntry(entry)
                                    component.onDismissed()
                                },
                                onDismiss = component.onDismissed,
                                isAddLocalGame = false,
                                buttonText = stringResource(R.string.dialogs_download_button_description)
                            )

                        DialogsState.DIALOG_SELECT_COLOR -> config.colorPickerState.let {
                            if (it == null) {
                                LaunchedEffect(Unit) { component.onDismissed() }
                            } else {
                                DialogSelectColorContent(
                                    selectColor = { c -> component.selectColor(it to c) },
                                    initialColor = Color(config.initialColor ?: settings.colorOf(it)),
                                    onDismiss = component.onDismissed
                                )
                            }
                        }

                        DialogsState.DIALOG_INPUT_VALUE -> config.inputState.let {
                            if (it == null) {
                                LaunchedEffect(Unit) { component.onDismissed() }
                            } else {
                                DialogInputValueContent(
                                    isError = config.isError,
                                    initialValue = "${
                                        when (it) {
                                            InputState.INPUT_IMAGE_WIDTH -> settings.imageWidth
                                            InputState.INPUT_IMAGE_HEIGHT -> settings.imageHeight
                                            InputState.INPUT_SAVE_NAME -> config.initialValue
                                            else -> ""
                                        }
                                    }",
                                    supportValue = config.supportValue,
                                    supportErrorValue = config.supportErrorValue,
                                    label = {
                                        Text(
                                            when (it) {
                                                InputState.INPUT_IMAGE_WIDTH -> stringResource(R.string.input_width_title)
                                                InputState.INPUT_IMAGE_HEIGHT -> stringResource(R.string.input_height_title)
                                                InputState.INPUT_WITH_MESSAGE_EXEC -> stringResource(
                                                    R.string.input_msg_exec_title
                                                )

                                                InputState.INPUT_SAVE_NAME -> stringResource(
                                                    R.string.dialogs_input_save_name_title
                                                )
                                                else -> stringResource(R.string.input_generic_title)
                                            }
                                        )
                                    },
                                    inputValue = { s -> component.inputValue(it to s) },
                                    keyboardOptions =
                                        when (it) {
                                            InputState.INPUT_IMAGE_WIDTH, InputState.INPUT_IMAGE_HEIGHT ->
                                                KeyboardOptions(keyboardType = KeyboardType.Number)

                                            else ->
                                                KeyboardOptions()
                                        },
                                    cleanError = component.onCleanError,
                                    onDismiss = component.onDismissed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
