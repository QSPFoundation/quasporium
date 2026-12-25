package com.pixnpunk.dialogs.presentation.content

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DialogOutputValueContentTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(message: String, isPlainText: Boolean) =
        rule.setContent {
            MaterialTheme {
                DialogOutputValueContent(
                    message = message,
                    isPlainText = isPlainText,
                    webView = null,
                    isImage = false,
                    isMsg = true,
                    confirmLabel = "OK",
                    cancelLabel = "",
                    onConfirm = {},
                    onCancel = {},
                    onDismiss = {}
                )
            }
        }

    @Test
    fun htmlMessageIsFormatted() {
        show("a <b>bold</b>\nword", isPlainText = false)

        rule.onNodeWithContentDescription("a bold\nword").assertIsDisplayed()
    }

    @Test
    fun plainMessageKeepsItsTags() {
        show("a <b>bold</b>\nword", isPlainText = true)

        rule.onNodeWithContentDescription("a <b>bold</b>\nword").assertIsDisplayed()
    }
}
