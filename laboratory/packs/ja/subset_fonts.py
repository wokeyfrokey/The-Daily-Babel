"""Subset Noto Serif JP / Noto Sans JP for the N5-N1 Japanese app font stack.

Target coverage
---------------
- The canonical 92 base kana (46 hiragana + 46 katakana), exactly matching
  parse_kanjivg.KANA_BASE and the 92 kana rows in daily_babel.db.
- All 2136 jōyō kanji (KANJIDIC2 grades 1-6 plus grade 8), which is the
  N5-N1 inventory. N5-N1 JLPT kanji are a subset of jōyō, so this single
  font build serves every tier without shipping two CJK font families.
- Common Japanese punctuation used by newspaper copy.

Output is written to Android `res/font/` as static TrueType files (Android
does not load WOFF2 from res/font). Variable axes are pinned to wght=400 before
subsetting to keep the two files comfortably under the 4 MB budget.

Usage:
    python laboratory/packs/ja/subset_fonts.py
    python laboratory/packs/ja/subset_fonts.py --check
    python laboratory/packs/ja/subset_fonts.py --font-dir path/to/fonts

Font sources are SIL OFL 1.1. They are cached under raw_data/fonts/ (gitignored)
and re-downloaded from the Google Fonts repository when absent.
"""

from __future__ import annotations

import argparse
import json
import sys
import urllib.request
from pathlib import Path

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

PACK = Path(__file__).resolve().parent                 # laboratory/packs/ja
REPO = PACK.parents[2]                                  # the-daily-babel/
OUT_DIR = REPO / "clients" / "android-app" / "src" / "main" / "res" / "font"
ASSET_FONT_DIR = REPO / "clients" / "android-app" / "src" / "main" / "assets" / "fonts"
CACHE_DIR = PACK / "raw_data" / "fonts"
JOYO_FILE = PACK / "joyo_kanji.txt"
MAX_TOTAL_BYTES = 4 * 1024 * 1024

KANA_BASE = (
    "あいうえおかきくけこさしすせそたちつてとなにぬねの"
    "はひふへほまみむめもやゆよらりるれろわをん"
    "アイウエオカキクケコサシスセソタチツテトナニヌネノ"
    "ハヒフヘホマミムメモヤユヨラリルレロワヲン"
)
assert len(KANA_BASE) == 92 and len(set(KANA_BASE)) == 92

PUNCTUATION = "。、！？「」『』・ー…‥（）［］｛｝【】〈〉《》〔〕・：；〜"

FONT_SPECS = (
    {
        "family": "Noto Serif JP",
        "source": "NotoSerifJP[wght].ttf",
        "output": "noto_serif_jp_subset.ttf",
        "url": "https://raw.githubusercontent.com/google/fonts/main/ofl/notoserifjp/NotoSerifJP%5Bwght%5D.ttf",
    },
    {
        "family": "Noto Sans JP",
        "source": "NotoSansJP[wght].ttf",
        "output": "noto_sans_jp_subset.ttf",
        "url": "https://raw.githubusercontent.com/google/fonts/main/ofl/notosansjp/NotoSansJP%5Bwght%5D.ttf",
    },
)
OFL_URL = "https://raw.githubusercontent.com/google/fonts/main/ofl/notosansjp/OFL.txt"


def load_joyo(path: Path = JOYO_FILE) -> str:
    if not path.exists():
        raise SystemExit(f"Missing {path}; generate it from KANJIDIC2 grades 1-6/8.")
    chars = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            chars.append(line)
    joined = "".join(chars)
    if len(joined) != 2136 or len(set(joined)) != 2136:
        raise SystemExit(
            f"{path}: expected 2136 unique jōyō kanji, got {len(joined)}/{len(set(joined))}"
        )
    return joined


def charset() -> str:
    return KANA_BASE + load_joyo() + PUNCTUATION


def download(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(
        url, headers={"User-Agent": "DailyBabelFontSubsetter/1.0 (SIL OFL build)"}
    )
    tmp = dest.with_suffix(dest.suffix + ".part")
    print(f"downloading {url}")
    with urllib.request.urlopen(req, timeout=180) as resp, tmp.open("wb") as fh:
        while True:
            chunk = resp.read(1 << 20)
            if not chunk:
                break
            fh.write(chunk)
    tmp.replace(dest)


def subset_font(src: Path, dst: Path, characters: str) -> None:
    font = TTFont(src)
    if "fvar" in font:
        # Pin a single text weight: the variable axis roughly doubles size for
        # zero benefit in a body-copy newspaper font.
        instantiateVariableFont(font, {"wght": 400}, inplace=True, updateFontNames=True)

    opts = Options()
    opts.flavor = None                 # plain TTF for Android res/font
    opts.desubroutinize = True
    opts.hinting = False
    opts.name_legacy = False
    opts.name_languages = ["en"]
    opts.layout_features = ["kern", "liga", "vert", "vrt2"]
    opts.symbol_cmap = False
    opts.notdef_outline = False
    opts.recalc_bounds = True
    opts.drop_tables += ["DSIG"]

    subsetter = Subsetter(options=opts)
    subsetter.populate(unicodes={ord(c) for c in characters})
    subsetter.subset(font)
    dst.parent.mkdir(parents=True, exist_ok=True)
    font.save(dst)
    font.close()


def audit_cmap(path: Path, characters: str) -> list[str]:
    """Return human-readable defects for glyphs that would render as tofu."""
    wanted = sorted(set(characters))
    font = TTFont(path)
    try:
        cmap = font.getBestCmap()
        glyf = font["glyf"] if "glyf" in font else None
        missing = [c for c in wanted if ord(c) not in cmap]
        notdef = [c for c in wanted if ord(c) in cmap and cmap[ord(c)] == ".notdef"]
        empty = []
        if glyf is not None:
            empty = [c for c in wanted
                     if ord(c) in cmap and cmap[ord(c)] != ".notdef"
                     and glyf[cmap[ord(c)]].numberOfContours == 0]
    finally:
        font.close()
    defects = []
    for label, items in (("missing from cmap", missing), ("mapped to .notdef", notdef),
                         ("empty outline", empty)):
        if items:
            sample = "".join(items[:20])
            defects.append(f"{path.name}: {len(items)} glyphs {label} ({sample})")
    return defects


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--font-dir", type=Path, default=CACHE_DIR,
                    help="Directory containing the original Noto TTFs (download cache).")
    ap.add_argument("--out-dir", type=Path, default=OUT_DIR)
    ap.add_argument("--no-download", action="store_true")
    ap.add_argument("--check", action="store_true",
                    help="Only verify existing outputs are present and under budget.")
    args = ap.parse_args(argv)

    chars = charset()
    print(f"glyph request: {len(KANA_BASE)} kana + {len(load_joyo())} jōyō kanji "
          f"+ {len(PUNCTUATION)} punctuation = {len(set(chars))} unique codepoints")

    outputs = []
    for spec in FONT_SPECS:
        out = args.out_dir / spec["output"]
        outputs.append(out)
        if args.check:
            continue
        src = args.font_dir / spec["source"]
        if not src.exists():
            if args.no_download:
                raise SystemExit(f"Missing {src} (re-run without --no-download)")
            download(spec["url"], src)
        print(f"subsetting {spec['family']} -> {out.relative_to(REPO)}")
        subset_font(src, out, chars)

    if not args.check:
        ofl = CACHE_DIR / "OFL.txt"
        if not ofl.exists() and not args.no_download:
            try:
                download(OFL_URL, ofl)
            except Exception as exc:  # license copy is nice-to-have; font build still valid
                print(f"warning: OFL download failed: {exc}")
        if ofl.exists():
            ASSET_FONT_DIR.mkdir(parents=True, exist_ok=True)
            (ASSET_FONT_DIR / "OFL.txt").write_text(
                "Noto Serif JP / Noto Sans JP are licensed under the SIL Open "
                "Font License 1.1.\n\n" + ofl.read_text(encoding="utf-8"),
                encoding="utf-8",
            )
            print(f"wrote {ASSET_FONT_DIR.relative_to(REPO)}/OFL.txt")

    sizes = {}
    missing = []
    for spec, out in zip(FONT_SPECS, outputs):
        if out.exists():
            sizes[spec["family"]] = out.stat().st_size
        else:
            missing.append(str(out))
    if missing:
        print("MISSING:", ", ".join(missing))
        return 1

    defects = []
    if args.check:
        # `--check` must be able to prove "no tofu", not just file size: a
        # subset can be small and still lack a jōyō glyph or map it to .notdef.
        for out in outputs:
            defects.extend(audit_cmap(out, chars))
        if defects:
            for d in defects:
                print("FONT GLYPH DEFECT:", d)
            return 1
        print(f"cmap audit: {len(set(chars))} requested codepoints present in both TTFs "
              "(no missing, no .notdef, no empty outlines)")

    total = sum(sizes.values())
    for family, size in sizes.items():
        print(f"  {family:16s} {size / 1024 / 1024:6.2f} MiB")
    print(f"  {'TOTAL':16s} {total / 1024 / 1024:6.2f} MiB (budget {MAX_TOTAL_BYTES / 1024 / 1024:.0f} MiB)")
    if total >= MAX_TOTAL_BYTES:
        print("ERROR: subset fonts exceed the 4 MiB Android budget")
        return 1
    print(json.dumps({"total_bytes": total, "files": {k: v for k, v in sizes.items()}},
                     ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
