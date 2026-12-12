# 09 — Modularity & Extensibility Specification (v5.0.0 — Hub-and-Spoke Newsroom)

> **Instructions for AI Coding Agent:**
> Enforce these modularity boundaries strictly across `shared/`, `clients/android-app/`, `laboratory/`, and `verifier/`. The codebase follows the **Open-Closed Principle**: adding a new newspaper minigame, a new JLPT tier, a new SM-2/FSRS algorithm, or a new platform client (iOS/Web) must be done by **adding new modules/files**, never by rewriting core orchestrators.
>
> **v5.0.0 Delta:** Replaces the single scrolling `LazyColumn` block dispatcher with a **Hub-and-Spoke Navigation** plugin host (`EditionDashboard` → `MinigamePageRoute` → `DistributionGrading`), registers the v5.0.0 payload-integrity `CurationGate` checks in `laboratory/`, and activates `ENABLE_ANAPHORA_MINIGAME`.

---

## 1. Strict Dependency Direction & Feature Isolation

All code must obey a **unidirectional dependency graph**. Circular dependencies and cross-feature imports are strictly forbidden.

```text
clients/android-app (UI Screens & Nav)
        │
        ▼  (observes StateFlow / calls UseCases)
shared/domain (Pure Kotlin Interfaces, Models, & Engines)
        ▲
        │  (implements Repository interfaces)
shared/data (SQLDelight Queries, DataStore, Platform Actuals)
```

### Hard Isolation Rules
1. **Zero Cross-Loop UI Imports:** The three core UI loops—`ui/kana/`, `ui/therip/`, and `ui/newspaper/`—must **never** import composables, ViewModels, or state classes from one another.
   * *How they communicate:* Exclusively through shared repositories in `shared/` (e.g., missing a kanji in `ui/newspaper/` writes to `player_srs_state` and `player_mistake_logs`, which `ui/therip/` observes via `Flow`) and top-level navigation routes (e.g., `DistributionGradingRoute` deep-linking to `TheRipRoute`).
2. **UI Never Touches SQLDelight Directly:** Composables and ViewModels in `clients/android-app/` must never import generated SQLDelight queries. They must call Repository interfaces exposed by `shared/domain/`.
3. **Platform Isolation:** `shared/src/commonMain/` must never import `android.*`, `java.*`, or `androidx.*`. All platform capabilities (`SpeechEngine`, `DatabaseDriverFactory`) must be accessed strictly through `expect/actual` or Koin-injected interfaces.

---

## 2. Hub-and-Spoke Newspaper Minigame Plugin Architecture

In v5.0.0, `EditionDashboardScreen` displays the 6 **Daily Babel** newsroom desks as cards. Tapping **Play** on any card navigates to a self-contained full-screen `MinigamePageRoute(editionId, blockId)`. Neither `EditionDashboardScreen` nor `MinigamePageRoute` may contain giant `when (minigameType)` blocks with hardcoded UI logic.

### 2.1 Polymorphic Data Contract (`shared/domain/models/`)
Use `kotlinx.serialization` sealed interfaces paired with `NewsroomRole` metadata so new minigames can be added without modifying the database schema:

```kotlin
@Serializable
enum class NewsroomRole {
    NEWS_LIBRARIAN,
    COMPOSITOR,
    GALLEY_PROOFREADER,
    COPY_EDITOR,
    BEAT_REPORTER,
    MANAGING_EDITOR
}

@Serializable
sealed interface MinigamePayload {
    val role: NewsroomRole

    @Serializable @SerialName("morning_clipping")
    data class MorningClipping(...) : MinigamePayload

    @Serializable @SerialName("headline_press")
    data class HeadlinePress(...) : MinigamePayload

    @Serializable @SerialName("kanji_magnifier")
    data class KanjiMagnifier(...) : MinigamePayload

    @Serializable @SerialName("red_pen")
    data class RedPen(...) : MinigamePayload

    @Serializable @SerialName("quote_vs_column")
    data class QuoteVsColumn(...) : MinigamePayload

    @Serializable @SerialName("anaphora")
    data class ReferenceLinker(...) : MinigamePayload

    // Adding a 7th minigame (e.g., RadioBroadcast) only requires adding one new @Serializable subclass here.
}
```

### 2.2 Full-Screen Minigame Renderers (`clients/android-app/ui/newspaper/minigames/`)
Each minigame lives in its own isolated file (e.g., `HeadlinePressPage.kt`, `RedPenPage.kt`) and implements a uniform callback contract:

```kotlin
typealias OnBlockCompleted = (result: SrsReviewResult) -> Unit
```

The `MinigamePageRoute` hosts a lightweight `MinigameHost(block, onHintRequested, onCompleted)` dispatcher that:
1. Renders the shared top bar (back button, `NewsroomRole` badge, and `?` Zero-English Hint Drawer button).
2. Delegates the full-viewport body to the matching plugin composable.
3. Saves `edition_progress` (`0%–100%`) and `player_mistake_logs` (with `edition_id` and `block_id`) centrally upon `onCompleted`.
4. Pops back to `EditionDashboardScreen`—or transitions directly to `DistributionGradingRoute` when `percent_complete == 100`.

---

## 3. Swappable Domain Engines (Interface + Koin DI)

Never hardcode concrete engine classes inside ViewModels. Define clean interfaces in `shared/domain/` and bind implementations in Koin so engines can be swapped in **one line of code**:

| Engine Interface (`shared/domain/`) | Default Implementation | Future Swap Example (Zero UI Changes) |
| :--- | :--- | :--- |
| `interface SrsScheduler` | `DualTrackSm2Engine` | Swap to **FSRS (Free Spaced Repetition Scheduler)** later. |
| `interface GrammarValidator` | `MorphophonemicValidator` | Add N2/N1 pragmatic & *keigo* rule modules. |
| `interface StrokeValidator` | `CircleDragValidator` | Swap or add a freehand vector matcher for Stage 3 Blind Mastery. |
| `interface SpeechEngine` | `AndroidSpeechEngine` (TTS) | Swap to bundled Opus audio clips, iOS `AVSpeechSynthesizer`, or Web Speech API. |

### Koin Module Separation
Split Koin dependency injection into focused modules so features can be tested or replaced independently:
* `sharedCoreModule` (Database driver, JSON serializer, Clock/DateTime)
* `sharedEngineModule` (`SrsScheduler`, `GrammarValidator`, `StrokeValidator`)
* `androidPlatformModule` (`AndroidSpeechEngine`, `multiplatform-settings`)
* `androidFeatureModules` (`kanaModule`, `theRipModule`, `newspaperModule`)

---

## 4. Modular Python Pipeline (`laboratory/` & `verifier/`)

To make scaling from N5 to N1 effortless, `laboratory/` uses a **Composable Gate Pipeline** pattern rather than one monolithic script.

### 4.1 Pluggable Curation & Payload Integrity Gates (`laboratory/src/validators/`)
Every linguistic and payload-integrity validation rule must inherit from a common base interface:

```python
class CurationGate(Protocol):
    name: str
    def evaluate(self, sentence: CandidateSentence, tier: str) -> GateResult: ...
```

* Register linguistic gates in ordered lists per JLPT tier (`N5_GATES`, `N4_GATES`, `N3_N1_GATES`).
* **v5.0.0 Payload Integrity Gates:** Register deterministic payload validators alongside the linguistic gates so malformed minigame payloads fail before `japanese_news.db` is compiled:
  * `MorningClippingTokenGate` (rejects punctuation and bare-particle splits)
  * `HeadlinePredicateIntegrityGate` (rejects mid-word predicate splits; requires `SyntacticRole` tags)
  * `KanjiMagnifierContextGate` (requires non-empty `contextSentence` and mora-matched distractors)
  * `RedPenMutationGate` (asserts `mutatedToken != correctToken`)
  * `QuoteRegisterGate` (enforces written plain-form vs. spoken modal/polite contrast)
  * `AnaphoraNonTautologyGate` (asserts `targetSpan != antecedentSpan` with preceding context)
* Adding a new linguistic or payload check requires only writing one new class and appending it to the tier's gate list.

### 4.2 Decoupled Parsers
Keep `jmdict_parser.py`, `kanjidic_parser.py`, and `kanjivg_parser.py` completely independent of each other—each reads from `laboratory/raw_data/` and outputs normalized intermediate JSON/SQLite staging tables.

---

## 5. UI Modularity & Feature Flags

1. **Primitives vs. Features:**
   * `ui/components/primitives/` (`MonolithCard`, `MonolithButton`, `MonolithWordTile`, `MonolithBadge`, `MonolithDivider`) must be **100% stateless** and know nothing about Japanese grammar or SM-2.
   * `ui/components/` (`FuriganaRubyText`, `WordAnatomySheet`, `CircleDragCanvas`) are **domain-aware reusable widgets** shared across the 3 loops.
2. **Centralized Feature Flags (`shared/domain/config/FeatureFlags.kt`):**
   Wrap experimental or post-MVP features behind simple boolean flags so unfinished work never breaks the playable MVP:
   ```kotlin
   object FeatureFlags {
       const val ENABLE_N3_TO_N1_TIERS = false
       const val ENABLE_ANAPHORA_MINIGAME = true   // Active in v5.0.0 (Managing Editor desk)
       const val ENABLE_DISTRIBUTION_GRADING = true // Active in v5.0.0 (100% finale recap)
       const val ENABLE_RADIO_AUDIO_BLOCK = false
       const val ENABLE_TELEMETRY_CSV_EXPORT = true
   }
   ```
