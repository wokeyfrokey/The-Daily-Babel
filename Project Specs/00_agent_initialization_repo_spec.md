# 00 — Agent Initialization & Monorepo Specification (Project Monolith)

> **Instructions for AI Coding Agent (DeepSeek):**
> Read all four specification files in `specs/` (`00` through `03`) before generating code. Treat this suite as the strict source of truth. Do **not** invent Japanese example sentences, grammar rules, or dictionary definitions—all linguistic data must come from `laboratory/` parsers and `verifier/` approved JSON/CSV files.

---

## 1. Project Identity & Core Constraints

* **Product:** Offline-first Japanese language learning app (**JLPT N5–N1**) themed as an **Interactive Newspaper** with two companion labs (**Kana Super Identifier** and **THE RIP**).
* **Primary Target:** Native Android (**Kotlin + Jetpack Compose**).
* **Portability Mandate:** Use **Kotlin Multiplatform (KMP)** so all domain logic, database queries, and stroke math live in `shared/src/commonMain/` for future **Swift (iOS)** and **Web** ports.

### Non-Negotiable Guardrails
1. **Zero `android.*` or `java.*` imports in `shared/src/commonMain/`.**
2. **Offline-First:** The app must run 100% offline using a pre-bundled SQLite database (`japanese_news.db`). Zero live web scraping or cloud API calls at runtime.
3. **No Romaji Crutches:** Never render romaji glosses in vocabulary, kanji, or newspaper screens.
4. **No Static Picture-Kanji Pairs:** Never attach static illustrations to kanji-recognition prompts (use KanjiVG vector stroke paths + audio + hiragana/L2 glosses).
5. **No Punitive "Hearts" or Game-Over Walls:** Mistakes allow immediate diagnostic retries, but trigger **mastery-based SM-2 penalties** (capping quality score `q <= 3`).

---

## 2. Target Monorepo Directory Tree

Initialize the repository with this exact structure:

```text
japanese-newspaper-app/
├── README.md
├── .gitignore
├── settings.gradle.kts                # Includes :shared and :clients:android-app
├── build.gradle.kts                   # Root KMP, SQLDelight, Serialization, Compose plugins
├── gradle/libs.versions.toml          # Version catalog
│
├── specs/                             # AI-readable project specifications
│   ├── 00_AGENT_INIT.md
│   ├── 01_DATABASE_AND_PIPELINE_SPEC.md
│   ├── 02_SHARED_KMP_ENGINE_SPEC.md
│   └── 03_ANDROID_UI_AND_LOOPS_SPEC.md
│
├── shared/                            # Pure Kotlin Multiplatform Core
│   ├── build.gradle.kts               # androidTarget() active; iosArm64()/js() commented for later
│   └── src/
│       ├── commonMain/
│       │   ├── sqldelight/com/monolith/db/JapaneseNews.sq
│       │   └── kotlin/com/monolith/shared/
│       │       ├── domain/srs/        # DualTrackSm2Engine.kt, MasteryStageManager.kt
│       │       ├── domain/grammar/    # MorphophonemicValidator.kt
│       │       ├── domain/stroke/     # SvgPathSampler.kt, CircleDragValidator.kt
│       │       ├── domain/models/     # @Serializable models
│       │       └── platform/          # expect SpeechEngine, expect DatabaseDriverFactory
│       ├── androidMain/kotlin/com/monolith/shared/platform/
│       ├── iosMain/                   # Placeholder
│       └── jsMain/                    # Placeholder
│
├── clients/
│   ├── android-app/                   # ACTIVE TARGET: Kotlin + Jetpack Compose (Material 3)
│   │   ├── build.gradle.kts
│   │   └── src/main/
│   │       ├── assets/
│   │       │   ├── japanese_news.db   # Copied from verifier/release_db/
│   │       │   └── fonts/             # Subsetted Noto Sans JP & Noto Serif JP
│   │       └── kotlin/com/monolith/android/
│   │           ├── di/                # Koin modules
│   │           ├── ui/theme/          # Newspaper palette & typography
│   │           ├── ui/components/     # FuriganaRubyText, WordAnatomySheet, CircleDragCanvas
│   │           ├── ui/kana/           # Loop 1: Kana Super Identifier
│   │           ├── ui/therip/         # Loop 2: THE RIP (Drawer & Contextual Identifier)
│   │           └── ui/newspaper/      # Loop 3: Daily Newspaper, 6 Minigames, Archive, Skip Tests
│   ├── ios-app/                       # Empty placeholder + README.md
│   └── web-app/                       # Empty placeholder + README.md
│
├── laboratory/                        # Offline Python / Google Colab Curation Pipeline
│   ├── requirements.txt
│   ├── notebooks/                     # 01_ingest, 02_filter_and_tag, 03_bundle_release_db
│   ├── src/
│   │   ├── parsers/                   # jmdict_parser.py, kanjidic_parser.py, kanjivg_parser.py
│   │   ├── validators/                # morphology_gate.py, register_quarantine.py
│   │   └── templates/                 # n5_bulletin_builder.py
│   └── raw_data/                      # Gitignored XML/SVG dumps
│
└── verifier/                          # Linguistic Ground Truth & Native Audit Gatekeeper
    ├── grammar_rules/                 # n5_grammar.json, n4_grammar.json, n3_n1_grammar.json
    ├── audit_sheets/                  # pending_review/ & approved/
    ├── scripts/                       # export_to_sheets.py, verify_integrity.py
    └── release_db/                    # Final verified japanese_news.db
```

---

## 3. Approved KMP Tech Stack

| Layer | Library / Tool | Notes |
| :--- | :--- | :--- |
| **Database** | **SQLDelight** | `.sq` schema in `shared/commonMain`; `AndroidSqliteDriver` in `androidMain`. |
| **Serialization** | **`kotlinx.serialization`** | Parses `interactive_payload_json` and KanjiVG stroke arrays. |
| **Async & Time** | **`kotlinx.coroutines` + `kotlinx.datetime`** | Powers `StateFlow` and SM-2 `next_due_at` epoch timestamps. |
| **DI** | **Koin** | Pure Kotlin DI (do not use Hilt/Dagger). |
| **Preferences** | **`multiplatform-settings`** | Stores auto-save state, furigana toggles, TTS opt-out. |
| **UI (Android)** | **Jetpack Compose (Material 3)** | `LazyColumn`, `ModalBottomSheet`, `Canvas`, `detectDragGestures`. |
| **Audio** | **`expect/actual SpeechEngine`** | Android `TextToSpeech` (`Locale.JAPANESE`), 0 MB APK bloat. |

---

## 4. Agent Initialization Sequence

When asked to initialize the repository, execute in this exact order:
1. **Scaffold Directories & Configs:** Create the folder tree, `.gitignore`, `gradle/libs.versions.toml`, `settings.gradle.kts`, and root/module `build.gradle.kts` files.
2. **Database & Models (`01`):** Write `JapaneseNews.sq` in `shared/` and the Python `laboratory/` + `verifier/` skeleton scripts.
3. **Shared Engine (`02`):** Implement `DualTrackSm2Engine`, `MorphophonemicValidator`, `CircleDragValidator`, and `expect/actual` platform bridges with unit tests.
4. **Android UI (`03`):** Scaffold the 3-tab navigation (`Kana`, `THE RIP`, `Newspaper`) and core Jetpack Compose screens.