# Japanese Pack (`ja`) — Verification

M7 full-ladder release: **JLPT N5–N1**, 78 curated editions (N5's frozen 6 plus
18 per new tier), 468 curated blocks, 149 executable grammar patterns and 387
attachment rules. The N5 counts are frozen exactly as shipped in M6 (6 editions /
36 blocks / 21 patterns / 40 rules); the six Reference Linker rows are re-sourced
to authentic Tatoeba sentences (see "Contract B" below). The dictionary is no
longer the M6 slice: `script_characters` ships 2,227 rows (92 kana + 2,135 jōyō
kanji) and `lexical_items` 16,483 rows, and both are tiered N5–N1.

## Dictionary boundary (Option 1: attribution + machine gates, no tutor claim)

Two kinds of row reach the database, and only one of them claims a human read it:

* **Learner-facing content** — `newspaper_blocks` and the grammar tables — comes
  only from `audit_sheets/approved/approved_blocks*.csv` and
  `approved_grammar*.csv`, where every row carries `tutor_status`/
  `review_status = PASS` and a tutor note. `build_verified_db.RELEASE_SHEETS`
  enumerates exactly those sheets, so a missing or unsigned one is a hard stop.
* **Dictionary data** — `script_characters` (KANJIDIC2 + KanjiVG) and
  `lexical_items` (JMdict) — is verbatim upstream data. It ships under the
  attribution contract (`data_sources_attribution`, `licenses.json`) plus the
  machine floors in `build_full_jlpt.validate_dictionary_handoff`, **not** under
  a tutor sign-off, because no human has read ~16k dictionary entries and a sheet
  claiming otherwise would be false provenance.

The floors are `>= 2,227` characters (92 kana + 2,135 jōyō) and `>= 10,000`
lexical rows, with every one of N5–N1 represented in both tables. 2,136 is the
size of the jōyō *list*; 2,135 is the shippable count because 𠮟 (U+20B9F,
KANJIDIC2 grade 8) has no KanjiVG stroke paths and `stroke_paths_json` is
`NOT NULL`. The same thresholds are asserted against the shipped asset by
`BundledDatabaseInvariantsTest.m7DictionaryDepthCoversFullJoyoLadder`, so a
smoke-scale dictionary cannot ship unnoticed.

## Grammar corpora

| File | Tier | Patterns | Rules | Schema |
| --- | --- | --- | --- | --- |
| `grammar_rules/n5_core.json` | N5 | 21 | 40 | Frozen M6 legacy schema |
| `grammar_rules/n4_core.json` | N4 | 32 | 116 | M7 curated schema |
| `grammar_rules/n3_core.json` | N3 | 32 | 93 | M7 curated schema |
| `grammar_rules/n2_core.json` | N2 | 32 | 73 | M7 curated schema |
| `grammar_rules/n1_core.json` | N1 | 32 | 65 | M7 curated schema |

Every N4–N1 pattern carries `status: "curated_validated"`, `grammar_id`,
`pattern`, `surfaces`, `jlpt_level`, `source_id: "LicenseRef-Babel-Original"`,
`meaning`, `attachments`, morphophonemic `transformations`, `exceptions`, and
`validation.positive_cases` + `validation.negative_cases`. `experimental`
patterns are rejected by the grammar gate. The gate executes every case: a
positive case must contain a declared surface (or an inflected surface stem); a
negative case must contain its declared invalid-attachment marker.

Provenance wording: `review_status: "PASS"` records that the **automated** M7
gate validated every case, and `reviewed_by` says
`"Author-curated (M7 automated rule-test validated; pending native-tutor review)"`
on all five docs. No native-tutor panel has signed these corpora yet; the earlier
`"Babel N5/JLPT native-tutor panel"` string claimed otherwise and was replaced.

## Contract A — payload envelope (per newspaper block)

Every `interactive_payload_json` carries, in addition to the typed minigame
fields (`schema_version: 1`, `type`, spans, options):

| Key | Rule |
| --- | --- |
| `payload_version` | Must be `1`. |
| `article_id` | Non-empty; identical for every block in an edition; equals the curated edition key. |
| `sentence_id` | Non-empty and unique within its `article_id` (the upstream Tatoeba id). |
| `sentence_references` | List of `{article_id, sentence_id}`. Every target must resolve to a shipped block. Empty in v1 (cross-edition links are reserved). |
| `pitchAccentMora` | Optional. When present it must be an integer or a list of integers; omitted until an attested pitch-accent source is licensed. Never fabricated. |
| `variantChallenges` | Reserved and unpopulated (`[]`). |

## Contract B — release/DB contract

* `PRAGMA user_version = 1`; `PRAGMA integrity_check = ok`;
  `PRAGMA foreign_key_check` empty; schema mirrors `BabelDatabase.sq` exactly
  (no DDL changes from M6).
* Every edition has exactly 6 blocks covering the frozen six minigames
  (`morning_clipping`, `headline_press`, `kanji_magnifier`, `red_pen`,
  `quote_vs_column`, `anaphora`). `the_rip` remains an M3 script lab.
* 78 editions (target band 75–90), one Benchmark Skip Test per tier (5 total);
  each benchmark covers all six minigames.
* Per-tier kanji ceilings: N5 G1–G2, N4 G1–G4, N3 G1–G6, N2–N1 full jōyō
  (G1–G6 + G8); G9–G10, jinmeiyō and JIS variants are rejected.
* N5 counts are frozen and may not regress: 6 editions, 36 blocks, 21 patterns,
  40 rules, with the G1–G2 slice (92 kana + 240 kanji) still fully present inside
  the release-wide dictionary.
* 100% `[kanji|kana]` ruby coverage, 0 romaji, 0 `NOASSERTION`, 0 NC licences.
* Reference Linker (`anaphora`) blocks are authentic Tatoeba rows that pass the
  full N5 gate stack. `target_text` is never rewritten while keeping an upstream
  id, so every `external_sentence_id` still resolves on tatoeba.org. The N5
  G1–G2 supply is smaller than the edition count, so one authentic row may be
  reused across two editions and says so in its `gate_reasons`.
* Tutor sign-off (strict runs only): every row of every approved release sheet
  carries `tutor_status`/`review_status = PASS` and a non-empty tutor note.
  `scripts/approve_release_audit.py` is the only producer of those sheets; the
  N5 sheets are preserved verbatim **unless** the pending N5 content changed, in
  which case a content-drift check re-signs them (`n5_content_drift`).

## v1 preservation

No table, column, constraint, or index was added or changed for M7. All new
contract data rides inside the existing `interactive_payload_json` column and
the existing grammar tables. `schema_ddl.verify_sync_with_sq` re-materialises
`BabelDatabase.sq` and refuses any drift, so the bundled DB remains a v1
SQLDelight artifact that older clients can open without migration.

## Release command

```powershell
# 0. factory (once per dump refresh): full N5-N1 candidate hand-off
python laboratory/packs/ja/src/build_full_jlpt.py --refresh
# 1. tutor audit sign-off -> audit_sheets/approved/ (PASS rows + notes)
python verifier/packs/ja/scripts/export_audit_csv.py
python verifier/packs/ja/scripts/approve_release_audit.py
# 2. commercial N5-N1 bundle -> release_db/ (+ android assets)
python verifier/packs/ja/scripts/build_verified_db.py --commercial
```

Strict runs refuse every non-PASS input. A smoke DB is stamped
`smoke_test=true` and must never ship:

```powershell
python verifier/packs/ja/scripts/build_verified_db.py --seed-smoke-test
```

## Editions produced

| Tier | Editions | Blocks | Benchmark |
| --- | --- | --- | --- |
| N5 | 6 (5 curated + 1 benchmark, frozen) | 36 | 1 |
| N4 | 18 (17 curated + 1 benchmark) | 108 | 1 |
| N3 | 18 (17 curated + 1 benchmark) | 108 | 1 |
| N2 | 18 (17 curated + 1 benchmark) | 108 | 1 |
| N1 | 18 (17 curated + 1 benchmark) | 108 | 1 |
| **Total** | **78** | **468** | **5** |
