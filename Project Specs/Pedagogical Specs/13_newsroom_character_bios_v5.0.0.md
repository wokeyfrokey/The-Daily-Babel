# 13 — The Daily Babel: Character Bios & Silly Newsroom Lore (v5.0.0)

> **Scope:** Companion character bible assigning the six **Daily Babel** cast members (**Luis, Remy, Aaron, Zack, Joshua, Alphonse**) to the six `NewsroomRole` desks defined in `10_newsroom_cast_and_copy_spec_v5.0.0.md`.
> **Tone Rule:** Keep in-app dialogue ultra-short (1-line desk quips or stamp reactions) so replay across endless editions stays breezy and never turns into lecture walls.

---

## 1. Cast Roster & Desk Assignments

| # | Character | `NewsroomRole` | Desk Title | Minigame |
| :--- | :--- | :--- | :--- | :--- |
| 1 | **Luis** | `NEWS_LIBRARIAN` | **The News Librarian** | *Morning Clipping Strip* |
| 2 | **Remy** | `COMPOSITOR` | **The Compositor** | *Headline Press* |
| 3 | **Aaron** | `GALLEY_PROOFREADER` | **The Galley Proofreader** | *Kanji Magnifier* |
| 4 | **Zack** | `COPY_EDITOR` | **The Copy Editor** | *Fact-Checker's Red Pen* |
| 5 | **Joshua** | `BEAT_REPORTER` | **The Beat Reporter** | *Quote vs. Column* |
| 6 | **Alphonse** | `MANAGING_EDITOR` | **The Managing Editor** | *Reference Linker* (+ Distribution Finale) |

---

## 2. Character Profiles & Silly Desk Quirks

### 1. Luis — The News Librarian (`NEWS_LIBRARIAN`)
* **Minigame:** *Morning Clipping Strip* (SM-2 Active Recall + Audio)
* **Vibe:** Organized chaos in a knit cardigan. Runs the newspaper's "morgue" (back-issue archive) and somehow remembers every word from three editions ago, even while his glasses are pushed up on his own forehead.
* **Silly Details:**
  * Carries a slightly battered portable tape player for audio clippings.
  * Sorts paperclips by color and sticks tiny flagged tabs on due SM-2 cutouts.
  * **Short Quips:**
    * *Start:* *"Found yesterday's clippings—give 'em a quick listen."*
    * *Clean recall:* *"Still sharp. Back in the clean folder."*
    * *Missed:* *"No worries, I'll keep this one near the top of the pile."*

---

### 2. Remy — The Compositor (`COMPOSITOR`)
* **Minigame:** *Headline Press* (Syntactic Chunk Assembly)
* **Vibe:** Sleeves rolled up, ink-smudged apron, brass composing stick in hand. Treats Japanese word order (`Topic は → Body → Ending 。`) like physical rhythm—if a tile doesn't click into its socket, he feels it in his teeth.
* **Silly Details:**
  * Taps his composing stick on the metal tray like a metronome while you're deciding where a tile goes.
  * Refuses to lock the chase if a headline feels "wobbly."
  * **Short Quips:**
    * *Start:* *"Lead's hot. Snap the headline into place."*
    * *Socket snap (`socketSnap`):* *"Clean click. That'll print."*
    * *Bounce-back (`errorReject`):* *"Wrong slot—feel the rhythm and try again."*

---

### 3. Aaron — The Galley Proofreader (`GALLEY_PROOFREADER`)
* **Minigame:** *Kanji Magnifier* (Contextual *Onyomi*/*Kunyomi* Reading)
* **Vibe:** Quiet, meticulous, jeweler's loupe clipped permanently over one eye. Squints at smudged proof sheets until the exact contextual reading snaps the blurred *jukugo* into crisp focus.
* **Silly Details:**
  * Drinks lukewarm black tea and mutters *"hm, smudged"* whenever a compound is out of focus.
  * Celebrates a perfect lock-in with a single, deeply satisfied nod.
  * **Short Quips:**
    * *Start:* *"Type's blurry here. Lock in the right reading."*
    * *Focused:* *"Crystal clear. Onto the next galley."*
    * *Hint used (`あ` / `?`):* *"Used the margin notes—still counts for the proof."*

---

### 4. Zack — The Copy Editor (`COPY_EDITOR`)
* **Minigame:** *Fact-Checker's Red Pen* (Morphology & Attachment Repair)
* **Vibe:** Sharp-eyed, brisk, perpetually armed with his `#C62828` red grease pen. Zero tolerance for broken particle attachments or bad verb stems, yet genuinely stoked when you spot a sneaky junior-reporter typo.
* **Silly Details:**
  * Twirls his red pen like a drumstick between drafts.
  * Keeps a secret tally on his desk blotter of how many rogue particles he's rescued before press time.
  * **Short Quips:**
    * *Start:* *"Junior draft's got a loose screw. Tap the red mark."*
    * *Repaired (`stampGreen`):* *"Nice catch. Clean ink."*
    * *Wrong fix:* *"Nope—check what's sitting right next to it."*

---

### 5. Joshua — The Beat Reporter (`BEAT_REPORTER`)
* **Minigame:** *Quote vs. Column* (Written vs. Spoken Register)
* **Vibe:** Trench coat draped over the back of his chair, dog-eared pocket notepad, always half-way out the door chasing a street interview. Acutely tuned to the difference between spoken voices and formal print copy.
* **Silly Details:**
  * Brings in questionable vending-machine canned coffee from his morning rounds.
  * Occasionally drops a casual interview quote straight into the formal column draft by accident, then blames the deadline.
  * **Short Quips:**
    * *Start:* *"Got quotes and column notes mixed up—help me sort 'em."*
    * *Sorted:* *"Byline stays crisp, quotes stay real."*
    * *Register slip:* *"Careful—that one sounds like it came from the street, not the desk."*

---

### 6. Alphonse — The Managing Editor (`MANAGING_EDITOR`)
* **Minigame:** *Reference Linker* (Anaphora & Omitted-Subject Tracking) + **Distribution & Reader Grading Finale**
* **Vibe:** The steady anchor of *The Daily Babel*—part corkboard detective, part press-room conductor. Makes sure omitted subjects and pronouns actually connect from top to bottom before shouting *"Send it to press!"*
* **Silly Details:**
  * Has a corkboard covered in red string behind his desk just to track *"Wait, who actually did this?"*
  * Keeps a heavy brass **`発行済` (`PUBLISHED`)** stamp locked in his top drawer for the `DistributionGradingRoute` finale.
  * **Short Quips:**
    * *Start:* *"Story's missing a thread—link who did what."*
    * *Linked:* *"Thread holds. Readers won't get lost."*
    * *Going to Press (`stampSlam`):* *"All six desks cleared. Roll the presses—let's see what the readers think!"*
