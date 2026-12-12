# 06 — Ethics, Open-Source Licensing & Data Governance Specification

> **Instructions for AI Coding Agent (DeepSeek):**
> Treat this document as a **hard legal and ethical compliance gate** when building `laboratory/` scripts, `verifier/` integrity checks, and the in-app **Licenses & Attribution** screen. Never write unbounded scrapers, never strip license/attribution metadata, and never ingest copyrighted news articles or proprietary textbooks verbatim.

---

## 1. Approved Data Sources & Open-Source License Matrix

Project Monolith relies strictly on **open-source, Creative Commons, or public-domain** lexical datasets. Every record ingested into `japanese_news.db` must retain a `source_id` foreign key pointing to its upstream license.

| Data Source | What We Gather | License & Holder | Compliance & Commercial-Use Rules |
| :--- | :--- | :--- | :--- |
| **JMdict (`JMdict_e.gz`)** | Headwords, kana readings, POS tags, English glosses, lexical stratum | **CC BY-SA 4.0** (Electronic Dictionary Research and Development Group — EDRDG) | **Attribution + ShareAlike:** Must credit EDRDG and link to the EDRDG Licence Statement. Any redistributed derivative dictionary data must remain CC BY-SA 4.0. |
| **KANJIDIC2 (`kanjidic2.xml.gz`)** | 13,108 kanji metadata: `grade` (`G1–G6`, `G8`), first `<stroke_count>`, radicals, readings | **CC BY-SA 4.0** (EDRDG) | **Attribution + ShareAlike:** Credit EDRDG. **Important:** Exclude or isolate Jack Halpern's `SKIP` codes if the app ever transitions to commercial use (see NC note below). |
| **SKIP Codes** *(inside KANJIDIC2)* | Spatial kanji indexing patterns (`l-m-n`) | **CC BY-NC-SA 4.0** (Jack Halpern / Kanji Dictionary Publishing Society) | **Non-Commercial (NC) Warning:** Free for non-commercial educational/capstone builds. If Project Monolith is ever monetized, `laboratory/` must strip `skip_code` via a `COMMERCIAL_BUILD=true` flag. |
| **KanjiVG** | Ordered SVG stroke-order vector paths for *hiragana*, *katakana*, and *jōyō* kanji | **CC BY-SA 3.0** (Copyright © 2009–2012 Ulrich Apel) | **Attribution + ShareAlike:** Credit Ulrich Apel and KanjiVG. Derivative stroke-coordinate JSON arrays must remain CC BY-SA 3.0. |
| **Tatoeba** | Curated example sentences (only rows passing `verifier/` gates) | **CC BY 2.0 FR** (Tatoeba Project) | **Attribution:** Credit Tatoeba and preserve `external_tatoeba_id` for error reporting upstream. |
| **Noto Sans JP & Noto Serif JP** | Subsetted Japanese print/UI fonts | **SIL Open Font License (OFL) 1.1** (Google Fonts) | Free for commercial and non-commercial embedding; include the OFL license text in app credits. |
| **Academic Grammar Rules** | Attachment formulas (`V-masu + tai`, `i-adj-ku + nai`, etc.) | **Factual Linguistic Rules** (with academic citations) | **Fair Use / Non-Copyrightable Facts:** Grammatical rules themselves cannot be copyrighted, but **never copy** textbook prose, explanations, or proprietary example sentences verbatim. Write original, concise 1–2 line diagnostics and cite the reference (e.g., *Essential Japanese Grammar*). |

### Strictly Forbidden Sources (Do Not Ingest)
* **Copyrighted Japanese Newspapers (*Asahi*, *Yomiuri*, *Mainichi*, *NHK* full articles):** Never scrape or redistribute copyrighted news articles verbatim. Use *NHK Easy* or real newspapers only as structural inspiration for N5–N1 register conventions; generate original micro-bulletins via `verifier/`-audited templates and CC-BY Tatoeba sentences.
* **Proprietary Audio / Paid Platforms:** Never scrape audio or content from WaniKani, JapanesePod101, Bunpro, or Duolingo. Use Android's built-in offline `TextToSpeech` (`Locale.JAPANESE`).

---

## 2. Designing `laboratory/` for Ethical, Polite Acquisition

Following **AWS Prescriptive Guidance for Ethical Web Crawlers**, **DataCamp (2025)**, and **Jisho.org's volunteer-maintainer guidelines**, `laboratory/` must prioritize **bulk open XML/SVG dumps** over web scraping.

### 2.1 Bulk-First Hierarchy (Minimize Server Load)
1. **Primary Ingestion (0 Web Requests):** Download official compressed archives (`JMdict_e.gz`, `kanjidic2.xml.gz`, KanjiVG GitHub release, Tatoeba `.tar.bz2` exports) directly into `laboratory/raw_data/` (gitignored).
2. **Supplemental Web Fetching (Last Resort Only):** Only query Jisho.org if a specific metadata tag (e.g., common-word badge or JLPT tag cross-check) is missing from bulk dumps.

### 2.2 Mandatory Ethical Crawler Guardrails (`laboratory/src/fetcher/`)
If any HTTP fetcher is implemented in `laboratory/`, it **must** enforce all six rules in code:
1. **`robots.txt` & ToS Compliance:** Parse `robots.txt` for both desktop and mobile user agents before fetching any URL; respect HTML `<meta name="robots">` directives and site Terms of Service.
2. **Transparent `User-Agent`:** Declare an honest header identifying the bot and developer contact:
   `User-Agent: ProjectMonolithEduBot/1.0 (+mailto:your-email@example.com; non-commercial educational research)`
3. **Polite Rate Limiting & Small Batches:** Enforce randomized delays of **10–15 seconds per request** (maximum 25–50 terms per batch). Never run concurrent/parallel scraping threads against volunteer-maintained sites like Jisho.org.
4. **Local Response Caching (`scrape_cache`):** Persist every raw HTTP response locally before parsing so a URL is never fetched twice during parser iteration.
5. **Adaptive Error Handling & Circuit Breakers:**
   * On **HTTP `429` (Too Many Requests):** Immediately pause and apply exponential backoff.
   * On repeated **HTTP `403` (Forbidden):** Trip a hard circuit breaker, halt the batch completely, and log an alert—never bypass anti-bot protections.
6. **Outbound-Only Security:** Run Colab/local crawler jobs in an outbound-only configuration with no exposed inbound ports.

---

## 3. Verifier & Release-Build Compliance Gates (`verifier/`)

`verifier/scripts/verify_integrity.py` must run automated license checks before outputting `verifier/release_db/japanese_news.db`:
* **Attribution Completeness:** Assert that every row in `lexical_items`, `kanji_characters`, and `newspaper_blocks` has a non-null `source_id` matching a valid entry in `data_sources_attribution`.
* **Commercial-Mode Filter (`--commercial` flag):** Automatically nulls out `skip_code` (CC BY-NC-SA 4.0) and any NC-licensed fields if compiling a commercial release.
* **Auto-Generated `LICENSES.json`:** Exports an up-to-date attribution manifest into `clients/android-app/src/main/assets/licenses.json` so the Android app's **About / Open-Source Licenses** screen is always accurate and legally compliant.

---

## 4. Learner Privacy & Research Ethics

Because Project Monolith logs `player_mistake_logs` and `player_srs_state` for mastery-based progression and empirical evaluation:
1. **100% On-Device Privacy:** All telemetry stays locally inside the user's SQLite database. Zero background analytics trackers, ad SDKs, or silent cloud uploads.
2. **Opt-In Pilot Export (For Thesis / Capstone Studies):** If used in a university pilot study (modeled on *Kanji Journey* / *Bunshiki*), learners must provide **informed consent** and manually trigger an **anonymized CSV export** (stripping names, device IDs, and emails) before sharing data with researchers.
3. **Upstream Error Contribution:** When native-tutor audits in `verifier/` uncover genuine errors in JMdict, KANJIDIC2, or Tatoeba entries, maintainers should report fixes back upstream via JMdict's editorial form or Tatoeba's issue tracker to give back to the open-source community.