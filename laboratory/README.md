# Laboratory — Offline Curation Pipeline

The `laboratory/` tree turns open-source dictionary/script dumps into candidate
content for `verifier/` review. It is **never** bundled into the Android app and
**never** runs at app runtime.

## Status

Milestone 1: **implemented** — `src/download_sources.py` (checksum-pinned bulk
ingestion), four stdlib-only parsers, composable gates in `src/validators/`,
and the `src/build_candidates.py` orchestrator. Parsers deliberately use only
the Python standard library (`gzip`/`bz2`/`ElementTree`) so the pipeline runs
on any machine without wheels; SudachiPy-based length/token refinement lands
in Milestone 2 via `requirements.txt`.

## Language packs

Each language is a self-contained pack so a new language never requires
refactoring the engine:

```text
laboratory/
└── packs/
    └── ja/                 # Japanese (active)
        ├── notebooks/      # 01_ingest, 02_filter_and_tag, 03_bundle_release_db
        ├── src/
        │   ├── parsers/    # jmdict_parser.py, kanjidic_parser.py, kanjivg_parser.py
        │   ├── validators/ # CurationGate implementations + tier gate lists
        │   └── templates/  # semantic-slot N5 bulletin builders
        └── raw_data/       # gitignored upstream dumps
```

Future packs (`de/`, `it/`, `fr/`, `zh/`) mirror this layout. They share the
same gate protocol and emit the same normalized tables with a different
`language_code`.

## Local setup

```bash
cd laboratory
python -m venv .venv
# Windows: .venv\Scripts\activate
# macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
```

## Non-negotiable data ethics

1. **Bulk dumps first.** Download official archives into `packs/<lang>/raw_data/`
   and parse them locally. Web requests are a last resort.
2. **No unverified sentences.** Nothing leaves `laboratory/` for `verifier/`
   without passing every active gate for its tier.
3. **No fabricated linguistics.** Never author Japanese sentences, readings, or
   glosses by hand or by generation; they come from JMdict, KANJIDIC2, KanjiVG,
   and Tatoeba, then pass tutor audit.
4. **Polite crawling only.** `robots.txt` + ToS compliance, honest User-Agent,
   randomized 10–15 s delays, response caching, hard stop on 403, backoff on 429.
5. **Attribution is mandatory.** Every ingested record keeps its upstream
   `source_id` (schema amendment scheduled for Milestone 1).

## Pipeline contract

`laboratory/` → `verifier/` → `shared/` → `clients/android-app/`.
The laboratory only produces candidates; only `verifier/` may emit the release
bundle (`packs/<lang>/release_db/daily_babel.db` + `licenses.json`).
