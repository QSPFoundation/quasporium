package com.pixnpunk.settings.presentation.contents

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixnpunk.settings.presentation.LegalDocument
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsLegalContentTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(document: LegalDocument) =
        rule.setContent {
            MaterialTheme { SettingsLegalContent(document) }
        }

    @Test
    fun licenseIsBundled() {
        show(LegalDocument.LICENSE)

        rule.waitUntilAtLeastOneExists(hasText("GNU GENERAL PUBLIC LICENSE", substring = true))
    }

    @Test
    fun exceptionIsBundled() {
        show(LegalDocument.LICENSE_EXCEPTION)

        rule.waitUntilAtLeastOneExists(hasText("Additional permission under GNU GPL", substring = true))
    }
}
