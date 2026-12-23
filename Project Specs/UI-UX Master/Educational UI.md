# Specification 18: Research-Backed Educational UI Skeleton (Artist-Open Architecture)

> **Rule for Implementers:** This document defines **structural layout, spatial flow, and cognitive-load guardrails only**. You are **not** the artist—leave all visual styling (`BabelTheme`), motion curves (`BabelMotion`), and character/stamp artwork (`ui/components/slots/`) as clean, neutral, unopinionated hooks for the creator to style.

---

## 1. Why This Skeleton Format Is Optimal for Language Education (Literature Grounding)

Research on Mobile-Assisted Language Learning (MALL) and educational interface design establishes five structural requirements for high-retention language interfaces:

1. **Minimal Keypresses to Core Learning & Thumb-Ergonomic Anchoring (Yuen & Schlote, 2024; Pikhart, 2021):**
   * Mobile learners abandon apps with deep nested menus or high navigation friction[cite: 1]. Placing a calm **Home** orientation hub on Tab 1 and anchoring the core reading loop (**Newspaper**) in the center thumb position (Tab 3)—flanked by foundational **Script** (Tab 2) and **THE RIP** character lab (Tab 4)—keeps every learning mode 1 tap away[cite: 1, 5].
2. **Cognitive Load Management & Split-Attention Prevention (Sweller; *Kanji Journey* Study, 2025):**
   * Extraneous cognitive load (cluttered controls, competing scroll/drag gestures, or foreign-language navigation buttons) steals working memory from language schema building[cite: 2]. Separating **100% English navigation chrome** from **100% target-language task canvases**, and isolating each minigame onto its own non-scrolling full-screen canvas via a **Hub-and-Spoke** flow, eliminates gesture collisions and split attention[cite: 2, 6].
3. **Bite-Sized Micro-Sessions & Progress Visibility (Yuen & Schlote, 2024; Loewen et al., 2020):**
   * Learners sustain daily habits when sessions are broken into short, digestible milestones with visible completion feedback and auto-save[cite: 1, 4, 5]. Breaking an edition into **6 discrete, freely selectable newsroom desks** feeding a `0%–100%` edition meter lets learners complete one 60-second desk on a commute without losing state[cite: 1, 5, 6].
4. **Dual-Coding Multimodal Pairing Without Translation Crutches (Paivio; *Kanji Journey* Study, 2025):**
   * Combining orthographic script, audio playback, and stroke-path movement activates parallel visual and verbal memory traces[cite: 2, 3]. Meanwhile, tucking English glosses behind an opt-in **`? Hint`** drawer prevents passive L1 translation matching while preserving an escape hatch when stuck.
5. **"Permission to Fail" & Immediate Diagnostic Feedback (Cornillie et al., 2012; Deterding et al., 2012):**
   * Punitive life bars, timers, and dead-end locks undermine motivation, whereas autonomy (choosing any desk in any order) and immediate, non-punitive diagnostic cues sustain intrinsic engagement[cite: 2, 5, 11].

---

## 2. Global App Shell Skeleton (`BabelAppRoot`)

```text
+-------------------------------------------------------+
|  [Top Context Bar — 100% English Chrome]              |
|  Left: Back / Context   Center: Title   Right: Status |
+-------------------------------------------------------+
|                                                       |
|                                                       |
|              ACTIVE ROUTE VIEWPORT                    |
|        (Zero hardcoded styles; driven by              |
|         BabelTheme + StateFlow<UiState>)              |
|                                                       |
|                                                       |
+-------------------------------------------------------+
|  [1: Home]  [2: Script]  [3: Newspaper]  [4: THE RIP]  [5: Library]  |
|   (Tab 1)     (Tab 2)     (Center Core)    (Tab 4)       (Tab 5)     |
+-------------------------------------------------------+