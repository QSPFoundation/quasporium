package com.pixnpunk.settings.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LegalDocumentTest {

    private fun source(document: LegalDocument) = File("../../../${document.assetName}").readText()

    private fun words(text: String) = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }

    @Test
    fun wrappedLinesAreJoined() {
        val source = "Everyone is permitted to copy and distribute verbatim copies\n of this license document."

        assertEquals(
            listOf(
                LegalParagraph(
                    "Everyone is permitted to copy and distribute verbatim copies of this license document.",
                    isHeading = false
                )
            ),
            parseLegalText(source)
        )
    }

    @Test
    fun shortLinesAndListItemsKeepTheirBreaks() {
        val source = "Title\nVersion 3\n\n- first item that is long enough to be wrapped\n  here\n- second"

        assertEquals(
            listOf("Title\nVersion 3", "- first item that is long enough to be wrapped here\n- second"),
            parseLegalText(source).map { it.text }
        )
    }

    @Test
    fun licenseKeepsEveryWord() {
        val source = source(LegalDocument.LICENSE)
        val paragraphs = parseLegalText(source)

        assertEquals(words(source), paragraphs.flatMap { words(it.text) })
        assertTrue(paragraphs.none { it.isHeading })
    }

    @Test
    fun exceptionLosesItsMarkup() {
        val paragraphs = parseLegalText(source(LegalDocument.LICENSE_EXCEPTION))

        assertEquals(
            listOf("Additional permission under GNU GPL version 3 section 7", "Why"),
            paragraphs.filter { it.isHeading }.map { it.text }
        )
        assertFalse(paragraphs.any { Regex("""\*\*|]\(|`|^#""").containsMatchIn(it.text) })
    }
}
