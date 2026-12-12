# Japanese Pack (`ja`)

Active Milestone 1 pack: JMdict / KANJIDIC2 / KanjiVG / Tatoeba ingestion with
N5–N4 curation gates.

Milestone 1 will add:

- `src/parsers/jmdict_parser.py`, `kanjidic_parser.py`, `kanjivg_parser.py`
- `src/validators/` gates (kanji-grade cap `G1–G2` for N5, `G1–G4` for N4,
  SOV, dialect/slang quarantine, pragmatic modal, SudachiPy furigana alignment)
- `src/templates/` N5 bulletin builders
- `notebooks/01_ingest`, `02_filter_and_tag`, `03_bundle_release_db`
- a `build_seed_db.py` entrypoint (referenced by spec 08 §4)

Nothing in this pack is data yet — no sentences, readings, or glosses are
invented at Milestone 0.
