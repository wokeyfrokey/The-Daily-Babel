"""M7 full JLPT (N5-N1) newspaper factory.

Deterministic, offline, stdlib-only curation that scales the verified N5 slice
to a **Fixed Core + Dynamic Morning Clipping** library of 75-90 editions.

What this module does, in order:
1. Snapshots the M6 N5 slice (`build_candidates.py --smoke`), preserving the
   certified M6 shape: six editions / 36 blocks / 21 patterns / 40 rules. The
   rows are re-derived from the frozen N5 gates, not copied from a stored dump,
   so payload metadata is regenerated at the current `payload_version`.
2. Ensures the full official dumps are parsed (KANJIDIC2, JMdict, Tatoeba,
   KanjiVG) into `out/`, then regenerates the two dictionary hand-off files
   (`candidate_script_characters.jsonl`, `candidate_lexical_items.jsonl`) from
   those full dumps via `build_candidates.py --dictionaries-only`. This step is
   mandatory: `--smoke` writes both files from a G1-G2 / capped parse, so without
   it a "full" build ships only 332 characters and 163 words.
3. Builds a real-sentence candidate pool per tier with the M7 kanji ceilings
   (N4 G1-G4, N3 G1-G6, N2/N1 jōyō), the SOV/register/pragmatic gates, and
   100% `[kanji|kana]` ruby coverage.
4. Curates 17 editions + 1 Benchmark Skip Test per new tier (18 x 4 = 72 new
   editions; 78 total with N5), allocating one clean payload per frozen
   minigame so every edition has exactly 6 blocks.
5. Emits the laboratory hand-off files the verifier consumes:
   `candidate_blocks.jsonl`, `candidate_blocks_pool.jsonl`, `attribution.jsonl`,
   the two dictionary files, and `full_jlpt_manifest.json`. Character and lexical
   inventories are validated against hard floors before the manifest is written.

Constraints honoured here:
- No sentence, gloss, reading or stroke path is authored by this script or by
  any model: every learner-facing row traces to a checksummed bulk archive and
  keeps its upstream Tatoeba id.
- Zero LLM text, zero NonCommercial data, zero romaji. `lexical_media` payloads
  are deliberately deferred to v2.0 and never emitted.
- Determinism: every ordering is keyed by the upstream sentence id and the
  edition spec, never by runtime randomness.

Usage:
    python src/build_full_jlpt.py                 # reuse existing parsed out/
    python src/build_full_jlpt.py --refresh       # re-run parsers + N5 snapshot
    python src/build_full_jlpt.py --tiers N4,N3   # subset (debug)
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
from pathlib import Path

SRC = Path(__file__).resolve().parent
PACK = SRC.parent                                   # laboratory/packs/ja
REPO = SRC.parents[3]                               # laboratory-workspace/
OUT = PACK / "out"
GRAMMAR_DIR = REPO / "verifier" / "packs" / "ja" / "grammar_rules"

sys.path.insert(0, str(SRC))
import build_candidates as bc  # noqa: E402
from lab_common import log, read_jsonl  # noqa: E402
from validators.gates import (  # noqa: E402
    AttributionCompletenessGate, DialectSlangGate, EditorialRegisterGate,
    JlptGradeCeilingGate, PragmaticModalGate, SentenceLengthGate, SovOrderGate,
    ZeroRomajiGate, run_gates, run_payload_gates,
)

ALL_TIERS = ("N5", "N4", "N3", "N2", "N1")
NEW_TIERS = ("N4", "N3", "N2", "N1")
EDITIONS_PER_NEW_TIER = 18          # 17 curated editions + 1 Benchmark Skip Test
MINIGAMES = bc.MINIGAMES
SECTIONS = ("bulletin", "weather", "sports", "interview", "editorial")
# Scene cues are non-verbal; keep two editions per tier on the train/cafe badge.
SCENE_SPECIALS = {6: "train", 7: "cafe"}


# --------------------------------------------------------------------------- #
# Parsed-data lifecycle
# --------------------------------------------------------------------------- #

def _run(script: Path, *argv: str) -> None:
    cmd = [sys.executable, str(script), *argv]
    log("$ " + " ".join([Path(cmd[1]).name, *cmd[2:]]))
    subprocess.run(cmd, check=True)


def ensure_n5_snapshot(refresh: bool) -> tuple[list[dict], bool]:
    """Freeze the M6 N5 candidate slice exactly as it ships today."""
    snapshot = OUT / "n5_candidate_blocks.jsonl"
    rebuilt = False
    if refresh or not snapshot.exists():
        log("[m7] rebuilding frozen N5 slice (build_candidates --smoke --force-parsers)")
        # `--force-parsers` is mandatory: out/ may hold the full dumps from a
        # previous M7 run, and reusing them would silently change N5 curation.
        _run(SRC / "build_candidates.py", "--smoke", "--force-parsers")
        blocks = list(read_jsonl(OUT / "candidate_blocks.jsonl"))
        if not blocks:
            raise SystemExit("N5 smoke build produced no candidate blocks")
        with snapshot.open("w", encoding="utf-8", newline="\n") as f:
            for row in blocks:
                f.write(json.dumps(row, ensure_ascii=False) + "\n")
        (OUT / ".m7_full").unlink(missing_ok=True)
        rebuilt = True
        log(f"[m7] N5 snapshot: {len(blocks)} blocks ({len({b['edition_key'] for b in blocks if b.get('edition_key')})} editions)")
    return list(read_jsonl(snapshot)), rebuilt


def ensure_full_parse(refresh: bool) -> None:
    """Parse the full official dumps once; reruns reuse the output."""
    marker = OUT / ".m7_full"
    needed = ("sentence_pairs.jsonl", "kanji_meta.jsonl",
              "headword_readings.tsv", "stroke_paths.jsonl")
    if not refresh and marker.exists() and all((OUT / n).exists() for n in needed):
        log("[m7] reusing full parsed out/ (.m7_full present)")
        return
    log("[m7] parsing full official dumps")
    _run(SRC / "parsers" / "parse_kanjidic2.py")
    _run(SRC / "parsers" / "parse_jmdict.py", "--limit", "0")
    _run(SRC / "parsers" / "parse_tatoeba.py", "--max-sentences", "0")
    _run(SRC / "parsers" / "parse_kanjivg.py", "--kana",
         "--from-kanji-meta", "--from-sentences")
    marker.write_text("full\n", encoding="utf-8")
    # out/ now genuinely holds full-scale parses, so say so in the mode marker:
    # the dictionary refresh below can then reuse them instead of re-parsing the
    # same dumps twice (build_candidates keys parser reuse on .build_mode).
    (OUT / ".build_mode").write_text("full\n", encoding="utf-8")


# Dictionary hand-off floors. A full N5-N1 release must carry the complete
# jōyō inventory plus the 92 canonical kana, and several thousand attested JMdict
# words. "Complete" is measured against joyo_kanji.txt (2,136 characters =
# KANJIDIC2 grades 1-6 + the grade-8 secondary block), minus the documented
# geometry exclusion below: script_characters.stroke_paths_json is NOT NULL, so a
# jōyō glyph KanjiVG does not publish cannot ship as a teachable character.
# parse_kanjivg reports exactly one such character in the jōyō set.
KANA_EXPECTED = 92
JOYO_TOTAL = 2136
JOYO_WITHOUT_GEOMETRY = ("𠮟",)          # U+20B9F, KANJIDIC2 grade 8
KANJI_FLOOR = JOYO_TOTAL - len(JOYO_WITHOUT_GEOMETRY)
LEXICAL_PASS_FLOOR = 2000
LEXICAL_TIERS = ("N5", "N4", "N3", "N2", "N1")
STROKE_SOURCE_IDS = ("kanjivg", "kanjidic2+kanjivg")


def ensure_dictionary_handoff() -> None:
    """Regenerate candidate_script_characters/_lexical_items from the full dumps.

    ensure_n5_snapshot() runs `build_candidates.py --smoke`, which writes both
    hand-off files from a G1-G2 / capped parse. Skipping this step is what made a
    nominal "full" M7 build ship only 332 script_characters and 163 lexical_items:
    the file's own curation output is tiered, but the dictionary rows were frozen
    at smoke scale and nothing checked them.
    """
    log("[m7] refreshing dictionary hand-off from the full dumps "
        "(build_candidates --dictionaries-only)")
    _run(SRC / "build_candidates.py", "--dictionaries-only")


def enrich_n5_glosses(blocks: list[dict]) -> None:
    """Fill N5 per-tile glosses from the full JMdict hand-off.

    The frozen N5 snapshot is built during the capped smoke parse, before the
    full lexical hand-off exists. Refresh its additive `english` keys once the
    full dictionary is available, without touching any frozen payload field.
    """
    for block in blocks:
        payload = block.get("interactive_payload_json")
        if isinstance(payload, str):
            payload = json.loads(payload)
        if not isinstance(payload, dict):
            continue
        kind = payload.get("type")
        if kind == "headline_press":
            tiles = list(payload.get("tiles") or []) + list(payload.get("distractorTiles") or [])
        elif kind == "morning_clipping":
            tiles = list(payload.get("cards") or [])
        else:
            continue
        for tile in tiles:
            tile["english"] = bc._dictionary_gloss(tile.get("surface") or "")
        block["interactive_payload_json"] = payload


def validate_dictionary_handoff(chars: list[dict], lex: list[dict],
                                shipped_blocks: list[dict]) -> dict:
    """Hard invariants for the two dictionary files; raises SystemExit on breach."""
    kana = [c for c in chars if c["script_type"] == "kana"]
    kanji = [c for c in chars if c["script_type"] == "kanji"]
    if len(kana) != KANA_EXPECTED:
        raise SystemExit(f"[m7] kana inventory {len(kana)} != {KANA_EXPECTED}")
    if len(kanji) < KANJI_FLOOR:
        raise SystemExit(f"[m7] kanji inventory {len(kanji)} < {KANJI_FLOOR}; the full "
                         "KANJIDIC2 parse did not reach the hand-off file")
    # Membership, not just volume: 2,135 arbitrary grade-8 rows would satisfy the
    # floor above without being the jōyō ladder the release promises.
    joyo_path = PACK / "joyo_kanji.txt"
    joyo = [c for line in joyo_path.read_text(encoding="utf-8").splitlines()
            if not line.startswith("#") for c in line.strip()]
    inventory_kanji = {c["character_literal"] for c in kanji}
    absent = [c for c in joyo if c not in inventory_kanji]
    if absent != list(JOYO_WITHOUT_GEOMETRY):
        raise SystemExit(f"[m7] jōyō characters missing from script_characters: "
                         f"{absent[:10]} (only {list(JOYO_WITHOUT_GEOMETRY)} is "
                         "expected, for having no KanjiVG stroke paths)")
    if len(joyo) != JOYO_TOTAL:
        raise SystemExit(f"[m7] joyo_kanji.txt holds {len(joyo)} characters, "
                         f"expected {JOYO_TOTAL}")
    levels = {c["target_level"] for c in kanji}
    missing = [t for t in LEXICAL_TIERS if t not in levels]
    if missing:
        raise SystemExit(f"[m7] script_characters has no kanji for tier(s) {missing}")
    bad_source = [c["character_literal"] for c in chars
                  if c["source_id"] not in STROKE_SOURCE_IDS]
    if bad_source:
        raise SystemExit(f"[m7] characters with unknown source_id: {bad_source[:5]}")
    for c in chars:
        paths = (c.get("stroke_paths_json") or {}).get("paths") or []
        if not paths:
            raise SystemExit(f"[m7] character {c['character_literal']!r} has no stroke paths")
        n = c.get("accepted_stroke_count")
        if not isinstance(n, int) or n < 1:
            raise SystemExit(f"[m7] character {c['character_literal']!r} has invalid "
                             f"accepted_stroke_count {n!r}")
    passed = [r for r in lex if r["gate_status"] == "PASS"]
    if len(passed) < LEXICAL_PASS_FLOOR:
        raise SystemExit(f"[m7] lexical PASS rows {len(passed)} < {LEXICAL_PASS_FLOOR}; "
                         "the full JMdict parse did not reach the hand-off file")
    tiers = {r["jlpt_tag"] for r in passed}
    missing = [t for t in LEXICAL_TIERS if t not in tiers]
    if missing:
        raise SystemExit(f"[m7] lexical_items has no PASS rows for tier(s) {missing}")
    for r in passed:
        for field in ("primary_reading", "pos_tag", "gloss_en", "jlpt_tag", "source_id"):
            if not r.get(field):
                raise SystemExit(f"[m7] lexical row {r.get('jmdict_ent_seq')} "
                                 f"missing {field}")
        if r["gloss_en"] == "(gloss pending)":
            raise SystemExit(f"[m7] lexical row {r.get('jmdict_ent_seq')} has a "
                             "placeholder gloss")
    # Every kanji the app will actually display must be teachable, i.e. present in
    # script_characters with stroke geometry.
    inventory = {c["character_literal"] for c in kanji}
    used = {ch for b in shipped_blocks if b.get("gate_status") == "PASS"
            for ch in (b.get("target_text") or "")
            if 0x4E00 <= ord(ch) <= 0x9FFF}
    absent = sorted(used - inventory)
    if absent:
        raise SystemExit(f"[m7] {len(absent)} kanji used by shipped blocks are missing "
                         f"from script_characters: {absent[:10]}")
    summary = {
        "script_characters": len(chars),
        "kana": len(kana),
        "kanji": len(kanji),
        "kanji_by_target_level": {t: sum(1 for c in kanji if c["target_level"] == t)
                                  for t in LEXICAL_TIERS},
        "lexical_rows": len(lex),
        "lexical_pass": len(passed),
        "lexical_pass_by_tier": {t: sum(1 for r in passed if r["jlpt_tag"] == t)
                                 for t in LEXICAL_TIERS},
        "block_kanji_covered": len(used),
    }
    log("[m7] dictionary hand-off OK: "
        f"{len(kana)} kana + {len(kanji)} kanji "
        f"({summary['kanji_by_target_level']}), "
        f"{len(passed)}/{len(lex)} lexical PASS "
        f"({summary['lexical_pass_by_tier']}), "
        f"{len(used)} block kanji all covered")
    return summary


# --------------------------------------------------------------------------- #
# Grammar corpus
# --------------------------------------------------------------------------- #

def load_tier_grammar(tier: str) -> list[dict]:
    """Load one tier doc and normalize legacy N5 + curated N4-N1 schemas."""
    path = GRAMMAR_DIR / f"{tier.lower()}_core.json"
    if not path.exists():
        raise SystemExit(f"missing grammar corpus {path}")
    doc = json.loads(path.read_text(encoding="utf-8"))
    out: list[dict] = []
    for p in doc.get("patterns", []):
        if "attachments" in p:                       # M7 curated schema
            out.append({
                "grammar_id": p["grammar_id"],
                "surfaces": list(p.get("surfaces") or []),
                "status": p.get("status"),
            })
        else:                                        # legacy M6 N5 schema
            out.append({
                "grammar_id": p["grammar_id"],
                "surfaces": [],
                "status": "curated_validated",
            })
    return out


def cue_index(patterns: list[dict]) -> list[tuple[str, str]]:
    """Longest-first surface cues; stems let inflected copy still match."""
    cues: list[tuple[str, str]] = []
    for p in patterns:
        for surface in p["surfaces"]:
            if len(surface) >= 2:
                cues.append((surface, p["grammar_id"]))
                for cut in range(3, len(surface)):
                    cues.append((surface[:cut], p["grammar_id"]))
    cues.sort(key=lambda t: (-len(t[0]), t[0], t[1]))
    return cues


def assign_grammar(text: str, cues: list[tuple[str, str]], fallback: str) -> str:
    for surface, gid in cues:
        if surface in text:
            return gid
    return fallback


# --------------------------------------------------------------------------- #
# Candidate pools
# --------------------------------------------------------------------------- #

def load_readings() -> tuple[dict, dict, dict]:
    kanji_meta = list(read_jsonl(OUT / "kanji_meta.jsonl"))
    grade_by_char = {r["character"]: r.get("grade") for r in kanji_meta}
    readings: dict[str, tuple] = {}
    with (OUT / "headword_readings.tsv").open(encoding="utf-8") as f:
        for line in f:
            surface, joined = line.rstrip("\n").split("\t")
            readings.setdefault(surface, tuple(joined.split("|")))
    for surface, extra in bc.SUPPLEMENTAL_READINGS.items():
        merged = list(dict.fromkeys(list(extra) + list(readings.get(surface, ()))))
        readings[surface] = tuple(merged)
    kun_prefixes: dict[str, set[str]] = {}
    for r in kanji_meta:
        prefixes = set()
        for kun in r.get("kunyomi", []):
            head = kun.rstrip("-").split(".")[0]
            if head and all(0x3041 <= ord(c) <= 0x309F for c in head):
                prefixes.add(head)
        kun_prefixes[r["character"]] = prefixes
    return readings, kun_prefixes, grade_by_char


def build_pool(tier: str, pairs: list[dict], readings: dict, kun_prefixes: dict,
               grade_by_char: dict, cues: list[tuple[str, str]],
               fallback_gid: str, ceiling_level: str | None = None) -> list[dict]:
    """Machine-PASS candidates for one tier (same gates the verifier re-runs).

    `ceiling_level` overrides only the kanji-grade ceiling, which lets the
    Reference Linker draw from one grade above the tier (see
    `JlptGradeCeilingGate.CAPS`) without relaxing that tier's other gates.
    """
    hard = [
        JlptGradeCeilingGate(grade_by_char, ceiling_level or tier),
        ZeroRomajiGate(("target_text",)),
        SentenceLengthGate(tier),
        AttributionCompletenessGate({"tatoeba"}),
    ]
    soft = [SovOrderGate(), DialectSlangGate(), PragmaticModalGate(),
            EditorialRegisterGate()]
    pool: list[dict] = []
    dropped = 0
    for row in pairs:
        text = row["target_text"]
        cand = {"target_text": text, "source_id": "tatoeba"}
        if not all(r.ok for r in run_gates(cand, hard)):
            dropped += 1
            continue
        if not all(r.ok for r in run_gates(cand, soft)):
            continue
        gloss = row.get("translation_gloss", "")
        if not (3 <= len(gloss) <= 80):
            continue
        if any(ch.isdigit() for ch in text):
            continue
        if any(ord(ch) > 0xFFFF for ch in text):
            continue  # BMP-only: Python len() == Kotlin String.length offsets
        if not text.endswith(("。", "！", "？", "…")):
            continue
        markup, unresolved, _uncertain = bc.align_readings(text, readings, kun_prefixes)
        if unresolved:
            continue
        pool.append({
            "external_sentence_id": row["external_sentence_id"],
            "target_text": text,
            "phonetic_markup": markup if bc.markup_has_kanji(markup) else None,
            "english_translation": gloss,
            "source_id": "tatoeba",
            "target_grammar_id": assign_grammar(text, cues, fallback_gid),
            "jlpt_level": tier,
            "gate_status": "PASS",
            "gate_reasons": [],
            "edition_key": None, "edition_number": None, "section_type": None,
            "title_target": None, "title_gloss": None,
            "is_benchmark_test": 0, "block_order": None, "minigame_type": None,
            "interactive_payload_json": None,
        })
    log(f"[m7] {tier} pool: {len(pool)} PASS candidates ({dropped} hard-gate drops)")
    return pool


# --------------------------------------------------------------------------- #
# Edition specs + curation
# --------------------------------------------------------------------------- #

def edition_specs(tier: str) -> list[dict]:
    specs: list[dict] = []
    for i in range(1, EDITIONS_PER_NEW_TIER):
        special = SCENE_SPECIALS.get(i)
        section = "bulletin" if special else SECTIONS[(i - 1) % len(SECTIONS)]
        key = (f"{tier.lower()}_{special}_{i:02d}" if special
               else f"{tier.lower()}_{section}_{i:02d}")
        specs.append({
            "key": key,
            "edition_number": i,
            "section_type": section,
            "title_gloss": (f"{special.title()} Desk {i:02d}" if special
                            else f"{section.title()} {i:02d}"),
            "is_benchmark_test": 0,
        })
    specs.append({
        "key": f"{tier.lower()}_placement_benchmark",
        "edition_number": EDITIONS_PER_NEW_TIER,
        "section_type": "benchmark",
        "title_gloss": f"{tier} Placement Benchmark",
        "is_benchmark_test": 1,
    })
    return specs


def _row_tiebreak(row: dict) -> int:
    sid = str(row["external_sentence_id"])
    return int(sid) if sid.isdigit() else 0


def _minigame_eligible(minigame: str, row: dict) -> bool:
    text = row["target_text"]
    if minigame == "kanji_magnifier":
        return bc.markup_has_kanji(row.get("phonetic_markup") or "")
    if minigame == "anaphora":
        hit = bc._find_pronoun(text)
        return bool(hit and bc._antecedent_before(text, hit[0]))
    if minigame == "red_pen":
        return bc._first_standalone_particle(text) is not None
    if minigame == "quote_vs_column":
        return len(text) >= 6
    if minigame == "headline_press":
        return 1 <= len(bc._word_tokens(text)) <= 10
    return True  # morning_clipping


def _minigame_rank(minigame: str, row: dict) -> tuple:
    text = row["target_text"]
    score = 4 * bc._minigame_fit(minigame, row)
    score += bc._politeness_bonus(text)
    score -= bc._informal_penalty(text)
    if len(text) <= 24:
        score += 2
    return (-score, _row_tiebreak(row), str(row["external_sentence_id"]))


def curate_tier(tier: str, pool: list[dict], anaphora_extra: list[dict] | None = None) -> list[dict]:
    """Allocate one clean payload per (edition, minigame); 18 x 6 blocks.

    `anaphora_extra` are rows that only the Reference Linker may use (they pass a
    one-grade-wider kanji ceiling), so the scarce pronoun slots do not have to
    reuse a sentence or borrow another minigame's row.
    """
    specs = edition_specs(tier)
    tile_pool = bc._japanese_tile_pool(pool)
    assigned: dict[tuple[int, str], dict] = {}
    used: set[int] = set()
    used_ids: set[str] = set()

    for minigame in bc.PICK_ORDER:
        candidates = pool
        if minigame == "anaphora" and anaphora_extra:
            have = {r["external_sentence_id"] for r in pool}
            candidates = list(pool) + [r for r in anaphora_extra
                                       if r["external_sentence_id"] not in have]
        ranked = sorted((r for r in candidates if _minigame_eligible(minigame, r)),
                        key=lambda r: _minigame_rank(minigame, r))
        cursor = 0
        missing: list[str] = []
        placed_rows: list[dict] = []
        for spec_index, spec in enumerate(specs):
            placed = False
            while cursor < len(ranked):
                row = ranked[cursor]
                cursor += 1
                if id(row) in used or row["external_sentence_id"] in used_ids:
                    continue
                trial = dict(row)
                trial.update({
                    "edition_key": spec["key"],
                    "edition_number": spec["edition_number"],
                    "section_type": spec["section_type"],
                    "title_gloss": spec["title_gloss"],
                    "is_benchmark_test": spec["is_benchmark_test"],
                    "block_order": MINIGAMES.index(minigame) + 1,
                    "minigame_type": minigame,
                })
                payload = bc.build_payload(minigame, trial,
                                           trial["target_grammar_id"], tile_pool)
                failures = [g for g in run_payload_gates(
                    payload, trial["target_text"], trial.get("phonetic_markup"))
                    if not g.ok]
                if failures:
                    continue
                trial["interactive_payload_json"] = payload
                assigned[(spec_index, minigame)] = trial
                used.add(id(row))
                used_ids.add(row["external_sentence_id"])
                placed_rows.append(row)
                placed = True
                break
            if not placed and minigame == "anaphora" and placed_rows:
                # Reference Linker supply is narrow: an authentic sentence needs
                # a demonstrable pronoun link *and* a tray with two distinct
                # nominal surfaces. When the tier holds fewer such rows than
                # editions, reuse an authentic row (as the N5 allocator does)
                # instead of weakening the coreference contract.
                row = placed_rows[spec_index % len(placed_rows)]
                trial = dict(row)
                trial.update({
                    "edition_key": spec["key"],
                    "edition_number": spec["edition_number"],
                    "section_type": spec["section_type"],
                    "title_gloss": spec["title_gloss"],
                    "is_benchmark_test": spec["is_benchmark_test"],
                    "block_order": MINIGAMES.index(minigame) + 1,
                    "minigame_type": minigame,
                })
                payload = bc.build_payload(minigame, trial,
                                           trial["target_grammar_id"], tile_pool)
                if all(g.ok for g in run_payload_gates(
                        payload, trial["target_text"], trial.get("phonetic_markup"))):
                    trial["interactive_payload_json"] = payload
                    assigned[(spec_index, minigame)] = trial
                    placed = True
                    log(f"[m7] {tier}: anaphora supply {len(placed_rows)} < "
                        f"{len(specs)} slots; reusing authentic row "
                        f"{row['external_sentence_id']} for {spec['key']}")
            if not placed:
                missing.append(f"{spec['key']}:{minigame}")
        if missing:
            raise SystemExit(
                f"[m7] {tier}: insufficient clean {minigame} rows for "
                f"{len(missing)} edition slots: {missing[:6]}")

    curated: list[dict] = []
    for spec_index, spec in enumerate(specs):
        chosen = [assigned.get((spec_index, m)) for m in MINIGAMES]
        if any(row is None for row in chosen):
            raise SystemExit(f"[m7] {spec['key']}: incomplete edition")
        title_row = min(chosen, key=lambda r: (len(r["target_text"]), _row_tiebreak(r)))
        for minigame, row in zip(MINIGAMES, chosen):
            row["title_target"] = title_row["target_text"]
            curated.append(row)

    benches = [s for s in specs if s["is_benchmark_test"]]
    log(f"[m7] {tier}: {len(specs)} editions / {len(curated)} blocks "
        f"({len(benches)} benchmark)")
    return curated


# --------------------------------------------------------------------------- #
# Hand-off files
# --------------------------------------------------------------------------- #

def attribution_rows() -> list[dict]:
    """Ledger attribution for the four bulk archives (+ merged kanji source)."""
    rows = bc.load_ledger_attribution()
    # Grammar attribution is generated by the verifier for every tier doc; the
    # laboratory ledger draft must never carry a NOASSERTION placeholder into a
    # commercial build.
    return [r for r in rows if not r["source_id"].startswith("babel-grammar")]


def write_jsonl(path: Path, rows: list[dict]) -> None:
    with path.open("w", encoding="utf-8", newline="\n") as f:
        for row in rows:
            f.write(json.dumps(row, ensure_ascii=False) + "\n")


def split_joyo(pool: list[dict], n1_cues: list[tuple[str, str]]) -> tuple[list[dict], list[dict]]:
    """Split the shared jōyō pool into N2 and N1 by N1 grammar focus."""
    n1, n2 = [], []
    for row in pool:
        (n1 if assign_grammar(row["target_text"], n1_cues, "") else n2).append(row)
    return n2, n1


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--refresh", action="store_true",
                    help="Re-run the parsers and rebuild the frozen N5 snapshot.")
    ap.add_argument("--tiers", default=",".join(NEW_TIERS),
                    help="Comma-separated new tiers to build (default N4,N3,N2,N1).")
    ap.add_argument("--skip-full-parse", action="store_true",
                    help="Assume out/ already holds the full parsed dumps.")
    args = ap.parse_args(argv)

    tiers = tuple(t.strip().upper() for t in args.tiers.split(",") if t.strip())
    unknown = set(tiers) - set(NEW_TIERS)
    if unknown:
        raise SystemExit(f"unknown tier(s): {sorted(unknown)}")

    OUT.mkdir(parents=True, exist_ok=True)
    n5_blocks, n5_rebuilt = ensure_n5_snapshot(args.refresh)
    if not args.skip_full_parse:
        ensure_full_parse(args.refresh or n5_rebuilt)
    ensure_dictionary_handoff()
    bc._GLOSS_INDEX = None
    enrich_n5_glosses(n5_blocks)

    readings, kun_prefixes, grade_by_char = load_readings()
    bc.ATTESTED_READINGS.update(readings)
    bc.KUN_PREFIXES.update(kun_prefixes)
    pairs = list(read_jsonl(OUT / "sentence_pairs.jsonl"))

    # N5 content is frozen; higher tiers may not reuse its sentences.
    n5_ids = {b["external_sentence_id"] for b in n5_blocks}
    n5_pool_path = OUT / "candidate_blocks_pool.jsonl"
    if n5_pool_path.exists():
        n5_ids |= {b["external_sentence_id"] for b in read_jsonl(n5_pool_path)}

    grammar = {tier: load_tier_grammar(tier) for tier in ALL_TIERS}
    cues = {tier: cue_index(grammar[tier]) for tier in NEW_TIERS}
    fallback = {tier: grammar[tier][0]["grammar_id"] for tier in NEW_TIERS}

    consumed_ids: set[str] = set(n5_ids)
    pools: dict[str, list[dict]] = {}
    anaphora_extra: dict[str, list[dict]] = {}
    if "N4" in tiers:
        pools["N4"] = [r for r in build_pool("N4", pairs, readings, kun_prefixes,
                                             grade_by_char, cues["N4"], fallback["N4"])
                       if r["external_sentence_id"] not in consumed_ids]
        consumed_ids |= {r["external_sentence_id"] for r in pools["N4"]}
        # The Reference Linker at N4 is graded to G1-G5 (see
        # JlptGradeCeilingGate.CAPS) because それ/これ rows that resume an
        # independent concrete noun are scarce; scan one grade wider for that
        # minigame only, so the eighteen slots stay distinct authentic sentences.
        anaphora_extra["N4"] = [r for r in build_pool(
            "N4", pairs, readings, kun_prefixes, grade_by_char, cues["N4"],
            fallback["N4"], ceiling_level="N4-anaphora")
            if r["external_sentence_id"] not in consumed_ids]
        log(f"[m7] N4 Reference Linker ceiling G1-G5: "
            f"{len(anaphora_extra['N4'])} extra candidates")
    if "N3" in tiers:
        pools["N3"] = [r for r in build_pool("N3", pairs, readings, kun_prefixes,
                                             grade_by_char, cues["N3"], fallback["N3"])
                       if r["external_sentence_id"] not in consumed_ids]
        consumed_ids |= {r["external_sentence_id"] for r in pools["N3"]}
    if {"N2", "N1"} & set(tiers):
        joyo_pool = [r for r in build_pool("N1", pairs, readings, kun_prefixes,
                                           grade_by_char, cues["N1"], fallback["N1"])
                     if r["external_sentence_id"] not in consumed_ids]
        n2_pool, n1_pool = split_joyo(joyo_pool, cues["N1"])
        # The shared jōyō scan tagged every row N1; retag each half and apply
        # the tier's own grammar focus so the DB level and FK are exact.
        for row in n2_pool:
            row["jlpt_level"] = "N2"
            row["target_grammar_id"] = assign_grammar(
                row["target_text"], cues["N2"], fallback["N2"])
        # N2 and N1 share the jōyō ceiling, so the pool is split in two halves:
        # N1 takes its cue-matched advanced sentences plus a deterministic top-up
        # from the remainder, and N2 keeps the rest.
        target_n1 = max(EDITIONS_PER_NEW_TIER * len(MINIGAMES) * 2,
                        len(joyo_pool) // 2)
        if len(n1_pool) < target_n1:
            moved = n2_pool[-(target_n1 - len(n1_pool)):]
            n2_pool = n2_pool[: len(n2_pool) - len(moved)]
            for row in moved:
                row["jlpt_level"] = "N1"
                row["target_grammar_id"] = assign_grammar(
                    row["target_text"], cues["N1"], fallback["N1"])
            n1_pool += moved
        for row in n1_pool:
            row["jlpt_level"] = "N1"
        pools["N2"], pools["N1"] = n2_pool, n1_pool
        log(f"[m7] jōyō split: N2={len(n2_pool)} N1={len(n1_pool)}")

    new_blocks: list[dict] = []
    for tier in tiers:
        new_blocks.extend(curate_tier(tier, pools[tier], anaphora_extra.get(tier)))

    merged = n5_blocks + new_blocks
    n5_pool_rows = list(read_jsonl(n5_pool_path)) if n5_pool_path.exists() else []
    write_jsonl(OUT / "candidate_blocks.jsonl", merged)
    write_jsonl(OUT / "candidate_blocks_pool.jsonl", n5_pool_rows)
    write_jsonl(OUT / "attribution.jsonl", attribution_rows())
    chars = list(read_jsonl(OUT / "candidate_script_characters.jsonl"))
    lex = list(read_jsonl(OUT / "candidate_lexical_items.jsonl"))
    dictionaries = validate_dictionary_handoff(chars, lex, merged)

    editions = sorted({b["edition_key"] for b in merged if b.get("edition_key")})
    shipped = [b for b in merged if b.get("gate_status") == "PASS" and b.get("edition_key")]
    per_tier = {tier: sum(1 for b in shipped if b.get("jlpt_level") == tier)
                for tier in ALL_TIERS}
    manifest = {
        "factory": "M7 full JLPT (Fixed Core + Dynamic Morning Clipping)",
        "tiers": list(ALL_TIERS),
        "editions_total": len(editions),
        "editions_per_tier": {
            tier: len({b["edition_key"] for b in shipped
                       if (b.get("jlpt_level") == tier or
                           (tier == "N5" and not b.get("jlpt_level")))})
            for tier in ALL_TIERS
        },
        "blocks_total": len(shipped),
        "blocks_per_tier": per_tier,
        "benchmarks": sum(1 for b in shipped if b.get("is_benchmark_test") == 1
                          and b.get("block_order") == 1),
        "commercial": True,
        "llm_text": 0,
        "lexical_media": "deferred-v2.0",
        "dictionaries": dictionaries,
    }
    (OUT / "full_jlpt_manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    log(f"[m7] editions {manifest['editions_total']} | blocks {len(merged)} | "
        f"per-tier {manifest['editions_per_tier']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
