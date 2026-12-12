package com.dailybabel.shared.domain.grammar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * M3A: Morphophonemic attachment rules (spec 02 §2).
 */
class MorphophonemicValidatorTest {

    private val validator = MorphophonemicValidator()

    private fun entry(
        surface: String,
        posTag: String,
        plain: String = surface,
        masu: String? = null,
        te: String? = null,
        particle: PrenominalParticle = PrenominalParticle.NOT_APPLICABLE,
    ) = LexicalEntry(
        itemId = "lex:1",
        surface = surface,
        posTag = posTag,
        forms = LexicalForms(plainDict = plain, masuStem = masu, teForm = te),
        prenominalParticle = particle,
    )

    private fun attachment(
        entry: LexicalEntry,
        produced: String,
        pattern: String? = null,
        inflection: Inflection? = null,
        polarity: PolarityConstraint = PolarityConstraint.ANY,
        predicateNegative: Boolean = false,
    ) = GrammarAttachment(
        lexicalEntry = entry,
        producedForm = produced,
        requiredInflection = inflection,
        patternName = pattern,
        polarityConstraint = polarity,
        predicateIsNegative = predicateNegative,
    )

    // ------------------------------------------------------------------
    // Rule 1: verb class comes from pos_tag, never from the ending
    // ------------------------------------------------------------------

    @Test
    fun `iku becomes itte not iite`() {
        val iku = entry("いく", "u_verb")
        assertTrue(
            validator.validateAttachment(attachment(iku, "いって", inflection = Inflection.TE_FORM)).isValid,
        )
        val wrong = validator.validateAttachment(
            attachment(iku, "いいて", inflection = Inflection.TE_FORM),
        )
        assertFalse(wrong.isValid)
        assertTrue(wrong.hasCode(GrammarViolationCode.WRONG_INFLECTION))
    }

    @Test
    fun `ichidan taberu takes the simple te form`() {
        val taberu = entry("たべる", "ru_verb")
        assertTrue(
            validator.validateAttachment(attachment(taberu, "たべて", inflection = Inflection.TE_FORM)).isValid,
        )
        assertFalse(
            validator.validateAttachment(attachment(taberu, "たべって", inflection = Inflection.TE_FORM)).isValid,
        )
    }

    @Test
    fun `godan kaku takes the 促音便 style te form`() {
        val kaku = entry("かく", "u_verb")
        assertTrue(
            validator.validateAttachment(attachment(kaku, "かいて", inflection = Inflection.TE_FORM)).isValid,
        )
    }

    @Test
    fun `same surface kaeru conjugates differently by pos_tag`() {
        val godan = entry("かえる", "u_verb")
        val ichidan = entry("かえる", "ru_verb")
        assertEquals("かえり", validator.inflect(godan, Inflection.MASU_STEM))
        assertEquals("かえ", validator.inflect(ichidan, Inflection.MASU_STEM))
    }

    @Test
    fun `tai requires the masu stem`() {
        val taberu = entry("たべる", "ru_verb")
        assertTrue(validator.validateAttachment(attachment(taberu, "たべ", pattern = "tai")).isValid)
        val dict = validator.validateAttachment(attachment(taberu, "たべる", pattern = "tai"))
        assertFalse(dict.isValid)
        assertTrue(dict.hasCode(GrammarViolationCode.WRONG_INFLECTION))
    }

    @Test
    fun `te iru requires the te form`() {
        val yomu = entry("よむ", "u_verb")
        assertTrue(validator.validateAttachment(attachment(yomu, "よんで", pattern = "iru")).isValid)
        assertFalse(validator.validateAttachment(attachment(yomu, "よみ", pattern = "iru")).isValid)
    }

    @Test
    fun `unknown pattern is reported explicitly`() {
        val taberu = entry("たべる", "ru_verb")
        val result = validator.validateAttachment(attachment(taberu, "たべ", pattern = "not_a_pattern"))
        assertTrue(result.hasCode(GrammarViolationCode.UNKNOWN_GRAMMAR_PATTERN))
    }

    @Test
    fun `unknown pos tag fails closed`() {
        val mystery = entry("なぞ", "mystery_word")
        val result = validator.validateAttachment(
            attachment(mystery, "なぞ", inflection = Inflection.PLAIN_DICT),
        )
        assertTrue(result.hasCode(GrammarViolationCode.UNKNOWN_PART_OF_SPEECH))
    }

    // ------------------------------------------------------------------
    // Rule 2: i-adjective copula
    // ------------------------------------------------------------------

    @Test
    fun `takai da is rejected`() {
        val result = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("たかい", "i_adj"),
                    ClauseToken("だ"),
                ),
            ),
        )
        assertFalse(result.isValid)
        assertTrue(result.hasCode(GrammarViolationCode.I_ADJ_COPULA))
    }

    @Test
    fun `takai desu is allowed`() {
        val result = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("たかい", "i_adj"),
                    ClauseToken("です"),
                ),
            ),
        )
        assertTrue(result.isValid)
    }

    @Test
    fun `takaku nai is allowed and ii inflects to yoku`() {
        val takai = entry("たかい", "i_adj")
        assertEquals("たかく", validator.inflect(takai, Inflection.KU_FORM))

        val ii = entry("いい", "i_adj")
        assertEquals("よく", validator.inflect(ii, Inflection.KU_FORM))

        val result = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("たかく", "i_adj"),
                    ClauseToken("ない", isPredicate = true, isNegative = true),
                ),
            ),
        )
        assertTrue(result.isValid)
    }

    // ------------------------------------------------------------------
    // Rule 3: adjectival nouns na vs no
    // ------------------------------------------------------------------

    @Test
    fun `kirei na is accepted but kirei no is rejected`() {
        val kirei = ClauseToken("きれい", "na_adj", prenominalParticle = PrenominalParticle.NA)
        val good = validator.validateClause(
            Clause(listOf(kirei, ClauseToken("な"), ClauseToken("はな"))),
        )
        assertTrue(good.isValid)

        val bad = validator.validateClause(
            Clause(listOf(kirei, ClauseToken("の"), ClauseToken("はな"))),
        )
        assertFalse(bad.isValid)
        assertTrue(bad.hasCode(GrammarViolationCode.ADJ_NOUN_PARTICLE))
    }

    @Test
    fun `byouki no is accepted and byouki na is rejected`() {
        val byouki = ClauseToken("びょうき", "na_adj", prenominalParticle = PrenominalParticle.NO)
        assertTrue(
            validator.validateClause(Clause(listOf(byouki, ClauseToken("の"), ClauseToken("とき")))).isValid,
        )
        assertTrue(
            validator.validateClause(Clause(listOf(byouki, ClauseToken("な"), ClauseToken("とき"))))
                .hasCode(GrammarViolationCode.ADJ_NOUN_PARTICLE),
        )
    }

    @Test
    fun `shizuka na machi is accepted but shizuka no machi is rejected`() {
        val shizuka = ClauseToken("静か", "na_adj", prenominalParticle = PrenominalParticle.NA)
        val town = ClauseToken("町", "noun")

        assertTrue(
            validator.validateClause(Clause(listOf(shizuka, ClauseToken("な"), town))).isValid,
        )

        val wrong = validator.validateClause(Clause(listOf(shizuka, ClauseToken("の"), town)))
        assertFalse(wrong.isValid)
        assertTrue(wrong.hasCode(GrammarViolationCode.ADJ_NOUN_PARTICLE))
        // Structured pedagogical feedback, never an exception.
        assertTrue(wrong.violations.single().message.contains("静か"))
    }

    // ------------------------------------------------------------------
    // Rule 4: polarity & subordination
    // ------------------------------------------------------------------

    @Test
    fun `shika requires a negative predicate`() {
        val positive = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("しか"),
                    ClauseToken("ある", isPredicate = true, isNegative = false),
                ),
            ),
        )
        assertTrue(positive.hasCode(GrammarViolationCode.POLARITY))

        val negative = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("しか"),
                    ClauseToken("ない", isPredicate = true, isNegative = true),
                ),
            ),
        )
        assertTrue(negative.isValid)
    }

    @Test
    fun `interrogative plus mo requires a negative predicate`() {
        val positive = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("だれ"),
                    ClauseToken("も"),
                    ClauseToken("いる", isPredicate = true, isNegative = false),
                ),
            ),
        )
        assertTrue(positive.hasCode(GrammarViolationCode.POLARITY))

        val negative = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("だれ"),
                    ClauseToken("も"),
                    ClauseToken("いない", isPredicate = true, isNegative = true),
                ),
            ),
        )
        assertTrue(negative.isValid)
    }

    @Test
    fun `yo may not appear inside a kara subordinate clause`() {
        val inside = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("じかん"),
                    ClauseToken("が"),
                    ClauseToken("ない"),
                    ClauseToken("よ"),
                    ClauseToken("から"),
                    ClauseToken("かえる"),
                ),
            ),
        )
        assertTrue(inside.hasCode(GrammarViolationCode.SUBORDINATE_INTERJECTION))

        val afterSubordinator = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("じかん"),
                    ClauseToken("が"),
                    ClauseToken("ない"),
                    ClauseToken("から"),
                    ClauseToken("かえる"),
                    ClauseToken("よ"),
                ),
            ),
        )
        assertTrue(afterSubordinator.isValid)
    }

    @Test
    fun `ne inside keredo is blocked`() {
        val result = validator.validateClause(
            Clause(
                listOf(
                    ClauseToken("あめ"),
                    ClauseToken("ね"),
                    ClauseToken("けれど"),
                    ClauseToken("いく"),
                ),
            ),
        )
        assertTrue(result.hasCode(GrammarViolationCode.SUBORDINATE_INTERJECTION))
    }

    // ------------------------------------------------------------------
    // Rule 5: rendaku against stored readings
    // ------------------------------------------------------------------

    @Test
    fun `generated rendaku reading is rejected`() {
        val result = validator.validateCompoundReading(
            CompoundReading(
                components = listOf("かみ", "かざ"),
                candidateReading = "かみかざ",
                storedReading = "かみかざり",
            ),
        )
        assertFalse(result.isValid)
        assertTrue(result.hasCode(GrammarViolationCode.RENDAKU))
    }

    @Test
    fun `matching stored reading passes`() {
        val result = validator.validateCompoundReading(
            CompoundReading(
                components = listOf("かみ", "かざ"),
                candidateReading = "かみかざり",
                storedReading = "かみかざり",
            ),
        )
        assertTrue(result.isValid)
    }

    @Test
    fun `missing stored reading fails closed`() {
        val result = validator.validateCompoundReading(
            CompoundReading(
                components = listOf("て", "かみ"),
                candidateReading = "てがみ",
                storedReading = null,
            ),
        )
        assertTrue(result.hasCode(GrammarViolationCode.MISSING_STORED_READING))
    }

    @Test
    fun `negative-only attachment rejects an affirmative predicate`() {
        val iku = entry("いく", "u_verb")
        val result = validator.validateAttachment(
            attachment(
                iku,
                "いき",
                inflection = Inflection.MASU_STEM,
                polarity = PolarityConstraint.NEGATIVE_ONLY,
                predicateNegative = false,
            ),
        )
        assertTrue(result.hasCode(GrammarViolationCode.POLARITY))
    }
}
