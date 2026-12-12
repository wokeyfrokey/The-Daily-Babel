# The Daily Babel

> Extra! Extra! Learn Japanese — and, in time, German, Italian, French, and Chinese — through an interactive, fully offline newspaper.

**Status:** Milestone 0 — repository and toolchain skeleton. The app compiles and launches to a five-tab shell. No learning content is bundled yet; every sentence, reading, and gloss must pass the `verifier/` gate first (Milestone 1).

---

## What this is

The Daily Babel is an **offline-first language-learning application** built with **Kotlin Multiplatform**. Android (Kotlin + Jetpack Compose) ships first; all domain logic — spaced repetition, grammar attachment validation, script stroke math, database access — lives in `shared/` so Swift/iOS and Web clients can be added without rewriting the engine.

The learning loop is diegetic: a scrollable daily newspaper with interactive sentence blocks, flanked by a script lab and a character-detail lab. There are no hearts, no game-over walls, and no romaji crutches.

### The five-tab structure

| # | Tab | Package | Purpose |
| :-- | :--- | :--- | :--- |
| 1 | **Home** | `ui/home/` | Daily desk: due reviews, resume edition, language/proficiency, placement tests |
| 2 | **Script** | `ui/script/` | Script and phonetics lab (Kana now; adapts per language pack) |
| 3 | **Newspaper** | `ui/newspaper/` | Center tab: editions, Word Anatomy, six minigames, auto-save |
| 4 | **THE RIP** | `ui/therip/` | Character stroke drawer and contextual edge-case disambiguation |
| 5 | **Library** | `ui/library/` | Reference, archive, audio settings, and open-source attributions |

Tab packages are strictly isolated: they never import one another, and they communicate only through `shared/` repositories and top-level navigation.

---

## Architecture

```text
laboratory/  ──▶  verifier/  ──▶  shared/  ──▶  clients/android-app/
 (Python)          (tutor +        (KMP          (Compose UI,
  parses open      legal gate)     domain +       observes
  dumps            emits the       SQLDelight)    StateFlow)
                   release DB
```

| Directory | Responsibility |
| :--- | :--- |
| `laboratory/` | Offline Python/Colab ingestion and curation gates; organized as language packs (`packs/ja/`, later `de/`, `it/`, `fr/`, `zh/`). Raw dumps are gitignored. |
| `verifier/` | Native-tutor audit, attribution/licence checks, and the only path that may emit a release bundle (`packs/<lang>/release_db/daily_babel.db` + `licenses.json`). |
| `shared/` | Pure Kotlin Multiplatform: SQLDelight schema, SM-2 scheduler, morphophonemic validator, KanjiVG stroke math, and expect/actual platform bridges. Zero Android imports. |
| `clients/android-app/` | Jetpack Compose Material 3 UI, `BabelTheme` design tokens, navigation shell. |

The only reverse flow is device-local learner state written into the bundled database (`player_srs_state`, `edition_progress`, `player_mistake_logs`). Nothing is uploaded; the app has no `INTERNET` permission.

### Language packs

The database (`daily_babel.db`) and schema (`BabelDatabase.sq`) are language-agnostic. Content tables carry a `language_code` (`'ja'`, `'de'`, `'it'`, `'fr'`, `'zh'`), and script rows are generalized through `script_characters` (`script_type` = `kana`, `kanji`, or `hanzi`). One engine, many packs.

---

## Build

### Prerequisites

- **JDK 17** (Temurin 17 or Android Studio's bundled JBR)
- **Android SDK 35** with build-tools 35.0.1+
- **Gradle 8.9** — supplied by the checked-in wrapper; nothing to install
- For the data pipeline only: **Python 3.10+**

Point Gradle at your SDK once (Android Studio normally does this):

```properties
# local.properties (gitignored)
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

### Commands

```bash
# Compile the shared KMP module and the Android app
./gradlew :shared:assembleDebug :clients:android-app:assembleDebug

# Install on a device/emulator
./gradlew :clients:android-app:installDebug

# Shrunk release build (target APK budget: 35–55 MB)
./gradlew :clients:android-app:assembleRelease
```

Windows PowerShell: use `.\gradlew.bat ...` instead of `./gradlew ...`.

### Guardrail checks

```bash
# commonMain must stay platform-free
grep -rn "import android\.\|import androidx\.\|import java\." shared/src/commonMain/

# Loop isolation: the five feature packages must not import each other
grep -rn "ui\.\(home\|script\|newspaper\|therip\|library\)" \
  clients/android-app/src/main/kotlin/com/dailybabel/android/ui/{home,script,newspaper,therip,library}
```

---

## Repository layout

```text
the-daily-babel/
├── gradle/libs.versions.toml        # single version catalog
├── shared/                          # KMP engine + SQLDelight schema
├── clients/
│   ├── android-app/                 # active client
│   ├── ios-app/                     # future placeholder
│   └── web-app/                     # future placeholder
├── laboratory/packs/ja/             # offline Python pipeline (skeleton)
├── verifier/packs/ja/               # tutor audit + release gate (skeleton)
├── specs/                           # index of canonical specs (see specs/README.md)
└── Project Specs/                   # authored specification documents
```

---

## Data ethics

- **No invented language data.** Sentences, readings, stroke orders, and glosses come from open corpora and are tutor-audited before release.
- **Raw dumps stay out of Git.** `laboratory/**/raw_data/` is ignored; only verifier-approved bundles may be redistributed.
- **Attribution is part of the schema.** Licence metadata travels with the data; a commercial build strips non-commercial fields (SKIP codes).
- **On-device privacy.** Telemetry is local SQLite only. Any research export is opt-in and anonymized.
- **No runtime networking.** The app performs no scraping or cloud calls.

---

## Open-source attribution

The app and its bundled data depend on the following projects. Full licence texts and source links are generated into `clients/android-app/src/main/assets/licenses.json` by `verifier/` at Milestone 1.

| Dataset / asset | Maintainer | Licence | Used for |
| :--- | :--- | :--- | :--- |
| **JMdict** | Electronic Dictionary Research and Development Group (EDRDG) | CC BY-SA 4.0 | Headwords, readings, POS tags, glosses, lexical stratum |
| **KANJIDIC2** | EDRDG | CC BY-SA 4.0 | Kanji grades, first stroke count, radicals, readings |
| **SKIP codes** (inside KANJIDIC2) | Jack Halpern / KDJ Society | CC BY-NC-SA 4.0 | Spatial kanji indexing — stripped from commercial builds |
| **KanjiVG** | Ulrich Apel | CC BY-SA 3.0 | Ordered SVG stroke paths |
| **Tatoeba** | Tatoeba Project | CC BY 2.0 FR | Audited example sentences |
| **Noto Sans JP / Noto Serif JP** | Google Fonts | SIL OFL 1.1 | Subsetted UI and editorial typography |

> TODO(M1): replace these rows with links to the upstream licence statements and ship the generated `licenses.json` in-app.

---

## Licence

Application source code is licensed under **GPL-3.0** (see `LICENSE`). Bundled datasets, fonts, and derived stroke data remain under their own upstream licences listed above.

## Naming note

`ProjectMonolith.md` (stored here as `Project Specs/project_monolith_master_specification.md`) is the title of the consolidated specification document only. The product, repository, and application are **The Daily Babel**; code uses `com.dailybabel`, `BabelTheme`, and `BabelMotion`.
