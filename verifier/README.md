# Verifier — Linguistic Ground Truth & Release Gatekeeper

`verifier/` is the only path by which content may become app data. Nothing from
`laboratory/` is trusted until a native tutor marks it `PASS`.

## Status

Milestone M7: **N5–N1 commercial release, author-curated and gate-verified** —
`scripts/schema_ddl.py` (mirrors `BabelDatabase.sq`, drift-checked at build time),
`scripts/export_audit_csv.py`, `scripts/approve_release_audit.py`,
`scripts/build_verified_db.py`, and `grammar_rules/n5_core.json` /
`n4_core.json` / `n3_core.json` / `n2_core.json` / `n1_core.json` (149 patterns /
387 rules with machine-readable morphophonemic attachment slots; every sheet
carries the provenance stamp `Author-curated (M7 automated rule-test validated;
pending native-tutor review)`). `audit_sheets/approved/` holds the release batch:
468 blocks across 78 editions (6 N5 + 18 per N4–N1, one benchmark edition per
tier), 16,599 lexical items, 2,227 script characters (92 kana + 2,135 kanji with
KanjiVG stroke paths) and all six frozen minigames, with zero `PENDING`/`FLAG`
rows. A native tutor has **not** reviewed this batch; the stamp says so. The
laboratory also ships subsetted Noto Serif/Sans JP fonts (< 4 MiB).

End-to-end smoke run (tiny subsets of the REAL dumps, safe to run anytime):

```powershell
python verifier/packs/ja/scripts/build_verified_db.py --seed-smoke-test
```

This chains download → parse → gate → export → approved-seed → build →
validate → copy to `clients/android-app/src/main/assets/`, and stamps both
`daily_babel.db` and `licenses.json` with `smoke_test: true`. The emitted DB is
a dev artifact; only rows exported to `audit_sheets/approved/` may ever
flow through a non-smoke run, and each row carries its provenance stamp.

## Language packs

```text
verifier/
└── packs/
    └── ja/
        ├── grammar_rules/            # n5_core.json, n4_core.json, n3_core.json, n2_core.json, n1_core.json
        ├── audit_sheets/
        │   ├── pending_review/       # exported candidate CSVs awaiting tutor review
        │   └── approved/             # PASS rows with the author-curated provenance stamp
        ├── scripts/                  # export_to_sheets.py, verify_integrity.py
        └── release_db/               # daily_babel.db + licenses.json (generated)
```

Future packs (`de/`, `it/`, `fr/`, `zh/`) use the same gate with their own
grammar rules, audit sheets, and release bundle.

## Hard release gate (Milestone 1)

`verify_integrity.py` must refuse to emit `release_db/daily_babel.db` unless:

1. **Zero unapproved rows:** every reviewed row has `tutor_status == 'PASS'`.
2. **Referential integrity:** every foreign key resolves; every stroke-path JSON
   array parses to ordered path strings.
3. **Attribution completeness:** every `lexical_items`, `script_characters`, and
   `newspaper_blocks` row has a non-null `source_id` pointing at a valid
   `data_sources_attribution` entry.
4. **Tier gates:** the pack's kanji-grade cap is enforced (`ja`: `G1–G2` for N5
   with `G1–G3` for the scarce Reference Linker slots, `G1–G4` for N4 with
   `G1–G5` for its Reference Linker slots, `G1–G6` for N3, and the complete jōyō
   inventory for N2–N1).
5. **Commercial filter:** `--commercial` nulls `skip_code` (CC BY-NC-SA 4.0).

The generated `licenses.json` is copied to
`clients/android-app/src/main/assets/licenses.json` so the in-app Library /
Attributions screen always matches the shipped data.

## Ground truth policy

- Japanese text comes only from vetted corpora or tutor-approved original
  micro-bulletins; never generated or hand-invented.
- Every grammar rule and sentence carries a citation.
- Errors discovered upstream in EDRDG / Tatoeba data should be reported back.
