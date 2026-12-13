# 12 — Pedagogical & UX Study Guide for AI Agents (v5.0.0)

> **Version:** `5.0.0`
> **Audience:** AI Coding Agents (DeepSeek / Claude / etc.) and Human Contributors working on **THE DAILY BABEL (Project Monolith)**.
> **Purpose:** Read this guide to understand **how the UI/UX flow works**, **how each of the 6 minigames works**, and **the pedagogical intentions and "whys"** behind every rule—so you never accidentally re-introduce English translation crutches, broken token splits, lecture walls, or punitive game mechanics.

---

## 1. Core Philosophy: Why This App Exists & How It Teaches

**THE DAILY BABEL** is built on a single thesis: **learners acquire Japanese faster through contextual pattern recognition, audio, and tactile manipulation than through English translations, isolated flashcards, or grammar lectures.**

### Five Non-Negotiable Pedagogical & UX Rules

1. **Zero-English-by-Default Gameplay + English-First Navigation Chrome (Chrome vs. Content Rule)**
   * **Navigation Chrome (English-First Required):** Bottom nav tabs (`Home`, `Script`, `Newspaper`, `THE RIP`, `Library`), top bars (`Edition Desk`, `Editorial Hub`, `← Back to Editions`), desk headers, progress counters, and hint triggers (`? Hint` / `? Close`) MUST be clear, single-line English so beginners are never blocked by untranslated menus.
   * **Gameplay Canvas (Zero-English Default):** Never display English translations, English prose instructions, or English error banners on the main canvas of a minigame (and use `"引用とコラム"` rather than Latin `"vs"`). English belongs strictly inside the opt-in `? Hint` **`ZeroEnglishHintDrawer`** (`LocalEnglishVisible`) or brand names (`The Daily Babel`, `THE RIP`).
   * **Why:** Learners naturally follow the **Primacy of Meaning Principle** (VanPatten)—if an English sentence is visible, the brain reads the English and skips processing the Japanese form. Removing upfront English forces form-meaning mapping in Japanese, while keeping L2/L1 help one tap away (recording `usedHint = true`).
   * **No Romaji, No Picture-Kanji Pairs:** *Romaji* is banned after Loop 1 (*Kana Super Identifier*) because it yields zero kanji retention benefit (Okuyama, 2007), and static illustrations are never paired with kanji-recognition prompts because they hurt kanji scores (James, 2009).

2. **Permission to Fail (Zero Hearts, Zero Game-Over Walls)**
   * **What it means in UI & Engine:** Mistakes never lock the player out, subtract "hearts," or end a session. Every mistake triggers immediate tactile/visual feedback (`MonolithMotion.errorReject` shake or bounce-back) and allows unlimited diagnostic retries.
   * **Why:** Non-punitive feedback drives higher completion (68% vs. 57% with point deductions; Rober, 2017), whereas heart and streak losses trigger learner dropout (Yuen & Schlote, 2024). Instead of punishing the player's UI, **`DualTrackSm2Engine`** quietly caps the item's SM-2 quality score (`q <= 3` for hints, `q = 2` for lapses) and isolates the mistake to the exact track (`LEX`/`KANJI` vs. `GRAMMAR`) so the item returns sooner for practice.

3. **Focus-on-Form Without Lecture Walls**
   * **What it means in UI:** Never interrupt gameplay with multi-paragraph grammar explanations (which break immersion; Juntunen, 2019). Instead, highlight the exact attachment point inline (Input Enhancement; Sharwood-Smith, 1991) and offer concise 1–2 line pull-based diagnostics (`diagnosticJa`) only when needed.
   * **Why:** Combining **Focus-on-Form** with **Input Enhancement** and brief explicit explanation outperforms both raw "input flood" and unguided drills (Usami, 2013; Koyanagi, 1998; Medina & Marasigan, 2023).

4. **Player-Paced Cognitive Load**
   * **What it means in UI:** Never add countdown timers, fast-flashing text, or twitch mechanics to reading or kanji tasks.
   * **Why:** Fast-flashing text and action timers cause working-memory overload in L2 Japanese reading (deHaan, 2005; Shintaku, 2019).

5. **Unambiguous Furigana & Universal Kanji Hint Toggle (`あ`)**
   * **What it means in UI:** Learners must always know *why* furigana is missing—whether it faded due to mastery (`FADED_BY_MASTERY`), is intentionally blanked for a reading test (`TARGET_BLANKED_TEST` with `[ ？ ]`), or is locked in a placement test (`LOCKED_BENCHMARK`). Every kanji-interactive page exposes a top-bar `あ` **`KanjiHintToggle`** pill.
   * **Why:** Ambiguous missing furigana makes learners assume the app is broken. Giving a consistent `あ` toggle preserves Kumon scaffolding fade while letting learners check readings on demand (`usedHint = true`).

---

## 2. How the UI & UX Architecture Works (Hub-and-Spoke Flow)

### Why We Moved from a Single Scrolling Feed to Self-Contained Pages
In earlier builds, all 6 minigames were stacked inside a single scrolling `LazyColumn`. That caused three UX failures:
1. **Gesture Conflict:** Vertical scrolling fought with drag-and-drop tiles and canvas gestures.
2. **Cramped Hitboxes:** Cards were too small for tactile manipulation, forcing interactions to degrade into passive multiple-choice buttons.
3. **No Narrative Payoff:** Finishing an edition just incremented a bar with no sense of completing a real newspaper.

The **v5.0.0 Hub-and-Spoke Flow** solves all three while preserving `MonolithTheme` / `BabelTheme` styles:

```text
EditionSelectorScreen
        │
        ▼ (Tap Edition)
EditionDashboardRoute(editionId)           ← The Newsroom Desk (6 Staff Cards + 0–100% Bar)
        │
        ├─► MinigamePageRoute(editionId, blockId)   ← Full-Screen Interactive Page
        │       └─► (OnBlockCompleted) ──► returns to Dashboard
        │
        ▼ (percentComplete == 100 → "Go to Press")
DistributionGradingRoute(editionId)        ← Going to Press Stamp + Reader Grading + Recap
```

### Stage 1: `EditionDashboardRoute(editionId)` — The Newsroom Desk
* **What the player sees:** A sticky newspaper masthead (edition title, JLPT badge, `scene_badge_id` visual icon, `0%–100%` progress bar) above **6 Character Desk Cards**, each representing one *Daily Babel* staff member.
* **Why it works:** Yuen & Schlote (2024) found mobile learners prefer short, digestible modules and fewer keypresses to reach the main dashboard. Each card lets the player read the staff member's short task description, see their completion stamp (`stampGreen`), and tap **Play** to enter a focused workspace.
* **Infinite Replayability:** The 6 characters and 6 minigame templates stay constant across every issue; only the edition's vocabulary, kanji, and grammar lesson plan swap dynamically from `japanese_news.db`.

### Stage 2: `MinigamePageRoute(editionId, blockId)` — Self-Contained Minigame Pages
* **Uniform Chrome:** Every minigame page shares a clean top bar:
  * **Back to Desk** button
  * **Newsroom Role** badge (e.g., *Compositor*, *Copy Editor*)
  * **`あ` Kanji Hint Toggle** (`KanjiHintToggle`)
  * **`?` Zero-English Hint Drawer** (`ZeroEnglishHintDrawer`)
* **Full-Viewport Tactility:** With vertical scrolling gone, `MonolithWordTile`s, drop zones, and `Canvas` arcs fill the screen and lean heavily on `MonolithMotion` (`tileLift`, `socketSnap`, `errorReject`, `standardTransition`).

### Stage 3: `DistributionGradingRoute(editionId)` — Diegetic Distribution & Reader Grading
* **Phase 1 — Going to Press:** At `100%` completion, `MonolithMotion.stampSlam` stamps the edition `"Published"` in the **Newspaper Archive** (`is_distributed = 1`).
* **Phase 2 — Reader Grading:** Readers react to the finished paper based on `EditionGradingSummary` (`firstTryCleanCount` vs. `hintAssistedCount`), assigning an encouraging tier (`FRONT_PAGE_HIT`, `SOLID_PRINT`, `NEEDS_SECOND_PASS`).
* **Phase 3 — Actionable Mistake Recap:** Groups the edition's logged mistakes by `error_category` (`attachment`, `hiraganization`, `register`, `stroke_order`) with concise takeaways and one-tap deep links to **THE RIP** for kanji remediation.
* **Why it works:** Post-session error review and self-reflection build metacognitive awareness and help learners identify personal challenges (Kessler, 2021, 2023; Loewen et al., 2020) without mid-game interruptions.

### How the Three Loops Reinforce Each Other
* **Loop 1 (`ui/kana/` — Script Zero):** Teaches all 92 *hiragana*/*katakana* via `CircleDragCanvas` + look-alike discrimination (`シ`/`ツ`, `ソ`/`ン`) so beginners never hit a Day-1 reading wall.
* **Loop 2 (`ui/therip/` — THE RIP):** Combines **KanjiVG Circle-Drag Stroke Drawer** (closing the "tip-of-the-pen" writing gap; Rose, 2019; Chikamatsu, 2005) with **Contextual Hiraganization** inside 2–3 sentence clippings.
* **Loop 3 (`ui/newspaper/` — The Daily Babel):** The core reading/grammar loop. Missing a kanji in Loop 3 queues `ItemType.KANJI` into Loop 2's SM-2 Due Queue; missing a grammar attachment queues `ItemType.GRAMMAR` into `Morning Clipping Strip` without penalizing known words.

---

## 3. Deep Dive: The 6 Minigames (Mechanics, Intentions, & The "Why")

### 1. Morning Clipping Strip — *The News Librarian (Archivist)*
* **How It Works:**
  * Pulls up to 3 due SM-2 clippings from `player_srs_state` (or edition warm-up items).
  * Displays a full Japanese host sentence with **one intact lexical word or full predicate** highlighted (`明日、**[ 天気 ]**がよければピクニックに行きます。`) and a TTS speaker button.
  * **2-Step Cloze-in-Context Flip:** Tap to hear audio and reveal furigana/Japanese cue $\rightarrow$ self-rate recall (`Again` / `Got it`).
* **Pedagogical Intention:** Active SM-2 retrieval inside a coherent sentence before reading the new edition (Mihaylova et al., 2022: retrieval practice $g = 0.95$; Mominova, 2026: SM-2 $d = 2.04$ over paper flashcards).
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* chop a sentence into raw morpheme soup (punctuation `、`, bare particles `に`, clipped stems `行` missing `きます`).
  * *Never* print the full English translation underneath every card—that turns active recall into mindless tapping.

### 2. Headline Press — *The Compositor (Lead Typesetter)*
* **How It Works:**
  * Shows a visual `scene_badge_id` icon (so the headline's topic is clear without English) and color-coded syntactic slots (**Topic `は` → Body → Ending `。`**).
  * Player drags enlarged `MonolithWordTile`s from the Typesetter Tray into slots. Long-pressing/tapping a tile opens `WordAnatomySheet` (POS tag, lexical stratum, radicals, pitch accent).
  * Valid drops snap with `MonolithMotion.socketSnap`; invalid attachments bounce back with `MonolithMotion.errorReject`.
* **Pedagogical Intention:** Builds **syntactic intuition** for Japanese head-final (SOV) chunk ordering and counters the **First Noun Principle** (VanPatten)—teaching learners to read particle-bound chunks rather than guessing word order from English.
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* split conjugated predicates mid-word (e.g., `休` + `みです` must stay `休みです`).
  * *Never* show developer-jargon error banners (`"Attachment rejected: the tiles are not in the headline's order yet."`). Let the bounce-back animation and subtle slot color-coding guide the player.

### 3. Kanji Magnifier — *The Galley Proofreader*
* **How It Works:**
  * Renders a blurred target *jukugo* compound **inline inside a 2–3 sentence clipping** (`contextSentence`) with a `[ ？ ]` ruby space above it.
  * Player selects the contextual reading from 4 **length-matched, compound-plausible** kana options (e.g., `めいにち` vs. `あした` for `明日`).
  * Locking in the right reading animates blur-to-sharp focus (`standardTransition`) and auto-plays TTS pronunciation.
* **Pedagogical Intention:** Trains **contextual reading disambiguation** (*onyomi* in compounds vs. *kunyomi* standalone), directly targeting the finding that 76.7% of learners confuse *onyomi*/*kunyomi* and 70.0% struggle with context (Rasiban et al., 2025).
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* show an isolated blurred character with no surrounding sentence.
  * *Never* use single-mora distractors (`く`, `き`) against a multi-kanji compound—that turns a reading check into visual length matching.
  * *Never* print the English translation at the bottom (keep it in `ZeroEnglishHintDrawer`).

### 4. Fact-Checker's Red Pen — *The Copy Editor*
* **How It Works:**
  * Displays a junior reporter's draft (`draftSentence`) containing **one genuinely broken particle or inflection** (`mutatedToken`, e.g., `明日 **を** 天気は…`) marked with an inline `redPenAccent` squiggle.
  * Tapping the marked token opens a compact red-pen stamp selector. Choosing `correctToken` swaps it inline, stamps green (`stampGreen`), and reveals a 1-line `diagnosticJa` note.
* **Pedagogical Intention:** Builds **grammaticality intuition** and **Focus-on-Form** sensitivity to morphophonemic attachments (e.g., `*takai da`, wrong verb stems before `-tai`, `shika` without negative polarity), countering the **Lexical Preference Principle** where learners ignore grammatical markers when lexical words carry the main meaning.
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* display an unmutated correct sentence where the flagged token equals the answer (`は → は` or `の → の` no-op bug). `verifier/` must assert `mutatedToken != correctToken`.
  * *Never* omit the inline red squiggle inside the sentence itself.

### 5. Quote vs. Column — *The Beat Reporter*
* **How It Works:**
  * Split-screen two-zone layout: **Reporter Byline** (written journalistic plain form: `〜である`, `〜た`) vs. **Interviewee Speech Bubble** (`「…」` spoken polite/casual/modalized register: `〜です/ます`, `〜ね/よ`, `〜みたい/らしい`).
  * Player drags Japanese sentence strips into the matching register zone using `tileLift` and `socketSnap`.
* **Pedagogical Intention:** Integrated **grammar–pragmatics instruction** (Iwasaki; Yamashita & Ishihara)—helping learners feel style-shifting between written news prose and spoken voice rather than treating Japanese as a single flat register.
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* reduce this to a trivial quotation-mark check (`どうかしたの？` vs. `「どうかしたの？」`) or expose an English `columnClaim` summary that gives away the answer.

### 6. Reference Linker — *The Managing Editor*
* **How It Works:**
  * Displays a multi-sentence Japanese paragraph (`paragraphText`, with at least one preceding context sentence).
  * The target omitted-subject verb or demonstrative (`targetSpan`, e.g., `そこへ` or an omitted-subject predicate) is underlined inline.
  * Player taps the antecedent word (`antecedentSpan`) directly inside the paragraph text; `Canvas` draws a smooth ink arc connecting them on a valid match.
* **Pedagogical Intention:** Trains **zero-pronoun (anaphora) and discourse tracking** across sentences (Kitajima, 2002; Kuno's functional discourse principles), teaching learners how Japanese omits known topics across clauses.
* **The "Why" & Anti-Patterns to Avoid:**
  * *Never* generate tautological pairs (`ここ → ここ` or `それ → それ`). `verifier/` must assert `targetSpan != antecedentSpan`.
  * *Never* show a single isolated sentence with no preceding context for the pronoun to refer back to.

---

## 4. AI Agent Pre-Flight Checklist

Before modifying or generating any code in `:shared`, `:clients:android-app`, `laboratory/`, or `verifier/`, verify:
- [ ] **No English Leaks:** Is English hidden behind `?` `ZeroEnglishHintDrawer` on all 6 minigames?
- [ ] **Kanji Hint Toggle Present:** Does every kanji-interactive screen expose the top-bar `あ` `KanjiHintToggle` and distinguish `[ ？ ]` blanked tests from faded mastery furigana?
- [ ] **No Punitive Walls:** Are retries unlimited, with mistakes routed only to `DualTrackSm2Engine` (`q <= 3`) and `player_mistake_logs`?
- [ ] **Full-Screen Minigames:** Does each minigame render on its own `MinigamePageRoute` launched from `EditionDashboardRoute`, returning to `DistributionGradingRoute` at `100%`?
- [ ] **Clean Data Contracts:** Do all payloads pass the 6 `verifier/` integrity gates (intact words, real `RedPen` mutations, non-tautological `Anaphora`, mora-matched `KanjiMagnifier` distractors, register-contrasted `QuoteVsColumn`)?
- [ ] **Design Preservation:** Are all colors, typography, spacing, and animations pulled strictly from `MonolithTheme` and `MonolithMotion`?
