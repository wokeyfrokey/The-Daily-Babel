# Relational Database Schema and Ethical Scraping Pipeline Architecture

## 1. Architectural Overview: Decoupling Curriculum Backbone from Scraped Enrichment

Designing an interactive Japanese language learning game across JLPT N5 through N1 requires resolving a fundamental tension in computer-assisted language learning (CALL): open dictionary resources provide vast lexical and sentence coverage, yet raw scraped data is too noisy, ungraded, and pragmatically inconsistent to serve directly as a teaching curriculum. As established in the project's Review of Related Literature and design strategy, the system must anchor its progression in a structured academic grammar syllabus while treating bulk open-source dictionary dumps and scraped web pages as enriched, locally cached data layers.

To support both single-player local deployment and multi-user server environments, the relational schema is designed for portability across **SQLite** and **PostgreSQL**. Standard SQLite- and PostgreSQL-compatible column types (`INTEGER`, `TEXT`, `REAL`, `BOOLEAN`, `TIMESTAMP`) and explicit foreign-key constraints ensure that the same data model runs locally in an embedded SQLite file during prototyping or scales to PostgreSQL in production. Rather than querying external web pages during live gameplay, the architecture enforces a strict separation between **ingestion and curation** (handled offline or in scheduled background batches by a Python pipeline) and **runtime gameplay** (which reads exclusively from validated relational tables).

---

## 2. Relational Database Schema (SQLite and PostgreSQL Compatible)

The database is organized into four normalized domains: academic grammar patterns, lexical and kanji metadata with explicit licensing attribution, curated example sentences linked to grammar rules, and player spaced-repetition (SRS) state with diagnostic mistake logs. Every curated entity carries provenance metadata so the application can satisfy open-source attribution requirements and trace errors back to upstream datasets.

### 2.1 Academic Grammar Patterns and Attachment Rules

The academic grammar domain serves as the curriculum backbone across JLPT N5–N1. As documented in *Essential Japanese Grammar* and *Usage-based Approaches to Japanese Grammar*, Japanese morphology and syntax depend on strict attachment constraints—such as distinguishing *ru*-verbs, *u*-verbs, and *suru*-compounds, separating *na*-type from *no*-type adjectival nouns, and enforcing negative polarity with particles like *shika*. Storing attachment rules in a dedicated child table rather than a single unstructured text blob enables the validation pipeline and the game's sentence-builder UI to enforce morphological accuracy programmatically.

| Table & Column | Data Type & Constraints | Source Mapping & Architectural Purpose |
| :--- | :--- | :--- |
| `grammar_patterns.grammar_id` | `TEXT PRIMARY KEY` | Immutable academic identifier (e.g., `N5-GRAM-001`, `N4-TE-MIRU`) anchoring curriculum progression and sentence mapping. |
| `grammar_patterns.jlpt_level` | `TEXT NOT NULL CHECK (jlpt_level IN ('N5','N4','N3','N2','N1'))` | Target proficiency tier aligned with the Japan Foundation's five-level JLPT framework. |
| `grammar_patterns.pattern_name` | `TEXT NOT NULL` | Canonical surface form of the pattern (e.g., `〜てみる`, `〜ようにする`, `〜わけではない`, `〜にとどまらず`). |
| `grammar_patterns.structural_category` | `TEXT NOT NULL` | Grammatical class (`verb_auxiliary`, `particle_polarity`, `adjectival_noun`, `conditional`, `nominalizer`, `honorific`). |
| `grammar_patterns.meaning_gloss` | `TEXT NOT NULL` | Concise core English meaning used for quick reference and card reveals. |
| `grammar_patterns.nuance_notes` | `TEXT NOT NULL` | Academic usage notes contrasting similar forms (e.g., *tame ni* vs. *yō ni*, *hazu da* vs. *ni chigainai*, or *to* vs. *tara* main-clause restrictions). |
| `grammar_patterns.register_restriction` | `TEXT NOT NULL DEFAULT 'standard'` | Flags whether the pattern is restricted to `standard`, `spoken_casual`, `formal_written`, or `archaic` registers. |
| `grammar_attachment_rules.rule_id` | `INTEGER PRIMARY KEY` | Unique identifier for each morphological attachment condition belonging to a grammar pattern. |
| `grammar_attachment_rules.grammar_id` | `TEXT NOT NULL REFERENCES grammar_patterns(grammar_id)` | Foreign key linking the attachment constraint to its parent academic grammar pattern. |
| `grammar_attachment_rules.preceding_pos` | `TEXT NOT NULL` | Required part of speech (`ru_verb`, `u_verb`, `irregular_verb`, `i_adj`, `na_adj`, `no_adj`, `noun`). |
| `grammar_attachment_rules.required_inflection` | `TEXT NOT NULL` | Exact morphological slot required before attachment (e.g., `masu_stem`, `te_form`, `plain_dict`, `nai_form`, `ta_form`, `ku_form`, `bare_stem`). |
| `grammar_attachment_rules.forbidden_forms` | `TEXT` | Comma-separated or JSON list of invalid attachments to block (e.g., blocking `da` after *i*-adjective dictionary forms, or blocking `no` before `da`/`desu` in nominalized predicates). |
| `grammar_attachment_rules.polarity_constraint` | `TEXT DEFAULT 'any'` | Enforces clause polarity where required (`negative_only` for *shika* or interrogative + *mo*; `non_past_only`; `any`). |
| `grammar_attachment_rules.clause_constraints` | `TEXT` | Subordination and subject rules (e.g., prohibiting subject switches or sentence-final particles *yo*/*ne* inside *nagara*, *tsutsu*, *kara*, or *keredo* clauses). |

Separating `grammar_attachment_rules` from `grammar_patterns` allows a single grammar point—such as *bāi* or *aida*—to hold multiple valid attachment rows (for example, `noun + no`, `na_adj + na/no`, and `verb + plain/ta/nai`) while keeping validation queries deterministic.

### 2.2 Lexical Items, Kanji Metadata, and Source Attribution

Lexical and character data originate from multiple open datasets with distinct schemas and licensing terms. As documented in the Jisho.org FAQ, the JMdict Project specification, and the KANJIDIC2 documentation, a compliant architecture must track upstream provenance (`data_sources_attribution`), preserve JMdict's separation between kanji orthography, kana readings, and multilingual senses, and isolate noisy KANJIDIC2 fields such as *jinmeiyō* name grades (`G9`–`G10`), *nanori* name readings (`T1`), secondary stroke miscounts, JIS glyph variants (`XJ0`–`XJ2`), and pre-2010 JLPT levels (`1`–`4`).

| Table & Column | Data Type & Constraints | Source Mapping & Architectural Purpose |
| :--- | :--- | :--- |
| `data_sources_attribution.source_id` | `TEXT PRIMARY KEY` | Canonical identifier (`jmdict`, `kanjidic2`, `jmnedict`, `radkfile`, `jisho_scrape`, `tatoeba`, `jreibun`, `kanjivg`, `wanikani_audio`, `waller_jlpt`). |
| `data_sources_attribution.source_name` | `TEXT NOT NULL` | Official project or dataset name (e.g., Electronic Dictionary Research and Development Group, Tatoeba Project). |
| `data_sources_attribution.license_type` | `TEXT NOT NULL` | Exact license string (`EDRDG_Licence`, `CC-BY-SA-4.0`, `CC-BY-SA-3.0`, `CC-BY`, `CC-BY-NC-SA-4.0`). |
| `data_sources_attribution.attribution_text` | `TEXT NOT NULL` | Required display credit string (including copyright holders such as Ulrich Apel for KanjiVG or Jack Halpern for SKIP codes). |
| `data_sources_attribution.last_synced_at` | `TIMESTAMP NOT NULL` | Timestamp of the most recent bulk XML import or scrape batch for auditability. |
| `lexical_items.lex_id` | `INTEGER PRIMARY KEY` | Internal surrogate primary key for each lexical entry. |
| `lexical_items.jmdict_ent_seq` | `INTEGER UNIQUE` | JMdict entry sequence number (`ent_seq`) when ingested from JMdict XML, enabling idempotent daily updates. |
| `lexical_items.headword_kanji` | `TEXT` | Primary orthographic form (from JMdict `k_ele` or Jisho headword); nullable for kana-only words. |
| `lexical_items.primary_reading` | `TEXT NOT NULL` | Primary hiragana or katakana reading (from JMdict `r_ele`). |
| `lexical_items.pos_tag` | `TEXT NOT NULL` | Normalized part-of-speech tag (`ru_verb`, `u_verb`, `suru_verb`, `i_adj`, `na_adj`, `no_adj`, `noun`, `adverb`, `particle`). |
| `lexical_items.jlpt_tag` | `TEXT CHECK (jlpt_tag IN ('N5','N4','N3','N2','N1','ungraded'))` | Normalized JLPT tier, sourced from Jisho / Jonathan Waller's JLPT Resources and flagged as unofficial. |
| `lexical_items.is_common` | `BOOLEAN NOT NULL DEFAULT FALSE` | Priority indicator derived from JMdict priority tags or Jisho's common-word badge. |
| `lexical_items.rendaku_validated` | `BOOLEAN NOT NULL DEFAULT TRUE` | Confirms compound readings follow stored lexical entries rather than automated rule generation, respecting Lyman's Law. |
| `lexical_items.source_id` | `TEXT NOT NULL REFERENCES data_sources_attribution(source_id)` | Foreign key linking the lexical record to its upstream license and attribution. |
| `lexical_senses.sense_id` | `INTEGER PRIMARY KEY` | Unique identifier for each distinct meaning/sense of a lexical entry. |
| `lexical_senses.lex_id` | `INTEGER NOT NULL REFERENCES lexical_items(lex_id)` | Foreign key to the parent lexical item. |
| `lexical_senses.gloss_en` | `TEXT NOT NULL` | English definition gloss from JMdict (`sense`) or Jisho. |
| `lexical_senses.gloss_ja` | `TEXT` | Optional Japanese (L2) definition, supporting research showing L2 glosses outperform L1-only glosses for retention. |
| `lexical_senses.misc_register_tags` | `TEXT` | Dialectal or register flags (`dialect_osaka`, `dialect_yamaguchi`, `slang`, `archaic`, `vulgar`) used to quarantine non-standard items. |
| `kanji_characters.kanji_literal` | `TEXT PRIMARY KEY` | Single UTF-8 kanji character (`<literal>` in KANJIDIC2). |
| `kanji_characters.ucs_codepoint` | `TEXT NOT NULL` | Unicode code-point (`cp_type="ucs"`). |
| `kanji_characters.jis_standard` | `TEXT` | Origin standard (`jis208`, `jis212`, or `jis213`) covering the 13,108 KANJIDIC2 characters. |
| `kanji_characters.variant_jis_codes` | `TEXT` | Cross-referenced JIS glyph variants (`XJ0`, `XJ1`, `XJ2` from `<variant>` in KANJIDIC2) to prevent beginner glyph confusion. |
| `kanji_characters.classical_radical` | `INTEGER NOT NULL` | Classical radical number (`rad_type="classical"`). |
| `kanji_characters.grade` | `INTEGER` | Ministry of Education grade (`1`–`6` *kyōiku*, `8` *jōyō*, `9`–`10` *jinmeiyō*). |
| `kanji_characters.accepted_stroke_count` | `INTEGER NOT NULL` | Strictly the **first** `<stroke_count>` element in KANJIDIC2; subsequent miscount values are discarded. |
| `kanji_characters.mainichi_freq_rank` | `INTEGER` | Frequency rank (`1`–`2501`) from *Mainichi Shimbun*; stored with awareness of its journalistic bias. |
| `kanji_characters.pre2010_jlpt` | `INTEGER CHECK (pre2010_jlpt IN (1, 2, 3, 4))` | Raw pre-2010 KANJIDIC2 `<jlpt>` value (`1`–`4`), preserved for lineage without treating it as a 1:1 N5–N1 equivalent. |
| `kanji_characters.target_jlpt_tier` | `TEXT CHECK (target_jlpt_tier IN ('N5','N4','N3','N2','N1','beyond_jlpt'))` | Curated modern tier mapped from Japan Foundation N5 lists and split pre-2010 levels (old Level 2 split across N2/N3). |
| `kanji_characters.skip_code` | `TEXT` | Jack Halpern's SKIP pattern code (`qc_type="skip"`), attributed under CC-BY-NC-SA 4.0. |
| `kanji_characters.kanjivg_svg_path` | `TEXT` | Local path or SVG identifier for stroke-order animations from KanjiVG (CC-BY-SA 3.0). |
| `kanji_readings.reading_id` | `INTEGER PRIMARY KEY` | Surrogate primary key for each individual kanji reading. |
| `kanji_readings.kanji_literal` | `TEXT NOT NULL REFERENCES kanji_characters(kanji_literal)` | Foreign key to `kanji_characters`. |
| `kanji_readings.reading_type` | `TEXT NOT NULL CHECK (reading_type IN ('ja_on','ja_kun','nanori','rad_name'))` | Distinguishes standard *onyomi*/*kunyomi* from `nanori` (`T1`) name readings and `rad_name` (`T2`), enabling beginner exclusion. |
| `kanji_readings.reading_text` | `TEXT NOT NULL` | Kana string (katakana for `ja_on`, hiragana with `-` prefix/suffix and `.` okurigana markers for `ja_kun`). |

### 2.3 Curated Example Sentences Mapped to Grammar IDs

Jisho.org's example sentences originate from Tatoeba and Jreibun, and Jisho's FAQ explicitly warns that errors occur in Japanese sentences, English translations, and furigana alignment. Furthermore, usage-based linguistics research demonstrates that spontaneous Japanese routinely drops particles, violates canonical SOV word order, and mixes regional dialects. Consequently, raw scraped sentences must never enter gameplay directly; they must pass through an audit table (`example_sentences`) that records validation status, register, word-order compliance, and explicit links to academic `grammar_id` targets.

| Table & Column | Data Type & Constraints | Source Mapping & Architectural Purpose |
| :--- | :--- | :--- |
| `example_sentences.sentence_id` | `INTEGER PRIMARY KEY` | Surrogate primary key for each curated or candidate sentence. |
| `example_sentences.external_tatoeba_id` | `INTEGER` | Upstream Tatoeba sentence ID when available, enabling error reporting and deduplication. |
| `example_sentences.japanese_text` | `TEXT NOT NULL` | Full Japanese sentence surface text. |
| `example_sentences.furigana_markup` | `TEXT NOT NULL` | Validated ruby/furigana alignment checked against JMdict readings; **never** romaji. |
| `example_sentences.english_translation` | `TEXT NOT NULL` | Curated English translation. |
| `example_sentences.jlpt_level` | `TEXT NOT NULL CHECK (jlpt_level IN ('N5','N4','N3','N2','N1'))` | Effective difficulty ceiling determined by the highest-tier kanji, vocabulary, and grammar in the sentence. |
| `example_sentences.is_sov_canonical` | `BOOLEAN NOT NULL DEFAULT TRUE` | Flags strict predicate-final SOV structure; required `TRUE` for N5/N4 beginner drills. |
| `example_sentences.register_tag` | `TEXT NOT NULL DEFAULT 'standard'` | Register classification (`standard`, `polite_desu_masu`, `casual_spoken`, `literary`, `dialect_quarantined`). |
| `example_sentences.pragmatic_modal_ok` | `BOOLEAN NOT NULL DEFAULT TRUE` | Confirms third-person internal-state predicates (`-ta-gatte-iru`) include mitigating modals (*mitai*, *sō*, *rashii*, *-n-desu-tte*) and honorifics exclude counter-benefactive verbs. |
| `example_sentences.curation_status` | `TEXT NOT NULL CHECK (curation_status IN ('pending','approved','quarantined','rejected'))` | Pipeline gate state; runtime game queries filter strictly on `curation_status = 'approved'`. |
| `example_sentences.source_id` | `TEXT NOT NULL REFERENCES data_sources_attribution(source_id)` | Attribution link (e.g., `tatoeba` under CC-BY or `jreibun`). |
| `sentence_grammar_map.sentence_id` | `INTEGER NOT NULL REFERENCES example_sentences(sentence_id)` | Composite primary key part 1 linking a curated sentence to its target grammar pattern. |
| `sentence_grammar_map.grammar_id` | `TEXT NOT NULL REFERENCES grammar_patterns(grammar_id)` | Composite primary key part 2 anchoring the sentence to an academic grammar ID. |
| `sentence_grammar_map.target_span_start` | `INTEGER NOT NULL` | Character offset marking the start of the target grammar slot (for cloze and star-slot composition). |
| `sentence_grammar_map.target_span_end` | `INTEGER NOT NULL` | Character offset marking the end of the target grammar slot. |
| `sentence_grammar_map.rule_validated` | `BOOLEAN NOT NULL DEFAULT FALSE` | Confirms the target span passed the morphological checks in `grammar_attachment_rules`. |
| `sentence_lexical_map.sentence_id` | `INTEGER NOT NULL REFERENCES example_sentences(sentence_id)` | Composite primary key part 1 linking a sentence to its constituent vocabulary items. |
| `sentence_lexical_map.lex_id` | `INTEGER NOT NULL REFERENCES lexical_items(lex_id)` | Composite primary key part 2 enabling `i+1` vocabulary gating and in-sentence pop-up glossing. |

### 2.4 Player SRS Mastery State and Mistake Logs

Empirical evidence from the two-group Anki study (Mominova, 2026) demonstrates that the SM-2 spaced repetition algorithm significantly outperforms traditional paper flashcards across visual recognition, phonetic retrieval, and contextual semantic application. To support the game's dual-track remediation—distinguishing whether a learner forgot a word's reading/meaning or violated a grammar attachment rule—the schema pairs an SM-2 scheduling table (`player_srs_state`) with an append-only diagnostic event log (`player_mistake_logs`).

| Table & Column | Data Type & Constraints | Source Mapping & Architectural Purpose |
| :--- | :--- | :--- |
| `player_srs_state.srs_id` | `INTEGER PRIMARY KEY` | Unique identifier for a player's scheduling record on a specific learning item. |
| `player_srs_state.player_id` | `TEXT NOT NULL` | Player account or local profile identifier. |
| `player_srs_state.item_type` | `TEXT NOT NULL CHECK (item_type IN ('lex','kanji','grammar'))` | Discriminator indicating whether the scheduled card tracks a word, kanji character, or grammar pattern. |
| `player_srs_state.item_ref_id` | `TEXT NOT NULL` | References `lex_id`, `kanji_literal`, or `grammar_id` (enforced with a composite unique index on `player_id, item_type, item_ref_id`). |
| `player_srs_state.skill_dimension` | `TEXT NOT NULL DEFAULT 'contextual_application'` | Tracks which competency is tested (`visual_recognition`, `phonetic_retrieval`, `contextual_application`). |
| `player_srs_state.ease_factor` | `REAL NOT NULL DEFAULT 2.5` | SM-2 ease multiplier adjusted after each review based on recall quality. |
| `player_srs_state.interval_days` | `INTEGER NOT NULL DEFAULT 0` | Current scheduled spacing interval in days. |
| `player_srs_state.repetitions` | `INTEGER NOT NULL DEFAULT 0` | Consecutive successful recalls without a lapse. |
| `player_srs_state.next_due_at` | `TIMESTAMP NOT NULL` | Timestamp when the item re-enters the active review queue. |
| `player_srs_state.prompt_tier` | `TEXT NOT NULL DEFAULT 'recognition'` | Adaptive difficulty escalation (`recognition` -> `cloze_recall` -> `sentence_assembly`) triggered by mistakes or mastery. |
| `player_mistake_logs.log_id` | `INTEGER PRIMARY KEY` | Immutable event ID for analytics and immediate diagnostic feedback. |
| `player_mistake_logs.player_id` | `TEXT NOT NULL` | Player identifier. |
| `player_mistake_logs.sentence_id` | `INTEGER REFERENCES example_sentences(sentence_id)` | Context sentence in which the mistake occurred. |
| `player_mistake_logs.item_type` | `TEXT NOT NULL CHECK (item_type IN ('lex','kanji','grammar'))` | Identifies whether the error was lexical, orthographic/kanji, or grammatical. |
| `player_mistake_logs.item_ref_id` | `TEXT NOT NULL` | Target word, kanji, or grammar ID missed. |
| `player_mistake_logs.error_category` | `TEXT NOT NULL` | Diagnostic classification (`wrong_reading`, `wrong_meaning`, `attachment_inflection`, `particle_polarity`, `word_order`, `register_mismatch`). |
| `player_mistake_logs.player_input` | `TEXT NOT NULL` | Exact incorrect selection or typed response submitted by the player. |
| `player_mistake_logs.expected_form` | `TEXT NOT NULL` | Correct target form shown during immediate non-punitive feedback. |
| `player_mistake_logs.occurred_at` | `TIMESTAMP NOT NULL` | Event timestamp for longitudinal tracking and SRS lapse correlation. |

For runtime query performance, the schema requires two composite indexes: one on `player_srs_state(player_id, next_due_at)` to pull due review queues in constant time, and one on `player_mistake_logs(player_id, item_type, item_ref_id)` to surface recurring error patterns during immediate diagnostic feedback.

---

## 3. Polite, Resilient Python Scraping and Caching Pipeline

To enrich the academic grammar backbone without overloading external servers or breaking gameplay when web layouts shift, the Python data pipeline separates **bulk open-source ingestion** (JMdict and KANJIDIC2 XML) from **polite, cached web scraping** (Jisho.org). Following AWS Prescriptive Guidance, DataCamp (2025), and Hassan (2023), the crawler operates strictly offline from the live game loop, running in small scheduled batches within an outbound-only compute environment.

### 3.1 Local Raw-Response Cache Table

Before parsing any HTML or JSON from Jisho.org, every HTTP response is persisted verbatim in a local cache table. Caching prevents redundant network requests during parser iteration, shields gameplay from upstream downtime, and allows re-parsing when CSS selectors are updated.

| Table & Column | Data Type & Constraints | Source Mapping & Architectural Purpose |
| :--- | :--- | :--- |
| `scrape_cache.url_hash` | `TEXT PRIMARY KEY` | Deterministic hash of the normalized target URL for fast cache lookup. |
| `scrape_cache.target_url` | `TEXT NOT NULL` | Exact Jisho.org search or entry URL requested. |
| `scrape_cache.http_status` | `INTEGER NOT NULL` | Recorded HTTP status code (`200`, `404`, `429`, `403`). |
| `scrape_cache.user_agent_used` | `TEXT NOT NULL` | Records whether the desktop or adaptive mobile `User-Agent` fetched the payload. |
| `scrape_cache.raw_payload` | `TEXT NOT NULL` | Unmodified HTML or JSON body stored locally prior to parsing. |
| `scrape_cache.fetched_at` | `TIMESTAMP NOT NULL` | Fetch timestamp used to enforce cache TTL and avoid re-crawling fresh entries. |
| `scrape_cache.parse_status` | `TEXT NOT NULL DEFAULT 'unparsed'` | Tracks downstream normalization (`unparsed`, `parsed_ok`, `selector_warning`, `parse_failed`). |

### 3.2 Five-Stage Python Pipeline Execution Flow

The Python pipeline—using `httpx` (or `jisho-api` where appropriate) for HTTP requests, `BeautifulSoup` for defensive HTML parsing, and standard Python XML parsing for EDRDG XML dumps—executes in five sequential stages:

1. **Compliance and Pre-Flight Verification**: At startup, the pipeline fetches and parses Jisho.org's `robots.txt` for both desktop and mobile user agents, checks site Terms of Service and HTML meta crawling directives, and configures a transparent `User-Agent` header containing the word `bot` and developer contact information. Where a sitemap is available, URL discovery prioritizes sitemap-indexed pages rather than blind crawling.
2. **Bulk XML Ingestion (Primary Lexical & Kanji Layer)**: Rather than scraping Jisho.org for data already available in open dumps, the pipeline first ingests `JMdict.gz` (or `JMdict_e.gz`) and `kanjidic2.xml.gz` directly into `lexical_items`, `lexical_senses`, `kanji_characters`, and `kanji_readings`. During KANJIDIC2 parsing, the loader retains only the **first** `<stroke_count>` value, captures `<variant>` JIS codes (`XJ0`–`XJ2`), tags `nanori` (`T1`) and `rad_name` (`T2`) separately, and stores `<jlpt>` in `pre2010_jlpt` without conflating it with modern N5–N1 tiers.
3. **Polite, Rate-Limited Batch Fetching (Jisho Enrichment)**: For supplementary JLPT tags, example sentences, and common-word indicators not present in raw XML, the fetcher processes small batches (e.g., 25–50 terms per job) against `scrape_cache` first. On cache misses, it enforces a strict polite delay (**1 request every 10–15 seconds** for standard crawling, never exceeding 1–2 requests/second even with explicit permission). If desktop requests encounter friction, an adaptive handler switches to a mobile user agent if permitted by `robots.txt`.
4. **Resilient Error Handling and Circuit Breakers**: The `httpx` client inspects every status code before writing to `scrape_cache`. On HTTP `429` ("Too many requests"), the crawler immediately pauses, logs the event, and applies **exponential backoff** with a circuit breaker that trips after repeated throttling. If the crawler receives repeated HTTP `403` ("Forbidden") responses, it halts the batch completely and alerts the maintainer rather than retrying aggressively.
5. **Defensive Parsing and Automated Linguistic Curation Gates**: A decoupled parser reads `raw_payload` from `scrape_cache` using `BeautifulSoup` with multi-selector fallbacks and null-safe defaults so minor Jisho.org HTML changes log a `selector_warning` instead of crashing. Candidate sentences then pass through four automated validation gates before `curation_status` is set to `approved`:
   - **Kanji and Reading Gate (`i+1` Enforcement)**: Verifies every kanji in N5/N4 sentences belongs to `grade` `1`–`6` (*kyōiku*) or official Japan Foundation N5 lists, excluding `G9`–`G10` (*jinmeiyō*) and `nanori` (`T1`) readings.
   - **Syntactic and Register Gate**: Enforces strict canonical **SOV** word order (`is_sov_canonical = TRUE`) for N5/N4, quarantining spoken post-predicate inversions, incomplete `-no wa` clefts, Osaka (`-ya`, `-hen`, `-haru`, `akan`) and Yamaguchi (`-choru`, `-yaro`) dialect variants, slang `-ru` verbs (*jikoru*, *saboru*), and archaic forms (`neba naranai`, `zaru o enai`).
   - **Pragmatic and Gloss Gate**: Flags bare third-person internal-state sentences (`-ta-gatte-iru`) lacking mitigating modals (*mitai*, *sō*, *rashii*), rejects counter-benefactive `o-V(stem)-suru` forms, and ensures `furigana_markup` aligns with JMdict readings without romaji.
   - **Academic Attachment Gate**: Evaluates target spans in `sentence_grammar_map` against `grammar_attachment_rules`—enforcing *masu*-stem vs. plain/`ta`/`nai` vs. *te*-form attachments, blocking `da` after *i*-adjectives, separating `na`-type from `no`-type adjectival nouns, enforcing negative polarity with `shika` and `interrogative + mo` (deleting `ga`/`o` before `mo`), requiring `koto` rather than `no` before `da`/`desu` in nominalized predicates, and validating compound *rendaku* readings strictly against stored lexical entries in accordance with Lyman's Law.

---

## 4. Operational Trade-Offs and Schema Governance

Building a production-grade Japanese learning backend around these datasets introduces three architectural trade-offs that require explicit governance rules in the codebase.

First, **JLPT tag provenance is fragmented across sources**. KANJIDIC2's `<jlpt>` field reflects the pre-2010 four-level test, whereas Jisho.org's N5–N1 tags derive from Jonathan Waller's unofficial lists and only N5 has an official Japan Foundation baseline. Separating `pre2010_jlpt` from `target_jlpt_tier` and linking every record to `data_sources_attribution` prevents silent misclassification across the N2/N3 split while allowing educators to override automated tier assignments without losing upstream metadata.

Second, **bulk XML ingestion conflicts with live web scraping in update cadence and stability**. JMdict updates almost daily, whereas Jisho.org HTML is susceptible to layout drift and rate limits. By treating `JMdict.gz` and `kanjidic2.xml.gz` as the authoritative primary source for headwords, readings, and kanji properties, and restricting Jisho.org scraping to supplemental JLPT tags and example discovery backed by `scrape_cache`, the system minimizes external request volume, respects Jisho's volunteer-maintained infrastructure, and remains resilient to frontend HTML changes.

Third, **SQLite simplicity trades off against PostgreSQL concurrency**. For a single-learner desktop or mobile prototype, SQLite provides zero-configuration local persistence for both `scrape_cache` and `player_srs_state`. However, if the game scales to concurrent multi-player sessions or shared editorial curation of `example_sentences`, migrating the exact SQLite- and PostgreSQL-compatible schema to PostgreSQL becomes necessary to avoid write-lock contention on `player_mistake_logs` and `scrape_cache`.
