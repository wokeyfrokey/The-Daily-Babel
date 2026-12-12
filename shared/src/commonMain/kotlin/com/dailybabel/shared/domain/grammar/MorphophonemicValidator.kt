package com.dailybabel.shared.domain.grammar

/**
 * Deterministic morphophonemic attachment validator (spec 02 §2).
 *
 * Backs Headline Press word sockets and the Fact-Checker's Red Pen. Every rule
 * is a pure inspection of curated metadata plus the produced surface string —
 * there is no heuristic guessing from how a word happens to end.
 */
class MorphophonemicValidator : GrammarValidator {

    override fun inflect(entry: LexicalEntry, inflection: Inflection): String? =
        entry.forms.formFor(inflection)
            ?: JapaneseConjugator.conjugate(entry.plainDictForm, entry.partOfSpeech, inflection)

    override fun validateAttachment(attachment: GrammarAttachment): ValidationResult {
        val violations = mutableListOf<GrammarViolation>()
        val entry = attachment.lexicalEntry
        val pos = entry.partOfSpeech

        if (pos == PartOfSpeech.UNKNOWN) {
            violations += GrammarViolation(
                code = GrammarViolationCode.UNKNOWN_PART_OF_SPEECH,
                message = "Unknown pos_tag '${entry.posTag}' for '${entry.surface}'.",
                offendingUnit = entry.posTag,
            )
            return ValidationResult(violations)
        }

        val required = attachment.requiredInflection
            ?: attachment.patternName?.let(GrammarAttachmentRules::requiredInflectionFor)

        if (required == null && attachment.patternName != null) {
            violations += GrammarViolation(
                code = GrammarViolationCode.UNKNOWN_GRAMMAR_PATTERN,
                message = "No attachment rule for pattern '${attachment.patternName}'.",
                offendingUnit = attachment.patternName,
            )
        }

        if (required != null) {
            val produced = attachment.producedForm.trim()
            val expected = inflect(entry, required)
            if (expected != null && produced != expected) {
                violations += GrammarViolation(
                    code = GrammarViolationCode.WRONG_INFLECTION,
                    message = "'$produced' is not the ${required.name.lowercase()} of " +
                        "'${entry.plainDictForm}' (expected '$expected').",
                    offendingUnit = produced,
                )
            }
        }

        when (attachment.polarityConstraint) {
            PolarityConstraint.NEGATIVE_ONLY -> if (!attachment.predicateIsNegative) {
                violations += GrammarViolation(
                    code = GrammarViolationCode.POLARITY,
                    message = "Pattern '${attachment.patternName}' requires a negative predicate.",
                    offendingUnit = attachment.producedForm,
                )
            }
            PolarityConstraint.POSITIVE_ONLY -> if (attachment.predicateIsNegative) {
                violations += GrammarViolation(
                    code = GrammarViolationCode.POLARITY,
                    message = "Pattern '${attachment.patternName}' requires an affirmative predicate.",
                    offendingUnit = attachment.producedForm,
                )
            }
            PolarityConstraint.ANY -> Unit
        }

        return ValidationResult(violations)
    }

    override fun validateClause(clause: Clause): ValidationResult {
        val violations = mutableListOf<GrammarViolation>()
        violations += checkIAdjectiveCopula(clause)
        violations += checkAdjectivalNounLinkers(clause)
        violations += checkPolarity(clause)
        violations += checkSubordinateInterjections(clause)
        return ValidationResult(violations)
    }

    override fun validateCompoundReading(compound: CompoundReading): ValidationResult {
        val stored = compound.storedReading
            ?: return ValidationResult(
                listOf(
                    GrammarViolation(
                        code = GrammarViolationCode.MISSING_STORED_READING,
                        message = "No stored JMdict reading for '${compound.components.joinToString("+")}'; " +
                            "rendaku readings may never be generated.",
                    ),
                ),
            )
        if (compound.candidateReading.trim() != stored.trim()) {
            return ValidationResult(
                listOf(
                    GrammarViolation(
                        code = GrammarViolationCode.RENDAKU,
                        message = "Reading '${compound.candidateReading}' does not match the stored " +
                            "reading '$stored'.",
                        offendingUnit = compound.candidateReading,
                    ),
                ),
            )
        }
        return ValidationResult.VALID
    }

    // ------------------------------------------------------------------
    // Rule helpers
    // ------------------------------------------------------------------

    /** Rule 2: `*takai da` is ungrammatical; `takai desu` / `takaku nai` are fine. */
    private fun checkIAdjectiveCopula(clause: Clause): List<GrammarViolation> {
        val violations = mutableListOf<GrammarViolation>()
        val tokens = clause.tokens
        for (index in 0 until tokens.lastIndex) {
            val current = tokens[index]
            if (current.partOfSpeech != PartOfSpeech.I_ADJ) continue
            val next = tokens[index + 1].surface.trim()
            if (next in FORBIDDEN_I_ADJ_COPULAS) {
                violations += GrammarViolation(
                    code = GrammarViolationCode.I_ADJ_COPULA,
                    message = "I-adjective '${current.surface}' cannot take the copula '$next'; " +
                        "use です/でしょう or the く-form.",
                    offendingUnit = "${current.surface}$next",
                )
            }
        }
        return violations
    }

    /** Rule 3: adjectival nouns take the curated `na` or `no` linker, never the other. */
    private fun checkAdjectivalNounLinkers(clause: Clause): List<GrammarViolation> {
        val violations = mutableListOf<GrammarViolation>()
        val tokens = clause.tokens
        for (index in 0 until tokens.lastIndex) {
            val current = tokens[index]
            if (current.partOfSpeech != PartOfSpeech.NA_ADJ) continue
            val expected = when (current.prenominalParticle) {
                PrenominalParticle.NA -> "な"
                PrenominalParticle.NO -> "の"
                PrenominalParticle.NOT_APPLICABLE -> continue
            }
            val actual = tokens[index + 1].surface.trim()
            if (actual != expected && actual in LINKER_PARTICLES) {
                violations += GrammarViolation(
                    code = GrammarViolationCode.ADJ_NOUN_PARTICLE,
                    message = "Adjectival noun '${current.surface}' requires '$expected', not '$actual'.",
                    offendingUnit = "${current.surface}$actual",
                )
            }
        }
        return violations
    }

    /**
     * Rule 4a: `しか` and interrogative + `も` require a negative predicate.
     */
    private fun checkPolarity(clause: Clause): List<GrammarViolation> {
        val hasShika = clause.surfaces.any { it in SHIKA }
        val hasWhMo = clause.tokens.indices.any { index ->
            val token = clause.tokens[index].surface.trim()
            val following = clause.tokens.getOrNull(index + 1)?.surface?.trim()
            token in INTERROGATIVES && following in MO
        }
        if (!hasShika && !hasWhMo) return emptyList()

        val predicate = clause.tokens.lastOrNull { it.isPredicate } ?: return emptyList()
        if (predicate.isNegative) return emptyList()

        return listOf(
            GrammarViolation(
                code = GrammarViolationCode.POLARITY,
                message = "${if (hasShika) "しか" else "interrogative + も"} requires a negative predicate, " +
                    "but '${predicate.surface}' is affirmative.",
                offendingUnit = predicate.surface,
            ),
        )
    }

    /**
     * Rule 4b: sentence-final `よ` / `ね` may not appear inside a
     * `から` / `けれど` subordinate clause (they close the matrix clause).
     *
     * Punctuation (`。`) starts a new matrix clause and resets the scan.
     */
    private fun checkSubordinateInterjections(clause: Clause): List<GrammarViolation> {
        val violations = mutableListOf<GrammarViolation>()
        for (segment in splitOnClauseBoundary(clause.surfaces)) {
            val subordinators = segment.indices.filter { segment[it] in SUBORDINATORS }
            if (subordinators.isEmpty()) continue
            for (index in segment.indices) {
                if (segment[index] !in INTERJECTIONS) continue
                val enclosing = subordinators.any { it > index }
                if (enclosing) {
                    violations += GrammarViolation(
                        code = GrammarViolationCode.SUBORDINATE_INTERJECTION,
                        message = "'${segment[index]}' may not appear inside a subordinate clause.",
                        offendingUnit = segment[index],
                    )
                }
            }
        }
        return violations
    }

    private fun splitOnClauseBoundary(surfaces: List<String>): List<List<String>> {
        val segments = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        for (surface in surfaces) {
            current += surface
            if (surface in CLAUSE_BOUNDARIES) {
                segments += current
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) segments += current
        return segments
    }

    private companion object {
        val FORBIDDEN_I_ADJ_COPULAS = setOf("だ", "だろ", "だろう", "da", "darou", "darō")
        val LINKER_PARTICLES = setOf("な", "の", "na", "no")
        val SHIKA = setOf("しか", "shika")
        val MO = setOf("も", "mo")
        val INTERROGATIVES = setOf(
            "だれ", "誰", "なに", "何", "どこ", "いつ", "どれ", "なぜ", "どう",
            "dare", "nani", "doko", "itsu", "dore", "naze", "dou",
        )
        val INTERJECTIONS = setOf("よ", "ね", "よね", "yo", "ne")
        val SUBORDINATORS = setOf(
            "から", "けれど", "けれども", "けど", "ので",
            "kara", "keredo", "keredomo", "kedo", "node",
        )
        val CLAUSE_BOUNDARIES = setOf("。", "、", ".", ",", "！", "？", "!", "?")
    }
}
