"""Deterministic Colab-bundle packer + pre-flight database check.

Two modes, both used by prepare_colab_bundle.bat:

  verify-db <db>                open read-only, require PRAGMA integrity_check=ok
  pack <staging-dir> <zip>      write every staged file with a POSIX arcname

Why Python instead of PowerShell's `ZipFile.CreateFromDirectory`: that API has
historically emitted literal Windows backslashes into entry names on Windows
PowerShell/.NET Framework builds. A backslash is a legal filename character on
Linux, so Colab's `extractall()` then creates *flat* files named
``laboratory\\packs\\...`` instead of directories, and every sentinel check
fails. Here every entry name comes from ``Path.relative_to(...).as_posix()``,
and the finished archive is re-opened and rejected if any name still contains a
backslash, an absolute path, or a ``..`` segment.

The packer also re-checks the bundle contract after writing, so a bundle that
would break Colab never survives the build:

  * every required input is present and non-empty;
  * no forbidden artefact (parse cache, pending_review audit sheet, smoke seed,
    stale release database) is present;
  * ``testzip()`` reports no corrupt member.
"""

from __future__ import annotations

import argparse
import sqlite3
import sys
import zipfile
from pathlib import Path, PurePosixPath

# Hard-gated inputs: the notebook cannot run without every one of these.
REQUIRED = (
    "MANIFEST.json",
    "laboratory/packs/ja/src/download_sources.py",
    "laboratory/packs/ja/src/build_full_jlpt.py",
    "laboratory/packs/ja/src/build_candidates.py",
    "laboratory/packs/ja/src/validators/gates.py",
    "laboratory/packs/ja/notebooks/04_full_jlpt_colab_factory.ipynb",
    "verifier/packs/ja/scripts/build_verified_db.py",
    "verifier/packs/ja/scripts/schema_ddl.py",
    "verifier/packs/ja/scripts/approve_release_audit.py",
    "verifier/packs/ja/scripts/export_audit_csv.py",
    "verifier/packs/ja/grammar_rules/n5_core.json",
    "verifier/packs/ja/grammar_rules/n4_core.json",
    "verifier/packs/ja/grammar_rules/n3_core.json",
    "verifier/packs/ja/grammar_rules/n2_core.json",
    "verifier/packs/ja/grammar_rules/n1_core.json",
    "shared/src/commonMain/sqldelight/com/dailybabel/db/BabelDatabase.sq",
    "clients/android-app/src/main/assets/daily_babel.db",
)

# Directories that must never be staged (checked at any depth).
FORBIDDEN_DIR_NAMES = frozenset({
    "__pycache__", ".venv", "out", "raw_data", "temp", "staging",
    "pending_review", "smoke_seed_artifacts", "__MACOSX",
})
FORBIDDEN_FILE_SUFFIXES = (".pyc", ".pyo")
FORBIDDEN_NAME_PREFIXES = ("smoke_seed_",)
# Generated release outputs: Colab regenerates them in cell 6, and a stale copy
# would let cell 7 publish yesterday's database if cell 6 ever failed.
FORBIDDEN_RELATIVE = frozenset({
    "verifier/packs/ja/release_db/daily_babel.db",
    "verifier/packs/ja/release_db/licenses.json",
    "laboratory/packs/ja/colab_exports/full_jlpt_manifest.json",
    "laboratory/packs/ja/colab_exports/daily_babel.db",
    "laboratory/packs/ja/colab_exports/licenses.json",
})


def _fail(msg: str) -> None:
    print(f"ERROR: {msg}", file=sys.stderr)
    raise SystemExit(1)


def forbidden_reason(rel: PurePosixPath) -> str | None:
    """Why this staged path must not ship, or None when it is fine."""
    for part in rel.parts[:-1]:
        if part in FORBIDDEN_DIR_NAMES or part.startswith("smoke_seed_"):
            return f"directory {part!r} is excluded from bundles"
    name = rel.name
    if name in FORBIDDEN_DIR_NAMES:
        return f"directory {name!r} is excluded from bundles"
    if name.endswith(FORBIDDEN_FILE_SUFFIXES):
        return f"compiled artifact {name!r} is excluded from bundles"
    if name.startswith(FORBIDDEN_NAME_PREFIXES):
        return f"smoke-test fixture {name!r} is excluded from bundles"
    if "/".join(rel.parts) in FORBIDDEN_RELATIVE:
        return f"generated artifact {rel} must be rebuilt by the Colab run"
    return None


def verify_db(path: Path) -> int:
    if not path.is_file():
        _fail(f"database not found: {path}")
    try:
        con = sqlite3.connect(f"file:{path.as_posix()}?mode=ro", uri=True)
    except sqlite3.Error as exc:
        _fail(f"cannot open {path} read-only: {exc}")
    try:
        integrity = con.execute("PRAGMA integrity_check").fetchone()[0]
        version = con.execute("PRAGMA user_version").fetchone()[0]
        editions = con.execute("SELECT COUNT(*) FROM newspaper_editions").fetchone()[0]
        blocks = con.execute("SELECT COUNT(*) FROM newspaper_blocks").fetchone()[0]
    except sqlite3.Error as exc:
        _fail(f"{path} is not a usable Babel database: {exc}")
    finally:
        con.close()
    print(f"db: {path.name} integrity_check={integrity} user_version={version} "
          f"editions={editions} blocks={blocks}")
    if integrity != "ok":
        _fail(f"PRAGMA integrity_check failed for {path}: {integrity}")
    if version < 1:
        _fail(f"PRAGMA user_version is {version}; expected >= 1")
    print("db-integrity: PASS")
    return 0


def pack(staging: Path, bundle: Path) -> int:
    if not staging.is_dir():
        _fail(f"staging tree not found: {staging}")

    staged = sorted(p for p in staging.rglob("*") if p.is_file())
    if not staged:
        _fail(f"staging tree is empty: {staging}")

    leaked = []
    for path in staged:
        rel = PurePosixPath(path.relative_to(staging).as_posix())
        reason = forbidden_reason(rel)
        if reason:
            leaked.append(f"{rel} ({reason})")
    if leaked:
        _fail("staging contains excluded artifacts:\n  " + "\n  ".join(leaked))

    missing = [rel for rel in REQUIRED
               if not (staging / rel).is_file() or (staging / rel).stat().st_size == 0]
    if missing:
        _fail("staging is missing required inputs:\n  " + "\n  ".join(missing))

    bundle.parent.mkdir(parents=True, exist_ok=True)
    if bundle.exists():
        bundle.unlink()

    with zipfile.ZipFile(bundle, "w", zipfile.ZIP_DEFLATED) as zf:
        for path in staged:
            arc = path.relative_to(staging).as_posix()
            if "\\" in arc:  # cannot happen via as_posix; keep the invariant loud
                _fail(f"refusing to write non-POSIX entry name: {arc!r}")
            zf.write(path, arc)

    # Re-open what actually landed on disk and police the contract.
    with zipfile.ZipFile(bundle) as zf:
        names = zf.namelist()
        bad = [n for n in names if "\\" in n]
        if bad:
            _fail(f"{len(bad)} zip entries contain a backslash, e.g. {bad[:3]}")
        absolute = [n for n in names if n.startswith("/") or ":" in n]
        if absolute:
            _fail(f"{len(absolute)} zip entries use absolute paths, e.g. {absolute[:3]}")
        traversal = [n for n in names
                     if any(part == ".." for part in PurePosixPath(n).parts)]
        if traversal:
            _fail(f"{len(traversal)} zip entries escape the workspace, e.g. {traversal[:3]}")
        present = set(names)
        absent = [rel for rel in REQUIRED if rel not in present]
        if absent:
            _fail("bundle is missing required entries:\n  " + "\n  ".join(absent))
        empty = [n for n in names if zf.getinfo(n).file_size == 0
                 and not n.endswith(".gitkeep")]
        if empty:
            _fail(f"{len(empty)} required entries are empty, e.g. {empty[:5]}")
        corrupt = zf.testzip()
        if corrupt is not None:
            _fail(f"corrupt zip member: {corrupt}")
        db_size = zf.getinfo("clients/android-app/src/main/assets/daily_babel.db").file_size

    print(f"zip entries: {len(names)} (dirs: {sum(n.endswith('/') for n in names)})")
    print(f"zip backslashes: 0 | absolute: 0 | traversal: 0 | testzip: OK")
    print(f"zip required inputs: {len(REQUIRED)}/{len(REQUIRED)} present, none empty")
    print(f"zip asset db bytes: {db_size:,}")
    print(f"zip: {bundle.name} ({bundle.stat().st_size:,} bytes)")
    print("pack: PASS")
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="mode", required=True)
    p_db = sub.add_parser("verify-db", help="require PRAGMA integrity_check=ok")
    p_db.add_argument("db")
    p_pack = sub.add_parser("pack", help="write the staging tree as a POSIX zip")
    p_pack.add_argument("staging")
    p_pack.add_argument("bundle")
    args = parser.parse_args(argv)

    if args.mode == "verify-db":
        return verify_db(Path(args.db))
    return pack(Path(args.staging), Path(args.bundle))


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
