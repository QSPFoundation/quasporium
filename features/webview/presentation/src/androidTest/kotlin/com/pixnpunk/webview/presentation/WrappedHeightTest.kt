package com.pixnpunk.webview.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.pixnpunk.dto.SettingsEntity
import com.pixnpunk.game.domain.model.LibUIConfig
import com.pixnpunk.storage.index.GameFileIndex
import com.pixnpunk.storage.index.GameFileLookup
import com.pixnpunk.webview.domain.model.HtmlConfig
import com.pixnpunk.webview.domain.repository.HtmlProcessorRepository
import com.pixnpunk.webview.domain.usecase.FormatGameHtmlUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class WrappedHeightTest {
    @get:Rule
    val rule = createComposeRule()

    private object RawHtml : HtmlProcessorRepository {
        override suspend fun formatGameHtml(rawBody: String, config: HtmlConfig) = rawBody
    }

    private object NoFiles : GameFileIndex {
        override fun open(rootUri: String) = Unit
        override suspend fun refresh(rootUri: String, onProgress: suspend (filesFound: Int) -> Unit): Long? = null
        override fun find(rootUri: String, path: String) = GameFileLookup.Missing
        override fun remember(rootUri: String, path: String, uri: String) = Unit
        override fun forget(rootUri: String, path: String) = Unit
        override fun delete(rootUri: String) = Unit
    }

    private companion object {
        const val TAG = "page"
        const val MAX_HEIGHT = 400
        const val TIMEOUT_MS = 10_000L
    }

    @Before
    fun setUp() {
        startKoin {
            modules(
                module {
                    single { FormatGameHtmlUseCase(RawHtml) }
                    single<GameFileIndex> { NoFiles }
                }
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    private fun assertPageHeight(contentHeight: Int, expected: Int) {
        val component = rule.runOnUiThread {
            RealWebViewComponent(
                componentContext = DefaultComponentContext(LifecycleRegistry()),
                htmlContentFlow = flowOf(
                    """<html><head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
                    <body style="margin:0"><div style="height:${contentHeight}px"></div></body></html>"""
                ),
                settingsStateFlow = MutableStateFlow(SettingsEntity()),
                engineSettingsStateFlow = flowOf(LibUIConfig()),
                isMessage = true,
                gameDirUriBox = "",
                onExecValue = {},
                onOpenLink = {},
                onOpenImage = {}
            )
        }
        rule.setContent {
            Box(Modifier.size(300.dp, MAX_HEIGHT.dp)) {
                GameWebView(
                    component = component,
                    modifier = Modifier.fillMaxWidth().testTag(TAG),
                    isHeightWrapped = true
                )
            }
        }

        rule.waitUntil(TIMEOUT_MS) {
            abs(rule.onNodeWithTag(TAG).getUnclippedBoundsInRoot().height.value - expected) <= 1f
        }
    }

    @Test
    fun shortPageIsAsTallAsItsContent() = assertPageHeight(contentHeight = 150, expected = 150)

    @Test
    fun longPageStaysWithinTheAvailableHeight() = assertPageHeight(contentHeight = 2000, expected = MAX_HEIGHT)
}
