# Japanese Pack (`ja`) — Verification

Milestone 0: folder skeleton only.

Milestone 1 deliverables for this pack:

- `grammar_rules/n5_grammar.json` — 10 citation-backed N5 patterns with
  attachment rules (never inferred from surface endings).
- `audit_sheets/pending_review/` — CSV exports with columns
  `edition_id, block_order, minigame_type, japanese_text, furigana_markup,
  target_grammar_id, english_translation, tutor_status, tutor_notes`.
- `audit_sheets/approved/` — tutor-signed `PASS` rows only.
- `scripts/export_to_sheets.py`, `scripts/verify_integrity.py`.
- `release_db/daily_babel.db` + `licenses.json`.

Kanji-grade gate decision (audit item A5): `G1–G2` for N5, `G1–G4` for N4.
