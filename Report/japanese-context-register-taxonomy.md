# Japanese Context, Register, and Pragmatic Tagging Taxonomy (JLPT N5–N1 / CEFR A1–C2)

## 1. Why Context and Register Must Be First-Class Database Citizens

Textbooks and dictionary datasets routinely treat Japanese sentences as context-free strings governed solely by syntactic well-formedness. However, usage-based Japanese linguistics and corpus studies demonstrate that grammaticality in Japanese is inseparable from pragmatic, social, and situational framing. Yoshiko Matsumoto's research on noun-modifying constructions and non-subject honorifics shows that, unlike English—where a syntactically well-formed sentence can be judged independently of context—Japanese acceptability depends directly on real-world pragmatic compatibility and the interactional relationship between speaker, addressee, and event participants. Similarly, Yuki Johnson's corpus analysis of desiderative and mental-state predicates reveals that sentences taught as "standard grammar" in elementary textbooks sound unnatural, report-like, or overly assertive in everyday conversation when stripped of their modal and interpersonal markers.

For a Japanese language learning game spanning JLPT N5 through N1, tagging lexical items, grammar patterns, and example sentences solely by difficulty tier is insufficient. A beginner who memorizes a plain dictionary form, an archaic obligation phrase, a regional dialectal ending, or a direct command (`-te kudasai`) without knowing *to whom*, *in what setting*, and *in which modality* it is appropriate will produce pragmatically jarring Japanese. Building a structured `context/register` tag directly into the database allows the game engine and curation pipeline to enforce social, situational, and register boundaries automatically, preventing learners from using unnatural, overly casual, or context-mismatched Japanese.

---

## 2. The Five-Tier Honorific (*Keigo*) and *Uchi/Soto* Politeness Architecture

Japanese honorifics govern speech styles through coordinated choices of verbal morphology, prefixes, suffixes, pronouns, and suppletive lexical items. Following the 2007 revision of the "Guidelines for Honorific Expressions" by the Japanese government's Council for Cultural Affairs, *Essential Japanese Grammar* categorizes honorifics into five functional types conditioned by the social boundary between **in-group (*uchi*)**—family, close friends, and members of one's own company or institution—and **out-group (*soto*)**—all other individuals.

| Honorific Category | Primary Function | Social Target & *Uchi/Soto* Rule | Representative Forms & Examples |
| :--- | :--- | :--- | :--- |
| **Polite (*Teineigo*)** | Maintains baseline social distance and politeness without elevating or humbling referents | Default for out-group addressees and neutral public contexts | `desu` (polite counterpart of `da`), `-masu` / `-masen` / `-mashita` / `-masen deshita` / `-mashō`; addressing a respected figure or even a pet playfully in `teineigo` (`今日はとてもおもしろかったですよ！ありがとう、猫先生！`) |
| **Respectful (*Sonkeigo*)** | Elevates the stature, actions, or belongings of the person spoken to or about | Used for out-group superiors, teachers, customers, and their in-group members; **never** used for oneself or one's own in-group | `-(r)areru` (`kakareta`, `taberaremasu`, `oraremasu`); `o/go-` + noun/verb + `nasaru` (`nasaimasu`), `ni naru`, or `desu`; suppletive verbs `irassharu`, `meshiagaru`, `goran ni naru`, `go-zonji da`, `kudasaru` |
| **Humble (*Kenjougo*)** | Modestly lowers the speaker's or speaker's in-group member's actions toward another person | Used for self or in-group actions **only when the action affects the other person** | `o/go-V(combining form)-suru` (`o-kari shimasu`, `go-annai shimasu`); suppletive verbs `sashiageru`, `itadaku`, `ukagau`; `o-` prefix for humble state (`o-kinodoku desu`) |
| **Courteous (*Teichōgo*)** | Expresses a courteous, refined attitude toward clients, customers, or listeners without targeting a specific referent's elevation | Used in business, customer service, or formal announcements—including when speaking to an outsider about one's own boss | `itasu` (`o-kari itashimasu`), `mairu` (`oji no tokoro ni mairimasu`—cannot use humble `ukagau` for one's own uncle), `oru` / `-te orimasu` (`shachō wa ima dekakete orimasu`), `de gozaru` (`gozaimasu`) |
| **Refined / Beautifying (*Bikago*)** | Serves as grace words to make speech sound refined regardless of referent | Attached to everyday objects or concepts without elevating a specific owner | `o-kome` (rice), `o-kane` (money), `o-hana` (flower), `o-mizu` (water) |

### Noun, Adjective, Pronoun, and Address Constraints

To prevent learners from producing morphologically or socially invalid honorifics, the database must track lexical origin and personal reference rules:

* **Prefix Selection (`o-` vs. `go-`)**: Native Japanese (*kun*-reading) nouns, adjectives, and verbs take `o-` (`o-namae`, `o-isogashii`, `o-kaeri`), whereas Sino-Japanese (*on*-reading) vocabulary takes `go-` (`go-jūsho`, `go-shuppatsu`, `go-rippa na`, `go-kyōryoku shimasu`). Non-Chinese foreign loanwords take neither prefix, though established lexical exceptions exist where `o-` attaches to Sino-Japanese or loan items.
* **Suffixes (`-san` vs. `-sama`)**: `-san` attaches to family names, given names, kin terms, and professional titles (`kachō-san`), as well as set phrases (`otsukare-san`, `gokurō-san`), while `-sama` marks higher formality and customer/client respect (`Yamada-sama`, `o-kyaku-sama`, `dochira-sama`). Neither suffix may ever be attached to the speaker's own name.
* **Pronouns and Second-Person Avoidance**: Personal pronouns are routinely omitted when recoverable from context (`Suki desu` rather than inserting a pronoun). Using `anata` ("you") when the speaker knows the addressee's name conveys coldness or distance; learners should instead use `Name-san`, a title, or omit the pronoun (`Kore wa Sumisu-san no desu ka`). First-person pronouns carry strict register and gender indexing: `watakushi` (formal), `watashi` (gender-neutral standard), `boku` (masculine neutral), and `ore` (masculine informal/rough). `Kimi` is restricted to superiors addressing subordinates.
* **Polite Demonstratives**: `kochira`, `sochira`, `achira`, and `dochira` replace `kore`/`sore`/`are`/`dore`, `koko`/`soko`/`asoko`/`doko`, and `kotchi`/`sotchi`/`atchi`/`dotchi` in polite speech, and can refer to people (`Kochira ga Honda Tarō-san desu`) as well as directions and choices.
* **Three-Way Ambiguity of `-(r)areru`**: For *ru*-verbs, `-(r)areru` is structurally ambiguous across potential, passive, and respectful readings (`akeraremasu` = "can open" / "will be opened" / "will open [respectful]"). Database entries must disambiguate sense and register explicitly.

---

## 3. Benefactivity, Requests, and Emerging Addressee Honorification (`o-V-suru`)

A critical linguistic insight from both *Essential Japanese Grammar* and Matsumoto's frame-semantic research in *Usage-Based Approaches to Japanese Grammar* is that Japanese politeness is governed by **benefit transfer**, not just verb conjugation.

### Pragmatic Constraints on `o-V(stem)-suru`
In its conventional use (**Use 1**), `o-V(stem)-suru` (non-subject honorific) elevates a human non-subject referent (direct object, indirect object, or implied beneficiary) while humbling the subject referent. This construction is licensed **only** when the verb is semantically compatible with **benefactivity**:
* **Valid Benefactive Verbs**: Actions that transfer benefit to or involve respect toward the non-subject (`o-tasuke-shita` "helped", `o-kari-shita` "borrowed from", `o-kaki-shinakereba` "must write for novices"). Note also that actions not affecting another person (e.g., cleaning one's own room) cannot take `o/go-...-suru`.
* **Blocked Counter-Benefactive Verbs**: Verbs denoting harm, hostility, or taking against someone's will are pragmatically unacceptable in `o-V-suru` without an extraordinary context.

Matsumoto further documents an ongoing pragmatic shift across two additional uses:
* **Use 2 (Speaker ≈ Subject, Addressee ≈ Beneficiary)**: The speaker humbles themselves for the benefit of the addressee (`anoo, chotto o-tazune-shimasu ga...` at a department store; `ato de ronbun o-okuri-shimasu` after a colloquium; TV cooking host `o-shōyu o shōshō o-ire-itashimasu`).
* **Use 3 (Emerging Addressee / Hyper-Polite Use)**: In modern service-provider-to-client and student-to-professor encounters, speakers increasingly use `o-V-suru` even when the addressee is the *subject* referent (`O-mochikaeri-shimasu ka` at a fast-food counter; `Kochira de o-machi-shite kudasai` at reception; `o-machi-suru o-jikan` from a delivery clerk; `OHP o o-tsukai-suru n desu ne` from a graduate student to a professor). While over 40% of respondents in a 1996 Council of the National Language survey judged such uses acceptable, prescriptive how-to guides still flag them as errors. A game database should tag Use 3 as `benefactivity_class: hyperpolite_emergent_use3` and restrict it to advanced (N2–N1) sociolinguistic awareness rather than beginner production.

### Giving/Receiving (*Juju Dōshi*) and the Request/Permission Ladder
Because `ageru` / `kureru` / `morau` and their honorific counterparts (`sashiageru` / `kudasaru` / `itadaku`) encode social directionality and empathy, speakers omit subject/recipient nouns when the verb makes the roles clear. Crucially, `-te agemasu` is inappropriate when addressing a superior, and `yaru` is restricted to subordinates or pets/plants in informal contexts (sounding affectionate or rude depending on intonation).

Requests and permissions follow a strict politeness hierarchy that prevents learners from sounding abrupt or commanding:

| Form / Construction | Pragmatic Force & Register | Appropriateness Rule |
| :--- | :--- | :--- |
| **Plain Command (`-ro` / `-e`, `shiro`, `koi`)** | Strong, emphatic, rough command | **Blocked** in polite conversation; valid only in embedded/indirect quotes, sports cheering/coaching, or affectionate family/friend advice with `yo` |
| **`V(combining) + nasai`** | Instructional or parental command | Appropriate for exam instructions, manuals, and parents to children; **never** to superiors, and avoided with colleagues unless softened |
| **`V(te) + kudasai`** | Polite request, but **perceived as a command** | Appropriate for giving permission (`Haittemo ii desu ka` -> `Haitte kudasai`) or requesting what the speaker cannot do; **inappropriate to superiors** as a direct order |
| **`V(te) + kuremasu ka` / `moraemasu ka`** | Polite peer/neutral request | Suitable for colleagues and acquaintances |
| **`V(te) + kudasaimasu ka` / `kudasaimasen ka`** | Respectful request (elevating giver) | Appropriate for superiors, teachers, and formal requests |
| **`V(te) + itadakemasu ka` / `itadakemasen ka`** | Humble potential request | High-politeness request to superiors or strangers (`eki ni iku michi o oshiete itadakemasen ka`) |
| **`V(te) + kudasaimasen deshō ka` / `itadakemasen deshō ka`** | Maximum indirectness / deference | Business, academic, or formal high-stakes requests |
| **Permission Seeking (`yoroshii desu ka`) vs. Granting (`kekkō desu`)** | Formal evaluation and permission | Use `yoroshii desu ka` when seeking permission from a superior; use `kekkō desu` (preferred over `ii desu`) when granting permission to a superior |

---

## 4. Quotative Particles (`to`, `tte`, `to ka`) and Complementation Nuances

Both *Essential Japanese Grammar* and the usage-based chapters in `USAGE-~1.PDF` (alongside Haristiani, Istiqomah, & Koguchi, 2024, cited in the *Kanji Journey* review) highlight subtle syntactic, register, and epistemic boundaries around quotation and complementation.

### `to` vs. `tte` vs. `to ka`
Selecting between quotative particles depends on both syntactic embedding rules and conversational register, as `to`, `tte`, and `to ka` signal distinct degrees of formality, certainty, and speaker stance:

* **Standard Quotative `to`**: Marks both direct quotations (enclosed in `「...」`, where polite `desu/masu` forms are permitted) and indirect quotations (where predicates **must** be in plain form—dictionary, `nai`, `ta`, or plain command—and `da` is optionally dropped before `to`). With `to omou`, third-person subjects require the progressive (`-te iru`), while `-tai to omou` sounds more refined than bare `-tai` / `-tai desu` when stating one's future plan.
* **Colloquial `tte`**: Functions as an informal spoken equivalent of `to` for quotations (`Ikanai tte ittemasu yo`), often omitting the main reporting verb (`Ikanai tte`), and also replaces `wa` for emphatic informal topics (`Kanji o oboeru tte muzukashii desu ne`) or marks concessive clauses (`ta + tte`). *Essential Japanese Grammar* notes that `tte` is more commonly used in women's speech than men's speech, and Suzuki's analysis in `USAGE-~1.PDF` cautions that `tte` has a broader functional range than simply a colloquial variant of `to`.
* **Uncertain Quotation `to ka`**: Marks uncertain or approximate reported speech (`yameru to ka itte imashita`, `Hanako to ka iu onna no hito`), contrasting with definitive `to`.

### `to` vs. `koto` vs. `no` (Subordination, Foregrounding, and Epistemic Stance)
Using Moriyama's subordination criteria, `to` complement clauses are syntactically **less subordinate** than `koto` clauses: `to` clauses can embed modal expressions (`daroo`), can embed sentence-final particles (`yo`, `ne`) with non-factive verbs like `omou` (though not with semi-factives like `wakatte iru`), and can be pronominalized by `soo` (`Watashi mo soo omou`).

Pragmatically, `to` and `koto` encode opposite speaker stances:
* **`to` Foregrounds Subjective Stance**: Even with factive/semi-factive verbs (`wakatte iru`), choosing `to` over `koto` injects the speaker's strong subjective stance and foregrounds the clause as central to the argument (`Ressha ga konai to wakatte iru jikan...`), whereas `koto` backgrounds information as expected or distanced.
* **`no` (Internalized/Endorsed) vs. `koto` (Uninternalized/Distanced)**: McCawley's observation (cited by Shinzato) shows `no` is preferred for the speaker's own mental state or internalized knowledge, while `koto` is preferred for others' mental states or external facts not yet fully accepted by the speaker. Furthermore, *Essential Japanese Grammar* enforces a structural rule: `koto` (never `no`) must precede `da`/`desu` in nominalized predicates to avoid collision with the explanatory `no da` construction.

---

## 5. Spoken, Written, Expressive, and Epistemic Register Distinctions

To prevent learners from mixing written-only forms into casual speech—or raw spoken fragments into formal writing—the database must distinguish five cross-cutting register dimensions extracted from the sources.

### A. Territory of Information and Modal Mitigation (`garu`, `te-iru`, `tai`, `hoshii`)
Under Kamio's **Theory of Territory of Information** (analyzed by Johnson), direct propositions signal that information belongs exclusively to the speaker's territory. Because another person's internal desires (`-tai`, `hoshii`) and thoughts (`omou`) lie outside the speaker's direct perception:
* **First/Second Person**: `tai` and `hoshii` apply to the speaker (1st person) or addressee in questions (2nd person).
* **Third Person Out-Group**: Although textbooks teach `-ta-gatte-iru` and `omotte-iru` as sufficient, Johnson's corpus data show that **100% of out-group `tai` utterances (28/28)** and **97.4% of out-group `te-iru` utterances (76/78)** in natural conversation pair with **modal auxiliaries** (`mitai`, `sō da`, `rashii`, `-n-desu-tte`/`da-tte`). Uttering a bare form like `Sakai sensei wa nihon e kaeri-ta-gatte-iru` sounds like a public announcement or overly assertive in conversation.
* **Exceptions Where Bare Forms Are Natural**: (1) General tendencies (`Kodomo wa amai mono o tabetagaru`), (2) written reports/journals with neutral stance, and (3) family/in-group members (`Uchi no haha sa... omotte-iru kara`), where empathy bridges the territory gap. Also, `rainen` ("next year") clashes with present-state `ta-gatte-iru`, requiring quotation (`to itte iru`) instead.

### B. Subjectivity (*Juttei*), Intersubjectivity (*Dentatsu*), and Sentence-Final Particles
Japanese predicates follow a strict, irreversible morphological order from proposition to speaker subjectivity (`juttei`) to addressee-directed intersubjectivity (`dentatsu`), as in `[[[shibai ga hajimaru] ka] ne]` (never `*ne ka`). Horie and Shinzato classify Japanese sentence-final discourse modality particles into:
* **Speaker-Oriented Particles**: `yo`, `ze`, `zo`, `sa` (asserting speaker stance; `ze`/`zo` are rough/masculine).
* **Hearer-Oriented Particles**: `ne`, `na` (soliciting confirmation, collaboration, and listener back-channeling *aizuchi*).
* **Joint Turn-Construction Endings**: Hayashi demonstrates that co-participants finish each other's utterances with `yo ne`, `mon ne`, or `jan(ai)` to build shared perspective/alliance, with bare predicates (no `yo`/`mon`) to display empathetic understanding of another's private experience, and with `yo` (without `ne`) when co-explaining to a third party.
* **Evidentials as Politeness Mitigators**: `yō da`/`yō desu`, `rashii`, and `sō da` are polysemous between evidential inference and pragmatic softening (`Jikoku ni natta yō desu` to adjourn a meeting politely even after checking one's watch).

### C. Spoken vs. Written Syntax, Connectives, and Allative Particles
* **Word Order, Clefts, and Pseudo-Oral Media**: Canonical written Japanese is strictly predicate-final (**SOV**), whereas spoken conversation permits post-predicate increments (`iku no, nihon e, rainen, atashi`) and uses `-no wa` topic clauses as prospective indexicals for multiunit turns—often embedding `jan`/`janai` and omitting the prescriptive final `no da` required in writing. Johnson also identifies **pseudo-oral** digital communication (such as casual e-mails), which employs spoken-like structures rather than formal letter-writing conventions.
* **Causal Connectives (`kara` vs. `node`)**: Plain form + `kara` sounds subjective, insistent, or emotional when paired with a polite main clause; polite form + `kara` is polite (slightly subjective). Plain + `node` is neutral/objective, while polite + `node` is **very polite**. Unlike `kara`, `node` cannot follow `darō`/`deshō`.
* **Adjectival Conjecture (`darō` vs. `deshō`)**: *Essential Japanese Grammar* notes that plain `darō` does not directly follow adjectives, whereas polite `deshō` can follow adjectives in predicate position across tenses and polarities (`takai deshō`, `takaku nakatta deshō`).
* **Allative Particles (`ni` vs. `e` / `e-no` / `e-to`)**: Kabata's corpus study refutes textbook claims that `ni` and `e` are freely interchangeable. Spoken (`1:8`) and written (`1:5`) corpora overwhelmingly prefer `ni` for spatial goals. In speech, `e` is largely confined to `iku` (46%) and locative demonstratives/interrogatives (`soko`, `doko`, 43%). By contrast, `e-no` (34% of written `e`) and `e-to` (142 written tokens, marking abstract/metaphorical goals) are **written-register** markers.
* **Formal/Written vs. Informal/Slang/Archaic Forms**: *Essential Japanese Grammar* explicitly separates:
  * *Written / Formal*: `de aru` (written linking verb), `o motte` (formal "by means of"), `nazenara(ba)` / `shikashi` / `shitagatte` (written/formal speech), `neba naranai` / `zaru o enai` (archaic/formal obligation).
  * *Informal / Slang / Expressive*: `chō-` + adjective (`chō-rakkī`, young people's slang), `chōdai` (informal `kudasai`, formal only with `suru`), `datte` (informal `demo`), `-n` for `-nai` (`ikan yo`, informal/dialectal), `n da mon/mono` (casual expressive ending), `jan`/`janai` (expressive foregrounding or textual anaphora), and internal expressive sentences (Iwasaki: `a!` for acute vs. `(w)aa` for prolonged; clipped adjectives `aita!`, `atsu!`, male `ite`, which block `*a! ureshi!`, past tense, experiencer `*a! boku ga itai!`, and `ga` in `a! kono mushi __ shinderu`).

---

## 6. Regional Variation and Dynamic Variant Choice

Shigeko Okamoto's conversational corpus study of Osaka ("OD") and Yamaguchi ("YD") speakers demonstrates that Japanese speakers do not switch cleanly between discrete dialects; instead, they exercise **variant choice** across phonology, morphology, and lexicon within the same conversation and even the same sentence. Across her data, Standard Japanese ("SJ") token usage scaled directly with social distance and formality—rising from 5–12% with close friends and mothers to 62–85% with teachers/superiors and 96% with department-store customers.

Crucially, Okamoto notes that overusing Standard Japanese in informal regional settings can index coldness or aloofness, while regional variants index familiarity, spontaneity, or local identity. For a standard JLPT-aligned learning game, however, regional variants must be **quarantined from N5–N4 standard production** and tagged explicitly as regional/dialectal so beginners do not accidentally mix them into polite Standard Japanese:

| Variable Type | Osaka ("OD") Variant | Yamaguchi ("YD") Variant | Standard Japanese ("SJ") Equivalent |
| :--- | :--- | :--- | :--- |
| **Copula & Conjecture** | `AN/N-ya`, `-yaro(o)`, `yan` | `AN/N-ya` / `ja` | `da`, `darō`, `janai` |
| **Negation & Aspect** | `V-hen` / `V-n`, `V-toru`, `V-oote/oota` | `V-n` (`sen`), `V-chor(u)`, `V-oote/oota` | `V-nai`, `V-teru`, `V-tte/tta` |
| **Honorific / Quotative** | `V-haru`, `S-te` | — | `V-reru` / `o-V-ni naru`, `S-tte` |
| **Interactional Particles** | `de`, `n`, `ne(n)`, `na(a)` | `i` (emphasis) | `yo`, `no`, `no(yo)/n da`, `ne(e)` |
| **Lexical & Conjunctions** | `akan`, `honma`, `shindoi`, `ee`, `hona`, `soya kara`, `soya kedo` | `ee`, `hetara`, `honde`/`hode`, `(he)jakedo`, `(he)yakara` | `ikenai`, `hontō`, `tsukareta`, `ii`, `sore ja`, `dakara`, `demo`/`dakedo` |

---

## 7. Situational Contexts Aligned to UNESCO/CEFR (A1–C2) and JLPT (N5–N1)

Lidiia Anistratenko's higher-education study and The Japan Foundation's official test specifications provide a structured progression of **situational contexts** and **communicative competencies** across UNESCO's CEFR (A1–C2), JFT-Basic (A1–A2), and JLPT (N5–N1). Anistratenko notes that only roughly 5% of learners worldwide reach C1–C2, while authentic media—videos and anime (40%), newspapers such as *Asahi*, *Yomiuri*, and *Mainichi* (35%), and books/manga (25%)—drive higher-tier reading and listening competence.

| CEFR / UNESCO Tier | Approximate JLPT / JFT-Basic Alignment | Kanji & Linguistic Scope | Required Situational Contexts & Communicative Domains |
| :--- | :--- | :--- | :--- |
| **A1 (Beginner)** | **JLPT N5 / JFT-Basic A1** | ~50–150 kanji (numbers, days, months); `kore wa ~ desu`, `watashi wa ~ desu`, `~ wa doko desu ka`, `~ ga hoshii desu`, `~ onegaishimasu`, `~ temo ii desu ka` | **Greetings & introductions**, **self-presentation**, **family & friends**, **asking for directions**, **ordering in a café or restaurant**, **apologies & thanks** (`sumimasen` / `arigatō gozaimasu`), **weather & seasons**, **hobbies & free time** |
| **A2 (Elementary)** | **JLPT N4 / JFT-Basic A2 (A2.1–A2.2)** | ~300–400 kanji; parts of speech, SOV word order, present/past/future tenses, permission/prohibition modals, polite expressions (*teineigo*) | **Shops & shopping**, **public transport** (stations, buses, platform directions), **at a hotel or airport**, **everyday work/life communication** (JFT-Basic target), **simple university conversations**, **requests & invitations** |
| **B1 (Intermediate)** | **JLPT N3** | ~600–800 kanji; short texts, simple paragraphs, simple modal & conditional constructions, narrative events | **University & campus life** (library, classes, study-abroad discussions), **workplace peer/supervisor interactions**, **narrating personal experiences**, **recognizing spoken vs. written register shifts** |
| **B2 (Upper Intermediate)** | **JLPT N2** | ~1,200–1,500 kanji; newspaper texts, essays, discussions, complex modals/conditionals, cause-and-consequence | **Workplace meetings & reports**, **customer-service & business etiquette** (*sonkeigo* / *kenjougo* / *teichōgo*), **news & media** (*NHK*, *Asahi*/*Yomiuri*/*Mainichi*), **pragmatic modal mitigation** (Kamio's Territory of Information) |
| **C1–C2 (Advanced / Fluent)** | **JLPT N1** | ~2,000–3,000+ kanji; specialized academic texts, reports, translation, subtle register/style adaptation | **Academic writing & research**, **formal speeches & ceremonies** (`o motte`, `de aru`), **literary/archaic forms** (`neba naranai`, `zaru o enai`), **sociolinguistic variation** (recognizing regional variants and emergent `o-V-suru` Use 3) |

---

## 8. Database `context/register` Tagging Schema and Pipeline Guardrails

To operationalize these linguistic findings in a relational database (SQLite/PostgreSQL), every lexical item, grammar pattern, and curated example sentence should carry a structured **`context_register_profile`** (stored either as normalized columns or a validated JSON object with indexed enum fields).

### Recommended `context_register_profile` Schema

| Field Name | Allowed Enum Values | Linguistic Purpose & Pipeline Rule |
| :--- | :--- | :--- |
| `politeness_tier` | `plain_casual`, `polite_teineigo`, `respectful_sonkeigo`, `humble_kenjougo`, `courteous_teichougo`, `refined_bikago` | Separates `da` from `desu/masu` and prevents learners from using `sonkeigo` on themselves or `te agemasu` / `te kudasai` toward superiors. |
| `social_dyad` | `in_group_uchi`, `out_group_soto`, `superior_to_subordinate`, `subordinate_to_superior`, `service_to_client`, `pet_or_child_affectionate`, `neutral_public` | Enforces *uchi/soto* boundaries (e.g., blocking `ukagau` for family, blocking bare 3rd-person `garu`/`te-iru` for out-group referents, gating `kimi` and `nasai`). |
| `speech_act_force` | `declarative_neutral`, `plain_command`, `instructional_nasai`, `polite_command_kudasai`, `deferential_request`, `permission_seeking`, `permission_granting` | Programmatically enforces the request/permission ladder (e.g., matching `yoroshii desu ka` / `kekkō desu` / `itadakemasen ka` to superior dyads). |
| `modality_scope` | `direct_speaker_territory`, `modalized_indirect`, `evidential_mitigated`, `expressive_egocentric`, `soliloquy_mental` | Enforces Kamio's Territory of Information: requires `mitai`/`sō`/`rashii`/`tte` on out-group mental/desiderative states in conversation. |
| `medium_register` | `spoken_conversational`, `spoken_formal`, `written_neutral`, `written_academic_literary`, `pseudo_oral_digital` | Quarantines `de aru`, `e-to`, `e-no`, `o motte`, `neba naranai` from casual speech, and keeps post-predicate inversions, clipped adjectives, and `tte` out of formal writing. |
| `dialect_region` | `standard_sj`, `osaka_kansai`, `yamaguchi`, `archaic_classical`, `youth_slang` | Excludes non-standard variants (`-ya`, `-hen`, `-choru`, `chō-`, `-n`) from N5–N4 standard pools while allowing explicit N2–N1 recognition modules. |
| `speaker_profile` | `gender_neutral`, `masculine_rough`, `feminine_leaning`, `childlike_expressive` | Flags `ore` (`masculine_rough`), `boku` (`masculine_neutral`), `ze`/`zo`, `tte` (`feminine_leaning`), and `n da mon` so learners do not adopt marked styles unwittingly. |
| `benefactivity_class` | `benefactive_valid`, `counter_benefactive_blocked`, `hyperpolite_emergent_use3` | Blocks counter-benefactive verbs from `o-V(stem)-suru` generation and tags Use 3 service-encounter forms for N2–N1 awareness only. |
| `situational_domain` | `greetings_intro`, `cafe_restaurant`, `shopping_retail`, `transport_directions`, `hotel_airport`, `university_campus`, `workplace_business`, `home_family`, `news_media`, `abstract_academic` | Aligns encounters with UNESCO/CEFR A1–C2 and JLPT N5–N1 thematic progressions. |

### Deterministic Pipeline & Runtime Guardrails
Once candidate sentences and lexical entries are tagged with `context_register_profile`, the ingestion pipeline and game engine should enforce four automated checks to prevent unnatural or overly casual Japanese:

1. **Beginner (N5–N4 / A1–A2) Isolation Gate**: Automatically reject any candidate sentence from Jisho/Tatoeba if `dialect_region != 'standard_sj'`, `medium_register == 'written_academic_literary'`, or `politeness_tier` mixes plain casual contractions (`cha`, `ja`, `tte`, `n`) into polite dialogue prompts without explicit register labeling.
2. **Out-Group Territory Validator**: During sentence validation, if a sentence contains a 3rd-person out-group subject (`Sensei`, `Buchō`, `Name-san`) with `-tai`, `hoshii`, `-garu`, or `omotte iru` and `medium_register == 'spoken_conversational'`, require a `modality_scope` of `modalized_indirect` (containing `mitai`, `sō`, `rashii`, or `tte`).
3. **Dyad-Aware Prompt Locking**: In interactive dialogue encounters, match the NPC's `social_dyad` (e.g., `university_campus` professor vs. `cafe_restaurant` clerk vs. `home_family` peer) against the allowed `politeness_tier` and `speech_act_force`. If a player selects `te kudasai`, `te agemasu`, `anata`, or `ore` in a `subordinate_to_superior` or `service_to_client` encounter, trigger non-punitive diagnostic feedback explaining the *uchi/soto* or command-force mismatch and prompting a shift to `te itadakemasen ka`, `sashiageru`, `Name-san`, or `watashi`.
4. **Quotative & Clause Integrity Check**: Validate that indirect `to` clauses contain plain-form predicates (flagging `desu`/`masu` as `direct_quote_only`), enforce `koto` rather than `no` before `da`/`desu` in nominalized predicates, and pair `shika` or `interrogative + mo` with negative predicates.
