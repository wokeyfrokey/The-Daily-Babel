package com.dailybabel.shared.domain.newspaper

/**
 * The six standing newsroom desks (spec 10 §1).
 *
 * Every minigame maps to one editorial role so the Edition Dashboard, the
 * full-screen minigame page header and the Reader Grading recap stay diegetic
 * and stable across infinite editions. Copy is fixed English desk copy from
 * the spec — the Japanese title is the masthead label.
 */
enum class NewsroomRole(
    val titleEn: String,
    val titleJa: String,
    val description: String,
    val minigameType: String,
) {
    NEWS_LIBRARIAN(
        titleEn = "The News Librarian",
        titleJa = "資料係",
        description = "Pulls returning clippings from the archive. " +
            "Listen and lock in yesterday's words.",
        minigameType = "morning_clipping",
    ),
    COMPOSITOR(
        titleEn = "The Compositor",
        titleJa = "植字工",
        description = "Sets the lead type. Snap the headline chunks into order " +
            "before press time.",
        minigameType = "headline_press",
    ),
    GALLEY_PROOFREADER(
        titleEn = "The Galley Proofreader",
        titleJa = "校正係",
        description = "Checks fresh proof sheets with a loupe. " +
            "Focus the blurred kanji to its true reading.",
        minigameType = "kanji_magnifier",
    ),
    COPY_EDITOR(
        titleEn = "The Copy Editor",
        titleJa = "校閲記者",
        description = "Spots grammar slips in junior drafts. " +
            "Tap the red mark to fix the broken link.",
        minigameType = "red_pen",
    ),
    BEAT_REPORTER(
        titleEn = "The Beat Reporter",
        titleJa = "取材記者",
        description = "Separates street interviews from formal print copy. " +
            "Sort each strip by voice.",
        minigameType = "quote_vs_column",
    ),
    MANAGING_EDITOR(
        titleEn = "The Managing Editor",
        titleJa = "整理部長",
        description = "Checks story continuity. Link the highlighted clue back " +
            "to who or what it means.",
        minigameType = "anaphora",
    );

    companion object {
        /** `newspaper_blocks.minigame_type` -> desk, or `null` for an unknown plugin. */
        fun fromMinigameType(minigameType: String): NewsroomRole? =
            entries.firstOrNull { it.minigameType == minigameType.trim() }
    }
}
