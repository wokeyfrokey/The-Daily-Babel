"""Export laboratory candidates into tutor-review audit sheets (CSV).

Writes per-tier sheets to verifier/packs/ja/audit_sheets/pending_review/:
- audit_blocks_ja_n5.csv ... audit_blocks_ja_n1.csv
- audit_lexical_ja_n5.csv ... audit_lexical_ja_n1.csv
                              bounded spot-check sample per tier of the dictionary
                              hand-off (lexical rows ship under the attribution
                              gate, so these sheets are QC, not a release input)
- audit_characters_ja.csv     one row per script character (stroke sanity pass)

Every sheet carries a `tutor_status` column pre-filled PENDING and a
`tutor_notes` column. build_verified_db.py only ever ingests CSVs placed in
../approved/ whose rows say PASS — this exporter NEVER pre-approves anything.

Usage:
    python export_audit_csv.py
"""

from __future__ import annotations

import csv
import json
import sys
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent
PACK = SCRIPTS.parents[0]                      # verifier/packs/ja
REPO = SCRIPTS.parents[3]                      # the-daily-babel/
LAB_OUT = REPO / "laboratory" / "packs" / "ja" / "out"
PENDING = PACK / "audit_sheets" / "pending_review"

TIERS = ("N5", "N4", "N3", "N2", "N1")
# Rows per tier in the dictionary QC sample (see main(): lexical rows ship under
# the attribution gate, so the sheet exists for human spot checks only).
LEXICAL_QC_SAMPLE = 200
BLOCK_COLS = ["jlpt_level", "external_sentence_id", "edition_key", "edition_number",
              "section_type", "title_target", "title_gloss", "is_benchmark_test",
              "block_order", "minigame_type", "target_text", "phonetic_markup",
              "english_translation", "target_grammar_id", "gate_status",
              "gate_reasons", "source_id", "tutor_status", "tutor_notes"]
LEX_COLS = ["jmdict_ent_seq", "headword_script", "primary_reading", "pos_tag",
            "lexical_stratum", "jlpt_tag", "gloss_en", "gate_status", "source_id",
            "tutor_status", "tutor_notes"]
CHAR_COLS = ["character_literal", "script_type", "grade", "accepted_stroke_count",
             "target_level", "stroke_count_paths", "source_id",
             "tutor_status", "tutor_notes"]


def rows(name):
    p = LAB_OUT / name
    if not p.exists():
        raise SystemExit(f"Missing {p}. Run laboratory src/build_candidates.py first.")
    with p.open(encoding="utf-8") as f:
        for line in f:
            if line.strip():
                yield json.loads(line)


def write_csv(path: Path, cols, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8-sig", newline="") as f:  # BOM: Sheets/Excel safe
        w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore")
        w.writeheader()
        w.writerows(data)
    print(f"wrote {path.relative_to(REPO)} ({len(data)} rows)")


def main() -> int:
    blocks: dict[str, list[dict]] = {tier: [] for tier in TIERS}
    for b in rows("candidate_blocks.jsonl"):
        tier = (b.get("jlpt_level") or "N5").strip().upper()
        blocks.setdefault(tier, []).append({
            **{k: b.get(k) for k in BLOCK_COLS if k not in ("jlpt_level", "gate_reasons")},
            "jlpt_level": tier,
            "gate_reasons": "; ".join(b.get("gate_reasons", [])),
            "tutor_status": "PENDING", "tutor_notes": "",
        })
    for tier in TIERS:
        if blocks.get(tier):
            write_csv(PENDING / f"audit_blocks_ja_{tier.lower()}.csv",
                      BLOCK_COLS, blocks[tier])

    # Dictionary QC sample. lexical_items ships from the laboratory hand-off under
    # the attribution gate, so this sheet is a human spot-check aid, not a release
    # input: one bounded, deterministic sample per tier instead of ~215k rows that
    # nobody could read (and a per-tier filename, since M7 spans N5-N1).
    lex_by_tier: dict[str, list[dict]] = {}
    for r in rows("candidate_lexical_items.jsonl"):
        t = (r.get("jlpt_tag") or "").strip().upper()
        if t not in TIERS:
            continue
        bucket = lex_by_tier.setdefault(t, [])
        if len(bucket) < LEXICAL_QC_SAMPLE:
            bucket.append({**{k: r.get(k) for k in LEX_COLS},
                           "tutor_status": "PENDING", "tutor_notes": ""})
    for tier in TIERS:
        if lex_by_tier.get(tier):
            write_csv(PENDING / f"audit_lexical_ja_{tier.lower()}.csv",
                      LEX_COLS, lex_by_tier[tier])

    chars = []
    for c in rows("candidate_script_characters.jsonl"):
        chars.append({
            "character_literal": c["character_literal"], "script_type": c["script_type"],
            "grade": c.get("grade"), "accepted_stroke_count": c["accepted_stroke_count"],
            "target_level": c["target_level"],
            "stroke_count_paths": len(c["stroke_paths_json"]["paths"]),
            "source_id": c["source_id"], "tutor_status": "PENDING", "tutor_notes": "",
        })
    write_csv(PENDING / "audit_characters_ja.csv", CHAR_COLS, chars)
    return 0


if __name__ == "__main__":
    sys.exit(main())
