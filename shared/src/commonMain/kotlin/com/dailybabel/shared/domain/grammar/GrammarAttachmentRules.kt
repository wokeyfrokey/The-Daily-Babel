package com.dailybabel.shared.domain.grammar

/**
 * Declarative mirror of `grammar_attachment_rules.required_inflection`
 * (spec 02 §2.1).
 *
 * The database remains the runtime source of truth: a caller normally passes
 * the inflection read from the rule table. This object exists so Headline Press
 * can validate an offline socket before the rule row is hydrated, and so the
 * rules are unit-testable without a database.
 */
object GrammarAttachmentRules {

    /** `〜たい`, `〜すぎる`, `〜にくい`, `〜ながら` attach to the masu stem. */
    private val MASU_STEM_PATTERNS = setOf(
        "tai", "たい",
        "sugiru", "すぎる",
        "nikui", "にくい",
        "nagara", "ながら",
    )

    /** `〜ている`, `〜てみる`, `〜ておく`, `〜てもいい` attach to the te-form. */
    private val TE_FORM_PATTERNS = setOf(
        "iru", "ている", "teiru",
        "miru", "てみる", "temiru",
        "oku", "ておく", "teoku",
        "mo ii", "moii", "てもいい",
    )

    /** Nominalisers / evidentials attach to the plain dictionary form. */
    private val PLAIN_DICT_PATTERNS = setOf(
        "koto", "こと",
        "hazu da", "hazuda", "はずだ",
        "kamoshirenai", "kamo shirenai", "かもしれない",
        "rashii", "らしい",
    )

    fun requiredInflectionFor(patternName: String): Inflection? {
        val key = normalize(patternName)
        return when {
            key in MASU_STEM_PATTERNS -> Inflection.MASU_STEM
            key in TE_FORM_PATTERNS -> Inflection.TE_FORM
            key in PLAIN_DICT_PATTERNS -> Inflection.PLAIN_DICT
            else -> null
        }
    }

    fun hasRule(patternName: String): Boolean = requiredInflectionFor(patternName) != null

    private fun normalize(patternName: String): String =
        patternName.trim().lowercase().replace('_', ' ').replace("　", " ").trim()
}
