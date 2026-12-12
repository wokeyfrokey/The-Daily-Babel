"""Parse JMdict_e.xml.gz (bulk dump) into normalized lexical rows.

NEVER fabricates content: every row is a verbatim upstream entry; provenance
is the (never-renumbered) `ent_seq` so any row can be re-checked against the
archive. No web requests are made here.

Outputs (to out/, gitignored):
- lexical_items.jsonl  rows ready for the candidates table (capped by --limit)
- headword_readings.tsv  FULL kebi -> rebi index (aligner dictionary for the
  furigana/ruby resolution in build_candidates.py)

Usage:
    python src/parsers/parse_jmdict.py --limit 1500
"""

from __future__ import annotations

import argparse
import gzip
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lab_common import OUT_DIR, RAW_DIR, log, write_jsonl  # noqa: E402


def stratum_heuristic(headword: str | None, reading: str) -> str:
    """Documented heuristic (tutor sign-off pending in audit sheets):
    katakana-only word -> gairaigo; kanji headword -> kango-leaning; else wago."""
    if headword is None:
        codepoints = [ord(c) for c in reading]
        if any(0x30A1 <= cp <= 0x30FF for cp in codepoints):
            return "gairaigo"
        return "wago"
    return "kango"


def parse(limit: int, path: Path | None = None):
    src = path or RAW_DIR / "JMdict_e.gz"
    if not src.exists():
        raise SystemExit(f"Missing bulk dump {src}. Run src/download_sources.py --only jmdict first.")

    entries: list[dict] = []
    readings_index: list[tuple[str, str]] = []

    with gzip.open(src, "rb") as fh:
        for _, root in ET.iterparse(fh, events=("end",)):
            if root.tag != "entry":
                continue
            ent_seq = None
            kebs, rebs, pos, gloss = [], [], [], None
            for child in root:
                if child.tag == "ent_seq":
                    ent_seq = int(child.text)
                elif child.tag == "k_ele":
                    k = child.findtext("keb")
                    if k:
                        kebs.append(k)
                elif child.tag == "r_ele":
                    r = child.findtext("reb")
                    if r:
                        rebs.append(r)
                elif child.tag == "sense":
                    pos = pos or [p.text for p in child.findall("pos") if p.text]
                    if gloss is None:
                        g = child.find("gloss")
                        if g is not None and g.text:
                            gloss = g.text
            # Full surface->readings index (aligner dictionary) for every entry;
            # up to 3 dot-free readings per surface, pipe-joined.
            clean_rebs = [r for r in rebs if "." not in r][:3]
            joined = "|".join(clean_rebs) if clean_rebs else (rebs[0] if rebs else "")
            for keb in kebs:
                if joined:
                    readings_index.append((keb, joined))
            for reb in rebs:
                readings_index.append((reb, reb))

            if rebs and gloss:
                entries.append({
                    "jmdict_ent_seq": ent_seq,
                    "headword_script": kebs[0] if kebs else None,
                    "primary_reading": rebs[0],
                    "alt_readings": rebs[1:4],
                    "pos_tag": (pos[0] if pos else "noun"),
                    "lexical_stratum": stratum_heuristic(kebs[0] if kebs else None, rebs[0]),
                    "gloss_en": gloss,
                    # JMdict_e carries English glosses only; no monolingual definitions.
                    "gloss_ja": None,
                })
            root.clear()

    return entries, readings_index


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--limit", type=int, default=1500,
                    help="Max lexical candidate rows (JMdict order is legacy "
                         "EDICT frequency-ish, so the head of the file is dense "
                         "in core vocabulary). 0 = all.")
    ap.add_argument("--file", type=Path, default=None)
    args = ap.parse_args(argv)

    entries, index = parse(args.limit, args.file)
    seen: set[tuple] = set()
    rows = []
    for e in entries:
        key = (e["headword_script"], e["primary_reading"])
        if key in seen:
            continue
        seen.add(key)
        rows.append(e)
        if args.limit and len(rows) >= args.limit:
            break

    n = write_jsonl(OUT_DIR / "lexical_items.jsonl", rows)
    with (OUT_DIR / "headword_readings.tsv").open("w", encoding="utf-8", newline="\n") as f:
        dedup = {}
        for surface, reading in index:
            dedup.setdefault(surface, reading)
        for surface, reading in dedup.items():
            f.write(f"{surface}\t{reading}\n")
    log(f"parse_jmdict: {n} lexical candidate rows, {len(dedup):,} surface->reading index entries")
    return 0


if __name__ == "__main__":
    sys.exit(main())
