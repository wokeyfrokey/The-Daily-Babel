# Synthesis Matrix & Technical Architecture: Interactive Japanese Language Learning Game (N5–N1)

## 1. Framing the Tri-Pillar Problem Space

Digital tools for learning Japanese consistently fracture along three fault lines: open lexical databases (such as JMdict and KANJIDIC2) provide rich machine-readable data without pedagogical sequencing; academic grammar syllabi define accurate JLPT N5–N1 connection rules without interactive gameplay; and commercial games or gamified apps prioritize engagement over syntactic precision. As documented in the project's Review of Related Literature (RRL), existing platforms rarely unify curated N5–N1 academic grammar rules, locally cached Jisho.org lexical and sentence data, and active sentence-form gameplay within a single system. Bridging this gap requires aligning **pedagogical structure**, **Japanese linguistic accuracy**, and **coding/technical architecture** so that every game mechanic is simultaneously grounded in memory science, constrained by linguistic ground truth, and backed by exact dictionary data structures.

To establish the architectural baseline, the table below contrasts established single-focus tool paradigms against the integrated tri-pillar model synthesized from the notebook's 26 sources.

| Dimension | Isolated Flashcards & SRS Apps | Vernacular & Classroom RPGs | Integrated Tri-Pillar Game Model |
| :--- | :--- | :--- | :--- |
| **Curriculum Backbone** | Frequency lists or uncurated user decks | Scripted story dialogue or fixed textbook chapters | Academic N5–N1 grammar syllabus with explicit attachment rules |
| **Lexical & Sentence Data** | Static exports or unvetted Tatoeba sentences | Hardcoded word lists; native-level vernacular text | Cached Jisho/JMdict/KANJIDIC2 entries filtered for JLPT readability |
| **Core Interaction** | Passive recognition and self-graded recall | Turn-based combat or narrative exploration | Active clause assembly, nuance duels, and error-driven SM-2 queues |
| **Linguistic Guardrails** | Minimal; learners encounter archaic or unnatural forms | Often interrupts gameplay with lecture-style mentors | Automated POS, register, and JLPT-tier validation prior to gameplay |

Understanding how to engineer this integrated model requires examining the empirical evidence across each of the three pillars before mapping them into a unified synthesis matrix.

---

## 2. Pedagogical Structure: Empirical Foundations from CALL, MALL, and DGBLL

Empirical research across Mobile-Assisted Language Learning (MALL), Computer-Assisted Language Learning (CALL), and Digital Game-Based Language Learning (DGBLL) demonstrates that technology-enhanced instruction outperforms traditional pen-and-paper methods when grounded in cognitive memory principles. A PRISMA meta-analysis of 23 MALL-application studies by Mihaylova, Gorin, Reber, and Rothen (2022) found a large overall effect size ($g = 1.08$; $g = 0.88$ with outliers removed) and highlighted four foundational memory principles: retrieval practice ($g = 0.95$), corrective feedback ($g = 0.89$), distributed learning, and multisensory encoding ($g = 0.87$). Similarly, Esteban's (2024) systematic review of 18 DGBLL studies (2014–2023) confirms that serious games—representing 83% of reviewed interventions—improve contextualized vocabulary acquisition, oral communication, and grammar learning through narrative, clear goals, rewards, and immediate feedback.

### 2.1 Cognitive Load Theory and $i+1$ Scaffolding

Japanese poses an unusually high intrinsic cognitive load because learners must simultaneously process three scripts and master 2,136 *jōyō* kanji for functional literacy, a burden Heath Rose (2019) links directly to learner fatigue and high attrition. Grounded in Sweller's (1988) Cognitive Load Theory, Rasiban et al. (2025) demonstrated in their quasi-experimental study of the JLPT N5 RPG *Kanji Journey* ($n = 60$, four-week trial) that structuring kanji shapes, meanings, and readings inside a progressive narrative reduces extraneous cognitive load while channeling mental effort into germane load. Post-test scores on the Wilcoxon Signed-Rank Test improved significantly ($p = 0.000 < 0.05$, with 22 of 30 experimental learners showing positive gains), and 87.5% of participants agreed the game helped them remember kanji.

Conversely, Zimmerman and McMeekin's (2020) two-decade review of Japanese CALL warns that poorly paced games create cognitive overload. Both Brett (2001) and deHaan (2005) observed a persistent tension between playing a game successfully and attending to language learning when audio, video, text, and time pressure compete for working memory. In Shintaku's (2019) study of beginner learners ($n = 47$), fast-flashing hiragana words and hard-to-read in-game fonts caused frustration, whereas McMeekin (2019) found that learners reading authentic web texts with a pop-up dictionary (*Rikai*) and task sheets primarily recalled kanji at Krashen's $i+1$ threshold. Effective game design therefore requires level-gated content, readable typography, and "wraparound activities" (Sykes & Reinhardt, 2012; Shintaku, 2016) that scaffold gameplay before, during, and after each round.

### 2.2 Dual Coding, Multimedia Glosses, and Multisensory Encoding

Dual Coding Theory posits that combining verbal representations (spoken readings, definitions) with non-verbal representations (animations, stroke diagrams, spatial context) creates reinforcing memory pathways. In *Kanji Journey*, Rasiban et al. (2025) paired a personalized *Kanji-dex* encyclopedia, GIF stroke-order animations, and voice-over audio with interactive puzzles, achieving 100% agreement on visual clarity and 87.5% on usability. Anistratenko (2025) similarly reports that regular use of integrated multimedia platforms combining text, audio, video, and digital flashcards improves Japanese learning outcomes by 15–20%, with 20% gains in spontaneous speaking and 15% in writing when used at least three times weekly.

However, Japanese CALL research reveals that not all multimedia pairings work equally well for kanji versus kana. The table below summarizes empirical gloss findings from Zimmerman and McMeekin's (2020) review that directly constrain how a game should render hints and reveals.

| Gloss or Modality Condition | Empirical Study | Measured Learning Outcome | Design Implication for Japanese Games |
| :--- | :--- | :--- | :--- |
| **Multiple-choice L1 gloss + feedback** | Nagata (1999), $n = 26$ | Outperformed single L1 gloss ($p = 0.01$); delayed scores dropped without follow-up | Require active selection with immediate feedback, followed by SRS review |
| **Audio + hiragana + illustration vs. + romaji** | Okuyama (2007), $n = 61$ | Audio access drove retention (~50%); adding romaji yielded no benefit | Prioritize native audio playback; omit romaji glosses after kana mastery |
| **L1 definition + video vs. + illustration** | James (2009), $n = 35$ | Video yielded highest kanji/hiragana gains; illustrations hurt kanji scores vs. text-only | Use stroke/contextual video over static pictures for kanji entries |
| **L2 (Japanese) vs. L1 (English) glosses** | Nielson (2016), $n = 23$ | L2 Japanese definitions outperformed L1 English definitions for both kana and kanji | Introduce simple L2 Japanese glosses at intermediate tiers (N3–N1) |

### 2.3 Focus-on-Form (FonF), Focus-on-Forms (FonFs), and Active Production

A critical distinction in grammar pedagogy separates explicit rule study (Focus-on-Forms) from noticing and applying grammar inside meaningful communication (Focus-on-Form). Medina and Marasigan (2023) operationalized both philosophies in *Bunshiki*, an RPG with shoot-'em-up mechanics targeting JLPT N5 and N4 grammar, reporting measurable pretest-to-posttest grammar gains alongside above-average usability scores on the Game User Experience Satisfaction Scale (GUESS-18). Supporting this, Loewen, Isbell, and Sporn (2020) found in a 12-week study ($n = 54$) that app-based explicit grammar and vocabulary study—measured via error-identification and error-correction tests alongside the ACTFL OPIc—produced gains in both receptive knowledge and oral proficiency (48% gained one ACTFL sublevel), with study time strongly predicting grammar ($\beta = 0.32$, $p < 0.001$) and vocabulary ($\beta = 0.33$, $p < 0.001$) growth. Similarly, a three-month study of Duolingo ($n = 48$) confirmed that total sessions completed predicted vocabulary ($R^2 = 0.298$) and overall grammar ($R^2 = 0.458$) gains, while session accuracy predicted reading ($R^2 = 0.397$), speaking ($R^2 = 0.419$), and grammar error identification ($R^2 = 0.403$), with Positive User Experience significantly predicting elicited imitation speaking performance ($p = 0.001$).

Qualitative evidence from *Gamification of Language Learning* (comparing *Learn Japanese to Survive!* and Duolingo) underscores that active mechanics must feel integral to play rather than bolted on. While *Learn Japanese to Survive!* succeeded in creating "permission to fail" and an immersive artificial conflict, learners criticized mentor characters for interrupting gameplay with lecture-like explanations and noted that boss fights tested only one type of translation. By contrast, Hitosugi, Schmidt, and Hayashi (2014) showed that overt targeting of vocabulary paired with low-stakes quizzes improved delayed retention five weeks later compared to incidental exposure alone.

### 2.4 Adaptive Retrieval and SM-2 Spaced Repetition

Passive review fails to sustain long-term character and lexical retention. In an eight-week quasi-experimental study of 84 university Japanese learners at B1–B2 levels, Mominova (2026) compared Anki running the SM-2 spaced repetition algorithm ($n = 42$) against traditional paper flashcards ($n = 42$) across visual recognition, phonetic retrieval, and contextual semantic application. ANCOVA results demonstrated a dramatic advantage for SM-2 ($M_{\text{increase}} = +6.73$ vs. $+3.12$, $p < 0.001$, Cohen's $d = 2.04$). Pairing SM-2 scheduling with mistake-driven escalation—where missed items re-enter the queue as harder production tasks such as sentence assembly rather than simple multiple choice—directly operationalizes Mihaylova et al.'s (2022) finding on retrieval practice and corrective feedback.

---

## 3. Japanese Linguistic Accuracy: Protecting the Source of Truth

Pedagogical engagement collapses if the underlying Japanese data misleads learners. Rose (2019) characterizes Japanese as an exception in world writing systems research because it deploys three scripts simultaneously across distinct linguistic levels: *kanji* for content morphemes (nouns, verb/adjective stems), *hiragana* for grammatical particles and inflectional morphology (*okurigana*), and *katakana* for modern foreign loanwords (*gairaigo*, ~9% of lexicon alongside ~50% Sino-Japanese *kango*).

### 3.1 Kanji Typology, Polyphony, and Orthographic Traps

A preliminary study by Rasiban et al. (2025) revealed that beginner learners struggle most with remembering visual kanji forms (83.3%), distinguishing *onyomi* and *kunyomi* readings (76.7%), and understanding contextual meanings (70.0%). Rose (2019) explains why naive mnemonic approaches fail as proficiency rises:
* **Six-type kanji typology**: While beginners often treat all kanji as pictographs (*shokeimoji*, e.g., 山) or simple logograms (*shijimoji*, e.g., 千), most characters are ideographic combinations (*kaiimoji*, e.g., 明 or 鍵) or semasio-phonetic compounds (*keiseimoji*, e.g., 時, where left 日 signals meaning "sun/day" and right 寺 signals the *ji* pronunciation). Treating *keiseimoji* purely pictographically obscures their phonological cues.
* **Reading polyphony**: Unlike Chinese, where one character approximates one syllable and reading, a single Japanese kanji carries multiple *kunyomi* and *onyomi* readings tied to specific words and *okurigana* (e.g., 下 is read *shita*, *kuda*, *sa*, *ge*, or *ka* depending on lexical context).
* **Visually confusable radicals and homophones**: Gayevska and Soroko (2022) highlight how learners confuse characters sharing strokes or radicals (such as 兎 "hare" vs. 蛇 "snake") and struggle to map compounds to exact hiragana readings (e.g., 国民 as こくみん rather than こくしん).
* **The "tip-of-the-pen" production gap**: Rose (2019), citing Chikamatsu (2005), warns that typing in *romaji* and selecting kanji from an IME list strengthens receptive recognition while eroding active kanji production.

### 3.2 Grammar Attachment Rules, Register (*Keigo*), and Discourse Anaphora

Linguistic accuracy extends beyond individual words to syntax, pragmatics, and discourse. As outlined in the project's RRL and design strategy, an academic grammar bank must enforce exact **attachment/connection rules** (such as Verb plain form or *Na*-adjective + な) and **nuance distinctions** (such as ために vs. ように, or はずだ vs. にちがいない) rather than relying on unannotated dictionary translations. Furthermore, Gayevska and Soroko (2022) emphasize Japanese speech-level pragmatics—requiring learners to distinguish honorific (*sonkeigo*), humble (*kenjougo*), and standard polite (*teineigo*) forms by social interlocutor—while Kitajima (2002) notes that Japanese texts exhibit frequent referent omission, requiring explicit training in anaphora resolution and backward inferencing.

### 3.3 JLPT N5–N1 Progression and Metadata Caveats

The Japan Foundation's Japanese-Language Proficiency Test (JLPT) structures progression across five tiers (N5 beginner to N1 advanced) assessing Language Knowledge, Reading, and Listening, complemented by the CEFR-aligned JFT-Basic for everyday A1–A2 communication. Anistratenko (2025) maps CEFR tiers to kanji volume—scaling from ~150 kanji at A1 and 300–400 at A2 up to 1,200–1,500 at B2 and 2,000–2,500 at C1—noting that only ~5% of learners worldwide reach C1–C2. Crucially, the KANJIDIC Project documentation warns of a critical **metadata discrepancy**: KANJIDIC2's `<jlpt>` field records the **pre-2010 four-level JLPT** (1–4), because the Japan Foundation publishes no official kanji lists for the post-2010 five-level N5–N1 system. In practice, Jisho.org sources its N5–N1 JLPT tags from Jonathan Waller's JLPT Resources, while KANJIDIC2's old level 2 splits across N2 and N3 and old levels 3–4 map roughly to N4 and N5. Any technical pipeline must treat KANJIDIC2 `<jlpt>` values as approximate legacy tiers unless cross-validated against N5–N1 syllabi.

---

## 4. Coding & Technical Architecture: Open Lexical Data, Scraping, and Storage

To support pedagogical mechanics without violating linguistic accuracy or site ethics, the technical architecture separates **authoritative open dictionary datasets**, **polite/resilient web scraping**, and **local relational caching**.

### 4.1 Open Lexical and Kanji Data Structures (JMdict, KANJIDIC2, and Jisho)

Jim Breen's (2004) COLING paper and the Electronic Dictionary Research and Development Group (EDRDG) documentation establish **JMdict** (succeeding EDICT) as a daily-updated XML lexical database (generated daily since mid-2006 under `jmdict_dtd_v107`, distributed as `JMdict.gz` multilingual or `JMdict_e.gz` English-only) with Japanese as the pivot language, encoding headwords, readings, parts of speech, and multilingual glosses. **KANJIDIC2** (XML/UTF-8, `kanjidic2.xml.gz`, CC BY-SA 4.0) covers all 13,108 kanji across JIS X 0208 (6,355), JIS X 0212 (5,801), and JIS X 0213 (+952). According to the KANJIDIC Project specification, each kanji entry exposes exact XML group entities and attributes:

* **Identifiers & Codepoints**: `<literal>` (the kanji character) and `<codepoint>` containing `<cp_value cp_type="jis208|jis212|jis213|ucs">` for JIS *ku-ten* and Unicode mappings.
* **Radicals & Stroke Geometry**: `<radical>` with `<rad_value rad_type="classical|nelson_c">`; `<misc>` containing `<stroke_count>` (first value is accepted count, subsequent values are common miscounts), `<rad_name>` (hiragana radical name), and `<variant var_type="jis208|jis212|jis213|deroo|halpern_njecd|s_h|nelson_c|oneill">` for *itaiji* glyph variants.
* **Proficiency, Grade, & Frequency**: `<misc>` containing `<grade>` (G1–G6 for 1,026 *kyōiku* kanji, G8 for 1,110 secondary *jōyō* kanji, G9–G10 for *jinmeiyō* name kanji), `<freq>` (Mainichi Shimbun newspaper frequency ranking across 2,501 characters), and `<jlpt>` (legacy pre-2010 levels 1–4).
* **Dictionary & Visual Search Codes**: `<dic_number>` with `<dic_ref dr_type="...">` (linking Nelson, Halpern NJECD/KKD/KKLD, Heisig *Remembering the Kanji*, Henshall, Spahn & Hadamitzky, *Kanji in Context*, etc.) and `<query_code>` with `<q_code qc_type="skip|sh_desc|four_corner|deroo">` plus `skip_misclass` attributes (`posn`, `stroke_count`, `stroke_and_posn`, `stroke_diff`).
* **Readings & Meanings**: `<rmgroup>` containing `<reading r_type="ja_on|ja_kun|pinyin|korean_r|korean_h|vietnam">` (where `ja_on` is katakana, `ja_kun` is hiragana with `-` for prefix/suffix and `.` marking *okurigana* boundaries) and `<meaning m_lang="xx">` (ISO 639-1), alongside `<nanori>` for name readings.

As documented in Jisho.org's FAQ, Jisho aggregates **JMdict** (words), **KANJIDIC2** (kanji), **JMnedict** (names), **Radkfile** (radical decomposition), **Tatoeba** (CC-BY) and **Jreibun** (example sentences), **WaniKani/Tofugu** (audio), **KanjiVG** (CC BY-SA 3.0 stroke-order diagrams), **SKIP** codes (Jack Halpern, CC BY-SA 4.0 / BY-NC-SA 4.0), **DBpedia** (Wikipedia data), and **Jonathan Waller's JLPT Resources** (N5–N1 tags).

### 4.2 Polite, Resilient Scraping and Caching Pipeline

When supplementing local JMdict/KANJIDIC2 dumps with live Jisho.org lookups (such as JLPT tags, furigana-annotated sentences, and audio links), the pipeline must follow AWS Prescriptive Guidance for ethical web crawlers and the RRL's engineering practices:
* **Compliance & Transparency**: Parse and obey `robots.txt` for both desktop and mobile user agents, use sitemaps to target relevant pages, review Terms of Service, and declare a transparent `User-Agent` header identifying the bot and contact information.
* **Rate Limiting, Batching, & Security**: Enforce strict crawl-rate delays—1 request every 10–15 seconds for small/medium sites (or 1–2 requests/second only where explicitly permitted)—process lookups in small batches rather than unbounded concurrent bursts, and configure crawler compute environments for outbound-only traffic.
* **Error Handling & Resilience**: Pause on HTTP `429` ("Too many requests"), halt on repeated `403` ("Forbidden") responses, implement exponential backoff and circuit breakers, and write defensive HTML/selector parsers (e.g., via Python `httpx`, `BeautifulSoup`, or `jisho-api`) so minor DOM changes do not crash the game.
* **Local Caching & Licensing**: Persist all fetched lexical entries, sentences, and audio references in a local SQLite or PostgreSQL database to eliminate redundant network calls, and display required attribution for EDRDG (JMdict/KANJIDIC2), Tatoeba, KanjiVG, SKIP, and WaniKani.

### 4.3 Application Stack, Mobile Readiness, and Adaptive Feedback

The notebook's design notes pair a Python backend pipeline with a relational store (SQLite for single-user/prototype or PostgreSQL for multi-user) and a responsive web UI (React, Vue, or lightweight HTML/JS). Building clickable clause/particle tiles, toggleable furigana overlays, audio pronunciation playback, and JLPT N5–N1 level filters in a responsive web interface directly addresses the mobile compatibility and customizable difficulty requests reported by *Kanji Journey* learners (Rasiban et al., 2025). Where optional AI-assisted hints or conversational practice are integrated, findings from Qiao and Zhao (2023) and Yuen and Schlote (2024) emphasize real-time corrective feedback to support self-regulated learning, while research on AI-driven language tools warns that generated outputs must be monitored to prevent cultural stereotypes and bias.

---

## 5. Master Synthesis Matrix: Pedagogy to Mechanics to Technical Data Structures

The synthesis matrix below maps the core pedagogical principles identified across the literature to concrete game mechanics, the exact JMdict, KANJIDIC2, and Jisho data structures required to power them, and the linguistic guardrails needed to preserve accuracy.

| Pedagogical Principle | Empirical Basis in Sources | Concrete Game Mechanic | Exact JMdict / KANJIDIC2 / Jisho Data Structures | Linguistic Accuracy Guardrail |
| :--- | :--- | :--- | :--- | :--- |
| **Cognitive Load Theory (CLT)** | Sweller (1988); *Kanji Journey* (Rasiban et al., 2025); Zimmerman & McMeekin (2020) | **Level-Gated Progression & Clean HUD**: Unlock N5–N1 tiers sequentially; hide irrelevant UI clutter and disable harsh timers during initial learning | **Jisho**: JLPT tags (`#jlpt-n5` to `#jlpt-n1` via Waller); **KANJIDIC2**: `<grade>` (G1–G6, G8), `<freq>`, `<jlpt>` (legacy 1–4), `<stroke_count>` | Cap sentence length and kanji density per tier; verify KANJIDIC2 legacy `<jlpt>` (1–4) against N5–N1 syllabus |
| **Comprehensible Input ($i+1$) & Scaffolding** | Krashen (1985); McMeekin (2019); Shintaku (2016, 2019) | **Wraparound Glossing & Furigana Toggle**: Interactive pop-up word/kanji cards and toggleable furigana during sentence challenges | **JMdict / Jisho**: Headwords, readings, POS tags, multilingual glosses; **Tatoeba / Jisho**: Furigana-annotated example sentences | Filter out archaic, slang, or overly literary Tatoeba sentences; reveal furigana on demand rather than romaji |
| **Dual Coding & Multisensory Encoding** | Dual Coding Theory; *Kanji Journey*; Okuyama (2007); James (2009); Mihaylova et al. (2022) | **Kanji-Dex + Stroke-Order & Audio Reveal**: Unlockable encyclopedia displaying animated strokes, native audio, and radical decomposition | **Jisho**: WaniKani audio files, KanjiVG stroke diagrams, Radkfile radicals; **KANJIDIC2**: `<rad_value>`, `<rad_name>`, `<q_code qc_type="skip">` | Prefer stroke-order animations and audio over static illustrations for kanji (James, 2009); separate `ja_on` vs. `ja_kun` |
| **Focus-on-Form (FonF) & Focus-on-Forms (FonFs)** | *Bunshiki* (Medina & Marasigan, 2023); Loewen et al. (2020) | **Star-Slot (★) Sentence Builder & Nuance Duel**: Assemble scrambled clause/particle chunks; contrast near-synonym grammar forms in context | **Academic Grammar Bank** (ID, JLPT level, attachment rule, nuance) + **JMdict/Jisho** POS tags and curated **Tatoeba** sentences | Enforce strict attachment rules (e.g., Verb plain form, *Na*-adj + な) and validate that distractor forms are genuinely ungrammatical |
| **Pragmatic & Discourse Competence** | Gayevska & Soroko (2022); Kitajima (2002) | **Register & Anaphora Boss Battles**: Select *sonkeigo*, *kenjougo*, or *teineigo* by interlocutor; resolve omitted subjects in multi-sentence prompts | **Academic Grammar/Pragmatics Bank** + **JMdict/Jisho** honorific/register tags and multi-clause **Tatoeba** dialogues | Flag social register explicitly; never mix casual dictionary plain forms into polite-register scenarios without marking |
| **Graphemic & Phonological Awareness** | Rose (2019); Gayevska & Soroko (2022) | **Radical-Phonetic Discrimination & Kana-Match**: Distinguish confusable kanji (兎 vs. 蛇) and select exact *okurigana*/readings (国民) | **KANJIDIC2**: `<variant>`, `<radical>`, `<reading r_type="ja_on|ja_kun">` (with `.` *okurigana* and `-` affix markers) | Group *keiseimoji* distractors by shared phonetic/radical components; respect `.` *okurigana* split points |
| **SM-2 Spaced Repetition & Active Recall** | Mominova (2026, $d = 2.04$); Mihaylova et al. (2022, $g = 0.95$) | **Mistake-Driven Escalating SRS Queue**: Failed items re-enter SM-2 queue and escalate from recognition to cloze or sentence assembly | **Local SQLite/PostgreSQL**: `srs_state` (easiness factor, interval, repetitions, due date) linked to grammar IDs and JMdict entry IDs | Track lexical misses separately from grammar-attachment misses so remediation targets the exact failure mode |
| **Permission to Fail & Intrinsic Motivation** | *Gamification of Language Learning*; *Kanji Journey* | **Zero-Penalty Retry & Immediate Corrective Feedback**: Explain *why* a choice failed using attachment/nuance notes without punishing points | **Academic Grammar Bank** (nuance/error notes) + **Jisho/JMdict** glosses + **Player Mistake Log** | Prevent lecture-style interruptions; keep corrective feedback concise (1–2 lines) inside the active game loop |

### 5.1 Operationalizing Mechanics Without Sacrificing Accuracy

Each row in the matrix requires tight coupling between the pedagogical trigger and the underlying data fields:
* **Why `.` and `-` markers in KANJIDIC2 matter for cloze drills**: When generating *okurigana* or verb-inflection cloze items, splitting a `ja_kun` reading at the `.` boundary (e.g., separating the kanji stem from its inflected hiragana tail) prevents the game from accidentally hiding or mis-highlighting inflectional endings.
* **Why separate lexical vs. grammar SRS tracking matters**: As Loewen et al. (2020) and Mominova (2026) show, vocabulary size and grammatical error correction are distinct constructs. Logging whether a player missed a word's reading/meaning or a connection rule allows the SM-2 scheduler to serve a kanji/audio review for the former and a Star-Slot sentence assembly prompt for the latter.
* **Why L2 glosses scale with JLPT tier**: Following Nielson (2016), once learners reach N3–N1, the UI can progressively swap L1 English glosses for simple L2 Japanese definitions or contextual synonyms, reducing translation dependence.

---

## 6. Linguistic Curation Rules and Relational Schema Implications

Feeding raw scraped Jisho.org or Tatoeba data directly to learners introduces three severe risks: ungraded vocabulary/kanji (violating $i+1$), ambiguous or unnatural example sentences, and mismatched grammatical register. To protect the linguistic source of truth, the data ingestion pipeline must enforce automated curation gates before any item enters active gameplay:

1. **Tier-Aligned Kanji & Length Gate**: Reject candidate Tatoeba sentences for N5/N4 if they contain kanji whose KANJIDIC2 `<grade>` exceeds elementary levels (G1–G6) or whose Jisho JLPT tag exceeds the target tier, and cap sentence token length to prevent working-memory overload.
2. **Grammar-Attachment Verification**: Map every curated sentence explicitly to a grammar ID in the academic grammar bank and verify that the target inflection matches the pattern's connection rule (e.g., plain form vs. *masu*-stem) rather than relying on substring matching.
3. **Register, Bias, & Polysemy Tagging**: Exclude sentences with archaic, dialectal, or vulgar senses for general N5–N3 progression, screen culturally sensitive or biased content, and disambiguate polysemous JMdict entries by linking each game card to a specific sense rather than dumping all dictionary glosses.
4. **Source Provenance & Attribution**: Store source origin (`JMdict`, `KANJIDIC2`, `Tatoeba`, `WaniKani`, `KanjiVG`) and license metadata in the database so the UI surfaces accurate credits and supports error reporting upstream.

These curation rules translate directly into four proposed relational tables in SQLite or PostgreSQL:
* **Academic Grammar Patterns**: stores the grammar ID (primary key), JLPT level (N5–N1), pattern string, attachment rule, register tag, nuance notes, and a contrast-pattern foreign key for Nuance Duels.
* **Lexical Items & Kanji Metadata**: stores the JMdict entry identifier, headword, kana reading, POS tags, JLPT tag, L1/L2 glosses, audio URL, and cache timestamp; linked to kanji character records storing `<stroke_count>`, `<grade>`, `<freq>`, legacy `<jlpt>`, SKIP code, `ja_on`, `ja_kun`, radicals, and KanjiVG stroke diagram references.
* **Curated Example Sentences**: stores the sentence ID, Tatoeba reference, Japanese text, furigana markup, English translation, JLPT level, target grammar ID (foreign key), and a verification flag.
* **Player SRS Mastery & Mistake Logs**: stores user ID, item type (`vocab`, `kanji`, or `grammar`), item ID, SM-2 easiness factor, interval days, repetition count, and next review timestamp, alongside mistake logs recording error category (`reading`, `meaning`, `attachment`, or `register`) to drive adaptive prompt escalation.

---

## 7. Contradictions, Trade-Offs, and Design Compromises

Synthesizing the 26 sources reveals four structural tensions between engaging game design and rigorous Japanese instruction, each requiring an explicit engineering compromise:

* **Timers and Extrinsic Rewards vs. Extraneous Cognitive Load**: *Gamification of Language Learning* classifies badges, points, and rewards as largely irrelevant to acquisition and identifies harsh penalties as actively undermining, while deHaan (2005) and Shintaku (2019) show that fast timers cause cognitive overload. **Compromise**: Replace punitive countdowns with untimed default modes for new grammar/kanji acquisition (preserving "permission to fail"), and reserve gentle, optional speed sprints strictly for already-mastered SM-2 items to train automaticity.
* **Narrative Immersion vs. Explicit Instruction**: In *Learn Japanese to Survive!*, mentor characters delivering grammar rules mid-quest felt like jarring "lecture interruptions." Conversely, Nesbitt and Muller (2016) found some students abandoned overcomplicated games in favor of straightforward flashcards. **Compromise**: Keep the main loop fast and uncluttered, surfacing concise 1–2 line corrective feedback on mistakes while relegating deep grammatical explanations and the *Kanji-dex* to an optional, user-triggered drawer.
* **IME/Romaji Convenience vs. Production Competence**: Typing in *romaji* lowers input friction, yet Okuyama (2007) found romaji glosses add zero learning value and Chikamatsu (2005, in Rose, 2019) linked computer *romaji* selection to "tip-of-the-pen" production failure. **Compromise**: Disable *romaji* glosses once kana is mastered, and use clickable kana/clause tiles for sentence assembly paired with stroke-order animations or radical-selection tasks for kanji production.
* **Live Scraping Freshness vs. Reliability and Ethics**: Querying Jisho.org live during gameplay risks HTTP `429`/`403` blocks, latency spikes, and HTML selector breakage. **Compromise**: Run the polite Python scraper (`robots.txt`-compliant, rate-limited at 1 req/10–15s) strictly as an offline/background curation job that populates the local SQLite/PostgreSQL cache, serving 100% of active gameplay from verified local records.
