package com.pixnpunk.dialogs.presentation.content

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.pixnpunk.dialogs.presentation.R
import com.pixnpunk.webview.presentation.GameWebView
import com.pixnpunk.webview.presentation.WebViewComponent

@Composable
fun DialogOutputValueContent(
    message: String,
    isPlainText: Boolean,
    webView: WebViewComponent?,
    isImage: Boolean,
    isMsg: Boolean,
    confirmLabel: String,
    cancelLabel: String,
    checkboxLabel: String? = null,
    onConfirm: (isChecked: Boolean) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!isImage) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val messageModifier = Modifier.weight(1f, fill = false)
            if (webView != null) {
                WebMessage(webView, messageModifier)
            } else {
                TextMessage(message, isPlainText, messageModifier)
            }
            var isChecked by rememberSaveable { mutableStateOf(false) }
            if (checkboxLabel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isChecked,
                            role = Role.Checkbox,
                            onValueChange = { isChecked = it }
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = isChecked, onCheckedChange = null)
                    Text(
                        text = checkboxLabel,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (!isMsg) {
                    TextButton(
                        onClick = { onCancel(); onDismiss() }
                    ) {
                        Text(cancelLabel)
                    }
                }
                TextButton(
                    onClick = { onConfirm(isChecked); onDismiss() }
                ) {
                    Text(confirmLabel)
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.9f))
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }

            AsyncImage(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)

                            if (scale == 1f) {
                                offset = Offset.Zero
                            } else {
                                val maxX = (size.width * (scale - 1)) / 2
                                val maxY = (size.height * (scale - 1)) / 2

                                offset = Offset(
                                    x = (offset.x + pan.x * scale).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y * scale).coerceIn(-maxY, maxY)
                                )
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                model = message.toUri(),
                contentScale = ContentScale.Fit,
                contentDescription = null
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(WindowInsets.systemBars.asPaddingValues())
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.5f), shape = MaterialTheme.shapes.medium)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.dialogs_close_button_description),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun TextMessage(
    message: String,
    isPlainText: Boolean,
    modifier: Modifier = Modifier
) {
    val annotatedMessage = remember(message, isPlainText) {
        if (isPlainText) {
            AnnotatedString(message)
        } else {
            AnnotatedString.fromHtml(
                message
                    .replace("\r\n", "<br>")
                    .replace("\n", "<br>")
                    .replace("\r", "<br>")
            )
        }
    }
    Text(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .clearAndSetSemantics { contentDescription = annotatedMessage.text },
        text = annotatedMessage,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun WebMessage(
    component: WebViewComponent,
    modifier: Modifier = Modifier
) {
    val state by component.model.collectAsState()
    if (state.htmlContentHash != 0) {
        GameWebView(
            component = component,
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium),
            isHeightWrapped = true
        )
    }
}
