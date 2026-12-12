"""SQLite DDL mirroring shared/.../BabelDatabase.sq (single source of truth).

The release DB is produced by THIS module and consumed by SQLDelight against
the .sq schema; any drift is a release-blocking bug. verify_sync_with_sq()
compares table and column sets against the Kotlin-side schema and the build
script refuses to emit a DB on mismatch.
"""

from __future__ import annotations

import re
import sqlite3
from pathlib import Path

TABLES: dict[str, str] = {
    "data_sources_attribution": """
CREATE TABLE data_sources_attribution (
    source_id TEXT PRIMARY KEY NOT NULL,
    dataset_name TEXT NOT NULL,
    license_spdx TEXT NOT NULL,
    attribution_text TEXT NOT NULL,
    source_url TEXT NOT NULL,
    retrieved_date TEXT NOT NULL
)""",
    "grammar_patterns": """
CREATE TABLE grammar_patterns (
    grammar_id TEXT PRIMARY KEY NOT NULL,
    language_code TEXT NOT NULL DEFAULT 'ja',
    jlpt_level TEXT NOT NULL,
    pattern_name TEXT NOT NULL,
    structural_category TEXT NOT NULL,
    meaning_gloss TEXT NOT NULL,
    nuance_notes TEXT NOT NULL,
    register_restriction TEXT NOT NULL,
    source_citation TEXT NOT NULL,
    source_id TEXT NOT NULL REFERENCES data_sources_attribution(source_id)
)""",
    "grammar_attachment_rules": """
CREATE TABLE grammar_attachment_rules (
    rule_id INTEGER PRIMARY KEY AUTOINCREMENT,
    grammar_id TEXT NOT NULL REFERENCES grammar_patterns(grammar_id),
    preceding_pos TEXT NOT NULL,
    required_inflection TEXT NOT NULL,
    forbidden_forms TEXT,
    polarity_constraint TEXT NOT NULL DEFAULT 'any'
)""",
    "lexical_items": """
CREATE TABLE lexical_items (
    lex_id INTEGER PRIMARY KEY AUTOINCREMENT,
    language_code TEXT NOT NULL DEFAULT 'ja',
    jmdict_ent_seq INTEGER UNIQUE,
    headword_script TEXT,
    primary_reading TEXT NOT NULL,
    pos_tag TEXT NOT NULL,
    lexical_stratum TEXT NOT NULL,
    jlpt_tag TEXT NOT NULL,
    gloss_en TEXT NOT NULL,
    gloss_ja TEXT,
    fun_fact_note TEXT,
    register_tag TEXT NOT NULL DEFAULT 'standard',
    source_id TEXT NOT NULL REFERENCES data_sources_attribution(source_id)
)""",
    "script_characters": """
CREATE TABLE script_characters (
    language_code TEXT NOT NULL DEFAULT 'ja',
    character_literal TEXT NOT NULL,
    script_type TEXT NOT NULL,
    grade INTEGER,
    accepted_stroke_count INTEGER NOT NULL,
    classical_radical INTEGER,
    skip_code TEXT,
    target_level TEXT NOT NULL,
    stroke_paths_json TEXT NOT NULL CHECK (json_valid(stroke_paths_json)),
    source_id TEXT NOT NULL REFERENCES data_sources_attribution(source_id),
    PRIMARY KEY (language_code, character_literal)
)""",
    "newspaper_editions": """
CREATE TABLE newspaper_editions (
    edition_id INTEGER PRIMARY KEY AUTOINCREMENT,
    language_code TEXT NOT NULL DEFAULT 'ja',
    jlpt_level TEXT NOT NULL,
    edition_number INTEGER NOT NULL,
    section_type TEXT NOT NULL,
    title_target TEXT NOT NULL,
    title_gloss TEXT NOT NULL,
    is_benchmark_test INTEGER NOT NULL DEFAULT 0,
    scene_badge_id TEXT NOT NULL DEFAULT 'bulletin'
)""",
    "newspaper_blocks": """
CREATE TABLE newspaper_blocks (
    block_id INTEGER PRIMARY KEY AUTOINCREMENT,
    edition_id INTEGER NOT NULL REFERENCES newspaper_editions(edition_id),
    block_order INTEGER NOT NULL,
    minigame_type TEXT NOT NULL CHECK (minigame_type IN
        ('morning_clipping', 'headline_press', 'kanji_magnifier',
         'red_pen', 'quote_vs_column', 'anaphora')),
    target_text TEXT NOT NULL,
    phonetic_markup TEXT,
    english_translation TEXT NOT NULL,
    target_grammar_id TEXT REFERENCES grammar_patterns(grammar_id),
    external_sentence_id TEXT,
    source_id TEXT NOT NULL REFERENCES data_sources_attribution(source_id),
    interactive_payload_json TEXT NOT NULL CHECK (json_valid(interactive_payload_json))
)""",
    "player_srs_state": """
CREATE TABLE player_srs_state (
    srs_id INTEGER PRIMARY KEY AUTOINCREMENT,
    language_code TEXT NOT NULL DEFAULT 'ja',
    item_type TEXT NOT NULL,
    item_ref_id TEXT NOT NULL,
    kumon_stage INTEGER NOT NULL DEFAULT 1,
    consecutive_clean_reviews INTEGER NOT NULL DEFAULT 0,
    ease_factor REAL NOT NULL DEFAULT 2.5,
    interval_days INTEGER NOT NULL DEFAULT 0,
    repetitions INTEGER NOT NULL DEFAULT 0,
    next_due_at INTEGER NOT NULL,
    UNIQUE(language_code, item_type, item_ref_id)
)""",
    "edition_progress": """
CREATE TABLE edition_progress (
    edition_id INTEGER PRIMARY KEY NOT NULL REFERENCES newspaper_editions(edition_id),
    completed_block_ids_json TEXT NOT NULL DEFAULT '[]',
    percent_complete INTEGER NOT NULL DEFAULT 0,
    is_distributed INTEGER NOT NULL DEFAULT 0,
    last_updated_at INTEGER NOT NULL
)""",
    "player_mistake_logs": """
CREATE TABLE player_mistake_logs (
    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
    language_code TEXT NOT NULL DEFAULT 'ja',
    edition_id INTEGER REFERENCES newspaper_editions(edition_id),
    block_id INTEGER REFERENCES newspaper_blocks(block_id),
    item_type TEXT NOT NULL,
    item_ref_id TEXT NOT NULL,
    error_category TEXT NOT NULL,
    used_hint INTEGER NOT NULL,
    first_try_success INTEGER NOT NULL,
    occurred_at INTEGER NOT NULL
)""",
}

INDEXES = [
    "CREATE INDEX idx_srs_due ON player_srs_state(next_due_at)",
    "CREATE INDEX idx_srs_language_due ON player_srs_state(language_code, next_due_at)",
    "CREATE INDEX idx_mistakes_item ON player_mistake_logs(item_type, item_ref_id)",
    "CREATE INDEX idx_mistakes_edition ON player_mistake_logs(edition_id)",
    "CREATE INDEX idx_mistakes_language_item ON player_mistake_logs(language_code, item_type, item_ref_id)",
    "CREATE INDEX idx_lexical_language ON lexical_items(language_code, jlpt_tag)",
    "CREATE INDEX idx_editions_language ON newspaper_editions(language_code, jlpt_level, edition_number)",
    "CREATE INDEX idx_characters_language ON script_characters(language_code, script_type)",
    "CREATE INDEX idx_blocks_edition_order ON newspaper_blocks(edition_id, block_order)",
]


def _snapshot(conn: sqlite3.Connection) -> tuple[dict[str, tuple], list[str]]:
    """Structural snapshot: per-table (table_info, foreign_key_list) + index names."""
    tables: dict[str, tuple] = {}
    for (name,) in conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name"):
        tables[name] = (
            [tuple(r) for r in conn.execute(f"PRAGMA table_info({name})")],
            [tuple(r) for r in conn.execute(f"PRAGMA foreign_key_list({name})")],
        )
    indexes = sorted(r[0] for r in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='index' AND name NOT LIKE 'sqlite_%'"))
    return tables, indexes


def verify_sync_with_sq(sq_path: Path) -> list[str]:
    """Return structural drift problems between this module and BabelDatabase.sq.

    Full-fidelity, not name-only: each side is materialised into its own
    in-memory SQLite database and compared on PRAGMA table_info (column name,
    declared type, NOT NULL, DEFAULT, PK order), PRAGMA foreign_key_list, and
    the index-name set. Any type/default/constraint change is release-blocking.
    """
    problems: list[str] = []

    sq_conn = sqlite3.connect(":memory:")
    sq_conn.executescript(re.sub(r"(?m)--.*$", "", sq_path.read_text(encoding="utf-8")))

    ddl_conn = sqlite3.connect(":memory:")
    for stmt in list(TABLES.values()) + INDEXES:
        ddl_conn.execute(stmt)

    sq_tables, sq_indexes = _snapshot(sq_conn)
    ddl_tables, ddl_indexes = _snapshot(ddl_conn)

    if set(sq_tables) != set(ddl_tables):
        problems.append(
            f"table sets differ: sq-only={sorted(set(sq_tables) - set(ddl_tables))} "
            f"ddl-only={sorted(set(ddl_tables) - set(sq_tables))}"
        )
    for name in sorted(set(sq_tables) & set(ddl_tables)):
        sq_cols, sq_fks = sq_tables[name]
        ddl_cols, ddl_fks = ddl_tables[name]
        if sq_cols != ddl_cols:
            sq_by_name = {c[1]: c for c in sq_cols}
            ddl_by_name = {c[1]: c for c in ddl_cols}
            for col in sorted(set(sq_by_name) | set(ddl_by_name)):
                a, b = sq_by_name.get(col), ddl_by_name.get(col)
                if a != b:
                    problems.append(f"{name}.{col}: sq={a} ddl={b}")
        if sq_fks != ddl_fks:
            problems.append(f"{name}: FKs sq={sq_fks} ddl={ddl_fks}")
    if sq_indexes != ddl_indexes:
        problems.append(
            f"index sets differ: sq-only={sorted(set(sq_indexes) - set(ddl_indexes))} "
            f"ddl-only={sorted(set(ddl_indexes) - set(sq_indexes))}"
        )
    return problems
