# Project Monolith: Master Specification & Technical Architecture

**Offline-First, Platform-Agnostic Japanese Language Learning App (JLPT N5–N1)**

---

## 1. Executive Vision & Product Identity

**Project Monolith** is an **offline-first Japanese language learning application** built with **Kotlin Multiplatform (KMP)**—targeting **native Android (Kotlin + Jetpack Compose)** first, while keeping the core domain logic, database, and stroke-validation engine 100% platform-agnostic for future **Swift (iOS)** and **Web** ports. Designed to teach accurate, real-world Japanese from **JLPT N5 to N1** (CEFR A1–C2), the app merges **incremental, step-by-step mastery** and optional benchmark skip tests with **Duolingo’s** tactile, bite-sized mobile UX, abandoning disconnected RPG overworlds and passive flashcard flipping in favor of a **diegetic Interactive Newspaper** supported by two specialized script-and-kanji labs.

### The Three Interconnected Loops

1. **Loop 1 — Kana Super Identifier (Script Zero):** A Day-1 onboarding lab using a guided circle-drag stroke engine and rapid sound/character discrimination to master all 46 *hiragana* and 46 *katakana* (plus diacritics) with zero *romaji* crutches.
2. **Loop 2 — THE RIP (Kanji Drawer & Contextual Identifier):** Styled like tearing a clipping out of the newspaper to dissect it under a magnifying glass. Functions as both an anytime offline lookup/practice lab and an SM-2 remediation loop featuring a **Circle-Drag SVG Stroke Drawer** and a **Contextual Hiraganization & Edge-Case Meaning Identifier**.
3. **Loop 3 — The Daily Newspaper (Core Reading & Sentence Loop):** Scrollable, varied newspaper editions (*Local Bulletins*, *Weather*, *Sports*, *Train/Café Notices*, *Street Interviews*, *Advice Columns*, *Editorials*) scaling from N5 to N1. Players learn how each word works by dragging it to inspect its **Word Anatomy** before snapping it into valid Japanese sentences across six diegetic minigames, with auto-save (`0%–100%`), a **Newspaper Archive**, and **Optional Benchmark Skip Tests** per JLPT tier.

---

## 2. Review of Related Literature (RRL) & Empirical Foundations

Every design decision in Project Monolith is anchored to peer-reviewed findings across Mobile-Assisted Language Learning (MALL), Digital Game-Based Language Learning (DGBLL), Japanese Computer-Assisted Language Learning (CALL), and Usage-Based Japanese Linguistics.

### 2.1 Empirical Evidence Matrix

| Research Domain | Key Sources & Statistical Anchors | Architectural Rule Adopted in Project Monolith |
| :--- | :--- | :--- |
| **MALL & Memory Principles** | **Mihaylova et al. (2022)** PRISMA meta-analysis (23 studies): overall $g = 0.88$ (outliers removed); retrieval practice ($g = 0.95$), feedback ($g = 0.89$), grammar ($g = 1.43$), multisensory ($g = 0.87$), but communication ($g = -0.10$). | Center gameplay on active retrieval, immediate corrective feedback, and grammatical production; do not claim to replace live human conversation. |
| **Spaced Repetition (SM-2)** | **Mominova (2026)** 8-week study ($n = 84$, B1–B2): Anki SM-2 more than doubled kanji gains over paper flashcards ($M_{\text{increase}} = +6.73$ vs. $+3.12$, $p < 0.001$, $d = 2.04$) across visual recognition, phonetic retrieval, and contextual application. | Implement a **Dual-Track SM-2 Engine** separating lexical/kanji decay from grammar-attachment errors, requiring all three competency dimensions for mastery. |
| **Cognitive Load & Dual Coding** | **Rasiban et al. (2025)** (*Kanji Journey*, $n = 60$, Wilcoxon $p = 0.000$): 83.3% struggle with visual forms, 76.7% confuse *onyomi*/*kunyomi*, 70.0% struggle with context; **deHaan (2005)** & **Shintaku (2019)**: fast-flashing text and action timers cause working-memory overload. | Keep newspaper reading player-paced (no auto-flashing text or twitch timers); pair kanji with audio, furigana toggles, and KanjiVG vector stroke animations. |
| **Glossing Efficacy** | **Zimmerman & McMeekin (2020)** CALL review: **Okuyama (2007)** ($n = 61$) showed *romaji* yields zero retention benefit while audio drives highest gains; **James (2009)** ($n = 35$) showed static illustrations *hurt* kanji scores; **Nielson (2016)** ($n = 23$) showed L2 Japanese definitions beat L1 English. | Ban *romaji* after Day-1 kana onboarding; never pair static pictures with kanji prompts; prioritize audio + hiragana furigana at N5–N4 and L2 Japanese glosses at N3–N1. |
| **Focus-on-Form & Anti-Lectures** | **Medina & Marasigan (2023)** (*Bunshiki*): combining Focus-on-Forms (FonFs) and Focus-on-Form (FonF) drove N5–N4 grammar gains + high GUESS-18 usability; **Juntunen (2019)**: *Learn Japanese to Survive!* broke immersion with mentor lectures, while *Duolingo* left learners with zero explanations. | **Diegetic Integration:** Embed grammar attachment rules into tactile word sockets and inline "Red-Pen" newspaper editing with concise 1–2 line pull-based diagnostics. |
| **Permission to Fail vs. Punitive Loops** | **Rober (2017)** (cited in Juntunen, 2019): 68% completion with non-punitive feedback vs. 57% with point deductions; **Yuen & Schlote (2024)**: heart/streak losses trigger dropout; **García Botero et al. (2019)**: 30–75% commercial app attrition. | Zero "hearts" or game-over walls; preserve unlimited diagnostic retries while using **mastery-based scaffolding fade** and SM-2 quality caps (`q <= 3`) to penalize hint dependency and wrong stroke order. |
| **L2 Japanese Script & Linguistics** | **Rose (2019)** & **Chikamatsu (2005)**: Japanese takes 3–4x longer than European L2s; *romaji* IME typing causes the "tip-of-the-pen" writing deficit; pictographs fail past N5 (*kaiimoji*/*keiseimoji*). **Kabata & Ono (2014)** & **Tanimori & Sato**: pragmatic territory of information, benefactivity, *rendaku* irregularity, and dialect mixing. | Close the writing gap via guided circle-drag SVG strokes; train radical/phonetic decomposition; enforce strict N5–N4 SOV/Standard Japanese gates and N3–N1 register/pragmatic tagging. |

### 2.2 Four Under-Researched Gaps Leveraged by This App

1. **Closing the "Tip-of-the-Pen" Writing Gap (Zimmerman & McMeekin, 2020; Rose, 2019):** Guided circle-drag stroke recall trains motor stroke order without brittle ML handwriting recognition or mindless rote copying.
2. **Polyphonic Reading Disambiguation in Context (Rose, 2019; Rasiban et al., 2025):** **THE RIP** tests *onyomi*/*kunyomi* hiraganization and edge-case meanings inside 2–3 sentence newspaper clippings rather than isolated flashcards.
3. **Intrinsic Grammar Integration Without Lecture Walls (*Bunshiki*; Juntunen, 2019):** Morphological attachment constraints operate directly as playable newspaper editing mechanics.
4. **Longitudinal Retention & Metacognitive Telemetry (Mihaylova et al., 2022; Kessler, 2021):** Built-in logging of First-Try Unassisted Accuracy, Hint Dependency Rate, and 7+ Day Delayed SM-2 Retention provides empirical proof of learning.

---

## 3. Core Gameplay Architecture (The Three Loops)

### 3.1 Loop 1: Kana Super Identifier (Script Zero)
* **Purpose:** Ensures total beginners never hit a reading wall on Day 1 without introducing *romaji*.
* **Mechanics:** Uses the **Circle-Drag Stroke Engine** to teach exact stroke order for all 46 *hiragana* and 46 *katakana* (plus *dakuten*, *handakuten*, and *yōon* combinations), paired with rapid audio-to-kana and visual-discrimination drills (e.g., `シ` vs. `ツ`, `ソ` vs. `ン`).
* **Progression:** Completing Script Zero unlocks Issue #1 of **The Daily Newspaper**; experienced learners can pass an optional placement skip test.

### 3.2 Loop 2: THE RIP (Kanji Drawer & Contextual Identifier)
Functions both as an **anytime offline lookup/practice lab** and as an **SM-2 remediation queue** for kanji missed in newspapers:

1. **Guided Circle-Drag Stroke Drawer:**
   * Powered by **KanjiVG** ordered SVG vector paths parsed into normalized `(x, y)` coordinates in `shared/` and rendered on each platform's native canvas.
   * Places a draggable circle at the start of each stroke; the user drags along the stroke path in exact order (with thumb-friendly hitboxes for tiny dots/hooks).
   * **Penalty & Fade Rule:** Dragging strokes in the wrong order or toggling ghost-path hints triggers immediate feedback, resets the item's combo, and caps SM-2 mastery progression until drawn cleanly from memory.
2. **Contextual Identifier ("Hiraganization" + Edge-Case Meaning):**
   * Presents a **2–3 sentence newspaper clipping** with a highlighted kanji compound or word.
   * **Step A (Hiraganization):** The player assembles the exact contextual *hiragana* reading using distractor tiles pulled from that kanji's competing *onyomi*/*kunyomi* readings (e.g., `下` in `下がる` *sa-garu* vs. `地下鉄` *chika-tetsu* vs. `靴下` *kutsu-shita*).
   * **Step B (Edge-Case Meaning):** The player selects the word's context-specific meaning among Japanese polysemous senses.

### 3.3 Loop 3: The Daily Newspaper (Core Reading & Sentence Loop)
* **Structure & Pacing:**
  * Divided into **JLPT N5 through N1**, with **Optional Benchmark Skip Tests** per tier (testing active sentence construction and blind reading recall) so players are never locked into grinding known material.
  * Players can freely open any unlocked edition, **auto-save progress at every story block (`0%–100%` task-driven completion)**, and revisit finished editions in the **Newspaper Archive**.
  * Editions take **5–7 minutes** and feature varied real-world formats: *Local Bulletins*, *Weather Forecasts*, *Sports Scores*, *Train/Café Notices*, *Street Interviews*, *Advice Columns*, and *Editorials*.
* **Diegetic Word Anatomy $\rightarrow$ Sentence Structuring:**
  * Dragging any word tile out of the **Typesetter Tray** exposes its immediate grammatical mechanics on the front (POS class like `ru-verb` vs. `u-verb`, stem shape/socket) and a pull-open **Word Anatomy Sheet** detailing lexical stratum (*wago* native, *kango* Sino-Japanese, *gairaigo* loanword), radical/phonetic split, pitch-accent step markers, and etymology/usage fun facts.
* **Six Integrated Diegetic Minigames per Edition:**
  1. **Morning Clipping Strip (`0%`):** 3 quick SM-2 review clippings pulled from words or grammar attachments missed in prior editions.
  2. **Headline Press (`20%`):** Star-Slot sentence assembly—drag word tiles from the Typesetter Tray and snap them into scrambled headline slots governed by morphological socket constraints.
  3. **Typesetter's Kanji Magnifier (`45%`):** Tap blurred *jukugo* compounds inline to inspect radicals and lock in the contextual reading.
  4. **Fact-Checker's Red Pen (`70%`):** Tap and repair broken grammar attachments in a junior reporter's draft (e.g., fixing `*takai da`, wrong verb stems before `-tai`, or missing negative polarity with `shika`).
  5. **Quote vs. Column (`85%`):** Match formal journalistic register (`de aru`, `e-to`, `ni oite`) for article copy against natural polite/casual speech and modalized out-group statements (`mitai`, `rashii`, `keigo`) for street interview quotes.
  6. **"Who Did What?" Reference Linker (`100%`, N3–N1):** Connect omitted subjects and topics (anaphora) across multi-sentence paragraphs back to their earlier referents (per Kitajima, 2002).

---

## 4. Pedagogical & Linguistic Strategy (JLPT N5–N1)

### 4.1 JLPT N5–N1 / CEFR A1–C2 Progression Matrix

| JLPT (CEFR) | Kanji Pool & KANJIDIC2 Gate | Syntactic & Register Scope | Dominant Kanji Strategy | Glossing & Scaffolding Rules |
| :--- | :--- | :--- | :--- | :--- |
| **N5 (A1)** | ~50–150 kanji; Japan Foundation N5 + `G1–G2` *kyōiku*; exclude `G8–G10`. | Strict canonical **SOV**; `desu`/`masu`, core particles (`wa, ga, o, ni, de, e`), `i`-adj `ku`-form; polite *teineigo*. | *Shokeimoji* (pictographs) + *shijimoji*; primary *kunyomi* with *okurigana*. | Full furigana on unknown kanji; audio + interactive L1 gloss; **no romaji**, no static kanji pictures. |
| **N4 (A2)** | ~300–400 kanji; `G1–G4` *kyōiku*; strict $i+1$ cap. | Combining-form attachments (`tai, sugiru, nikui`), `te`-form auxiliaries, `na` vs. `no` adjectival nouns, basic *keigo*. | Transition to *kaiimoji* & early *keiseimoji*; contrast *wago* *kunyomi* vs. *kango* *onyomi*. | Toggleable furigana on mastered N5 kanji; kana-reading recall before meaning reveal. |
| **N3 (B1)** | ~600–800 kanji; `G1–G6` *kyōiku* (1,026); exclude `G9–G10` *jinmeiyō*. | Clause embedding (`node, kara, nagara`), epistemic modals (`hazu da, kamoshirenai, rashii`), `shika` negative polarity. | Phonetic-semantic *keiseimoji* decomposition; context-driven compound reading. | Hide furigana on N5–N4 kanji; shift toward **L2 (Japanese) definitions** primary. |
| **N2 (B2)** | ~1,200–1,500 kanji; `G8` secondary *jōyō* (top 1,500 `freq`). | Nominalizers (`koto` vs. `no` before `da`/`desu`), formal news (`wake dewa nai, e-to`), 5-tier *keigo* & Territory of Information modals. | Multi-component abstract *kaiimoji*/*keiseimoji*; Lyman's Law *rendaku* diagnostics. | Furigana on N2+ targets only; expository news snippets + anaphora brackets. |
| **N1 (C1–C2)** | 2,000–2,500+ kanji; full 2,136 *jōyō* (`G1–G8`) + marked cultural `G9–G10`. | Literary/archaic (`de aru, o motte, zaru o enai`), spoken inversions, `-no wa` clefts, regional dialect recognition (Osaka/Yamaguchi). | Full SILK strategy repertoire (*tenchuumoji*, *kashamoji*); polysemous register disambiguation. | Minimal scaffolding: no automatic furigana; L2-only definitions + nuance/register notes. |

### 4.2 Automated Data Curation Gates (Protecting Beginners)

Raw Jisho.org, Tatoeba, JMdict, and KANJIDIC2 payloads are treated as untrusted input until they pass five deterministic Python gates:

1. **Kanji & Reading Hygiene Gate:** Enforce `G1–G6` for N5/N4; exclude `G9–G10` (*jinmeiyō*), JIS variants (`XJ0–XJ2`), and unmapped pre-2010 Level 1–2 kanji; strip `T1` (*nanori* name readings) and `T2` (`rad_name`); ingest **only the first** `<stroke_count>` value.
2. **Syntactic SOV Gate:** Enforce strict predicate-final SOV order and required case particles for N5/N4; quarantine spoken post-predicate inversions and incomplete `-no wa` clefts to N2–N1.
3. **Register & Dialect Quarantine:** Tag and block Osaka variants (`-ya, -hen, -haru, -toru, akan, honma`), Yamaguchi variants (`-choru, -yaro, -n, hetara`), slang `-ru` verbs, colloquial contractions (`cha/ja`), and archaic forms (`neba naranai, zaru o enai`) from N5/N4 pools.
4. **Pragmatic & Modal Gate:** Flag bare out-group 3rd-person mental/desiderative states (`-ta-gatte-iru`, `omotte-iru`) lacking mitigating modals (`mitai, sō, rashii, -n-desu-tte`); reject counter-benefactive `o-V(stem)-suru` honorifics (`#o-nusumi-sita`).
5. **Academic Grammar Attachment Gate:** Enforce lexical verb class tags (never infer `-iru/-eru` from surface form), `masu`-stem vs. plain/`nai`/`ta` vs. `te`-form (`itte` exception), block `*takai da` / `*takai darō` after *i*-adjectives, separate `na`-type vs. `no`-type adjectival nouns, require negative predicates for `shika` / `wh + mo`, require `koto` before `da`/`desu`, block `yo`/`ne` inside `kara`/`keredo`, and **never** auto-generate *rendaku* compound readings (validate strictly against JMdict + Lyman's Law).

### 4.3 Mastery-Based Scaffolding Fade & Dual-Track SM-2 Rules
* **Stage 1 (Guided):** Ghost stroke paths visible; toggleable furigana; inline micro-hints active.
* **Stage 2 (Semi-Scaffolded):** Tutorials removed; furigana hidden on mastered kanji; stroke drawer shows only numbered start circles.
* **Stage 3 (Mastery Gate):** Blank-grid stroke recall + blind contextual hiraganization + hint-free sentence assembly.
* **Hint & Wrong-Order Penalty:** Using hints or making wrong-order stroke/slot attempts still allows immediate diagnostic retry ("permission to fail"), **but caps the SM-2 quality score (`q <= 3`)**, slowing interval growth until solved cleanly without assistance.

---

## 5. Platform-Agnostic Codebase & Technical Architecture

### 5.1 Transferable Kotlin Multiplatform (KMP) Stack (Android Now $\rightarrow$ Swift & Web Later)

To keep active development focused on **Android (Kotlin)** while ensuring zero rewrite overhead when porting to **Swift (iOS)** or **Web**, all business logic lives in `shared/src/commonMain/` using pure KMP-compatible libraries:

| Layer | Avoid (Android-Only Lock-In) | Use This KMP Stack (Write Once in Kotlin) | How It Transfers to Swift (iOS) & Web |
| :--- | :--- | :--- | :--- |
| **Offline Database** | Standard Android Room | **SQLDelight** *(Android + iOS + Web)* | Generates type-safe Kotlin queries from standard `.sql` files. The single `japanese_news.db` from `verifier/` runs natively on Android (`SQLite`), iOS (`SQLite`), and Web (`sql.js` / SQLite Wasm). |
| **JSON & Data Parsing** | Gson / Moshi | **`kotlinx.serialization`** | Pure Kotlin serialization for `interactive_payload_json` newspaper blocks and KanjiVG stroke arrays across all 3 platforms. |
| **Async & Time** | Java `Date` / `Instant` | **`kotlinx.coroutines` + `kotlinx.datetime`** | Powers SM-2 review timestamps and `StateFlow`. Pair with **SKIE** later so Kotlin `Flow`/`suspend` automatically become native Swift `async/await`. |
| **Dependency Injection** | Dagger / Hilt | **Koin** | Pure Kotlin DI with zero Android/JVM compiler lock-in; works identically on Android, iOS, and Web. |
| **User Preferences** | SharedPreferences | **`multiplatform-settings`** | Stores auto-saved newspaper progress, furigana toggles, and TTS opt-out cleanly across Android, iOS (`NSUserDefaults`), and Web (`localStorage`). |
| **Circle-Drag Stroke Engine** | Android `PathMeasure` | **Pure Kotlin Stroke Math in `shared/`** | Parses KanjiVG SVG curves into normalized `(x, y)` point arrays (`0.0..1.0`) in pure Kotlin. Android (`Compose Canvas`), iOS (`SwiftUI Canvas`), and Web (`HTML5 Canvas`) render the points and pass touch coordinates back to `shared/` for validation. |
| **Offline Audio (TTS)** | Direct `TextToSpeech` calls | **`expect/actual SpeechEngine` interface** | `shared/` calls `speechEngine.speak(text, rate)`. Android implements via `TextToSpeech` (with optional Day-1 offline voice-pack prompt), iOS via `AVSpeechSynthesizer`, and Web via `window.speechSynthesis`. |
| **UI Layer** | — | **Jetpack Compose** *(Android first)* | Keeps two future paths open: build native **SwiftUI** + **React/TypeScript** UIs on top of `shared/`, **or** adopt **Compose Multiplatform** to reuse Compose screens on iOS and Web. |

* **Offline Curation Pipeline (`laboratory/`):** Python (Google Colab) using `lxml` / `xml.etree.ElementTree`, `svgpathtools`, `SudachiPy` / `fugashi` + `UniDic`, `httpx` + `BeautifulSoup4` (polite offline batch caching with `robots.txt` & 10–15s delays), `sqlite3`, and `pandas` / `gspread`.
* **Open Datasets & Assets (Attributed):** **JMdict & KANJIDIC2** (EDRDG — CC BY-SA 4.0), **KanjiVG** (Ulrich Apel — CC BY-SA 3.0), **Tatoeba** (CC BY) & graded learner corpora (NHK World Easy Japanese / JFT-Basic), **Subsetted `Noto Sans JP` / `Noto Serif JP`** (`pyftsubset`, ~3–5 MB).
* **Estimated Android APK Size:** **35 – 55 MB** (Kotlin binary 8–15 MB + curated N5–N1 SQLite DB 12–25 MB + KanjiVG SVGs 4–12 MB + subsetted fonts 3–5 MB + 0 MB native TTS).

### 5.2 Platform-Agnostic Monorepo Layout

```text
japanese-newspaper-app/
├── README.md                          # Overview, setup, EDRDG/KanjiVG/Tatoeba attribution
├── .gitignore                         # Ignores raw XML dumps, scratch DBs, Android build/
├── settings.gradle.kts                # Root Gradle workspace wiring shared/ + clients/android-app/
│
├── shared/                            # 1. PLATFORM-AGNOSTIC CORE (Kotlin Multiplatform)
│   └── src/
│       ├── commonMain/                # 100% shared across Android, iOS (Swift), and Web
│       │   ├── sqldelight/            # .sql schema & queries for japanese_news.db
│       │   ├── domain/
│       │   │   ├── srs/               # Dual-Track SM-2 + Mastery Scaffolding Fade + Hint Penalties
│       │   │   ├── grammar/           # Morphophonemic socket validator (V-stem, i-adj, shika)
│       │   │   ├── stroke/            # Normalized SVG point-sampling & circle-drag validator
│       │   │   └── models/            # WordAnatomy, NewspaperEdition, RipClipping (@Serializable)
│       │   └── platform/              # expect interfaces: SpeechEngine, DatabaseDriverFactory
│       ├── androidMain/               # Android actuals (AndroidSqliteDriver, Android TTS)
│       ├── iosMain/                   # [Future] iOS actuals (NativeSqliteDriver, AVSpeechSynthesizer)
│       └── jsMain/                    # [Future] Web actuals (WebWorkerDriver, Web Speech API)
│
├── clients/                           # 2. PLATFORM-SPECIFIC UI APPS
│   ├── android-app/                   # ACTIVE FOCUS: Kotlin + Jetpack Compose (Material 3)
│   │   └── src/main/
│   │       ├── assets/                # Copies verifier/release_db/japanese_news.db + subsetted fonts
│   │       └── kotlin/.../ui/         # Theme, Components, kana/, therip/, newspaper/
│   ├── ios-app/                       # [Future Placeholder] Xcode / SwiftUI importing shared.xcframework
│   └── web-app/                       # [Future Placeholder] React/TS or Compose Web importing shared/
│
├── laboratory/                        # 3. LABORATORY FOLDER (Google Colab / Python Pipeline)
│   ├── requirements.txt
│   ├── notebooks/
│   │   ├── 01_ingest_dictionaries.ipynb
│   │   ├── 02_filter_and_tag.ipynb
│   │   └── 03_bundle_release_db.ipynb
│   ├── src/
│   │   ├── parsers/                   # jmdict_parser.py, kanjidic_parser.py, kanjivg_parser.py
│   │   ├── validators/                # morphology_gate.py, register_quarantine.py
│   │   └── templates/                 # Semantic-slot N5/N4 micro-bulletin builders
│   └── raw_data/                      # Gitignored XML/SVG dumps
│
└── verifier/                          # 4. VERIFIER FOLDER (Linguistic Ground Truth & QA)
    ├── grammar_rules/                 # Citation-backed JSON rules (n5, n4, n3_n1)
    ├── audit_sheets/                  # pending_review/ & approved/ CSVs for native tutor QA
    ├── scripts/                       # export_to_sheets.py, verify_integrity.py
    └── release_db/
        └── japanese_news.db           # Single verified SQLite bundle for Android, iOS, & Web
```

### 5.3 Core Relational Database Schema (SQLDelight / SQLite)

```sql
-- 1. Academic Grammar Backbone
CREATE TABLE grammar_patterns (
    grammar_id TEXT PRIMARY KEY,
    jlpt_level TEXT NOT NULL,               -- 'N5'..'N1'
    pattern_name TEXT NOT NULL,
    structural_category TEXT NOT NULL,
    meaning_gloss TEXT NOT NULL,
    nuance_notes TEXT NOT NULL,
    register_restriction TEXT NOT NULL,
    source_citation TEXT NOT NULL           -- e.g., 'Essential Japanese Grammar, p. 142'
);

CREATE TABLE grammar_attachment_rules (
    rule_id INTEGER PRIMARY KEY AUTOINCREMENT,
    grammar_id TEXT NOT NULL REFERENCES grammar_patterns(grammar_id),
    preceding_pos TEXT NOT NULL,
    required_inflection TEXT NOT NULL,
    forbidden_forms TEXT,
    polarity_constraint TEXT DEFAULT 'any'
);

-- 2. Lexical, Word Anatomy & Kanji Metadata
CREATE TABLE lexical_items (
    lex_id INTEGER PRIMARY KEY AUTOINCREMENT,
    jmdict_ent_seq INTEGER UNIQUE,
    headword_kanji TEXT,
    primary_reading TEXT NOT NULL,
    pos_tag TEXT NOT NULL,
    lexical_stratum TEXT NOT NULL,          -- 'wago', 'kango', 'gairaigo'
    jlpt_tag TEXT NOT NULL,
    gloss_en TEXT NOT NULL,
    gloss_ja TEXT,
    fun_fact_note TEXT,
    register_tag TEXT DEFAULT 'standard'
);

CREATE TABLE kanji_characters (
    kanji_literal TEXT PRIMARY KEY,
    grade INTEGER,                          -- 1-6 (kyōiku), 8 (jōyō)
    accepted_stroke_count INTEGER NOT NULL,
    classical_radical INTEGER NOT NULL,
    skip_code TEXT,
    target_jlpt_tier TEXT NOT NULL,
    kanjivg_svg_paths TEXT NOT NULL         -- JSON array of ordered SVG paths
);

-- 3. Interactive Newspaper Editions & Blocks
CREATE TABLE newspaper_editions (
    edition_id INTEGER PRIMARY KEY AUTOINCREMENT,
    jlpt_level TEXT NOT NULL,
    edition_number INTEGER NOT NULL,
    section_type TEXT NOT NULL,             -- 'bulletin', 'weather', 'sports', 'interview', 'editorial'
    title_ja TEXT NOT NULL,
    title_en TEXT NOT NULL,
    is_benchmark_test BOOLEAN DEFAULT FALSE
);

CREATE TABLE newspaper_blocks (
    block_id INTEGER PRIMARY KEY AUTOINCREMENT,
    edition_id INTEGER NOT NULL REFERENCES newspaper_editions(edition_id),
    block_order INTEGER NOT NULL,
    minigame_type TEXT NOT NULL,            -- 'headline_press', 'kanji_magnifier', 'red_pen', 'quote_vs_column', 'anaphora'
    japanese_text TEXT NOT NULL,
    furigana_markup TEXT NOT NULL,
    english_translation TEXT NOT NULL,
    target_grammar_id TEXT REFERENCES grammar_patterns(grammar_id),
    interactive_payload_json TEXT NOT NULL
);

-- 4. Dual-Track SM-2 State & Evaluation Telemetry
CREATE TABLE player_srs_state (
    srs_id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_type TEXT NOT NULL,                -- 'kana', 'kanji', 'lex', 'grammar'
    item_ref_id TEXT NOT NULL,
    kumon_stage INTEGER NOT NULL DEFAULT 1, -- frozen column name: 1 (Guided) -> 2 (Semi) -> 3 (Blind Mastery)
    ease_factor REAL NOT NULL DEFAULT 2.5,
    interval_days INTEGER NOT NULL DEFAULT 0,
    repetitions INTEGER NOT NULL DEFAULT 0,
    next_due_at INTEGER NOT NULL,
    UNIQUE(item_type, item_ref_id)
);

CREATE TABLE player_mistake_logs (
    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_type TEXT NOT NULL,
    item_ref_id TEXT NOT NULL,
    error_category TEXT NOT NULL,           -- 'stroke_order', 'hiraganization', 'attachment', 'register'
    used_hint BOOLEAN NOT NULL,
    first_try_success BOOLEAN NOT NULL,
    occurred_at INTEGER NOT NULL
);
```

---

## 6. Division of Responsibilities, Expert Scrutiny & Build Roadmap

### 6.1 Zero-Hallucination Content Governance (Solo Non-Speaker Workflow)
* **Never Trust AI as Linguistic Authority:** Words/readings come strictly from **JMdict**, kanji/strokes from **KANJIDIC2 + KanjiVG**, grammar rules from published textbooks (*Essential Japanese Grammar*, Japan Foundation *Marugoto/Irodori*), and sentences from filtered authentic corpora (Tatoeba / NHK Easy) or semantic-tag-constrained N5/N4 templates.
* **Citation-Backed Audit Trail:** Every grammar rule and sentence carries a `source_citation` field.
* **Native Tutor Spreadsheet Audit (`verifier/`):** `export_to_sheets.py` exports candidate editions to Google Sheets (`[Edition ID | Japanese | Furigana | Target Grammar | Translation | Pass/Flag]`) so a native Japanese tutor or university instructor can audit 50–100 sentences in 30–45 minutes. `verify_integrity.py` blocks unapproved rows from entering `release_db/japanese_news.db`.

### 6.2 Empirical Evaluation & Telemetry Plan
* **Silent On-Device Metrics:** Log **First-Try Unassisted Accuracy**, **Hint Dependency Rate**, and **7+ Day Delayed SM-2 Retention** inside SQLDelight/SQLite.
* **Dual-Expert & Pilot Validation (Modeled on *Kanji Journey* & *Bunshiki*):** Validate the N5/N4 vertical slice with 1 Japanese language educator (content accuracy) + 1 EdTech/UI specialist (usability/cognitive load), followed by a small learner pilot using **Pretest/Posttest + GUESS-18 usability survey**.

### 6.3 Solo-Developer Execution Roadmap (Android-First, KMP-Ready)
1. **Milestone 1 (`laboratory/` + `verifier/`):** Build the Google Colab Python pipeline to parse JMdict, KANJIDIC2, and KanjiVG, apply N5/N4 curation gates, export the tutor audit sheet, and compile a seed `japanese_news.db` (all *kana*, 50 N5 kanji, 10 grammar rules, 5 sample N5 editions).
2. **Milestone 2 (`shared/` Core KMP Module):** Initialize the KMP `shared/` module (`androidTarget()` enabled first) with **SQLDelight** reading `japanese_news.db`, **Dual-Track SM-2 + Mastery Scaffolding Fade**, **Morphophonemic Validator**, and pure-Kotlin **KanjiVG Stroke Math**.
3. **Milestone 3 (`clients/android-app/` Core UI):** Build the Jetpack Compose screens for the scrollable **Daily Newspaper** (auto-save `0%–100%`, drag-to-inspect **Word Anatomy**, **Newspaper Archive**), **Kana Super Identifier**, and **THE RIP** (Compose `Canvas` circle-drag drawer + contextual hiraganization).
4. **Milestone 4 (Audio, Benchmark Tests & Telemetry):** Wire up the Android `TextToSpeech` `actual` implementation (with optional offline voice-pack prompt), **Benchmark Skip Tests**, and telemetry logging for expert and learner pilot testing.