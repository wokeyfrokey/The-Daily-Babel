package com.dailybabel.android.ui.navigation

/**
 * Normalises the loose IDs used by the UI/demo data into the canonical shared
 * SRS key format `"<itemType>:<itemRefId>"` (e.g. `lex:1201`, `kanji:食`).
 *
 * This conversion lives at the navigation boundary only: screens keep passing
 * plain `String` IDs, and [com.dailybabel.shared.presentation.therip.TheRipStateHolder]
 * only ever sees the canonical form.
 */
object ItemIdNormalizer {

    private val PREFIXED = Regex("^(lex|kana|kanji|grammar)[-_](.+)$", RegexOption.IGNORE_CASE)

    fun normalize(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (':' in value) return value

        PREFIXED.matchEntire(value)?.let { match ->
            val prefix = match.groupValues[1].lowercase()
            val reference = match.groupValues[2].trim()
            if (reference.isNotEmpty()) return "$prefix:$reference"
        }

        return when {
            value.contains("GRAM", ignoreCase = true) -> "grammar:$value"
            value.length == 1 && value[0].isKana() -> "kana:$value"
            value.all { it.isKanji() } -> "kanji:$value"
            else -> "lex:$value"
        }
    }

    private fun Char.isKana(): Boolean =
        this in '\u3041'..'\u309F' || this in '\u30A1'..'\u30FF'

    private fun Char.isKanji(): Boolean = this in '\u4E00'..'\u9FFF'
}
