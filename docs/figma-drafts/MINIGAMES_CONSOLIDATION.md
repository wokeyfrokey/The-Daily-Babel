# The Daily Babel — Minigames UI/UX Consolidation (`figma-branch`)

This document consolidates the UI/UX design system, Figma draft coverage, shared `Slot*` architecture, and per-minigame specifications for all **6** newspaper minigames in The Daily Babel.

- **Figma file:** [The-Daily-Babel-Figma](https://www.figma.com/design/sffwMsKwuwpf5nca2pMRQQ/The-Daily-Babel-Figma?node-id=0-1&t=o18Vpfjsg6GHbKrw-1) (`sffwMsKwuwpf5nca2pMRQQ`)
- **Compose source of truth:** `clients/android-app/src/main/kotlin/com/dailybabel/android/ui/newspaper/`
- **Token contract:** [FIGMA_MCP_COMPONENT_MAP.md](../../Project%20Specs/UI-UX%20Master/FIGMA_MCP_COMPONENT_MAP.md)
- **Role / copy source:** `shared/src/commonMain/kotlin/com/dailybabel/shared/domain/newspaper/NewsroomRole.kt`

---

## 1. Minigame Coverage Matrix

| # | Minigame | `minigame_type` | Character (`NewsroomRole`) | Compose File | Figma Page | Current Figma Frames | Tablet Frames |
| :- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | **Morning Clipping** | `morning_clipping` | Luis / ルイス (`資料係` · The News Librarian) | `MorningClippingStrip.kt` | `0:1` (`Morning Clipping`) | 4 phone (`402×864`): `2:2` Paste-up, `2:6455` Hint open, `2:6762` Needs correction, `2:7069` Approved | Not yet created |
| 2 | **Headline Press** | `headline_press` | Remy / レミー (`植字工` · The Compositor) | `HeadlinePress.kt` | `1:2` (`Headline Press`) | Empty page | Not yet created |
| 3 | **Kanji Magnifier** | `kanji_magnifier` | Aaron / アーロン (`校正係` · The Galley Proofreader) | `KanjiMagnifier.kt` | Not yet created | — | Not yet created |
| 4 | **Red Pen Fact Check** | `red_pen` | Zack / ザック (`校閲記者` · The Copy Editor) | `RedPenFactCheck.kt` | Not yet created | — | Not yet created |
| 5 | **Quote vs. Column** | `quote_vs_column` | Joshua / ジョシュア (`取材記者` · The Beat Reporter) | `QuoteVsColumn.kt` | Not yet created | — | Not yet created |
| 6 | **Reference Linker** | `anaphora` | Alphonse / アルフォンス (`整理部長` · The Managing Editor) | `ReferenceLinker.kt` | Not yet created | — | Not yet created |

---

## 2. Design Token Reconciliation (Figma Draft vs. `BabelColors.kt`)

All color, spacing, shape, typography, and motion changes land strictly in `ui/theme/`. No hardcoded `Color(0x...)`, `.dp`, `.sp`, `tween()`, or `spring()` values are allowed inside minigame composables.

| Semantic Token | Figma Draft (`Morning Clipping`, `0:1`) | Current `MorningNewsprintColors` | Current `DarkInkColors` | Consolidation Action |
| :--- | :--- | :--- | :--- | :--- |
| `paperBase` | `#F4EFE6` (warm newsprint + grain) | `#FAF8F5` | `#14130F` | Decide whether to warm `MorningNewsprintColors.paperBase` to `#F4EFE6`. |
| `deskMatBase` / `paperRecessed` | `#E6DFD3` (kraft / warm stone cutting mat) | `#E9E3D8` / `#F0ECE4` | `#0E0D0A` / `#27241E` | Align cutting-mat tray surface token (`paperRecessed` / `deskMatBase`). |
| `inkPrimary` | `#1E1C1A` (deep charcoal, never `#000000`) | `#1A1A1A` | `#F5F2EA` | Align primary ink token (`#1E1C1A` vs `#1A1A1A`). |
| `redPenAccent` | `#C83E2B` (vermilion hanko / red pen / hint tag) | `#C62828` | `#FF6B62` | Align vermilion stamp/error accent (`#C83E2B` vs `#C62828`). |
| `stampGreen` / `stampSuccess` | *Not used in `0:1` (vermilion `校了` hanko used instead)* | `#2E6F40` | `#6FBF7F` | Clarify stamp palette: vermilion `校了` hanko for editorial approval vs. green for `発行済` / valid sockets. |
| `hintAmber` | Translucent yellow tracing-paper slip (`? Hint` drawer) | `#B87300` | `#E3AC42` | Add soft tracing-paper fill token or derive from `hintAmber` alpha for `ZeroEnglishHintPanel`. |
| `layoutGuide` *(proposed)* | `#8FA7B3` @ ~30% opacity (non-photo-blue paste-up lines) | *Missing* | *Missing* | Add optional semantic token in `BabelColors.kt` if adopted across paste-up canvases. |
| `ruleHairline` | Double-rule `1.5px + 0.5px` dark ink divider | `#D6D1C7` (`1.dp`) | `#3A362F` (`1.dp`) | Reuse `BabelDivider(doubleRule = true)` and tune stroke weights via `BabelSpacing`. |

### Physical & Motion Tokens (`BabelSpacing.kt`, `BabelMotion.kt`)
- **Organic placement tilt:** `-1.5°` to `+1.5°` (aligns with `paperTiltSmallDeg = 0.6f`, `paperTiltMediumDeg = 1.2f`). Visual rotation MUST stay inside the drawn layer so tap/drag hitboxes remain axis-aligned.
- **Stamp slam:** `StampOverlaySlot` (`BabelMotion.stampSlam`, `hapticOnStamp = true`).
- **Rejection shake:** `SlotCanvas(shakeKey)` (`BabelMotion.errorReject`, `errorShakeAmplitude`).
- **Focus reveal:** `KanjiMagnifier` (`BabelMotion.focusReveal` driving `Modifier.blur`).

---

## 3. Shared Shell & Responsive Layout (Phone & Tablet)

Every minigame renders inside `MinigamePageRoute` -> `DeskMatSurface` -> `PaperPageFrame` -> `MinigameHost` -> `SkeletonMinigameCard`.

### 3.1 Top-to-Bottom Slot Order
1. **Top Desk Chrome (`NewspaperTopBar` + `SlotHeader`)**
   - Left: Flat ink-stamped back link (`← Back to Hub` / `← Back to Editions` — unify copy across routes).
   - Right: Audio speed toggle (`SpeechRateToggle`), `あ` kanji hint toggle (`KanjiHintToggle`), and vermilion-bordered `? Hint` / `? Close` toggle (`LocalEnglishVisible`).
   - Divider: Hairline double-rule (`BabelDivider(doubleRule = true)`) with progress/edition metadata (`NO. 04 · 2/5` + tier / scene / furigana badges).
2. **The Editor's Brief (`SlotPrompt`)**
   - Character portrait (`CharacterPortraitSlot` — junior clerk / desk specialist) perched beside a Japanese-first quip bubble (`「${role.quipJa}」`).
   - Opt-in `? Hint` drawer (`ZeroEnglishHintPanel`): translucent yellow tracing-paper slip directly under the header revealing `role.titleEn`, `role.description`, and the block's English gloss. Opening it sets `usedHint = true` (caps SM-2 quality at `q = 3`; zero hearts lost).
3. **Main Workspace (`SlotCanvas`)**
   - Primary newsprint column with optional non-photo-blue layout lines and `shakeKey` error-reject wobble.
4. **Choice / Tile Tray (`SlotTray`)**
   - Lower kraft/stone cutting-mat tray separated by a desk-mat edge with optional ruler ticks.
   - Used tiles leave a faint ghost outline (`PASTED`) so returning a tile restores it cleanly to its original spot.
5. **Inline Diagnostic (`SlotFeedback`)**
   - Japanese-first inline feedback (primary) with gated English gloss (`LocalEnglishVisible`, secondary).
6. **Desk Stamp & Action Bar (`SlotActions`)**
   - Heavy inked letterpress / rubber-stamp primary button anchored bottom-right (e.g., `刷ってみる`, `わりつけをかくにん`, `検版 / CHECK`), plus secondary reset/audio actions.

### 3.2 Phone vs. Tablet Layout Rules
- **Phone (`402×864` / compact width `< 600dp`):** Single-column vertical stack in the order above (`SlotHeader` -> `SlotPrompt` -> `SlotCanvas` -> `SlotTray` -> `SlotFeedback` -> `SlotActions`). `FlowRow` wraps tiles naturally.
- **Tablet (`>= 600dp`, e.g., `834×1194` portrait / `1194×834` landscape):**
  - Keep `SlotHeader` + `SlotPrompt` full-width across the broadsheet top.
  - Place `SlotCanvas` (reading/workspace column, ~55–60% width) and `SlotTray` (cuttings/options mat, ~40–45% width) side-by-side in landscape, or generously padded stacked columns in portrait with a subtle vertical column hairline rule.
  - Anchor `SlotActions` in the bottom-right corner of the active desk area to preserve thumb reach.

---

## 4. Per-Minigame UI/UX Blueprints

### 4.1 Morning Clipping (`morning_clipping` — Luis / ルイス · `資料係`)
- **Role quip:** 「きのうの切り抜きを見つけたよ。まず、聴いてみよう。」
- **Figma status:** Page `0:1` drafted (4 phone frames: `2:2`, `2:6455`, `2:6762`, `2:7069`).
- **Key visual language (from `0:1`):**
  - Paste-up strip with dotted ink glue-paste target boxes (`01` / `02` / `03`) and faint non-photo-blue grid lines.
  - Placed clippings show slight organic tilt (`-1.5°` to `+1.5°`) and semi-transparent masking tape.
  - Cuttings tray (`02 Cuttings tray`) with ruler ticks, deckle-edged scraps, and `PASTED` ghost outlines.
  - Error state: hand-drawn red wavy underline under misplaced clippings + subtle shake (tap to reorder without wiping the strip).
  - Approved state: vermilion-red `校了 APPROVED` hanko stamp slammed off-center; clippings align cleanly; button flips to `次へ | NEXT`.
- **Important Consolidation Flag (Mechanic Drift):**
  - The Figma draft (`0:1`) depicts a **word/clause paste-up ordering** exercise (`朝の` / `新聞を` / `読みます。`).
  - The current `MorningClippingStrip.kt` implements a **due-card review & TTS listen** queue (`「よみなおす」` -> `「おわった」`, highlighting the target word via `HighlightedRubyText` with `InlineHighlightKind.Accent` and badge `S${card.stage}`).
  - **Decision needed before implementation:** Either update `MorningClippingStrip.kt` to support paste-up ordering for returning clippings, or adapt the Figma `0:1` frames to the card-review + TTS mechanic (or make ordering a follow-up mode).

### 4.2 Headline Press (`headline_press` — Remy / レミー · `植字工`)
- **Role quip:** 「活字があたたかいうちに、見出しをはめ込もう。」
- **Figma status:** Empty page `1:2` exists — ready to populate next.
- **Slots used:** `SlotHeader`, `SlotPrompt`, `SlotCanvas` (with `shakeKey`), `SlotWordAnatomy`, `SlotTray` (`活字ばこ`), `SlotFeedback`, `SlotActions`.
- **Interactive states to design (Phone + Tablet):**
  1. **Default / Composing:** `FlowRow` of role sockets (`1 主題`, `2 語幹`, `3 結び`; topic socket highlighted via `isHinted`). Tray holds shuffled `LetterBlockTile` metal/wood type blocks (with reading ruby when known — never guessed or romanized).
  2. **Word Anatomy Revealed:** Tapping a tile opens `SlotWordAnatomy` card showing `surface（reading）`, POS badge, socket label, attachment hint, and (only when `LocalEnglishVisible`) per-tile gloss or `In this sentence: ...`.
  3. **Hint Open:** Tracing-paper drawer reveals English headline gloss + role descriptions; socket labels may show secondary English (`Topic` / `Stem` / `Ending`) under `LocalEnglishVisible`.
  4. **Needs Correction:** Mismatched placed tiles show red-pen error state (`isError`), canvas shakes (`errorReject`), and `SlotFeedback` gives a Japanese-first attachment cue (e.g., distractor, particle case, topic position, or inflection rule).
  5. **Approved:** All sockets lock into a printed headline, TTS plays the assembled sentence, `校了` stamp slams, action switches to `Continue`.
- **Actions:** `刷ってみる` (primary ink block, disabled until all sockets filled) and `ばらす` (outline reset, enabled once any tile is placed).
- **Guardrail:** Track tiles by unique tray index so duplicate particles (`は`, `の`, `を`) never collapse together.

### 4.3 Kanji Magnifier (`kanji_magnifier` — Aaron / アーロン · `校正係`)
- **Role quip:** 「印刷がにじんでいる。正しい読みをピント合わせしよう。」
- **Figma status:** Needs new page.
- **Slots used:** `SlotHeader`, `SlotPrompt`, `SlotCanvas`, `SlotClue`, `SlotTray` (`よみの候補`), `SlotFeedback`, `SlotActions`.
- **Interactive states to design (Phone + Tablet):**
  1. **Blurred Proof (Default):** Oversized `kanjiDisplay` jukugo blurred with `Modifier.blur(magnifierBlur * blurFactor)` inside a visual loupe ring, above `FuriganaRubyText` sentence context with target ruby blanked (`[ ？ ]` via `LocalBlankedTarget`).
  2. **Clue Expanded (`SlotClue`):** Tapping the blurred jukugo toggles a structural/semantic clue card (`hintAmber` border). Never reveals `correctReading`.
  3. **Wrong Reading:** Selected `LetterBlockTile` shows `isError`; `SlotFeedback` prompts re-checking context/clue.
  4. **Focused / Approved:** Blur animates smoothly to `0f` (`focusReveal`), `printedTextInk` sharpens, TTS speaks the jukugo, `校了` stamp appears, and `SlotActions` shows `THE RIP で調べる` (`onInspectWord`).
- **Guardrail:** Never remove `Modifier.blur` or `LocalBlankedTarget` blanking even when `LocalFuriganaVisible` is ON.

### 4.4 Red Pen Fact Check (`red_pen` — Zack / ザック · `校閲記者`)
- **Role quip:** 「新人の下書きにはがれがある。赤い印をタップして直そう。」
- **Figma status:** Needs new page.
- **Slots used:** `SlotHeader`, `SlotPrompt`, `SlotCanvas`, `SlotTray` (`なおす候補`), `SlotFeedback`, `SlotActions`.
- **Interactive states to design (Phone + Tablet):**
  1. **Draft Inspection (Default):** Full passage rendered with `HighlightedRubyText(..., highlightKind = InlineHighlightKind.RedSquiggle)` underlining the error span inline. Beneath it, a small red-bordered proof card (`赤ペン · てにをは`) isolates the flagged token.
  2. **Wrong Option:** Inline `SlotFeedback` beneath the picked button displays `option.diagnostic` in `redPenAccent`.
  3. **Repaired / Approved:** Picked option turns `Stamp` tone, reveals post-repair `diagnosticJa` detail text, slams `校了`, and exposes `なおした文を聴く` TTS button in `SlotActions`.
- **Guardrail:** Keep `RedSquiggle` strictly inline (never replace passage with isolated flashcard boxes). Never show `diagnosticJa` on wrong picks.

### 4.5 Quote vs. Column (`quote_vs_column` — Joshua / 取材記者 · `取材記者`)
- **Role quip:** 「引用と原稿がまざった。いっしょに仕分けしてくれ。」
- **Figma status:** Needs new page.
- **Slots used:** `SlotHeader`, `SlotPrompt` (`引用とコラム — 書きことばはコラムへ、話しことばはインタビューへ。`), `SlotCanvas` (with `shakeKey`), `SlotTray` (`仕分けする文`), `SlotFeedback`, `SlotActions`.
- **Interactive states to design (Phone + Tablet):**
  1. **Sorting (Default):** Side-by-side `RegisterBox` columns (`コラム` | `インタビュー`) above a tray of strips, each with `FuriganaRubyText`, `聴く` TTS button, and `コラムへ` / `インタビューへ` toggle buttons.
  2. **Needs Correction:** Checking with wrong assignments highlights only the failing strips/boxes in `redPenAccent`, tags them with `要確認` badge, shakes the columns, and shows plain/polite register cue (`だ・である` vs. `です・ます／〜ね`).
  3. **Approved:** Both columns settle cleanly, `校了` stamp appears, confirmation feedback renders.
- **Actions:** `わりつけをかくにん` (enabled once all strips are assigned).
- **Guardrail:** Source quotes (`columnQuote` / `interviewQuote`) are the answer key — never surface them in the canvas. Label stays `"引用とコラム"`.

### 4.6 Reference Linker (`anaphora` — Alphonse / アルフォンス · `整理部長`)
- **Role quip:** 「記事に糸が足りない。だれが何をしたか、つなごう。」
- **Figma status:** Needs new page.
- **Slots used:** `SlotHeader`, `SlotPrompt`, `SlotCanvas`, `SlotDirectionalCue`, `SlotActions`, `SlotTray` (`まえにでてきたことば`), `SlotFeedback`.
- **Interactive states to design (Phone + Tablet):**
  1. **Reading Passage (Default):** `HighlightedRubyText` highlights the omitted-subject verb/pronoun inline (`InlineHighlightKind.Accent`, `preferLastMatch = true`), followed by a `→ ${block.verb}` hinted tile and `SlotDirectionalCue` (`← まえの文・まえの節にもどって...`). `本文を聴く` TTS button sits right below.
  2. **Wrong Noun:** Selected `LetterBlockTile` flips to `isError` with inline `SlotFeedback` prompting review of earlier sentences.
  3. **Linked / Approved:** Correct noun flips to `isPlaced`, `校了` stamp slams, confirmation feedback renders.
- **Guardrail:** Keep highlighted verb inline inside the paragraph so discourse context stays intact.

---

## 5. Cross-Minigame Guardrails

1. **Chrome vs. Content Rule (`AGENTS.md`):**
   - Navigation chrome (back link, `? Hint` / `? Close`, `Continue`, progress counters) stays clear, single-line English.
   - Gameplay canvas (headlines, sentences, word tiles, kana/kanji prompts, in-game diagnostics, `引用とコラム`) stays Japanese-first with zero romaji.
   - English glosses live strictly inside the opt-in `? Hint` drawer (`LocalEnglishVisible`).
2. **Non-Punitive Hint Semantics:** Opening `? Hint` or toggling `あ` on a faded page never costs hearts — it only caps today's SM-2 quality at `q = 3`.
3. **Hitbox Integrity:** Visual tilt (`-1.5°` to `+1.5°`), deckle edges, tape strips, and ink shadows must never shrink `LetterBlockTile` below `tileMinHeight` or shift tap/drag hitboxes.
4. **Empty-State Parity:** Every minigame must include a calm, Japanese-first empty-data state (e.g., no returning clippings today, unpopulated headline type, missing readings).

---

## 6. Next Steps Checklist

- [ ] **Resolve `Morning Clipping` mechanic:** Confirm whether `MorningClippingStrip.kt` moves to the paste-up ordering mechanic shown in Figma `0:1` or whether `0:1` adapts to the archive card-review + TTS mechanic.
- [ ] **Reconcile palette tokens:** Decide whether `MorningNewsprintColors` adopts `#F4EFE6` / `#E6DFD3` / `#1E1C1A` / `#C83E2B` (+ optional `layoutGuide` `#8FA7B3`) from Figma `0:1`.
- [ ] **Populate Figma `1:2` (`Headline Press`):** Create phone (`402×864`) and tablet frames for all 5 states.
- [ ] **Add Figma pages for remaining 4 minigames:** `Kanji Magnifier`, `Red Pen Fact Check`, `Quote vs. Column`, and `Reference Linker` (phone + tablet).
- [ ] **Add tablet frames to `0:1` (`Morning Clipping`).**
- [ ] **Wire Figma Variables** inside `The-Daily-Babel-Figma` matching `BabelColors`, `BabelSpacing`, and `BabelTypography` for direct `get_variable_defs` sync.
