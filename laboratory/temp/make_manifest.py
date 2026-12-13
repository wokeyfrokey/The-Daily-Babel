"""Write MANIFEST.json into the staged Colab bundle (provenance + DB sanity).

Usage:  python make_manifest.py <repo-root> <destination-json>

Records the checkout state and the bundled asset database fingerprint so any
Colab run can be attributed to a specific tree instead of an anonymous dirty
one. Fails (exit 1) if the staged asset DB cannot be opened or fails
PRAGMA integrity_check: a corrupt database must never enter a bundle.
"""

import hashlib
import json
import subprocess
import sqlite3
import sys
from datetime import datetime, timezone
from pathlib import Path

EXPECTED_SCHEMA_VERSION = 1  # BundledDatabasePolicy.SCHEMA_VERSION


def _git(repo: Path, *args: str) -> str:
    try:
        proc = subprocess.run(
            ["git", *args], cwd=str(repo), capture_output=True, text=True,
            encoding="utf-8", errors="replace",
        )
    except OSError as exc:
        return f"unavailable ({type(exc).__name__})"
    if proc.returncode != 0:
        return f"error ({proc.stderr.strip()[:80]})"
    return proc.stdout.strip()


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    repo = Path(sys.argv[1]).resolve()
    dest = Path(sys.argv[2]).resolve()
    db = repo / "clients" / "android-app" / "src" / "main" / "assets" / "daily_babel.db"

    if not db.is_file():
        print(f"ERROR: asset database not found: {db}", file=sys.stderr)
        return 1

    raw = db.read_bytes()
    digest = hashlib.sha256(raw).hexdigest()

    con = sqlite3.connect(f"file:{db.as_posix()}?mode=ro", uri=True)
    try:
        user_version = con.execute("PRAGMA user_version").fetchone()[0]
        integrity = con.execute("PRAGMA integrity_check").fetchone()[0]
        block_count = con.execute("SELECT COUNT(*) FROM newspaper_blocks").fetchone()[0]
    except sqlite3.Error as exc:
        print(f"ERROR: cannot read {db}: {exc}", file=sys.stderr)
        return 1
    finally:
        con.close()

    if integrity != "ok":
        print(f"ERROR: asset DB failed integrity_check: {integrity}", file=sys.stderr)
        return 1

    # Two distinct signals. Tracked files differing from HEAD mean the packaged
    # code is NOT reproducible from git_sha alone. Untracked extras (spec notes,
    # generated intermediates, ignored artifacts) do not affect the packaged code,
    # so they must not be reported as a dirty tree.
    tracked = _git(repo, "status", "--porcelain", "--untracked-files=no")
    everything = _git(repo, "status", "--porcelain")
    tracked_lines = len(tracked.splitlines()) if tracked else 0
    total_lines = len(everything.splitlines()) if everything else 0
    manifest = {
        "git_sha": _git(repo, "rev-parse", "HEAD"),
        "git_branch": _git(repo, "rev-parse", "--abbrev-ref", "HEAD"),
        "git_dirty": tracked_lines > 0,
        "git_dirty_paths": tracked_lines,
        "git_untracked_paths": max(0, total_lines - tracked_lines),
        "created_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "db_path": "clients/android-app/src/main/assets/daily_babel.db",
        "db_bytes": len(raw),
        "db_sha256": digest,
        "db_user_version": int(user_version),
        "db_integrity_check": integrity,
        "db_newspaper_blocks": int(block_count),
    }
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    print("MANIFEST.json written:")
    for key in ("git_sha", "git_branch", "git_dirty", "git_dirty_paths",
                "git_untracked_paths", "created_utc",
                "db_bytes", "db_user_version", "db_integrity_check", "db_newspaper_blocks"):
        print(f"  {key:20s} {manifest[key]}")
    print(f"  {'db_sha256':20s} {digest}")
    if user_version != EXPECTED_SCHEMA_VERSION:
        print(f"  WARNING: db_user_version={user_version} but the app expects "
              f"SCHEMA_VERSION={EXPECTED_SCHEMA_VERSION}", file=sys.stderr)
    if manifest["git_dirty"]:
        print(f"  NOTE: {manifest['git_dirty_paths']} tracked file(s) differ from HEAD: the "
              "bundle is built from a modified worktree and is only partly attributable.",
              file=sys.stderr)
    elif manifest["git_untracked_paths"]:
        print(f"  INFO: {manifest['git_untracked_paths']} untracked path(s) present; they are "
              "not packaged, so the code state still matches git_sha exactly.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
