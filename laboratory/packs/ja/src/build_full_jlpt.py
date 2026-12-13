"""M7 full JLPT (N5-N1) newspaper factory.

Deterministic, offline, stdlib-only curation that scales the verified N5 slice
to a **Fixed Core + Dynamic Morning Clipping** library of 75-90 editions.

What this module does, in order:
1. Snapshots the frozen M6 N5 slice (`build_candidates.py --smoke`), so the six
   M6 editions / 36 blocks / 21 patterns / 40 rules are preserved byte-for-byte.
2. Ensures the full official dumps are parsed (KANJIDIC2, JMdict, Tatoeba,
   KanjiVG) into `out/`.
3. Builds a real-sentence candidate pool per tier with the M7 kanji ceilings
   (N4 G1-G4, N3 G1-G6, N2/N1 jōyō), the SOV/register/pragmatic gates, and
   100% `[kanji|kana]` ruby coverage.
4. Curates 17 editions + 1 Benchmark Skip Test per new tier (18 x 4 = 72 new
   editions; 78 total with N5), allocating one clean payload per frozen
   minigame so every edition has exactly 6 blocks.
5. Emits the laboratory hand-off files the verifier consumes:
   `candidate_blocks.jsonl`, `candidate_blocks_pool.jsonl`, `attribution.jsonl`,
   and `full_jlpt_manifest.json`.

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
               fallback_gid: str) -> list[dict]:
    """Machine-PASS candidates for one tier (same gates the verifier re-runs)."""
    hard = [
        JlptGradeCeilingGate(grade_by_char, tier),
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


def curate_tier(tier: str, pool: list[dict]) -> list[dict]:
    """Allocate one clean payload per (edition, minigame); 18 x 6 blocks."""
    specs = edition_specs(tier)
    tile_pool = bc._japanese_tile_pool(pool)
    assigned: dict[tuple[int, str], dict] = {}
    used: set[int] = set()
    used_ids: set[str] = set()

    for minigame in bc.PICK_ORDER:
        ranked = sorted((r for r in pool if _minigame_eligible(minigame, r)),
                        key=lambda r: _minigame_rank(minigame, r))
        cursor = 0
        missing: list[str] = []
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
                placed = True
                break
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
    if "N4" in tiers:
        pools["N4"] = [r for r in build_pool("N4", pairs, readings, kun_prefixes,
                                             grade_by_char, cues["N4"], fallback["N4"])
                       if r["external_sentence_id"] not in consumed_ids]
        consumed_ids |= {r["external_sentence_id"] for r in pools["N4"]}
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
        new_blocks.extend(curate_tier(tier, pools[tier]))

    merged = n5_blocks + new_blocks
    n5_pool_rows = list(read_jsonl(n5_pool_path)) if n5_pool_path.exists() else []
    write_jsonl(OUT / "candidate_blocks.jsonl", merged)
    write_jsonl(OUT / "candidate_blocks_pool.jsonl", n5_pool_rows)
    write_jsonl(OUT / "attribution.jsonl", attribution_rows())
    if not (OUT / "candidate_script_characters.jsonl").exists():
        raise SystemExit("candidate_script_characters.jsonl missing; run build_candidates --smoke")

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
    }
    (OUT / "full_jlpt_manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    log(f"[m7] editions {manifest['editions_total']} | blocks {len(merged)} | "
        f"per-tier {manifest['editions_per_tier']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
