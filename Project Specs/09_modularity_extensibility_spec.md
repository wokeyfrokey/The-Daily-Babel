# 09 — Modularity & Extensibility Specification (Project Monolith)

> **Instructions for AI Coding Agent (DeepSeek):**
> Enforce these modularity boundaries strictly across `shared/`, `clients/android-app/`, `laboratory/`, and `verifier/`. The codebase must follow the **Open-Closed Principle**: adding a new newspaper minigame, a new JLPT tier, a new SM-2/FSRS algorithm, or a new platform client (iOS/Web) must be done by **adding new modules/files**, never by rewriting core orchestrators.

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
   * *How they communicate:* Exclusively through shared repositories in `shared/` (e.g., missing a kanji in `ui/newspaper/` writes to `player_srs_state`, which `ui/therip/` observes via `Flow`) and top-level navigation routes.
2. **UI Never Touches SQLDelight Directly:** Composables and ViewModels in `clients/android-app/` must never import generated SQLDelight queries. They must call Repository interfaces exposed by `shared/domain/`.
3. **Platform Isolation:** `shared/src/commonMain/` must never import `android.*`, `java.*`, or `androidx.*`. All platform capabilities (`SpeechEngine`, `DatabaseDriverFactory`) must be accessed strictly through `expect/actual` or Koin-injected interfaces.

---

## 2. Plugin-Style Newspaper Minigame Architecture

The scrollable **Daily Newspaper** (`LazyColumn`) must **never** contain giant `when (minigameType)` blocks with hardcoded UI logic for every game. Instead, every minigame is a self-contained **plugin** backed by polymorphic serialization.

### 2.1 Polymorphic Data Contract (`shared/domain/models/`)
Use `kotlinx.serialization` sealed interfaces so new minigames can be added without modifying the database schema:

```kotlin
@Serializable
sealed interface MinigamePayload {
    @Serializable @SerialName("headline_press")
    data class HeadlinePress(val tiles: List<WordTile>, val targetSlotIndex: Int) : MinigamePayload

    @Serializable @SerialName("kanji_magnifier")
    data class KanjiMagnifier(val targetSpan: TextSpan, val distractors: List<String>) : MinigamePayload

    @Serializable @SerialName("red_pen")
    data class RedPen(val errorSpan: TextSpan, val options: List<String>, val ruleId: String) : MinigamePayload

    // Adding a 7th minigame (e.g., RadioBroadcast) only requires adding one new @Serializable subclass here.
}
```

### 2.2 Self-Contained Minigame Renderers (`clients/android-app/ui/newspaper/minigames/`)
Each minigame lives in its own isolated file (e.g., `HeadlinePressBlock.kt`, `RedPenBlock.kt`) and implements a uniform callback contract:

```kotlin
typealias OnBlockCompleted = (result: SrsReviewResult) -> Unit
```

The parent `NewspaperEditionScreen` simply iterates over `edition.blocks`, passes each block to a lightweight `MinigameHost(block, onCompleted)` dispatcher, and handles auto-saving `edition_progress` (`0%–100%`) centrally.

---

## 3. Swappable Domain Engines (Interface + Koin DI)

Never hardcode concrete engine classes inside ViewModels. Define clean interfaces in `shared/domain/` and bind implementations in Koin so you can upgrade or swap engines in **one line of code** later:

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

To make scaling from N5 to N1 effortless, `laboratory/` must use a **Composable Gate Pipeline** pattern rather than one monolithic script.

### 4.1 Pluggable Curation Gates (`laboratory/src/validators/`)
Every linguistic validation rule must inherit from a common base interface:

```python
class CurationGate(Protocol):
    name: str
    def evaluate(self, sentence: CandidateSentence, tier: str) -> GateResult: ...
```

* Register gates in an ordered list per JLPT tier (`N5_GATES`, `N4_GATES`, `N3_N1_GATES`).
* Adding a new linguistic check (e.g., an N2 *keigo* benefactivity gate or a new dialect filter) requires only writing one new class and appending it to the tier's gate list.

### 4.2 Decoupled Parsers
Keep `jmdict_parser.py`, `kanjidic_parser.py`, and `kanjivg_parser.py` completely independent of each other—each reads from `laboratory/raw_data/` and outputs normalized intermediate JSON/SQLite staging tables.

---

## 5. UI Modularity & Feature Flags

1. **Primitives vs. Features:**
   * `ui/components/primitives/` (`MonolithCard`, `MonolithButton`, `MonolithWordTile`) must be **100% stateless** and know nothing about Japanese grammar or SM-2.
   * `ui/components/` (`FuriganaRubyText`, `WordAnatomySheet`, `CircleDragCanvas`) are **domain-aware reusable widgets** shared across the 3 loops.
2. **Centralized Feature Flags (`shared/domain/config/FeatureFlags.kt`):**
   Wrap experimental or post-MVP features behind simple boolean flags so unfinished work never breaks the playable MVP:
   ```kotlin
   object FeatureFlags {
       const val ENABLE_N3_TO_N1_TIERS = false
       const val ENABLE_ANAPHORA_MINIGAME = false
       const val ENABLE_RADIO_AUDIO_BLOCK = false
       const val ENABLE_TELEMETRY_CSV_EXPORT = true
   }
   ```

---

## 6. Agent Modularity Self-Audit Checklist

Before finalizing any new feature or pull request, the agent must verify:
* [ ] **Single Responsibility:** No file exceeds ~300 lines; large screens are split into stateless sub-composables.
* [ ] **Zero Cross-Loop Imports:** `ui/kana/`, `ui/therip/`, and `ui/newspaper/` do not import each other.
* [ ] **Interface-First Engines:** ViewModels depend on `SrsScheduler`, `GrammarValidator`, and `SpeechEngine` interfaces via Koin, never concrete classes.
* [ ] **Polymorphic Minigames:** New newspaper activities are added as `@Serializable` `MinigamePayload` subclasses with isolated renderer files.
* [ ] **Tokenized Styling:** All new UI components consume `MonolithTheme` tokens and `ui/components/primitives/`.