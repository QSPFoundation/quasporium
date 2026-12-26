package com.pixnpunk.settings.presentation.contents

import android.content.res.AssetManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pixnpunk.settings.presentation.LegalDocument
import com.pixnpunk.settings.presentation.LegalParagraph
import com.pixnpunk.settings.presentation.parseLegalText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsLegalContent(
    document: LegalDocument
) {
    val assets = LocalContext.current.assets
    val paragraphs by produceState(emptyList(), document) {
        value = loadLegalText(assets, document)
    }

    SelectionContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(paragraphs) { paragraph ->
                if (paragraph.isHeading) {
                    Text(
                        text = paragraph.text,
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                } else {
                    Text(
                        text = paragraph.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

private suspend fun loadLegalText(
    assets: AssetManager,
    document: LegalDocument,
    dispatcher: CoroutineDispatcher = Dispatchers.IO
): List<LegalParagraph> = withContext(dispatcher) {
    parseLegalText(assets.open(document.assetName).bufferedReader().use { it.readText() })
}
