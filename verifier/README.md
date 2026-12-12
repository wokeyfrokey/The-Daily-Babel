# Verifier — Linguistic Ground Truth & Release Gatekeeper

`verifier/` is the only path by which content may become app data. Nothing from
`laboratory/` is trusted until a native tutor marks it `PASS`.

## Status

Milestone 0: directory skeleton and policy only. No grammar JSON, audit CSVs,
verification scripts, or release bundles exist yet.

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
