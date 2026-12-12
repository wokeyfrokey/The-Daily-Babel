# 03 — Android UI & Gameplay Loops Specification (`clients/android-app/`)

> **Scope:** Jetpack Compose (Material 3) UI architecture for the Android client. All state is driven by KMP `StateFlow` ViewModels injected via **Koin**.

---

## 1. Visual Theme & Navigation

* **Aesthetic:** Clean, high-contrast **Modern Japanese Print Newspaper** theme (warm off-white paper `#FAF8F5`, deep ink `#1A1A1A`, editorial red-pen accent `#C62828`, muted slate dividers).
* **Typography:** Subsetted **Noto Serif JP** (headlines/article body) + **Noto Sans JP** (UI controls, ruby furigana, kanji radicals) for crisp stroke legibility.
* **Top-Level Bottom Navigation (3 Tabs):**
  1. **Newspaper** (Loop 3 — Daily Editions, Archive, N5–N1 Benchmark Skip Tests)
  2. **THE RIP** (Loop 2 — Kanji Stroke Drawer & Contextual Identifier)
  3. **Kana** (Loop 1 — Kana Super Identifier / Script Zero)

---

## 2. Shared Compose Components (`ui/components/`)

1. **`FuriganaRubyText.kt`:** Parses `[食|た]べます` markup and renders aligned hiragana above kanji. Respects global & mastery-stage furigana visibility rules (never renders romaji).
2. **`WordAnatomySheet.kt`:** `ModalBottomSheet` opened when tapping/inspecting a dragged word tile. Displays:
   * Front summary: POS tag (`ru-verb`, `na-adj`), stem socket, audio replay button.
   * Anatomy drawer: Lexical stratum (`wago`/`kango`/`gairaigo`), radical breakdown, pitch-accent step indicator, and `fun_fact_note`.
3. **`CircleDragCanvas.kt`:** Compose `Canvas` + `Modifier.pointerInput` (`detectDragGestures`) that renders normalized `SvgPathSampler` polylines, draws the draggable start circle, and forwards touch `(x, y)` coordinates to `CircleDragValidator` in `shared/`.

---

## 3. Screen Specifications by Loop

### Loop 1: Kana Super Identifier (`ui/kana/`)
* Displays 46 *hiragana* and 46 *katakana* grouped by row (`あ行`..`わ行`).
* Alternates between `CircleDragCanvas` stroke practice and rapid audio-to-kana / look-alike discrimination (`シ` vs. `ツ`, `ソ` vs. `ン`).
* Includes an optional **Placement Skip Test** button to immediately unlock Newspaper Issue #1.

### Loop 2: THE RIP (`ui/therip/`)
* **Mode Toggle:** Switch between **SM-2 Due Queue** (kanji missed in newspapers) and **Anytime Offline Lab** (browse/search unlocked kanji).
* **Tab A — Stroke Drawer:** Uses `CircleDragCanvas` with Mastery Stage 1–3 visual fade and wrong-order penalty feedback.
* **Tab B — Contextual Identifier ("Hiraganization"):**
  * Displays a 2–3 sentence newspaper clipping with one highlighted kanji word.
  * **Step 1:** Player taps/assembles the exact contextual *hiragana* reading from distractor tiles (populated with competing *onyomi*/*kunyomi* readings of that kanji).
  * **Step 2:** Player selects the context-specific English/L2 meaning among edge-case senses.

### Loop 3: The Daily Newspaper (`ui/newspaper/`)
* **Edition Selector & Archive:** Filter by `N5`–`N1`. Any unlocked edition can be opened freely; completed editions display a "Published" stamp in the **Newspaper Archive**. Each JLPT tier header includes an **Optional Benchmark Skip Test** button.
* **Scrollable Edition Screen (`LazyColumn`):**
  * **Sticky Masthead:** Displays Edition title, section badge (*Weather*, *Bulletin*, *Interview*, etc.), and a **task-driven `0%–100%` progress bar** (auto-saved to `edition_progress` after every solved block).
  * **Inline Minigame Blocks:**
    1. *Morning Clipping Strip (`0%`):* 3 due SM-2 cards from past editions.
    2. *Headline Press:* Typesetter Tray of draggable word tiles (`detectDragGestures`) that snap into Star-Slot headlines validated by `MorphophonemicValidator`.
    3. *Typesetter's Kanji Magnifier:* Blurred inline *jukugo* that sharpens upon selecting its contextual reading.
    4. *Fact-Checker's Red Pen:* Highlighted grammatical errors in a draft column; tapping opens inline correction choices with 1–2 line attachment diagnostics.
    5. *Quote vs. Column:* Drag formal written vs. polite/modalized spoken variants into Article vs. Interview boxes.
    6. *Reference Linker (N3–N1):* Tap an omitted-subject verb and link it to its antecedent noun earlier in the paragraph.

---

## 4. Audio Prompt & Silent Telemetry

* **Day-1 TTS Check:** On first launch, check `SpeechEngine.isJapaneseAvailable()`. If missing, show a non-blocking dialog offering to open Android's `ACTION_INSTALL_TTS_DATA` intent, with a clear **"Continue Without Audio (Opt Out)"** button saved to `multiplatform-settings`.
* **Silent Telemetry:** Every completed interaction writes a row to `player_mistake_logs` (`first_try_success`, `used_hint`, `error_category`, `occurred_at`) to power First-Try Accuracy, Hint Dependency, and Delayed SM-2 Retention analytics.