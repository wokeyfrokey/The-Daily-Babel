# 11 — Furigana Visibility, Intentionality & Kanji Hint Toggle Specification (v5.0.0)

> **Version:** `5.0.0` (Addendum to `01`, `02`, `03`, and `09` v5.0.0)
> **Scope:** Eliminates ambiguity around missing *furigana* across all kanji-interactive screens, enforces 100% ruby markup coverage in `laboratory/` + `verifier/`, and mandates a consistent **Kanji Hint Toggle** (`あ` / ふりがな) on every page where the learner interacts with kanji.
> **Design Preservation Rule:** Uses existing `MonolithTheme` tokens (`paperElevated`, `inkPrimary`, `inkSecondary`, `hintAmber`, `inkHairline`, `furiganaRuby`) and `MonolithMotion.standardTransition` with zero visual theme changes. **Never renders romaji.**

---

## 1. Problem Statement: Ambiguous Missing Furigana

In earlier builds, *furigana* could disappear for three unrelated reasons—**Kumon Stage 2/3 fade**, **JLPT tier scaffolding rules (N3–N1)**, or **incomplete `[漢字|かな]` markup**—without any visual cue telling the learner *why* it was absent. As a result, learners could not tell whether missing ruby text was an intentional recall challenge or a rendering bug.

This specification establishes two hard rules:
1. **No Silent Missing Furigana:** Every kanji-containing string in `japanese_news.db` must carry complete `[漢字|かな]` ruby markup so furigana is always *available* when requested.
2. **Explicit Intentionality + Universal Toggle:** Whenever furigana is hidden by default, the UI must either mark the target word as an intentional test (`[ ？ ]`) or provide a visible **Kanji Hint Toggle** in the page's top bar.

---

## 2. Furigana Display Modes (`FuriganaRubyMode`)

Replace implicit boolean visibility with an explicit 4-state model in `shared/domain/models/FuriganaModels.kt`:

```kotlin
enum class FuriganaDisplayMode {
    VISIBLE,                // Ruby rendered above all kanji (e.g., N5 Stage 1 default)
    FADED_BY_MASTERY,       // Intentionally hidden due to Kumon Stage 2/3 or N3–N1 tier; toggleable via Hint
    TARGET_BLANKED_TEST,    // Intentionally replaced with [ ？ ] because this word's reading IS the puzzle
    LOCKED_BENCHMARK        // Intentionally disabled during a Benchmark Skip Test (explicitly badged)
}
```

### Visual Clarity Rules (`FuriganaRubyText.kt`)
1. **Intentional Test Target (`TARGET_BLANKED_TEST`):**
   * Used in **Kanji Magnifier** and **THE RIP (Contextual Hiraganization)** on the target *jukugo* only.
   * Renders a `[ ？ ]` placeholder badge in `furiganaRuby` size with a subtle `hintAmber` or `inkHairline` outline directly above the target kanji—making it unmistakable that the reading is intentionally withheld as the question.
2. **Mastery Fade (`FADED_BY_MASTERY`):**
   * When furigana is hidden by Kumon Stage 2/3 or higher JLPT tiers, the top bar displays the **Kanji Hint Toggle** in its `OFF` state (outlined pill, `inkSecondary` label `ふりがな OFF`) so the learner knows hiding is intentional and reversible.
3. **Zero Romaji Guardrail:**
   * `FuriganaRubyText.kt` must strictly render *hiragana* (or *katakana* for *katakana* readings) above kanji—never *romaji*.

---

## 3. Universal Kanji Hint Toggle (`KanjiHintToggle`)

### 3.1 Placement & Coverage
A consistent **Kanji Hint Toggle** (`あ` / `ふりがな`) must appear in the top bar of **every page that requires interacting with kanji**, positioned beside the `?` `ZeroEnglishHintDrawer` button:

| Screen / Route | Kanji Hint Toggle Behavior | Protects Target Puzzle? |
| :--- | :--- | :--- |
| **`MorningClippingPage`** (*News Librarian*) | Toggles furigana on the host sentence. | Target word's own ruby reveals only on Step 2 flip (or if Hint Toggle is forced ON). |
| **`HeadlinePressPage`** (*Compositor*) | Toggles furigana on all `MonolithWordTile`s in the Typesetter Tray and placed slots. | Yes (puzzle tests syntactic order, not reading). |
| **`KanjiMagnifierPage`** (*Galley Proofreader*) | Toggles furigana on **surrounding context kanji only**. | **Strict Guard:** Target *jukugo* remains `[ ？ ]` until solved so the toggle never auto-solves the question. |
| **`RedPenPage`** (*Copy Editor*) | Toggles furigana on the full `draftSentence` and stamp options. | Yes (puzzle tests particle/inflection attachment). |
| **`QuoteVsColumnPage`** (*Beat Reporter*) | Toggles furigana on all draggable sentence strips. | Yes (puzzle tests register contrast). |
| **`ReferenceLinkerPage`** (*Managing Editor*) | Toggles furigana across the multi-sentence paragraph. | Yes (puzzle tests anaphora tracking). |
| **`THE RIP` (`ui/therip/`)** | Toggles furigana on surrounding 2–3 sentence clipping context in Tab B (*Hiraganization*) and reference header in Tab A (*Stroke Drawer*). | **Strict Guard:** Target *jukugo* in Tab B remains `[ ？ ]` until solved. |
| **Benchmark Skip Tests** | Toggle is **visibly disabled** with a lock icon and `"テスト中 (No Ruby)"` badge (`LOCKED_BENCHMARK`) so learners know furigana is intentionally locked for placement verification. | Yes. |

### 3.2 Toggle States & Visual Feedback
* **Default State (`OFF` when faded, `ON` for N5 Stage 1):**
  * Uses `paperElevated` surface with `inkHairline` border and `inkSecondary` text (`ふりがな`).
* **Active Hint State (`ON` when toggled by user during a faded/N3–N1 session):**
  * Transitions with `MonolithMotion.standardTransition` to a `hintAmber` border/tint (`ふりがな ON`), signaling to the learner that hint assistance is active without blocking progress or deducting hearts.
* **Per-Page Session Scope:**
  * Toggling furigana ON applies to the active minigame page (or current **THE RIP** item) and resets to the learner's default Kumon/tier setting when advancing to the next block.

---

## 4. Dual-Track SM-2 & Telemetry Integration (`shared/`)

1. **Hint Penalty Rule (`DualTrackSm2Engine.kt`):**
   * If a learner turns `KanjiHintToggle` **ON** (when their Kumon stage/tier defaulted it to `OFF`) before completing the block, set `SrsReviewResult.usedHint = true` for that block's `LEX`/`KANJI` track.
   * Per `02_shared_kmp_engine_spec_v5.0.0.md`, `firstTrySuccess && usedHint` caps the SM-2 quality score at `q = 3` (slowing interval growth and pausing Kumon Stage escalation, with zero punitive hearts or game-over walls).
   * In `KanjiMagnifierPage` and `THE RIP`, toggling context furigana ON also sets `usedHint = true` for the current item.
2. **State Contract (`MinigamePageUiState`):**
   ```kotlin
   data class KanjiHintState(
       val displayMode: FuriganaDisplayMode,
       val isHintActive: Boolean,
       val isToggleEnabled: Boolean // false only on LOCKED_BENCHMARK
   )
   ```
3. **Reader Grading Recap (`DistributionGradingRoute`):**
   * Hints triggered via `KanjiHintToggle` roll into `EditionGradingSummary.hintAssistedCount`, allowing the **Galley Proofreader** / **Managing Editor** to suggest a quick **THE RIP** review if the learner relied heavily on furigana hints for that edition.

---

## 5. Offline Data Guarantee (`laboratory/` & `verifier/`)

To ensure the **Kanji Hint Toggle** never reveals blank/unannotated kanji:

1. **100% Ruby Markup Coverage (`laboratory/`):**
   * Every `japanese_text`, `contextSentence`, `draftSentence`, `paragraphText`, and `WordTile` containing at least one kanji (`[\u4E00-\u9FFF]`) must have a corresponding `[漢字|かな]` entry in `furigana_markup`.
2. **Verifier Gate (`KanjiRubyCompletenessGate` in `verifier/`):**
   * Add a deterministic check in `verify_integrity.py`: strip all `[...|...]` ruby tags from `furigana_markup` and assert that **zero** bare kanji characters remain unannotated in any `PASS` row.
   * Reject any build where `furigana_markup` is missing or malformed for any kanji-interactive block.
