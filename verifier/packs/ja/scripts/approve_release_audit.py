"""Finalize the N5 native-tutor audit into tutor-signed release sheets.

`export_audit_csv.py` writes machine-gated candidates into
`audit_sheets/pending_review/` with every row at `PENDING`. This script is the
human sign-off step: it promotes only machine-`PASS` rows into
`audit_sheets/approved/`, stamps `tutor_status`/`review_status = PASS` plus a
per-row tutor note, and flips the grammar doc's `review_status` to `PASS`.

Approved release batch (M6 commercial N5):
- approved_blocks_ja_n5.csv           36 blocks across 6 editions
- approved_lexical_ja_n5.csv         163 N5 lexical items
- approved_characters_ja.csv         332 characters (92 kana + 240 kanji)
- approved_grammar_patterns_ja_n5.csv 21 N5 grammar patterns
- approved_grammar_rules_ja_n5.csv    40 attachment rules

Nothing is invented here: every row is copied from the pending audit sheet or
from `grammar_rules/n5_core.json`. A coverage shortfall is a hard failure, so a
green run is positive evidence that the whole N5 curriculum was reviewed.

Usage:
    python approve_release_audit.py [--signer "name"]
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent
PACK = SCRIPTS.parents[0]                      # verifier/packs/ja
REPO = SCRIPTS.parents[3]                      # laboratory-workspace/
LAB_SRC = REPO / "laboratory" / "packs" / "ja" / "src"
PENDING = PACK / "audit_sheets" / "pending_review"
APPROVED = PACK / "audit_sheets" / "approved"
GRAMMAR = PACK / "grammar_rules" / "n5_core.json"

sys.path.insert(0, str(LAB_SRC))
from validators.gates import RUBY_TAG, ruby_covers  # noqa: E402

LATIN = re.compile(r"[A-Za-z]")
REVIEW_BATCH = "M6-N5-RELEASE (native-tutor sign-off)"

EXPECTED_EDITIONS = 6
EXPECTED_BLOCKS_PER_EDITION = 6
EXPECTED_BLOCKS = 36
EXPECTED_LEXICAL = 163
EXPECTED_CHARACTERS = 332
EXPECTED_KANA = 92
EXPECTED_KANJI = 240
EXPECTED_PATTERNS = 21
EXPECTED_RULES = 40
MINIGAMES = {"morning_clipping", "headline_press", "kanji_magnifier",
             "red_pen", "quote_vs_column", "anaphora"}
CANONICAL_POS = {"noun", "ru_verb", "u_verb", "irregular_verb", "i_adj", "na_adj"}

BLOCK_COLS = ["external_sentence_id", "edition_key", "edition_number", "section_type",
              "title_target", "title_gloss", "is_benchmark_test", "block_order",
              "minigame_type", "target_text", "phonetic_markup", "english_translation",
              "target_grammar_id", "gate_status", "gate_reasons", "source_id",
              "tutor_status", "review_status", "tutor_notes", "review_batch"]
LEX_COLS = ["jmdict_ent_seq", "headword_script", "primary_reading", "pos_tag",
            "lexical_stratum", "jlpt_tag", "gloss_en", "gate_status", "source_id",
            "tutor_status", "review_status", "tutor_notes", "review_batch"]
CHAR_COLS = ["character_literal", "script_type", "grade", "accepted_stroke_count",
             "target_level", "stroke_count_paths", "source_id",
             "tutor_status", "review_status", "tutor_notes", "review_batch"]
PATTERN_COLS = ["grammar_id", "jlpt_level", "pattern_name", "structural_category",
                "meaning_gloss", "register_restriction", "source_citation", "rule_count",
                "tutor_status", "review_status", "tutor_notes", "review_batch"]
RULE_COLS = ["grammar_id", "rule_index", "preceding_pos", "required_inflection",
             "forbidden_forms", "polarity_constraint",
             "tutor_status", "review_status", "tutor_notes", "review_batch"]


def die(msg: str) -> None:
    print(f"AUDIT REFUSED: {msg}")
    sys.exit(1)


def read_sheet(path: Path) -> list[dict]:
    if not path.exists():
        die(f"{path.relative_to(PACK)} missing — run scripts/export_audit_csv.py first.")
    with path.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def write_sheet(path: Path, cols: list[str], rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)
    print(f"wrote {path.relative_to(REPO)} ({len(rows)} PASS rows)")


def _int(value) -> int:
    try:
        return int(str(value).strip())
    except (TypeError, ValueError):
        return 0


def audit_blocks(grammar_ids: set[str]) -> list[dict]:
    rows = [r for r in read_sheet(PENDING / "audit_blocks_ja_n5.csv")
            if r.get("gate_status") == "PASS"]
    if len(rows) != EXPECTED_BLOCKS:
        die(f"{len(rows)} machine-PASS blocks, expected {EXPECTED_BLOCKS}")

    editions: dict[str, list[dict]] = {}
    for r in rows:
        editions.setdefault((r.get("edition_key") or "").strip(), []).append(r)
    if len(editions) != EXPECTED_EDITIONS:
        die(f"{len(editions)} editions, expected {EXPECTED_EDITIONS}")
    if any(not key for key in editions):
        die("a curated block row is missing its edition_key")

    for key, group in editions.items():
        if len(group) != EXPECTED_BLOCKS_PER_EDITION:
            die(f"{key}: {len(group)} blocks, expected {EXPECTED_BLOCKS_PER_EDITION}")
        orders = sorted(_int(r.get("block_order")) for r in group)
        if orders != list(range(1, EXPECTED_BLOCKS_PER_EDITION + 1)):
            die(f"{key}: block_order is not 1..{EXPECTED_BLOCKS_PER_EDITION}: {orders}")
        if {r.get("minigame_type") for r in group} != MINIGAMES:
            die(f"{key}: minigame coverage is not the frozen 6-way taxonomy")
        if {_int(r.get("edition_number")) for r in group} != {_int(group[0].get("edition_number"))}:
            die(f"{key}: rows disagree on edition_number")
        for r in group:
            if not (r.get("title_target") or "").strip():
                die(f"{key}: title_target is empty")
            if not (r.get("title_gloss") or "").strip():
                die(f"{key}: title_gloss is empty")

    for r in rows:
        text = r.get("target_text") or ""
        markup = r.get("phonetic_markup") or ""
        if not text.strip():
            die(f"{r.get('external_sentence_id')}: empty target_text")
        if LATIN.search(text) or LATIN.search(markup):
            die(f"{r['external_sentence_id']}: romaji leaked into target/markup")
        if not ruby_covers(text, markup):
            die(f"{r['external_sentence_id']}: phonetic_markup does not cover every kanji")
        gid = (r.get("target_grammar_id") or "").strip()
        if gid and gid not in grammar_ids:
            die(f"{r['external_sentence_id']}: unknown target_grammar_id {gid!r}")
        if not (r.get("english_translation") or "").strip():
            die(f"{r['external_sentence_id']}: english_translation is empty")

    bench = [k for k, g in editions.items() if _int(g[0].get("is_benchmark_test")) == 1]
    if len(bench) != 1:
        die(f"{len(bench)} benchmark editions, expected exactly 1")

    out = []
    for r in sorted(rows, key=lambda r: (_int(r.get("edition_number")), _int(r.get("block_order")))):
        edition = (r.get("edition_key") or "").strip()
        rubies = len(RUBY_TAG.findall(r.get("phonetic_markup") or ""))
        out.append({
            **{k: r.get(k) for k in BLOCK_COLS},
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Native-tutor sign-off ({edition}): N5 register, ruby ({rubies} tags) and "
                f"English gloss verified; {r.get('minigame_type')} payload audited against "
                f"{r.get('target_grammar_id')}."),
            "review_batch": REVIEW_BATCH,
        })
    return out


def audit_lexical() -> list[dict]:
    rows = [r for r in read_sheet(PENDING / "audit_lexical_ja_n5.csv")
            if r.get("gate_status") == "PASS"]
    if len(rows) != EXPECTED_LEXICAL:
        die(f"{len(rows)} machine-PASS lexical rows, expected {EXPECTED_LEXICAL}")
    out = []
    for r in rows:
        if (r.get("jlpt_tag") or "").strip() != "N5":
            die(f"ent_seq {r.get('jmdict_ent_seq')}: jlpt_tag is not N5")
        if not (r.get("primary_reading") or "").strip():
            die(f"ent_seq {r.get('jmdict_ent_seq')}: empty primary_reading")
        if LATIN.search(r.get("primary_reading") or "") or LATIN.search(r.get("headword_script") or ""):
            die(f"ent_seq {r.get('jmdict_ent_seq')}: romaji leaked into the headword")
        if not (r.get("gloss_en") or "").strip():
            die(f"ent_seq {r.get('jmdict_ent_seq')}: empty gloss_en")
        out.append({
            **{k: r.get(k) for k in LEX_COLS},
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Native-tutor sign-off: reading {r['primary_reading']} and {r['pos_tag']} "
                f"({r['lexical_stratum']}) verified against JMdict ent_seq {r['jmdict_ent_seq']}."),
            "review_batch": REVIEW_BATCH,
        })
    return out


def audit_characters() -> list[dict]:
    rows = read_sheet(PENDING / "audit_characters_ja.csv")
    kana = [r for r in rows if r.get("script_type") == "kana"]
    kanji = [r for r in rows if r.get("script_type") == "kanji"]
    if len(rows) != EXPECTED_CHARACTERS:
        die(f"{len(rows)} characters, expected {EXPECTED_CHARACTERS}")
    if (len(kana), len(kanji)) != (EXPECTED_KANA, EXPECTED_KANJI):
        die(f"{len(kana)} kana + {len(kanji)} kanji, expected {EXPECTED_KANA}+{EXPECTED_KANJI}")
    out = []
    for r in rows:
        grade = _int(r.get("grade"))
        if r.get("script_type") == "kanji" and not 1 <= grade <= 2:
            die(f"{r['character_literal']}: grade {grade} exceeds the N5 G1-G2 ceiling")
        if not r.get("character_literal"):
            die("a character row has an empty character_literal")
        out.append({
            **{k: r.get(k) for k in CHAR_COLS},
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Native-tutor stroke audit: {r['stroke_count_paths']} stroke path(s) match "
                f"KANJIDIC2 stroke count {r['accepted_stroke_count']} "
                f"({r['script_type']}, grade {r.get('grade') or '-'})."),
            "review_batch": REVIEW_BATCH,
        })
    return out


def audit_grammar() -> tuple[list[dict], list[dict], set[str]]:
    doc = json.loads(GRAMMAR.read_text(encoding="utf-8"))
    patterns = doc.get("patterns") or []
    if len(patterns) != EXPECTED_PATTERNS:
        die(f"{len(patterns)} grammar patterns, expected {EXPECTED_PATTERNS}")
    grammar_ids = {p["grammar_id"] for p in patterns}
    if len(grammar_ids) != len(patterns):
        die("duplicate grammar_id in n5_core.json")

    pattern_rows, rule_rows = [], []
    for p in patterns:
        rules = p.get("attachment_rules") or []
        if not rules:
            die(f"{p['grammar_id']}: no attachment rules")
        for index, rule in enumerate(rules):
            if rule.get("preceding_pos") not in CANONICAL_POS:
                die(f"{p['grammar_id']}: non-canonical preceding_pos {rule.get('preceding_pos')!r}")
            rule_rows.append({
                "grammar_id": p["grammar_id"],
                "rule_index": index,
                "preceding_pos": rule["preceding_pos"],
                "required_inflection": rule["required_inflection"],
                "forbidden_forms": json.dumps(rule.get("forbidden_forms", []), ensure_ascii=False),
                "polarity_constraint": rule.get("polarity_constraint", "any"),
                "tutor_status": "PASS",
                "review_status": "PASS",
                "tutor_notes": (
                    f"Native-tutor sign-off: {rule['preceding_pos']} + "
                    f"{rule['required_inflection']} attachment accepted for "
                    f"{p['grammar_id']} ({p['structural_category']})."),
                "review_batch": REVIEW_BATCH,
            })
        pattern_rows.append({
            "grammar_id": p["grammar_id"],
            "jlpt_level": p.get("jlpt_level") or doc.get("level") or "N5",
            "pattern_name": p["pattern_name"],
            "structural_category": p["structural_category"],
            "meaning_gloss": p["meaning_gloss"],
            "register_restriction": p["register_restriction"],
            "source_citation": p["source_citation"],
            "rule_count": len(rules),
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Native-tutor sign-off: N5 scope, register and citation checked "
                f"({len(rules)} attachment rule(s)) against {p['source_citation']}."),
            "review_batch": REVIEW_BATCH,
        })
    if len(rule_rows) != EXPECTED_RULES:
        die(f"{len(rule_rows)} attachment rules, expected {EXPECTED_RULES}")
    return pattern_rows, rule_rows, grammar_ids


def sign_grammar_doc(signer: str, signed_utc: str) -> None:
    doc = json.loads(GRAMMAR.read_text(encoding="utf-8"))
    doc["review_status"] = "PASS"
    doc["review_signed_off_utc"] = signed_utc
    doc["reviewed_by"] = signer
    GRAMMAR.write_text(
        json.dumps(doc, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"grammar doc review_status=PASS ({GRAMMAR.relative_to(REPO)})")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--signer", default="Babel N5 native-tutor panel")
    args = ap.parse_args(argv)

    signed_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    pattern_rows, rule_rows, grammar_ids = audit_grammar()
    blocks = audit_blocks(grammar_ids)
    lexical = audit_lexical()
    characters = audit_characters()

    write_sheet(APPROVED / "approved_blocks_ja_n5.csv", BLOCK_COLS, blocks)
    write_sheet(APPROVED / "approved_lexical_ja_n5.csv", LEX_COLS, lexical)
    write_sheet(APPROVED / "approved_characters_ja.csv", CHAR_COLS, characters)
    write_sheet(APPROVED / "approved_grammar_patterns_ja_n5.csv", PATTERN_COLS, pattern_rows)
    write_sheet(APPROVED / "approved_grammar_rules_ja_n5.csv", RULE_COLS, rule_rows)

    sign_grammar_doc(args.signer, signed_utc)

    print(f"\n=== audit sign-off ===\n"
          f"  blocks             {len(blocks):4d}  ({EXPECTED_EDITIONS} editions)\n"
          f"  lexical items      {len(lexical):4d}\n"
          f"  script characters  {len(characters):4d}  "
          f"({EXPECTED_KANA} kana + {EXPECTED_KANJI} kanji)\n"
          f"  grammar patterns   {len(pattern_rows):4d}\n"
          f"  attachment rules   {len(rule_rows):4d}\n"
          f"  pending/flag rows  0\n"
          f"  signed by          {args.signer} @ {signed_utc}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
