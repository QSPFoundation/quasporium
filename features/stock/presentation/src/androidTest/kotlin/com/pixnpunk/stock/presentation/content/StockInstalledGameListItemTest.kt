package com.pixnpunk.stock.presentation.content

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixnpunk.dto.BinaryPrefFormat
import com.pixnpunk.dto.GameEntry
import com.pixnpunk.stock.domain.model.GamePreparation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockInstalledGameListItemTest {
    @get:Rule
    val rule = createComposeRule()

    private val game = GameEntry(title = "Dungeon", fileSize = 2048)
    private var preparation: GamePreparation? by mutableStateOf(null)

    private fun setItem(onClick: () -> Unit = {}) {
        rule.setContent {
            MaterialTheme {
                StockInstalledGameListItem(
                    gameEntry = game,
                    prefFormat = BinaryPrefFormat.ISO,
                    preparation = preparation,
                    isSelected = false,
                    deleteModeActive = false,
                    onClick = onClick,
                    onLongClick = {}
                )
            }
        }
    }

    @Test
    fun aPreparingGameShowsFilesFoundInsteadOfItsSize() {
        preparation = GamePreparation.Scanning(filesFound = 120)
        setItem()

        rule.onNodeWithText("Preparing: 120 files found").assertIsDisplayed()
        rule.onNode(
            hasClickAction() and
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Preparing: 120 files found"
                )
        ).assertExists()
    }

    @Test
    fun aQueuedGameSaysItWaits() {
        preparation = GamePreparation.Queued
        setItem()

        rule.onNodeWithText("Waiting to prepare").assertIsDisplayed()
    }

    @Test
    fun aPreparingGameCanStillBeOpened() {
        var clicks = 0
        preparation = GamePreparation.Scanning(filesFound = 0)
        setItem { clicks++ }

        rule.onNodeWithText("Preparing…").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun theSizeReturnsWhenThePreparationEnds() {
        preparation = GamePreparation.Scanning(filesFound = 3)
        setItem()

        preparation = null

        rule.onNodeWithText("Preparing", substring = true).assertDoesNotExist()
        rule.onNode(
            hasClickAction() and SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription)
        ).assertExists()
    }
}
