# Strict MVP Feature Prioritization for a Solo/Small-Team Japanese Language Learning Game

Building an interactive Japanese language learning game that pairs open lexical data from Jisho.org, JMdict, and KANJIDIC2 with academic grammar instruction across JLPT N5 through N1 presents an immediate engineering trap for a solo developer or small team. Mobile-assisted language learning (MALL) and digital game-based language learning (DGBLL) studies show moderate-to-strong learning gains over traditional methods—such as Mihaylova and colleagues' meta-analysis reporting a Hedges' $g = 0.88$ across 19 non-outlier studies—yet they also reveal high learner attrition and mixed outcomes when games overcomplicate the interface or prioritize superficial rewards over cognitive alignment. Shipping a full N5-to-N1 curriculum with live web scraping, complex RPG worlds, and competitive social systems in an initial release risks exhausting developer bandwidth while introducing extraneous cognitive load and linguistic errors.

To maximize long-term retention and academic accuracy within lean engineering constraints, the initial Minimum Viable Product (MVP) must be scoped as a **JLPT N5/N4 vertical slice**—starting with 20–30 curated words and 5–10 core academic grammar patterns—built on a local-first SQLite cache and strictly separated by empirical value. The table below summarizes the three prioritization tiers that govern the MVP boundary.

| Priority Tier | Scoping Criterion | Representative Features |
| :--- | :--- | :--- |
| **Must-Have Core Mechanics** | Empirically proven to drive retention, active recall, and academic linguistic accuracy | Sentence-star-slot & cloze construction; SM-2 spaced repetition; non-punitive diagnostic feedback; audio + hiragana + Kanji-Dex scaffolding; curated N5/N4 local cache; session accuracy telemetry |
| **Nice-to-Have Gamification** | Proven to sustain engagement and time-on-task without increasing extraneous cognitive load | Lightweight quest/contextual framing; opt-in mastery progress bars & badges; personal non-punitive daily goals; optional self-generated mnemonic notes |
| **Anti-Features to Avoid** | Empirically ineffective, harmful to retention, anxiety-inducing, or prohibitive for a solo build | Romaji glosses; punitive point/heart deductions; XP-grindable leaderboards & nagging notifications; mentor NPC lecture walls; real-time countdown timers; heavy 2D RPG combat; uncurated live scraping; full N5–N1 launch; AI chatbots |

---

## 1. Must-Have Core Mechanics (Retention & Linguistic Accuracy)

Every feature in the Must-Have tier directly operationalizes the cognitive and linguistic mechanisms that produced statistically significant gains in the source literature: retrieval practice ($g = 0.95$ in Mihaylova et al.), Focus-on-Form and Focus-on-Forms integration (*Bunshiki*), Dual Coding and Cognitive Load management (*Kanji Journey*), and adaptive spaced repetition (Anki SM-2).

### 1.1 Contextualized Sentence-Form Construction (Star-Slot & Cloze)

Passive recognition alone fails to build grammatical competence. Following the Focus-on-Form (FonF) and Focus-on-Forms (FonFs) pedagogy validated in Medina and Marasigan's *Bunshiki* study—which produced measurable pretest-to-posttest gains on JLPT N5 and N4 grammar—the MVP must center on **active sentence production and contrast** rather than isolated word translation.

* **Scrambled Clause & Star-Slot Builder:** Present players with scrambled clause, noun, and particle chunks (such as `wa`, `ga`, `o`, `ni`, `e`) and require them to assemble a valid Japanese sentence and identify the element belonging in the target slot. This mechanic forces learners to process canonical **SOV** word order and verb-final morphology rather than relying on English word-order heuristics.
* **Morphological Attachment & Nuance Cloze:** Require players to select or inflect the exact form dictated by academic attachment rules—for example, enforcing the combining form (*masu*-stem) before `tai` or `sugiru`, the `ku`-form before `nai` in *i*-adjectives while blocking ungrammatical `*takai da`, and distinguishing `na`-type (`kirei na`) from `no`-type (`hontō no`) adjectival nouns.
* **Integrated Vocabulary & Kanji Exposure:** Embed target vocabulary and kanji directly inside these sentence puzzles instead of isolating them in separate minigames, ensuring learners encounter readings and meanings in grammatical context.

### 1.2 Dual-Track SM-2 Spaced Repetition Queue

Rote repetition causes learner fatigue, whereas adaptive spaced repetition drives substantial long-term gains. In Mominova's eight-week quasi-experimental study of 84 university Japanese learners, the group using Anki's **SM-2 algorithm** achieved more than double the post-test improvement of the paper-flashcard control group ($M_{\text{increase}} = +6.73$ versus $+3.12$, $p < 0.001$, $d = 2.04$) across visual recognition, phonetic retrieval, and contextual semantic application.

* **Mistake-Driven Re-Queuing:** Any lexical item, kanji reading, or grammar pattern missed during an encounter must automatically enter a due queue governed by SM-2 ease factors and intervals.
* **Separate Lexical vs. Grammar Failure Tracking:** When a player misses a word meaning or kanji reading, the queue schedules a recognition-to-recall prompt for that lexical ID; when a player violates an attachment rule (such as attaching `da` to an *i*-adjective or misusing `shika` without a negative predicate), the queue schedules a targeted morphological contrast prompt tied to that Academic Grammar Pattern ID.

### 1.3 Non-Punitive, Immediate Diagnostic Feedback

Instant feedback is the single game-design element Juntunen identifies as directly tied to educational psychology, and Mihaylova and colleagues report a strong effect size ($g = 0.89$) for feedback-enabled MALL interventions. Equally critical is **permission to fail**: in the TEDx maze experiment cited by Juntunen, 68% of non-penalized players succeeded compared to only 57% of players who lost 5 points per mistake, with penalized players forfeiting earlier.

* **Zero-Penalty Retry Loop:** Never subtract points, "hearts," or progress streaks when a player makes a linguistic mistake. Allow immediate retry after diagnosing the error.
* **Targeted Micro-Corrections:** Instead of a generic "Incorrect" buzzer, surface a concise one-line diagnostic explaining *why* the attachment failed (e.g., *"I-adjectives cannot take `da`—use `takai desu` or `takaku nai`"*), keeping extraneous reading load minimal while supporting accuracy.

### 1.4 Audio-First, Hiragana-Scaffolded Glossing & Kanji-Dex

Zimmerman and McMeekin's review of two decades of Japanese CALL research demonstrates that gloss modality affects kanji and kana retention differently. In Okuyama's study of 61 beginners, **audio glosses** were accessed most frequently and correlated with the highest vocabulary gains. Meanwhile, Rasiban and colleagues' *Kanji Journey* case study ($n = 30$, Wilcoxon $p = 0.000$) found that combining visual stroke-order GIFs, a discoverable **Kanji-Dex**, and audio/verbal cues significantly improved JLPT N5 kanji retention under Dual Coding Theory.

* **On-Demand Audio & Hiragana Furigana:** Every curated N5/N4 sentence and word card must provide native/TTS audio playback and toggleable hiragana furigana.
* **Minimalist Kanji-Dex with Graphemic Breakdown:** Include a lightweight, discoverable encyclopaedia of encountered kanji displaying the character's meaning, *onyomi* and *kunyomi* readings, KanjiVG stroke-order animation, and classical radical/component segmentation. As Rose (2019) and Toyoda (1998) emphasize, cultivating **graphemic awareness**—recognizing that kanji segment into reusable components—early at N5 prepares learners for intermediate and advanced characters where pictographic tricks break down.

### 1.5 Local-First SQLite Cache & Automated N5/N4 Curation Pipeline

Relying on live web scraping during gameplay introduces fragility and rate-limit failures (HTTP `429`/`403`). As established in Jisho.org's FAQ and AWS's ethical crawling guidance, a solo developer should pre-populate a local relational database (SQLite for MVP) from open EDRDG files (JMdict, KANJIDIC2) and politely cached Jisho/Tatoeba lookups (respecting `robots.txt` and 10–15 second crawl delays) with proper CC-BY / CC-BY-SA attribution.

* **Strict Beginner Filtering Gates:** Because KANJIDIC2's `jlpt` field reflects the pre-2010 four-level system and Tatoeba sentences contain errors and varied registers, the MVP pipeline must automatically restrict N5/N4 pools to *kyōiku* kanji (`grade` G1–G6), strip `nanori` (`T1`) name readings and `rad_name` (`T2`), enforce strict **SOV** word order, and quarantine regional dialects (such as Osaka `-ya`/`-hen`/`-haru` or Yamaguchi `-choru`/`-yaro`), slang contractions, and bare out-group internal-state sentences lacking modals (`mitai`, `sō`, `rashii`).
* **Academic Grammar Mapping:** Anchor every curated sentence to an Academic Grammar Pattern ID with explicit attachment rules and a context/register tag (starting with polite *teineigo* for N5/N4).

### 1.6 Minimal Accuracy & Delayed Retention Telemetry

Recent longitudinal research on Duolingo demonstrates that weekly study time correlates weakly with learning outcomes when learners grind easy sessions for Experience Points, whereas **session accuracy rate** and **total completed sessions** strongly predict vocabulary, grammar error identification, and reading gains.

* **Essential Backend Logging:** Log only what proves learning: per-item attempt accuracy (distinguishing first-try unassisted success from hint-assisted or retry success), response latency, hint usage (audio vs. furigana vs. L1 gloss), and SM-2 interval outcomes across delayed review sessions.

With these six core mechanics establishing linguistic accuracy and memory retention, the next layer adds just enough motivational structure to combat attrition without taxing working memory.

---

## 2. Nice-to-Have Gamification (Engagement Without Cognitive Overload)

Gamification can increase usage frequency and persistence—addressing the high attrition rates documented by Loewen and colleagues—provided it remains lightweight and does not compete with working memory during language processing.

### 2.1 Lightweight Contextual & Quest Framing

In *Kanji Journey*, 87.5% of learners agreed that an interactive storyline and level progression made learning engaging, and Esteban's systematic review of 18 DGBLL studies highlights narrative and clear goals as key drivers of contextualized vocabulary acquisition. For a solo developer, a full 2D RPG overworld is unnecessary; simple **situational scenario cards** (such as *Ordering at a Café*, *University Conversation*, or *Train Station*) grounded in UNESCO/CEFR communicative domains provide context-dependent memory cues at near-zero art cost.

### 2.2 Opt-In Mastery Progress Bars & Badges

In Sauerland, Broer, and Breiter's study of an Android kanji app, the gamified group (points, badges, and storyline) used the app more often and longer while achieving slightly higher success per kanji (~80%) than the plain flashcard group. Similarly, learners in Yuen and Schlote's study valued visible progress tracking. Keep badges tied strictly to **skill mastery milestones** (e.g., *"Mastered 10 N5 Verb Conjugations"*) rather than raw time or grindable XP.

### 2.3 Personal, Non-Punitive Daily Goals

Because mobile language apps suffer steep drop-offs when external classroom structure is absent, offering customizable daily session goals (e.g., 5, 10, or 15 curated items) supports self-regulated learning without forcing artificial quotas. Crucially, missing a day should never wipe progress or trigger guilt-inducing penalties.

### 2.4 Optional Self-Generated Mnemonic Scratchpad

In Kuo and Hooper's study of 92 learners, participants who created self-generated mnemonics achieved the highest immediate and delayed kanji post-test scores (spending three to four times longer on task), closely followed by dual-coded visual-verbal cues, though learners struggled to invent mnemonics for abstract kanji. Adding a simple optional text note field inside the Kanji-Dex lets motivated players record personal associations while keeping pre-authored dual-coding cues available for abstract characters.

Just as important as selecting these lightweight motivators is ruthlessly cutting mechanics that the literature identifies as distracting, pedagogically counterproductive, or unsustainable for a small team.

---

## 3. Anti-Features to Avoid in the Initial Build

The source literature provides clear empirical warnings against mechanics that either fail to improve learning, actively increase extraneous cognitive load, encourage unproductive "XP grinding," or create unsustainable engineering debt for a solo developer or small team.

| Anti-Feature | Empirical / Technical Evidence Against Inclusion | MVP Alternative |
| :--- | :--- | :--- |
| **Romaji Glosses** | Okuyama (2007) found adding romaji glosses to hiragana + audio + illustration produced no significant vocabulary retention benefit. | Use toggleable hiragana furigana and native/TTS audio glosses. |
| **Punitive Points, "Hearts," & Streak Losses** | Penalized learners succeeded less often (57% vs. 68%) and quit earlier (Juntunen, 2019); running out of "hearts" and losing streaks caused acute frustration (Yuen & Schlote, 2024). | Provide unlimited retries with immediate diagnostic feedback. |
| **XP Leaderboards & Nagging Notifications** | Learners repeat easy lessons solely to farm XPs, weakening the link between app time and proficiency (longitudinal Duolingo research); interviewees ignored or resented nagging reminders (Juntunen, 2019; Yuen & Schlote, 2024). | Track personal mastery accuracy and SM-2 retention rates instead of social rankings. |
| **Mentor NPC Lecture Walls** | Juntunen (2019) criticized *Learn Japanese to Survive!* for lifting players out of gameplay into textbook-style lectures whenever new characters appear. | Embed rules into interactive sentence slots with concise, pull-based micro-hints. |
| **Real-Time Countdown Timers & Twitch Reflexes** | deHaan (2005) and Brett (2001) highlight cognitive overload when players juggle fast game tasks and language processing; Shintaku (2019) noted beginners could not read flashed hiragana fast enough. | Use untimed, turn-based puzzle encounters where players control reading pace. |
| **Heavy 2D RPG Overworlds & Combat Engines** | Nesbitt and Muller (2016) and Mori, Omori, and Sato (2016) found that complex classroom digital games can overcomplicate kanji learning, leading many learners to prefer streamlined flashcard-style interfaces. | Use lightweight scenario cards and direct puzzle encounters instead of tile-map exploration. |
| **Illustration-Paired Kanji Flashcards** | James (2009) found L1 definitions + static illustrations yielded *lower* kanji post-test scores than L1 definitions alone, even though illustrations helped hiragana. | Pair kanji with stroke-order animations, audio, and contextual sentences rather than static pictures. |
| **Live Uncached Jisho/Tatoeba Scraping** | Jisho.org warns of Tatoeba sentence/furigana errors; live scraping risks `429`/`403` blocks and breaks gameplay on HTML changes. | Pre-build and filter a local SQLite database from JMdict, KANJIDIC2, and cached Jisho data. |
| **Full N5–N1 Launch & AI Speech/Chatbots** | Shipping all five JLPT levels at once multiplies curation overhead (dialect, register, *keigo*, *rendaku* exceptions), while AI speech evaluation and open chatbots introduce high complexity and scope creep for a solo build. | Ship an N5/N4 vertical slice first; defer N3–N1 and conversational AI to post-MVP phases. |

Excluding these nine anti-features keeps both cognitive load and engineering complexity bounded, allowing a solo developer to focus exclusively on the four-milestone build sequence below.

---

## 4. Solo-Developer MVP Execution Sequence

Translating this prioritized feature list into a working prototype requires a disciplined build order that locks down linguistic truth before adding game polish. Following the vertical-slice strategy outlined in the project's design notes, a solo developer or small team should execute four sequential milestones:

1. **Milestone 1 — Local Database & Curation Pipeline:** Ingest JMdict and KANJIDIC2 into SQLite, apply the N5/N4 filtering gates (G1–G6 kanji, no `nanori`, strict SOV order, polite *teineigo* register), and author 5–10 Academic Grammar Pattern records with explicit attachment rules paired with 20–30 curated words and example sentences.
2. **Milestone 2 — Core Gameplay Loop & SM-2 Engine:** Build the untimed Sentence Star-Slot Builder and Morphological Cloze encounters, wire the non-punitive immediate diagnostic feedback handler, and connect missed words and missed grammar IDs to the dual-track SM-2 spaced repetition queue.
3. **Milestone 3 — Audio-First Scaffolding & Kanji-Dex:** Add audio playback, toggleable hiragana furigana, and the lightweight Kanji-Dex modal with stroke-order animations, component breakdowns, and optional personal mnemonic notes.
4. **Milestone 4 — Accuracy Telemetry & Nice-to-Have Polish:** Instrument first-try accuracy, hint usage, and delayed retention logging, then layer in low-cost situational scenario headers and mastery progress bars before playtesting with target N5/N4 learners using pretest/posttest and GUESS-18 usability checks.
