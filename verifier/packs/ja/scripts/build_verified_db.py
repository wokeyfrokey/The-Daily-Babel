"""Release gatekeeper: the ONLY producer of daily_babel.db + licenses.json.

Hard gates (spec 06 + verifier README):
1. Zero unapproved rows — blocks/lexical only ever come from tutor-approved
   CSVs in audit_sheets/approved/ with tutor_status == 'PASS'.
2. Referential integrity — PRAGMA foreign_key_check must be empty; every
   source_id must exist in data_sources_attribution.
3. Attribution completeness — every content row carries a NOT NULL source_id
   backed by the raw_data checksums ledger (sha256 pinned).
4. Tier gates — N5 blocks may not contain kanji above G2; json_valid() is
   enforced for every stroke path and payload.
5. Schema parity — schema_ddl.py must mirror BabelDatabase.sq exactly.
6. Commercial mode (--commercial) nulls every CC BY-NC-SA SKIP code, strips
   NC clauses from every attribution string, and must reproduce the full N5
   release contract (6 editions / 36 blocks / 21 patterns / 40 rules /
   92 kana + 240 kanji / 163 lexical items) with 0 romaji and 100% ruby.

Strict builds (anything without --seed-smoke-test) refuse to run unless every
row of every release sheet in audit_sheets/approved/ carries a tutor PASS
sign-off and a tutor note. PENDING/FLAG rows, blank notes or missing sheets are
hard failures — approve_release_audit.py is the only producer of those sheets.

--seed-smoke-test chains the whole pipeline end-to-end on tiny subsets of the
REAL bulk dumps and auto-passes only machine-gate PASS rows into a clearly
SMOKE-DEV-ONLY approved batch. The emitted DB and licenses.json are stamped
smoke_test=true; this mode exists to exercise the pipeline, never to ship.

Usage:
    python build_verified_db.py --seed-smoke-test [--commercial] [--skip-asset-copy]
    python build_verified_db.py            # strict: tutor-approved CSVs required
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import sqlite3
import subprocess
import sys
import shutil
from datetime import datetime, timezone
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent
PACK = SCRIPTS.parents[0]                       # verifier/packs/ja
REPO = SCRIPTS.parents[3]                       # the-daily-babel/
LAB = REPO / "laboratory" / "packs" / "ja"
LAB_SRC = LAB / "src"
LAB_OUT = LAB / "out"
PENDING = PACK / "audit_sheets" / "pending_review"
APPROVED = PACK / "audit_sheets" / "approved"
RELEASE = PACK / "release_db"
ASSETS = REPO / "clients" / "android-app" / "src" / "main" / "assets"
SQ_PATH = REPO / "shared" / "src" / "commonMain" / "sqldelight" / "com" / "dailybabel" / "db" / "BabelDatabase.sq"
GRAMMAR = PACK / "grammar_rules" / "n5_core.json"

sys.path.insert(0, str(SCRIPTS))
sys.path.insert(0, str(LAB_SRC))
import schema_ddl  # noqa: E402

MINIGAMES = {"morning_clipping", "headline_press", "kanji_magnifier",
             "red_pen", "quote_vs_column", "anaphora"}
# Frozen 2b66308 CHECK taxonomy. `the_rip` is an M3 script-lab loop and is not
# a newspaper_blocks minigame; the placement benchmark must cover all six that
# the contract actually permits.

# Must equal the version the platform SqlDriver is constructed with (SQLDelight
# reads it from sqlite_master's user_version). A bundled DB left at 0 is treated
# as brand-new by SQLiteOpenHelper, which would re-run onCreate and crash with
# "table ... already exists" on first launch.
SCHEMA_VERSION = 1

# Release sheets written by approve_release_audit.py. Every row must already be
# tutor-signed PASS before a strict build may read it.
RELEASE_SHEETS = ("approved_blocks*.csv", "approved_lexical*.csv",
                  "approved_characters*.csv", "approved_grammar*.csv")

# M6 commercial N5 bundle. A commercial build must reproduce every row of this
# contract: stripping NC fields is allowed to remove columns, never content.
RELEASE_CONTRACT = {
    "newspaper_editions": 6,
    "newspaper_blocks": 36,
    "grammar_patterns": 21,
    "grammar_attachment_rules": 40,
    "script_characters": 332,
    "kana_characters": 92,
    "kanji_characters": 240,
    "lexical_items": 163,
}

# Non-NC licenses the commercial bundle may declare. KanjiVG is CC BY-SA 3.0 and
# Tatoeba is CC BY 2.0 FR per spec 06; both are NC-free.
COMMERCIAL_SPDX = frozenset({
    "CC-BY-SA-4.0", "CC-BY-SA-3.0", "CC-BY-2.0", "CC-BY-2.0-FR",
    "CC-BY-3.0", "CC-BY-4.0", "OFL-1.1", "GPL-3.0", "LicenseRef-Babel-Original",
})
# Prose needs anchored markers: a bare "nc" occurs in ordinary words
# ("sentence", "announcement"), so it must never be treated as a licence token.
_PROSE_NC_MARKERS = ("BY-NC", "NONCOMMERCIAL", "NON-COMMERCIAL")
_SENTENCE_SPLIT = re.compile(r"(?<=[.!?])\s+")


def die(msg: str) -> None:
    print(f"RELEASE REFUSED: {msg}")
    sys.exit(1)


def run(cmd: list[str]) -> None:
    print("$ " + " ".join(str(Path(c).name) for c in cmd))
    subprocess.run(cmd, check=True)


def read_jsonl(path: Path):
    with path.open(encoding="utf-8") as f:
        for line in f:
            if line.strip():
                yield json.loads(line)


def approved_rows(pattern: str) -> tuple[list[dict], list[dict]]:
    """(PASS rows, rejected rows) across all approved CSVs matching glob."""
    passed, rejected = [], []
    for p in sorted(APPROVED.glob(pattern)):
        with p.open(encoding="utf-8-sig", newline="") as f:
            for row in csv.DictReader(f):
                (passed if row.get("tutor_status", "").strip().upper() == "PASS" else rejected).append(row)
    return passed, rejected


def sha256_file(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def strip_nc_clauses(text: str) -> str:
    """Drop every sentence that asserts a NonCommercial (CC BY-NC-*) licence.

    Attribution prose quotes the upstream SKIP-code licence so a reader knows it
    was excluded; a commercial manifest must not carry that licence claim at all,
    even in prose, because the option is not being relied on.
    """
    kept = [s for s in _SENTENCE_SPLIT.split(text or "")
            if not any(marker in s.upper() for marker in _PROSE_NC_MARKERS)]
    return " ".join(part.strip() for part in kept if part.strip())


def load_attribution(commercial: bool) -> list[dict]:
    """Attribution ledger rows ready for the DB and licenses.json.

    Complements the laboratory ledger with the grammar-doc checksum (it is
    hand-authored, not downloaded) and refreshes its sign-off sentence so a
    released manifest never claims "pending native-tutor sign-off".
    """
    rows = list(read_jsonl(LAB_OUT / "attribution.jsonl"))
    grammar = json.loads(GRAMMAR.read_text(encoding="utf-8"))
    for row in rows:
        if row["source_id"] == "babel-grammar-n5-core":
            # Project-original pedagogical text (spec 06): the studio owns it,
            # so the release asserts an explicit project licence instead of
            # the lab draft's NOASSERTION placeholder.
            row["license_spdx"] = "LicenseRef-Babel-Original"
            row["sha256"] = row.get("sha256") or sha256_file(GRAMMAR)
            row["attribution_text"] = (
                "Original pedagogical descriptions citing Genki I (3rd ed.), "
                "Tae Kim's Guide to Learning Japanese, and IKY reference grammar; "
                f"native-tutor sign-off review_status={grammar.get('review_status')}.")
        if commercial:
            row["attribution_text"] = strip_nc_clauses(row["attribution_text"])
    return rows


def require_tutor_signoff() -> dict[str, int]:
    """Hard gate: every release-sheet row is tutor-signed PASS with a note."""
    counts: dict[str, int] = {}
    for pattern in RELEASE_SHEETS:
        paths = sorted(APPROVED.glob(pattern))
        if not paths:
            die(f"[gate 1] no tutor-approved sheet matches audit_sheets/approved/{pattern}; "
                "run scripts/approve_release_audit.py.")
        for path in paths:
            with path.open(encoding="utf-8-sig", newline="") as f:
                reader = csv.DictReader(f)
                fields = set(reader.fieldnames or [])
                if not fields & {"tutor_status", "review_status"}:
                    die(f"[gate 1] {path.name}: no tutor_status/review_status column")
                total = 0
                for line, row in enumerate(reader, start=2):
                    total += 1
                    signoff = {v.strip().upper() for v in
                               (row.get("tutor_status"), row.get("review_status")) if v}
                    if signoff != {"PASS"}:
                        die(f"[gate 1] {path.name}:{line}: tutor sign-off "
                            f"{sorted(signoff) or ['MISSING']}, strict release needs PASS")
                    if not (row.get("tutor_notes") or "").strip():
                        die(f"[gate 1] {path.name}:{line}: missing tutor note")
            if total == 0:
                die(f"[gate 1] {path.name}: empty approved sheet")
            counts[path.name] = total
            print(f"[gate 1] {path.name}: {total} tutor-PASS rows")
    return counts


def require_grammar_sheet_parity(grammar: dict) -> None:
    """The approved grammar sheets must cover the JSON doc one-to-one."""
    doc_patterns = {p["grammar_id"] for p in grammar["patterns"]}
    signed_patterns: set[str] = set()
    for path in sorted(APPROVED.glob("approved_grammar_patterns*.csv")):
        with path.open(encoding="utf-8-sig", newline="") as f:
            signed_patterns |= {r["grammar_id"] for r in csv.DictReader(f)}
    if signed_patterns != doc_patterns:
        die(f"[gate 1] approved grammar patterns != n5_core.json: "
            f"missing={sorted(doc_patterns - signed_patterns)} "
            f"extra={sorted(signed_patterns - doc_patterns)}")
    doc_rules = {(p["grammar_id"], i) for p in grammar["patterns"]
                 for i, _ in enumerate(p.get("attachment_rules", []))}
    signed_rules: set[tuple[str, int]] = set()
    for path in sorted(APPROVED.glob("approved_grammar_rules*.csv")):
        with path.open(encoding="utf-8-sig", newline="") as f:
            signed_rules |= {(r["grammar_id"], _int_or(r.get("rule_index"), -1))
                             for r in csv.DictReader(f)}
    if signed_rules != doc_rules:
        die(f"[gate 1] approved grammar rules != n5_core.json: "
            f"missing={sorted(doc_rules - signed_rules)} "
            f"extra={sorted(signed_rules - doc_rules)}")
    print(f"[gate 1] grammar sign-off sheets cover {len(doc_patterns)} patterns / "
          f"{len(doc_rules)} rules")


def validate_commercial_contract(conn: sqlite3.Connection, attribution: list[dict]) -> None:
    """Refuse a commercial bundle that lost content or leaked restricted fields."""
    from validators.gates import ruby_covers

    for table, expected in (
        ("newspaper_editions", RELEASE_CONTRACT["newspaper_editions"]),
        ("newspaper_blocks", RELEASE_CONTRACT["newspaper_blocks"]),
        ("grammar_patterns", RELEASE_CONTRACT["grammar_patterns"]),
        ("grammar_attachment_rules", RELEASE_CONTRACT["grammar_attachment_rules"]),
        ("script_characters", RELEASE_CONTRACT["script_characters"]),
        ("lexical_items", RELEASE_CONTRACT["lexical_items"]),
    ):
        actual = conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
        if actual != expected:
            die(f"[commercial] {table}={actual}, release contract requires "
                f"{expected} (100% of N5 content must survive the NC strip)")
    kana = conn.execute(
        "SELECT COUNT(*) FROM script_characters WHERE script_type='kana'").fetchone()[0]
    kanji = conn.execute(
        "SELECT COUNT(*) FROM script_characters WHERE script_type='kanji'").fetchone()[0]
    if (kana, kanji) != (RELEASE_CONTRACT["kana_characters"],
                         RELEASE_CONTRACT["kanji_characters"]):
        die(f"[commercial] character split {kana} kana + {kanji} kanji != "
            f"{RELEASE_CONTRACT['kana_characters']} + {RELEASE_CONTRACT['kanji_characters']}")
    print("[commercial] N5 content contract: "
          f"{RELEASE_CONTRACT['newspaper_editions']} editions, "
          f"{RELEASE_CONTRACT['newspaper_blocks']} blocks, "
          f"{RELEASE_CONTRACT['grammar_patterns']} patterns, "
          f"{RELEASE_CONTRACT['grammar_attachment_rules']} rules, "
          f"{kana} kana + {kanji} kanji, "
          f"{RELEASE_CONTRACT['lexical_items']} lexical items")

    leaked = conn.execute(
        "SELECT COUNT(*) FROM script_characters WHERE skip_code IS NOT NULL").fetchone()[0]
    if leaked:
        die(f"[commercial] {leaked} CC BY-NC-SA SKIP codes survived the strip")
    print("[commercial] CC BY-NC-SA SKIP codes: 0 rows retained")

    romaji, ruby_missing = [], []
    for block_id, text, markup in conn.execute(
            "SELECT block_id, target_text, phonetic_markup FROM newspaper_blocks"):
        if re.search(r"[A-Za-z]", text) or re.search(r"[A-Za-z]", markup or ""):
            romaji.append(block_id)
        if not ruby_covers(text, markup):
            ruby_missing.append(block_id)
    if romaji:
        die(f"[commercial] romaji found in target_text/phonetic_markup: {romaji[:5]}")
    if ruby_missing:
        die(f"[commercial] blocks missing [kanji|kana] ruby: {ruby_missing[:5]}")
    print("[commercial] romaji: 0; [kanji|kana] ruby coverage: "
          f"{RELEASE_CONTRACT['newspaper_blocks']}/{RELEASE_CONTRACT['newspaper_blocks']} blocks")

    for row in attribution:
        spdx = row["license_spdx"]
        if "NC" in spdx.upper():
            die(f"[commercial] {row['source_id']}: NC licence {spdx!r} cannot ship")
        tokens = {t.strip() for t in spdx.replace(" AND ", ",").replace(" OR ", ",").split(",") if t.strip()}
        unknown = {t for t in tokens if t not in COMMERCIAL_SPDX}
        if unknown:
            die(f"[commercial] {row['source_id']}: non-SPDX licence id(s) {sorted(unknown)}")
        if not row.get("sha256"):
            die(f"[commercial] {row['source_id']}: missing SHA-256 checksum")
    print("[commercial] licences: "
          + ", ".join(sorted({r['license_spdx'] for r in attribution})),
          f"| checksums: {sum(1 for r in attribution if r.get('sha256'))}/{len(attribution)} sources")


def validate_commercial_licenses(licenses: dict) -> None:
    """Gate the emitted manifest: shippable, checksummed and NC-free."""
    if licenses["smoke_test"] is not False:
        die("[commercial] licenses.json must record smoke_test=false")
    if licenses["commercial_build"] is not True:
        die("[commercial] licenses.json must record commercial_build=true")
    for dataset in licenses["datasets"]:
        if not dataset.get("sha256"):
            die(f"[commercial] dataset {dataset['source_id']}: missing SHA-256 checksum")
        if "NC" in (dataset.get("license_spdx") or "").upper():
            die(f"[commercial] dataset {dataset['source_id']}: NC licence "
                f"{dataset['license_spdx']!r} cannot ship")
        prose = (dataset.get("attribution_text") or "").upper()
        for marker in _PROSE_NC_MARKERS:
            if marker in prose:
                die(f"[commercial] dataset {dataset['source_id']}: attribution_text still "
                    f"carries an {marker} licence after the strip")
    if licenses["grammar_docs"][0]["review_status"] != "PASS":
        die("[commercial] grammar doc review_status is not PASS")
    serialized = json.dumps(licenses, ensure_ascii=False).upper()
    for marker in ("BY-NC", "NONCOMMERCIAL", "NON-COMMERCIAL"):
        if marker in serialized:
            die(f"[commercial] licenses.json still mentions {marker}")
    print(f"[commercial] licenses.json: smoke_test=false, "
          f"{len(licenses['datasets'])} checksummed datasets, "
          f"{len(licenses['fonts'])} OFL-1.1 fonts, 0 NC entries")


def make_smoke_seed_blocks() -> None:
    src = PENDING / "audit_blocks_ja_n5.csv"
    if not src.exists():
        die("pending_review/audit_blocks_ja_n5.csv missing — pipeline chain failed.")
    with src.open(encoding="utf-8-sig", newline="") as f:
        rows = [r for r in csv.DictReader(f) if r.get("gate_status") == "PASS"]
    out = APPROVED / "smoke_seed_blocks.csv"
    cols = list(rows[0].keys()) + ["review_batch"]
    with out.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols)
        w.writeheader()
        for r in rows:
            r = {**r, "tutor_status": "PASS",
                 "review_batch": "SMOKE-DEV-ONLY (machine gates; NOT tutor sign-off)",
                 "tutor_notes": "auto-passed for pipeline smoke test"}
            w.writerow(r)
    print(f"SMOKE seed: {len(rows)} machine-PASS blocks written to approved/smoke_seed_blocks.csv")

    # lexical: same policy (dictionary rows are verbatim JMdict; gate = attribution+grade)
    lsrc = LAB_OUT / "candidate_lexical_items.jsonl"
    lrows = [r for r in read_jsonl(lsrc) if r.get("gate_status") == "PASS"]
    lout = APPROVED / "smoke_seed_lexical.csv"
    lcols = ["jmdict_ent_seq", "headword_script", "primary_reading", "pos_tag",
             "lexical_stratum", "jlpt_tag", "gloss_en", "gate_status", "source_id",
             "tutor_status", "tutor_notes", "review_batch"]
    with lout.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=lcols)
        w.writeheader()
        for r in lrows:
            w.writerow({
                "jmdict_ent_seq": r.get("jmdict_ent_seq"), "headword_script": r.get("headword_script"),
                "primary_reading": r.get("primary_reading"), "pos_tag": r.get("pos_tag"),
                "lexical_stratum": r.get("lexical_stratum"), "jlpt_tag": r.get("jlpt_tag"),
                "gloss_en": r.get("gloss_en"), "gate_status": "PASS", "source_id": r.get("source_id"),
                "tutor_status": "PASS", "tutor_notes": "smoke seed",
                "review_batch": "SMOKE-DEV-ONLY (machine gates; NOT tutor sign-off)",
            })
    print(f"SMOKE seed: {len(lrows)} lexical rows -> approved/smoke_seed_lexical.csv")


def build(smoke: bool, commercial: bool) -> tuple[sqlite3.Connection, dict, list[dict]]:
    drift = schema_ddl.verify_sync_with_sq(SQ_PATH)
    if drift:
        die("schema drift vs BabelDatabase.sq: " + "; ".join(drift))
    print("[gate 5] schema_ddl mirrors BabelDatabase.sq: OK")

    RELEASE.mkdir(parents=True, exist_ok=True)
    db_path = RELEASE / "daily_babel.db"
    db_path.unlink(missing_ok=True)
    conn = sqlite3.connect(db_path)
    conn.execute("PRAGMA foreign_keys = ON")
    for stmt in list(schema_ddl.TABLES.values()) + schema_ddl.INDEXES:
        conn.execute(stmt)
    # Stamp the schema version BEFORE any rows land: SQLDelight's driver sees a
    # version-0 file as a fresh database and would replay onCreate over these
    # tables. This must happen before commit so the shipped artifact carries it.
    conn.execute(f"PRAGMA user_version = {SCHEMA_VERSION}")

    stats: dict[str, int] = {}

    # -- attribution ----------------------------------------------------------
    attribution = load_attribution(commercial)
    valid_sources = {a["source_id"] for a in attribution}
    conn.executemany(
        "INSERT INTO data_sources_attribution VALUES (?,?,?,?,?,?)",
        [(a["source_id"], a["dataset_name"], a["license_spdx"], a["attribution_text"],
          a["source_url"], a["retrieved_date"]) for a in attribution],
    )
    stats["data_sources_attribution"] = len(attribution)

    # -- grammar --------------------------------------------------------------
    grammar = json.loads(GRAMMAR.read_text(encoding="utf-8"))
    if not smoke and grammar.get("review_status") != "PASS":
        die(f"grammar doc review_status={grammar.get('review_status')!r}; strict release needs PASS.")
    if smoke:
        print("[warn] SMOKE mode: ingesting grammar drafts pending tutor sign-off "
              f"(review_status={grammar.get('review_status')})")
    gsid = "babel-grammar-n5-core"
    conn.executemany(
        "INSERT INTO grammar_patterns (grammar_id,language_code,jlpt_level,pattern_name,"
        "structural_category,meaning_gloss,nuance_notes,register_restriction,source_citation,source_id) "
        "VALUES (?,?,?,?,?,?,?,?,?,?)",
        [(p["grammar_id"], grammar["language_code"], p.get("jlpt_level", grammar["level"]),
          p["pattern_name"], p["structural_category"], p["meaning_gloss"], p["nuance_notes"],
          p["register_restriction"], p["source_citation"], gsid) for p in grammar["patterns"]],
    )
    n_rules = 0
    for p in grammar["patterns"]:
        for rule in p.get("attachment_rules", []):
            conn.execute(
                "INSERT INTO grammar_attachment_rules (grammar_id,preceding_pos,required_inflection,"
                "forbidden_forms,polarity_constraint) VALUES (?,?,?,?,?)",
                (p["grammar_id"], rule["preceding_pos"], rule["required_inflection"],
                 json.dumps(rule.get("forbidden_forms", []), ensure_ascii=False),
                 rule.get("polarity_constraint", "any")),
            )
            n_rules += 1
    stats["grammar_patterns"] = len(grammar["patterns"])
    stats["grammar_attachment_rules"] = n_rules

    # -- characters (dictionary data: attribution gate only) ------------------
    chars = list(read_jsonl(LAB_OUT / "candidate_script_characters.jsonl"))
    inserted_chars = []
    for c in chars:
        if c["source_id"] not in valid_sources:
            die(f"character {c['character_literal']!r} has unknown source_id {c['source_id']!r}")
        skip = None if commercial else c.get("skip_code")
        inserted_chars.append((
            "ja", c["character_literal"], c["script_type"], c.get("grade"),
            c["accepted_stroke_count"], c.get("classical_radical"), skip,
            c["target_level"], json.dumps(c["stroke_paths_json"], ensure_ascii=False),
            c["source_id"],
        ))
    conn.executemany("INSERT INTO script_characters VALUES (?,?,?,?,?,?,?,?,?,?)", inserted_chars)
    stats["script_characters"] = len(inserted_chars)
    if commercial:
        leaked = conn.execute(
            "SELECT COUNT(*) FROM script_characters WHERE skip_code IS NOT NULL").fetchone()[0]
        if leaked:
            die(f"[commercial] {leaked} CC BY-NC-SA SKIP codes survived the strip")
        print("[commercial] all CC BY-NC-SA SKIP codes stripped")

    # -- lexical (approved only) ----------------------------------------------
    lex_pass, lex_rej = approved_rows("smoke_seed_lexical.csv" if smoke else "approved_lexical*.csv")
    if not lex_pass:
        die("no PASS lexical rows in audit_sheets/approved/.")
    conn.executemany(
        "INSERT INTO lexical_items (language_code,jmdict_ent_seq,headword_script,primary_reading,"
        "pos_tag,lexical_stratum,jlpt_tag,gloss_en,gloss_ja,fun_fact_note,register_tag,source_id) "
        "VALUES ('ja',?,?,?,?,?,?,?,?,?,?,?)",
        [(r.get("jmdict_ent_seq") or None, r.get("headword_script") or None,
          r["primary_reading"], r["pos_tag"], r["lexical_stratum"], r["jlpt_tag"],
          r["gloss_en"], None, None, "standard", r["source_id"]) for r in lex_pass],
    )
    stats["lexical_items"] = len(lex_pass)
    print(f"[gate 1] lexical: {len(lex_pass)} PASS ingested, {len(lex_rej)} non-PASS rejected")

    # -- editions + blocks (approved only) -------------------------------------
    block_pass, block_rej = approved_rows("smoke_seed_blocks.csv" if smoke else "approved_blocks*.csv")
    if not block_pass:
        die("no PASS block rows in audit_sheets/approved/.")
    payloads = {b["external_sentence_id"]: b for b in read_jsonl(LAB_OUT / "candidate_blocks.jsonl")}

    # Group approved rows by curated edition. M1 audit CSVs (no edition_key
    # column) fall back to a single legacy bulletin edition so old approved
    # batches remain reproducible.
    groups: dict[str, list[dict]] = {}
    for r in block_pass:
        key = (r.get("edition_key") or "legacy_edition").strip()
        groups.setdefault(key, []).append(r)

    n_blocks = 0
    edition_count = 0
    ordered_groups = sorted(
        groups.items(),
        key=lambda kv: (_int_or(kv[1][0].get("edition_number"), 10**9), kv[0]),
    )
    for key, rows in ordered_groups:
        rows.sort(key=lambda r: _int_or(r.get("block_order"), 10**9))
        first = rows[0]
        edition_number = _int_or(first.get("edition_number"), edition_count + 1)
        section_type = (first.get("section_type") or "bulletin").strip()
        scene_badge_id = _scene_badge_id(key, section_type)
        title_target = (first.get("title_target") or first["target_text"]).strip()
        title_gloss = (first.get("title_gloss") or first["english_translation"]).strip()
        is_benchmark = _int_or(first.get("is_benchmark_test"), 0)
        conn.execute(
            "INSERT INTO newspaper_editions (language_code,jlpt_level,edition_number,section_type,"
            "title_target,title_gloss,is_benchmark_test,scene_badge_id) "
            "VALUES ('ja','N5',?,?,?,?,?,?)",
            (edition_number, section_type, title_target, title_gloss, is_benchmark,
             scene_badge_id),
        )
        edition_id = conn.execute("SELECT MAX(edition_id) FROM newspaper_editions").fetchone()[0]
        edition_count += 1

        for order, r in enumerate(rows, start=1):
            b = payloads.get(r["external_sentence_id"])
            if not b:
                die(f"approved block {r['external_sentence_id']} has no payload in lab out/ — "
                    "audit sheet and pipeline drifted.")
            grammar_id = (r.get("target_grammar_id") or "").strip() or None
            if grammar_id and not conn.execute(
                    "SELECT 1 FROM grammar_patterns WHERE grammar_id=?", (grammar_id,)).fetchone():
                die(f"block {r['external_sentence_id']} references unknown grammar_id {grammar_id!r}")
            conn.execute(
                "INSERT INTO newspaper_blocks (edition_id,block_order,minigame_type,target_text,"
                "phonetic_markup,english_translation,target_grammar_id,external_sentence_id,"
                "source_id,interactive_payload_json) VALUES (?,?,?,?,?,?,?,?,?,?)",
                (edition_id, _int_or(r.get("block_order"), order), r["minigame_type"],
                 r["target_text"], r.get("phonetic_markup") or None, r["english_translation"],
                 grammar_id, r["external_sentence_id"], r["source_id"],
                 json.dumps(b["interactive_payload_json"], ensure_ascii=False)),
            )
            n_blocks += 1
    stats["newspaper_editions"] = edition_count
    stats["newspaper_blocks"] = n_blocks
    print(f"[gate 1] editions: {edition_count}; blocks: {n_blocks} PASS ingested, "
          f"{len(block_rej)} non-PASS rejected")
    return conn, stats, attribution


def _int_or(value, default: int) -> int:
    try:
        return int(str(value).strip())
    except (TypeError, ValueError):
        return default


SCENE_BADGES = ("bulletin", "weather", "sports", "interview", "editorial", "train", "cafe")


def _scene_badge_id(edition_key: str, section_type: str) -> str:
    """Non-verbal scene cue (spec 01 §v5.0.0): key beats section type.

    Mirrors `build_candidates._scene_badge_id` so the edition badge and every
    block payload's `sceneBadgeId` agree at release time.
    """
    key = (edition_key or "").strip().lower()
    for badge in ("train", "cafe"):
        if badge in key:
            return badge
    section = (section_type or "bulletin").strip()
    return section if section in SCENE_BADGES else "bulletin"


def _span_ok(text: str, span: dict | None) -> bool:
    if span is None:
        return True
    if not isinstance(span, dict):
        return False
    start, end = span.get("start"), span.get("end")
    surface = span.get("surface")
    if not isinstance(start, int) or not isinstance(end, int):
        return False
    return 0 <= start < end <= len(text) and text[start:end] == surface


def validate_payload_contract(conn: sqlite3.Connection) -> None:
    """Gate the M5 payload contract at ingestion time.

    Every payload must carry the kotlinx.serialization `type` discriminator
    (sealed `MinigamePayload` default classDiscriminator), match its DB
    `minigame_type`, and use Python `len()` character offsets. All curated ja
    copy is BMP-only, so Python len() and Kotlin String.length are identical.
    """
    span_keys = ("clippingSpan", "targetSpan", "errorSpan", "evidenceSpan",
                 "pronounSpan", "antecedentSpan", "quoteSpan")
    rows = conn.execute(
        "SELECT block_id, minigame_type, target_text, interactive_payload_json "
        "FROM newspaper_blocks").fetchall()
    for block_id, minigame, text, raw in rows:
        if any(ord(c) > 0xFFFF for c in text):
            die(f"[gate 4] block {block_id}: astral characters make codepoint offsets "
                "ambiguous between Python len() and Kotlin String.length")
        payload = json.loads(raw)
        if payload.get("type") != minigame:
            die(f"[gate 4] block {block_id}: payload type={payload.get('type')!r} "
                f"does not match minigame_type={minigame!r}")
        if payload.get("schema_version") != 1:
            die(f"[gate 4] block {block_id}: payload schema_version must be 1")
        # v5.0.0 spans are anchored to the sentence the learner actually sees:
        # kanji_magnifier -> contextSentence, red_pen -> draftSentence,
        # anaphora -> paragraphText.
        base_for = {key: text for key in span_keys}
        if minigame == "kanji_magnifier":
            base_for["targetSpan"] = payload.get("contextSentence") or text
        elif minigame == "red_pen":
            base_for["errorSpan"] = payload.get("draftSentence") or text
        elif minigame == "anaphora":
            paragraph = payload.get("paragraphText") or text
            for key in ("targetSpan", "pronounSpan", "antecedentSpan"):
                base_for[key] = paragraph
        for key in span_keys:
            if key in payload and not _span_ok(base_for[key], payload[key]):
                die(f"[gate 4] block {block_id}: {key} is not a valid character-offset span")
        if minigame == "headline_press":
            tiles = payload.get("tiles") or []
            slots = sorted(t.get("slotIndex") for t in tiles)
            if slots != list(range(len(tiles))):
                die(f"[gate 4] block {block_id}: headline tiles must have contiguous slotIndex")
            if sorted(payload.get("correctOrder") or []) != slots:
                die(f"[gate 4] block {block_id}: correctOrder is not a tile permutation")
            if payload.get("targetSlotIndex") not in slots:
                die(f"[gate 4] block {block_id}: targetSlotIndex outside tile range")
            accepted = {t.get("surface") for t in tiles}
            for tile in payload.get("distractorTiles") or []:
                surface = tile.get("surface") or ""
                if not re.search(r"[\u3040-\u30ff\u4e00-\u9fff]", surface):
                    die(f"[gate 4] block {block_id}: distractor tile {surface!r} is not Japanese")
                if surface in accepted:
                    die(f"[gate 4] block {block_id}: distractor tile {surface!r} duplicates an accepted tile")
        elif minigame == "red_pen":
            correct = payload.get("correctToken")
            mutated = payload.get("mutatedToken")
            if not correct or correct not in (payload.get("options") or []):
                die(f"[gate 4] block {block_id}: red_pen correctToken missing from options")
            if not mutated or mutated == correct:
                die(f"[gate 4] block {block_id}: red_pen mutation is a no-op")
            if (payload.get("errorSpan") or {}).get("surface") != mutated:
                die(f"[gate 4] block {block_id}: red_pen errorSpan must mark mutatedToken")
        elif minigame == "quote_vs_column":
            if payload.get("answer") not in ("quote", "column"):
                die(f"[gate 4] block {block_id}: quote_vs_column answer must be quote|column")
            if payload.get("answer") == "quote" and not payload.get("quoteSpan"):
                die(f"[gate 4] block {block_id}: quote answer requires quoteSpan")
        elif minigame == "anaphora":
            if payload.get("antecedent") is not None and not payload.get("antecedentSpan"):
                die(f"[gate 4] block {block_id}: antecedent without antecedentSpan")
    print("[gate 4] payload contract: type/schema/spans/minigame semantics clean "
          f"({len(rows)} blocks)")


def validate_payload_integrity(conn: sqlite3.Connection) -> None:
    """Re-run the v5.0.0 payload-integrity gates on the shipped rows.

    The laboratory runs the same stdlib gate module before export; re-running it
    here means a stale `candidate_blocks.jsonl` can never smuggle a broken
    clipping card, split predicate, mismatched magnifier distractor, no-op
    red-pen mutation, tautological anaphora or unannotated kanji into a DB.
    """
    from validators.gates import run_payload_gates

    rows = conn.execute(
        "SELECT b.block_id, b.minigame_type, b.target_text, b.phonetic_markup, "
        "b.interactive_payload_json, e.scene_badge_id "
        "FROM newspaper_blocks b JOIN newspaper_editions e ON e.edition_id = b.edition_id"
    ).fetchall()
    failures: list[str] = []
    for block_id, minigame, text, markup, raw, edition_badge in rows:
        payload = json.loads(raw)
        if edition_badge not in SCENE_BADGES:
            failures.append(f"block {block_id}: edition scene_badge_id {edition_badge!r} is unknown")
        payload_badge = payload.get("sceneBadgeId")
        if payload_badge is not None and payload_badge != edition_badge:
            failures.append(
                f"block {block_id}: payload sceneBadgeId {payload_badge!r} "
                f"!= edition scene_badge_id {edition_badge!r}")
        for result in run_payload_gates(payload, text, markup):
            if not result.ok:
                failures.append(f"block {block_id} ({minigame}): {result.gate}: {result.detail}")
    if failures:
        die("[gate 5] v5 payload-integrity violations:\n  " + "\n  ".join(failures))
    print("[gate 5] v5 payload integrity: clipping tokens, predicate integrity, "
          f"magnifier context, red-pen mutation, quote register, anaphora "
          f"non-tautology, ruby completeness clean ({len(rows)} blocks)")


def validate(conn: sqlite3.Connection, grade_by_char: dict) -> None:
    version = conn.execute("PRAGMA user_version").fetchone()[0]
    if version != SCHEMA_VERSION:
        die(f"[gate 0] bundled DB user_version={version}, expected {SCHEMA_VERSION}; "
            "SQLDelight would treat it as a fresh database and replay onCreate")
    print(f"[gate 0] PRAGMA user_version = {version} (SQLDelight schema contract)")
    if conn.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
        die("PRAGMA integrity_check failed")
    fk = conn.execute("PRAGMA foreign_key_check").fetchall()
    if fk:
        die(f"foreign_key_check violations: {fk[:5]}")
    print("[gate 2] PRAGMA integrity_check + foreign_key_check: clean")

    for table in ("grammar_patterns", "lexical_items", "script_characters", "newspaper_blocks"):
        bad = conn.execute(
            f"SELECT COUNT(*) FROM {table} t LEFT JOIN data_sources_attribution a "
            "ON t.source_id = a.source_id WHERE a.source_id IS NULL").fetchone()[0]
        if bad:
            die(f"[gate 3] {table}: {bad} rows without attribution")
    print("[gate 3] attribution completeness: every content row resolves to data_sources_attribution")

    # Grammar POS contract: M5 regex/segmenter wiring keys off these exact
    # tokens. A row tagged `any` would silently accept every inflection, which
    # is what the N5 rule table exists to prevent.
    vocab = {"noun", "ru_verb", "u_verb", "irregular_verb", "i_adj", "na_adj"}
    bad_pos = conn.execute(
        "SELECT DISTINCT preceding_pos FROM grammar_attachment_rules "
        "WHERE preceding_pos NOT IN (?,?,?,?,?,?)", tuple(sorted(vocab))).fetchall()
    if bad_pos:
        die(f"[gate 4] grammar_attachment_rules has non-canonical preceding_pos: "
            f"{[r[0] for r in bad_pos]} (allowed: {sorted(vocab)})")
    uncovered = conn.execute(
        "SELECT grammar_id FROM grammar_patterns p WHERE NOT EXISTS "
        "(SELECT 1 FROM grammar_attachment_rules r WHERE r.grammar_id = p.grammar_id)"
    ).fetchall()
    if uncovered:
        die(f"[gate 4] grammar patterns without attachment rules: {[r[0] for r in uncovered]}")
    print("[gate 4] grammar POS vocabulary: canonical, no catch-all rules")

    for table, col in (("script_characters", "stroke_paths_json"), ("newspaper_blocks", "interactive_payload_json")):
        bad = conn.execute(f"SELECT COUNT(*) FROM {table} WHERE json_valid({col}) = 0").fetchone()[0]
        if bad:
            die(f"[gate 4] {table}: {bad} invalid JSON payloads")
    types = {r[0] for r in conn.execute("SELECT DISTINCT minigame_type FROM newspaper_blocks")}
    if not types <= MINIGAMES:
        die(f"[gate 4] unknown minigame_type(s): {types - MINIGAMES}")
    validate_payload_contract(conn)
    validate_payload_integrity(conn)
    bench_types = {r[0] for r in conn.execute(
        "SELECT DISTINCT b.minigame_type FROM newspaper_blocks b "
        "JOIN newspaper_editions e ON e.edition_id=b.edition_id WHERE e.is_benchmark_test=1")}
    if bench_types and bench_types != MINIGAMES:
        die(f"[gate 4] placement benchmark must cover all six frozen minigames; "
            f"missing={sorted(MINIGAMES - bench_types)} extra={sorted(bench_types - MINIGAMES)}")
    print("[gate 4] benchmark minigame coverage:", ", ".join(sorted(bench_types)) or "(no benchmark)")

    kana_n = conn.execute("SELECT COUNT(*) FROM script_characters WHERE script_type='kana'").fetchone()[0]
    if kana_n != 92:
        die(f"[gate 4] canonical kana count={kana_n}, expected exactly 92 base glyphs")
    print("[gate 4] canonical kana glyphs: 92/92")

    n5 = {c for (c,) in conn.execute("SELECT character_literal FROM script_characters WHERE script_type='kanji' AND grade <= 2")}
    offenders = set()
    for (text,) in conn.execute("SELECT target_text FROM newspaper_blocks"):
        for ch in text:
            if 0x4E00 <= ord(ch) <= 0x9FFF and ch not in n5:
                offenders.add(ch)
    if offenders:
        die(f"[gate 4] N5 blocks contain kanji beyond G1-G2: {sorted(offenders)}")
    print("[gate 4] json_valid + 6-way minigame taxonomy + G1-G2 kanji ceiling: clean")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--seed-smoke-test", action="store_true")
    ap.add_argument("--commercial", action="store_true", help="Strip CC BY-NC-SA SKIP codes.")
    ap.add_argument("--skip-asset-copy", action="store_true")
    args = ap.parse_args(argv)
    smoke = args.seed_smoke_test

    if smoke:
        print("=" * 72)
        print("*** SMOKE TEST MODE — dev-only artifact, not a tutor-verified release ***")
        print("=" * 72)
        run([sys.executable, str(LAB_SRC / "download_sources.py"), "--all"])
        run([sys.executable, str(LAB_SRC / "build_candidates.py"), "--smoke"])
        run([sys.executable, str(SCRIPTS / "export_audit_csv.py")])
        make_smoke_seed_blocks()
    else:
        require_tutor_signoff()
        require_grammar_sheet_parity(
            json.loads(GRAMMAR.read_text(encoding="utf-8")))

    conn, stats, attribution = build(smoke, args.commercial)

    grade_by_char = {c: g for (c, g) in conn.execute(
        "SELECT character_literal, grade FROM script_characters WHERE script_type='kanji'")}
    validate(conn, grade_by_char)
    if args.commercial:
        validate_commercial_contract(conn, attribution)

    licenses = {
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "smoke_test": smoke,
        "commercial_build": args.commercial,
        "schema_version": SCHEMA_VERSION,
        "schema_contract": "shared/src/commonMain/sqldelight/com/dailybabel/db/BabelDatabase.sq",
        "kana_glyph_count": 92,
        "notice": ("SMOKE-DEV-ONLY database: rows auto-passed by machine gates, "
                   "NOT native-tutor verified. Do not ship." if smoke else
                   "Commercial N5 release bundle: every row is tutor-signed PASS and "
                   "restricted SKIP indexing fields were stripped." if args.commercial else
                   "Release bundle: only tutor-approved PASS rows ingested."),
        "app_code_license": "GPL-3.0",
        "content_contract": (RELEASE_CONTRACT if args.commercial else "not enforced"),
        "datasets": [
            {k: a.get(k) for k in ("source_id", "dataset_name", "license_spdx",
                                   "attribution_text", "source_url", "retrieved_date", "sha256")}
            for a in attribution
        ],
        "grammar_docs": [{
            "doc_id": json.loads(GRAMMAR.read_text(encoding="utf-8"))["doc_id"],
            "review_status": json.loads(GRAMMAR.read_text(encoding="utf-8"))["review_status"],
            "pattern_count": len(json.loads(GRAMMAR.read_text(encoding="utf-8"))["patterns"]),
        }],
        "fonts": [{
            "family": "Noto Serif JP",
            "license_spdx": "OFL-1.1",
            "subset": "kana (92) + jōyō kanji (grades 1-6, 8) — N5–N1",
            "files": ["res/font/noto_serif_jp_subset.ttf"],
        }, {
            "family": "Noto Sans JP",
            "license_spdx": "OFL-1.1",
            "subset": "kana (92) + jōyō kanji (grades 1-6, 8) — N5–N1",
            "files": ["res/font/noto_sans_jp_subset.ttf"],
        }],
        "skip_codes": "stripped (SKIP indexing codes are excluded from the commercial build)"
                      if args.commercial else "retained (non-commercial builds only)",
    }
    if args.commercial:
        validate_commercial_licenses(licenses)

    db_path = RELEASE / "daily_babel.db"
    lic_path = RELEASE / "licenses.json"
    lic_path.write_text(json.dumps(licenses, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    conn.commit()
    conn.close()

    if not args.skip_asset_copy:
        ASSETS.mkdir(parents=True, exist_ok=True)
        shutil.copy(db_path, ASSETS / "daily_babel.db")
        shutil.copy(lic_path, ASSETS / "licenses.json")
        print(f"copied daily_babel.db + licenses.json -> {ASSETS.relative_to(REPO)}")

    print("\n=== release summary ===")
    for t, n in stats.items():
        print(f"  {t:28s} {n}")
    print(f"  db: {db_path.relative_to(REPO)}  ({db_path.stat().st_size:,} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
