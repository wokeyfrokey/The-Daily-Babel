# 03 — Android UI & Gameplay Loops Specification (v5.0.0) (`clients/android-app/`)

> **Version:** `5.0.0` (Iterative Update over M5 Vertical Slice)
> **Scope:** Jetpack Compose (Material 3) UI architecture for the Android client. All state is driven by KMP `StateFlow` ViewModels injected via **Koin**.
> **Design Preservation Rule:** Keep all existing `MonolithTheme` / `BabelTheme` visual styles, palettes (`#FAF8F5` paper, `#1A1A1A` ink, `#C62828` red-pen accent, `#2E6F40` stamp green), typography (`Noto Serif JP` + `Noto Sans JP`), and `MonolithMotion` tokens **unchanged**. This specification updates only the **navigation flow, self-contained minigame pages, interactive mechanics, and post-edition Distribution & Reader Grading finale**.

---

## 1. Visual Theme & Top-Level Navigation

* **Theme & Motion:** Unchanged from `04_design_styling_spec.md` (`MonolithTheme`, `MonolithColors`, `MonolithTypography`, `MonolithSpacing`, `MonolithShapes`, `MonolithMotion`). All new screens and interactive zones must consume existing theme tokens and `ui/components/primitives/` (`MonolithCard`, `MonolithButton`, `MonolithWordTile`, `MonolithBadge`, `MonolithDivider`).
* **Top-Level Navigation:** Preserves the top-level tabs (**Newspaper**, **THE RIP**, **Kana** / **Script Lab**, **Library**) while replacing the single scrolling newspaper block feed with a **Hub-and-Spoke** `androidx-navigation-compose` flow inside the **Newspaper** loop.

---

## 2. Shared Compose Components (`ui/components/`)

1. **`FuriganaRubyText.kt`:** Parses `[食|た]べます` markup and renders aligned hiragana above kanji. Respects global & Kumon-stage furigana visibility rules (never renders romaji).
2. **`WordAnatomySheet.kt`:** `ModalBottomSheet` opened when tapping/inspecting a word tile. Displays POS tag, stem socket, audio replay button, lexical stratum, radical breakdown, pitch-accent step indicator, and `fun_fact_note`.
3. **`CircleDragCanvas.kt`:** Compose `Canvas` + `Modifier.pointerInput` (`detectDragGestures`) that renders normalized `SvgPathSampler` polylines, draws the draggable start circle, and forwards touch `(x, y)` coordinates to `CircleDragValidator` in `shared/`.
4. **`ZeroEnglishHintDrawer.kt` (v5.0.0):** Optional `?` action in the minigame top bar. Keeps English translations hidden by default; opening it reveals the L2 gloss/translation and records `usedHint = true` for `DualTrackSm2Engine` (`q <= 3` cap).

---

## 3. Loop 3: Hub-and-Spoke Newspaper Flow (`ui/newspaper/`)

Instead of stacking all 6 minigames inside a single scrolling `LazyColumn`, each edition progresses through three dedicated screens:

```text
EditionSelectorScreen
        │
        ▼ (Select Edition)
EditionDashboardRoute(editionId)        ← 6 Newsroom Desk Cards + Progress Bar
        │
        ├─► MinigamePageRoute(editionId, blockId)  ← Full-screen interactive page
        │       └─► (OnBlockCompleted) ──► returns to Dashboard (or Finale at 100%)
        │
        ▼ (percentComplete == 100)
DistributionGradingRoute(editionId)     ← Diegetic Press Finale + Reader Grading
```

### 3.1 `EditionDashboardRoute(editionId)` — The Newsroom Desk
* **Sticky Masthead:** Displays edition title, JLPT tier badge, `scene_badge_id` icon, and task-driven `0%–100%` progress bar backed by `edition_progress`.
* **6 Character Desk Cards (`MonolithCard`):** Each block in the edition renders as a dedicated desk card belonging to its *Daily Babel* staff member:
  1. **News Librarian** (*Morning Clipping Strip*)
  2. **Compositor** (*Headline Press*)
  3. **Galley Proofreader** (*Kanji Magnifier*)
  4. **Copy Editor** (*Fact-Checker's Red Pen*)
  5. **Beat Reporter** (*Quote vs. Column*)
  6. **Managing Editor** (*Reference Linker*)
* **Card Contents:** Staff role title (`titleJa` / `titleEn`), concise task description, completion status (`stampGreen` checkmark stamp when done), and a **Play** `MonolithButton` that navigates to `MinigamePageRoute(editionId, blockId)`.
* **Go to Press CTA:** Once `percentComplete == 100`, an enabled **"Go to Press / Distribute"** button navigates to `DistributionGradingRoute(editionId)`.

### 3.2 `MinigamePageRoute(editionId, blockId)` — Self-Contained Minigame Pages
Moving each minigame to its own full-screen route eliminates vertical scroll gesture conflicts and gives full viewport space for hands-on animations (`MonolithMotion.tileLift`, `socketSnap`, `errorReject`, `standardTransition`).

Every page shares a uniform top bar (Back to Desk, Newsroom Role badge, `?` `ZeroEnglishHintDrawer` toggle) and emits `OnBlockCompleted = (result: SrsReviewResult) -> Unit`:

1. **Morning Clipping Strip (`MorningClippingPage.kt` — News Librarian):**
   * **Mechanic:** Displays the full Japanese host sentence with one intact lexical word or predicate highlighted (`[ 天気 ]`), plus a TTS speaker button.
   * **Interaction:** 2-step Cloze-in-Context recall flip—tap to hear audio and reveal furigana/Japanese cue, then rate recall (`Again` / `Got it`) without upfront English spoilers.
2. **Headline Press (`HeadlinePressPage.kt` — Compositor):**
   * **Mechanic:** Full-screen Typesetter Tray with enlarged `MonolithWordTile`s and a visual `scene_badge_id` cue.
   * **Interaction:** Drag tiles into color-coded syntactic slots (**Topic `は` → Body → Ending `。`**). Valid drops animate with `MonolithMotion.socketSnap`; invalid attachments bounce back with `MonolithMotion.errorReject` (no developer-jargon error walls).
3. **Kanji Magnifier (`KanjiMagnifierPage.kt` — Galley Proofreader):**
   * **Mechanic:** Renders the blurred target *jukugo* inline inside its 2–3 sentence `contextSentence` clipping with `[ ？ ]` ruby space.
   * **Interaction:** Select the contextual reading from length-matched, compound-plausible options. Locking in the right reading animates blur-to-sharp focus (`standardTransition`) and auto-plays TTS pronunciation.
4. **Fact-Checker's Red Pen (`RedPenPage.kt` — Copy Editor):**
   * **Mechanic:** Displays `draftSentence` containing the injected ungrammatical `mutatedToken` marked with an inline `redPenAccent` squiggle.
   * **Interaction:** Tap the marked token directly in the article text to open a compact red-pen stamp selector. Selecting `correctToken` swaps it inline and stamps green (`stampGreen`) with a 1-line `diagnosticJa` note.
5. **Quote vs. Column (`QuoteVsColumnPage.kt` — Beat Reporter):**
   * **Mechanic:** Two-zone split layout: **Reporter Byline** (written journalistic plain form) vs. **Interviewee Speech Bubble** (`「…」` spoken/polite register).
   * **Interaction:** Drag Japanese sentence strips directly into the matching register zone using `tileLift` and `socketSnap`.
6. **Reference Linker (`ReferenceLinkerPage.kt` — Managing Editor):**
   * **Mechanic:** Multi-sentence Japanese paragraph with the target omitted-subject verb or demonstrative (`targetSpan`) underlined inline.
   * **Interaction:** Tap the antecedent word directly inside the paragraph text; `Canvas` draws a smooth ink arc connecting `antecedentSpan` to `targetSpan` on a valid match.

### 3.3 `DistributionGradingRoute(editionId)` — Diegetic Distribution & Reader Grading
Triggered automatically upon reaching `100%` completion:
* **Phase 1 — Going to Press Sequence:** Plays `MonolithMotion.stampSlam` over the completed newspaper front page, stamping the edition `"Published"` in the **Newspaper Archive** and setting `edition_progress.is_distributed = 1`.
* **Phase 2 — Reader Grading Card:** Displays `EditionGradingSummary` from `SrsTelemetryRepository`:
  * Reader reception tier (`FRONT_PAGE_HIT`, `SOLID_PRINT`, `NEEDS_SECOND_PASS`) based on `firstTryCleanCount` vs. `hintAssistedCount`—keeping feedback encouraging and non-punitive (zero hearts or streak-loss penalties).
* **Phase 3 — Actionable Mistake Recap:** Groups the edition's logged mistakes by `error_category` (`attachment`, `hiraganization`, `register`, `stroke_order`) with concise takeaways and one-tap deep links to **THE RIP** (when `dueRipKanjiCount > 0`) or back to the **Edition Selector** for the next issue.

---

## 4. Loops 1 & 2 (Unchanged Core Screens)

* **Loop 1 — Kana Super Identifier (`ui/kana/`):** Retains the 46 *hiragana* / 46 *katakana* grid, `CircleDragCanvas` stroke practice, look-alike discrimination (`シ` vs. `ツ`, `ソ` vs. `ン`), and Placement Skip Test.
* **Loop 2 — THE RIP (`ui/therip/`):** Retains the **SM-2 Due Queue** and **Anytime Offline Lab** toggle, **Stroke Drawer** (`CircleDragCanvas` with Kumon Stage 1–3 fade), and **Contextual Identifier** (*Hiraganization*). Receives deep links directly from the **Distribution & Reader Grading** mistake recap.

---

## 5. Audio Prompt & Silent Telemetry

* **Day-1 TTS Check:** On first launch, check `SpeechEngine.isJapaneseAvailable()`. If missing, show a non-blocking dialog offering `ACTION_INSTALL_TTS_DATA` with a **"Continue Without Audio (Opt Out)"** option saved to `multiplatform-settings`.
* **Session-Linked Telemetry:** Every completed minigame page writes a row to `player_mistake_logs` with `edition_id`, `block_id`, `first_try_success`, `used_hint`, `error_category`, and `occurred_at` so **Reader Grading** accurately reflects the player's run.
