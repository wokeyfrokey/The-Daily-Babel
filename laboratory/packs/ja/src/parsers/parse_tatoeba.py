"""Join Tatoeba per-language bulk exports into Japanese→English sentence pairs.

Files consumed (all official per-language exports, never scraping):
- jpn_sentences.tsv.bz2      id \t lang \t text
- jpn-eng_links.tsv.bz2      jpn_id \t eng_id
- eng_sentences_detailed.tsv.bz2  id \t lang \t text \t creator \t ...

Every emitted row keeps `external_sentence_id` (the upstream Tatoeba id) so
each block is independently checkable at https://tatoeba.org/en/sentences/show/<id>.

Output: out/sentence_pairs.jsonl
Usage:
    python src/parsers/parse_tatoeba.py --max-sentences 4000

The production pipeline always passes `--max-sentences 0`: `build_candidates.py`
slices the historical 20k prefix itself for `--smoke` curation, because the N5
Reference Linker pool has to be selected from the whole bank.
"""

from __future__ import annotations

import argparse
import bz2
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lab_common import OUT_DIR, RAW_DIR, log  # noqa: E402


def read_tsv(path: Path):
    with bz2.open(path, "rt", encoding="utf-8") as f:
        for line in f:
            yield line.rstrip("\n").split("\t")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--max-sentences", type=int, default=0,
                    help="Cap emitted pairs (0 = all linked sentences).")
    args = ap.parse_args(argv)

    jpn_file = RAW_DIR / "jpn_sentences.tsv.bz2"
    links_file = RAW_DIR / "jpn-eng_links.tsv.bz2"
    eng_file = RAW_DIR / "eng_sentences_detailed.tsv.bz2"
    for p in (jpn_file, links_file, eng_file):
        if not p.exists():
            raise SystemExit(f"Missing {p.name} in raw_data/. Run download_sources.py --only tatoeba.")

    texts: dict[str, str] = {}
    for row in read_tsv(jpn_file):
        if len(row) >= 3 and row[1] == "jpn":
            texts[row[0]] = row[2]
    log(f"parse_tatoeba: {len(texts):,} Japanese sentences")

    pairs: dict[str, list[str]] = {}
    for row in read_tsv(links_file):
        if len(row) >= 2 and row[0] in texts:
            pairs.setdefault(row[0], []).append(row[1])
    log(f"parse_tatoeba: {len(pairs):,} sentences have >=1 English link")

    wanted = {eid for ids in pairs.values() for eid in ids}
    eng_text: dict[str, str] = {}
    for row in read_tsv(eng_file):
        if len(row) >= 3 and row[0] in wanted:
            eng_text[row[0]] = row[2]
            if len(eng_text) == len(wanted):
                break
    log(f"parse_tatoeba: resolved {len(eng_text):,}/{len(wanted):,} English translations")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    n = 0
    with (OUT_DIR / "sentence_pairs.jsonl").open("w", encoding="utf-8", newline="\n") as f:
        for jpn_id in sorted(pairs, key=int):
            translations = [eng_text[e] for e in pairs[jpn_id] if e in eng_text]
            if not translations:
                continue
            f.write(json.dumps({
                "external_sentence_id": jpn_id,
                "target_text": texts[jpn_id],
                "translation_gloss": translations[0],
                "alt_translations": translations[1:4],
                "eng_sentence_ids": [e for e in pairs[jpn_id] if e in eng_text],
            }, ensure_ascii=False) + "\n")
            n += 1
            if args.max_sentences and n >= args.max_sentences:
                break

    log(f"parse_tatoeba: {n:,} linked pairs -> out/sentence_pairs.jsonl")
    return 0


if __name__ == "__main__":
    sys.exit(main())
