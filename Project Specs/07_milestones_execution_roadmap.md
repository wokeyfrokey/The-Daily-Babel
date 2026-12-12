# 07 — Centralized Milestones & Execution Roadmap (Project Monolith)

> **Purpose:** A measurable, attainable, solo-developer execution plan taking **Project Monolith** from an empty repository to a validated, offline-first **JLPT N5/N4 Android MVP** (with KMP readiness for future Swift/Web ports and N3–N1 scaling).
> **Rule:** Never start a new milestone until **100% of the current milestone's Measurable Definition of Done (DoD)** passes.

---

## Milestone Overview

| Phase | Milestone Name | Primary Focus | Target Deliverable |
| :--- | :--- | :--- | :--- |
| **M0** | **Repo & KMP Skeleton** | Gradle, KMP, Version Catalog, CI | Compilable empty monorepo (`:shared` + `:clients:android-app`) |
| **M1** | **Laboratory & Verifier Seed** | Python/Colab parsers + Tutor Audit | Verified seed `japanese_news.db` (Kana + 50 N5 Kanji + 5 Editions) |
| **M2** | **Shared KMP Core Engine** | SQLDelight, SM-2, Grammar, Stroke Math | 100% unit-tested `shared/commonMain` (zero `android.*` imports) |
| **M3** | **Design System & Script Labs** | `MonolithTheme`, Loop 1 (Kana), Loop 2 (THE RIP) | Playable Kana Super Identifier + THE RIP (Drawer & Hiraganization) |
| **M4** | **The Daily Newspaper (MVP)** | Loop 3 (6 Minigames, Word Anatomy, Archive) | Complete N5 vertical slice with `0%–100%` auto-save & Skip Test |
| **M5** | **Audio, Telemetry & Pilot QA** | Offline TTS, Licenses, Expert & User Testing | Release-ready APK (~35–55 MB) + Native-Tutor & GUESS-18 validation |
| **M6** | **Post-MVP Scaling** | N4–N1 Expansion + Swift/Web Ports | Multi-tier editions + iOS/Web `actual` bridges |

---

## Milestone 0: Repository & KMP Toolchain Initialization
**Goal:** Establish the platform-agnostic monorepo structure so DeepSeek and Android Studio build cleanly from Day 1.

### Tasks
- [ ] Initialize Git repository with `.gitignore` (ignoring `laboratory/raw_data/`, scratch DBs, and Android `build/`).
- [ ] Create top-level folders: `specs/`, `shared/`, `clients/android-app/`, `clients/ios-app/`, `clients/web-app/`, `laboratory/`, and `verifier/`.
- [ ] Configure `gradle/libs.versions.toml` and `settings.gradle.kts` per `specs/05_DEPENDENCIES_AND_BUILD_SPEC.md`.
- [ ] Configure `shared/build.gradle.kts` with `androidTarget()` active (`iosArm64()` and `js()` commented as ready placeholders).
- [ ] Wire **Koin** DI and **SQLDelight** plugin in `:shared` and `:clients:android-app`.

### Measurable Definition of Done (DoD)
- `./gradlew :shared:assembleDebug :clients:android-app:assembleDebug` exits with code `0` (zero errors).
- Blank Android app launches on an emulator/device (API 26+).
- Zero forbidden dependencies (`Hilt`, `Gson`, `Room`, `Retrofit`) exist in any `build.gradle.kts`.

---

## Milestone 1: Offline Laboratory & Verifier Seed Pipeline (N5 Slice)
**Goal:** Build the offline Python/Colab pipeline to ingest open-source datasets, enforce linguistic/ethical gates, and produce a verified seed `japanese_news.db`.

### Tasks
- [ ] Download bulk archives (`JMdict_e.gz`, `kanjidic2.xml.gz`, KanjiVG SVGs) into `laboratory/raw_data/`.
- [ ] Implement `jmdict_parser.py`, `kanjidic_parser.py` (first `<stroke_count>` only; strip `nanori`/`rad_name`), and `kanjivg_parser.py` (ordered SVG path JSON arrays).
- [ ] Implement N5/N4 curation gates in `laboratory/src/validators/` (`G1–G6` kanji cap, SOV check, dialect/slang quarantine, `SudachiPy` furigana alignment).
- [ ] Author `verifier/grammar_rules/n5_grammar.json` with **10 citation-backed N5 grammar patterns** and attachment rules.
- [ ] Create **5 varied N5 Newspaper Editions** (*Local Bulletin*, *Weather*, *Café Notice*, *Train Directions*, *Short Interview*) + **1 N5 Benchmark Skip Test** and export to CSV via `export_to_sheets.py`.
- [ ] Run `verify_integrity.py` to enforce `tutor_status == 'PASS'`, `source_id` attribution completeness, and generate `verifier/release_db/japanese_news.db` + `licenses.json`.
- [ ] Subset `Noto Sans JP` and `Noto Serif JP` via `pyftsubset` into `clients/android-app/src/main/assets/fonts/`.

### Measurable Definition of Done (DoD)
- `japanese_news.db` is **< 5 MB** for the seed slice and contains:
  - **92** base *hiragana* & *katakana* entries with valid KanjiVG SVG JSON arrays.
  - **50** N5 kanji (`grade` 1–2) with verified first-entry stroke counts and radicals.
  - **100–150** curated N5 `lexical_items` with POS, stratum (`wago`/`kango`/`gairaigo`), and `source_id`.
  - **10** `grammar_patterns` + `grammar_attachment_rules` with textbook citations.
  - **5** N5 newspaper editions (at least **20** interactive blocks total) + **1** benchmark test.
- `verify_integrity.py` passes with **0** unapproved rows, **0** broken foreign keys, and **100%** attribution coverage.

---

## Milestone 2: Shared KMP Core Engine (`shared/src/commonMain/`)
**Goal:** Implement 100% of the app's mathematical, linguistic, and database logic in pure Kotlin with zero Android dependencies.

### Tasks
- [ ] Write `JapaneseNews.sq` schema and typed SQLDelight queries (`selectDueSrsItems`, `selectEditionBlocks`, `upsertEditionProgress`, `insertMistakeLog`).
- [ ] Implement `DualTrackSm2Engine.kt` with **Dual-Track Isolation** (Lexical/Kanji vs. Grammar), **Mastery Stage Escalation** (Stage 1 $\rightarrow$ 2 $\rightarrow$ 3), and **Hint/Wrong-Order Quality Caps** (`q <= 3`).
- [ ] Implement `MorphophonemicValidator.kt` enforcing verb-class stem attachments (`masu_stem`, `te_form` + `itte`), *i*-adjective `*takai da` blocking, `na` vs. `no` adjectival nouns, and `shika` negative polarity.
- [ ] Implement `SvgPathSampler.kt` (normalizing KanjiVG `109x109` paths to `0.0..1.0` polylines) and `CircleDragValidator.kt` (thumb-friendly `0.14f` tolerance, micro-stroke auto-snap, and wrong-order penalty detection).
- [ ] Define `expect class DatabaseDriverFactory` and `interface SpeechEngine`, plus their `androidMain` `actual` implementations.

### Measurable Definition of Done (DoD)
- `./gradlew :shared:testDebugUnitTest` passes with **100% pass rate** across at least **25 unit tests** covering:
  - SM-2 clean mastery (`q = 5`), hint penalty (`q = 3`), lapse (`q = 2`), and Dual-Track isolation.
  - Morphophonemic validation (valid vs. invalid attachments including `*takai da` and `iku -> itte`).
  - Circle-drag stroke order acceptance, wrong-order rejection, and micro-stroke snapping.
- `grep -rn "import android\." shared/src/commonMain/` returns **0 matches**.

---

## Milestone 3: Design System (`MonolithTheme`) & Script Labs (Loops 1 & 2)
**Goal:** Build the centralized Compose styling layer and ship playable **Kana Super Identifier** and **THE RIP** labs.

### Tasks
- [ ] Implement `ui/theme/` (`MonolithColors`, `MonolithTypography`, `MonolithSpacing`, `MonolithShapes`, `MonolithMotion`, `MonolithTheme`).
- [ ] Build reusable primitives in `ui/components/primitives/` (`MonolithCard`, `MonolithButton`, `MonolithWordTile`, `MonolithBadge`, `MonolithDivider`).
- [ ] Build shared components: `FuriganaRubyText.kt`, `WordAnatomySheet.kt`, and `CircleDragCanvas.kt`.
- [ ] Build **Loop 1 (`ui/kana/`)**: Row-grouped *hiragana*/*katakana* grid, `CircleDragCanvas` stroke practice, look-alike discrimination (`シ`/`ツ`, `ソ`/`ン`), and optional Placement Skip Test.
- [ ] Build **Loop 2 (`ui/therip/`)**: Toggle between **SM-2 Due Queue** and **Anytime Offline Lab**, featuring **Tab A (Stroke Drawer)** with Mastery Stage 1–3 fade and **Tab B (Contextual Hiraganization + Edge-Case Meaning)** inside 2–3 sentence clippings.

### Measurable Definition of Done (DoD)
- All 3 bottom-nav tabs (`Newspaper`, `THE RIP`, `Kana`) navigate smoothly with zero crashes.
- Player can draw a full kana/kanji via circle-drag, trigger a wrong-order red-pen shake + SM-2 penalty, and complete a Contextual Hiraganization clipping in **THE RIP**.
- Zero hardcoded hex colors or raw `FontFamily` calls exist inside `ui/kana/` or `ui/therip/`.

---

## Milestone 4: The Daily Newspaper (Loop 3 — N5 Vertical Slice)
**Goal:** Ship the complete, diegetic scrollable newspaper experience with all 6 integrated minigames, Word Anatomy inspection, and auto-save.

### Tasks
- [ ] Build **Edition Selector & Newspaper Archive** (filter by JLPT tier, open any unlocked edition freely, show "Published" stamp on completed editions).
- [ ] Build **Scrollable Edition Screen (`LazyColumn`)** with sticky masthead and task-driven `0%–100%` progress bar auto-saved to `edition_progress` after every block.
- [ ] Implement all **6 diegetic minigames**:
  1. `MorningClippingStrip` (3 due SM-2 cards).
  2. `HeadlinePressBlock` (Typesetter Tray drag-and-drop into Star-Slot headlines + pull-open `WordAnatomySheet`).
  3. `KanjiMagnifierBlock` (tap blurred *jukugo* to lock contextual reading).
  4. `RedPenBlock` (tap highlighted grammar errors and repair with 1–2 line diagnostic feedback).
  5. `QuoteVsColumnBlock` (match formal news vs. polite/modalized spoken quotes).
  6. `ReferenceLinkerBlock` (tap omitted-subject verb and link to antecedent noun).
- [ ] Implement **N5 Benchmark Skip Test** (active sentence assembly + blind reading recall without furigana crutches).

### Measurable Definition of Done (DoD)
- Player can complete all **5 seed N5 editions** from `0%` to `100%`, force-close the app mid-edition, reopen, and resume at the exact saved percentage.
- Dragging a word tile opens `WordAnatomySheet` showing POS, stratum, radicals, and fun facts without blocking gameplay.
- Missing a grammar socket queues only the `GRAMMAR` track in `player_srs_state` (verified via database inspection).

---

## Milestone 5: Offline Audio, Telemetry, Expert Audit & Pilot Validation
**Goal:** Polish the release build, verify legal/ethical compliance, and validate pedagogical effectiveness with experts and learners.

### Tasks
- [ ] Wire Day-1 `SpeechEngine.isJapaneseAvailable()` check with non-blocking voice-pack download prompt and persistent **"Continue Without Audio (Opt Out)"** preference.
- [ ] Build the **About / Open-Source Licenses** screen dynamically reading `assets/licenses.json` (crediting EDRDG, KanjiVG, Tatoeba, Noto Fonts).
- [ ] Implement **Opt-In Anonymized Telemetry CSV Export** (First-Try Unassisted Accuracy, Hint Dependency Rate, 7+ Day Delayed SM-2 Retention).
- [ ] Enable R8/ProGuard shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) and profile cold-start + SQLite query latency.
- [ ] Conduct **Dual-Expert Audit** (1 Japanese language educator auditing `verifier/audit_sheets/` + 1 EdTech/UI reviewer) and a small **N5 Learner Pilot** (Pretest/Posttest + GUESS-18 usability survey).

### Measurable Definition of Done (DoD)
- Release APK/AAB size is **<= 55 MB** and runs **100% offline in Airplane Mode** with zero crashes.
- **100%** of bundled N5 sentences have native-tutor `PASS` sign-off in `verifier/audit_sheets/approved/`.
- Pilot telemetry successfully exports anonymized First-Try Accuracy and Delayed Retention CSVs.

---

## Milestone 6: Post-MVP Scaling (N4–N1 & Cross-Platform Ports)
**Goal:** Expand the verified newspaper library from N4 to N1 and activate Swift (iOS) and Web clients.

### Tasks
- [ ] Expand `verifier/grammar_rules/` and `laboratory/` batches to **N4** (~300 kanji), **N3** (~650 kanji, L2 Japanese glosses), **N2** (~1,200 kanji, *keigo* & news essays), and **N1** (2,136 *jōyō* kanji, literary/dialect recognition).
- [ ] Uncomment `iosArm64()` in `shared/build.gradle.kts`, add `NativeSqliteDriver` + `AVSpeechSynthesizer` in `iosMain`, and build `clients/ios-app/` in SwiftUI.
- [ ] Uncomment `js(IR)`/`wasmJs()` in `shared/build.gradle.kts`, add `WebWorkerDriver` + Web Speech API in `jsMain`, and build `clients/web-app/`.

### Measurable Definition of Done (DoD)
- Each newly added JLPT tier ships with **>= 15 tutor-verified editions** + **1 Benchmark Skip Test**.
- `shared/` compiles to `.xcframework` (iOS) and JS/Wasm (Web) with **0 changes** to `commonMain` domain logic.