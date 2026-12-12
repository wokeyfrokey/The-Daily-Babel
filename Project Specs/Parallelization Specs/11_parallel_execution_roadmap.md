# 11 — Japanese-First Parallel Execution Roadmap (3 Persistent Worktree Lanes)

> **Instructions for AI Coding Agents & Solo Lead:**
> This specification governs the parallel development lifecycle of **The Daily Babel** through **v1.0 Japanese Production Release (`ja`, 92 Kana + JLPT N5–N1)**.
> **Execution Paradigm:** Hub-and-Spoke Git Worktrees with **3 persistent worker lanes** (`track/data`, `track/kmp`, `track/ui`) synchronizing at sequential integration gates on `main`.
> **HARD RULE:** No worker may modify files outside its assigned directory boundary. Any change to `BabelDatabase.sq` or `gradle/libs.versions.toml` happens **exclusively** on `main` and is merged downward into the 3 worktrees.

---

## 1. Scope & Persistent Worktree Topology

### Active v1.0 Scope: Japanese (`ja`, JLPT N5–N1)
* **Shipped Curriculum:** 92 canonical base Kana (46 Hiragana + 46 Katakana), JLPT N5–N1 academic grammar patterns with strict morphophonemic attachment rules, EDRDG JMdict/KANJIDIC2 lexical & kanji metadata, KanjiVG normalized stroke paths, and Tatoeba-grounded newspaper editions across all 6 interactive minigames.
* **Future-Language Readiness (Dormant Skeletons Only):** The `language_code TEXT NOT NULL DEFAULT 'ja'` schema contract and empty `.gitkeep` directories (`laboratory/packs/{de,fr,it,zh}/`, `verifier/packs/{de,fr,it,zh}/`) remain in place so future language projects drop in without refactoring—with **zero** non-Japanese parsing, UI, or testing work during v1.0.

### The 3 Persistent Worktree Workers (Long-Lived Branches)
Rather than creating and deleting throwaway branches at every step, you maintain **3 permanent sibling directories** alongside your primary repository. Each folder is checked out to its own dedicated long-lived branch:

```text
JapaneseLearningGame/
├── The-Daily-Babel/          ──▶ Branch: main        (Integration Hub, Contract Freeze & Releases)
├── babel-worker-data/        ──▶ Branch: track/data  (Worker 1: laboratory/, verifier/, assets/, fonts)
├── babel-worker-kmp/         ──▶ Branch: track/kmp   (Worker 2: shared/src/commonMain & androidMain)
└── babel-worker-ui/          ──▶ Branch: track/ui    (Worker 3: clients/android-app/src/main/kotlin/.../ui/)
```

### The Branch Reuse Rhythm
1. **Parallel Execution:** Workers 1, 2, and 3 execute their milestone deliverables concurrently inside their isolated folders.
2. **Sequential Integration Gate (`main`):** Once a milestone's tracks pass their local verification checks, `main` merges them in strict dependency order: `track/data` $\rightarrow$ `track/kmp` $\rightarrow$ `track/ui`.
3. **Downward Sync:** After `main` builds cleanly and passes your playtest/audit gate, each persistent worktree runs `git merge main` to absorb the new baseline and immediately begins the next milestone on the same branch.

---

## 2. Granular 12-Milestone Execution Matrix

### Phase I: Foundation, Schema Freeze & N5 Data Factory (`M0` – `M2`)
*Goal: Lock down the verified, multi-language-ready SQLite contract on `main` and produce the full N5 Japanese corpus + subsetted fonts.*

| Milestone | Mode | Active Branch / Worker | Owned Directories | Concrete Engineering Tasks | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M0: Repo Scaffold & 5-Tab Shell** *(Done)* | **Sequential** | `main` | Root Gradle, `shared/`, `clients/android-app/`, `laboratory/`, `verifier/` | 1. Bootstrap Gradle 8.9 wrapper & KMP + Compose skeleton.<br>2. Set up 5-tab nav shell (`Home`, `Script`, `Newspaper`, `THE RIP`, `Library`) landing on `Home`.<br>3. Verify 0 Android imports in `commonMain` & R8 release build. | • Run `.\gradlew.bat assembleDebug` locally.<br>• Approve 5-tab IA & `daily_babel.db` naming. | `BUILD SUCCESSFUL` + initial baseline commit on `main`. |
| **M1A: Schema & Pipeline Smoke Build** *(Done)* | **Sequential** | `main` | `BabelDatabase.sq`, `laboratory/packs/ja/`, `verifier/packs/ja/` | 1. Generalize columns (`language_code`, `target_text`, `phonetic_markup`) & add `data_sources_attribution` FKs.<br>2. Build JMdict, KANJIDIC2, KanjiVG, Tatoeba parsers & curation gates.<br>3. Build `export_audit_csv.py` & `build_verified_db.py`. | • **[AUDIT]** Commission DeepSeek independent audit of Qwen's M1A output. | Audit report generated (flagged F1–F4 blockers). |
| **M1B: Contract Hardening & Freeze** *(Verified — Ready to Tag)* | **Sequential** | `main` | `BabelDatabase.sq`, `schema_ddl.py`, `build_verified_db.py`, `parse_kanjivg.py`, `packs/{de,fr,it,zh}/.gitkeep` | 1. Stamp `PRAGMA user_version = 1` in `build_verified_db.py` (F1).<br>2. Upgrade `verify_sync_with_sq` to full `PRAGMA table_info` + FK structural diff (F2).<br>3. Restrict base kana to canonical 92 `KANA_BASE` glyphs (F3).<br>4. Add `language_code` to `player_mistake_logs` (F4).<br>5. Add dormant `.gitkeep` skeletons for future languages. | • **[AUDIT]** Confirm F1–F4 verification outputs (`user_version = 1`, `92` kana, 0 drift diffs, `BUILD SUCCESSFUL`).<br>• Commit frozen contract on `main`, tag `v0.1-contract-freeze`, & spawn the 3 persistent worktrees. | `v0.1-contract-freeze` tagged on `main`; all 3 worktrees created. |
| **M2: Full N5 Corpus & Subsetted Fonts** | **Parallel (Worker 1)** *(Runs concurrently with M3)* | `track/data`<br>*(Worker 1)* | `laboratory/packs/ja/`, `verifier/packs/ja/`, `clients/android-app/src/main/{assets,res/font}/` | 1. Parse full EDRDG JMdict/KANJIDIC2, KanjiVG, & Tatoeba dumps for N5 (`G1–G2` kanji ceiling, $\le 12$ tokens).<br>2. Link `target_grammar_id` across all 20 N5 academic grammar patterns.<br>3. Curate 5 full N5 newspaper editions + 1 N5 placement benchmark covering all 6 minigames.<br>4. Subset Noto Serif JP & Noto Sans JP (`fonttools`, $< 4\text{ MB}$). | • **[COLAB]** Run Colab notebook to download & parse full open-source dumps + subset Noto fonts.<br>• **[AUDIT]** Review `audit_blocks.csv` (`PASS`/`FLAG`) & approve N5 editions + `licenses.json`. | Verified N5 `daily_babel.db`, `licenses.json`, & subsetted fonts ready in `track/data`. |

---

### Phase II: Parallel Core Engine & UI Assembly (`M3` – `M5`)
*Goal: Build the platform-agnostic KMP pedagogical engines, `StateHolder` controllers, and Jetpack Compose views simultaneously across isolated worktrees, converging into a playable N5 Android APK.*

| Milestone | Mode | Active Branch / Worker | Owned Directories | Concrete Engineering Tasks | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M3A: KMP Repositories & Pedagogical Engines** | **Parallel (Worker 2)** | `track/kmp`<br>*(Worker 2)* | `shared/src/commonMain/kotlin/.../{config,platform,data,domain}/`, `androidMain/` | 1. Implement Android `DatabaseDriverFactory` (copies `assets/daily_babel.db` on first boot + asserts `PRAGMA user_version == 1`) & `SpeechEngine`.<br>2. Implement SQLDelight repositories (`Script`, `Newspaper`, `Curriculum`, `SrsTelemetry`).<br>3. Build `DualTrackSm2Engine` (separate Word vs. Grammar tracks), `KumonScaffoldingPolicy` (3-clean-review escalation & hint penalty), `MorphophonemicValidator`, & `NormalizedStrokeEngine`. | • **[AUDIT]** Review unit test results for SM-2 intervals, Kumon hint penalties, and stroke-order tolerances. | `.\gradlew.bat :shared:testDebugUnitTest` passes 100%. |
| **M3B: Design Tokens & Reusable Compose Primitives** | **Parallel (Worker 3)** | `track/ui`<br>*(Worker 3)* | `clients/android-app/src/main/kotlin/.../ui/{theme,components}/` | 1. Implement `BabelColors` (warm newsprint daylight + dark ink), `BabelTypography`, `BabelSpacing`, `BabelShapes`, `BabelMotion`.<br>2. Build `BabelCard`, `BabelWordTile` (magnetic drag-and-drop), `FuriganaRubyText`, & `CircleDragStrokeCanvas`. | • **[UI DECISION]** Inspect visual previews of the newsprint palette, typography scale, and tile/canvas components; approve or request tweaks. | Zero hardcoded `Color`/`dp`/`sp` literals; `:clients:android-app:assembleDebug` green. |
| **M4A: KMP Presentation Controllers (`StateHolders`)** | **Parallel (Worker 2)** *(Continues on `track/kmp`)* | `track/kmp`<br>*(Worker 2)* | `shared/src/commonMain/kotlin/.../presentation/{base,home,script,newspaper,therip,library}/` | 1. Build `BaseStateHolder` (`StateFlow` + one-shot `UiEffect` channel).<br>2. Implement all 5 ViewModels (`HomeStateHolder`, `ScriptStateHolder`, `NewspaperStateHolder`, `TheRipStateHolder`, `LibraryStateHolder`) with edition auto-save ($0\%\text{–}100\%$) and cross-tab `itemId` deep-linking. | • **[UI DECISION]** Confirm the exact `UiState` fields and `UiEvent` gestures for all 5 tabs before screens bind to them. | `:shared:assembleDebug` compiles cleanly with 0 platform imports. |
| **M4B: 5-Tab Feature Screens & 6 Minigame Renderers** | **Parallel (Worker 3)** *(Continues on `track/ui`)* | `track/ui`<br>*(Worker 3)* | `clients/android-app/src/main/kotlin/.../ui/{home,script,newspaper,therip,library}/` | 1. `HomeScreen`: Daily Desk, due SM-2 clippings, benchmark placement.<br>2. `ScriptScreen`: 92 Kana Super Identifier + stroke drills.<br>3. `NewspaperScreen`: Broadsheet layout + all 6 minigame block renderers.<br>4. `TheRipScreen`: Kanji stroke drawer + contextual hiraganization.<br>5. `LibraryScreen`: Offline JMdict/grammar lookup, archive, attributions, settings. | • **[UI DECISION]** Review screen layouts for the 6 newspaper minigames and THE RIP dissection flow. | All 5 screens compile cleanly against `UiState` interfaces with 0 cross-loop imports. |
| **M5: N5 Vertical Slice Integration** | **Sequential** | `main` *(Merge `track/data` $\rightarrow$ `track/kmp` $\rightarrow$ `track/ui`)* | `clients/android-app/.../{di,BabelApplication.kt,MainActivity.kt}` | 1. Merge `track/data`, `track/kmp`, and `track/ui` into `main`.<br>2. Wire Koin DI (`AndroidAppModule`) connecting SQLDelight repositories & `StateHolders` to Compose screens.<br>3. Sync all 3 worktrees (`git merge main`). | • **[UI DECISION / PLAYTEST]** Install debug APK on Android phone/emulator (`installDebug`) and playtest the full N5 loop end-to-end.<br>• Log UX friction & tuning adjustments. | Playable N5 offline APK verified on device; tag `v0.5-n5-vertical-slice`. |

---

### Phase III: Tactile Polish & Full JLPT N4–N1 Scale (`M6` – `M8`)
*Goal: Refine tactile interactions based on M5 playtest feedback while scaling the verified Japanese curriculum from N5 up through N1.*

| Milestone | Mode | Active Branch / Worker | Owned Directories | Concrete Engineering Tasks | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M6A: JLPT N4 & N3 Intermediate Corpus** | **Parallel (Worker 1)** | `track/data`<br>*(Worker 1)* | `laboratory/packs/ja/`, `verifier/packs/ja/` | 1. Enforce `G1–G4` kanji ceiling for N4 ($\le 18$ tokens) and `G1–G6` for N3.<br>2. Add ~80 N4/N3 academic grammar patterns (transitive/intransitive pairs, conditionals, passive/causative, introductory keigo).<br>3. Curate 20 N4/N3 newspaper editions + N4/N3 placement benchmarks. | • **[COLAB]** Run Colab batch pipeline for N4–N3 dumps.<br>• **[AUDIT]** Audit N4/N3 `PASS`/`FLAG` CSVs & approve promotion to `daily_babel.db`. | Updated N5–N3 `daily_babel.db` passes `PRAGMA foreign_key_check`. |
| **M6B: Domain Edge Cases & Benchmark Scoring** | **Parallel (Worker 2)** | `track/kmp`<br>*(Worker 2)* | `shared/src/commonMain/kotlin/.../domain/` & `presentation/` | 1. Implement adaptive placement benchmark scoring (auto-unlocks N5/N4/N3 tiers on pass).<br>2. Refine morphophonemic distractor generation and multi-reading kanji disambiguation rules in `THE RIP`. | • **[AUDIT]** Review unit tests for placement benchmark tier jumps and multi-reading edge cases. | `:shared:testDebugUnitTest` green. |
| **M6C: Tactile UX Polish, Haptics & TTS Cadence** | **Parallel (Worker 3)** | `track/ui`<br>*(Worker 3)* | `clients/android-app/src/main/kotlin/.../ui/` & `SpeechEngine.android.kt` | 1. Tune `BabelMotion` spring physics, magnetic tile snap thresholds, and stroke-order hitboxes based on M5 playtest notes.<br>2. Add offline TTS speed toggle (`0.75x` learner cadence vs. `1.0x` natural) & tactile haptics.<br>3. Polish dark-mode ink contrast and empty/error states. | • **[UI DECISION]** Test updated animations, haptics, and TTS audio pacing on device and approve final UX feel. | UX refinement verified on device. |
| **M7: JLPT N2 & N1 Advanced Corpus + R8 Hardening** | **Parallel (Workers 1, 2, 3)** | `track/data` + `track/kmp` + `track/ui` | `verifier/packs/ja/`, `shared/`, `proguard-rules.pro` | **Worker 1:** Ingest full jōyō kanji + N2/N1 formal/journalistic grammar (`~に違いない`, `~を問わず`, etc.) & 30+ authentic news editions.<br>**Worker 2:** Optimize SQLDelight query indexes for large N5–N1 dictionary searches ($< 15\text{ ms}$).<br>**Worker 3:** Configure R8/ProGuard keep rules, verify zero `INTERNET` permission, & tune release APK size ($< 35\text{ MB}$). | • **[COLAB]** Run Colab batch ingestion for N2–N1.<br>• **[AUDIT]** Spot-check N2–N1 register tags (`formal`/`journalistic`) & audit release APK size. | All 3 branches ready for final v1.0 merge. |
| **M8: Japanese v1.0 Production Release** | **Sequential** | `main` *(Final Merge & Release)* | Full Repository | 1. Merge `track/data` $\rightarrow$ `track/kmp` $\rightarrow$ `track/ui` into `main`.<br>2. Run full regression suite (`testDebugUnitTest` + `assembleRelease` + guardrail checks).<br>3. Verify `licenses.json` attribution screen in `LibraryScreen`. | • **[UI DECISION / PLAYTEST]** Final end-to-end QA across N5–N1 tiers on physical Android device. | Signed release AAB/APK passes all checks; tag `v1.0-ja-release`. |

---

### Phase IV: Future Projects (Post-v1.0)
*Dormant during v1.0; unlocked cleanly afterward using the frozen `daily_babel.db` schema and shared KMP `StateHolders`:*
* **Future Project A (`track/data`):** Populate dormant `laboratory/packs/{zh,de,fr,it}/` packs (Chinese Hanzi + HSK, German/French/Italian CEFR A1–B2).
* **Future Project B (`track/ui`):** Enable `iosArm64()` and `js()` targets in `shared/` to attach SwiftUI (iOS) and Web frontends without rewriting a single `StateHolder`.

---

## 3. Strict Directory Ownership & Conflict-Prevention Matrix

To guarantee zero merge conflicts when running 3 agents simultaneously, enforce these hard boundaries in every agent prompt:

| Worker / Branch | Allowed to Modify (Exclusive Ownership) | Strictly Forbidden to Modify |
| :--- | :--- | :--- |
| **Hub (`main`)** | `BabelDatabase.sq`, `gradle/libs.versions.toml`, `settings.gradle.kts`, `AndroidAppModule.kt`, `specs/` | Active feature work (delegate to workers) |
| **Worker 1 (`track/data`)** | `laboratory/`, `verifier/`, `clients/android-app/src/main/assets/`, `clients/android-app/src/main/res/font/` | `shared/`, `clients/android-app/src/main/kotlin/` |
| **Worker 2 (`track/kmp`)** | `shared/src/commonMain/kotlin/`, `shared/src/commonTest/`, `shared/src/androidMain/` | `BabelDatabase.sq`, `laboratory/`, `verifier/`, `clients/` |
| **Worker 3 (`track/ui`)** | `clients/android-app/src/main/kotlin/com/dailybabel/android/ui/`, `clients/android-app/src/main/res/` *(excluding `font/`)* | `shared/`, `laboratory/`, `verifier/`, `assets/` |

---

## 4. Deep-Dive: Your 3 High-Leverage Human-in-the-Loop Gates (`[YOU]`)

1. **`[COLAB]` — Cloud Dataset & Font Generation (`M2`, `M6A`, `M7`):**
   * Run the `laboratory/packs/ja/` scripts inside Google Colab to download official bulk archives (EDRDG JMdict/KANJIDIC2, KanjiVG, Tatoeba) and subset Noto Serif/Sans JP fonts without slowing down your local Windows machine.
   * Export candidate CSVs (`audit_blocks.csv`, `audit_lexical.csv`) and subsetted `.ttf`/`.otf` files back into `babel-worker-data/`.
2. **`[AUDIT]` — Independent Verification & Verifier Sign-Off (`M1B`, `M2`, `M3A`, `M6A`, `M6B`, `M7`):**
   * Use cross-model audits (e.g., DeepSeek auditing Qwen's output) before freezing contracts or merging major milestones.
   * Review `verifier/packs/ja/` audit sheets (`PASS` / `FLAG`) to ensure 100% academic accuracy, zero fabricated sentences, and complete `data_sources_attribution` compliance.
3. **`[UI DECISION]` & `[PLAYTEST]` — Visual Direction & Tactile Feel (`M3B`, `M4A`, `M4B`, `M5`, `M6C`, `M8`):**
   * Approve `BabelTheme` tokens (newsprint background warmth, ink contrast, typography scale) before agents build all 5 screens.
   * Install the merged debug APK on your Android device/emulator at **M5** and **M8** to test stroke-order tolerances, tile snap feel, and TTS pacing firsthand.

---

## 5. Exact Windows PowerShell Playbook

### A. Initialize the 3 Persistent Worktrees (Right After Tagging `v0.1-contract-freeze`)
```powershell
cd "C:\Users\Wax\Desktop\4 PROJECTS\JapaneseLearningGame\The-Daily-Babel"
git checkout main

# Create the 3 long-lived worker directories alongside The-Daily-Babel
git worktree add ../babel-worker-data -b track/data
git worktree add ../babel-worker-kmp  -b track/kmp
git worktree add ../babel-worker-ui   -b track/ui

# Copy gitignored local.properties so Gradle works in KMP & UI worktrees
Copy-Item local.properties ../babel-worker-kmp/local.properties
Copy-Item local.properties ../babel-worker-ui/local.properties

# Confirm all 4 workspaces
git worktree list
```

### B. Merge & Synchronize at Sequential Gates (`M5` and `M8`)
```powershell
cd "C:\Users\Wax\Desktop\4 PROJECTS\JapaneseLearningGame\The-Daily-Babel"

# 1. Merge into main in strict dependency order
git checkout main
git merge track/data
git merge track/kmp
git merge track/ui

# 2. Verify full build & unit tests on main
.\gradlew.bat :shared:testDebugUnitTest :shared:assembleDebug :clients:android-app:assembleDebug

# 3. Fast-forward all 3 persistent worktrees to the new main baseline
git -C ../babel-worker-data merge main
git -C ../babel-worker-kmp  merge main
git -C ../babel-worker-ui   merge main
```

---

## 6. Dependency & Merge Flow Diagram

```text
[M0: Scaffold] ──▶ [M1A: Smoke Build] ──▶ [M1B: v0.1-contract-freeze on main]
                                                    │
         ┌──────────────────────────────────────────┼──────────────────────────────────────────┐
         ▼                                          ▼                                          ▼
[Worker 1: track/data]                     [Worker 2: track/kmp]                     [Worker 3: track/ui]
• M2: Full N5 Corpus & Fonts               • M3A: Repos & SM-2/Kumon/Stroke          • M3B: BabelTheme & Primitives
  (Colab + Audit Gate)                     • M4A: 5 StateHolders                     • M4B: 5 Tab Screens & 6 Minigames
         │                                          │                                          │
         └──────────────────────────────────────────┼──────────────────────────────────────────┘
                                                    ▼
                                    [M5: v0.5-n5-vertical-slice on main]
                                       (Koin DI + Device Playtest Gate)
                                                    │
         ┌──────────────────────────────────────────┼──────────────────────────────────────────┐
         ▼                                          ▼                                          ▼
[Worker 1: track/data]                     [Worker 2: track/kmp]                     [Worker 3: track/ui]
• M6A: JLPT N4–N3 Corpus                   • M6B: Placement & Edge Cases             • M6C: Tactile UX, Haptics & TTS
• M7:  JLPT N2–N1 Corpus                   • M7:  Query Index Tuning                 • M7:  R8/ProGuard Hardening
         │                                          │                                          │
         └──────────────────────────────────────────┼──────────────────────────────────────────┘
                                                    ▼
                                     [M8: v1.0-ja-release on main]
                                       (Signed Release APK / AAB)
```