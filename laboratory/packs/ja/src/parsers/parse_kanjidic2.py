"""Parse the EDRDG kanji dump (raw_data/kanjidic2.xml.gz) into kanji metadata.

Schema reality check (probed 2026-12-13 against the official served archive,
2999 <grade> nodes, DTD `<!ELEMENT character (literal,codepoint,radical,misc,
dic_number?,query_code?,reading_meaning?)>`):

- this archive uses the CLASSIC layout:      <misc><grade>, <stroke_count>,
  <radical><rad_value rad_type="classical">, <reading_meaning><rmgroup>
  <reading r_type="ja_on|ja_kun">, <meaning> (no m_lang = English),
  <query_code><q_code qc_type="skip">.
- a defensive branch also supports the modern KANJIDIC2 layout
  (<radicals>, direct <grade>, <senses>, <readings><r_value>, <query_codes>)
  in case EDRDG rotates the schema again.

Per spec 01, `kanji_meta.stroke_count` is strictly the FIRST <stroke_count>
(`_int_first` reads exactly one node, never sums/averages duplicate counts).
That first value can be the Chinese variant count (e.g. 5 for 牙, which has 4
strokes in Japanese) because KANJIDIC2 lists every variant. The release DB
therefore takes `accepted_stroke_count` from the shipped KanjiVG geometry, so
the number a learner sees always matches the number of strokes they trace
(107 jōyō glyphs differ, all with the Japanese count present in KANJIDIC2).

M2 hygiene (audit items T1/T2): `nanori` (name readings, r_type="ja_nanori")
and `rad_name` (radical display names) are STRIPPED. They are not lexical
readings and must never reach the furigana aligner; only ja_on/ja_kun survive.

Output: out/kanji_meta.jsonl
Usage:
    python src/parsers/parse_kanjidic2.py --grades 1,2
"""

from __future__ import annotations

import argparse
import json
import gzip
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lab_common import OUT_DIR, RAW_DIR, log  # noqa: E402


def _first_text(el, *paths):
    for p in paths:
        node = el.find(p)
        if node is not None and node.text and node.text.strip():
            return node.text.strip()
    return None


def _int_first(el, *paths):
    v = _first_text(el, *paths)
    return int(v) if v and v.isdigit() else None


def parse(grades: set[int] | None, path: Path | None = None):
    src = path or RAW_DIR / "kanjidic2.xml.gz"
    if not src.exists():
        raise SystemExit(f"Missing bulk dump {src}. Run src/download_sources.py --only kanjidic2 first.")

    rows = []
    with gzip.open(src, "rb") as fh:
        for _, el in ET.iterparse(fh, events=("end",)):
            if el.tag != "character":
                continue
            char = _first_text(el, "literal")
            if not char:
                el.clear()
                continue

            grade = _int_first(el, "misc/grade", "grade")
            strokes = _int_first(el, "misc/stroke_count", "stroke_count/value", "stroke_count")
            radical = _int_first(
                el, "radical/rad_value[@rad_type='classical']",
                "radicals/rad_value[@rad_type='classical']",
                "radical/rad_value", "radicals/rad_value",
            )
            skip = _first_text(
                el, "query_code/q_code[@qc_type='skip']",
                "query_codes/qc_form[@qc_type='SKIP']",
            )

            # T1/T2: keep ONLY on/kun lexical readings. Nanori (name readings)
            # and radical display names (rad_name) are deliberate non-readings
            # and are stripped before they can pollute the ruby aligner.
            readings = el.findall("reading_meaning/rmgroup/reading") + \
                el.findall("readings/r_value")
            onyomi = [r.text for r in readings
                      if r.get("r_type") in ("ja_on", "on") and r.text]
            kunyomi = [r.text for r in readings
                       if r.get("r_type") in ("ja_kun", "kun") and r.text]

            meanings = [m.text for m in el.findall("reading_meaning/meaning")
                        if m.text and m.get("m_lang") is None]
            if not meanings:
                meanings = [s.text for s in el.findall("senses/sense_value")
                            if s.text and s.get("s_type") == "en"]

            if grades is None or grade in grades:
                rows.append({
                    "character": char,
                    "grade": grade,
                    "stroke_count": strokes,
                    "classical_radical": radical,
                    "onyomi": onyomi,
                    "kunyomi": kunyomi,
                    "skip_code": skip,
                    "meanings_en": meanings[:4],
                })
            el.clear()
    return rows


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--grades", default="", help="Comma list, e.g. '1,2'. Empty = all characters.")
    args = ap.parse_args(argv)

    grades = {int(g) for g in args.grades.split(",") if g.strip()} or None
    rows = parse(grades)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with (OUT_DIR / "kanji_meta.jsonl").open("w", encoding="utf-8", newline="\n") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    log(f"parse_kanjidic2: {len(rows):,} kanji rows")
    return 0


if __name__ == "__main__":
    sys.exit(main())
