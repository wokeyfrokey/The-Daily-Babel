# 10 — The Daily Babel: Newsroom Cast & Reader Grading Copy Specification (v5.0.0)

> **Scope:** Defines the 6 standing newsroom roles of **The Daily Babel** (`NewsroomRole`), their concise dashboard desk copy, and the non-punitive **Reader Grading** reaction templates used in the `DistributionGradingRoute` finale.
> **Design Rule:** Keep copy crisp and repeatable across endless editions—never interrupt gameplay with multi-paragraph mentor lectures.

---

## 1. The 6-Character Newsroom Masthead (`NewsroomRole`)

Each minigame maps to an authentic newspaper production desk. While the underlying vocabulary, kanji, and grammar targets change with every edition, the six desks remain consistent across all **N5–N1** issues.

| `NewsroomRole` | Title | Minigame | Core Pedagogical Focus | Dashboard Desk Description (Concise) |
| :--- | :--- | :--- | :--- | :--- |
| `NEWS_LIBRARIAN` | **The News Librarian** | *Morning Clipping Strip* | SM-2 Active Recall + Audio | *"Pulls returning clippings from the archive. Listen and lock in yesterday's words."* |
| `COMPOSITOR` | **The Compositor** | *Headline Press* | Syntactic Chunking (`Topic → Body → Ending`) | *"Sets the lead type. Snap the headline chunks into order before press time."* |
| `GALLEY_PROOFREADER` | **The Galley Proofreader** | *Kanji Magnifier* | Contextual *Onyomi*/*Kunyomi* Reading | *"Checks fresh proof sheets with a loupe. Focus the blurred kanji to its true reading."* |
| `COPY_EDITOR` | **The Copy Editor** | *Fact-Checker's Red Pen* | Focus-on-Form & Attachment Repair | *"Spots grammar slips in junior drafts. Tap the red mark to fix the broken link."* |
| `BEAT_REPORTER` | **The Beat Reporter** | *Quote vs. Column* | Written vs. Spoken Register | *"Separates street interviews from formal print copy. Sort each strip by voice."* |
| `MANAGING_EDITOR` | **The Managing Editor** | *Reference Linker* | Anaphora & Omitted-Subject Tracking | *"Checks story continuity. Link the highlighted clue back to who or what it means."* |

---

## 2. Diegetic Distribution & Reader Grading (`DistributionGradingRoute`)

Triggered automatically when an edition reaches `100%` completion:

### 2.1 "Going to Press" Sequence
1. **Visual Cue:** Edition masthead + `scene_badge_id` locks into a front-page preview.
2. **Motion:** `MonolithMotion.stampSlam` stamps **`PUBLISHED` (`発行済`)** in `stampGreen` (`#2E6F40`) and sets `edition_progress.is_distributed = 1`.

### 2.2 Reader Grading Tiers (Non-Punitive)
Computed from `SrsTelemetryRepository.getEditionGradingSummary(editionId)` using `firstTrySuccess` and `usedHint` counts (never punitive hearts or fail states):

| Grade Band | Criteria (Edition Scope) | Reader Reaction Headline | Managing Editor Wrap-Up Note |
| :--- | :--- | :--- | :--- |
| **Front-Page Edition** | `firstTryAccuracy >= 0.85` and `hintCount == 0` | *"Clean print—readers flew through this issue."* | *"Every desk held together cleanly. Next edition is ready on the rack."* |
| **Solid Press Run** | `firstTryAccuracy >= 0.65` | *"Good circulation—a few ink smudges along the way."* | *"Most columns landed smoothly. Check the flagged notes below before tomorrow's issue."* |
| **Rough Draft Edition** | `firstTryAccuracy < 0.65` or high hint usage | *"Readers paused on a few tricky lines."* | *"No rush—every slip is already queued in THE RIP so it sticks next time."* |

### 2.3 Mistake Recap Cards (Grouped by `error_category`)
Each non-empty `error_category` in that edition renders a single compact `MonolithCard` citing the specific desk and a 1-tap action:

* **`hiraganization`** (*Galley Proofreader*): *"Kanji reading slips (`N` items)"* → **Practice in THE RIP**
* **`stroke_order`** (*Galley Proofreader*): *"Stroke order stumbles (`N` items)"* → **Open Stroke Drawer**
* **`attachment`** (*Copy Editor / Compositor*): *"Grammar & particle links (`N` items)"* → **Review Pattern**
* **`register`** (*Beat Reporter*): *"Spoken vs. print register (`N` items)"* → **Replay Desk**
