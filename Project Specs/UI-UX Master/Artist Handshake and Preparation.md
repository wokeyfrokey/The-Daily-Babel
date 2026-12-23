# Specification 17: Artist-Friendly Styling, Motion & Personality Architecture

> **Core Directive for Coding Agents:** **YOU ARE NOT THE ARTIST.** Do not invent custom visual styles, decorative illustrations, or opinionated animations inside feature screens. Your sole job is to expose clean, centralized, well-documented **style sheets, animation hooks, and asset/component slots** so the developer/artist can style, animate, and inject personality freely in one place without touching game logic or screen code.

---

## 1. Architectural Promise to the Artist

1. **Zero Style Hunting:** The artist never has to dig through `HomeScreen.kt`, `NewspaperScreen.kt`, `TheRipScreen.kt`, or minigame files to change a color, font, border, corner, shadow, or animation curve.
2. **Hot-Swappable Look & Feel:** Every visual property flows from a single theme provider (`BabelTheme`). Swapping the active theme object or editing a single token file restyles the entire app instantaneously.
3. **Zero-Logic Visual Slots:** Every place where personality lives—character portraits, stamps, card frames, error shakes, victory celebrations, and background textures—is exposed as a clean, empty-by-default or minimal-placeholder `@Composable` slot inside `ui/components/slots/` that the artist can freely replace or animate.

---

## 2. The Artist's Control Panel (`clients/android-app/.../ui/theme/`)

Agents must keep **100% of visual styling** inside `ui/theme/` structured like a clean stylesheet:

| File | Artist's Role (Like CSS) | What Lives Here |
| :--- | :--- | :--- |
| **`BabelColors.kt`** | **Color Palette Sheet** | Named semantic color roles (`surfacePrimary`, `surfaceCard`, `inkPrimary`, `inkMuted`, `accentPrimary`, `accentAlert`, `accentSuccess`, `roleSlotA`, `roleSlotB`, `roleSlotC`). Supports registering unlimited custom themes (e.g., `LightTheme`, `DarkTheme`, `CustomThemeA`) in one list. |
| **`BabelTypography.kt`** | **Type Scale Sheet** | Font families (loaded cleanly from `res/font/` so dropping in a new `.ttf`/`.otf` updates the app) and named text styles (`displayHeader`, `bodyReading`, `tileGlyph`, `rubyAnnotation`, `uiLabel`, `captionHint`). |
| **`BabelSpacing.kt`** | **Layout & Rhythm Sheet** | Padding, gaps, card elevations, and divider/border thicknesses (`borderHairline`, `borderBold`, `padScreen`, `padCard`, `gapItems`). |
| **`BabelShapes.kt`** | **Silhouette & Corners Sheet** | Corner radii and custom `Shape` definitions (`cardShape`, `tileShape`, `buttonShape`, `badgeShape`, `clippingShape`). |
| **`BabelModifiers.kt`** | **Reusable Style Classes** | Clean extension modifiers (`Modifier.cardSurface()`, `Modifier.tileSurface()`, `Modifier.sectionRule()`, `Modifier.textEffectLayer()`) so restyling a surface or adding a shader happens in one function. |

### Strict Agent Rule on Styling
* Feature screens (`ui/home/`, `ui/script/`, `ui/newspaper/`, `ui/therip/`, `ui/library/`) may **only** reference `BabelTheme.*` tokens and `BabelModifiers`.
* **Zero** raw `Color(...)`, `.dp`, `.sp`, `FontFamily`, or `Shape` literals inside feature screens.

---

## 3. The Artist's Animation Rig (`ui/theme/BabelMotion.kt` + `ui/components/motion/`)

Instead of scattering `animateFloatAsState`, `tween()`, or `spring()` calls across screens, agents route **every state transition and gesture response** through named semantic hooks:

### 3.1 Named Motion Hooks (`BabelMotion.kt`)
Every interactive moment maps to a single tunable spec in `BabelMotion`:
* `BabelMotion.onPickup` — When the user grabs/lifts a draggable tile.
* `BabelMotion.onSnap` — When an item lands in a valid slot.
* `BabelMotion.onReject` — When an item is placed in an invalid slot.
* `BabelMotion.onReveal` — When a hint drawer, furigana, or anatomy card opens/closes.
* `BabelMotion.onCelebrate` — When a desk or edition completes.
* `BabelMotion.onScreenSwitch` — Transitions between hub and minigame pages.

### 3.2 Pluggable Motion Wrappers (`ui/components/motion/`)
Agents wrap interactive elements in minimal pass-through containers so the artist can later add keyframe animations, rotations, scale bounces, particle bursts, or haptics inside **one file** without rewriting screen logic:
* `InteractiveTileContainer(isDragging, isError, isMatched, content)`
* `FeedbackBannerContainer(state, content)`
* `CompletionOverlayContainer(isComplete, onDismiss, content)`
* `CardFlipContainer(isFlipped, front, back)`

---

## 4. Personality & Art Slots (`ui/components/slots/`)

To make it effortless for the artist to inject character, charm, and custom artwork later without touching `StateHolders` or game rules, agents expose dedicated, clean visual slots:

1. **`EditorialHeaderSlot(title, subtitle, badgeText)`**
   * Renders at the top of the main list and Editorial Hub. Initially clean typography + rules; ready for custom masthead art, datelines, or emblems.
2. **`CharacterAvatarSlot(characterId: String, mood: CharacterMood)`**
   * Accepts an ID (`"librarian"`, `"compositor"`, `"proofreader"`, `"copy_editor"`, `"reporter"`, `"editor_in_chief"`) and a semantic mood (`IDLE`, `THINKING`, `ENCOURAGING`, `CELEBRATING`).
   * Currently renders a clean minimal badge/monogram placeholder; ready for the artist to drop in custom SVGs, vector drawables, or Lottie/Compose animations per character and mood.
3. **`DeskThemeDecoratorSlot(deskType: String, content: @Composable () -> Unit)`**
   * Wraps each of the 6 minigame workspaces so the artist can give each desk its own subtle border, stamp, or background motif independently.
4. **`StampSealSlot(isStamped: Boolean, label: String)`**
   * Triggered on desk/edition completion; isolated so the artist can design custom stamp geometry, ink texture, and slam physics.
5. **`OptionalSceneArtSlot(assetKey: String?)`**
   * Renders only when `assetKey != null` (used for concrete N5/N4 vocabulary scenes or topic badges); collapses cleanly to `0.dp` when `null` so N3–N1 text screens stay uncluttered.

---

## 5. Checklist for Coding Agents

Before finishing any UI task, the coding agent must verify:
- [ ] **Can the artist recolor the entire app in `BabelColors.kt` alone?** (Zero hardcoded colors elsewhere)
- [ ] **Can the artist swap fonts in `res/font/` + `BabelTypography.kt` alone?**
- [ ] **Can the artist re-time or redesign every animation in `BabelMotion.kt` + `ui/components/motion/` alone?**
- [ ] **Can the artist drop custom character art, stamps, or desk motifs into `ui/components/slots/` without editing any minigame or `StateHolder` file?**