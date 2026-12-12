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

- **Rename the remaining Japanese-specific columns.** `japanese_text`,
  `furigana_markup`, `title_ja` / `title_en`, and `headword_kanji` still carry
  `01` parity. Recommended rename to `text_native`, `reading_markup`,
  `title_native` / `title_gloss`, `headword_native` before the first pack is
  ingested (cheap now, expensive later).
- **Attribution schema amendment** (A1) and a SQLDelight migration strategy
  (`.sqm` files) before the first shipped schema change.
- **Spec 01 is canonical for schema; spec 05 for versions.** The master
  specification's §5.3 SQL is stale (missing `edition_progress` and indexes).
- **Doc drift:** spec 00 still says "read 00–03" and spec 08 says "00–07"; both
  predate spec 09.
