# Specification 11: Granular 12-Milestone Parallel Execution Roadmap

## 1. Execution Architecture: Hub, Spokes & Human Gates

* **The Hub (`main` in `The-Daily-Babel/`):** Always holds compilable, verified code. Shared contracts (`BabelDatabase.sq`, `StateHolder` interfaces) are frozen here *before* worktrees fork, and completed branches merge back in strict dependency order.
* **The Spokes (Sibling Git Worktrees):** Isolated working directories on disk checked out to dedicated `feat/*` branches. Each agent modifies *only* its assigned folder boundary.
* **Your 3 High-Leverage Control Points (`[YOU]`):**
  1. **Colab & Data Generation (`[COLAB]`):** Executing heavy XML/SVG/font pipelines in Google Colab and exporting verified `daily_babel.db` + `licenses.json` bundles.
  2. **Audit & Verifier Sign-Off (`[AUDIT]`):** Reviewing cross-agent audit reports (e.g., DeepSeek auditing Qwen) and `PASS`/`FLAG` curation sheets before freezing or merging.
  3. **UI/UX & Playtest Decisions (`[UI DECISION]`):** Approving visual tokens (`BabelTheme`), wireframes, tactile feel, and device playtest feedback.

---

## 2. Phase I: Foundation, Schema Freeze & Data Factory (`M0` – `M2`)
*Goal: Lock down the multi-language SQLite contract and build the verified N5 dataset before parallel coding begins.*

| Milestone | Mode & Location | Branch & Worktree | Owned Directories | Concrete Engineering Steps | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M0: Repo Scaffold & 5-Tab Shell** *(Complete)* | **Sequential** | `main`<br>*(Primary repo)* | Root Gradle, `shared/`, `clients/android-app/`, `laboratory/`, `verifier/` | 1. Bootstrap Gradle 8.9 wrapper & KMP + Compose skeleton.<br>2. Build 5-tab nav shell (`Home`, `Script`, `Newspaper`, `THE RIP`, `Library`) landing on `Home`.<br>3. Verify 0 Android imports in `commonMain` & R8 release build. | • Run `.\gradlew.bat assembleDebug` locally.<br>• Approve 5-tab IA & `daily_babel.db` naming. | `BUILD SUCCESSFUL` + clean baseline commit on `main`. |
| **M1A: Schema & Pipeline Smoke Build** *(Complete)* | **Sequential** | `main`<br>*(Primary repo)* | `BabelDatabase.sq`, `laboratory/packs/ja/`, `verifier/packs/ja/` | 1. Generalize columns (`target_text`, `phonetic_markup`, `language_code`) & add `data_sources_attribution` FKs.<br>2. Build JMdict, KANJIDIC2, KanjiVG, Tatoeba parsers + curation gates.<br>3. Build `export_audit_csv.py` & `build_verified_db.py`. | • **[AUDIT]** Commission DeepSeek independent audit of Qwen's M1A output. | Audit report generated (flagged F1–F4 blockers). |
| **M1B: Contract Hardening & Freeze** *(Current Step)* | **Sequential** | `main`<br>*(Primary repo)* | `BabelDatabase.sq`, `schema_ddl.py`, `build_verified_db.py`, `parse_kanjivg.py` | 1. Set `PRAGMA user_version = 1` in `build_verified_db.py` (F1).<br>2. Upgrade `verify_sync_with_sq` to full `PRAGMA table_info` + FK diff (F2).<br>3. Restrict base kana to canonical 92 glyphs (F3).<br>4. Add `language_code` to `player_mistake_logs` (F4). | • **[AUDIT]** Verify Qwen's patch outputs (`user_version = 1`, `92` kana, 0 drift diffs).<br>• Commit frozen schema contract to `main`. | `READY TO FREEZE` confirmed; `main` committed & tagged `v0.1-contract-freeze`. |
| **M2: N5 Corpus & Font Subsetting** | **Parallel (2 Worktrees)** | **W-Data:** `feat/m2-n5-corpus`<br>*(../babel-n5-corpus)*<br><br>**W-Fonts:** `feat/m2-font-assets`<br>*(../babel-font-assets)* | **W-Data:** `laboratory/packs/ja/`, `verifier/packs/ja/`<br><br>**W-Fonts:** `clients/android-app/src/main/res/font/` | **W-Data:** Run full EDRDG/KanjiVG/Tatoeba ingestion, link `target_grammar_id` across all 20 N5 rules, and curate 5 full N5 newspaper editions + 1 benchmark edition (all 6 minigames).<br>**W-Fonts:** Subset Noto Serif JP & Noto Sans JP via `fonttools` to N5–N1 glyph set (`< 4 MB`). | • **[COLAB]** Run Colab notebook to download & parse full dumps + subset Noto fonts.<br>• **[AUDIT]** Inspect `audit_blocks.csv` (`PASS`/`FLAG`) & approve N5 editions + `licenses.json`. | Merge `feat/m2-n5-corpus` & `feat/m2-font-assets` into `main`; copy verified `daily_babel.db` into `assets/`. |

---

## 3. Phase II: Parallel Core Engine & UI Assembly (`M3` – `M5`)
*Goal: Build the KMP pedagogical engines, `StateHolder` controllers, and Jetpack Compose views simultaneously across isolated worktrees.*

| Milestone | Mode & Location | Branch & Worktree | Owned Directories | Concrete Engineering Steps | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M3A: KMP Data & Pedagogical Engines** | **Parallel (Track B1)** | `feat/m3-domain-engines`<br>*(../babel-domain-engines)* | `shared/src/commonMain/kotlin/.../{config,platform,data,domain}/` | 1. Implement Android `DatabaseDriverFactory` (copy asset DB on first boot + verify `user_version == 1`) & `SpeechEngine`.<br>2. Implement SQLDelight repositories.<br>3. Build `DualTrackSm2Engine` (separate Word vs. Grammar tracks), `KumonScaffoldingPolicy` (3-clean-review escalation & hint penalty), `MorphophonemicValidator`, & `NormalizedStrokeEngine`. | • **[AUDIT]** Review unit test report covering SM-2 intervals, Kumon hint deductions, and stroke-order tolerances. | `./gradlew.bat :shared:testDebugUnitTest` passes 100%. |
| **M3B: KMP Presentation Controllers** | **Parallel (Track B2)** | `feat/m3-state-holders`<br>*(../babel-state-holders)* | `shared/src/commonMain/kotlin/.../presentation/{base,home,script,newspaper,therip,library}/` | 1. Build `BaseStateHolder` (`StateFlow` + one-shot `UiEffect` channel).<br>2. Implement all 5 ViewModels (`HomeStateHolder`, `ScriptStateHolder`, `NewspaperStateHolder`, `TheRipStateHolder`, `LibraryStateHolder`) with edition auto-save (`0%–100%`). | • **[UI DECISION]** Approve the exact `UiState` fields and `UiEvent` interactions for each of the 5 tabs before Compose views bind to them. | `:shared:assembleDebug` compiles cleanly with 0 platform imports. |
| **M3C: Design Tokens & Reusable Primitives** | **Parallel (Track C1)** | `feat/m3-ui-primitives`<br>*(../babel-ui-primitives)* | `clients/android-app/src/main/kotlin/.../ui/{theme,components}/` | 1. Implement `BabelColors` (warm newsprint daylight + dark ink), `BabelTypography`, `BabelSpacing`, `BabelShapes`, `BabelMotion`.<br>2. Build `BabelCard`, `BabelWordTile` (magnetic drag-and-drop), `FuriganaRubyText`, & `CircleDragStrokeCanvas`. | • **[UI DECISION]** Review visual previews of the newsprint palette, typography hierarchy, and tile/canvas components; approve or tweak feel. | Zero hardcoded `Color`/`dp`/`sp` literals; `:clients:android-app:assembleDebug` green. |
| **M4: 5-Tab Feature Screens** | **Parallel (Track C2)** *(Branches off `feat/m3-ui-primitives`)* | `feat/m4-feature-screens`<br>*(../babel-feature-screens)* | `clients/android-app/src/main/kotlin/.../ui/{home,script,newspaper,therip,library}/` | 1. Build `HomeScreen` (Daily Desk, due SM-2 queue, benchmark placement).<br>2. Build `ScriptScreen` (92 Kana Super Identifier + stroke drills).<br>3. Build `NewspaperScreen` + all 6 minigame block renderers.<br>4. Build `TheRipScreen` (Kanji drawer + contextual hiraganization).<br>5. Build `LibraryScreen` (Offline dictionary, archive, attributions, settings). | • **[UI DECISION]** Review screen wireframes/layouts for the 6 newspaper minigames and THE RIP dissection flow. | All 5 screens compile cleanly against `UiState` interfaces with 0 cross-loop imports. |
| **M5: N5 Vertical Slice Integration** | **Sequential** | `main`<br>*(Primary repo)* | `clients/android-app/.../{di,BabelApplication.kt,MainActivity.kt}` | 1. Merge `feat/m3-domain-engines` $\rightarrow$ `main`.<br>2. Merge `feat/m3-state-holders` $\rightarrow$ `main`.<br>3. Merge `feat/m3-ui-primitives` $\rightarrow$ `main`.<br>4. Merge `feat/m4-feature-screens` $\rightarrow$ `main`.<br>5. Wire Koin DI (`AndroidAppModule`) connecting real SQLite repositories & `StateHolders` to UI. | • **[UI DECISION / PLAYTEST]** Install debug APK on physical Android phone/emulator (`installDebug`) and playtest the complete N5 loop end-to-end.<br>• Log UX bugs & tuning adjustments. | Playable N5 offline APK verified on device; tag `v0.5-n5-vertical-slice`. |

---

## 4. Phase III: UX Refinement & JLPT N4–N1 Corpus Scale (`M6` – `M8`)
*Goal: Polish tactile interactions based on playtest feedback while scaling the Japanese curriculum from N5 up to N1.*

| Milestone | Mode & Location | Branch & Worktree | Owned Directories | Concrete Engineering Steps | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M6A: Tactile UX Polish & Audio Cadence** | **Parallel (Track UX)** | `feat/m6-ux-polish`<br>*(../babel-ux-polish)* | `clients/android-app/src/main/kotlin/.../ui/` & `androidMain/.../SpeechEngine.android.kt` | 1. Tune `BabelMotion` spring physics, magnetic tile snap thresholds, and stroke-order hitboxes.<br>2. Add offline TTS speed toggle (`0.75x` slow learner cadence vs `1.0x`) & haptic feedback.<br>3. Add graceful empty/error states & accessibility content descriptions. | • **[UI DECISION]** Test updated animations, haptics, and TTS pacing on device and approve final UX feel. | UX refinement branch verified on device. |
| **M6B: N4–N3 Intermediate Corpus Scale** | **Parallel (Track Data-1)** | `feat/m6-jlpt-n4-n3`<br>*(../babel-jlpt-n4-n3)* | `laboratory/packs/ja/`, `verifier/packs/ja/` | 1. Enforce `G1–G4` kanji ceiling for N4 and `G1–G6` for N3.<br>2. Add ~80 N4/N3 grammar rules (transitive/intransitive pairs, conditionals, passive/causative, keigo intro).<br>3. Curate 20 N4/N3 newspaper editions + placement benchmark tests. | • **[COLAB]** Run Colab batch pipeline for N4–N3 dumps.<br>• **[AUDIT]** Audit N4/N3 `PASS`/`FLAG` CSVs & approve promotion to `daily_babel.db`. | Updated `daily_babel.db` passes `PRAGMA foreign_key_check` & size budget. |
| **M7: N2–N1 Advanced Corpus & R8 Hardening** | **Parallel (2 Worktrees)** | **W-Adv:** `feat/m7-jlpt-n2-n1`<br>*(../babel-jlpt-n2-n1)*<br><br>**W-Rel:** `feat/m7-release-hardening`<br>*(../babel-release-hardening)* | **W-Adv:** `laboratory/packs/ja/`, `verifier/packs/ja/`<br><br>**W-Rel:** `clients/android-app/proguard-rules.pro`, `build.gradle.kts` | **W-Adv:** Ingest full jōyō kanji + N2/N1 formal/journalistic grammar patterns (`~に違いない`, `~を問わず`, etc.) and 30+ authentic news-style editions.<br>**W-Rel:** Configure R8/ProGuard keep rules for SQLDelight + `kotlinx.serialization`, verify offline-only `AndroidManifest.xml`, and measure APK footprint. | • **[COLAB]** Run Colab batch ingestion for N2–N1.<br>• **[AUDIT]** Spot-check N2–N1 register tags (`formal`/`journalistic`) & audit release APK size (`< 35 MB`). | Merge `M6A`, `M6B`, `W-Adv`, `W-Rel` into `main`; `assembleRelease` passes cleanly; tag `v1.0-ja-release`. |

---

## 5. Phase IV: Multi-Language Packs & Cross-Platform Expansion (`M8` – `M10`)
*Goal: Leverage the language-agnostic `daily_babel.db` schema and shared KMP `StateHolders` to expand beyond Japanese and Android.*

| Milestone | Mode & Location | Branch & Worktree | Owned Directories | Concrete Engineering Steps | Your Direct Involvement (`[YOU]`) | Exit & Merge Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **M8: Chinese (`zh`) Pack (Hanzi + HSK)** | **Parallel (Track Lang-ZH)** | `feat/m8-pack-chinese`<br>*(../babel-pack-chinese)* | `laboratory/packs/zh/`, `verifier/packs/zh/` | 1. Build parsers for CC-CEDICT + MakeMeAHanzi stroke paths + Tatoeba (`cmn`) using `language_code = 'zh'` & `script_type = 'hanzi'`.<br>2. Map HSK 1–6 grammar & pinyin tone markup into `phonetic_markup`. | • **[COLAB]** Run Chinese dataset pipeline in Colab.<br>• **[AUDIT]** Verify tone-mark rendering & attribution compliance. | Merge `feat/m8-pack-chinese` into `main`; language switcher loads `zh` cleanly. |
| **M9: European Language Packs (`de`, `fr`, `it`)** | **Parallel (3 Worktrees)** | `feat/m9-pack-german`<br>`feat/m9-pack-french`<br>`feat/m9-pack-italian` | `laboratory/packs/{de,fr,it}/`, `verifier/packs/{de,fr,it}/` | 1. Parse Wiktionary/Kaikki dumps + Tatoeba sentences for German, French, and Italian (`CEFR A1–B2`).<br>2. Adapt `THE RIP` tab to irregular verb/case/gender inflection clippings (`script_type = 'inflection'`). | • **[COLAB]** Run Kaikki/Tatoeba pipelines for `de`, `fr`, `it` in Colab.<br>• **[AUDIT]** Approve CEFR A1–B2 grammar & edition sheets. | Merge `de`, `fr`, `it` packs into `main`; verify cross-language SRS isolation. |
| **M10: iOS (SwiftUI) & Web (Compose/React) Clients** | **Parallel (2 Worktrees)** | **W-iOS:** `feat/m10-ios-client`<br>*(../babel-ios-client)*<br><br>**W-Web:** `feat/m10-web-client`<br>*(../babel-web-client)* | **W-iOS:** `shared/src/iosMain/`, `clients/ios-app/`<br><br>**W-Web:** `shared/src/jsMain/`, `clients/web-app/` | **W-iOS:** Uncomment `iosArm64()`/`iosSimulatorArm64()`, implement `NativeSqliteDriver` & `AVSpeechSynthesizer`, and bind SwiftUI views to existing `StateHolders`.<br>**W-Web:** Uncomment `js()`, implement SQL.js worker driver & Web Speech API, and bind web views. | • **[UI DECISION]** Approve adaptive iOS and desktop-web newspaper layouts.<br>• **[PLAYTEST]** Verify shared KMP engines behave identically across platforms. | Merge `W-iOS` & `W-Web` into `main`; tag `v2.0-multiplatform`. |

---

## 6. Dependency & Merge Flow Diagram

```text
[M0: Scaffold] ──▶ [M1A: Smoke Build] ──▶ [M1B: Contract Freeze on main]
                                                    │
                    ┌───────────────────────────────┴───────────────────────────────┐
                    ▼                                                               ▼
         [M2: N5 Corpus & Fonts]                                         [M3A / M3B / M3C Parallel]
         (Colab + Audit Gate)                                       (Engines + StateHolders + Primitives)
                    │                                                               │
                    │                                                               ▼
                    │                                                    [M4: 5-Tab Feature Screens]
                    │                                                      (UI Wireframe Gate)
                    └───────────────────────────────┬───────────────────────────────┘
                                                    ▼
                                      [M5: N5 Vertical Slice on main]
                                         (Device Playtest Gate)
                                                    │
                    ┌───────────────────────────────┴───────────────────────────────┐
                    ▼                                                               ▼
         [M6A: Tactile UX Polish]                                        [M6B ──▶ M7: N4–N1 Scale & R8]
                    │                                                               │
                    └───────────────────────────────┬───────────────────────────────┘
                                                    ▼
                                      [v1.0 Japanese Production Release]
                                                    │
                    ┌───────────────────────────────┴───────────────────────────────┐
                    ▼                                                               ▼
         [M8–M9: zh, de, fr, it Packs]                                   [M10: iOS & Web Clients]