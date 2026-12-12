# 01 — Database Schema, Python Laboratory & Verifier Specification

> **Scope:** Defines the SQLDelight/SQLite schema (`japanese_news.db`), the offline Python curation pipeline (`laboratory/`), and the human-audit gatekeeper (`verifier/`).

---

## 1. SQLDelight / SQLite Schema (`shared/src/commonMain/sqldelight/com/monolith/db/JapaneseNews.sq`)

All runtime queries read from this schema. Every table must maintain strict foreign keys and indexes.

```sql
-- 1. Academic Grammar Backbone (Citation-Backed Ground Truth)
CREATE TABLE grammar_patterns (
    grammar_id TEXT PRIMARY KEY NOT NULL,      -- e.g., 'N5-GRAM-001'
    jlpt_level TEXT NOT NULL,                  -- 'N5' | 'N4' | 'N3' | 'N2' | 'N1'
    pattern_name TEXT NOT NULL,                -- e.g., '〜てみる'
    structural_category TEXT NOT NULL,         -- 'verb_auxiliary' | 'particle_polarity' | 'adjectival_noun' | 'conditional' | 'honorific'
    meaning_gloss TEXT NOT NULL,
    nuance_notes TEXT NOT NULL,
    register_restriction TEXT NOT NULL,        -- 'standard' | 'spoken_casual' | 'formal_written'
    source_citation TEXT NOT NULL              -- e.g., 'Essential Japanese Grammar, p. 142'
);

CREATE TABLE grammar_attachment_rules (
    rule_id INTEGER PRIMARY KEY AUTOINCREMENT,
    grammar_id TEXT NOT NULL REFERENCES grammar_patterns(grammar_id),
    preceding_pos TEXT NOT NULL,               -- 'ru_verb' | 'u_verb' | 'irregular' | 'i_adj' | 'na_adj' | 'no_adj' | 'noun'
    required_inflection TEXT NOT NULL,         -- 'masu_stem' | 'te_form' | 'ku_form' | 'plain_dict' | 'nai_form' | 'ta_form' | 'bare_stem'
    forbidden_forms TEXT,                      -- JSON array, e.g., '["dict_plus_da", "dict_plus_daro"]'
    polarity_constraint TEXT NOT NULL DEFAULT 'any' -- 'any' | 'negative_only'
);

-- 2. Lexical Items, Word Anatomy & Kanji Metadata
CREATE TABLE lexical_items (
    lex_id INTEGER PRIMARY KEY AUTOINCREMENT,
    jmdict_ent_seq INTEGER UNIQUE,
    headword_kanji TEXT,
    primary_reading TEXT NOT NULL,
    pos_tag TEXT NOT NULL,
    lexical_stratum TEXT NOT NULL,             -- 'wago' | 'kango' | 'gairaigo'
    jlpt_tag TEXT NOT NULL,                    -- 'N5'..'N1' | 'ungraded'
    gloss_en TEXT NOT NULL,
    gloss_ja TEXT,                             -- Used at N3-N1
    fun_fact_note TEXT,                        -- Etymology, pitch-accent, or edge-case note
    register_tag TEXT NOT NULL DEFAULT 'standard'
);

CREATE TABLE kanji_characters (
    kanji_literal TEXT PRIMARY KEY NOT NULL,
    grade INTEGER,                             -- 1-6 (kyōiku), 8 (jōyō); 9-10 excluded for N5-N2
    accepted_stroke_count INTEGER NOT NULL,    -- Strictly FIRST <stroke_count> from KANJIDIC2
    classical_radical INTEGER NOT NULL,
    skip_code TEXT,
    target_jlpt_tier TEXT NOT NULL,            -- 'N5'..'N1' | 'kana'
    kanjivg_svg_paths TEXT NOT NULL            -- JSON array of ordered SVG path strings
);

-- 3. Interactive Newspaper Editions & Story Blocks
CREATE TABLE newspaper_editions (
    edition_id INTEGER PRIMARY KEY AUTOINCREMENT,
    jlpt_level TEXT NOT NULL,                  -- 'N5'..'N1'
    edition_number INTEGER NOT NULL,
    section_type TEXT NOT NULL,                -- 'bulletin' | 'weather' | 'sports' | 'interview' | 'editorial'
    title_ja TEXT NOT NULL,
    title_en TEXT NOT NULL,
    is_benchmark_test INTEGER NOT NULL DEFAULT 0 -- 0 = false, 1 = true
);

CREATE TABLE newspaper_blocks (
    block_id INTEGER PRIMARY KEY AUTOINCREMENT,
    edition_id INTEGER NOT NULL REFERENCES newspaper_editions(edition_id),
    block_order INTEGER NOT NULL,
    minigame_type TEXT NOT NULL,               -- 'headline_press' | 'kanji_magnifier' | 'red_pen' | 'quote_vs_column' | 'anaphora' | 'the_rip'
    japanese_text TEXT NOT NULL,
    furigana_markup TEXT NOT NULL,             -- Ruby format: e.g., '[食|た]べます'
    english_translation TEXT NOT NULL,
    target_grammar_id TEXT REFERENCES grammar_patterns(grammar_id),
    interactive_payload_json TEXT NOT NULL     -- Typed JSON payload per minigame_type
);

-- 4. Dual-Track SM-2 State, Auto-Save Progress & Telemetry
CREATE TABLE player_srs_state (
    srs_id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_type TEXT NOT NULL,                   -- 'kana' | 'kanji' | 'lex' | 'grammar'
    item_ref_id TEXT NOT NULL,
    kumon_stage INTEGER NOT NULL DEFAULT 1,    -- frozen column name: 1 (Guided) | 2 (Semi) | 3 (Blind Mastery)
    ease_factor REAL NOT NULL DEFAULT 2.5,
    interval_days INTEGER NOT NULL DEFAULT 0,
    repetitions INTEGER NOT NULL DEFAULT 0,
    next_due_at INTEGER NOT NULL,              -- Epoch millis
    UNIQUE(item_type, item_ref_id)
);

CREATE TABLE edition_progress (
    edition_id INTEGER PRIMARY KEY NOT NULL REFERENCES newspaper_editions(edition_id),
    completed_block_ids_json TEXT NOT NULL DEFAULT '[]',
    percent_complete INTEGER NOT NULL DEFAULT 0,
    last_updated_at INTEGER NOT NULL
);

CREATE TABLE player_mistake_logs (
    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_type TEXT NOT NULL,
    item_ref_id TEXT NOT NULL,
    error_category TEXT NOT NULL,              -- 'stroke_order' | 'hiraganization' | 'attachment' | 'register'
    used_hint INTEGER NOT NULL,                -- 0 or 1
    first_try_success INTEGER NOT NULL,        -- 0 or 1
    occurred_at INTEGER NOT NULL
);

CREATE INDEX idx_srs_due ON player_srs_state(next_due_at);
CREATE INDEX idx_mistakes_item ON player_mistake_logs(item_type, item_ref_id);
```

---

## 2. Python Laboratory Pipeline (`laboratory/`)

Runs offline in Python / Google Colab. Dependencies in `laboratory/requirements.txt`: `lxml`, `svgpathtools`, `sudachipy`, `sudachidict_core`, `pandas`, `httpx`, `beautifulsoup4`.

### Required Parser Modules (`laboratory/src/parsers/`)
1. `jmdict_parser.py`: Parses `JMdict_e.gz`. Extracts `ent_seq`, `k_ele`, `r_ele`, normalized `pos_tag`, English glosses, and infers `lexical_stratum` (`wago`/`kango`/`gairaigo`).
2. `kanjidic_parser.py`: Parses `kanjidic2.xml.gz`.
   * **Rule:** Ingest ONLY the **first** `<stroke_count>` element (discard secondary miscounts).
   * **Rule:** Strip `nanori` (`T1`) and `rad_name` (`T2`) from standard reading pools.
   * **Rule:** Preserve `<grade>` (`1–6`, `8`) and exclude `9–10` (*jinmeiyō*) from N5–N2.
3. `kanjivg_parser.py`: Parses KanjiVG SVGs for all *hiragana*, *katakana*, and *jōyō* kanji. Extracts ordered `<path d="...">` strings in exact stroke order and serializes them as a JSON array.

### Required Curation Gates (`laboratory/src/validators/`)
Before any sentence enters `verifier/audit_sheets/pending_review/`, it must pass:
1. **Kanji & Reading Gate:** N5/N4 sentences only allow `grade` `1–6` kanji; align furigana via `SudachiPy` + JMdict.
2. **SOV Gate:** N5/N4 sentences must end in a canonical predicate (reject spoken post-predicate inversions).
3. **Register & Dialect Quarantine:** Block Osaka (`-ya, -hen, -haru, akan, honma`), Yamaguchi (`-choru, -yaro`), slang `-ru` verbs, and archaic forms (`neba naranai, zaru o enai`) from N5/N4.
4. **Pragmatic Gate:** Flag bare out-group 3rd-person `-ta-gatte-iru` / `omotte-iru` lacking mitigating modals (`mitai, sō, rashii`).

---

## 3. Verifier Gatekeeper (`verifier/`)

* `verifier/grammar_rules/*.json`: Hand-authored, citation-backed attachment rules imported directly into `grammar_patterns` and `grammar_attachment_rules`.
* `verifier/scripts/export_to_sheets.py`: Exports candidate newspaper blocks to CSV with columns: `edition_id, block_order, minigame_type, japanese_text, furigana_markup, target_grammar_id, english_translation, tutor_status (PENDING/PASS/FLAG), tutor_notes`.
* `verifier/scripts/verify_integrity.py`: Hard CI gate. Asserts that **zero** rows with `tutor_status != 'PASS'` exist, all foreign keys resolve, and all KanjiVG SVG JSON arrays are valid before writing `verifier/release_db/japanese_news.db`.