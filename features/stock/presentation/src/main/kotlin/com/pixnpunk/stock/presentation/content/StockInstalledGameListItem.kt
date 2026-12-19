package com.pixnpunk.stock.presentation.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.pixnpunk.dto.BinaryPrefFormat
import com.pixnpunk.dto.GameEntry
import com.pixnpunk.stock.domain.model.GamePreparation
import com.pixnpunk.stock.presentation.R
import com.pixnpunk.ui.FormatUtil.formatFileSize

@Composable
private fun preparationText(preparation: GamePreparation): String =
    when (preparation) {
        GamePreparation.Queued -> stringResource(R.string.stock_preparing_queued)
        is GamePreparation.Scanning ->
            if (preparation.filesFound == 0) stringResource(R.string.stock_preparing)
            else pluralStringResource(
                R.plurals.stock_preparing_files,
                preparation.filesFound,
                preparation.filesFound
            )
    }

@Composable
private fun GameCover(gameEntry: GameEntry, isPreparing: Boolean) {
    Box(contentAlignment = Alignment.Center) {
        AsyncImage(
            modifier = Modifier
                .size(56.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            model = gameEntry.gameIconPath,
            error = rememberVectorPainter(Icons.Outlined.BrokenImage),
            contentScale = ContentScale.Crop,
            contentDescription = null
        )
        AnimatedVisibility(
            visible = isPreparing,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp
                )
            }
        }
    }
}

@Composable
fun StockInstalledGameListItem(
    gameEntry: GameEntry,
    prefFormat: BinaryPrefFormat,
    preparation: GamePreparation?,
    isSelected: Boolean,
    deleteModeActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val status = preparation?.let { preparationText(it) }
    val supportingText = status ?: formatFileSize(gameEntry.fileSize, prefFormat).takeIf { gameEntry.fileSize != 0L }

    ListItem(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics {
                selected = isSelected
                if (status != null) stateDescription = status
            },
        headlineContent = {
            Text(
                text = gameEntry.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        supportingContent = {
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingContent = {
            GameCover(gameEntry, isPreparing = preparation != null)
        },
        trailingContent = {
            if (deleteModeActive) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() }
                )
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.Transparent
            }
        )
    )
}
