# 02 — Shared KMP Domain Engine Specification (v5.0.0) (`shared/src/commonMain/`)

> **Version:** `5.0.0` (Iterative Update over M5 Vertical Slice)
> **Scope:** Pure Kotlin business logic shared across Android, iOS (Swift), and Web. **Zero platform imports (`android.*`, `java.*`) allowed.**
> **v5.0.0 Focus:** Adds the 3-stage Edition Session state machine (`Dashboard -> ActiveMinigame -> DistributionGrading`), upgrades polymorphic `MinigamePayload` contracts with *Daily Babel* editorial desk metadata and Zero-English contextual fields, and specifies session-scoped Reader Grading telemetry.

---

## 1. Dual-Track SM-2 & Kumon Scaffolding Fade (`domain/srs/`)

### Data Model
```kotlin
enum class ItemType { KANA, KANJI, LEX, GRAMMAR }
enum class KumonStage(val level: Int) { GUIDED(1), SEMI_SCAFFOLDED(2), BLIND_MASTERY(3) }

data class SrsReviewResult(
    val firstTrySuccess: Boolean,
    val usedHint: Boolean,
    val wrongOrderCount: Int
)
```

### Algorithm Rules (`DualTrackSm2Engine.kt`)
1. **Dual-Track Isolation:** Missing a word's reading/meaning updates `ItemType.LEX` or `ItemType.KANJI` only. Missing a grammar socket or red-pen repair updates `ItemType.GRAMMAR` only—never penalizing known words in the same sentence.
2. **Quality Score (`q` from `0` to `5`) with Kumon Penalty:**
   * `firstTrySuccess && !usedHint && wrongOrderCount == 0` $\rightarrow$ `q = 5` (Clean mastery; eligible to advance `kumonStage`).
   * `firstTrySuccess && usedHint` $\rightarrow$ `q = 3` (Hint penalty: interval grows slowly, `kumonStage` does **not** advance).
   * `!firstTrySuccess || wrongOrderCount > 0` $\rightarrow$ `q = 2` (Lapse: resets `repetitions = 0`, `intervalDays = 1`, drops `easeFactor`, and keeps item in short-term relearning).
3. **Standard SM-2 Update:**
   * If `q < 3`: `repetitions = 0`, `intervalDays = 1`.
   * If `q >= 3`:
     * `repetitions == 0` $\rightarrow$ `intervalDays = 1`
     * `repetitions == 1` $\rightarrow$ `intervalDays = 6`
     * `repetitions >= 2` $\rightarrow$ `intervalDays = round(intervalDays * easeFactor)`
     * `repetitions += 1`
   * `easeFactor = max(1.3, easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))`
4. **Kumon Stage Escalation:**
   * Advance `GUIDED (1) -> SEMI_SCAFFOLDED (2)` after 2 consecutive `q == 5` reviews.
   * Advance `SEMI_SCAFFOLDED (2) -> BLIND_MASTERY (3)` after 2 consecutive `q == 5` reviews in Stage 2.

---

## 2. Morphophonemic Attachment Validator (`domain/grammar/MorphophonemicValidator.kt`)

Deterministic rule engine backing **Headline Press** (word sockets) and **Fact-Checker's Red Pen**:

1. **Verb Class Validation:** Never infer `ru_verb` vs. `u_verb` from `-iru`/`-eru` endings; always read `pos_tag` from `lexical_items`.
   * Require `masu_stem` before `tai`, `sugiru`, `nikui`, `nagara` (simultaneous).
   * Require `te_form` (enforcing `iku -> itte`) before `iru`, `miru`, `oku`, `mo ii`.
   * Require `plain_dict` / `nai_form` / `ta_form` before `koto`, `hazu da`, `kamoshirenai`, `rashii`.
2. **I-Adjective Copula Block:** Strictly reject `da` or `darō` after an `i_adj` dictionary form (`*takai da`); allow `desu`/`deshō` or `ku_form` (`takaku nai`, irregular `ii -> yoku`).
3. **Adjectival Nouns:** Enforce `na` (`kirei na`) vs. `no` (`byōki no`, `hontō no`) prenominally.
4. **Polarity & Subordination:**
   * If clause contains `shika` or `interrogative + mo`, require a negative predicate.
   * Block `yo`/`ne` inside `kara`/`keredo` subordinate clauses.
5. **Rendaku Guardrail:** Never auto-generate compound readings; validate strictly against stored JMdict readings.

---

## 3. Pure-Kotlin Circle-Drag Stroke Engine (`domain/stroke/`)

Because Android `PathMeasure` is not cross-platform, implement stroke geometry in pure Kotlin:

* **`SvgPathSampler.kt`:** Parses KanjiVG SVG commands (`M`, `c`, `C`, `s`, `S`, `l`, `L`) into normalized `(x: Float, y: Float)` polylines in `0.0f..1.0f` space (KanjiVG viewBox is `0 0 109 109`).
* **`CircleDragValidator.kt`:**
  * Tracks `currentStrokeIndex` (`0 until totalStrokes`) and `progressIndex` along the active stroke's sampled points.
  * **Thumb-Friendly Hitbox:** Accept touch coordinates within `tolerance = 0.14f` (normalized) of the next target point; auto-complete micro-strokes (length `< 0.08f`) on tap/short drag near start point.
  * **Wrong-Order / Off-Path Penalty:** If the user drags near a *future* stroke's start point instead of `currentStrokeIndex`, increment `wrongOrderCount`, emit `StrokeFeedback.WrongOrder(expectedStrokeIndex)`, and pass the penalty to `DualTrackSm2Engine`.
  * **Kumon Visual Mode:**
    * `Stage 1 (GUIDED)`: Render full ghost path + animated start circle.
    * `Stage 2 (SEMI_SCAFFOLDED)`: Render numbered start circle only.
    * `Stage 3 (BLIND_MASTERY)`: Blank grid (validate against stored stroke coordinates).

---

## 4. Newsroom Roles, Edition State Machine & v5.0.0 Payloads (`domain/newspaper/`)

### 4.1 *The Daily Babel* Editorial Masthead Roles
Every minigame maps to a standing newsroom desk so the **Edition Dashboard** and **Reader Grading** recap stay consistent across infinite editions:

```kotlin
enum class NewsroomRole(
    val titleEn: String,
    val titleJa: String,
    val minigameType: String
) {
    NEWS_LIBRARIAN("News Librarian", "資料係", "morning_clipping"),
    COMPOSITOR("Compositor", "植字工", "headline_press"),
    GALLEY_PROOFREADER("Galley Proofreader", "校正係", "kanji_magnifier"),
    COPY_EDITOR("Copy Editor", "校閲記者", "red_pen"),
    BEAT_REPORTER("Beat Reporter", "取材記者", "quote_vs_column"),
    MANAGING_EDITOR("Managing Editor", "整理部長", "anaphora")
}
```

### 4.2 Edition Session State Machine (`EditionStateHolder.kt`)
Replaces the single-feed completion model with a 3-stage hub-and-spoke flow:

```kotlin
sealed interface EditionSessionState {
    data class Dashboard(
        val edition: NewspaperEdition,
        val desks: List<DeskTaskCard>,
        val percentComplete: Int,
        val isReadyForPress: Boolean // true when percentComplete == 100
    ) : EditionSessionState

    data class ActiveMinigame(
        val editionId: Long,
        val block: NewspaperBlock,
        val role: NewsroomRole,
        val payload: MinigamePayload
    ) : EditionSessionState

    data class DistributionGrading(
        val edition: NewspaperEdition,
        val summary: EditionGradingSummary
    ) : EditionSessionState
}
```

* **Auto-Advance to Distribution:** When `onBlockCompleted(blockId, result)` persists completion in `edition_progress` and `percentComplete` reaches `100`, `EditionStateHolder` transitions to `DistributionGrading` (or enables the **"Go to Press"** CTA on the dashboard if re-opened).

### 4.3 Updated Polymorphic Payloads (`MinigamePayload.kt`)
All 6 payloads preserve the `"type"` discriminator while enforcing v5.0.0 contextual fields:

```kotlin
enum class SyntacticRole { TOPIC, BODY, ENDING }

@Serializable
sealed interface MinigamePayload {
    @Serializable @SerialName("morning_clipping")
    data class MorningClipping(
        val cards: List<ClippingCard> // Intact words/predicates only; no bare particles/punctuation
    ) : MinigamePayload

    @Serializable @SerialName("headline_press")
    data class HeadlinePress(
        val tiles: List<WordTile>,
        val slotRoles: List<SyntacticRole>, // Maps each slot to TOPIC / BODY / ENDING
        val sceneBadgeId: String
    ) : MinigamePayload

    @Serializable @SerialName("kanji_magnifier")
    data class KanjiMagnifier(
        val contextSentence: String,        // 2-3 sentence clipping (never blank)
        val targetSpan: TextSpan,
        val correctReading: String,
        val distractors: List<String>       // Length-matched, plausible readings
    ) : MinigamePayload

    @Serializable @SerialName("red_pen")
    data class RedPen(
        val draftSentence: String,          // Contains the injected ungrammatical mutatedToken
        val errorSpan: TextSpan,
        val mutatedToken: String,
        val correctToken: String,           // Guaranteed != mutatedToken
        val options: List<String>,
        val ruleId: String,
        val diagnosticJa: String            // Concise 1-line Japanese diagnostic
    ) : MinigamePayload

    @Serializable @SerialName("quote_vs_column")
    data class QuoteVsColumn(
        val strips: List<RegisterStrip>     // Contrasts written journalistic plain form vs spoken register
    ) : MinigamePayload

    @Serializable @SerialName("anaphora")
    data class Anaphora(
        val paragraphText: String,          // Multi-clause/sentence context
        val targetSpan: TextSpan,           // Omitted-subject verb or demonstrative
        val antecedentSpan: TextSpan,       // Preceding noun/topic (never == targetSpan)
        val candidateSpans: List<TextSpan>
    ) : MinigamePayload
}
```

---

## 5. Session-Scoped Reader Grading (`domain/telemetry/SrsTelemetryRepository.kt`)

Supports the **Distribution & Reader Grading** finale without punitive hearts or game-over states:

```kotlin
data class ErrorCategoryBreakdown(
    val category: String, // 'stroke_order' | 'hiraganization' | 'attachment' | 'register'
    val mistakeCount: Int,
    val sampleItemRefIds: List<String>
)

data class EditionGradingSummary(
    val editionId: Long,
    val totalBlocks: Int,
    val firstTryCleanCount: Int,
    val hintAssistedCount: Int,
    val readerVerdictTier: ReaderVerdictTier, // e.g., FRONT_PAGE_HIT, SOLID_PRINT, NEEDS_SECOND_PASS
    val mistakeBreakdowns: List<ErrorCategoryBreakdown>,
    val dueRipKanjiCount: Int
)
```

* **`getEditionGradingSummary(editionId: Long)`:** Queries `player_mistake_logs WHERE edition_id = :editionId` and groups failures by `error_category`. Zero-mistake runs earn `FRONT_PAGE_HIT`, mixed runs surface targeted `ErrorCategoryBreakdown` cards, and `dueRipKanjiCount` links directly to **THE RIP** when `hiraganization` or `stroke_order` errors occurred.

---

## 6. Platform Bridges (`platform/`)

```kotlin
// shared/src/commonMain/kotlin/com/monolith/shared/platform/PlatformBridges.kt
expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

interface SpeechEngine {
    fun isJapaneseAvailable(): Boolean
    fun speak(text: String, speechRate: Float = 1.0f)
    fun stop()
}
```
* **`androidMain`:** Implements `AndroidSqliteDriver` copying `assets/japanese_news.db` (or `daily_babel.db`) on first launch, and `AndroidSpeechEngine` wrapping `android.speech.tts.TextToSpeech` (`Locale.JAPANESE`).
