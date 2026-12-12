"""Orchestrate: bulk dumps -> parsers -> gates -> normalized candidate tables.

This module contains the only *judgment* in the laboratory: it merges the four
parsed datasets into candidate rows for the verifier, applies the ja-pack
gate list, and aligns kanji runs to readings using the JMdict headword index.

Honesty rules enforced here:
- A reading is only asserted when the maximal kanji run matches a real JMdict
  headword (kebi) EXACTLY. Context-dependent readings that a dictionary-lookup
  aligner can get wrong (e.g. 月 in 6月) are still possible, which is precisely
  why every PASS row remains subject to the human audit sheet.
- Rows with unresolved kanji runs, digits, or Latin characters are FLAGged,
  never guessed into PASS.
- No sentence, gloss, reading, or stroke path is authored by this script or
  by any model; everything traces to a checksummed bulk archive.

Usage:
    python src/build_candidates.py --smoke      # tiny subsets, fast, real data
    python src/build_candidates.py --full       # every parsed row
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

SRC = Path(__file__).resolve().parent
sys.path.insert(0, str(SRC))
from lab_common import (  # noqa: E402
    OUT_DIR, RAW_DIR, log, read_jsonl, read_ledger,
)
from validators.gates import (  # noqa: E402
    AttributionCompletenessGate, JlptGradeCeilingGate, SentenceLengthGate,
    ZeroRomajiGate, run_gates,
)

LEVEL = "N5"
MAX_SURFACE = 4  # longest kanji-run surface we attempt to match


def run_parser(mod_rel: str, *argv: str, force: bool = False, out_name: str | None = None) -> None:
    if out_name and (OUT_DIR / out_name).exists() and not force:
        log(f"reusing out/{out_name} (use --force-parsers to rebuild)")
        return
    cmd = [sys.executable, str(SRC / mod_rel), *argv]
    log("$ " + " ".join(Path(c).name for c in cmd))
    subprocess.run(cmd, check=True)


def load_ledger_attribution() -> list[dict]:
    ledger = read_ledger()
    by = {r["dataset_key"]: r for r in ledger}

    def attr_row(key: str) -> dict:
        e = by.get(key)
        if e is None:
            raise SystemExit(
                f"raw_data/checksums.json has no entry for '{key}'. "
                f"Run src/download_sources.py first."
            )
        return {
            "source_id": key,
            "dataset_name": e["dataset_name"],
            "license_spdx": e["license_spdx"],
            "attribution_text": e["attribution_text"],
            "source_url": e["url_used"],
            "retrieved_date": e["retrieved_utc"][:10],
            "sha256": e["sha256"],
        }

    rows = [attr_row("jmdict"), attr_row("kanjidic2"), attr_row("kanjivg")]

    # Tatoeba spans three archives; the attribution row aggregates every
    # per-file checksum recorded under 'tatoeba::<file>' ledger keys.
    tat = [r for k, r in sorted(by.items()) if k.startswith("tatoeba")]
    if not tat:
        raise SystemExit("raw_data/checksums.json has no tatoeba entries. Run download_sources.py --only tatoeba.")
    rows.append({
        "source_id": "tatoeba",
        "dataset_name": tat[0]["dataset_name"],
        "license_spdx": tat[0]["license_spdx"],
        "attribution_text": tat[0]["attribution_text"],
        "source_url": "; ".join(r["url_used"] for r in tat),
        "retrieved_date": min(r["retrieved_utc"] for r in tat)[:10],
        "sha256": "+".join(r["sha256"] for r in tat),
    })
    # Merged dataset id for kanji rows whose grade metadata and stroke paths
    # come from two upstreams; attribution text keeps both credits.
    kd, kv = rows[1], rows[2]
    rows.append({
        "source_id": "kanjidic2+kanjivg",
        "dataset_name": "KANJIDIC2 metadata merged with KanjiVG stroke paths",
        "license_spdx": "CC-BY-SA-4.0 AND CC-BY-SA-3.0",
        "attribution_text": kd["attribution_text"] + " " + kv["attribution_text"],
        "source_url": kv["source_url"],
        "retrieved_date": kv["retrieved_date"],
        "sha256": f"{kd['sha256']}+{kv['sha256']}",
    })
    rows.append({
        "source_id": "babel-grammar-n5-core",
        "dataset_name": "The Daily Babel N5 core grammar (verifier draft)",
        "license_spdx": "NOASSERTION",
        "attribution_text": (
            "Original pedagogical descriptions citing Genki I (3rd ed.), "
            "Tae Kim's Guide to Learning Japanese, and IKY reference grammar; "
            "pending native-tutor sign-off (see n5_core.json review_status)."
        ),
        "source_url": "verifier/packs/ja/grammar_rules/n5_core.json",
        "retrieved_date": rows[0]["retrieved_date"],
        "sha256": None,
    })
    return rows


# --- reading alignment ------------------------------------------------------------

def is_kanji(ch: str) -> bool:
    return 0x4E00 <= ord(ch) <= 0x9FFF or 0x3400 <= ord(ch) <= 0x4DBF


def all_kana(s: str) -> bool:
    return all(0x3041 <= ord(c) <= 0x30FF or ord(c) == 0x30FC for c in s)


def align_readings(text: str, readings: dict[str, str], kun_prefixes: dict[str, set[str]] | None = None):
    """Return (markup, unresolved_runs). markup uses spec-01 ruby format.

    Alignment strategy (okurigana-aware):
    1. Longest-first: try the kanji run PLUS each shrinking prefix of the
       following hiragana run as a real JMdict headword (行+く -> 行く=いく).
       The matched surface must be a dictionary entry whose reading is pure
       kana and ENDS WITH the okurigana tail; the kanji ruby is the reading
       minus that tail (いく - く = い). This kills on'yomi misassignment for
       inflected words (ぎょうく ✗, いく ✓).
    2. Whole-run match only when the run itself is a headword and no kana
       follows (noun usage) — or when a single-kanji reading is confirmed by
       KANJIDIC2 kundoku (食 -> た from kun 'た.-べる').
    Unmatched kanji runs are left raw and reported for FLAGging.
    """
    out: list[str] = []
    unresolved: list[str] = []
    uncertain: list[str] = []  # bare readings sitting directly on kana (M2 tokenizer resolves)
    i, n = 0, len(text)
    while i < n:
        if is_kanji(text[i]):
            j = i
            while j < n and is_kanji(text[j]):
                j += 1
            run = text[i:j]
            k = j
            while k < n and 0x3041 <= ord(text[k]) <= 0x309F:  # hiragana tail only
                k += 1
            tail_run = text[j:k]
            matched: tuple[str, str] | None = None  # (kanji_ruby, consumed_len_incl_tail)

            # 1) okurigana matches, longest tail first
            for t in range(len(tail_run), 0, -1):
                surf = run + tail_run[:t]
                if len(surf) > MAX_SURFACE:
                    continue
                for r in readings.get(surf, ()):  # try each real JMdict reading
                    if r and all_kana(r) and r.endswith(tail_run[:t]) and len(r) > t:
                        matched = (r[:len(r) - t], t)
                        break
                if matched:
                    break
            # 2) bare-run noun match (only when not directly inflected)
            if matched is None:
                if len(run) <= MAX_SURFACE:
                    for r in readings.get(run, ()):
                        if not all_kana(r):
                            continue
                        if not tail_run:
                            matched = (r, 0)
                            break
                        if len(run) == 1 and kun_prefixes and r in kun_prefixes.get(run, set()):
                            matched = (r, 0)  # kun-confirmed single kanji before kana
                            uncertain.append(run)  # but still heuristic: FLAG for tutor
                            break

            if matched:
                ruby, consumed = matched
                out.append(f"[{run}|{ruby}]")
                out.append(text[j:j + consumed])
                i = j + consumed
            else:
                out.append(run)
                unresolved.append(run)
                i = j
        else:
            out.append(text[i])
            i += 1
    return "".join(out), unresolved, uncertain


def sentence_uncertain(uncertain) -> str:
    return "single_kanji_bare_reading_before_kana:" + ",".join(sorted(set(uncertain)))


def structural_flags(row: dict) -> list[str]:
    flags = []
    t = row["target_text"]
    if any(ch.isdigit() for ch in t):
        flags.append("digits_present")
    if any(0xFF10 <= ord(ch) <= 0xFF19 for ch in t):
        flags.append("fullwidth_digits_present")
    if not t.endswith(("。", "！", "？", "…")):
        flags.append("unterminated_sentence")
    if '"' in t or "「" in t or "『" in t:
        flags.append("quoted_speech")
    g = row.get("translation_gloss", "")
    if not (3 <= len(g) <= 80):
        flags.append("translation_length_unvetted")
    return flags


def build_blocks(pairs, readings, kun_prefixes, grade_by_char, valid_sources, cap, pool_glosses):
    gates = [
        JlptGradeCeilingGate(grade_by_char, LEVEL),
        ZeroRomajiGate(("target_text",)),
        SentenceLengthGate(LEVEL),
        AttributionCompletenessGate(valid_sources),
    ]
    blocks, pool_idx = [], 0
    for row in pairs:
        cand = {
            "target_text": row["target_text"],
            "phonetic_markup": None,
            "english_translation": row["translation_gloss"],
            "external_sentence_id": row["external_sentence_id"],
            "source_id": "tatoeba",
        }
        results = run_gates(cand, gates)
        markup, unresolved, uncertain = align_readings(row["target_text"], readings, kun_prefixes)
        flags = structural_flags(row)
        if unresolved:
            flags.append("reading_unresolved:" + ",".join(unresolved))
        if uncertain:
            flags.append(sentence_uncertain(uncertain))
        gate_status = "PASS" if all(r.ok for r in results) and not markup_has_unresolved(unresolved) and not flags else "FLAG"
        reasons = [f"{r.gate}: {r.detail}" for r in results if not r.ok] + flags
        if gate_status != "PASS":
            blocks.append({**cand, "gate_status": "FLAG", "gate_reasons": reasons,
                           "phonetic_markup": None if unresolved else markup})
            continue
        cand["phonetic_markup"] = None if all_kana_ignore_brackets(markup) else markup
        # minigame assignment (canonical 6-type taxonomy)
        has_kanji = any(is_kanji(c) for c in row["target_text"])
        minigame = "kanji_magnifier" if has_kanji else "red_pen"
        payload = build_payload(minigame, cand, row, pool_glosses, pool_idx)
        pool_idx += 1
        blocks.append({
            **cand, "minigame_type": minigame,
            "interactive_payload_json": payload,
            "gate_status": "PASS", "gate_reasons": [],
            "target_grammar_id": None,
        })
        if cap and sum(1 for b in blocks if b["gate_status"] == "PASS") >= cap:
            break
    return blocks


def markup_has_unresolved(unresolved) -> bool:
    return bool(unresolved)


def all_kana_ignore_brackets(markup: str) -> bool:
    core = "".join(ch for ch in markup if ch not in "[]|")
    return not any(is_kanji(c) for c in core)


RUBY = re.compile(r"\[([^|\[\]]+)\|([^\[\]]+)\]")


def build_payload(minigame, cand, row, pool_glosses, pool_idx):
    if minigame == "red_pen":
        correct = cand["english_translation"]
        choices = [correct]
        k = pool_idx
        while len(choices) < 4 and k < len(pool_glosses) * 4:
            g = pool_glosses[(k * 7 + 3) % len(pool_glosses)]  # deterministic shuffle
            if g not in choices:
                choices.append(g)
            k += 1
        return {"minigame": "red_pen", "mode": "meaning_choice",
                "choices": choices, "answer_text": correct,
                "distractor_provenance": "other real Tatoeba translations"}
    focus = []
    for run, ruby in RUBY.findall(cand.get("phonetic_markup") or ""):
        for ch in run:
            focus.append({"character": ch, "context_reading_prefix": ruby})
    return {"minigame": "kanji_magnifier", "focus": focus,
            "reveal": "dict_form", "source_sentence_id": cand["external_sentence_id"]}


def build_lexical(items, grade_by_char, cap):
    rows = []
    for it in items:
        hw = it.get("headword_script") or ""
        kanji = [c for c in hw if is_kanji(c)]
        ok = all(grade_by_char.get(c) is not None and grade_by_char[c] <= 2 for c in kanji) if kanji else True
        if kanji and not ok:
            jlpt = "ungraded"
        else:
            jlpt = "N5"
        rows.append({**it, "jlpt_tag": jlpt, "source_id": "jmdict",
                     "gate_status": "PASS" if (jlpt == "N5" and it["gloss_en"] != "(gloss pending)") else "FLAG"})
        if cap and len(rows) >= cap:
            break
    return rows


def build_characters(strokes, kanji_meta, grade_by_char):
    rows = []
    for s in strokes:
        ch = s["character"]
        cp = ord(ch)
        if 0x3041 <= cp <= 0x30FF:
            rows.append({
                "character_literal": ch, "script_type": "kana",
                "grade": None, "classical_radical": None, "skip_code": None,
                "accepted_stroke_count": s["stroke_count"], "target_level": "kana",
                "stroke_paths_json": {"canvas": s["canvas"], "paths": s["paths"]},
                "source_id": "kanjivg",
            })
    by_grade = {r["character"]: r for r in kanji_meta}
    for s in strokes:
        ch = s["character"]
        meta = by_grade.get(ch)
        if meta is None:
            continue
        g = meta.get("grade")
        level = "unlisted" if g is None else ("N5" if g <= 2 else "N4" if g <= 4 else "N3" if g <= 6 else "N2+")
        rows.append({
            "character_literal": ch, "script_type": "kanji",
            "grade": g, "classical_radical": meta.get("classical_radical"),
            "skip_code": meta.get("skip_code"),
            "accepted_stroke_count": meta.get("stroke_count") or s["stroke_count"],
            "target_level": level,
            "stroke_paths_json": {"canvas": s["canvas"], "paths": s["paths"]},
            "source_id": "kanjidic2+kanjivg",
        })
    return rows


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--smoke", action="store_true")
    mode.add_argument("--full", action="store_true")
    ap.add_argument("--force-parsers", action="store_true")
    args = ap.parse_args(argv)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    grades = "1,2" if args.smoke else ""
    run_parser("parsers/parse_kanjidic2.py", *([f"--grades={grades}"] if grades else []),
               force=args.force_parsers, out_name="kanji_meta.jsonl")
    run_parser("parsers/parse_jmdict.py", "--limit", "2000" if args.smoke else "0",
               force=args.force_parsers, out_name="lexical_items.jsonl")
    run_parser("parsers/parse_tatoeba.py", "--max-sentences", "20000" if args.smoke else "0",
               force=args.force_parsers, out_name="sentence_pairs.jsonl")
    run_parser("parsers/parse_kanjivg.py", "--kana", "--from-kanji-meta", "--from-sentences",
               force=args.force_parsers, out_name="stroke_paths.jsonl")

    attribution = load_ledger_attribution()
    valid_sources = {a["source_id"] for a in attribution}
    kanji_meta = list(read_jsonl(OUT_DIR / "kanji_meta.jsonl"))
    grade_by_char = {r["character"]: r.get("grade") for r in kanji_meta}
    strokes = list(read_jsonl(OUT_DIR / "stroke_paths.jsonl"))
    pairs = list(read_jsonl(OUT_DIR / "sentence_pairs.jsonl"))
    lexical = list(read_jsonl(OUT_DIR / "lexical_items.jsonl"))

    readings: dict[str, tuple] = {}
    with (OUT_DIR / "headword_readings.tsv").open(encoding="utf-8") as f:
        for line in f:
            surface, joined = line.rstrip("\n").split("\t")
            readings.setdefault(surface, tuple(joined.split("|")))

    def kun_prefix_map(meta_rows):
        m: dict[str, set[str]] = {}
        for r in meta_rows:
            prefixes = set()
            for kun in r.get("kunyomi", []):
                head = kun.rstrip("-").split(".")[0]
                if head and all(0x3041 <= ord(c) <= 0x309F for c in head):
                    prefixes.add(head)
            m[r["character"]] = prefixes
        return m

    kun_prefixes = kun_prefix_map(kanji_meta)
    cap_blocks = 60 if args.smoke else 10**9
    cap_lex = 300 if args.smoke else 10**9
    pool_glosses = [p["translation_gloss"] for p in pairs]
    blocks = build_blocks(pairs, readings, kun_prefixes, grade_by_char, valid_sources,
                          cap_blocks, pool_glosses)
    lex_rows = build_lexical(lexical, grade_by_char, cap_lex)
    char_rows = build_characters(strokes, kanji_meta, grade_by_char)

    def dump(name, rows):
        with (OUT_DIR / name).open("w", encoding="utf-8", newline="\n") as f:
            for r in rows:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")

    dump("candidate_blocks.jsonl", blocks)
    dump("candidate_lexical_items.jsonl", lex_rows)
    dump("candidate_script_characters.jsonl", char_rows)
    dump("attribution.jsonl", attribution)

    n_pass = sum(1 for b in blocks if b["gate_status"] == "PASS")
    kana_n = sum(1 for c in char_rows if c["script_type"] == "kana")
    kanji_n = sum(1 for c in char_rows if c["script_type"] == "kanji")
    log(f"build_candidates[{('smoke' if args.smoke else 'full')}]: "
        f"blocks {len(blocks)} ({n_pass} PASS) | lexical {len(lex_rows)} | "
        f"characters {kana_n} kana + {kanji_n} kanji | attribution {len(attribution)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
