"""Shared helpers for the `ja` laboratory pack (stdlib-only; Python 3.10+).

Conventions
-----------
- raw_data/  : gitignored upstream bulk dumps (never committed).
- out/       : gitignored normalized JSONL emitted by the parsers.
- checksums.json in raw_data/ is the ingestion ledger: every download records
  its final URL, byte size, SHA-256, dataset version and retrieval date.
  The verifier's attribution rows are generated from this ledger, so the
  provenance of the release DB is traceable to the exact archive bytes.
"""

from __future__ import annotations

import hashlib
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

PACK_DIR = Path(__file__).resolve().parents[1]          # laboratory/packs/ja
RAW_DIR = PACK_DIR / "raw_data"
OUT_DIR = PACK_DIR / "out"
REPO_ROOT = PACK_DIR.parents[2]                          # the-daily-babel/
VERIFIER_DIR = REPO_ROOT / "verifier" / "packs" / "ja"
PENDING_DIR = VERIFIER_DIR / "audit_sheets" / "pending_review"
APPROVED_DIR = VERIFIER_DIR / "audit_sheets" / "approved"
RELEASE_DIR = VERIFIER_DIR / "release_db"
ASSETS_DIR = REPO_ROOT / "clients" / "android-app" / "src" / "main" / "assets"

CHECKSUMS_FILE = RAW_DIR / "checksums.json"

USER_AGENT = (
    "DailyBabelLaboratory/1.0 "
    "(offline-first bulk ingestion; non-commercial educational project)"
)


def ensure_dirs() -> None:
    for d in (RAW_DIR, OUT_DIR, PENDING_DIR, APPROVED_DIR, RELEASE_DIR):
        d.mkdir(parents=True, exist_ok=True)


def utc_now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def read_ledger() -> list[dict]:
    if not CHECKSUMS_FILE.exists():
        return []
    return json.loads(CHECKSUMS_FILE.read_text(encoding="utf-8"))


def append_ledger(record: dict) -> None:
    ledger = read_ledger()
    ledger = [r for r in ledger if r.get("dataset_key") != record.get("dataset_key")]
    ledger.append(record)
    CHECKSUMS_FILE.write_text(
        json.dumps(ledger, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )


def ledger_entry(dataset_key: str) -> dict | None:
    for r in read_ledger():
        if r.get("dataset_key") == dataset_key:
            return r
    return None


def write_jsonl(path: Path, rows) -> int:
    path.parent.mkdir(parents=True, exist_ok=True)
    n = 0
    with path.open("w", encoding="utf-8", newline="\n") as f:
        for row in rows:
            f.write(json.dumps(row, ensure_ascii=False) + "\n")
            n += 1
    return n


def read_jsonl(path: Path):
    with path.open("r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line:
                yield json.loads(line)


def log(msg: str) -> None:
    # Windows consoles are rarely UTF-8; keep stdout ASCII-safe.
    sys.stdout.write(msg.encode("ascii", "backslashreplace").decode("ascii") + "\n")
    sys.stdout.flush()


# --- Unicode ranges for the ja pack ------------------------------------------------
def is_kanji(ch: str) -> bool:
    cp = ord(ch)
    return (
        0x4E00 <= cp <= 0x9FFF
        or 0x3400 <= cp <= 0x4DBF
        or 0xF900 <= cp <= 0xFAFF
        or 0x2F800 <= cp <= 0x2FA1F
    )


def is_hiragana(ch: str) -> bool:
    return 0x3041 <= ord(ch) <= 0x309F


def is_katakana(ch: str) -> bool:
    return 0x30A1 <= ord(ch) <= 0x30FF or ord(ch) == 0x30FC  # ー long vowel mark


def is_kana(ch: str) -> bool:
    return is_hiragana(ch) or is_katakana(ch)


def split_script_runs(text: str) -> list[tuple[str, str]]:
    """Split text into (kind, run) segments: 'kanji' | 'kana' | 'other'."""
    runs: list[tuple[str, str]] = []
    for ch in text:
        kind = "kanji" if is_kanji(ch) else "kana" if is_kana(ch) else "other"
        if runs and runs[-1][0] == kind:
            runs[-1] = (kind, runs[-1][1] + ch)
        else:
            runs.append((kind, ch))
    return runs
