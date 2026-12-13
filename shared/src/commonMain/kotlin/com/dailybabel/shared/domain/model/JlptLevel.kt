package com.dailybabel.shared.domain.model

/**
 * JLPT tier vocabulary shared by the newspaper selector and the Home
 * placement benchmarks (M7: N5-N1).
 *
 * Tiers are deliberately plain strings because `newspaper_editions.jlpt_level`
 * is a frozen schema column (`PRAGMA user_version = 1`); this object only
 * centralises validation and ordering so no StateHolder or UI repeats the
 * literal list.
 */
object JlptLevel {
    const val N5: String = "N5"
    const val N4: String = "N4"
    const val N3: String = "N3"
    const val N2: String = "N2"
    const val N1: String = "N1"

    /** Easier-to-harder order, matching the newspaper selector. */
    val ALL: List<String> = listOf(N5, N4, N3, N2, N1)

    /** Every fresh install starts on the N5 baseline. */
    val DEFAULT_UNLOCKED: Set<String> = setOf(N5)

    /** Canonical tier for [level], or `null` for "All" / unknown values. */
    fun normalize(level: String?): String? {
        val trimmed = level?.trim()?.uppercase() ?: return null
        return trimmed.takeIf { it in ALL }
    }

    /** Next harder tier, or `null` when [level] is N1 / unknown. */
    fun next(level: String?): String? {
        val index = ALL.indexOf(normalize(level))
        return when {
            index < 0 || index >= ALL.lastIndex -> null
            else -> ALL[index + 1]
        }
    }
}
