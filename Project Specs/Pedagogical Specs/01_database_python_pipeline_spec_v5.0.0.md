# 01 — Database Schema, Python Laboratory & Verifier Specification (v5.0.0)

> **Version:** `5.0.0` (Iterative Update over M5 Vertical Slice)
> **Scope:** Defines the SQLDelight/SQLite schema (`japanese_news.db` / `daily_babel.db`), the offline Python curation pipeline (`laboratory/`), and the deterministic human-audit & payload integrity gatekeeper (`verifier/`).
> **v5.0.0 Focus:** Preserves the existing visual design system while upgrading the underlying data contracts, session-scoped telemetry, and deterministic `verifier/` gates to eliminate token-splitting, tautology, no-op mutation, and furigana alignment bugs across all 6 minigames.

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
    scene_badge_id TEXT NOT NULL DEFAULT 'bulletin', -- Visual scene/icon cue for Zero-English context
    is_benchmark_test INTEGER NOT NULL DEFAULT 0 -- 0 = false, 1 = true
);

CREATE TABLE newspaper_blocks (
    block_id INTEGER PRIMARY KEY AUTOINCREMENT,
    edition_id INTEGER NOT NULL REFERENCES newspaper_editions(edition_id),
    block_order INTEGER NOT NULL,
    minigame_type TEXT NOT NULL,               -- 'morning_clipping' | 'headline_press' | 'kanji_magnifier' | 'red_pen' | 'quote_vs_column' | 'anaphora'
    japanese_text TEXT NOT NULL,
    furigana_markup TEXT NOT NULL,             -- Ruby format: e.g., '[食|た]べます'
    english_translation TEXT NOT NULL,         -- Hidden behind optional '?' hint drawer in UI
    target_grammar_id TEXT REFERENCES grammar_patterns(grammar_id),
    interactive_payload_json TEXT NOT NULL     -- Typed JSON payload per minigame_type (v5.0.0 schema)
);

-- 4. Dual-Track SM-2 State, Auto-Save Progress & Session-Scoped Telemetry
CREATE TABLE player_srs_state (
    srs_id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_type TEXT NOT NULL,                   -- 'kana' | 'kanji' | 'lex' | 'grammar'
    item_ref_id TEXT NOT NULL,
    kumon_stage INTEGER NOT NULL DEFAULT 1,    -- 1 (Guided) | 2 (Semi) | 3 (Blind Mastery)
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
    is_distributed INTEGER NOT NULL DEFAULT 0, -- 1 once Distribution & Reader Grading finale completes
    last_updated_at INTEGER NOT NULL
);

CREATE TABLE player_mistake_logs (
    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
    edition_id INTEGER REFERENCES newspaper_editions(edition_id), -- Nullable for standalone THE RIP / Kana sessions
    block_id INTEGER REFERENCES newspaper_blocks(block_id),
    item_type TEXT NOT NULL,
    item_ref_id TEXT NOT NULL,
    error_category TEXT NOT NULL,              -- 'stroke_order' | 'hiraganization' | 'attachment' | 'register'
    used_hint INTEGER NOT NULL,                -- 0 or 1
    first_try_success INTEGER NOT NULL,        -- 0 or 1
    occurred_at INTEGER NOT NULL
);

CREATE INDEX idx_srs_due ON player_srs_state(next_due_at);
CREATE INDEX idx_mistakes_item ON player_mistake_logs(item_type, item_ref_id);
CREATE INDEX idx_mistakes_edition ON player_mistake_logs(edition_id);
```

### v5.0.0 Schema Migration Notes
* **`edition_id` & `block_id` on `player_mistake_logs`:** Enables session-scoped **Reader Grading** queries at the end of an edition without affecting standalone **THE RIP** or **Kana** logs (which pass `NULL`).
* **`is_distributed` on `edition_progress`:** Tracks whether the player has viewed the **Going to Press / Distribution** sequence and Reader Grading recap after reaching `percent_complete == 100`.
* **`scene_badge_id` on `newspaper_editions`:** Supplies a non-verbal visual context icon (e.g., `weather`, `train`, `cafe`, `bulletin`) so **Headline Press** and **Morning Clipping** convey topic context without upfront English text.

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
   * **v5.0.0 Word-Level Reading Lock:** Multi-kanji or compound expressions (e.g., `人のこと`) must resolve against whole-word JMdict entries rather than naive per-kanji *onyomi* fallback (preventing slips such as `人` → `じん` in `人のこと`).
2. **SOV Gate:** N5/N4 sentences must end in a canonical predicate (reject spoken post-predicate inversions).
3. **Register & Dialect Quarantine:** Block Osaka (`-ya, -hen, -haru, akan, honma`), Yamaguchi (`-choru, -yaro`), slang `-ru` verbs, and archaic forms (`neba naranai, zaru o enai`) from N5/N4.
4. **Pragmatic Gate:** Flag bare out-group 3rd-person `-ta-gatte-iru` / `omotte-iru` lacking mitigating modals (`mitai, sō, rashii`).

---

## 3. Verifier Gatekeeper & v5.0.0 Payload Integrity Gates (`verifier/`)

* `verifier/grammar_rules/*.json`: Hand-authored, citation-backed attachment rules imported directly into `grammar_patterns` and `grammar_attachment_rules`.
* `verifier/scripts/export_to_sheets.py`: Exports candidate newspaper blocks to CSV with columns: `edition_id, block_order, minigame_type, japanese_text, furigana_markup, target_grammar_id, english_translation, tutor_status (PENDING/PASS/FLAG), tutor_notes`.
* `verifier/scripts/verify_integrity.py`: Hard CI gate. Asserts that **zero** rows with `tutor_status != 'PASS'` exist, all foreign keys resolve, all KanjiVG SVG JSON arrays are valid, **and every minigame payload passes the v5.0.0 Pedagogical Integrity Assertions** before writing `verifier/release_db/japanese_news.db`.

### v5.0.0 Minigame Payload Integrity Assertions (`verify_integrity.py`)
Every `newspaper_blocks.interactive_payload_json` row MUST pass the following deterministic checks at build time:

1. **`morning_clipping` (News Librarian):**
   * Reject any card whose target token is punctuation (`、`, `。`, `「`, `」`) or a bare case/topic particle (`の`, `に`, `は`, `が`, `を`).
   * Assert every card contains an intact lexical word or full conjugated predicate (`surface_form`) plus a complete host `context_sentence` with a valid `[start, end)` highlight span.
2. **`headline_press` (Compositor):**
   * Reject mid-word predicate or stem splits (e.g., splitting `休みです` into `休` + `みです`). Conjugated endings must remain attached to their stem tile or form a valid auxiliary tile per `grammar_attachment_rules`.
   * Assert every target slot includes a non-empty `syntactic_role` (`TOPIC`, `BODY`, or `ENDING`).
3. **`kanji_magnifier` (Galley Proofreader):**
   * Assert `context_sentence` is non-empty and contains the target *jukugo* / kanji span (no isolated character blobs without sentence context).
   * Assert every distractor reading matches the mora-length band of the correct reading (within ±1 mora for compound *jukugo*) and is a plausible kana reading—rejecting single-mora fragments against multi-kanji compounds.
4. **`red_pen` (Copy Editor):**
   * Assert `mutated_token != correct_token` and that the displayed `draft_sentence` actually contains `mutated_token` at `error_span` (eliminating no-op repairs such as `は → は` or `の → の`).
   * Assert `options` contains `correct_token` and at least 2 distinct grammatical distractors.
5. **`quote_vs_column` (Beat Reporter):**
   * Assert items contrast genuine register features (written plain/journalistic forms vs. spoken polite `desu/masu` or modalized speech), never differing solely by `「…」` quotation brackets around identical text.
6. **`anaphora` (Managing Editor):**
   * Assert `target_span != antecedent_span` and `target_text != antecedent_text` (eliminating tautologies such as `それ → それ` or `ここ → ここ`).
   * Assert `paragraph_text` contains at least two clauses/sentences with `antecedent_span` preceding `target_span`.
