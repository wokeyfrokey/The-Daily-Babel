"""Parse KanjiVG SVG stroke paths into ordered, normalized path JSON.

Source: official release archive (kanjivg-*-main.zip) in raw_data/ (gitignored).
File naming is a 5-digit zero-padded codepoint per character, which covers
BOTH kanji (kanji/04e00.svg = 一) and kana (kanji/03042.svg = あ).

Normalization (verified against r20260714): every SVG declares its own
viewBox (e.g. "0 0 109 109"). Coordinates are transformed per-axis as
(x - min_x) / width and (y - min_y) / height into a 0.0..1.0 space. Command
letters and relative/absolute semantics are preserved.

Stroke selection: paths whose id ends in -sN or -N (e.g. kvg:03042-s1),
ordered by N; stroke-number <text> nodes and decomposition groups are ignored.

Outputs: out/stroke_paths.jsonl
Usage:
    python src/parsers/parse_kanjivg.py --kana --from-kanji-meta --from-sentences
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lab_common import OUT_DIR, RAW_DIR, is_kanji, log  # noqa: E402

SVG = "{http://www.w3.org/2000/svg}"
NUM = re.compile(r"-?\d*\.?\d+(?:e[-+]?\d+)?", re.IGNORECASE)
STROKE_ID = re.compile(r"-(?:s)?(\d+)$")
ARITY = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "S": 4, "Q": 4, "T": 2, "A": 7, "Z": 0}

# Canonical base inventory ONLY (spec 07 DoD: 92 = 46 hiragana + 46 katakana).
# Deliberately excludes the punctuation glyphs ・(U+30FB) ー(U+30FC) ヽ(U+30FD)
# ヾ(U+30FE), the archaic kana ゐゑヰヱ and ヷヸヹヺ, all small kana, and all
# voiced/semi-voiced forms: those are not "base" glyphs and would become SRS
# items with no standalone reading.
KANA_BASE = (
    "あいうえおかきくけこさしすせそたちつてとなにぬねの"
    "はひふへほまみむめもやゆよらりるれろわをん"
    "アイウエオカキクケコサシスセソタチツテトナニヌネノ"
    "ハヒフヘホマミムメモヤユヨラリルレロワヲン"
)
assert len(KANA_BASE) == 92 and len(set(KANA_BASE)) == 92, "KANA_BASE must be 92 unique glyphs"
KANA_SET = frozenset(KANA_BASE)


def normalize_path(d: str, min_x: float, min_y: float, w: float, h: float) -> str:
    """Rewrite a path 'd' into the 0..1 coordinate space using the file viewBox."""
    def fmt(v: float) -> str:
        s = f"{v:.5f}".rstrip("0").rstrip(".")
        return s if s not in ("-0", "") else "0"

    out = []
    for index, segment in enumerate(re.findall(r"[A-Za-z][^A-Za-z]*", d)):
        cmd = segment[0]
        base = cmd.upper()
        arity = ARITY.get(base)
        if arity is None:
            raise ValueError(f"Unsupported SVG path command: {cmd!r}")
        nums = [float(x) for x in NUM.findall(segment[1:])]
        rel = cmd.islower()
        scaled: list[str] = []
        i = 0
        while i < len(nums):
            if base == "Z":
                break
            if base == "A":
                group = nums[i:i + 7]
                if len(group) == 7 and not rel:
                    group = [group[0] / w, group[1] / h, group[2], group[3], group[4],
                             (group[5] - min_x) / w, (group[6] - min_y) / h]
                elif len(group) == 7 and rel:
                    group = [group[0] / w, group[1] / h, group[2], group[3], group[4],
                             group[5] / w, group[6] / h]
                scaled.extend(fmt(v) for v in group)
                i += 7
                continue
            group = nums[i:i + arity]
            if not rel and base not in ("Z",):
                if base == "H":
                    group = [(g - min_x) / w for g in group]
                elif base == "V":
                    group = [(g - min_y) / h for g in group]
                else:
                    group = [((g - min_x) / w if k % 2 == 0 else (g - min_y) / h)
                             for k, g in enumerate(group)]
            else:  # relative: deltas scale, no offset
                group = [((g / w) if k % 2 == 0 else (g / h)) for k, g in enumerate(group)]
            scaled.extend(fmt(v) for v in group)
            i += arity
        if index == 0 and cmd == "m":
            # KanjiVG opens each stroke with a relative `m` from the path origin.
            # A consumer that treats the first pair as a delta from the current
            # point already resolves it to the same coordinate, and the renderer
            # only accepts absolute `M` here, so emit M (the deltas were scaled
            # without an offset above, exactly as an absolute point).
            cmd = "M"
        out.append(cmd + " ".join(scaled))
    return "".join(out)


def character_from_name(name: str) -> str | None:
    stem = Path(name.replace("\\", "/")).stem
    if not re.fullmatch(r"[0-9A-Fa-f]{5}", stem):
        return None
    return chr(int(stem, 16))


def parse_svg(data: bytes) -> list[dict]:
    root = ET.fromstring(data)
    vb = (root.get("viewBox") or "0 0 109 109").split()
    min_x, min_y, w, h = (float(v) for v in vb[:4])
    strokes: dict[int, str] = {}
    for elem in root.iter():
        if not elem.tag.endswith("path"):
            continue
        m = STROKE_ID.search(elem.get("id", ""))
        d = elem.get("d")
        if m and d:
            strokes[int(m.group(1))] = d
    return [
        {"n": i + 1, "d": normalize_path(d, min_x, min_y, w, h)}
        for i, d in enumerate(strokes[k] for k in sorted(strokes))
    ]


def load_targets(args) -> set[str]:
    chars: set[str] = set()
    if args.characters:
        chars.update(args.characters)
    if args.kana:
        # Canonical base inventory only — see KANA_BASE above. Restricting here
        # (not just at emit time) guarantees stroke_paths.jsonl can never carry
        # ・ ー ヽ ヾ or archaic kana, whatever the sentence corpus contains.
        chars.update(KANA_BASE)
    if args.from_kanji_meta and (OUT_DIR / "kanji_meta.jsonl").exists():
        with (OUT_DIR / "kanji_meta.jsonl").open(encoding="utf-8") as f:
            for line in f:
                ch = json.loads(line).get("character")
                if ch:
                    chars.add(ch)
    if args.from_sentences and (OUT_DIR / "sentence_pairs.jsonl").exists():
        with (OUT_DIR / "sentence_pairs.jsonl").open(encoding="utf-8") as f:
            for line in f:
                for ch in json.loads(line).get("target_text", ""):
                    if ch in KANA_SET:                       # canonical base kana only
                        chars.add(ch)
                    elif is_kanji(ch):                       # real CJK ideographs only
                        chars.add(ch)
    return chars


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--zip", type=Path, default=None)
    ap.add_argument("--kana", action="store_true")
    ap.add_argument("--characters", default="")
    ap.add_argument("--from-kanji-meta", action="store_true")
    ap.add_argument("--from-sentences", action="store_true")
    args = ap.parse_args(argv)

    zp = args.zip or next(iter(sorted(RAW_DIR.glob("kanjivg-*-main.zip"))), None)
    if zp is None or not Path(zp).exists():
        raise SystemExit("KanjiVG release zip not found in raw_data/. Run download_sources.py --only kanjivg.")

    targets = load_targets(args)
    if not targets:
        raise SystemExit("No target characters selected (use --kana / --characters / --from-kanji-meta).")

    with zipfile.ZipFile(zp) as z:
        by_char = {}
        for name in z.namelist():
            if not name.endswith(".svg"):
                continue
            ch = character_from_name(name)
            if ch and ch in targets:
                by_char[ch] = name

        rows, missing = [], []
        for ch in sorted(targets):
            # Emit-time guard: the release DB may only carry the canonical 92
            # base kana (never ・ ー ヽ ヾ archaic/small/voiced forms) and real
            # CJK ideographs. Anything else is discarded even if explicitly
            # requested via --characters.
            cp = ord(ch)
            is_kana_char = 0x3041 <= cp <= 0x30FF or cp == 0x30FC
            if is_kana_char and ch not in KANA_SET:
                missing.append(ch)
                continue
            if not is_kana_char and not is_kanji(ch):
                missing.append(ch)
                continue
            name = by_char.get(ch)
            strokes = []
            if name is not None:
                try:
                    strokes = parse_svg(z.read(name))
                except Exception as exc:
                    log(f"parse_kanjivg: {name} failed: {type(exc).__name__}: {exc}")
            if strokes:
                rows.append({
                    "character": ch,
                    "codepoint": f"U+{ord(ch):04X}",
                    "stroke_count": len(strokes),
                    "paths": strokes,
                    "canvas": "0.0..1.0 normalized from per-file SVG viewBox",
                    "source": "kanjivg",
                })
            else:
                missing.append(ch)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with (OUT_DIR / "stroke_paths.jsonl").open("w", encoding="utf-8", newline="\n") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")

    kana_done = sum(1 for r in rows if 0x3041 <= ord(r["character"]) <= 0x30FF)
    log(f"parse_kanjivg: {len(rows)} characters ({kana_done} kana) -> out/stroke_paths.jsonl; "
        f"{len(missing)} requested characters absent upstream, e.g. {missing[:8]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
