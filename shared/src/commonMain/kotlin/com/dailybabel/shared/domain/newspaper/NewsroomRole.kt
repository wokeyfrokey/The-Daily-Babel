package com.dailybabel.shared.domain.newspaper

/**
 * The six standing newsroom desks (spec 10 §1) with the cast bible attached
 * (spec 13 §1–2: Luis, Remy, Aaron, Zack, Joshua, Alphonse).
 *
 * Every minigame maps to one editorial role so the Edition Dashboard, the
 * full-screen minigame page header and the Reader Grading recap stay diegetic
 * and stable across infinite editions. In-app copy is Japanese-first: the
 * desk speaks via [quipJa] (ultra-short, one line, spec 13 tone rule) and
 * [titleJa]; the English fields ([titleEn], [characterNameEn], [description])
 * are drawer-only glosses rendered behind `LocalEnglishVisible`.
 */
enum class NewsroomRole(
    val titleEn: String,
    val titleJa: String,
    val description: String,
    val minigameType: String,
    val characterNameEn: String,
    val characterNameJa: String,
    val quipJa: String,
) {
    NEWS_LIBRARIAN(
        titleEn = "The News Librarian",
        titleJa = "資料係",
        description = "Pulls returning clippings from the archive. " +
            "Listen and lock in yesterday's words.",
        minigameType = "morning_clipping",
        characterNameEn = "Luis",
        characterNameJa = "ルイス",
        quipJa = "きのうの切り抜きを見つけたよ。まず、聴いてみよう。",
    ),
    COMPOSITOR(
        titleEn = "The Compositor",
        titleJa = "植字工",
        description = "Sets the lead type. Snap the headline chunks into order " +
            "before press time.",
        minigameType = "headline_press",
        characterNameEn = "Remy",
        characterNameJa = "レミー",
        quipJa = "活字があたたかいうちに、見出しをはめ込もう。",
    ),
    GALLEY_PROOFREADER(
        titleEn = "The Galley Proofreader",
        titleJa = "校正係",
        description = "Checks fresh proof sheets with a loupe. " +
            "Focus the blurred kanji to its true reading.",
        minigameType = "kanji_magnifier",
        characterNameEn = "Aaron",
        characterNameJa = "アーロン",
        quipJa = "印刷がにじんでいる。正しい読みをピント合わせしよう。",
    ),
    COPY_EDITOR(
        titleEn = "The Copy Editor",
        titleJa = "校閲記者",
        description = "Spots grammar slips in junior drafts. " +
            "Tap the red mark to fix the broken link.",
        minigameType = "red_pen",
        characterNameEn = "Zack",
        characterNameJa = "ザック",
        quipJa = "新人の下書きにはがれがある。赤い印をタップして直そう。",
    ),
    BEAT_REPORTER(
        titleEn = "The Beat Reporter",
        titleJa = "取材記者",
        description = "Separates street interviews from formal print copy. " +
            "Sort each strip by voice.",
        minigameType = "quote_vs_column",
        characterNameEn = "Joshua",
        characterNameJa = "ジョシュア",
        quipJa = "引用と原稿がまざった。いっしょに仕分けしてくれ。",
    ),
    MANAGING_EDITOR(
        titleEn = "The Managing Editor",
        titleJa = "整理部長",
        description = "Checks story continuity. Link the highlighted clue back " +
            "to who or what it means.",
        minigameType = "anaphora",
        characterNameEn = "Alphonse",
        characterNameJa = "アルフォンス",
        quipJa = "記事に糸が足りない。だれが何をしたか、つなごう。",
    );

    companion object {
        /** `newspaper_blocks.minigame_type` -> desk, or `null` for an unknown plugin. */
        fun fromMinigameType(minigameType: String): NewsroomRole? =
            entries.firstOrNull { it.minigameType == minigameType.trim() }
    }
}
