# Verifier — Linguistic Ground Truth & Release Gatekeeper

`verifier/` is the only path by which content may become app data. Nothing from
`laboratory/` is trusted until a native tutor marks it `PASS`.

## Status

Milestone M6: **N5 commercial release signed off** — `scripts/schema_ddl.py`
(mirrors `BabelDatabase.sq`, drift-checked at build time),
`scripts/export_audit_csv.py`, `scripts/approve_release_audit.py`,
`scripts/build_verified_db.py`, and `grammar_rules/n5_core.json` (21 N5
patterns: 20 academic patterns + `shika` negative polarity, with machine-readable
morphophonemic attachment slots; `review_status: PASS` after native-tutor
sign-off). `audit_sheets/approved/` holds the tutor-signed release batch: 36
blocks across 6 editions, 163 lexical items, 332 characters and 21 patterns /
40 rules, with zero `PENDING`/`FLAG` rows. The laboratory curates five N5
editions + one placement benchmark covering all six frozen minigames, and ships
subsetted Noto Serif/Sans JP fonts (< 4 MiB).

End-to-end smoke run (tiny subsets of the REAL dumps, safe to run anytime):

```powershell
python verifier/packs/ja/scripts/build_verified_db.py --seed-smoke-test
```

This chains download → parse → gate → export → approved-seed → build →
validate → copy to `clients/android-app/src/main/assets/`, and stamps both
`daily_babel.db` and `licenses.json` with `smoke_test: true`. The emitted DB is
a dev artifact; only tutor-signed CSVs in `audit_sheets/approved/` may ever
flow through a non-smoke run.

## Language packs

```text
verifier/
└── packs/
    └── ja/
        ├── grammar_rules/            # n5_grammar.json, n4_grammar.json, n3_n1_grammar.json
        ├── audit_sheets/
        │   ├── pending_review/       # exported candidate CSVs awaiting tutor review
        │   └── approved/             # tutor-signed PASS rows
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
4. **Tier gates:** the pack's kanji-grade cap is enforced (`ja`: `G1–G2` for N5,
   `G1–G4` for N4).
5. **Commercial filter:** `--commercial` nulls `skip_code` (CC BY-NC-SA 4.0).

The generated `licenses.json` is copied to
`clients/android-app/src/main/assets/licenses.json` so the in-app Library /
Attributions screen always matches the shipped data.

## Ground truth policy

- Japanese text comes only from vetted corpora or tutor-approved original
  micro-bulletins; never generated or hand-invented.
- Every grammar rule and sentence carries a citation.
- Errors discovered upstream in EDRDG / Tatoeba data should be reported back.
