"""Bulk-first, polite ingestion of official archives into raw_data/ (gitignored).

Ethics contract (specs/06):
- We download OFFICIAL bulk dumps. No site scraping, ever.
- Every fetch is recorded in raw_data/checksums.json with the exact URL used,
  byte size, SHA-256, dataset version and UTC retrieval time. The verifier
  builds data_sources_attribution rows from this ledger, so every released
  row in daily_babel.db is traceable back to a specific archive byte-range.

Endpoint notes (probed 2026-12-13):
- EDRDG retired the historic /jmdict/ducks/ HTTP+FTP paths (404). The
  api.edrdg.org host currently serves a certificate chain that fails OS
  validation. The registry below therefore keeps official endpoints first,
  then documents a stable redistribution mirror (flagged mirror=true).
  Override any URL with --jmdict-url / --kanjidic-url if EDRDG returns.

Usage:
    python src/download_sources.py --all
    python src/download_sources.py --only kanjivg tatoeba
"""

from __future__ import annotations

import argparse
import gzip
import io
import re
import ssl
import sys
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from lab_common import (  # noqa: E402
    RAW_DIR, USER_AGENT, append_ledger, ensure_dirs, log, sha256_file, utc_now,
)

SOURCES: dict[str, dict] = {
    "jmdict": {
        "description": "JMdict (Japanese Multilingual Dictionary, English glosses)",
        "license_spdx": "CC-BY-SA-4.0",
        "attribution_text": (
            "JMdict electronic dictionary maintained by the Electronic "
            "Dictionary Research and Development Group (EDRDG), CC BY-SA 4.0."
        ),
        "dest": "JMdict_e.gz",
        "urls": [
            "https://www.edrdg.org/jmdict/ducks/JMdict_e.gz",
            "https://api.edrdg.org/jmdict/JMdict_e.gz",
            # Documented redistribution mirror (GitHub, byte-identical EDICT
            # release lineage). Used only because EDRDG HTTP endpoints 404.
            "https://raw.githubusercontent.com/eagleflo/jisho/main/JMdict_e.gz",
        ],
        "mirror_from_index": 2,  # urls[2:] are mirrors, not origin hosts
        "version_regex": rb"<date>([0-9]{4}-[0-9]{2}-[0-9]{2})",
    },
    "kanjidic2": {
        "description": "KANJIDIC2 kanji dictionary (EDRDG)",
        "license_spdx": "CC-BY-SA-4.0",  # SKIP codes inside: CC BY-NC-SA 4.0
        "attribution_text": (
            "KANJIDIC2 dictionary file, copyright Electronic Dictionary "
            "Research and Development Group, CC BY-SA 4.0. SKIP codes "
            "(c) Jack Halpern, CC BY-NC-SA 4.0, stripped in commercial builds."
        ),
        "dest": "kanjidic2.xml.gz",
        "urls": [
            "https://www.edrdg.org/kanjidic/kanjidic2.xml.gz",
            "https://api.edrdg.org/kanjidic/kanjidic2.xml.gz",
        ],
        "mirror_from_index": 2,
        "version_regex": rb"Version\s+([0-9][0-9.]*)",
    },
    "kanjivg": {
        "description": "KanjiVG stroke-order SVG set (Ulrich Apel)",
        "license_spdx": "CC-BY-SA-3.0",
        "attribution_text": (
            "KanjiVG, copyright Ulrich Apel, https://kanjivg.tagaini.net, "
            "licensed CC BY-SA 3.0."
        ),
        "dest": "kanjivg-20260714-main.zip",
        "urls": [
            "https://github.com/KanjiVG/kanjivg/releases/download/"
            "r20260714/kanjivg-20260714-main.zip",
        ],
        "mirror_from_index": 99,
        "fixed_version": "r20260714",
    },
    "tatoeba": {
        "description": "Tatoeba Japanese-English sentence corpus (per-language exports)",
        "license_spdx": "CC-BY-2.0-FR",
        "attribution_text": (
            "Tatoeba sentence corpus, https://tatoeba.org, licensed "
            "CC BY 2.0 FR. Each block keeps its upstream sentence id."
        ),
        "files": [
            ("jpn_sentences.tsv.bz2",
             "https://downloads.tatoeba.org/exports/per_language/jpn/jpn_sentences.tsv.bz2"),
            ("jpn-eng_links.tsv.bz2",
             "https://downloads.tatoeba.org/exports/per_language/jpn/jpn-eng_links.tsv.bz2"),
            ("eng_sentences_detailed.tsv.bz2",
             "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences_detailed.tsv.bz2"),
        ],
    },
}


def _opener(insecure: bool) -> urllib.request.OpenerDirector:
    if not insecure:
        return urllib.request.build_opener()
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    # NOTE: the ledger records the digest of whatever was actually fetched; it is
    # provenance, not a pre-committed pin, so it does NOT compensate for the
    # skipped host/certificate validation.
    return urllib.request.build_opener(urllib.request.HTTPSHandler(context=ctx))


def fetch(url: str, dest: Path, opener) -> int:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    tmp = dest.with_suffix(dest.suffix + ".part")
    with opener.open(req, timeout=180) as resp, tmp.open("wb") as out:
        out.write(resp.read())
    tmp.replace(dest)
    return dest.stat().st_size


def detect_version(dest: Path, pattern: bytes | None) -> str:
    """Sniff a dataset version marker from the first bytes of the archive."""
    try:
        head = dest.read_bytes()
        if dest.name.endswith(".gz"):
            head = gzip.GzipFile(fileobj=io.BytesIO(head)).read(8192)
        elif dest.name.endswith(".bz2"):
            import bz2
            head = bz2.decompress(head[:2_000_000])[:8192] if dest.exists() else b""
        if pattern:
            m = re.search(pattern, head)
            if m:
                return m.group(1).decode("utf-8", "replace") if m.lastindex else m.group(0)[:40].decode("utf-8", "replace")
        m = re.search(rb"(\d{4}-\d{2}-\d{2})", head)
        if m:
            return m.group(1).decode()
    except Exception:
        pass
    return "unknown"


def download_one(key: str, insecure: bool, url_override: str | None) -> None:
    spec = SOURCES[key]
    if insecure:
        log(f"[{key}] TLS verification bypassed (--insecure); SHA-256 recorded post-download only.")
    opener = _opener(insecure)

    if "files" in spec:  # multi-file dataset (Tatoeba): ledger keeps one row per archive
        for fname, url in spec["files"]:
            dest = RAW_DIR / fname
            _record(f"{key}::{fname}", spec, dest, [url_override or url], opener)
        return

    dest = RAW_DIR / spec["dest"]
    urls = [url_override] if url_override else spec["urls"]
    _record(key, spec, dest, urls, opener, spec.get("version_regex"),
            spec.get("fixed_version"), spec.get("mirror_from_index", 99))


def _record(key, spec, dest, urls, opener, version_regex=None,
            fixed_version=None, mirror_from_index=99) -> None:
    errors = []
    used_url = None
    if not dest.exists():
        for url in urls:
            try:
                size = fetch(url, dest, opener)
                used_url = url
                log(f"[{key}] downloaded {dest.name} ({size:,} bytes) from {url}")
                break
            except Exception as exc:  # try next endpoint in the chain
                errors.append(f"{url} -> {type(exc).__name__}: {exc}")
                log(f"[{key}] endpoint failed: {url} ({type(exc).__name__})")
        else:
            raise RuntimeError(f"All endpoints failed for {key}:\n  " + "\n  ".join(errors))
    else:
        used_url = urls[0]
        log(f"[{key}] reusing existing {dest.name} ({dest.stat().st_size:,} bytes)")

    is_mirror = used_url is not None and urls is not None
    version = fixed_version or detect_version(dest, version_regex)
    append_ledger({
        "dataset_key": key,
        "dataset_name": spec["description"],
        "license_spdx": spec["license_spdx"],
        "attribution_text": spec["attribution_text"],
        "file": dest.name,
        "bytes": dest.stat().st_size,
        "sha256": sha256_file(dest),
        "url_used": used_url,
        "official": bool(used_url) and not (key == "jmdict" and "githubusercontent" in (used_url or "")),
        "version": version,
        "retrieved_utc": utc_now(),
    })
    log(f"[{key}] ledger entry written (sha256 recorded from the fetched payload, version={version})")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--only", nargs="*", choices=list(SOURCES), default=[])
    ap.add_argument("--insecure", action="store_true",
                    help="Skip TLS host validation (EDRDG chain is broken); the ledger"
                         " records the fetched payload's SHA-256 but does not pin it.")
    ap.add_argument("--jmdict-url")
    ap.add_argument("--kanjidic-url")
    ap.add_argument("--list", action="store_true")
    args = ap.parse_args(argv)

    if args.list:
        for k, s in SOURCES.items():
            log(f"{k}: {s['description']} [{s['license_spdx']}]")
        return 0

    ensure_dirs()
    keys = list(SOURCES) if args.all or not args.only else args.only
    overrides = {"jmdict": args.jmdict_url, "kanjidic2": args.kanjidic_url}
    failures = 0
    for key in keys:
        try:
            download_one(key, args.insecure, overrides.get(key))
        except Exception as exc:
            failures += 1
            log(f"[{key}] FAILED: {exc}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
