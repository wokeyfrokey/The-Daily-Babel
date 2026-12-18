# The Daily Babel — Figma MCP Component & Token Map

This map defines the 1-to-1 contract between **Figma MCP** variables/components and the Kotlin Skeleton UI in `clients/android-app/src/main/kotlin/com/dailybabel/android/ui/`.

Visual styling, colors, spacing, typography, elevation, and motion curves live exclusively in `ui/theme/` and `ui/components/`. Business logic, `StateHolder`s, `shared/`, `BabelDatabase.sq`, drag hitboxes, `SpeechEngine` triggers, and `LocalEnglishVisible` / `LocalBlankedTarget` guardrails remain untouched.

---

## 1. Design Token Variables (`ui/theme/`)

### 1.1 `BabelTheme.colors` (`BabelColors.kt`)

| Token Name | Semantic Role | Morning Newsprint Default | Dark Ink Default |
| :--- | :--- | :--- | :--- |
| `deskMatBase` | Non-interactive desk/newsstand background behind moving paper | `#E9E3D8` | `#0E0D0A` |
| `paperBase` | Primary broadsheet page background | `#FAF8F5` | `#14130F` |
| `paperElevated` | Raised newsprint card / modal surface | `#FFFFFF` | `#1E1C18` |
| `paperRecessed` | Recessed tray / stroke grid / archive surface | `#F0ECE4` | `#27241E` |
| `paperEdgeShadow` | Layered edge shadow behind stacked broadsheet cards | `#241A1A1A` | `#40000000` |
| `paperSubtle` | Legacy subtle surface alias (maps to `paperRecessed`) | `#F0ECE4` | `#27241E` |
| `inkPrimary` | Primary headline, body, and tile ink | `#1A1A1A` | `#F5F2EA` |
| `inkMuted` | Secondary caption, prompt, and metadata ink | `#52504C` | `#BDB7AA` |
| `inkSecondary` | Legacy secondary ink alias (maps to `inkMuted`) | `#52504C` | `#BDB7AA` |
| `inkBlotAccent` | Non-interactive ink bleed & blot tint | `#1A1A1A` | `#F5F2EA` |
| `stampSuccess` | Valid socket, completion, and `発行済` stamp ink | `#2E6F40` | `#6FBF7F` |
| `stampGreen` | Legacy success stamp alias (maps to `stampSuccess`) | `#2E6F40` | `#6FBF7F` |
| `redPenAccent` | Masthead accent, Red Pen squiggle, error reject | `#C62828` | `#FF6B62` |
| `hintAmber` | Target highlight, topic socket, clue border | `#B87300` | `#E3AC42` |
| `ruleHairline` | 1dp column divider & card hairline border | `#D6D1C7` | `#3A362F` |
| `inkHairline` | Legacy hairline alias (maps to `ruleHairline`) | `#D6D1C7` | `#3A362F` |
| `strokeGhost` | Stage 1 stroke-guide ghost path | `#D8D4CC` | `#4A453C` |

### 1.2 `BabelTheme.surfaces` (`BabelTheme.kt` -> `BabelSurfaceTokens`)

| Token Name | Type | Default | Purpose |
| :--- | :--- | :--- | :--- |
| `paperElevationBase` | `Dp` | `0.dp` | Flat broadsheet background |
| `paperElevationElevated` | `Dp` | `1.dp` | Raised column card shadow |
| `paperElevationRecessed` | `Dp` | `0.dp` | Recessed grid / drawer surface |
| `inkBleedPadding` | `Dp` | `1.dp` | Surface-level bleed padding |
| `inkBleedStrength` | `Float` | `0.08f` | Subtle letterpress ink spread intensity |
| `inkGrainStrength` | `Float` | `0.04f` | Baseline glyph tooth / grain intensity |
| `inkBlotAlpha` | `Float` | `0.05f` | Decorative `inkBlotDecoration` opacity |

### 1.3 `BabelTheme.spacing` & `BabelTheme.shapes` (`BabelSpacing.kt`, `BabelShapes.kt`)

- **Physical Newspaper & Stack Tokens (`BabelSpacing.kt`):**
  - `paperStackOffset` (`3.dp`) — offset for `EditionStackCard` layered edge shadow
  - `paperTiltSmallDeg` (`0.6f`) — subtle rotation on stacked broadsheet cards
  - `paperTiltMediumDeg` (`1.2f`) — medium tilt slot for artist restyling
  - `mastheadRule` (`2.dp`) — heavy masthead divider thickness
  - `hairlineRule` (`1.dp`) — thin column/card border & rule thickness
  - `printedTextBleedPadding` (`1.dp`) — internal glyph padding inside `printedTextInk`
- **Core Layout Tokens (`BabelSpacing.kt`):** `xs`, `sm`, `md`, `lg`, `xl`, `xxl`, `hairline`, `activeSocket`, `badgeBorder`, `controlHeight`, `iconSmall`, `iconMedium`, `progressBarHeight`, `sheetHandleWidth`, `sheetHandleHeight`, `tileMinHeight`, `socketIndicator`, `strokeCanvasInset`, `strokeWidthGhost`, `strokeWidthInk`, `strokeWidthGrid`, `startCircleDiameter`, `startCircleLabelGap`, `magnifierBlur`.
- **Shapes (`BabelShapes.kt`):** `card`, `tile`, `sheet`, `stamp`, `tornPaperShape`.
- **Typography (`BabelTypography.kt`):** `masthead`, `headline`, `articleBody`, `kanjiDisplay`, `kanaTile`, `wordTile`, `furiganaRuby`, `uiLabel`, `stampLabel`, `microDiagnostic`.

### 1.4 `BabelTheme.motion` (`BabelMotion.kt`)

| Token Name | Type | Purpose |
| :--- | :--- | :--- |
| `pageTurnTransition` | `TweenSpec<Float>` | Snappy broadsheet page turn (`240ms`, `<= 280ms`, interruptible) |
| `paperSlideIn` | `TweenSpec<Float>` | Paper sheet entry transition (`260ms`) |
| `letterBlockLift` | `SpringSpec<Float>` | Letterpress block lift on press/drag |
| `letterBlockSnap` | `SpringSpec<Float>` | Letterpress block snap into socket |
| `stampSlam` | `SpringSpec<Float>` | `StampOverlaySlot` scale slam (`発行済`, `校了`, `習得済`, `記録済`) |
| `errorReject` | `TweenSpec<Float>` | Horizontal rejection shake curve (`280ms`) |
| `errorShakeAmplitude` | `Float` | Peak horizontal translation (`px`) for `errorReject` |
| `typewriterCharDelayMs` | `Long` | `TypewriterTextSlot` character reveal cadence (`18L` ms) |
| `focusReveal` | `TweenSpec<Float>` | Kanji Magnifier blur -> sharp reveal |
| `progressFill` | `TweenSpec<Float>` | Edition & tier progress bar fill |
| `strokePulse` / `standardTransition` | `InfiniteRepeatableSpec` / `TweenSpec` | Active stroke pulse & sheet fade |

---

## 2. Shared Physical Newspaper Primitives (`ui/components/newspaper/` & `ui/components/slots/`)

| Component / Hook | File | `testTag` / Slot Keys | Behavior |
| :--- | :--- | :--- | :--- |
| `DeskMatSurface` | `ui/components/newspaper/DeskMatSurface.kt` | `DeskMatSurface` | Non-interactive desk/newsstand canvas (`deskMatBase`) behind moving paper sheets. |
| `PaperPageFrame` | `ui/components/newspaper/PaperPageFrame.kt` | `PaperPageFrame`, `SlotTopBar`, `SlotHeader`, `SlotBody`, `SlotFooter` | Root broadsheet wrapper across all 5 tabs and sub-routes (`scrollable = false` on `LazyColumn` routes). |
| `EditionStackCard` | `ui/components/newspaper/EditionStackCard.kt` | `EditionStackCard` | Stacked broadsheet card with `stackRotationDegrees` + `paperStackOffset`/`paperEdgeShadow`, preserving flat rectangular `onClick` hitbox at `360dp`. |
| `LetterBlockTile` | `ui/components/newspaper/LetterBlockTile.kt` | `LetterBlockTile` | Movable/tappable letterpress tile decoupling visual frame from drag/tap hitboxes (`isDragging`, `isPlaced`, `isError`, `isHinted`, `anatomySlot`). |
| `StampOverlaySlot` | `ui/components/newspaper/StampOverlaySlot.kt` | `StampOverlaySlot` | Boolean-triggered rubber stamp overlay using `BabelMotion.stampSlam` + optional haptic thud (`hapticOnStamp`). |
| `TypewriterTextSlot` | `ui/components/newspaper/TypewriterTextSlot.kt` | `TypewriterTextSlot` | Purely decorative character reveal (`typewriterCharDelayMs`); tap skips immediately without delaying buttons or TTS. |
| `paperSheet`, `printedTextInk`, `inkBlotDecoration` | `ui/components/newspaper/NewspaperStyleHooks.kt` | — | Token-driven surface wrapper, glyph-only ink shader (`enabled = !isDragging`, `printedTextBleedPadding`), and non-interactive ink-blot background hook. |
| `NewsprintHeaderSlot`, `CharacterPortraitSlot`, `StampBadgeSlot` | `ui/components/slots/ArtistSlots.kt` | — | Artist-open portrait, badge, and masthead containers. |

---

## 3. Minigame & 5-Tab Slot Mapping

### 3.1 Newspaper Minigame Skeleton Slots (`ui/newspaper/minigames/MinigameSkeletonSlots.kt`)

| Slot / Component | Role | Used In |
| :--- | :--- | :--- |
| `SkeletonMinigameCard` | Outer `paperSheet(Elevated)` card shell | All 6 minigames (`MinigameHost.kt`) |
| `SlotHeader` | Eyebrow label, haptic `StampOverlaySlot` (`校了`) / `掲載` badge, divider | All 6 minigames |
| `SlotPrompt` | Japanese-first task instruction wrapped in `TypewriterTextSlot` | All 6 minigames |
| `SlotCanvas` | Primary interactive reading/workspace area + `errorReject` horizontal shake hook | All 6 minigames |
| `SlotTray` | Shuffled choice / `LetterBlockTile` tray | `HeadlinePress`, `KanjiMagnifier`, `RedPenFactCheck`, `QuoteVsColumn`, `ReferenceLinker` |
| `SlotFeedback` | Inline diagnostic cue (`TypewriterTextSlot` + `stampGreen` / `redPenAccent`) | All 6 minigames |
| `SlotActions` | Bottom action bar (`Continue`, `刷ってみる` / `ばらす`, `THE RIP で調べる`, `なおした文を聴く`, `わりつけをかくにん`, `本文を聴く`) | All 6 minigames |
| `SlotWordAnatomy` | POS / stem / socket metadata reveal on tile tap | `HeadlinePress` |
| `SlotClue` | Tap-to-focus structural/mora clue on blurred jukugo | `KanjiMagnifier` |
| `SlotDirectionalCue` | Backward-looking referent cue | `ReferenceLinker` |
| `HighlightedRubyText` | Token-driven inline ruby span (`Accent` underline or `RedSquiggle`) | `MorningClippingStrip`, `RedPenFactCheck`, `ReferenceLinker` |

### 3.2 Per-Tab Screen Wiring

| Tab / Route | Root Wrapper | Key Wired Components & Stamps |
| :--- | :--- | :--- |
| **Tab 1 — Home** (`ui/home/HomeScreen.kt`) | `DeskMatSurface` -> `PaperPageFrame` | `NewsprintHeaderSlot` + `inkBlotDecoration`, `paperSheet`, `TypewriterTextSlot` (`deskStandfirst`), `StampOverlaySlot` (`校了`) on completed tiers |
| **Tab 2 — Script** (`ui/script/ScriptScreen.kt`) | `DeskMatSurface` -> `PaperPageFrame` | `paperSheet(Recessed)` wrapping `CircleDragStrokeCanvas` (hitbox coordinates untouched), `LetterBlockTile` (`KanaCell`, `LookAlikeCard`), `StampOverlaySlot` (`記録済`) |
| **Tab 3 — Newspaper** (`ui/newspaper/`) | `DeskMatSurface` -> `PaperPageFrame` (`scrollable = false` on `LazyColumn` routes) | `EditionStackCard` (`NewspaperScreen`), pinned desk `paperSheet` + `StampOverlaySlot` (`EditionDashboardRoute`), 6 audited minigame slots (`MinigamePageRoute`), `StampOverlaySlot` (`発行済`, `hapticOnStamp = true`) (`DistributionGradingRoute`) |
| **Tab 4 — THE RIP** (`ui/therip/TheRipScreen.kt`) | `DeskMatSurface` -> `PaperPageFrame` | `inkBlotDecoration` header, `tornPaperShape` headline with `printedTextInk`, `paperSheet(Recessed)` wrapping `CircleDragStrokeCanvas`, `LetterBlockTile` reading tiles, `StampOverlaySlot` (`習得済`) |
| **Tab 5 — Library** (`ui/library/LibraryScreen.kt`, `LicensesAttributionSheet.kt`) | `DeskMatSurface` -> `PaperPageFrame` | `inkBlotDecoration` header, `paperSheet` across dictionary/grammar/archive/attribution cards, `StampOverlaySlot` (`発行済`) on published archive editions |

---

## 4. Pedagogical & Technical Guardrails for Figma Restyling

1. **Keep `Modifier.blur` & `LocalBlankedTarget` (`KanjiMagnifier`, `THE RIP`):** Never strip blur or `[ ？ ]` blanking on target jukugo when `LocalFuriganaVisible` is enabled.
2. **Keep `RedSquiggle` & `Accent` Inline (`HighlightedRubyText`):** Do not replace inline sentence highlights with isolated flashcard boxes.
3. **Preserve Drag/Stroke Hitboxes (`CircleDragStrokeCanvas`, `LetterBlockTile`, `EditionStackCard`):** Visual borders, tilt, and shadows must never shift `CircleDragStrokeCanvas` normalized `0.0..1.0` coordinates, shrink `LetterBlockTile` below `tileMinHeight`, or rotate `EditionStackCard`'s outer rectangular click hitbox.
4. **Preserve Non-Punitive & Zero-Spoiler Rules:** Never surface `columnQuote`/`interviewQuote` in `QuoteVsColumn`, `correctReading` in `SlotClue`, or post-repair `diagnosticJa` on wrong `RedPen` picks.
5. **No Hardcoded Literals Outside `ui/theme/`:** All Figma MCP token updates go into `ui/theme/` (`BabelColors.kt`, `BabelTypography.kt`, `BabelSpacing.kt`, `BabelShapes.kt`, `BabelMotion.kt`, `BabelTheme.kt`) and visual bodies of `ui/components/`.
