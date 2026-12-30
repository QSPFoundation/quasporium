package com.pixnpunk.main.presentation.content

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.BottomSheetScaffoldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@RunWith(AndroidJUnit4::class)
class ActionsSheetStateTest {
    @get:Rule
    val rule = createComposeRule()

    private var hasActions by mutableStateOf(true)
    private lateinit var state: BottomSheetScaffoldState
    private lateinit var scope: CoroutineScope

    private val sheet get() = state.bottomSheetState

    @Before
    fun setUp() {
        rule.setContent {
            scope = rememberCoroutineScope()
            SupportingPaneScaffold(
                directive = PaneScaffoldDirective.Default,
                value = ThreePaneScaffoldValue(
                    primary = PaneAdaptedValue.Expanded,
                    secondary = PaneAdaptedValue.Hidden,
                    tertiary = PaneAdaptedValue.Hidden
                ),
                mainPane = {
                    AnimatedPane {
                        state = key(hasActions) { rememberBottomSheetScaffoldState() }
                        BottomSheetScaffold(
                            scaffoldState = state,
                            sheetPeekHeight = if (hasActions) BottomSheetDefaults.SheetPeekHeight else 0.dp,
                            sheetContent = {
                                if (hasActions) Spacer(Modifier.fillMaxWidth().height(200.dp))
                            }
                        ) { Spacer(Modifier.fillMaxSize()) }
                    }
                },
                supportingPane = {}
            )
        }
        rule.runOnIdle { scope.launch { sheet.expand() } }
        rule.waitForIdle()
        assertEquals(SheetValue.Expanded, sheet.currentValue)
    }

    @Test
    fun theSheetCanBeCollapsedAfterTheActionsDisappear() {
        hasActions = false
        rule.runOnIdle { scope.launch { sheet.partialExpand() } }

        rule.waitForIdle()
        assertEquals(SheetValue.PartiallyExpanded, sheet.currentValue)
    }

    @Test
    fun theActionsMayDisappearWhileTheSheetCollapses() {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { scope.launch { sheet.partialExpand() } }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        hasActions = false
        rule.mainClock.autoAdvance = true

        rule.waitForIdle()
        assertEquals(SheetValue.PartiallyExpanded, sheet.currentValue)
    }

    @Test
    fun newActionsShowTheSheetCollapsed() {
        hasActions = false
        rule.waitForIdle()
        hasActions = true

        rule.waitForIdle()
        assertEquals(SheetValue.PartiallyExpanded, sheet.currentValue)
    }
}
