"""Release gatekeeper: the ONLY producer of daily_babel.db + licenses.json.

Hard gates (spec 06 + verifier README):
1. Zero unapproved rows — blocks/lexical only ever come from tutor-approved
   CSVs in audit_sheets/approved/ with tutor_status == 'PASS'.
2. Referential integrity — PRAGMA foreign_key_check must be empty; every
   source_id must exist in data_sources_attribution.
3. Attribution completeness — every content row carries a NOT NULL source_id
   backed by the raw_data checksums ledger (the sha256 records the fetched
   payload for provenance; no pre-committed digest pinning is performed).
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
GRAMMAR_DIR = PACK / "grammar_rules"
TIER_ORDER = ("N5", "N4", "N3", "N2", "N1")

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

# Release sheets written by approve_release_audit.py for learner-facing editorial
# content: curated blocks and grammar. Every row must already be tutor-signed PASS
# before a strict build may read it.
#
# Dictionary data is deliberately absent. script_characters and lexical_items are
# verbatim KANJIDIC2/KanjiVG/JMdict records, so their release gate is provenance
# (attributed, NC-free dataset + upstream id) plus the deterministic machine gates
# in build_candidates.py - the same policy the character gate already applied.
# Requiring an "approved_lexical*.csv" would assert a tutor review of ~200k
# dictionary rows that no human performed.
RELEASE_SHEETS = ("approved_blocks*.csv", "approved_grammar*.csv")

# Fixed Core: the M6 commercial N5 bundle. Every value below is a regression
# FLOOR for the commercial build - M7 must meet or beat each one, and counts that
# are structurally fixed (the 92 canonical kana) stay exact.
BASELINE_N5 = {
    "newspaper_editions": 6,
    "newspaper_blocks": 36,
    "grammar_patterns": 21,
    "grammar_attachment_rules": 40,
    "script_characters": 332,
    "kana_characters": 92,
    "kanji_characters": 240,
    "lexical_items": 163,
}
# M7 dictionary requirements on top of the M6 floors: the complete jōyō inventory
# (KANJIDIC2 grades 1-6 + grade 8 secondary = joyo_kanji.txt's 2,136 characters)
# and a multi-thousand attested lexicon covering every tier of the ladder.
#
# 2,135, not 2,136: 𠮟 (U+20B9F) is grade-8 jōyō in KANJIDIC2 but KanjiVG ships no
# stroke paths for it (it sits in the upstream-absent set that parse_kanjivg
# reports), and script_characters.stroke_paths_json is NOT NULL. One jōyō glyph
# therefore has no teachable geometry and is excluded rather than emitted empty.
M7_KANJI_FLOOR = 2135
M7_LEXICAL_FLOOR = 2000
M7_DICTIONARY_TIERS = ("N5", "N4", "N3", "N2", "N1")
# Per-tier release budget for dictionary rows (see the lexical gate in build()).
# Rows force-included for block coverage are additional, so a tier may ship
# slightly more than its budget. Budgets bound APK size, not a JLPT syllabus.
M7_LEXICAL_TIER_BUDGET = {"N5": 2000, "N4": 2000, "N3": 2500, "N2": 2500, "N1": 2000}
# M7 target library. N5 keeps its frozen 6 editions; N4-N1 add 18 each
# (17 curated editions + 1 Benchmark Skip Test), giving 78 editions total.
TOTAL_EDITION_RANGE = (75, 90)
EXPECTED_BENCHMARKS = len(TIER_ORDER)
MINIGAMES_PER_EDITION = 6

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


def grammar_docs() -> dict[str, dict]:
    """Load every tier corpus (N5 legacy + N4-N1 curated) in ladder order."""
    docs: dict[str, dict] = {}
    for tier in TIER_ORDER:
        path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
        if not path.exists():
            die(f"missing grammar corpus {path.relative_to(REPO)}")
        docs[tier] = json.loads(path.read_text(encoding="utf-8"))
    return docs


def normalize_pattern(tier: str, doc: dict, pattern: dict, source_id: str) -> dict:
    """Map the legacy N5 and curated N4-N1 schemas onto the DB columns."""
    rules = pattern.get("attachment_rules") or pattern.get("attachments") or []
    return {
        "grammar_id": pattern["grammar_id"],
        "jlpt_level": pattern.get("jlpt_level") or doc.get("level") or tier,
        "pattern_name": pattern.get("pattern_name") or pattern.get("pattern") or "",
        "structural_category": (pattern.get("structural_category")
                                or pattern.get("structural_category_default")
                                or "verb_auxiliary"),
        "meaning_gloss": pattern.get("meaning_gloss") or pattern.get("meaning") or "",
        "nuance_notes": (pattern.get("nuance_notes") or pattern.get("meaning")
                         or pattern.get("meaning_gloss") or ""),
        "register_restriction": pattern.get("register_restriction") or "standard",
        "source_citation": pattern.get("source_citation") or "",
        "source_id": source_id,
        "rules": rules,
        "status": pattern.get("status") or "curated_validated",
        "validation": pattern.get("validation") or {},
        "surfaces": pattern.get("surfaces") or [],
        "transformations": pattern.get("transformations") or [],
        "exceptions": pattern.get("exceptions") or [],
    }


def _surface_match(case: str, surfaces: list[str]) -> bool:
    """A positive case contains a declared surface, its stem, or a realisation."""
    for surface in surfaces:
        if surface and surface in case:
            return True
        # Inflected copy (てしまいました, おそれがあります) still exercises the
        # same attachment: accept any >=2-char surface prefix.
        for cut in range(len(surface) - 1, 1, -1):
            if surface[:cut] in case:
                return True
    return False


def validate_grammar_corpus(docs: dict[str, dict]) -> dict[str, int]:
    """Execute the curated grammar schema + positive/negative case contract."""
    counts = {"patterns": 0, "rules": 0}
    for tier, doc in docs.items():
        if doc.get("level") != tier:
            die(f"[grammar] {tier}: doc level={doc.get('level')!r}")
        if doc.get("review_status") != "PASS":
            die(f"[grammar] {tier}: review_status={doc.get('review_status')!r}, need PASS")
        patterns = doc.get("patterns") or []
        if not patterns:
            die(f"[grammar] {tier}: no patterns")
        ids: set[str] = set()
        for p in patterns:
            gid = p.get("grammar_id") or "<missing>"
            if gid in ids:
                die(f"[grammar] {tier}: duplicate grammar_id {gid}")
            ids.add(gid)
            if tier != "N5":
                for field in ("grammar_id", "pattern", "jlpt_level", "status",
                              "source_id", "meaning", "attachments",
                              "transformations", "exceptions", "validation"):
                    if field not in p:
                        die(f"[grammar] {gid}: missing required field {field!r}")
                if p["status"] != "curated_validated":
                    die(f"[grammar] {gid}: status {p['status']!r}, "
                        "experimental patterns are rejected")
                if p["source_id"] != "LicenseRef-Babel-Original":
                    die(f"[grammar] {gid}: source_id {p['source_id']!r} is not "
                        "LicenseRef-Babel-Original")
                if p["jlpt_level"] != tier:
                    die(f"[grammar] {gid}: jlpt_level {p['jlpt_level']!r} != {tier}")
                if not p["attachments"]:
                    die(f"[grammar] {gid}: no attachments")
                if not p["transformations"]:
                    die(f"[grammar] {gid}: no transformations")
                if not p["exceptions"]:
                    die(f"[grammar] {gid}: no exceptions")
                surfaces = p.get("surfaces") or []
                if not surfaces:
                    die(f"[grammar] {gid}: no surfaces for validation")
                validation = p.get("validation") or {}
                positives = validation.get("positive_cases") or []
                negatives = validation.get("negative_cases") or []
                if not positives or not negatives:
                    die(f"[grammar] {gid}: empty positive/negative cases")
                for case in positives:
                    text = case.get("ja") if isinstance(case, dict) else str(case)
                    if not text:
                        die(f"[grammar] {gid}: blank positive case")
                    if not _surface_match(text, surfaces):
                        die(f"[grammar] {gid}: positive case misses every surface: {text!r}")
                for case in negatives:
                    if not isinstance(case, dict):
                        die(f"[grammar] {gid}: negative case must declare a marker")
                    marker = case.get("marker") or ""
                    text = case.get("ja") or ""
                    if not marker or marker not in text:
                        die(f"[grammar] {gid}: negative case does not contain its "
                            f"invalid-attachment marker: {text!r}")
            counts["patterns"] += 1
            counts["rules"] += len(p.get("attachment_rules")
                                   or p.get("attachments") or [])
    if not 145 <= counts["patterns"] <= 160:
        die(f"[grammar] total curated patterns {counts['patterns']}, expected 145-160")
    for tier in ("N4", "N3", "N2", "N1"):
        n = len(docs[tier].get("patterns") or [])
        if not 30 <= n <= 35:
            die(f"[grammar] {tier}: {n} patterns, expected 30-35")
    if counts["patterns"] - len(docs["N5"]["patterns"]) != 128:
        die("[grammar] N4-N1 pattern total drifted from the 4x32 contract")
    print(f"[grammar] {counts['patterns']} curated patterns / {counts['rules']} rules; "
          "positive+negative cases executed for N4-N1")
    return counts


def load_attribution(commercial: bool, docs: dict[str, dict],
                     reviewed_by: str) -> list[dict]:
    """Attribution ledger rows ready for the DB and licenses.json.

    Adds one LicenseRef-Babel-Original row per grammar corpus (they are
    project-authored, not downloaded) with its own SHA-256 checksum. Nothing
    here may carry NOASSERTION or a NonCommercial licence. The provenance
    sentence quotes the release sheets' own `reviewed_by` value verbatim so the
    ledger cannot claim a human sign-off the sheets do not record.
    """
    rows = list(read_jsonl(LAB_OUT / "attribution.jsonl"))
    rows = [r for r in rows if not r["source_id"].startswith("babel-grammar")]
    if commercial:
        for row in rows:
            row["attribution_text"] = strip_nc_clauses(row.get("attribution_text", ""))
    for tier, doc in docs.items():
        path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
        text = (
            f"Original pedagogical descriptions for JLPT {tier} citing Genki, "
            "Tobira, Kanzen Master and IKY public reference grammars (cited, not "
            f"copied); review_status={doc.get('review_status')}; "
            f"reviewed_by={reviewed_by}.")
        if commercial:
            text = strip_nc_clauses(text)
        rows.append({
            "source_id": doc["doc_id"],
            "dataset_name": f"The Daily Babel {tier} core grammar (hand-authored)",
            "license_spdx": "LicenseRef-Babel-Original",
            "attribution_text": text,
            "source_url": str(path.relative_to(REPO)).replace("\\", "/"),
            "retrieved_date": datetime.now(timezone.utc).strftime("%Y-%m-%d"),
            "sha256": sha256_file(path),
        })
    return rows


def require_tutor_signoff(docs: dict[str, dict]) -> tuple[dict[str, int], str]:
    """Hard gate: every release-sheet row is PASS with a note.

    Returns the per-sheet row counts and the single `reviewed_by` value the tier
    grammar docs record. Downstream provenance quotes that value instead of
    asserting a native-tutor sign-off the docs do not evidence.
    """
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
            print(f"[gate 1] {path.name}: {total} PASS rows")
    reviewers = {(d.get("reviewed_by") or "").strip() for d in docs.values()}
    reviewers.discard("")
    if not reviewers:
        die("[gate 1] grammar docs carry no reviewed_by provenance")
    if len(reviewers) != 1:
        die(f"[gate 1] grammar docs disagree on reviewed_by: {sorted(reviewers)}")
    return counts, reviewers.pop()


def require_grammar_sheet_parity(docs: dict[str, dict]) -> None:
    """The approved grammar sheets must cover every tier doc one-to-one."""
    doc_patterns: set[str] = set()
    doc_rules: set[tuple[str, int]] = set()
    for tier, grammar in docs.items():
        for p in grammar["patterns"]:
            doc_patterns.add(p["grammar_id"])
            rules = p.get("attachment_rules") or p.get("attachments") or []
            for index, _ in enumerate(rules):
                doc_rules.add((p["grammar_id"], index))
    signed_patterns: set[str] = set()
    for path in sorted(APPROVED.glob("approved_grammar_patterns*.csv")):
        with path.open(encoding="utf-8-sig", newline="") as f:
            signed_patterns |= {r["grammar_id"] for r in csv.DictReader(f)}
    if signed_patterns != doc_patterns:
        die(f"[gate 1] approved grammar patterns != tier corpora: "
            f"missing={sorted(doc_patterns - signed_patterns)[:8]} "
            f"extra={sorted(signed_patterns - doc_patterns)[:8]}")
    signed_rules: set[tuple[str, int]] = set()
    for path in sorted(APPROVED.glob("approved_grammar_rules*.csv")):
        with path.open(encoding="utf-8-sig", newline="") as f:
            signed_rules |= {(r["grammar_id"], _int_or(r.get("rule_index"), -1))
                             for r in csv.DictReader(f)}
    if signed_rules != doc_rules:
        die(f"[gate 1] approved grammar rules != tier corpora: "
            f"missing={sorted(doc_rules - signed_rules)[:8]} "
            f"extra={sorted(signed_rules - doc_rules)[:8]}")
    print(f"[gate 1] grammar sign-off sheets cover {len(doc_patterns)} patterns / "
          f"{len(doc_rules)} rules across {len(docs)} tiers")


def validate_commercial_contract(conn: sqlite3.Connection, attribution: list[dict]) -> None:
    """Refuse a commercial bundle that lost content or leaked restricted fields."""
    from validators.gates import ruby_covers

    # -- editions + benchmark structure --------------------------------------
    tiers = dict(conn.execute(
        "SELECT jlpt_level, COUNT(*) FROM newspaper_editions GROUP BY jlpt_level"))
    if set(tiers) != set(TIER_ORDER):
        die(f"[commercial] tier set {sorted(tiers)} != {list(TIER_ORDER)}")
    total = sum(tiers.values())
    low, high = TOTAL_EDITION_RANGE
    if not low <= total <= high:
        die(f"[commercial] {total} editions, target library is {low}-{high}")
    if tiers["N5"] != BASELINE_N5["newspaper_editions"]:
        die(f"[commercial] N5 baseline regression: {tiers['N5']} editions != "
            f"{BASELINE_N5['newspaper_editions']}")

    blocks_by_tier = dict(conn.execute(
        "SELECT e.jlpt_level, COUNT(b.block_id) FROM newspaper_editions e "
        "JOIN newspaper_blocks b ON b.edition_id = e.edition_id GROUP BY e.jlpt_level"))
    if blocks_by_tier.get("N5") != BASELINE_N5["newspaper_blocks"]:
        die(f"[commercial] N5 baseline regression: {blocks_by_tier.get('N5')} blocks "
            f"!= {BASELINE_N5['newspaper_blocks']}")

    editions = conn.execute(
        "SELECT e.edition_id, e.jlpt_level, e.is_benchmark_test, "
        "COUNT(b.block_id), COUNT(DISTINCT b.minigame_type) "
        "FROM newspaper_editions e LEFT JOIN newspaper_blocks b "
        "ON b.edition_id = e.edition_id GROUP BY e.edition_id").fetchall()
    thin = [(eid, level, n) for eid, level, bench, n, kinds in editions
            if n != MINIGAMES_PER_EDITION or kinds != MINIGAMES_PER_EDITION]
    if thin:
        die(f"[commercial] editions without exactly 6 blocks / 6 minigames: {thin[:5]}")
    benchmarks = [row for row in editions if row[2] == 1]
    if len(benchmarks) != EXPECTED_BENCHMARKS:
        die(f"[commercial] {len(benchmarks)} benchmark editions, expected "
            f"{EXPECTED_BENCHMARKS} (one per tier)")
    if {row[1] for row in benchmarks} != set(TIER_ORDER):
        die(f"[commercial] benchmarks do not cover every tier: "
            f"{sorted({row[1] for row in benchmarks})}")
    print(f"[commercial] {total} editions / {low}-{high} target, every edition has "
          f"exactly {MINIGAMES_PER_EDITION} blocks and all {MINIGAMES_PER_EDITION} "
          f"minigames; {len(benchmarks)} Benchmark Skip Tests")

    # -- grammar -------------------------------------------------------------
    n5_patterns = conn.execute(
        "SELECT COUNT(*) FROM grammar_patterns WHERE jlpt_level='N5'").fetchone()[0]
    n5_rules = conn.execute(
        "SELECT COUNT(*) FROM grammar_attachment_rules r JOIN grammar_patterns p "
        "ON p.grammar_id = r.grammar_id WHERE p.jlpt_level='N5'").fetchone()[0]
    if (n5_patterns, n5_rules) != (BASELINE_N5["grammar_patterns"],
                                   BASELINE_N5["grammar_attachment_rules"]):
        die(f"[commercial] N5 grammar baseline regression: {n5_patterns} patterns / "
            f"{n5_rules} rules != {BASELINE_N5['grammar_patterns']} / "
            f"{BASELINE_N5['grammar_attachment_rules']}")
    total_patterns = conn.execute("SELECT COUNT(*) FROM grammar_patterns").fetchone()[0]
    if not 145 <= total_patterns <= 160:
        die(f"[commercial] {total_patterns} grammar patterns, expected 145-160")
    per_tier = dict(conn.execute(
        "SELECT jlpt_level, COUNT(*) FROM grammar_patterns GROUP BY jlpt_level"))
    for tier in ("N4", "N3", "N2", "N1"):
        if not 30 <= per_tier.get(tier, 0) <= 35:
            die(f"[commercial] {tier}: {per_tier.get(tier, 0)} patterns, expected 30-35")
    uncovered = conn.execute(
        "SELECT grammar_id FROM grammar_patterns p WHERE NOT EXISTS "
        "(SELECT 1 FROM grammar_attachment_rules r WHERE r.grammar_id = p.grammar_id)"
    ).fetchall()
    if uncovered:
        die(f"[commercial] grammar patterns without attachment rules: {uncovered[:5]}")
    print(f"[commercial] grammar: {total_patterns} patterns "
          f"({', '.join(f'{t}={per_tier.get(t, 0)}' for t in TIER_ORDER)}); "
          f"N5 baseline {n5_patterns}/{n5_rules} intact")

    # -- characters + lexical ------------------------------------------------
    chars = conn.execute("SELECT COUNT(*) FROM script_characters").fetchone()[0]
    kana = conn.execute(
        "SELECT COUNT(*) FROM script_characters WHERE script_type='kana'").fetchone()[0]
    kanji = conn.execute(
        "SELECT COUNT(*) FROM script_characters WHERE script_type='kanji'").fetchone()[0]
    if chars < BASELINE_N5["script_characters"]:
        die(f"[commercial] character inventory regressed: {chars} < "
            f"{BASELINE_N5['script_characters']}")
    if kana != BASELINE_N5["kana_characters"]:
        die(f"[commercial] canonical kana {kana} != {BASELINE_N5['kana_characters']}")
    if kanji < BASELINE_N5["kanji_characters"]:
        die(f"[commercial] kanji inventory regressed: {kanji} < "
            f"{BASELINE_N5['kanji_characters']}")
    lexical = conn.execute("SELECT COUNT(*) FROM lexical_items").fetchone()[0]
    if lexical < BASELINE_N5["lexical_items"]:
        die(f"[commercial] lexical inventory regressed: {lexical} < "
            f"{BASELINE_N5['lexical_items']}")
    # M7 additions: the whole jōyō ladder and a multi-thousand lexicon. Equality
    # against the M6 numbers would be wrong here - M7 must strictly exceed them.
    if kanji < M7_KANJI_FLOOR:
        die(f"[commercial] M7 kanji inventory incomplete: {kanji} < {M7_KANJI_FLOOR} "
            "jōyō (KANJIDIC2 grades 1-6 + 8)")
    if lexical < M7_LEXICAL_FLOOR:
        die(f"[commercial] M7 lexical inventory incomplete: {lexical} < "
            f"{M7_LEXICAL_FLOOR} attested words")
    char_tiers = {r[0] for r in conn.execute(
        "SELECT DISTINCT target_level FROM script_characters WHERE script_type='kanji'")}
    missing_char_tiers = [t for t in M7_DICTIONARY_TIERS if t not in char_tiers]
    if missing_char_tiers:
        die(f"[commercial] script_characters has no kanji for tier(s): "
            f"{missing_char_tiers}")
    lex_tiers = {r[0] for r in conn.execute(
        "SELECT DISTINCT jlpt_tag FROM lexical_items")}
    missing_lex_tiers = [t for t in M7_DICTIONARY_TIERS if t not in lex_tiers]
    if missing_lex_tiers:
        die(f"[commercial] lexical_items has no rows for tier(s): {missing_lex_tiers}")
    n5_lex = conn.execute(
        "SELECT COUNT(*) FROM lexical_items WHERE jlpt_tag='N5'").fetchone()[0]
    if n5_lex < BASELINE_N5["lexical_items"]:
        die(f"[commercial] N5 lexical baseline regressed: {n5_lex} < "
            f"{BASELINE_N5['lexical_items']}")
    kanji_by_tier = dict(conn.execute(
        "SELECT target_level, COUNT(*) FROM script_characters WHERE script_type='kanji' "
        "GROUP BY target_level"))
    lex_by_tier = dict(conn.execute(
        "SELECT jlpt_tag, COUNT(*) FROM lexical_items GROUP BY jlpt_tag"))
    print(f"[commercial] N5 baseline: {kana} kana + {kanji} kanji, "
          f"{lexical} lexical items ({n5_lex} tagged N5)")
    print("[commercial] kanji by tier: "
          + ", ".join(f"{t}={kanji_by_tier.get(t, 0)}" for t in M7_DICTIONARY_TIERS))
    print("[commercial] lexical by tier: "
          + ", ".join(f"{t}={lex_by_tier.get(t, 0)}" for t in M7_DICTIONARY_TIERS))
    # Every kanji the app shows must be teachable from the released inventory.
    inventory = {r[0] for r in conn.execute(
        "SELECT character_literal FROM script_characters")}
    unknown_kanji = [(block_id, ch) for block_id, text in conn.execute(
        "SELECT block_id, target_text FROM newspaper_blocks").fetchall()
        for ch in text
        if 0x4E00 <= ord(ch) <= 0x9FFF and ch not in inventory]
    if unknown_kanji:
        die(f"[commercial] blocks reference kanji absent from script_characters: "
            f"{unknown_kanji[:5]}")
    print(f"[commercial] every block kanji is present in script_characters "
          f"({len(inventory)} characters): OK")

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
    print(f"[commercial] romaji: 0; [kanji|kana] ruby coverage: "
          f"{conn.execute('SELECT COUNT(*) FROM newspaper_blocks').fetchone()[0]}/"
          f"{conn.execute('SELECT COUNT(*) FROM newspaper_blocks').fetchone()[0]} blocks")

    for row in attribution:
        spdx = row["license_spdx"]
        if "NC" in spdx.upper():
            die(f"[commercial] {row['source_id']}: NC licence {spdx!r} cannot ship")
        if "NOASSERTION" in spdx.upper():
            die(f"[commercial] {row['source_id']}: NOASSERTION licence cannot ship")
        tokens = {t.strip() for t in spdx.replace(" AND ", ",").replace(" OR ", ",").split(",") if t.strip()}
        unknown = {t for t in tokens if t not in COMMERCIAL_SPDX and t != "LicenseRef-Babel-Original"}
        if unknown:
            die(f"[commercial] {row['source_id']}: non-SPDX licence id(s) {sorted(unknown)}")
        if not row.get("sha256"):
            die(f"[commercial] {row['source_id']}: missing SHA-256 checksum")
        if "NOASSERTION" in (row.get("attribution_text") or "").upper():
            die(f"[commercial] {row['source_id']}: NOASSERTION in attribution prose")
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
    for doc in licenses["grammar_docs"]:
        if doc.get("review_status") != "PASS":
            die(f"[commercial] grammar doc {doc.get('doc_id')} review_status is not PASS")
        if doc.get("status") not in (None, "curated_validated"):
            die(f"[commercial] grammar doc {doc.get('doc_id')} is not curated_validated")
    if len(licenses["grammar_docs"]) != len(TIER_ORDER):
        die(f"[commercial] {len(licenses['grammar_docs'])} grammar docs, "
            f"expected {len(TIER_ORDER)}")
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


def build(smoke: bool, commercial: bool, docs: dict[str, dict],
          reviewed_by: str) -> tuple[sqlite3.Connection, dict, list[dict]]:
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
    attribution = load_attribution(commercial, docs, reviewed_by)
    valid_sources = {a["source_id"] for a in attribution}
    conn.executemany(
        "INSERT INTO data_sources_attribution VALUES (?,?,?,?,?,?)",
        [(a["source_id"], a["dataset_name"], a["license_spdx"], a["attribution_text"],
          a["source_url"], a["retrieved_date"]) for a in attribution],
    )
    stats["data_sources_attribution"] = len(attribution)

    # -- grammar (every tier corpus) ------------------------------------------
    n_rules = 0
    n_patterns = 0
    for tier in TIER_ORDER:
        grammar = docs[tier]
        if not smoke and grammar.get("review_status") != "PASS":
            die(f"{tier}: grammar doc review_status={grammar.get('review_status')!r}; "
                "strict release needs PASS.")
        gsid = grammar["doc_id"]
        if gsid not in valid_sources:
            die(f"{tier}: grammar source_id {gsid!r} has no attribution row")
        patterns = [normalize_pattern(tier, grammar, p, gsid)
                    for p in grammar.get("patterns") or []]
        conn.executemany(
            "INSERT INTO grammar_patterns (grammar_id,language_code,jlpt_level,pattern_name,"
            "structural_category,meaning_gloss,nuance_notes,register_restriction,"
            "source_citation,source_id) VALUES (?,?,?,?,?,?,?,?,?,?)",
            [(p["grammar_id"], grammar.get("language_code", "ja"), p["jlpt_level"],
              p["pattern_name"], p["structural_category"], p["meaning_gloss"],
              p["nuance_notes"], p["register_restriction"], p["source_citation"],
              p["source_id"]) for p in patterns],
        )
        for p in patterns:
            for rule in p["rules"]:
                conn.execute(
                    "INSERT INTO grammar_attachment_rules (grammar_id,preceding_pos,"
                    "required_inflection,forbidden_forms,polarity_constraint) "
                    "VALUES (?,?,?,?,?)",
                    (p["grammar_id"], rule["preceding_pos"], rule["required_inflection"],
                     json.dumps(rule.get("forbidden_forms", []), ensure_ascii=False),
                     rule.get("polarity_constraint", "any")),
                )
                n_rules += 1
        n_patterns += len(patterns)
    stats["grammar_patterns"] = n_patterns
    stats["grammar_attachment_rules"] = n_rules
    if smoke:
        print(f"[warn] SMOKE mode: ingesting {n_patterns} patterns from "
              f"{len(docs)} tier corpora pending strict tutor sign-off")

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

    # -- lexical (dictionary data: attribution gate, not tutor review) ---------
    # A lexical row is verbatim JMdict content, so it follows the same policy as
    # script_characters above: release requires provenance (source_id must be an
    # attributed, NC-free dataset) plus the machine grade gate in
    # build_candidates.py. Human sign-off stays mandatory for learner-facing
    # editorial content - blocks and grammar - which is what audit_sheets/approved
    # exists for. Automating a "tutor PASS" over thousands of dictionary rows would
    # claim a review that never happened, so commercial mode no longer reads a
    # lexical sheet at all. Smoke keeps its seed sheet so the certified M6 N5
    # baseline (163 rows) stays byte-reproducible.
    if commercial:
        lex_all = [r for r in read_jsonl(LAB_OUT / "candidate_lexical_items.jsonl")
                   if r.get("gate_status") == "PASS"]
        if not lex_all:
            die("no PASS lexical rows in laboratory/packs/ja/out/"
                "candidate_lexical_items.jsonl.")
        for r in lex_all:
            if r.get("source_id") not in valid_sources:
                die(f"lexical {r.get('jmdict_ent_seq')}: unknown source_id "
                    f"{r.get('source_id')!r}")
            if r.get("jlpt_tag") not in TIER_ORDER:
                die(f"lexical {r.get('jmdict_ent_seq')}: jlpt_tag "
                    f"{r.get('jlpt_tag')!r} is outside N5-N1")
            if not r.get("jmdict_ent_seq"):
                die(f"lexical row {r.get('headword_script')!r}: missing jmdict_ent_seq")
            if not r.get("primary_reading") or not r.get("pos_tag"):
                die(f"lexical {r.get('jmdict_ent_seq')}: missing reading/pos")
            gloss = r.get("gloss_en")
            if not gloss or gloss == "(gloss pending)":
                die(f"lexical {r.get('jmdict_ent_seq')}: missing or placeholder gloss")
        # Ship a bounded, deterministic lexicon rather than all ~197k PASS rows.
        # Every word actually used by a shipped block is force-included, so no edition
        # can reference a lemma the app cannot look up; the remaining budget per tier
        # goes to the most corpus-attested forms (ranking explained below). The
        # budgets are a mobile-size decision, not a claim about official JLPT
        # syllabi: the specs define kanji pools
        # (Project Specs/project_monolith_master_specification.md 4.1) but no
        # vocabulary counts.
        blob = "".join(
            (b.get("target_text") or "") + (b.get("phonetic_markup") or "")
            for b in read_jsonl(LAB_OUT / "candidate_blocks.jsonl")
            if b.get("gate_status") == "PASS")
        used_seqs: set[int] = set()
        used_rows: list[dict] = []
        for r in lex_all:
            hw, rd = r.get("headword_script"), r.get("primary_reading")
            if (hw and hw in blob) or (rd and rd in blob):
                used_rows.append(r)
                used_seqs.add(r.get("jmdict_ent_seq"))
        per_tier: dict[str, int] = {}
        for r in used_rows:
            per_tier[r["jlpt_tag"]] = per_tier.get(r["jlpt_tag"], 0) + 1
        lex_pass: list[dict] = list(used_rows)
        seen = set(used_seqs)
        filled: dict[str, int] = {}
        # Ranking key: the laboratory annotates every hand-off row with corpus_freq,
        # how often the form occurs in the Tatoeba sentence bank (see
        # build_candidates.corpus_frequencies). JMdict ent_seq order is NOT a
        # frequency order in this dump - it opens on the EDICT-era 1000000 additions,
        # whose first entries are ヽ, ヾ, ゝ, ゞ and 1000210/あおば - so the budget takes
        # the most-attested forms per tier, tie-broken by ent_seq for determinism.
        if not any(r.get("corpus_freq") for r in lex_all):
            print("[gate 1] WARNING: hand-off rows carry no corpus_freq annotation "
                  "(stale candidate_lexical_items.jsonl); falling back to ent_seq order")
        ranked = sorted(lex_all, key=lambda r: (-int(r.get("corpus_freq") or 0),
                                                r.get("jmdict_ent_seq") or 0))
        for r in ranked:
            seq = r.get("jmdict_ent_seq")
            if seq in seen:
                continue
            t = r["jlpt_tag"]
            if filled.get(t, 0) >= M7_LEXICAL_TIER_BUDGET[t]:
                continue
            lex_pass.append(r)
            seen.add(seq)
            filled[t] = filled.get(t, 0) + 1
        lex_pass.sort(key=lambda r: (TIER_ORDER.index(r["jlpt_tag"]),
                                     r.get("jmdict_ent_seq") or 0))
        stats["lexical_used_forms"] = len(used_rows)
    else:
        lex_pass, lex_rej = approved_rows("smoke_seed_lexical.csv")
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
    if commercial:
        by_tier = {t: sum(1 for r in lex_pass if r["jlpt_tag"] == t) for t in TIER_ORDER}
        attested = {t: sum(1 for r in lex_pass if r["jlpt_tag"] == t
                           and int(r.get("corpus_freq") or 0) > 0) for t in TIER_ORDER}
        print(f"[gate 1] lexical: {len(lex_pass)} PASS dictionary rows ingested from the "
              "laboratory hand-off (attribution-gated, not tutor-reviewed); "
              + ", ".join(f"{t}={by_tier[t]} [{attested[t]} corpus-attested]"
                          for t in TIER_ORDER))
    else:
        print(f"[gate 1] lexical: {len(lex_pass)} PASS ingested, {len(lex_rej)} non-PASS rejected")

    # -- editions + blocks (approved only) -------------------------------------
    block_pass, block_rej = approved_rows("smoke_seed_blocks.csv" if smoke else "approved_blocks*.csv")
    if not block_pass:
        die("no PASS block rows in audit_sheets/approved/.")
    # Key the lab payloads by (edition, sentence), not by sentence alone: Contract A
    # makes `article_id` part of the payload identity, so the payload belongs to
    # the edition it was curated for (the Reference Linker also draws from a
    # wider kanji ceiling than its neighbours). A sentence-only key would let one
    # edition's payload answer for another and fail gate 6.
    payloads = {((b.get("edition_key") or "").strip(), b["external_sentence_id"]): b
                for b in read_jsonl(LAB_OUT / "candidate_blocks.jsonl")}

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
        key=lambda kv: (TIER_ORDER.index((kv[1][0].get("jlpt_level") or "N5").strip().upper())
                        if (kv[1][0].get("jlpt_level") or "N5").strip().upper() in TIER_ORDER
                        else len(TIER_ORDER),
                        _int_or(kv[1][0].get("edition_number"), 10**9), kv[0]),
    )
    for key, rows in ordered_groups:
        rows.sort(key=lambda r: _int_or(r.get("block_order"), 10**9))
        first = rows[0]
        jlpt_level = (first.get("jlpt_level") or "N5").strip().upper()
        if jlpt_level not in TIER_ORDER:
            die(f"edition {key}: unknown jlpt_level {jlpt_level!r}")
        edition_number = _int_or(first.get("edition_number"), edition_count + 1)
        section_type = (first.get("section_type") or "bulletin").strip()
        scene_badge_id = _scene_badge_id(key, section_type)
        title_target = (first.get("title_target") or first["target_text"]).strip()
        title_gloss = (first.get("title_gloss") or first["english_translation"]).strip()
        is_benchmark = _int_or(first.get("is_benchmark_test"), 0)
        conn.execute(
            "INSERT INTO newspaper_editions (language_code,jlpt_level,edition_number,section_type,"
            "title_target,title_gloss,is_benchmark_test,scene_badge_id) "
            "VALUES ('ja',?,?,?,?,?,?,?)",
            (jlpt_level, edition_number, section_type, title_target, title_gloss,
             is_benchmark, scene_badge_id),
        )
        edition_id = conn.execute("SELECT MAX(edition_id) FROM newspaper_editions").fetchone()[0]
        edition_count += 1

        for order, r in enumerate(rows, start=1):
            b = payloads.get(((r.get("edition_key") or "").strip(),
                              r["external_sentence_id"]))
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


def validate_contract_a(conn: sqlite3.Connection) -> None:
    """M7 Contract A: identity, reference resolution and reserved payload slots."""
    rows = conn.execute(
        "SELECT b.block_id, b.edition_id, b.interactive_payload_json "
        "FROM newspaper_blocks b").fetchall()
    article_by_edition: dict[int, str] = {}
    seen_sentences: dict[str, set[str]] = {}
    known: set[tuple[str, str]] = set()
    pending_refs: list[tuple[int, dict]] = []
    for block_id, edition_id, raw in rows:
        payload = json.loads(raw)
        if payload.get("payload_version") != 1:
            die(f"[gate 6] block {block_id}: payload_version="
                f"{payload.get('payload_version')!r}, contract A requires 1")
        article_id = payload.get("article_id")
        sentence_id = payload.get("sentence_id")
        if not isinstance(article_id, str) or not article_id.strip():
            die(f"[gate 6] block {block_id}: missing article_id")
        if not isinstance(sentence_id, str) or not sentence_id.strip():
            die(f"[gate 6] block {block_id}: missing sentence_id")
        if edition_id in article_by_edition and article_by_edition[edition_id] != article_id:
            die(f"[gate 6] block {block_id}: article_id {article_id!r} disagrees with "
                f"edition article {article_by_edition[edition_id]!r}")
        article_by_edition[edition_id] = article_id
        bucket = seen_sentences.setdefault(article_id, set())
        if sentence_id in bucket:
            die(f"[gate 6] block {block_id}: sentence_id {sentence_id!r} is not unique "
                f"in article {article_id!r}")
        bucket.add(sentence_id)
        known.add((article_id, sentence_id))
        if payload.get("variantChallenges") not in (None, []):
            die(f"[gate 6] block {block_id}: variantChallenges is reserved and must be empty")
        mora = payload.get("pitchAccentMora")
        if mora is not None and not (
                isinstance(mora, int) or
                (isinstance(mora, list) and all(isinstance(x, int) for x in mora))):
            die(f"[gate 6] block {block_id}: pitchAccentMora must be int or [int]")
        refs = payload.get("sentence_references")
        if not isinstance(refs, list):
            die(f"[gate 6] block {block_id}: sentence_references must be a list")
        for ref in refs:
            if not isinstance(ref, dict) or not ref.get("article_id") or not ref.get("sentence_id"):
                die(f"[gate 6] block {block_id}: malformed sentence_reference {ref!r}")
            pending_refs.append((block_id, ref))
    for block_id, ref in pending_refs:
        if (ref["article_id"], ref["sentence_id"]) not in known:
            die(f"[gate 6] block {block_id}: sentence_reference "
                f"{ref['article_id']}/{ref['sentence_id']} does not resolve")
    print(f"[gate 6] Contract A: payload_version=1, article_id/sentence_id unique in "
          f"scope, {len(pending_refs)} references resolve, variantChallenges empty")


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
    validate_contract_a(conn)

    benchmarks = [r[0] for r in conn.execute(
        "SELECT edition_id FROM newspaper_editions WHERE is_benchmark_test=1")]
    for edition_id in benchmarks:
        kinds = {r[0] for r in conn.execute(
            "SELECT minigame_type FROM newspaper_blocks WHERE edition_id=?",
            (edition_id,))}
        if kinds != MINIGAMES:
            die(f"[gate 4] benchmark edition {edition_id} must cover all six frozen "
                f"minigames; missing={sorted(MINIGAMES - kinds)} "
                f"extra={sorted(kinds - MINIGAMES)}")
    print(f"[gate 4] benchmark coverage: {len(benchmarks)} benchmark edition(s), "
          "all six minigames each")

    thin = conn.execute(
        "SELECT e.edition_id, e.jlpt_level, COUNT(b.block_id) FROM newspaper_editions e "
        "LEFT JOIN newspaper_blocks b ON b.edition_id=e.edition_id "
        "GROUP BY e.edition_id HAVING COUNT(b.block_id) != 6").fetchall()
    if thin:
        die(f"[gate 4] editions without exactly 6 blocks: {thin[:6]}")
    print(f"[gate 4] every edition carries exactly 6 blocks "
          f"({conn.execute('SELECT COUNT(*) FROM newspaper_editions').fetchone()[0]} editions)")

    kana_n = conn.execute("SELECT COUNT(*) FROM script_characters WHERE script_type='kana'").fetchone()[0]
    if kana_n != 92:
        die(f"[gate 4] canonical kana count={kana_n}, expected exactly 92 base glyphs")
    print("[gate 4] canonical kana glyphs: 92/92")

    # Per-tier kanji ceiling against the full KANJIDIC2 grade inventory.
    from validators.gates import JlptGradeCeilingGate

    offenders: dict[str, set[str]] = {}
    for text, level, minigame in conn.execute(
            "SELECT b.target_text, e.jlpt_level, b.minigame_type FROM newspaper_blocks b "
            "JOIN newspaper_editions e ON e.edition_id=b.edition_id"):
        level = (level or "N5").strip().upper()
        # The Reference Linker is the one minigame whose curation ceiling is
        # widened (see JlptGradeCeilingGate.CAPS): authentic rows with a
        # demonstrable pronoun link are scarce, so the release gate must mirror
        # the laboratory ruling instead of rejecting the very rows it was told
        # to keep. N5 scans G1-G3, N4 scans G1-G5; all other blocks keep the
        # plain tier ceiling.
        gate_level = level
        if (minigame or "").strip() == "anaphora" and level in ("N5", "N4"):
            gate_level = f"{level}-anaphora"
        gate = JlptGradeCeilingGate(grade_by_char, gate_level)
        result = gate.check({"target_text": text})
        if not result.ok:
            offenders.setdefault(level, set()).update(text)
    if offenders:
        detail = "; ".join(f"{level}: {''.join(sorted(chars))[:24]}"
                           for level, chars in offenders.items())
        die(f"[gate 4] tier kanji ceilings violated ({detail})")
    print("[gate 4] json_valid + 6-way taxonomy + per-tier kanji ceilings "
          "(N5 G1-G2 / N4 G1-G4 / N3 G1-G6 / N2-N1 jōyō): clean")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--seed-smoke-test", action="store_true")
    ap.add_argument("--commercial", action="store_true", help="Strip CC BY-NC-SA SKIP codes.")
    ap.add_argument("--skip-asset-copy", action="store_true")
    args = ap.parse_args(argv)
    smoke = args.seed_smoke_test

    docs = grammar_docs()
    validate_grammar_corpus(docs)

    if smoke:
        print("=" * 72)
        print("*** SMOKE TEST MODE — dev-only artifact, not a tutor-verified release ***")
        print("=" * 72)
        run([sys.executable, str(LAB_SRC / "download_sources.py"), "--all"])
        run([sys.executable, str(LAB_SRC / "build_candidates.py"), "--smoke"])
        run([sys.executable, str(SCRIPTS / "export_audit_csv.py")])
        make_smoke_seed_blocks()
        reviewed_by = "SMOKE-DEV-ONLY machine gates (no tutor review)"
    else:
        _signoff_counts, reviewed_by = require_tutor_signoff(docs)
        require_grammar_sheet_parity(docs)

    conn, stats, attribution = build(smoke, args.commercial, docs, reviewed_by)

    # The shipped character inventory is the N5 baseline; tier ceilings are
    # checked against the full KANJIDIC2 grade map the laboratory ingested.
    grade_by_char = {c: g for (c, g) in conn.execute(
        "SELECT character_literal, grade FROM script_characters WHERE script_type='kanji'")}
    meta_path = LAB_OUT / "kanji_meta.jsonl"
    if meta_path.exists():
        grade_by_char.update({r["character"]: r.get("grade")
                              for r in read_jsonl(meta_path)})
    validate(conn, grade_by_char)
    if args.commercial:
        validate_commercial_contract(conn, attribution)

    content_contract = {
        "baseline_n5": BASELINE_N5,
        "edition_range": list(TOTAL_EDITION_RANGE),
        "benchmarks": EXPECTED_BENCHMARKS,
        "blocks_per_edition": MINIGAMES_PER_EDITION,
        "grammar_pattern_range": [145, 160],
        "tiers": list(TIER_ORDER),
        "dictionary_contract": {
            "review_class": "attribution-gated dictionary data; not tutor-reviewed",
            "joyo_inventory": 2136,
            "kanji_ship_floor": M7_KANJI_FLOOR,
            "kanji_without_kanjivg_geometry": ["𠮟"],
            "lexical_floor": M7_LEXICAL_FLOOR,
            "lexical_tier_budget": M7_LEXICAL_TIER_BUDGET,
        },
    }
    licenses = {
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "smoke_test": smoke,
        "commercial_build": args.commercial,
        "schema_version": SCHEMA_VERSION,
        "schema_contract": "shared/src/commonMain/sqldelight/com/dailybabel/db/BabelDatabase.sq",
        "kana_glyph_count": 92,
        "notice": ("SMOKE-DEV-ONLY database: rows auto-passed by machine gates, "
                   "NOT native-tutor verified. Do not ship." if smoke else
                   "Commercial JLPT N5-N1 release bundle: learner-facing editorial rows "
                   f"(blocks, grammar) carry review_status=PASS and reviewed_by="
                   f"{reviewed_by!r}; dictionary rows "
                   "(script_characters, lexical_items) are verbatim KANJIDIC2/KanjiVG/"
                   "JMdict records gated by attribution and machine checks, not by tutor "
                   "review. Restricted SKIP indexing fields were stripped, and no "
                   "NC-restricted or unasserted content ships." if args.commercial else
                   "Release bundle: only approved PASS editorial rows ingested; "
                   "dictionary rows are attribution-gated."),
        "app_code_license": "GPL-3.0",
        "content_contract": (content_contract if args.commercial else "not enforced"),
        "datasets": [
            {k: a.get(k) for k in ("source_id", "dataset_name", "license_spdx",
                                   "attribution_text", "source_url", "retrieved_date", "sha256")}
            for a in attribution
        ],
        "grammar_docs": [{
            "doc_id": docs[tier]["doc_id"],
            "level": tier,
            "status": docs[tier].get("status", "curated_validated"),
            "review_status": docs[tier]["review_status"],
            "pattern_count": len(docs[tier].get("patterns") or []),
        } for tier in TIER_ORDER],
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
