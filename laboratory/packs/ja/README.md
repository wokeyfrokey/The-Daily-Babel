# Japanese Pack (`ja`)

Active pack. Milestone 1 built the provenance-safe ingestion spine; **M2**
completed the N5 corpus, editorial editions, morphophonemic grammar contract and
subsetted fonts; **M7** adds the full JLPT N5–N1 factory.

## M7 Full JLPT factory (Fixed Core + Dynamic Morning Clipping)

- `src/build_full_jlpt.py` — the deterministic CLI behind
  `notebooks/04_full_jlpt_colab_factory.ipynb`. It freezes the M6 N5 slice,
  parses the full official dumps, builds a real-sentence candidate pool per tier,
  and curates **17 editions + 1 Benchmark Skip Test** for each of N4, N3, N2, N1.
  N5 keeps its six frozen editions, so the library ships **78 editions / 468
  blocks** with **5 benchmarks**.
- Tier ceilings: N5 → G1–G2, N4 → G1–G4, N3 → G1–G6, N2/N1 → full jōyō
  (G1–G6 + G8). G9–G10, jinmeiyō and JIS variants never enter a pool.
- Every curated block is allocated only after its typed payload passes all
  v5.0.0 payload-integrity gates, so a published edition cannot carry a broken
  card, split predicate, mismatched magnifier distractor, no-op red-pen fix,
  tautological anaphora or unannotated kanji.
- N2 and N1 share the jōyō kanji ceiling; the pool is split deterministically in
  half, with N1 taking its cue-matched advanced sentences first.
- Commercial guarantees: 0 NonCommercial data, 0 LLM-authored learner text,
  0 romaji, 100% `[kanji|kana]` ruby. `lexical_media` is deferred to v2.0.
- Contract A adds `payload_version`, `article_id`, `sentence_id`,
  `sentence_references`, reserved-empty `variantChallenges`, and optional
  `pitchAccentMora` to every payload. No pitch accent is invented: the key is
  omitted until an attested source is licensed.

Outputs in `out/`: `candidate_blocks.jsonl` (N5 frozen rows + N4–N1 curated),
`candidate_blocks_pool.jsonl` (frozen N5 pool), `attribution.jsonl`, and
`full_jlpt_manifest.json`.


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
