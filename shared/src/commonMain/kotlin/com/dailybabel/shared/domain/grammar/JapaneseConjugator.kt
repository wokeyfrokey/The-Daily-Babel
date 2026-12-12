package com.dailybabel.shared.domain.grammar

/**
 * Minimal deterministic conjugator for the regular + irregular N5 verb set.
 *
 * This is deliberately *not* a linguistic engine: it only derives the forms the
 * validator needs to compare (masu stem, te/ta forms, nai form) for regular
 * godan/ichidan verbs plus the three irregulars that break every naive rule
 * (`iku -> itte`, `suru -> shite`, `kuru -> kite`).
 *
 * Verb class is supplied by [PartOfSpeech] — never guessed from the ending.
 */
internal object JapaneseConjugator {

    private val SURU = mapOf(
        Inflection.MASU_STEM to "します",
        Inflection.TE_FORM to "して",
        Inflection.PLAIN_DICT to "する",
        Inflection.NAI_FORM to "しない",
        Inflection.TA_FORM to "した",
    )

    private val KURU = mapOf(
        Inflection.MASU_STEM to "きます",
        Inflection.TE_FORM to "きて",
        Inflection.PLAIN_DICT to "くる",
        Inflection.NAI_FORM to "こない",
        Inflection.TA_FORM to "きた",
    )

    fun conjugate(
        plainDict: String,
        partOfSpeech: PartOfSpeech,
        inflection: Inflection,
    ): String? {
        if (plainDict.isEmpty()) return null
        return when (partOfSpeech) {
            PartOfSpeech.I_ADJ -> conjugateAdjective(plainDict, inflection)
            PartOfSpeech.NA_ADJ, PartOfSpeech.NOUN -> when (inflection) {
                Inflection.PLAIN_DICT -> plainDict
                else -> null
            }
            PartOfSpeech.IRREGULAR_VERB -> conjugateIrregular(plainDict, inflection)
            PartOfSpeech.RU_VERB -> conjugateIchidan(plainDict, inflection)
            PartOfSpeech.U_VERB -> conjugateGodan(plainDict, inflection)
            PartOfSpeech.UNKNOWN -> null
        }
    }

    private fun conjugateIrregular(plain: String, inflection: Inflection): String? = when {
        // する / 勉強する / 料理する: keep the nominal prefix, swap the tail.
        plain.endsWith("する") -> SURU[inflection]?.let { plain.dropLast(2) + it }
        plain.endsWith("来る") -> when (inflection) {
            Inflection.PLAIN_DICT -> plain
            Inflection.MASU_STEM -> plain.dropLast(2) + "来ます"
            Inflection.TE_FORM -> plain.dropLast(2) + "来て"
            Inflection.TA_FORM -> plain.dropLast(2) + "来た"
            Inflection.NAI_FORM -> plain.dropLast(2) + "来ない"
            Inflection.KU_FORM -> null
        }
        plain.endsWith("くる") -> KURU[inflection]?.let { plain.dropLast(2) + it }
        isIku(plain) -> conjugateIku(plain, inflection)
        else -> null
    }

    private fun isIku(plain: String): Boolean = plain == "いく" || plain == "行く" || plain == "ゆく"

    /**
     * `iku` is godan but irregular in the te/ta form:
     * `いく -> いって / いった`, `行く -> 行って / 行った`.
     */
    private fun conjugateIku(plain: String, inflection: Inflection): String? {
        val stem = plain.dropLast(1)
        return when (inflection) {
            Inflection.PLAIN_DICT -> plain
            Inflection.MASU_STEM -> stem + "き"
            Inflection.TE_FORM -> stem + "って"
            Inflection.TA_FORM -> stem + "った"
            Inflection.NAI_FORM -> stem + "かない"
            Inflection.KU_FORM -> null
        }
    }

    private fun conjugateIchidan(plain: String, inflection: Inflection): String? {
        if (!plain.endsWith("る")) return null
        val stem = plain.dropLast(1)
        return when (inflection) {
            Inflection.PLAIN_DICT -> plain
            Inflection.MASU_STEM -> stem
            Inflection.TE_FORM -> stem + "て"
            Inflection.TA_FORM -> stem + "た"
            Inflection.NAI_FORM -> stem + "ない"
            Inflection.KU_FORM -> null
        }
    }

    private fun conjugateGodan(plain: String, inflection: Inflection): String? {
        if (plain.isEmpty()) return null
        // いく / 行く is tagged godan but takes the irregular 促音便 te/ta form.
        if (isIku(plain)) return conjugateIku(plain, inflection)
        val stem = plain.dropLast(1)
        val ending = plain.last()
        return when (inflection) {
            Inflection.PLAIN_DICT -> plain
            Inflection.MASU_STEM -> godanIStem(ending)?.let { stem + it }
            Inflection.TE_FORM -> godanTeEnding(ending)?.let { stem + it }
            Inflection.TA_FORM -> godanTaEnding(ending)?.let { stem + it }
            Inflection.NAI_FORM -> godanANegativeEnding(ending)?.let { stem + it }
            Inflection.KU_FORM -> null
        }
    }

    private fun conjugateAdjective(plain: String, inflection: Inflection): String? {
        if (inflection == Inflection.PLAIN_DICT) return plain
        if (!plain.endsWith("い")) return null
        // `ii -> yoku` (spec 02 §2.2) and the rare classical `yoi`.
        val stem = when (plain) {
            "いい", "よい" -> "よ"
            else -> plain.dropLast(1)
        }
        return when (inflection) {
            Inflection.KU_FORM -> stem + "く"
            Inflection.TE_FORM -> stem + "くて"
            Inflection.TA_FORM -> stem + "かった"
            Inflection.NAI_FORM -> stem + "くない"
            else -> null
        }
    }

    private fun godanIStem(ending: Char): String? = when (ending) {
        'う' -> "い"
        'く', 'ぐ' -> "き"
        'す' -> "し"
        'つ' -> "ち"
        'ぬ' -> "に"
        'ぶ' -> "び"
        'む' -> "み"
        'る' -> "り"
        else -> null
    }

    private fun godanTeEnding(ending: Char): String? = when (ending) {
        'う', 'つ', 'る' -> "って"
        'む', 'ぶ', 'ぬ' -> "んで"
        'く' -> "いて"
        'ぐ' -> "いで"
        'す' -> "して"
        else -> null
    }

    private fun godanTaEnding(ending: Char): String? = when (ending) {
        'う', 'つ', 'る' -> "った"
        'む', 'ぶ', 'ぬ' -> "んだ"
        'く' -> "いた"
        'ぐ' -> "いだ"
        'す' -> "した"
        else -> null
    }

    private fun godanANegativeEnding(ending: Char): String? = when (ending) {
        'う' -> "わない"
        'く' -> "かない"
        'ぐ' -> "がない"
        'す' -> "さない"
        'つ' -> "たない"
        'ぬ' -> "なない"
        'ぶ' -> "ばない"
        'む' -> "まない"
        'る' -> "らない"
        else -> null
    }
}
