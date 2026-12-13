# Colab One-Click Setup (M7 N5-N1 factory)

This folder holds the packaging tooling plus its generated, ignored artifacts
(`staging/`, `babel_colab_bundle.zip`, `robocopy.log`). The four tracked files
here (`prepare_colab_bundle.bat`, `zip_staging.py`, `make_manifest.py`,
`COLAB_SETUP.md`) are what make the workflow survive a fresh clone.

## Prerequisites

- Windows 10/11 with `robocopy` and Python 3.10+ on `PATH`.
- `python` also runs the packer (`zip_staging.py`); the notebook itself is
  stdlib-only on Colab.
- A complete local checkout of `The-Daily-Babel`, **plus a locally built asset
  database** - see "The database is not in Git" immediately below. A fresh clone
  cannot package a bundle until that file exists.

### The database is not in Git

`clients/android-app/src/main/assets/*.db`, `assets/licenses.json` and
`verifier/packs/*/release_db/*.db` are all gitignored (`.gitignore:54`, `:55`,
`:60`), and `git ls-files` confirms **no `.db` file is tracked anywhere** in the
repository. Consequences:

- `prepare_colab_bundle.bat` fails fast with an explicit how-to on a fresh clone;
- the only fingerprint of the exact database a run started from is
  `MANIFEST.json`'s `db_sha256`, which is why the script refuses to proceed
  without it;
- the bundled database cannot be reviewed or diffed through Git history. Treat
  `daily_babel.db` as a build artifact and record its digest in the release notes.

To produce it locally:

```bat
python verifier\packs\ja\scripts\build_verified_db.py --seed-smoke-test
```

which writes `verifier\packs\ja\release_db\` and copies `daily_babel.db` +
`licenses.json` into `clients\android-app\src\main\assets\`.
- A free Google account for Colab. No GPU is required.

## The workflow (3 steps)

### Step 1 - build the bundle (double-click)

Double-click:

```
laboratory\temp\prepare_colab_bundle.bat
```

It does all of the following, then opens `laboratory\temp` in Explorer:

1. switches to the repository root (`cd /d "%~dp0\..\.."`), so it works from any
   working directory;
2. stages only the required artifacts into `laboratory\temp\staging\`, logging
   every robocopy/copy diagnostic to `laboratory\temp\robocopy.log`:

   | Path | Notes |
   | --- | --- |
   | `laboratory/` | excludes `temp/`, `raw_data/`, **`out/`**, `__pycache__/`, `.venv/`, `smoke_seed_*` and `*.jsonl` caches (Colab regenerates `out/` in cell 4) |
   | `verifier/` | includes `grammar_rules/n5_core.json`..`n1_core.json` and `scripts/`; excludes `__pycache__/`, **`audit_sheets/pending_review/`** (unreviewed rows) and `smoke_seed_*` fixtures |
   | `shared/src/commonMain/sqldelight/com/dailybabel/db/BabelDatabase.sq` | schema contract used by the gates |
   | `clients/android-app/src/main/assets/daily_babel.db` | database that ships with the app |
   | `MANIFEST.json` | written at the bundle root (see below) |

   Generated outputs (`verifier/packs/ja/release_db/*.db`, `licenses.json` and
   `colab_exports/*.json`) are deleted from staging: Colab cell 6 rebuilds them,
   and shipping a stale copy would let cell 7 publish yesterday's database if
   cell 6 ever failed.

3. asserts every required path exists **before** compressing - the code entry
   points, the SQL contract, the database, and **all five** grammar rule files
   `n5_core.json`, `n4_core.json`, `n3_core.json`, `n2_core.json`,
   `n1_core.json` (fail fast, no silent half-bundles); it also refuses a staging
   tree that still contains `laboratory\packs\ja\out\`, pending_review sheets or
   a generated release artifact, so a broken exclusion cannot silently ride
   along;
4. writes `MANIFEST.json` and refuses to package a database that cannot be
   opened or fails `PRAGMA integrity_check` (`zip_staging.py verify-db`);
5. writes `laboratory\temp\babel_colab_bundle.zip` with Python's `zipfile`
   module (`arcname = rel.as_posix()`), re-opens it, and fails the build if any
   entry contains a backslash, an absolute path or a `..` segment, if a required
   entry is missing or empty, or if `testzip()` reports a corrupt member. Then it
   deletes `laboratory\temp\staging\` and the robocopy log, and prints the size.

With `out/` (208 MB of full-dump parses) and the `*.jsonl` caches excluded, the
zip lands at roughly 2.3 MB instead of ~39 MB: what remains is the notebook,
sources, grammar corpora, approved audit sheets and one copy of the 7.9 MB
database, which deflates well. Nothing is lost: notebook cell 4 regenerates
`out/` with `build_full_jlpt.py --refresh` from the official dumps it downloaded
in cell 3.

The packer is plain Python, so no path ever reaches a PowerShell string literal
and an apostrophe anywhere in the repository path cannot break the compression
step. The zip is deleted before creation, and every gate above is a hard exit
(`:zip_failed`) rather than a warning.

#### MANIFEST.json

```json
{
  "git_sha": "...", "git_branch": "main", "git_dirty": false, "git_dirty_paths": 0,
  "git_untracked_paths": 19,
  "created_utc": "2026-12-13T13:27:08Z",
  "db_path": "clients/android-app/src/main/assets/daily_babel.db",
  "db_bytes": 7856128, "db_sha256": "...", "db_user_version": 1,
  "db_integrity_check": "ok", "db_newspaper_blocks": 468
}
```

Notebook cell 1 prints this on extraction, so every Colab run states which
checkout produced it and which database it started from.

- `git_dirty` / `git_dirty_paths` count **only tracked files that differ from
  `git_sha`** (`git status --porcelain --untracked-files=no`). If both are
  `false` / `0`, the packaged code is exactly `git_sha` and the run is fully
  attributable.
- `git_untracked_paths` counts extras that are **not packaged** (spec notes,
  generated intermediates, ignored artifacts). They are recorded for context and
  deliberately do not make a bundle "dirty".

This split matters: untracked files are normally the majority, so a single
combined flag would report almost every honest build as unattributable.

### Step 2 - upload and run

1. Open <https://colab.research.google.com> and create a new notebook.
2. `File -> Upload notebook` and choose
   `laboratory/packs/ja/notebooks/04_full_jlpt_colab_factory.ipynb`.
3. Drag `laboratory\temp\babel_colab_bundle.zip` into the Colab file browser so
   it lands at `/content/babel_colab_bundle.zip`.
4. Click **Runtime -> Run all**.

Cell 1 checks five **sentinel files** (not directories) - including the bundled
`daily_babel.db` - to decide whether the bundle needs extracting, normalizes any
backslash in the zip member names to `/` before extraction (a Windows-built zip
would otherwise flatten into single files on Linux), rejects absolute and `..`
members, runs `zipfile.testzip()` and raises `RuntimeError` naming the offending
entry if the upload is corrupt, and re-extracts automatically after a partial
run. If a previous run already produced `release_db/`, that folder is copied to
`/content/parked_release_db` with a loud warning before the tree is replaced. A
freshly extracted bundle always wins over a stale `BABEL_REPO` environment
variable. Cells 2-8 then run the full pipeline. Any subprocess failure prints its
full `stdout`/`stderr` before raising, so gate diagnostics are never hidden.

Typical runtime: 25-45 minutes (dominated by the JMdict/Tatoeba downloads).
`run()` captures output rather than streaming it, so a cell looks idle while it
works; cell 3 prints a notice about this.

### Step 3 - bring the artifacts back

Cell 8 writes **one** file at the top level of the Colab file browser:

```
/content/m7_colab_release_artifacts.zip
```

It contains, under their repository-relative paths:

```
verifier/packs/ja/release_db/daily_babel.db
verifier/packs/ja/release_db/licenses.json
laboratory/packs/ja/raw_data/checksums.json
laboratory/packs/ja/colab_exports/full_jlpt_manifest.json   (if produced)
```

Cell 8 also prints the SHA-256 of the zip and of `daily_babel.db`. **Record the
database digest.** Unzip somewhere temporary and copy into the checkout:

```
clients/android-app/src/main/assets/daily_babel.db
clients/android-app/src/main/assets/licenses.json
verifier/packs/ja/release_db/daily_babel.db
verifier/packs/ja/release_db/licenses.json
```

Compare before overwriting: `assets/daily_babel.db` and
`release_db/daily_babel.db` are **not** interchangeable, and an interrupted
`build_verified_db.py` run can leave `release_db/daily_babel.db` as an **empty
schema shell**. Verify counts, never just file presence. Observed on this
checkout on 2026-12-13:

| File | Size | Editions | Blocks |
| --- | --- | --- | --- |
| `clients/android-app/src/main/assets/daily_babel.db` | 1,130,496 B | 78 | 468 |
| `verifier/packs/ja/release_db/daily_babel.db` | 114,688 B | 0 | 0 |

Copying the second over the first would erase every edition from the app while
still looking like a valid SQLite file. Check
`SELECT COUNT(*) FROM newspaper_editions` plus the digest that cell 8 printed
before you overwrite anything.

Then verify locally:

```bat
.\gradlew.bat :shared:testDebugUnitTest :shared:assembleDebug :clients:android-app:installDebug
```

## Provenance and TLS, stated accurately

`download_sources.py --all --insecure` exists because the EDRDG hosts present an
expired/broken TLS chain. Its effect and its limits:

- it builds an `ssl.CERT_NONE` opener (`download_sources.py:110-114`), so host
  identity and certificate validity are **not** verified during the fetch;
- the SHA-256 in `raw_data/checksums.json` is computed **from the downloaded
  payload** (`download_sources.py:192`) and recorded for the
  `data_sources_attribution` provenance table;
- it is therefore a record of *what was fetched*, **not** a pre-committed pin.
  Nothing compares a digest against an independently trusted baseline, so this
  step does not by itself detect a substituted or tampered payload;
- a file that already exists in `raw_data/` is reused without re-hashing
  (`download_sources.py:167-181`).

Treat the ledger as licensing/attribution evidence. If digest pinning becomes a
release requirement, add a committed `pins.json` and verify it at download, on
reuse, and in `build_verified_db.py` - do not describe the current ledger as a
gate.

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| `ERROR: missing clients\android-app\src\main\assets\daily_babel.db` | Expected on a fresh clone: the DB is gitignored. Run `python verifier\packs\ja\scripts\build_verified_db.py --seed-smoke-test` first. |
| `ERROR: missing laboratory\temp\make_manifest.py` | `git pull` / re-checkout `main`; the helper is tracked. |
| `ERROR: python is not on PATH` | Install Python 3.10+ or activate your venv before double-clicking. |
| `ERROR: asset DB failed integrity_check` | The staged database is corrupt; rebuild it instead of packaging it. |
| `ERROR: staging is missing a grammar rule file (n5/n4/n3/n2/n1_core.json)` | Your checkout lacks the rule set; run the data track first. |
| `ERROR: robocopy/copy failed ...` and a log dump | `laboratory\temp\robocopy.log` names the exact file (lock, access denied, path too long). |
| `RuntimeError: corrupt zip entry in ...` (cell 1) | The upload was truncated. Re-upload `babel_colab_bundle.zip`. |
| `AssertionError: not a Babel checkout: /` (cell 1) | The zip is not at `/content/babel_colab_bundle.zip`. Upload it, then re-run. |
| Cell 1 prints `WARNING: previous release_db output was preserved` | Your earlier artifacts are in `/content/parked_release_db`; copy them back if needed. |
| `CERTIFICATE_VERIFY_FAILED` from EDRDG | Expected without `--insecure`. See the section above for what `--insecure` does and does not guarantee. |
| Colab disconnects mid-run | Re-run all. Cell 1 re-extracts automatically, and cell 3 reuses already-downloaded files. |
