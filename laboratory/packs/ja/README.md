# Japanese Pack (`ja`)

Active pack. Milestone 1 implemented (all stdlib-only):

- `src/download_sources.py` — bulk-first official archive downloads, SHA-256 +
  URL + version + retrieval date pinned into `raw_data/checksums.json` (the
  provenance ledger the verifier turns into `data_sources_attribution` rows).
- `src/parsers/parse_jmdict.py` — EDICT/JMdict entries → lexical candidates +
  the full surface→readings index used by the okurigana aligner.
- `src/parsers/parse_kanjidic2.py` — handles the archive EDRDG actually serves
  today (`misc/grade`, `radical/rad_value`, `reading_meaning/rmgroup`,
  `query_code/q_code[@qc_type='skip']`) with a defensive branch for the modern
  `radicals/senses` layout.
- `src/parsers/parse_kanjivg.py` — per-file `viewBox` normalization into
  0.0..1.0, stroke ids `kvg:<code>-s<n>`, covers kana (`03042.svg` = あ) and
  kanji (`98df.svg` = 食) uniformly. NOTE: cubic control handles may overshoot
  the unit box slightly (±0.1); anchor points are in-range by construction.
- `src/parsers/parse_tatoeba.py` — per-language jpn/eng TSV join, keeps every
  upstream sentence id.
- `src/validators/gates.py` — `JlptGradeCeilingGate` (N5→G1-G2, N4→G1-G4,
  N3→G1-G6), `ZeroRomajiGate`, `SentenceLengthGate` (conservative morpheme
  proxy; SudachiPy replaces it in M2), `AttributionCompletenessGate`.
- `src/build_candidates.py` — orchestrates parsers + gates and the
  **okurigana-aware ruby aligner** (longest kanji+okurigana headword match;
  kun-confirmed single-kanji fallback is deliberately FLAGged, never shipped).

Known gotchas:
- EDRDG's historic `ducks/` endpoints are dead; the jmdict chain falls back to
  a documented GitHub mirror (ledger records `official=false` lineage).
- The official KANJIDIC2 dump currently served is the *classic* schema (see parser).
- `raw_data/` stays gitignored; nothing scraped, ever.
