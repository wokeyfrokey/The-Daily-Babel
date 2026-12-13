# M7 Colab Runbook (N5-N1 factory)

Operational runbook for `04_full_jlpt_colab_factory.ipynb`. The notebook is the
only supported environment for the commercial dump run: it needs ~5 GB of RAM
and ~2 GB of disk, which is why the heavy tiers are produced in Colab instead of
on the dev box.

## What the notebook does

| Cell | Responsibility |
| --- | --- |
| 1 | Five sentinel-file bundle check (incl. `daily_babel.db`), zip-member backslash normalization + absolute/`..` rejection, `zipfile.testzip()` integrity gate, parking of any previous `release_db/`, `REPO` resolution (fresh bundle beats a stale `BABEL_REPO`), `MANIFEST.json` provenance print, and the `run()` wrapper that echoes `stdout`/`stderr` on failure. |
| 2 | Optional SudachiPy/UniDic second-opinion tokenizer (`BABEL_INSTALL_SUDACHI=0` to skip). |
| 3 | `download_sources.py --all --insecure`: EDRDG/Tatoeba bulk archives over an `ssl.CERT_NONE` opener; digests are **recorded** in `raw_data/checksums.json` for attribution (not pinned - see below). |
| 4 | `build_full_jlpt.py --refresh`: freeze N5, parse full dumps, curate 18 rows/tier. |
| 5 | Contract A envelope audit. |
| 6 | **Automated Release Audit Attestation**: `export_audit_csv.py` -> `approve_release_audit.py --signer "Automated Colab Pipeline (M7)"` -> `build_verified_db.py --commercial` (the only release producer). |
| 7 | Contract B summary read straight from the shipped DB. |
| 8 | Mirrors hand-off files into `laboratory/packs/ja/colab_exports/` and zips everything to `/content/m7_colab_release_artifacts.zip`. |

## Procedure

1. **Package** (local Windows):

   ```
   laboratory\temp\prepare_colab_bundle.bat
   ```

   Produces `laboratory\temp\babel_colab_bundle.zip` (~4 MB: sources, notebooks,
   grammar corpora, audit sheets and the database; `out/` and `*.jsonl` caches
   are excluded because cell 4 regenerates them) containing
   `laboratory/`, `verifier/` (with all five `grammar_rules/n*_core.json`),
   `shared/.../BabelDatabase.sq`,
   `clients/android-app/src/main/assets/daily_babel.db`, and `MANIFEST.json`.
   `laboratory/packs/ja/out/` and the `*.jsonl` caches are excluded on purpose:
   cell 4 regenerates them from the dumps cell 3 downloads.
   Copy diagnostics go to `laboratory\temp\robocopy.log` (deleted on success).

2. **Run**: upload the notebook and the zip into `/content`, then
   **Runtime -> Run all**. No manual cell edits, no `pip install` prompts, no
   path fixes.

3. **Collect**: download the single artifact

   ```
   /content/m7_colab_release_artifacts.zip
   ```

   and note the `db` SHA-256 that cell 8 printed. Copy its contents into
   `clients/android-app/src/main/assets/` and `verifier/packs/ja/release_db/`,
   **after** checking `SELECT COUNT(*) FROM newspaper_editions` in both the new
   and the existing file: an interrupted build can leave `release_db/` holding an
   empty schema shell (0 editions, 0 blocks) that would otherwise wipe all app
   content while still passing `PRAGMA integrity_check`. Then:

   ```bat
   .\gradlew.bat :shared:testDebugUnitTest :shared:assembleDebug :clients:android-app:installDebug
   ```

## Expected outputs

`/content/m7_colab_release_artifacts.zip` contains:

```
verifier/packs/ja/release_db/daily_babel.db
verifier/packs/ja/release_db/licenses.json
laboratory/packs/ja/raw_data/checksums.json
laboratory/packs/ja/colab_exports/full_jlpt_manifest.json   (if produced)
```

Upstream of the zip, the run also writes
`verifier/packs/ja/audit_sheets/pending_review/*.csv`,
`laboratory/packs/ja/out/candidate_blocks.jsonl` and
`laboratory/packs/ja/out/full_jlpt_manifest.json`.

## Provenance is a record, not a gate

`--insecure` bypasses EDRDG's broken TLS chain (`download_sources.py:110-114`,
`ssl.CERT_NONE`). The SHA-256 stored in `raw_data/checksums.json` is computed
**from the download** (`:192`) and flows into `data_sources_attribution`;
existing files are reused without re-hashing (`:167-181`). There is no
pre-committed digest baseline, so the pipeline documents what it fetched instead
of proving the fetch was untampered. Say exactly that in audit answers; do not
describe the checksum ledger as integrity pinning.

## Cell 6 is an attestation, not a signature

`approve_release_audit.py` defaults `--signer` to the truthful provenance
string `Author-curated (M7 automated rule-test validated; pending native-tutor
review)`, so an unattended run never claims a human reviewed the content. The
notebook passes `--signer "Automated Colab Pipeline (M7)"` explicitly so the
release ledger names the real actor, and `build_verified_db.py` runs its
automated `require_tutor_signoff()` schema checks against the curated N5-N1
rule sheets. For a genuine human sign-off, review
`verifier/packs/ja/audit_sheets/pending_review/*.csv` and re-run that step with
`BABEL_SIGNER` set to the reviewer's name, or run the script locally.

## Failure triage

1. Read the printed `$ <command>` line and the captured `stdout`/`stderr`
   block - the `run()` wrapper always emits both before raising.
2. Gate failures name the offending gate (`[gate 0]`..`[gate 5]`); fix the
   generator or the source dump, never the gate.
3. Cell 1 `RuntimeError: corrupt zip entry` means a truncated upload; re-upload
   the bundle rather than re-running.
4. Cell 1 `WARNING: previous release_db output was preserved at
   /content/parked_release_db` is expected after a forced re-extract; copy the
   files back if you still need them.
5. A checksum that differs from a previous run only means the upstream dump
   changed - it is not a failure signal, because nothing pins it. Re-verify the
   dataset license before shipping.
6. Never commit `laboratory/temp/babel_colab_bundle.zip`,
   `laboratory/temp/staging/`, or `laboratory/temp/robocopy.log`; all three are
   ignored by Git and machine-specific.
7. `prepare_colab_bundle.bat` refusing with `missing ... daily_babel.db` on a
   fresh clone is correct behaviour, not a bug: no `.db` is tracked anywhere in
   this repository (`.gitignore:54`, `:55`, `:60`). Build it with
   `python verifier\packs\ja\scripts\build_verified_db.py --seed-smoke-test`.
   Because that database is untracked, `MANIFEST.json`'s `db_sha256` is the only
   durable fingerprint of the baseline a run started from - keep it with the
   release notes.

## Ownership exception

`AGENTS.md` section 2 assigns `laboratory/` and `verifier/` to the
`laboratory-workspace` worker. These packaging files are maintained on `main`
under the recorded orchestrator integration exception (section 2.2), because
they are build/transport tooling rather than data content. Workers must not
edit them from their own branches.
