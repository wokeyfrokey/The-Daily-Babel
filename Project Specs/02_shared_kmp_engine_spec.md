# 02 — Shared KMP Domain Engine Specification (`shared/src/commonMain/`)

> **Scope:** Pure Kotlin business logic shared across Android, iOS (Swift), and Web. **Zero platform imports (`android.*`, `java.*`) allowed.**

---

## 1. Dual-Track SM-2 & Mastery-Based Scaffolding Fade (`domain/srs/`)

### Data Model
```kotlin
enum class ItemType { KANA, KANJI, LEX, GRAMMAR }
enum class MasteryStage(val level: Int) { GUIDED(1), SEMI_SCAFFOLDED(2), BLIND_MASTERY(3) }

data class SrsReviewResult(
    val firstTrySuccess: Boolean,
    val usedHint: Boolean,
    val wrongOrderCount: Int
)
```

### Algorithm Rules (`DualTrackSm2Engine.kt`)
1. **Dual-Track Isolation:** Missing a word's reading/meaning updates `ItemType.LEX` or `ItemType.KANJI` only. Missing a grammar socket or red-pen repair updates `ItemType.GRAMMAR` only—never penalizing known words in the same sentence.
2. **Quality Score (`q` from `0` to `5`) with Mastery Penalty:**
   * `firstTrySuccess && !usedHint && wrongOrderCount == 0` $\rightarrow$ `q = 5` (Clean mastery; eligible to advance `masteryStage`).
   * `firstTrySuccess && usedHint` $\rightarrow$ `q = 3` (Hint penalty: interval grows slowly, `masteryStage` does **not** advance).
   * `!firstTrySuccess || wrongOrderCount > 0` $\rightarrow$ `q = 2` (Lapse: resets `repetitions = 0`, `intervalDays = 1`, drops `easeFactor`, and keeps item in short-term relearning).
3. **Standard SM-2 Update:**
   * If `q < 3`: `repetitions = 0`, `intervalDays = 1`.
   * If `q >= 3`:
     * `repetitions == 0` $\rightarrow$ `intervalDays = 1`
     * `repetitions == 1` $\rightarrow$ `intervalDays = 6`
     * `repetitions >= 2` $\rightarrow$ `intervalDays = round(intervalDays * easeFactor)`
     * `repetitions += 1`
   * `easeFactor = max(1.3, easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))`
4. **Mastery Stage Escalation:**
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
  * **Mastery Visual Mode:**
    * `Stage 1 (GUIDED)`: Render full ghost path + animated start circle.
    * `Stage 2 (SEMI_SCAFFOLDED)`: Render numbered start circle only.
    * `Stage 3 (BLIND_MASTERY)`: Blank grid (validate against stored stroke coordinates).

---

## 4. Platform Bridges (`platform/`)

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
* **`androidMain`:** Implements `AndroidSqliteDriver` copying `assets/japanese_news.db` on first launch, and `AndroidSpeechEngine` wrapping `android.speech.tts.TextToSpeech` (`Locale.JAPANESE`).