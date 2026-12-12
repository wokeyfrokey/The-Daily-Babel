# Specifications Index

The authored specifications live in [`../Project Specs/`](../Project%20Specs/).
They are the source of truth and are **not duplicated here** — this folder exists
so the canonical paths referenced by specs 00 and 08 resolve without a second,
drift-prone copy.

## Canonical path → actual file

| Canonical path (spec references) | Actual file |
| :--- | :--- |
| `specs/ProjectMonolith.md` | `Project Specs/project_monolith_master_specification.md` |
| `specs/00_AGENT_INIT.md` | `Project Specs/00_agent_initialization_repo_spec.md` |
| `specs/00` styling addendum | `Project Specs/00_agent_initialization_repo_spec_appendage_footnote.md` |
| `specs/01_DATABASE_AND_PIPELINE_SPEC.md` | `Project Specs/01_database_python_pipeline_spec.md` |
| `specs/02_SHARED_KMP_ENGINE_SPEC.md` | `Project Specs/02_shared_kmp_engine_spec.md` |
| `specs/03_ANDROID_UI_AND_LOOPS_SPEC.md` | `Project Specs/03_android_ui_gameplay_loops_spec.md` |
| `specs/04_DESIGN_AND_STYLING_SPEC.md` | `Project Specs/04_design_styling_spec.md` |
| `specs/05_DEPENDENCIES_AND_BUILD_SPEC.md` | `Project Specs/05_dependencies_build_spec.md` |
| `specs/06_ETHICS_LICENSING_AND_DATA_GOVERNANCE_SPEC.md` | `Project Specs/06_ethics_licensing_data_governance_spec.md` |
| `specs/07_MILESTONES_AND_EXECUTION_ROADMAP.md` | `Project Specs/07_milestones_execution_roadmap.md` |
| `specs/08_DEVELOPER_SETUP_AND_ONBOARDING.md` | `Project Specs/08_developer_setup_onboarding_guide.md` |
| `specs/09_MODULARITY_AND_EXTENSIBILITY_SPEC.md` | `Project Specs/09_modularity_extensibility_spec.md` |

## Naming translation (binding)

| Spec term | Codebase term |
| :--- | :--- |
| Project Monolith | The Daily Babel (`the-daily-babel`, `com.dailybabel`) |
| `MonolithTheme` / `MonolithColors` / `MonolithTypography` / `MonolithSpacing` / `MonolithShapes` / `MonolithMotion` | `BabelTheme` / `BabelColors` / `BabelTypography` / `BabelSpacing` / `BabelShapes` / `BabelMotion` |
| `MonolithCard` / `MonolithButton` / `MonolithWordTile` / `MonolithBadge` / `MonolithDivider` | `BabelCard` / `BabelButton` / `BabelWordTile` / `BabelBadge` / `BabelDivider` |
| `japanese_news.db` / `JapaneseNews.sq` | `daily_babel.db` / `BabelDatabase.sq` (`DatabaseConfig.DB_FILE_NAME`) |

## Approved Milestone 0 architecture amendments

1. **Language-agnostic packaging.** Database artifact is `daily_babel.db`; the
   SQLDelight schema is `BabelDatabase.sq` with a generated `BabelDatabase` class
   in `com.dailybabel.db`.
2. **`language_code` on content/progress tables.** `grammar_patterns`,
   `lexical_items`, `newspaper_editions`, and `player_srs_state` default to
   `'ja'`; SRS uniqueness is language-scoped.
3. **`kanji_characters` → `script_characters`.** Adds `script_type`
   (`kana`/`kanji`/`hanzi`), composite PK `(language_code, character_literal)`,
   nullable `classical_radical`, and `stroke_paths_json` (KanjiVG/HanziVG).
   `target_jlpt_tier` became `target_level` to hold JLPT, HSK, or CEFR tiers.
4. **Language-pack folders.** `laboratory/packs/<lang>/` and
   `verifier/packs/<lang>/`; `ja` is active.
5. **Five-tab navigation skeleton.** Home → Script → Newspaper (center) → THE RIP
   → Library, landing on Home. Full loop isolation is enforced.
6. **Kanji-grade gate ruling (A5).** `ja` pack: `G1–G2` for N5, `G1–G4` for N4.
7. **Deferred to M1/M2, not silently added:** `data_sources_attribution`,
   `source_id` FKs, `external_tatoeba_id` (A1); `consecutive_clean_reviews` (A4);
   widened `OnBlockCompleted` (A6); canonical minigame taxonomy (A7).

## Open items for Milestone 1 (before any data exists)

- ~~Rename the remaining Japanese-specific columns~~ **DONE (M1):**
  `japanese_text`→`target_text`, `furigana_markup`→`phonetic_markup` (now
  NULL-able), `title_ja`/`title_en`→`title_target`/`title_gloss`,
  `headword_kanji`→`headword_script`.
- ~~Attribution schema amendment (A1)~~ **DONE (M1):** `data_sources_attribution`
  + NOT NULL `source_id` FK on grammar/lexical/characters/blocks, plus
  `consecutive_clean_reviews`, `external_sentence_id`, and the canonical 6-way
  `minigame_type` CHECK. `verifier/packs/ja/scripts/schema_ddl.py` mirrors the
  `.sq` with a build-time drift gate.
- **M1 audit fixes (F1–F4), applied before the schema freeze:**
  - **F1** bundled DB now carries `PRAGMA user_version = 1`
    (`SCHEMA_VERSION` in `build_verified_db.py`, asserted in `validate()`;
    release gate 0). The M2 Android factory must copy the asset and verify it.
  - **F2** `schema_ddl.verify_sync_with_sq()` is now a full structural diff:
    both sides are materialised into in-memory SQLite and compared on
    `PRAGMA table_info` (name, type, not null, default, PK order),
    `PRAGMA foreign_key_list`, and the index set — not column names alone.
  - **F3** base kana inventory restricted to the canonical **92**
    (`U+3042–U+3093`, `U+30A2–U+30F3`); `・ ー ヽ ヾ` and archaic
    `ゐゑヰヱヷヸヹヺ` are no longer loaded as `script_characters`.
  - **F4** `player_mistake_logs.language_code TEXT NOT NULL DEFAULT 'ja'`
    (+ `idx_mistakes_language_item`) so telemetry is unambiguous across packs.
- **SQLDelight migration strategy (`.sqm`)** — M0's schema was never in a
  shipped release, so M1 edited the baseline `.sq` directly; the first post-M1
  schema change must introduce migrations instead.
- **Spec 01 is canonical for schema; spec 05 for versions.** The master
  specification's §5.3 SQL is stale (missing `edition_progress` and indexes).
- **Doc drift:** spec 00 still says "read 00–03" and spec 08 says "00–07"; both
  predate spec 09.
