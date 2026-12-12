# Japanese Pack (`ja`) — Verification

Milestone 1 implemented: 20-pattern `grammar_rules/n5_core.json` (draft,
`pending_native_tutor_signoff`), `scripts/schema_ddl.py`,
`scripts/export_audit_csv.py`, `scripts/build_verified_db.py`.

- Kanji-grade gate ruling (audit item A5): `G1–G2` for N5, `G1–G4` for N4 —
  enforced in gates AND re-verified against the final DB (release gate 4).
- Strict runs refuse every non-PASS input (proven: smoke grammar drafts are
  rejected outside `--seed-smoke-test`).
- `release_db/daily_babel.db` + `licenses.json` are generated artifacts
  (gitignored) reproduced by the smoke command in `verifier/README.md`.
- Release gate 0 verifies `PRAGMA user_version == SCHEMA_VERSION == 1`; the
  drift gate (`schema_ddl.verify_sync_with_sq`) compares full column types,
  NOT NULL/default/PK order, foreign keys, and index sets.
- Base kana are the canonical **92** (46 hiragana + 46 katakana); iteration
  marks, `ー`, `・`, and archaic kana are excluded by the KanjiVG parser.
- **Known M1 smoke-scope limits (deliberate, not tutor-approved):** the smoke
  DB holds **1** newspaper edition (`is_benchmark_test = 0`; the 5-edition +
  1-benchmark layout is M2 editorial work), `target_grammar_id` links are
  deferred (0/60 blocks linked while 20 patterns ship), and only **2 of 6**
  minigame types are produced (`red_pen`, `kanji_magnifier`; the CHECK accepts
  all six).
