# Japanese Pack (`ja`)

Active pack. Milestone 1 built the provenance-safe ingestion spine; **Milestone
M2** completes the N5 corpus, editorial editions, morphophonemic grammar
contract and subsetted fonts.

## Pipeline (stdlib-only ingestion; fonts need `fonttools`)

- `src/download_sources.py` — bulk-first official archive downloads, SHA-256 +
  URL + version + retrieval date pinned into `raw_data/checksums.json` (the
  provenance ledger the verifier turns into `data_sources_attribution` rows).
- `src/parsers/parse_jmdict.py` — EDICT/JMdict entries → lexical candidates +
  the full surface→readings index used by the okurigana aligner.
- `src/parsers/parse_kanjidic2.py` — handles the archive EDRDG actually serves
  (`misc/grade`, `radical/rad_value`, `reading_meaning/rmgroup`,
  `query_code/q_code[@qc_type='skip']`) with a defensive branch for the modern
  `radicals/senses` layout. `accepted_stroke_count` is strictly the **first**
  `<stroke_count>`; `nanori` (T1) and `rad_name` (T2) are stripped.
- `src/parsers/parse_kanjivg.py` — per-file `viewBox` normalization into
  0.0..1.0; emits **only** the canonical 92 `KANA_BASE` glyphs plus real CJK
  ideographs. Small/voiced/archaic kana, `・`, `ー`, `ヽ`, `ヾ` and JIS variant
  glyphs can never enter `stroke_paths.jsonl`.
- `src/parsers/parse_tatoeba.py` — per-language jpn/eng TSV join, keeps every
  upstream sentence id.
- `src/validators/gates.py` — composable M2 gate list:
  `JlptGradeCeilingGate` (N5→G1–G2, N4→G1–G4, N3→G1–G6; G8–G10 and JIS
  variants rejected), `SentenceLengthGate` (12 token-proxy units at N5),
  `ZeroRomajiGate`, `SovOrderGate`, `DialectSlangGate` (Osaka/Yamaguchi,
  archaic negation, net slang), `PragmaticModalGate` (bare 3rd-person stance
  needs `mitai`/`sō`/`rashii`), `EditorialRegisterGate` and
  `AttributionCompletenessGate`.
- `src/validators/test_gates.py` — 21 stdlib `unittest` checks for the gates and
  the grammar contract.
- `src/build_candidates.py` — orchestrates parsers + gates, the
  okurigana-aware ruby aligner, five curated editions + one placement
  benchmark, and typed per-minigame payloads. `candidate_blocks_pool.jsonl`
  retains every machine-PASS N5 row before editorial selection.
- `subset_fonts.py` — `fonttools` subsetter for **Noto Serif JP** and **Noto
  Sans JP**: 92 kana + 2136 jōyō kanji (grades 1–6, 8 = N5–N1 inventory) +
  newspaper punctuation. Outputs two static TTFs to
  `clients/android-app/src/main/res/font/` and enforces the **< 4 MiB** total.

## Curated N5 editions (deterministic, real Tatoeba sentences)

| # | Edition | `section_type` | Blocks |
|---|---------|----------------|--------|
| 1 | Local Bulletin | `bulletin` | 6 |
| 2 | Weather | `weather` | 6 |
| 3 | Café Notice | `bulletin` | 6 |
| 4 | Train Directions | `bulletin` | 6 |
| 5 | Short Interview | `interview` | 6 |
| 6 | N5 Placement Benchmark | `benchmark` (benchmark=1) | 6 |

Every edition covers the six minigames permitted by the frozen
`BabelDatabase.sq` CHECK: `morning_clipping`, `headline_press`,
`kanji_magnifier`, `red_pen`, `quote_vs_column`, `anaphora`. **`the_rip` is an
M3 script-lab loop, not a `newspaper_blocks` minigame**, so it is intentionally
absent from the DB taxonomy (the frozen contract is authoritative).

Each block carries a valid `target_grammar_id` FK and a typed JSON payload
(`schema_version: 1`, `type` = the kotlinx `@SerialName` discriminator, spans as
BMP character offsets, choices/answers). Payloads never use a `minigame` key —
the sealed `MinigamePayload` classDiscriminator is `type`.

## Usage

```powershell
python laboratory/packs/ja/src/build_candidates.py --smoke   # tiny real slice
python laboratory/packs/ja/src/build_candidates.py --full    # full dump scan
python laboratory/packs/ja/subset_fonts.py                   # 2 subsets < 4 MiB
python laboratory/packs/ja/subset_fonts.py --check           # cmap audit + size budget
python -m unittest discover -s laboratory/packs/ja/src/validators -p "test_*.py"
```

Known gotchas:
- EDRDG's historic `ducks/` endpoints are dead; the jmdict chain falls back to
  a documented GitHub mirror (ledger records `official=false` lineage).
- The official KANJIDIC2 dump currently served is the *classic* schema.
- `raw_data/` stays gitignored; nothing scraped, ever.
