# 07 — Centralized Milestones & Execution Roadmap (v5.0.0 — Hub-and-Spoke Newsroom)

> **Purpose:** A measurable, attainable, solo-developer execution plan taking **The Daily Babel** from an empty repository to a validated, offline-first **JLPT N5/N4 Android MVP** (with KMP readiness for future Swift/Web ports and N3–N1 scaling).
> **Rule:** Never start a new milestone until **100% of the current milestone's Measurable Definition of Done (DoD)** passes.
>
> **v5.0.0 Delta:** Updates **M1**, **M2**, **M4**, and **M5** to reflect the **Edition Dashboard → Self-Contained Minigame Pages → Diegetic Distribution & Reader Grading** architecture, Zero-English `?` hint drawer, and deterministic `verifier/` payload-integrity gates while keeping `MonolithTheme` / `BabelTheme` styling intact.

---

## Milestone Overview

| Phase | Milestone Name | Primary Focus | Target Deliverable |
| :--- | :--- | :--- | :--- |
| **M0** | **Repo & KMP Skeleton** | Gradle, KMP, Version Catalog, CI | Compilable empty monorepo (`:shared` + `:clients:android-app`) |
| **M1** | **Laboratory & Verifier Seed** | Python/Colab parsers + Payload Gates | Verified seed `japanese_news.db` (Kana + N5 Kanji + 5+ Editions passing v5.0.0 gates) |
| **M2** | **Shared KMP Core Engine** | SQLDelight, SM-2, Grammar, Session Grading | 100% unit-tested `shared/commonMain` (`EditionStateHolder` + `getEditionGradingSummary`) |
| **M3** | **Design System & Script Labs** | `MonolithTheme`, Loop 1 (Kana), Loop 2 (THE RIP) | Playable Kana Super Identifier + THE RIP (Drawer & Hiraganization) |
| **M4** | **The Daily Newspaper (v5.0.0 Hub-and-Spoke)** | Dashboard, 6 Self-Contained Pages, Distribution Grading | Complete N5 vertical slice with Zero-English `?` drawer & `0%–100%` auto-save |
| **M5** | **Audio, Telemetry & Pilot QA** | Offline TTS, Licenses, Expert & User Testing | Release-ready APK/AAB + Native-Tutor & GUESS-18 validation |
| **M6** | **Post-MVP Scaling** | N4–N1 Expansion + Swift/Web Ports | Multi-tier editions + iOS/Web `actual` bridges |

---

## Milestone 0: Repository & KMP Toolchain Initialization
**Goal:** Establish the platform-agnostic monorepo structure so AI agents and Android Studio build cleanly from Day 1.

### Tasks
- [ ] Initialize Git repository with `.gitignore` (ignoring `laboratory/raw_data/`, scratch DBs, and Android `build/`).
- [ ] Create top-level folders: `specs/`, `shared/`, `clients/android-app/`, `clients/ios-app/`, `clients/web-app/`, `laboratory/`, and `verifier/`.
- [ ] Configure `gradle/libs.versions.toml` and `settings.gradle.kts` per `05_dependencies_build_spec.md`.
- [ ] Configure `shared/build.gradle.kts` with `androidTarget()` active (`iosArm64()` and `js()` commented as ready placeholders).
- [ ] Wire **Koin** DI and **SQLDelight** plugin in `:shared` and `:clients:android-app`.

### Measurable Definition of Done (DoD)
- `./gradlew :shared:assembleDebug :clients:android-app:assembleDebug` exits with code `0` (zero errors).
- Blank Android app launches on an emulator/device (API 26+).
- Zero forbidden dependencies (`Hilt`, `Gson`, `Room`, `Retrofit`) exist in any `build.gradle.kts`.

---

## Milestone 1: Offline Laboratory & Verifier Seed Pipeline (N5 Slice)
**Goal:** Build the offline Python/Colab pipeline to ingest open-source datasets, enforce linguistic + payload-integrity gates, and produce a verified seed `japanese_news.db`.

### Tasks
- [ ] Download bulk archives (`JMdict_e.gz`, `kanjidic2.xml.gz`, KanjiVG SVGs) into `laboratory/raw_data/`.
- [ ] Implement `jmdict_parser.py`, `kanjidic_parser.py` (first `<stroke_count>` only; strip `nanori`/`rad_name`), and `kanjivg_parser.py` (ordered SVG path JSON arrays).
- [ ] Implement N5/N4 curation gates in `laboratory/src/validators/` (`G1–G6` kanji cap, SOV check, dialect/slang quarantine, whole-word `SudachiPy` + JMdict furigana alignment).
- [ ] Implement v5.0.0 **Payload Integrity Gates** in `laboratory/src/validators/` and `verifier/scripts/verify_integrity.py`:
  - Reject punctuation/bare-particle tokens in `morning_clipping`.
  - Reject mid-word predicate splits in `headline_press` and enforce `SyntacticRole` tags.
  - Enforce non-empty `contextSentence` and mora-count parity in `kanji_magnifier`.
  - Assert `mutatedToken != correctToken` in `red_pen` and `targetSpan != antecedentSpan` in `anaphora`.
  - Enforce written plain-form vs. spoken modal/polite contrast in `quote_vs_column`.
- [ ] Author `verifier/grammar_rules/n5_grammar.json` with citation-backed N5 grammar patterns and attachment rules.
- [ ] Create **5+ varied N5 Newspaper Editions** (with `scene_badge_id`) + **1 N5 Benchmark Skip Test** and export to CSV via `export_to_sheets.py`.
- [ ] Run `verify_integrity.py` to enforce `tutor_status == 'PASS'`, `source_id` attribution completeness, and generate `verifier/release_db/japanese_news.db` + `licenses.json`.
- [ ] Subset `Noto Sans JP` and `Noto Serif JP` via `pyftsubset` into `clients/android-app/src/main/assets/fonts/`.

### Measurable Definition of Done (DoD)
- `japanese_news.db` is **< 5 MB** for the seed slice and contains:
  - **92** base *hiragana* & *katakana* entries with valid KanjiVG SVG JSON arrays.
  - **50+** N5 kanji (`grade` 1–2) with verified first-entry stroke counts and radicals.
  - **100–150+** curated N5 `lexical_items` with POS, stratum (`wago`/`kango`/`gairaigo`), and `source_id`.
  - **10+** `grammar_patterns` + `grammar_attachment_rules` with textbook citations.
  - **5+** N5 newspaper editions (6 blocks each) + **1** benchmark test.
- `verify_integrity.py` passes with **0** unapproved rows, **0** broken foreign keys, **0** payload-integrity failures, and **100%** attribution coverage.

---

## Milestone 2: Shared KMP Core Engine (`shared/src/commonMain/`)
**Goal:** Implement 100% of the app's mathematical, linguistic, session-grading, and database logic in pure Kotlin with zero Android dependencies.

### Tasks
- [ ] Write `JapaneseNews.sq` schema (including `edition_id`/`block_id` on `player_mistake_logs`, `is_distributed` on `edition_progress`, and `scene_badge_id` on `newspaper_editions`).
- [ ] Implement `DualTrackSm2Engine.kt` with **Dual-Track Isolation** (Lexical/Kanji vs. Grammar), **Kumon Stage Escalation** (Stage 1 → 2 → 3), and **Hint/Wrong-Order Quality Caps** (`q <= 3`).
- [ ] Implement `MorphophonemicValidator.kt` enforcing verb-class stem attachments, *i*-adjective `*takai da` blocking, `na` vs. `no` adjectival nouns, and `shika` negative polarity.
- [ ] Implement `SvgPathSampler.kt` and `CircleDragValidator.kt` (`0.14f` tolerance, micro-stroke auto-snap, wrong-order penalty).
- [ ] Implement `NewsroomRole` metadata, updated v5.0.0 `MinigamePayload` contracts, `EditionStateHolder` (`Dashboard` → `ActiveMinigame` → `DistributionGrading`), and `SrsTelemetryRepository.getEditionGradingSummary(editionId)`.
- [ ] Define `expect class DatabaseDriverFactory` and `interface SpeechEngine`, plus their `androidMain` `actual` implementations.

### Measurable Definition of Done (DoD)
- `./gradlew :shared:testDebugUnitTest` passes with **100% pass rate** across unit tests covering:
  - SM-2 clean mastery (`q = 5`), hint penalty (`q = 3`), lapse (`q = 2`), and Dual-Track isolation.
  - Morphophonemic validation (valid vs. invalid attachments including `*takai da` and `iku -> itte`).
  - Circle-drag stroke order acceptance, wrong-order rejection, and micro-stroke snapping.
  - `EditionStateHolder` state transitions and `getEditionGradingSummary(editionId)` aggregation.
- `grep -rn "import android\." shared/src/commonMain/` returns **0 matches**.

---

## Milestone 3: Design System (`MonolithTheme`) & Script Labs (Loops 1 & 2)
**Goal:** Build the centralized Compose styling layer and ship playable **Kana Super Identifier** and **THE RIP** labs.

### Tasks
- [ ] Implement `ui/theme/` (`MonolithColors`, `MonolithTypography`, `MonolithSpacing`, `MonolithShapes`, `MonolithMotion`, `MonolithTheme`).
- [ ] Build reusable primitives in `ui/components/primitives/` (`MonolithCard`, `MonolithButton`, `MonolithWordTile`, `MonolithBadge`, `MonolithDivider`).
- [ ] Build shared components: `FuriganaRubyText.kt`, `WordAnatomySheet.kt`, and `CircleDragCanvas.kt`.
- [ ] Build **Loop 1 (`ui/kana/`)**: Row-grouped *hiragana*/*katakana* grid, `CircleDragCanvas` stroke practice, look-alike discrimination (`シ`/`ツ`, `ソ`/`ン`), and optional Placement Skip Test.
- [ ] Build **Loop 2 (`ui/therip/`)**: Toggle between **SM-2 Due Queue** and **Anytime Offline Lab**, featuring **Tab A (Stroke Drawer)** with Kumon Stage 1–3 fade and **Tab B (Contextual Hiraganization + Edge-Case Meaning)** inside 2–3 sentence clippings.

### Measurable Definition of Done (DoD)
- All bottom-nav tabs navigate smoothly with zero crashes.
- Player can draw a full kana/kanji via circle-drag, trigger a wrong-order red-pen shake + SM-2 penalty, and complete a Contextual Hiraganization clipping in **THE RIP**.
- Zero hardcoded hex colors or raw `FontFamily` calls exist inside `ui/kana/` or `ui/therip/`.

---

## Milestone 4: The Daily Newspaper (Loop 3 — v5.0.0 Hub-and-Spoke Vertical Slice)
**Goal:** Ship the **Edition Dashboard → Self-Contained Minigame Pages → Diegetic Distribution & Reader Grading** experience using existing `MonolithTheme` styles and `MonolithMotion` presets.

### Tasks
- [ ] Build **Edition Selector & Newspaper Archive** (filter by JLPT tier, open any unlocked edition freely, show `"Published"` stamp on distributed editions).
- [ ] Build **`EditionDashboardRoute(editionId)`**: Sticky masthead + `scene_badge_id` icon + `0%–100%` progress bar + 6 `NewsroomRole` desk `MonolithCard`s with description, completion stamp, and **Play** button.
- [ ] Build **`MinigamePageRoute(editionId, blockId)`**: Full-screen `MinigameHost` with top-bar `?` Zero-English Hint Drawer (`usedHint = true` logging) and full-viewport hands-on animations for all **6 self-contained minigame pages**:
  1. `MorningClippingPage` (*News Librarian* — Cloze-in-Context + Tap-to-Hear).
  2. `HeadlinePressPage` (*Compositor* — `Topic は` / `Body` / `Ending 。` syntactic sockets + `socketSnap`/`errorReject`).
  3. `KanjiMagnifierPage` (*Galley Proofreader* — in-sentence *jukugo* blur-to-sharp focus + TTS on lock-in).
  4. `RedPenPage` (*Copy Editor* — inline red squiggle on mutated token + compact red-pen stamp selector).
  5. `QuoteVsColumnPage` (*Beat Reporter* — two-zone Reporter Byline vs. Speech Bubble drag-and-drop).
  6. `ReferenceLinkerPage` (*Managing Editor* — tap antecedent word inside paragraph to draw ink arc).
- [ ] Build **`DistributionGradingRoute(editionId)`**: Triggered at `100%` completion; plays `"Going to Press / Distribution"` `stampSlam` sequence, displays **Reader Grading** (first-try accuracy & hint independence), and renders **Mistake Recap Cards** grouped by `error_category` with one-tap deep links to **THE RIP**.
- [ ] Implement **N5 Benchmark Skip Test** (active sentence assembly + blind reading recall without furigana crutches).

### Measurable Definition of Done (DoD)
- Player can complete all **5+ seed N5 editions** via `EditionDashboard → MinigamePage → DistributionGrading`, force-close mid-edition, reopen, and resume at the exact saved percentage.
- Every minigame runs on its own full-screen route without vertical scroll interference during drag gestures.
- Completing 100% of an edition triggers the Distribution sequence, displays session-scoped Reader Grading accurately reflecting `player_mistake_logs`, and marks `is_distributed = 1` (`"Published"`).
- Missing a grammar socket queues only the `GRAMMAR` track in `player_srs_state`.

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
