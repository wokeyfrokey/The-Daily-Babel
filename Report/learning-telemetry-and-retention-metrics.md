# Backend Learning Telemetry, Retention Analytics, and Anti-Grinding Metrics for a Japanese Language Game

Evaluating whether a digital game-based language learning (DGBLL) system produces durable linguistic competence requires moving beyond vanity engagement counters and one-off academic post-tests. Across Mobile-Assisted Language Learning (MALL) and Japanese Computer-Assisted Language Learning (CALL) literature, researchers consistently highlight a methodological divide: commercial applications track surface usage such as experience points (XP), streaks, and raw minutes played, while academic studies rely on short-term pre/post-tests that rarely verify whether learners retain forms weeks later or can produce them under communicative pressure. By translating validated research instruments—including pre/post proficiency batteries, delayed retention probes, the Game User Experience Satisfaction Scale (GUESS-18), and self-regulation and anxiety scales—into structured backend telemetry, a Japanese learning game can continuously measure genuine acquisition of sentence forms, vocabulary, and kanji while filtering out guessing and point grinding.

---

## 1. Bridging Academic Evaluation Gaps and Backend Telemetry

Empirical evaluations of language apps reveal why naive activity logging misrepresents learning. In a three-month study of independent Duolingo learners ($n = 48$), Smith, Jiang, and Peters found that **weekly learning time did not significantly predict linguistic or proficiency gains**. They attributed this null correlation to two behavioral confounds directly observable in app telemetry: learners repeating easy lessons to farm Experience Points (XP) without encountering new material, and struggling learners spending longer inside sessions because they had to correct repeated mistakes. By contrast, **session accuracy rate** significantly predicted reading ($R^2 = 0.397$), speaking ($R^2 = 0.419$), and grammar error identification ($R^2 = 0.403$), while the **total number of completed sessions** predicted vocabulary ($R^2 = 0.298$) and overall grammar performance ($R^2 = 0.458$). Similarly, Sauerland, Broer, and Breiter (cited in Zimmerman and McMeekin) logged usage frequency and duration alongside per-kanji success rates (~80% in both gamified and non-gamified groups), demonstrating that usage volume must be analyzed separately from item-level mastery.

A parallel gap appears in longitudinal retention measurement. Mihaylova, Gorin, Reber, and Rothen's meta-analysis of 23 MALL-application studies ($N = 1,873$) found a moderate-to-strong immediate effect ($g = 0.88$ after outlier removal), yet **only 3 of the 23 studies (13%) included follow-up retention tests**. Where delayed testing did occur, effect sizes shrank sharply—dropping to $g = 0.13$ after one week in Lee's vocabulary study and $g = 0.20$ after three months in Kilickaya and Krajka's study. Similarly, Nagata's study of Japanese reading glosses showed that although interactive multiple-choice glosses outperformed single L1 glosses on immediate post-tests ($p = 0.01$), scores on delayed post-tests dropped dramatically across both groups without structured post-treatment review. Furthermore, Mihaylova et al.'s Cochrane Risk of Bias 2 assessment flagged high risk of bias across all 23 studies, noting that 56.5% failed to specify how outcome measures were scored and 73.9% lacked transparent handling of missing outcome data.

For a Japanese language game spanning JLPT N5 to N1, backend telemetry must therefore solve two problems simultaneously. First, it must **separate genuine mastery from behavioral noise**—distinguishing durable memory retrieval from lucky multiple-choice guessing, hint-assisted completion, or XP farming. Second, it must **embed longitudinal, multi-modal assessment directly into gameplay** so that delayed retention, receptive-to-productive transfer, and affective friction (such as anxiety or cognitive overload) are captured continuously without interrupting play with formal exams.

---

## 2. Mapping Source Evaluation Instruments to Backend Telemetry Goals

The studies in this notebook employ complementary psychometric, linguistic, and user-experience instruments. Rather than treating these as external paper-and-pencil surveys administered only at the start and end of a trial, the backend should mirror their underlying constructs in live event streams and periodic in-game checkpoints.

The following table maps each research instrument documented across the sources to the specific linguistic or affective construct it measures, the empirical caveats observed in the literature, and the corresponding backend telemetry requirement.

| Source Evaluation Instrument | Empirical Construct Measured | Methodological Caveat in Sources | Backend Telemetry Equivalent |
| :--- | :--- | :--- | :--- |
| **Pre/Post Proficiency & Linguistic Batteries** (STAMP 4S, ACTFL OPIc, JLPT N5 tests in *Bunshiki* and *Kanji Journey*) | Baseline equivalence and skill-specific gains across reading, listening, writing, speaking, and JLPT grammar/kanji | Full-range proficiency tests lack sensitivity for lower-level gains (Sudina & Plonsky, cited in Smith et al.); discrete tests favor receptive recall over communicative production (Loewen et al.) | Tiered (N5–N1) skill-stratified mastery scores separating receptive recognition from productive assembly and error correction |
| **Delayed Retention Post-Tests** (Mominova 8-week Anki SM-2 study; Hitosugi et al. 5-week delay; Lee 1-week; *Kanji Journey* 2-week citation; Kilickaya & Krajka 3-month) | Long-term memory stability across visual recognition, phonetic retrieval, and contextual semantic application | Only 13% of MALL studies test delayed retention (Mihaylova et al.); immediate gains decay rapidly without spaced review (Nagata) | Unassisted **Delayed Retention Probes** triggered at 7-day, 14-day, 35-day, 56-day, and 90-day intervals after item graduation |
| **LEXTALE-Style Guessing-Penalized Vocabulary Test** (Smith et al.; Loewen et al.) | True lexical size controlling for random guessing (+1 real word, -2 nonword penalty) | Unpenalized multiple-choice scores inflate apparent vocabulary knowledge when learners guess | Distractor-weighted scoring, response-latency floors, and multi-option choice logging to flag random tapping |
| **Grammar Error Identification & Correction** (Leonard & Shea adaptation in Smith et al. and Loewen et al.) | Explicit morphosyntactic sensitivity (1 point for locating error, 1 point for producing correction) | Identifying an error is easier than producing the grammatically accurate attachment form | Dual-stage logging of **error localization** vs. **attachment-rule production** (e.g., verb stem + auxiliary selection) |
| **Elicited Imitation Task (EIT)** (Smith et al.) | Implicit/proceduralized sentence processing and oral production without time pressure | Requires human or validated speech-recognition scoring; background noise causes "Not Ratable" outputs | Audio-prompted sentence reconstruction latency, replay counts, and speech/output accuracy flags |
| **GUESS-18 Usability Scale & UX Surveys** (*Bunshiki*; *Kanji Journey* Likert evaluation; Smith et al. 3-factor UX model) | Playability, narrative engrossment, visual clarity, perceived efficacy, continued engagement, and positive UX | Self-reported enthusiasm declines over 12 weeks (Loewen et al.); Positive UX predicts speaking and overall proficiency (Smith et al.) | Micro-pulse ratings paired with passive drop-off, session resumption, and voluntary replay telemetry |
| **SRLLQ & Speaking Anxiety Scales** (Qiao & Zhao: 30-item SRLLQ; 19-item FLCA-adapted Speaking Anxiety scale) | Internal/external motivation, cognitive/metacognitive strategies, self-evaluation, and speaking apprehension | Higher speaking anxiety degrades fluency ($B = -0.34, p = 0.036$) and pronunciation ($B = -0.28, p = 0.046$) | Tracking optional explanation-drawer opens, hint-seeking patterns, and post-error hesitation or quit spikes |

---

## 3. Core Backend Telemetry Event Schema

To operationalize these requirements without creating storage bloat or privacy risks, the backend should log four normalized telemetry tables alongside the player's SM-2 spaced repetition state. Following Chung's guidelines for serious games analytics cited in Esteban's DGBLL systematic review, telemetry must capture fine-grained action-level context rather than aggregate session totals alone.

### 3.1 Item-Level Attempt Telemetry (`attempt_telemetry_log`)

Every player interaction with a vocabulary item, kanji character, or grammar pattern generates an immutable attempt record. Logging item type, prompt modality, response latency, and scaffold usage ensures that downstream analytics can distinguish unassisted mastery from hint-dependent or guessed responses.

| Field Name | Data Type | Purpose & Analytical Rationale |
| :--- | :--- | :--- |
| `attempt_id` | UUID (PK) | Unique identifier for each discrete learning or combat encounter event |
| `player_id` | UUID (FK) | Anonymized player identifier for longitudinal cohort and within-subject modeling |
| `session_id` | UUID (FK) | Links attempt to session-level fatigue, time-of-day, and streak context |
| `target_type` | Enum | Distinguishes `kanji_visual`, `kanji_reading`, `vocab_kana`, `vocab_kanji`, `grammar_id`, and `register_choice` |
| `target_id` | String (FK) | References the exact KANJIDIC2 character, JMdict `ent_seq`, or Academic `grammar_pattern_id` |
| `sentence_id` | UUID (FK) | Links to the curated Tatoeba/Jisho example sentence and its `context_register_profile` |
| `jlpt_tier` | Enum (`N5`–`N1`) | Tracks performance across proficiency tiers to detect `i+1` cognitive overload |
| `task_modality` | Enum | Separates `receptive_recognition`, `cloze_selection`, `star_slot_assembly`, `error_correction`, and `delayed_probe` |
| `is_correct` | Boolean | Binary outcome on first submission before corrective retry |
| `attempt_number` | Integer | Distinguishes first-try recall (`1`) from post-feedback retry (`>1`) |
| `error_category` | Enum (Nullable) | Captures diagnostic failure mode: `lexical_meaning`, `onyomi_kunyomi_confusion`, `attachment_stem_error`, `particle_error`, `register_mismatch`, or `distractor_trap` |
| `response_latency_ms` | Integer | Elapsed milliseconds from prompt render to submission; detects impulsive guessing and processing strain |
| `scaffolds_accessed` | JSON Array | Lists exact hints opened before answering (`furigana_toggle`, `audio_replay`, `l2_gloss`, `l1_gloss`, `stroke_gif`, `attachment_rule_card`) |
| `is_srs_due` | Boolean | Flags whether the item was surfaced by the SM-2 review queue vs. novel story progression or voluntary replay |
| `created_at` | Timestamp | UTC timestamp enabling interval calculation and circadian fatigue analysis |

### 3.2 Longitudinal Retention Checkpoints (`srs_retention_checkpoint`)

Because immediate post-lesson accuracy reflects short-term working memory rather than durable learning, the backend must maintain a dedicated checkpoint table that tracks item survival across expanding SM-2 intervals and delayed unassisted probes.

| Field Name | Data Type | Purpose & Analytical Rationale |
| :--- | :--- | :--- |
| `checkpoint_id` | UUID (PK) | Unique identifier for each retention milestone |
| `player_id` | UUID (FK) | Links retention curve to individual learner baseline and usage history |
| `target_type` | Enum | Separates lexical retention from kanji reading/form and grammar attachment retention |
| `target_id` | String (FK) | Specific vocabulary, kanji, or grammar pattern under longitudinal observation |
| `sm2_interval_days` | Integer | Current SM-2 scheduled interval at the time of the probe |
| `sm2_ease_factor` | Float | Current SM-2 ease factor (reflecting historical difficulty for this learner) |
| `elapsed_days_actual` | Float | Actual days elapsed since last successful unassisted retrieval (captures real-world spacing) |
| `probe_window` | Enum | Categorizes milestone matching source intervals: `immediate_post`, `7_day_delay`, `14_day_delay`, `35_day_delay`, `56_day_delay`, or `90_day_delay` |
| `unassisted_success` | Boolean | True only if answered correctly on first try with zero pre-submission scaffolds |
| `transfer_modality` | Enum | Indicates whether tested in a **novel** curated sentence rather than the original training sentence |
| `evaluated_at` | Timestamp | Timestamp of the retention checkpoint |

### 3.3 Session Behavior & Anti-Grinding Summary (`session_behavior_summary`)

To replicate and refine the usage-factor modeling in Smith et al. and Loewen et al., each play session should be summarized along quality-weighted dimensions rather than raw duration alone.

| Field Name | Data Type | Purpose & Analytical Rationale |
| :--- | :--- | :--- |
| `session_id` | UUID (PK) | Unique identifier for a contiguous play session |
| `player_id` | UUID (FK) | Links session metrics to player retention trajectories |
| `active_time_ms` | Integer | Time spent actively interacting with prompts (excludes idle background time) |
| `novel_items_count` | Integer | Count of new N5–N1 items or patterns encountered for the first time |
| `due_srs_items_count` | Integer | Count of overdue or scheduled SM-2 review items cleared |
| `overlearned_replay_count` | Integer | Count of already-mastered items replayed outside the SM-2 schedule (primary XP-grinding indicator) |
| `first_try_accuracy` | Float | Percentage of prompts answered correctly on attempt 1 without hints |
| `xp_earned` | Integer | Total gamified points awarded in session |
| `effective_learning_xp` | Integer | Points earned exclusively from novel items, due SM-2 reviews, and productive assembly |
| `early_quit_after_error` | Boolean | True if player exited the session immediately following an incorrect attempt (within a configurable post-error window) |

### 3.4 Affective, Usability, and Self-Regulation Pulse Log (`affective_usability_pulse`)

Drawing on the GUESS-18 usability scale used in *Bunshiki*, the 5-point perception items in *Kanji Journey*, and the SRLLQ/speaking-anxiety constructs in Qiao and Zhao, the backend should log lightweight, non-intrusive pulse checks alongside behavioral self-regulation markers.

| Field Name | Data Type | Purpose & Analytical Rationale |
| :--- | :--- | :--- |
| `pulse_id` | UUID (PK) | Unique identifier for each micro-survey or behavioral pulse snapshot |
| `player_id` | UUID (FK) | Links affective state to retention and churn outcomes |
| `trigger_context` | Enum | Context of capture: `chapter_boss_clear`, `streak_recovery`, `jlpt_tier_up`, or `periodic_14_day` |
| `perceived_efficacy_1_5` | Integer (Nullable) | Single-item rotating Likert prompt adapted from Smith et al. Factor 1 ("I can use today's forms in real situations") |
| `enjoyment_flow_1_5` | Integer (Nullable) | Single-item GUESS-18 / Positive UX prompt ("The challenge felt fair and engaging") |
| `anxiety_friction_1_5` | Integer (Nullable) | Single-item adapted FLCA/kanji-anxiety prompt ("I felt overwhelmed by unknown kanji or rules") |
| `reflection_note_length` | Integer | Character count of optional post-quest metacognitive reflection (inspired by Kessler's journal finding) |
| `voluntary_feedback_rate` | Float | Proportion of errors where player opened the optional grammar/nuance breakdown |

---

## 4. Measuring True Long-Term Retention Over Time

Evaluating whether players retain Japanese sentence forms and vocabulary over months—rather than merely passing an end-of-level quiz—requires four analytical metrics computed directly from `attempt_telemetry_log` and `srs_retention_checkpoint`.

### 4.1 Unassisted Delayed Retention Rate (UDRR)

Standard game accuracy counts a pass even when a learner relies on furigana toggles, L1 English glosses, or immediate retry loops. To mirror the delayed post-test rigor of Lee (1-week), the 2-week RPG retention benchmarks cited in *Kanji Journey*, Hitosugi et al. (5-week / 35-day delay), Mominova (8-week / 56-day SM-2 study), and Kilickaya and Krajka (3-month / 90-day follow-up), the backend should compute **Unassisted Delayed Retention Rate** at fixed post-mastery windows ($t \in \{7, 14, 35, 56, 90\}$ days):

$$\text{UDRR}_t = \frac{\text{Count}(\text{unassisted\_success} = \text{true} \land \text{attempt\_number} = 1 \land \text{scaffolds\_accessed} = \emptyset)}{\text{Total Scheduled Probes at Window } t}$$

By restricting success to first-attempt, zero-scaffold retrievals after a real-world spacing gap (`elapsed_days_actual`), $\text{UDRR}_t$ eliminates short-term priming effects and reveals the true forgetting curve for each JLPT tier.

### 4.2 Novel-Context Transfer Ratio (NCTR)

A major limitation noted in the CALL literature is that learners can memorize a specific flashcard pair or fixed game sentence without internalizing the underlying morphological rule. To measure genuine sentence-form mastery, delayed retention probes must present the target `grammar_pattern_id` or `ent_seq` inside a **previously unseen curated sentence** (`transfer_modality = novel_sentence`). The **Novel-Context Transfer Ratio** compares unassisted accuracy on novel sentences against accuracy on previously seen training sentences:

$$\text{NCTR} = \frac{\text{Accuracy}(\text{novel\_sentence}, \text{unassisted})}{\text{Accuracy}(\text{training\_sentence}, \text{unassisted})}$$

An $\text{NCTR}$ near $1.0$ demonstrates that the player has internalized the academic attachment rule (for example, attaching `~te miru` or distinguishing `na`-adjectives from `no`-adjectives) rather than memorizing surface string patterns. A substantial drop in $\text{NCTR}$ below $1.0$ signals brittle, rote pattern-matching and triggers automatic demotion of the grammar pattern's `sm2_ease_factor`.

### 4.3 Receptive-to-Productive Mastery Gap (RPMG)

Both Loewen et al. and Smith et al. emphasize that app-based learners typically advance faster in receptive recognition (multiple-choice reading or listening) than in productive construction (error correction, sentence assembly, or spoken imitation). In `attempt_telemetry_log`, every lexical item and grammar pattern should be tracked across two distinct task tiers:
1. **Receptive tasks** (`receptive_recognition`, `cloze_selection`): Selecting the right meaning, reading, or particle from options.
2. **Productive tasks** (`star_slot_assembly`, `error_correction`): Ordering scrambled clause/particle chunks, conjugating a verb stem before attachment, or typing/selecting an error correction.

The **Receptive-to-Productive Mastery Gap** tracks the lag between passing a receptive check and passing a productive check for the same `target_id`. Logging both prevents the backend from marking an N4 or N3 grammar pattern as "mastered" solely because the player can recognize it in a multiple-choice prompt.

### 4.4 Tri-Dimensional Kanji Retention Index

Mominova's Anki SM-2 study evaluated kanji across three distinct dimensions—**visual recognition**, **phonetic retrieval**, and **contextual semantic application**—while Rasiban et al.'s preliminary survey of JLPT N5 learners found that 83.3% struggled with visual kanji forms, 76.7% with *onyomi* versus *kunyomi* readings, and 70.0% with contextual meaning. Furthermore, James and Nielson (reviewed by Zimmerman and McMeekin) demonstrated that learners process kanji and kana vocabulary differently, and Kuo and Hooper (cited in the same review) found across 92 participants that learners made significantly more delayed post-test errors on **abstract kanji words** than on concrete pictographic kanji. Consequently, the backend must never collapse kanji mastery into a single accuracy scalar. Instead, `target_type` and item metadata log separate retention curves for:
*   **Visual form discrimination** (`kanji_visual`): Distinguishing visually similar characters or radicals (such as the 兎 vs. 蛇 radical-discrimination scenario noted in Soroko's study), stratified by concrete vs. abstract semantic complexity.
*   **Contextual reading retrieval** (`kanji_reading`): Selecting the context-appropriate *onyomi* (in *jukugo* compounds) vs. *kunyomi* (in standalone words or *okurigana* stems).
*   **Lexical meaning in sentence context** (`vocab_kanji` vs. `vocab_kana`): Applying the word accurately inside a curated sentence without relying on romaji or L1 picture crutches.

---

## 5. Detecting and Filtering Guessing, Point Grinding, and Surface Play

Smith et al. explicitly warn that raw study time fails to predict learning gains when players repeat familiar lessons for easy XP or linger on errors. Similarly, the comparative thesis on *Learn Japanese to Survive!* and *Duolingo* notes that players may optimize for "playing well" (deHaan) or chasing badges and points without engaging with unfamiliar sentence structures. The backend must implement four automated anti-gaming filters that scrub noisy attempts before updating mastery models.

### 5.1 Response-Latency Floor & Impulsive Guessing Filter

In multiple-choice or tile-tapping mechanics, players can brute-force encounters through rapid trial-and-error. By logging `response_latency_ms` alongside `task_modality`, the analytics pipeline can establish modality-specific minimum cognitive processing thresholds calibrated to prompt length and clause complexity. Any correct response falling below the latency floor—especially when preceded by rapid consecutive errors—is tagged as `low_confidence_guess` and **excluded from advancing the item's `sm2_interval_days`**.

### 5.2 LEXTALE-Inspired Distractor Penalty Weighting

Both Smith et al. and Loewen et al. validated LEXTALE-style vocabulary tests that award $+1$ point for real words and subtract $-2$ points for selecting plausible nonwords, ensuring that indiscriminate guessing yields an expected score of $0$ or lower. The game's backend can apply the exact same psychometric principle to vocabulary and grammar mastery scoring during periodic **Mastery Calibration Encounters**:
*   **High-plausibility distractors**: Include phonetically or orthographically similar kanji distractors (e.g., こくしん vs. こくみん for 国民, as used in Soroko's Unity game) or ungrammatical attachment distractors (e.g., `*takai da` after an *i*-adjective, or `no`-type vs. `na`-type adjective mismatches).
*   **Asymmetric mastery penalty**: Selecting a known ungrammatical or distractor trap applies a $-2\times$ mastery weight penalty to the item's rolling mastery score, while a clean unassisted hit adds $+1\times$. This prevents random guessing from inflating a player's JLPT readiness estimate.

### 5.3 XP-Grinding & Overlearned-Replay Discounting

To neutralize the XP-grinding confound identified by Smith et al., `session_behavior_summary` separates `xp_earned` from `effective_learning_xp` via the **Novelty & Spacing Efficiency Ratio (NSER)**:

$$\text{NSER} = \frac{\text{novel\_items\_count} + \text{due\_srs\_items\_count}}{\text{novel\_items\_count} + \text{due\_srs\_items\_count} + \text{overlearned\_replay\_count}}$$

If a player logs high session counts with a persistently low $\text{NSER}$—indicating that most attempts are spent replaying already-mastered N5 vocabulary for leaderboard points rather than tackling novel material or due SM-2 reviews—the backend flags the sessions as **grinding activity** in learning-outcome dashboards. Cosmetic rewards or story currency can still be granted to preserve player autonomy, but **JLPT progression gates and mastery analytics ignore overlearned replays**.

### 5.4 Scaffold-Discounted Mastery Credit

Zimmerman and McMeekin's review highlights that learners use glosses differently—for instance, Okuyama found that accessing audio glosses correlated with vocabulary gains, whereas romaji glosses yielded no retention benefit, and James found that illustration glosses hurt kanji acquisition compared to text definitions. By logging `scaffolds_accessed`, the backend applies differentiated credit rules:
*   **Zero-scaffold retrieval**: Full SM-2 interval expansion.
*   **Audio replay only**: Near-full credit, as phonological reinforcement supports dual coding.
*   **Furigana or L1 definition revealed pre-answer**: Reduced and capped interval credit, scheduling a follow-up unassisted check before advancing mastery.
*   **Multiple hints or post-error retry**: Zero interval advancement; the item enters the short-term re-queue for diagnostic practice.

---

## 6. Behavioral Telemetry Proxies for GUESS-18, Anxiety, and Self-Regulation

Administering a 30-item Self-Regulated Language Learning Questionnaire (SRLLQ), a 19-item Speaking Anxiety scale, and an 18-item GUESS-18 usability scale every week would destroy gameplay immersion. Instead, the backend can combine **lightweight rotating micro-pulses** (`affective_usability_pulse`) with **passive behavioral telemetry** grounded in the sources' empirical findings.

### 6.1 Engagement, Usability, and GUESS-18 Proxies

In *Bunshiki*, usability was validated with GUESS-18, while Smith et al. demonstrated via Exploratory Factor Analysis ($\alpha = 0.96$) that **Positive User Experience** (enjoyment, motivation, pride) significantly predicted both Elicited Imitation speaking ($p = 0.001$) and overall proficiency ($p = 0.034$). Conversely, Loewen et al. documented a steady decline in app-specific interest over 12 weeks even when target-language interest remained high, and Nesbitt and Muller observed students abandoning kanji games that felt overcomplicated. The backend should track:
*   **Voluntary session resumption & longitudinal cohort retention**: Directly monitors the 30%–36% three-month attrition reported in Smith et al. and Loewen et al.
*   **Session completion rate vs. mid-encounter abandonment**: Captures the "boredom or frustration drop-off" described in the *Duolingo* user diary (`Gamification of Language learning.pdf`), where learners quit mid-lesson when sentences became too difficult without explanation.
*   **Streak-loss churn rate**: Yuen and Schlote's interviews revealed that losing a streak due to running out of hearts caused acute frustration (Participant 28). Logging whether players churn immediately following a broken streak measures whether gamified mechanics are motivating or backfiring.

### 6.2 Language Anxiety & "Permission to Fail" Telemetry

Qiao and Zhao established that higher speaking anxiety significantly degrades fluency ($B = -0.34, p = 0.036$) and pronunciation ($B = -0.28, p = 0.046$), while Mark Rober's "Super Mario Effect" experiment (cited in the gamification thesis) showed that subtracting 5 points upon failure dropped maze completion from 68% to 57% and triggered earlier forfeiture. The backend can detect anxiety, punitive friction, and reading-speed strain in real time through:
*   **`early_quit_after_error` rate**: A spike in session exits immediately following an incorrect grammar or kanji attempt signals that feedback feels punitive rather than diagnostic, or that `i+1` difficulty has exceeded the player's working memory.
*   **Latency-spike + scaffold-freeze ratio**: When `response_latency_ms` rises substantially above the player's rolling baseline without opening a help drawer, it indicates cognitive overload or fear of making a mistake.
*   **Display-speed error correlation**: Shintaku (2019, cited in Zimmerman and McMeekin) found that beginner hiragana learners felt in-game text flashed too fast to read. Logging whether accuracy drops on timed prompts relative to untimed prompts isolates reading-speed overload from lexical ignorance.
*   **Speaking/audio skip rate**: Loewen et al. noted that learners skipped speaking tasks in public spaces or felt self-conscious. Logging audio-mic skips versus silent text-mode switches distinguishes environmental constraints from speaking-task anxiety.

### 6.3 Self-Regulated Learning (SRL) & Feedback Utilization Telemetry

Lehman et al. (cited in Yuen and Schlote) found a critical behavioral split: while learners claimed to want detailed adaptive feedback, **most learners never accessed in-depth feedback features, whereas high-engagement learners used them frequently**. Similarly, Kessler (cited in Yuen and Schlote and Qiao and Zhao) showed that self-reflection logs improved metacognitive awareness. Backend telemetry should therefore track active self-regulation behaviors:
*   **`voluntary_feedback_rate`**: Percentage of errors where the learner clicks into the optional academic attachment rule or nuance contrast note (e.g., comparing *tameni* vs. *youni*) rather than blindly clicking "Continue."
*   **Kanji-Dex / Encyclopedia look-up frequency**: Measures autonomous review behavior (highlighted as a key strength in *Kanji Journey*).
*   **Self-paced review adherence**: Ratio of due SM-2 items cleared voluntarily before starting new story chapters.

---

## 7. Consolidated Telemetry Specification Matrix and Methodological Caveats

To guide engineering implementation, the following matrix synthesizes the core backend metrics, their exact data sources, target diagnostic purposes, and the academic evaluation principles they operationalize.

| Metric Name | Formula / Logged Signal | Source Grounding | What It Distinguishes |
| :--- | :--- | :--- | :--- |
| **Unassisted Delayed Retention Rate ($\text{UDRR}_t$)** | First-try, zero-scaffold accuracy at 7, 14, 35, 56, and 90 days | Mominova (2026); Hitosugi et al. (2014); Lee (2014); Mihaylova et al. (2022) | Durable long-term memory vs. short-term lesson priming |
| **Novel-Context Transfer Ratio ($\text{NCTR}$)** | Unassisted accuracy on unseen sentences / training sentences | *Bunshiki* (FonF/FonFs); Leonard & Shea grammar transfer | Internalized grammar attachment rules vs. rote sentence memorization |
| **Receptive-to-Productive Mastery Gap** | Lag between passing recognition vs. assembly/correction | Loewen et al. (2020); Smith et al. (2024) | Passive familiarity vs. active syntactic & lexical production |
| **Tri-Dimensional Kanji Index** | Separate curves for `kanji_visual` (concrete vs. abstract), `kanji_reading`, `vocab_kanji` | Mominova (2026); Rasiban et al. (2025); Kuo & Hooper (2004); James (2009) | Visual recognition vs. *onyomi*/*kunyomi* retrieval vs. contextual meaning |
| **Novelty & Spacing Efficiency Ratio ($\text{NSER}$)** | $(\text{novel} + \text{due\_srs}) / (\text{novel} + \text{due\_srs} + \text{overlearned\_replays})$ | Smith et al. (2024) XP-farming confound | Genuine curriculum progression vs. XP/badge grinding |
| **Penalty-Weighted Guessing Index** | $+1$ hit / $-2$ distractor-trap, filtered by `response_latency_ms` floor | LEXTALE-ESP (Smith et al.; Loewen et al.) | True lexical/grammatical knowledge vs. rapid random tapping |
| **Post-Error Early Quit Rate** | Sessions terminated immediately after an error | Rober's Super Mario Effect; Qiao & Zhao (2023) FLCA anxiety | Healthy "permission to fail" flow vs. punitive friction / overload |
| **Voluntary Feedback & Strategy Rate** | Error-explanation opens, audio replays, Kanji-Dex checks | Lehman et al. (2020); Okuyama (2007); Qiao & Zhao (2023) SRLLQ | Passive clicking vs. active self-regulated learning (SRL) |

### Methodological Caveats from the Literature

Even a rigorous telemetry pipeline cannot eliminate three structural limitations documented in the sources:
1.  **Attrition and Survivorship Bias**: Smith et al. (30% attrition) and Loewen et al. (36% attrition) both observed that roughly one-third of self-directed learners dropped out over 12 weeks, leaving more motivated learners in post-test analyses. Backend dashboards must therefore report retention cohorts using **intent-to-treat** baselines (including churned players) rather than analyzing active survivors only.
2.  **Ceiling and Floor Effects**: As Smith et al. noted regarding their 15-minute daily minimum requirement, uniform usage floors compress variance and obscure time-on-task relationships. Conversely, discrete multiple-choice metrics hit ceiling effects quickly at N5/N4 unless tasks escalate to productive assembly and N3–N1 register contrast.
3.  **Discrete Knowledge vs. Spontaneous Communicative Competence**: Both Loewen et al. and the *Learn Japanese to Survive!* / *Duolingo* comparative thesis caution that sentence-level digital games primarily build explicit lexical and morphosyntactic knowledge. While backend telemetry can verify that players retain kanji, vocabulary, and academic grammar attachment rules over 90-day horizons, validating spontaneous real-world conversation still requires external speaking assessments (such as OPIc-style or human-rated communicative tasks).
