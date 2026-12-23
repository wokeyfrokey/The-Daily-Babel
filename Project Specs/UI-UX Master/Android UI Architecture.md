# Specification 03: Android UI Architecture, Hub-and-Spoke Newsroom & Gameplay Loops

## 1. The Governing UI Rule: Chrome vs. Content Separation

**The Daily Babel** enforces a strict boundary between **navigation chrome** and **lesson content**:
1. **Navigation Chrome (100% Unambiguous English):**
   * Bottom navigation labels (`Home`, `Script`, `Newspaper`, `THE RIP`, `Library`), top app bars (`Edition Desk`, `Editorial Hub`, `← Back to Editions`), desk titles, role headers, and action buttons (`Start`, `Continue`, `Review`, `? Hint`) are written in single-line English so beginners never get lost navigating the app.
2. **Lesson Content (100% Target Script, Zero Default English or *Romaji*):**
   * Headlines, articles, word tiles, and kana/kanji prompts appear strictly in Japanese (zero *romaji* after Day-1 Script onboarding).
   * English translations and grammar notes are hidden by default (`isHintDrawerOpen = false`) behind the opt-in **`? Hint`** drawer, which logs a Kumon hint assist (`q <= 3`) when opened.

---

## 2. Five-Tab Bottom Navigation Shell (`BabelAppRoot.kt`)

| Tab | Route | Package | Purpose & Landing Behavior |
| :--- | :--- | :--- | :--- |
| **1 (Left)** | `Home` | `ui/home/` | **Default Landing Screen:** Due SM-2 review count, active edition resume card, JLPT tier progress (`N5–N1`), and Benchmark Skip Test entry. |
| **2** | `Script` | `ui/script/` | **Kana Super Identifier (Script Zero):** Guided circle-drag stroke order (`KanjiVG`) and audio discrimination for all 92 *hiragana* and *katakana*. |
| **3 (Center)** | `Newspaper` | `ui/newspaper/` | **The Daily Newspaper (Core Loop):** Single-line center tab hosting JLPT tier filters, the **Editorial Hub**, **6 full-screen minigames**, and **Distribution Grading**. |
| **4** | `THE RIP` | `ui/therip/` | **Kanji Drawer & Contextual Identifier:** Circle-drag stroke order + contextual multi-sentence *hiraganization* with page-local `あ` toggle and `[ ？ ]` blanking. |
| **5 (Right)** | `Library` | `ui/library/` | **Archive, Reference & Settings:** Completed Newspaper Archive, offline dictionary/grammar search, TTS speed settings (`0.75x`/`1.0x`), and open-source attributions. |

---

## 3. Hub-and-Spoke Newsroom Flow (`ui/newspaper/`)

To eliminate vertical scroll-vs.-drag gesture conflicts and linear gauntlet locks, every newspaper edition follows a 3-stage **Hub-and-Spoke** flow:

1. **Edition Selector (`NewspaperScreen`):** Filter editions by JLPT tier (`All`, `N5`, `N4`, `N3`, `N2`, `N1`) or take a tier's **Benchmark Skip Test (`認定テスト`)**.
2. **Central Editorial Hub (`EditionDashboardRoute`):**
   * Tapping any edition **always** opens the Editorial Hub first—never auto-launching a minigame.
   * Displays a `0%–100%` task-driven completion meter and all **six standing newsroom desks unlocked side-by-side** so the learner chooses which desk to play in **any order**:
     1. **Morning Clipping Strip** (*Luis — News Librarian*): Targeted SM-2 review clippings from prior misses (gracefully completable if queue is empty).
     2. **Headline Press** (*Remy — Compositor*): Drag-to-inspect Word Anatomy cards + morphological socket sentence assembly.
     3. **Kanji Magnifier** (*Aaron — Galley Proofreader*): Inline radical inspection and mora-matched compound reading selection.
     4. **Fact-Checker's Red Pen** (*Zack — Copy Editor*): Tap-and-repair mutated particles and inflections (`RedPenSquiggle`).
     5. **Quote vs. Column** (*Joshua — Beat Reporter*): Contrast formal newspaper prose (`〜である`) against spoken/interview quotes (`〜です/ます`, `〜みたい/らしい`).
     6. **Reference Linker** (*Alphonse — Managing Editor*): Resolve omitted subjects and anaphora chains across multi-clause paragraphs (`N3–N1`).
3. **Full-Screen Minigame Canvas (`MinigamePageRoute`) → Distribution Grading (`DistributionGradingRoute`):**
   * Each desk renders on a distraction-free, non-scrolling canvas with `← Editorial Hub`, an inline `あ` Kanji Hint Toggle, offline TTS audio (`0.75x`/`1.0x`), and the opt-in `? Hint` drawer.
   * Completing all 6 desks unlocks the diegetic **"Published" (`発行済`)** press stamp slam and non-punitive **Reader Grading** recap with deep-links (`lex:<id>`, `kanji:<char>`) into **THE RIP**.

---

## 4. Universal Top-Bar Controls & Two-Layer Word Anatomy

* **`あ` Kanji Hint Toggle:** Cycles furigana visibility (`AUTO_BY_KUMON_STAGE` / `FORCE_SHOWN` / `FORCE_HIDDEN`), leaving intentional puzzle blanks (`[ ？ ]`) masked while logging hint usage if revealed during a faded stage.
* **Two-Layer Word Anatomy (`WordAnatomyCard` / `WordAnatomySheet`):**
  * *Layer 1 (On-Tile):* Japanese script + syntactic role border + optional pitch-accent downstep contour (`pitchAccentMora`).
  * *Layer 2 (Expandable Drawer):* Lexical stratum (*wago* / *kango* / *gairaigo*), radical breakdown, and usage notes—preventing mid-game "encyclopedia walls."