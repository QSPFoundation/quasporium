package com.pixnpunk.settings.presentation

enum class LegalDocument(val assetName: String) {
    LICENSE("LICENSE"),
    LICENSE_EXCEPTION("LICENSE-EXCEPTION.md")
}

data class LegalParagraph(val text: String, val isHeading: Boolean)

private const val SHORT_LINE_LENGTH = 45

private val markdownLink = Regex("""\[([^]]+)]\([^)]+\)""")
private val markdownCode = Regex("""`(\w+)`""")

fun parseLegalText(source: String): List<LegalParagraph> =
    source
        .replace("\r\n", "\n")
        .split(Regex("""\n\s*\n"""))
        .filter { it.isNotBlank() }
        .map { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val text = lines.reduce { joined, line ->
                val isShort = joined.substringAfterLast('\n').length < SHORT_LINE_LENGTH
                joined + (if (isShort || line.startsWith("- ")) "\n" else " ") + line
            }
            LegalParagraph(
                text = text
                    .trimStart('#', ' ')
                    .replace(markdownLink, "$1")
                    .replace(markdownCode, "$1")
                    .replace("**", ""),
                isHeading = text.startsWith("#")
            )
        }
