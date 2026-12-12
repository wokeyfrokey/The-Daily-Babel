# Japanese Pack (`ja`) — Verification

Milestone M2 implemented: 21-pattern `grammar_rules/n5_core.json` (20 academic
N5 patterns + `shika` polarity, draft `pending_native_tutor_signoff`),
`scripts/schema_ddl.py`, `scripts/export_audit_csv.py`,
`scripts/build_verified_db.py`, and the curated 5-edition + 1-benchmark N5
newspaper set produced by the laboratory.

## What the release gate enforces

- Kanji-grade gate ruling (audit item A5): `G1–G2` for N5, `G1–G4` for N4,
  `G1–G6` for N3 — enforced in gates AND re-verified against the final DB
  (release gate 4). G8–G10 and JIS/compat variants are excluded.
- Strict runs refuse every non-PASS input (proven: smoke grammar drafts are
  rejected outside `--seed-smoke-test`).
- `PRAGMA user_version = 1` (SQLDelight schema contract) and
  `PRAGMA foreign_key_check` must be empty (release gates 0 and 2).
- Schema drift gate (`schema_ddl.verify_sync_with_sq`) compares full column
  types, NOT NULL/default/PK order, foreign keys, and index sets against
  `shared/.../BabelDatabase.sq`.
- Canonical kana count is exactly **92** (46 hiragana + 46 katakana).
- Benchmark edition must cover all six frozen minigame types:
  `morning_clipping`, `headline_press`, `kanji_magnifier`, `red_pen`,
  `quote_vs_column`, `anaphora`. (`the_rip` is an M3 script lab, not a
  newspaper block.)
- Every block carries a `target_grammar_id` that resolves to
  `grammar_patterns`.
- `grammar_attachment_rules.preceding_pos` must use the canonical vocabulary
  (`noun`, `ru_verb`, `u_verb`, `irregular_verb`, `i_adj`, `na_adj`); `any`
  catch-alls are rejected, and every pattern needs at least one rule.
- Payload gate: `interactive_payload_json.type` equals `minigame_type`, every
  span resolves to `target_text[start:end]`, and `headline_press` tiles,
  `red_pen` options, `quote_vs_column` answers and `anaphora` spans are
  internally consistent. Astral characters are rejected so Python `len()` and
  Kotlin `String.length` offsets cannot diverge.
- `--commercial` nulls every CC BY-NC-SA `skip_code` and verifies zero leaked
  codes; `licenses.json` records the commercial mode, schema version, dataset
  attribution and font licences.

## Editions produced in smoke and full runs

| # | Edition | section | benchmark |
|---|---------|---------|-----------|
| 1 | Local Bulletin | bulletin | no |
| 2 | Weather | weather | no |
| 3 | Café Notice | bulletin | no |
| 4 | Train Directions | bulletin | no |
| 5 | Short Interview | interview | no |
| 6 | N5 Placement Benchmark | benchmark | **yes** |

Each edition has six blocks, one per frozen minigame, with typed JSON payloads
(`schema_version: 1`, `type` discriminator, character-offset spans,
options/answers). The `type` value must equal `minigame_type`.

## Smoke command

```powershell
python verifier/packs/ja/scripts/build_verified_db.py --seed-smoke-test
python verifier/packs/ja/scripts/build_verified_db.py --seed-smoke-test --commercial
```

`release_db/daily_babel.db` + `licenses.json` are generated artifacts
(gitignored). The smoke DB is stamped `smoke_test=true` and must never ship.
A strict run refuses until `review_status == "PASS"` in `n5_core.json`.
