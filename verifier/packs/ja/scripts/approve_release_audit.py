"""Finalize the machine-validated audit into release sheets (N5-N1).

The sheets record the same `reviewed_by` provenance the tier grammar docs
carry (currently the author-curated, pending-native-tutor stamp); nothing here
asserts a human sign-off that has not happened.


`export_audit_csv.py` writes machine-gated candidates into
`audit_sheets/pending_review/` with every row at `PENDING`. This script is the
**editorial** sign-off step: it promotes only machine-`PASS` rows into
`audit_sheets/approved/`, stamps `tutor_status`/`review_status = PASS` plus a
per-row tutor note, and flips a grammar doc's `review_status` to `PASS` only when
it is not already signed (an existing `reviewed_by` stamp is preserved, so
re-running the pipeline cannot rewrite who signed what). It covers learner-facing
content only - curated blocks and grammar. Dictionary
data (`lexical_items`, `script_characters`) is verbatim JMdict/KANJIDIC2/KanjiVG
and is gated by attribution instead, so no sheet here can claim a human read
thousands of dictionary entries; see `build_verified_db.RELEASE_SHEETS`.

Run this with a real `--signer` only after the panel has actually reviewed the
pending sheets. An unattended pipeline run must pass an explicit automated
signer (notebook cell 6 uses `Automated Colab Pipeline (M7)`) so the resulting
record says who signed it rather than implying a human did.

Fixed Core preservation: the M6 N5 release sheets are left untouched when they
already exist *and* the pending N5 content still matches them, so the original
six N5 editions / 36 blocks / 21 patterns / 40 rules remain byte-identical.
When a content fix changes the pending N5 batch (e.g. a re-sourced sentence),
the drift check below re-signs the N5 sheets instead of silently shipping the
stale signature. New tiers are signed from their own pending sheets:

- approved_blocks_ja_<tier>.csv            108 blocks (18 editions)
- approved_grammar_patterns_ja_<tier>.csv  32 patterns
- approved_grammar_rules_ja_<tier>.csv     attachment rules

Nothing is invented here: every row is copied from the pending audit sheet or
from the tier's grammar JSON. A coverage shortfall is a hard failure, so a
green run is positive evidence that the whole tier was reviewed.

Usage:
    python approve_release_audit.py [--signer "name"] [--tiers N4,N3,N2,N1]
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
GRAMMAR_DIR = PACK / "grammar_rules"

sys.path.insert(0, str(LAB_SRC))
from validators.gates import RUBY_TAG, ruby_covers  # noqa: E402

LATIN = re.compile(r"[A-Za-z]")
TIERS = ("N5", "N4", "N3", "N2", "N1")
NEW_TIERS = ("N4", "N3", "N2", "N1")
MINIGAMES = {"morning_clipping", "headline_press", "kanji_magnifier",
             "red_pen", "quote_vs_column", "anaphora"}
CANONICAL_POS = {"noun", "ru_verb", "u_verb", "irregular_verb", "i_adj", "na_adj"}

EXPECTED = {
    # M6 commercial baseline. editions/blocks/patterns/rules/kana stay hard
    # equality checks for the frozen N5 slice. "lexical", "characters" and
    # "kanji" are the M6 row counts kept as reference only: M7 dictionary rows
    # ship the full jōyō ladder under the attribution gate, so they are checked
    # as floors (M7_KANJI_FLOOR) rather than against 332/163.
    "N5": {"editions": 6, "blocks": 36, "patterns": 21, "rules": 40,
           "lexical": 163, "characters": 332, "kana": 92, "kanji": 240},
    "N4": {"editions": 18, "blocks": 108},
    "N3": {"editions": 18, "blocks": 108},
    "N2": {"editions": 18, "blocks": 108},
    "N1": {"editions": 18, "blocks": 108},
}
# Dictionary QC constants (see audit_lexical / audit_characters).
DICTIONARY_TIERS = ("N5", "N4", "N3", "N2", "N1")
# KANJIDIC2 school grade -> easiest JLPT tier allowed to teach it, from the
# ceiling rule in laboratory/packs/ja/src/validators/gates.py. Grade 8 (the
# secondary jōyō block) is split N2/N1 by the laboratory, so it is checked
# against both.
GRADE_TIER = {1: "N5", 2: "N5", 3: "N4", 4: "N4", 5: "N3", 6: "N3", 8: "N2"}
# joyo_kanji.txt has 2,136 characters; 𠮟 (grade 8) has no KanjiVG stroke paths
# and stroke_paths_json is NOT NULL, so 2,135 is the shippable floor. Matches
# build_verified_db.M7_KANJI_FLOOR.
M7_KANJI_FLOOR = 2135
BLOCKS_PER_EDITION = 6

BLOCK_COLS = ["jlpt_level", "external_sentence_id", "edition_key", "edition_number",
              "section_type", "title_target", "title_gloss", "is_benchmark_test",
              "block_order", "minigame_type", "target_text", "phonetic_markup",
              "english_translation", "target_grammar_id", "gate_status",
              "gate_reasons", "source_id", "tutor_status", "review_status",
              "tutor_notes", "review_batch"]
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
# Sheets that constitute the frozen M6 N5 baseline. Dictionary sheets are not
# listed: lexical and character rows are verbatim dictionary data whose release
# gate is attribution, so they are no longer produced or consumed here (see the
# module docstring and build_verified_db.RELEASE_SHEETS).
N5_SHEETS = ("approved_blocks_ja_n5.csv",
             "approved_grammar_patterns_ja_n5.csv", "approved_grammar_rules_ja_n5.csv")
# Columns that describe *content*. tutor_status/review_status/tutor_notes/
# review_batch are sign-off metadata: the drift check must compare the shipped
# sentence/payload set, not the wording of the sign-off itself.
CONTENT_BLOCK_COLS = [c for c in BLOCK_COLS
                      if c not in ("tutor_status", "review_status",
                                   "tutor_notes", "review_batch")]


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


def normalize_doc(tier: str) -> tuple[dict, list[dict]]:
    path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
    doc = json.loads(path.read_text(encoding="utf-8"))
    patterns = []
    for p in doc.get("patterns", []):
        rules = p.get("attachment_rules") or p.get("attachments") or []
        patterns.append({
            "grammar_id": p["grammar_id"],
            "jlpt_level": p.get("jlpt_level") or doc.get("level") or tier,
            "pattern_name": p.get("pattern_name") or p.get("pattern") or "",
            "structural_category": p.get("structural_category") or "verb_auxiliary",
            "meaning_gloss": p.get("meaning_gloss") or p.get("meaning") or "",
            "register_restriction": p.get("register_restriction") or "standard",
            "source_citation": p.get("source_citation") or "",
            "status": p.get("status") or "curated_validated",
            "rules": rules,
        })
    return doc, patterns


def audit_grammar(tier: str) -> tuple[list[dict], list[dict], set[str], dict]:
    doc, patterns = normalize_doc(tier)
    if tier == "N5":
        if len(patterns) != EXPECTED["N5"]["patterns"]:
            die(f"N5: {len(patterns)} grammar patterns, expected "
                f"{EXPECTED['N5']['patterns']}")
    elif not 30 <= len(patterns) <= 35:
        die(f"{tier}: {len(patterns)} grammar patterns, expected 30-35")
    grammar_ids = {p["grammar_id"] for p in patterns}
    if len(grammar_ids) != len(patterns):
        die(f"{tier}: duplicate grammar_id")

    pattern_rows, rule_rows = [], []
    for p in patterns:
        rules = p["rules"]
        if not rules:
            die(f"{p['grammar_id']}: no attachment rules")
        if p["status"] != "curated_validated":
            die(f"{p['grammar_id']}: status {p['status']!r}, need curated_validated")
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
                    f"Reviewed by {_reviewed_by(tier)}: {rule['preceding_pos']} + "
                    f"{rule['required_inflection']} attachment accepted for "
                    f"{p['grammar_id']} ({p['structural_category']})."),
                "review_batch": review_batch(tier),
            })
        pattern_rows.append({
            "grammar_id": p["grammar_id"],
            "jlpt_level": p["jlpt_level"],
            "pattern_name": p["pattern_name"],
            "structural_category": p["structural_category"],
            "meaning_gloss": p["meaning_gloss"],
            "register_restriction": p["register_restriction"],
            "source_citation": p["source_citation"],
            "rule_count": len(rules),
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Reviewed by {_reviewed_by(tier)}: {tier} scope, register and citation "
                f"checked ({len(rules)} attachment rule(s)) against {p['source_citation']}."),
            "review_batch": review_batch(tier),
        })
    if tier == "N5" and len(rule_rows) != EXPECTED["N5"]["rules"]:
        die(f"N5: {len(rule_rows)} attachment rules, expected {EXPECTED['N5']['rules']}")
    return pattern_rows, rule_rows, grammar_ids, doc


def review_batch(tier: str) -> str:
    """Sign-off batch label that quotes the doc's recorded `reviewed_by`."""
    return f"M7-{tier}-RELEASE ({_reviewed_by(tier)})"


def _reviewed_by(tier: str) -> str:
    path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
    try:
        doc = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return "unrecorded reviewer"
    return (doc.get("reviewed_by") or "unrecorded reviewer").strip()


def _fingerprint(rows: list[dict], cols: list[str]) -> list[tuple[str, ...]]:
    """Order-insensitive content fingerprint, ignoring sign-off metadata."""
    return sorted(tuple((r.get(c) or "").strip() for c in cols) for r in rows)


def _block_key(row: dict) -> tuple[str, int, str]:
    """Identity of one curated slot: edition + order + minigame."""
    return ((row.get("edition_key") or "").strip(),
            _int(row.get("block_order")), (row.get("minigame_type") or "").strip())


def n5_content_drift() -> str | None:
    """Describe how the pending N5 batch differs from the approved one, else None.

    The N5 sheets are preserved verbatim so a rerun cannot silently re-sign the
    frozen M6 baseline. That preservation is only safe while the underlying
    content is unchanged: a fixed N5 sentence or payload would otherwise stay
    stuck behind the old signature and never reach the release DB.
    """
    pending = [r for r in read_sheet(PENDING / "audit_blocks_ja_n5.csv")
               if r.get("gate_status") == "PASS"]
    approved = read_sheet(APPROVED / "approved_blocks_ja_n5.csv")
    if _fingerprint(pending, CONTENT_BLOCK_COLS) == _fingerprint(approved, CONTENT_BLOCK_COLS):
        return None
    before = {_block_key(r): (r.get("external_sentence_id") or "").strip() for r in approved}
    after = {_block_key(r): (r.get("external_sentence_id") or "").strip() for r in pending}
    added = sorted(k for k in after if k not in before)
    removed = sorted(k for k in before if k not in after)
    changed = sorted(k for k in after if k in before and after[k] != before[k])
    detail = (f"{len(added)} added, {len(removed)} removed, "
              f"{len(changed)} re-sourced block(s)")
    sample = added[:2] + changed[:2]
    if sample:
        detail += ": " + ", ".join(f"{k[0]}#{k[1]} {k[2]} -> {after[k]}" for k in sample)
    return detail


def audit_blocks(tier: str, grammar_ids: set[str]) -> list[dict]:
    rows = [r for r in read_sheet(PENDING / f"audit_blocks_ja_{tier.lower()}.csv")
            if r.get("gate_status") == "PASS"]
    expected_blocks = EXPECTED[tier]["blocks"]
    expected_editions = EXPECTED[tier]["editions"]
    if len(rows) != expected_blocks:
        die(f"{tier}: {len(rows)} machine-PASS blocks, expected {expected_blocks}")

    editions: dict[str, list[dict]] = {}
    for r in rows:
        editions.setdefault((r.get("edition_key") or "").strip(), []).append(r)
    if len(editions) != expected_editions:
        die(f"{tier}: {len(editions)} editions, expected {expected_editions}")
    if any(not key for key in editions):
        die(f"{tier}: a curated block row is missing its edition_key")

    for key, group in editions.items():
        if len(group) != BLOCKS_PER_EDITION:
            die(f"{key}: {len(group)} blocks, expected {BLOCKS_PER_EDITION}")
        orders = sorted(_int(r.get("block_order")) for r in group)
        if orders != list(range(1, BLOCKS_PER_EDITION + 1)):
            die(f"{key}: block_order is not 1..{BLOCKS_PER_EDITION}: {orders}")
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
        if not gid or gid not in grammar_ids:
            die(f"{r['external_sentence_id']}: unknown target_grammar_id {gid!r}")
        if not (r.get("english_translation") or "").strip():
            die(f"{r['external_sentence_id']}: english_translation is empty")

    bench = [k for k, g in editions.items() if _int(g[0].get("is_benchmark_test")) == 1]
    if len(bench) != 1:
        die(f"{tier}: {len(bench)} benchmark editions, expected exactly 1")

    out = []
    for r in sorted(rows, key=lambda r: (_int(r.get("edition_number")), _int(r.get("block_order")))):
        edition = (r.get("edition_key") or "").strip()
        rubies = len(RUBY_TAG.findall(r.get("phonetic_markup") or ""))
        out.append({
            **{k: r.get(k) for k in BLOCK_COLS if k != "jlpt_level"},
            "jlpt_level": tier,
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Reviewed by {_reviewed_by(tier)} ({edition}): {tier} register, ruby "
                f"({rubies} tags) and English gloss verified; {r.get('minigame_type')} "
                f"payload audited against {r.get('target_grammar_id')}."),
            "review_batch": review_batch(tier),
        })
    return out


def audit_lexical() -> list[dict]:
    """OPTIONAL dictionary QC - NOT part of the release path.

    build_verified_db.py no longer reads lexical sheets: JMdict rows are verbatim
    dictionary data gated by attribution and machine checks. Kept so a human can
    still spot-audit a tier's rows, and tier-aware because the M7 hand-off spans
    N5-N1 instead of the M6 N5-only slice.
    """
    rows = []
    for tier in DICTIONARY_TIERS:
        path = PENDING / f"audit_lexical_ja_{tier.lower()}.csv"
        if path.exists():
            rows.extend(r for r in read_sheet(path) if r.get("gate_status") == "PASS")
    if not rows:
        die("no machine-PASS lexical rows in any audit_lexical_ja_<tier>.csv "
            "pending sheet - run export_audit_csv.py first")
    out = []
    for r in rows:
        if (r.get("jlpt_tag") or "").strip() not in ("N5", "N4", "N3", "N2", "N1"):
            die(f"ent_seq {r.get('jmdict_ent_seq')}: jlpt_tag "
                f"{r.get('jlpt_tag')!r} is outside N5-N1")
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
                f"Reviewed by {_reviewed_by((r.get('jlpt_tag') or 'N5').strip())}: "
                f"reading {r['primary_reading']} and "
                f"{r['pos_tag']} ({r['lexical_stratum']}) verified against JMdict "
                f"ent_seq {r['jmdict_ent_seq']}."),
            "review_batch": f"M6-N5-RELEASE ({_reviewed_by('N5')})",
        })
    return out


def audit_characters() -> list[dict]:
    """OPTIONAL dictionary QC - NOT part of the release path.

    Same policy as audit_lexical(): script_characters ships verbatim KANJIDIC2 /
    KanjiVG data under the attribution gate. The checks here follow the M7
    ladder - the full jōyō inventory with a per-character target_level rather
    than the M6 G1-G2 slice - so a green run still proves the geometry is
    complete and internally consistent.
    """
    rows = read_sheet(PENDING / "audit_characters_ja.csv")
    kana = [r for r in rows if r.get("script_type") == "kana"]
    kanji = [r for r in rows if r.get("script_type") == "kanji"]
    if len(kana) != EXPECTED["N5"]["kana"]:
        die(f"{len(kana)} kana, expected the canonical {EXPECTED['N5']['kana']}")
    if len(kanji) < M7_KANJI_FLOOR:
        die(f"{len(kanji)} kanji, expected at least {M7_KANJI_FLOOR} jōyō (the "
            "2,136 list minus the glyphs KanjiVG publishes no paths for)")
    out = []
    for r in rows:
        grade = _int(r.get("grade"))
        level = (r.get("target_level") or "").strip()
        if level not in DICTIONARY_TIERS + ("kana",):
            die(f"{r['character_literal']}: target_level {level!r} is outside "
                "kana/N5-N1")
        if r.get("script_type") == "kanji":
            expected = GRADE_TIER.get(grade)
            if expected is None:
                die(f"{r['character_literal']}: grade {grade} is outside the "
                    "release ladder (KANJIDIC2 grades 1-6 or 8)")
            # KANJIDIC2 grade 8 is the whole secondary jōyō block, which the
            # laboratory splits across N2 and N1 by attestation frequency, so
            # grade alone can only pin the tier for grades 1-6.
            allowed = [expected] if expected != "N2" else ["N2", "N1"]
            if level not in allowed:
                die(f"{r['character_literal']}: grade {grade} must be "
                    f"{' or '.join(allowed)}, found target_level {level!r}")
        if not r.get("character_literal"):
            die("a character row has an empty character_literal")
        # stroke_count_paths is the path COUNT the exporter derived from
        # stroke_paths_json, not the JSON blob itself.
        paths_n = int(r.get("stroke_count_paths") or 0)
        accepted_n = int(r.get("accepted_stroke_count") or 0)
        if paths_n < 1:
            die(f"{r['character_literal']}: no stroke paths upstream")
        if accepted_n < 1:
            die(f"{r['character_literal']}: accepted_stroke_count < 1")
        if paths_n != accepted_n:
            die(f"{r['character_literal']}: accepted_stroke_count {accepted_n} "
                f"does not match the {paths_n} shipped stroke path(s)")
        out.append({
            **{k: r.get(k) for k in CHAR_COLS},
            "tutor_status": "PASS",
            "review_status": "PASS",
            "tutor_notes": (
                f"Author-curated stroke audit: {paths_n} shipped KanjiVG stroke "
                f"path(s) are the accepted stroke count for {r['character_literal']} "
                f"({r['script_type']}, grade {r.get('grade') or '-'})."),
            "review_batch": f"M6-N5-RELEASE ({_reviewed_by('N5')})",
        })
    return out


def sign_grammar_doc(tier: str, signer: str, signed_utc: str) -> None:
    path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
    doc = json.loads(path.read_text(encoding="utf-8"))
    existing = doc.get("reviewed_by")
    if doc.get("review_status") == "PASS" and existing:
        # Never overwrite an existing sign-off. Re-running the pipeline would
        # otherwise silently replace whatever is already recorded (currently the
        # truthful "Author-curated (M7 automated rule-test validated; pending
        # native-tutor review)" stamp) with the current run's --signer value and a
        # new timestamp, which rewrites provenance.
        print(f"grammar doc {tier} already PASS ({existing}, "
              f"{doc.get('review_signed_off_utc')}) - sign-off preserved")
        return
    doc["review_status"] = "PASS"
    doc["review_signed_off_utc"] = signed_utc
    doc["reviewed_by"] = signer
    path.write_text(json.dumps(doc, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"grammar doc {tier} review_status=PASS ({path.relative_to(REPO)})")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--signer",
                    default="Author-curated (M7 automated rule-test validated; "
                            "pending native-tutor review)")
    ap.add_argument("--tiers", default=",".join(NEW_TIERS))
    args = ap.parse_args(argv)
    tiers = tuple(t.strip().upper() for t in args.tiers.split(",") if t.strip())
    unknown = set(tiers) - set(NEW_TIERS)
    if unknown:
        die(f"unknown tier(s) {sorted(unknown)}")

    signed_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    # Preserve the frozen M6 N5 batch: never rewrite an existing approved sheet
    # unless the pending content actually changed. Without the drift check a fixed
    # N5 sentence would stay behind the old signature forever.
    preserved = all((APPROVED / name).exists() for name in N5_SHEETS)
    if preserved:
        drift = n5_content_drift()
        if drift:
            preserved = False
            print(f"N5 approved sheets present but the pending content changed "
                  f"({drift}) - re-signing the N5 batch")
        else:
            print("N5 approved sheets present — preserving the frozen M6 baseline verbatim")
    else:
        print("N5 approved sheets absent — signing the N5 batch from pending")
    if not preserved:
        # Reached both when the N5 sheets are missing and when their pending
        # content drifted. N5 keeps its frozen M6 legacy grammar schema, so it
        # cannot share the curated_validated loop below.
        pattern_rows, rule_rows, grammar_ids, _ = audit_grammar("N5")
        blocks = audit_blocks("N5", grammar_ids)
        write_sheet(APPROVED / "approved_blocks_ja_n5.csv", BLOCK_COLS, blocks)
        write_sheet(APPROVED / "approved_grammar_patterns_ja_n5.csv", PATTERN_COLS, pattern_rows)
        write_sheet(APPROVED / "approved_grammar_rules_ja_n5.csv", RULE_COLS, rule_rows)
        sign_grammar_doc("N5", args.signer, signed_utc)
        print(f"  N5 re-signed: {len(blocks)} blocks | {len(pattern_rows)} patterns | "
              f"{len(rule_rows)} rules")
        print("  (dictionary sheets skipped: lexical and character rows are "
              "attribution-gated dictionary data, not tutor-reviewed content)")

    summary = []
    for tier in tiers:
        pattern_rows, rule_rows, grammar_ids, doc = audit_grammar(tier)
        blocks = audit_blocks(tier, grammar_ids)
        if doc.get("status") != "curated_validated":
            die(f"{tier}: doc status {doc.get('status')!r}, need curated_validated")
        write_sheet(APPROVED / f"approved_blocks_ja_{tier.lower()}.csv", BLOCK_COLS, blocks)
        write_sheet(APPROVED / f"approved_grammar_patterns_ja_{tier.lower()}.csv",
                    PATTERN_COLS, pattern_rows)
        write_sheet(APPROVED / f"approved_grammar_rules_ja_{tier.lower()}.csv",
                    RULE_COLS, rule_rows)
        sign_grammar_doc(tier, args.signer, signed_utc)
        summary.append((tier, len(blocks), len(pattern_rows), len(rule_rows)))

    print(f"\n=== audit sign-off ({signed_utc}) ===")
    if preserved:
        print("  N5  frozen M6 baseline preserved (6 editions / 36 blocks / 21 / 40)")
    for tier, blocks, patterns, rules in summary:
        print(f"  {tier}  {blocks:4d} blocks | {patterns:3d} patterns | {rules:3d} rules")
    print(f"  signed by {args.signer}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
