# 04 — Project Design, Styling & Motion System Specification

> **Instructions for AI Coding Agent (DeepSeek):**
> Implement the UI styling layer strictly as a **token-driven Design System** (`MonolithTheme`) inside `clients/android-app/src/main/kotlin/com/monolith/android/ui/theme/`.
> **HARD RULE:** Feature screens (`ui/kana/`, `ui/therip/`, `ui/newspaper/`) must **never** hardcode raw `Color(0x...)`, raw `dp` border/spacing values, raw `FontFamily`, or raw `tween()`/`spring()` animation specs. Every screen must consume tokens from `MonolithTheme` and build layouts using the custom primitives in `ui/components/primitives/`.

---

## 1. Styling Philosophy: "Compose Style Sheets"

To make the Kotlin UI easy to program now and effortless to restyle or animate later, the app uses a **CompositionLocal Design Token** architecture—the Jetpack Compose equivalent of CSS stylesheets and variables:

1. **Single Source of Visual Truth:** Changing a color, corner radius, border thickness, or spring bounce in `ui/theme/` automatically updates every screen in the app.
2. **Decoupled from Generic Material 3:** Material 3 is used only for underlying accessibility, ripple, and sheet mechanics (`ModalBottomSheet`, `Scaffold`). All visual identity comes from `MonolithTheme` tokens and custom primitives so you can evolve your own signature look without fighting Material defaults.
3. **Cognitive-Load-Safe Japanese Legibility:** Every typography and spacing token enforces crisp kanji radical legibility, generous line height for ruby furigana, and high-contrast ink-on-paper readability.
4. **Platform-Agnostic Naming:** Semantic token names (`paperBase`, `inkPrimary`, `redPenAccent`) are designed to map 1:1 to SwiftUI `EnvironmentValues` and Web CSS variables (`--monolith-paper-base`) in future ports.

---

## 2. Repository Structure (Styling & Primitives)

Place all styling files strictly within the existing Android client module:

```text
clients/android-app/src/main/kotlin/com/monolith/android/ui/
├── theme/                             # CENTRALIZED "STYLE SHEETS"
│   ├── MonolithColors.kt              # Semantic color palettes (Newsprint, Night Ink, Custom)
│   ├── MonolithTypography.kt          # Japanese-first type scale (Serif/Sans + Ruby sizes)
│   ├── MonolithSpacing.kt             # Grid spacing, padding, and newspaper hairline borders
│   ├── MonolithShapes.kt              # Custom editorial shapes (sharp cards, torn-edge THE RIP)
│   ├── MonolithMotion.kt              # Centralized animation specs (springs, shakes, stamps)
│   └── MonolithTheme.kt               # CompositionLocalProvider + `MonolithTheme` accessor object
│
└── components/
    ├── primitives/                    # REUSABLE STYLED BUILDING BLOCKS (Restyle once, update everywhere)
    │   ├── MonolithCard.kt            # Newspaper column card with hairline ink border
    │   ├── MonolithButton.kt          # Tactile ink-press button with motion feedback
    │   ├── MonolithWordTile.kt        # Draggable Typesetter Tray tile with stem-socket indicator
    │   ├── MonolithBadge.kt           # JLPT tier, section tags, and "Published" ink stamp
    │   └── MonolithDivider.kt         # Single/double horizontal newspaper rules
    ├── FuriganaRubyText.kt            # Aligned ruby text renderer
    ├── WordAnatomySheet.kt            # Pull-open word anatomy bottom sheet
    └── CircleDragCanvas.kt            # KanjiVG SVG stroke canvas
```

---

## 3. Token Architecture (`ui/theme/`)

### 3.1 Semantic Color Tokens (`MonolithColors.kt`)
Define an `@Immutable data class MonolithColors` so you can swap entire visual themes (e.g., *Morning Newsprint*, *Night Ink*, or your own custom palette) in one line.

| Token Name | Default (*Morning Newsprint*) | Semantic Purpose |
| :--- | :--- | :--- |
| `paperBase` | `#FAF8F5` | Main scrollable newspaper background |
| `paperElevated` | `#FFFFFF` | Draggable word tiles, bottom sheets, active cards |
| `paperSubtle` | `#F0ECE4` | Typesetter tray background, archived edition tint |
| `inkPrimary` | `#1A1A1A` | Headlines, body text, kanji strokes |
| `inkSecondary` | `#52504C` | English glosses, furigana, metadata |
| `inkHairline` | `#D6D1C7` | Newspaper column dividers and card borders |
| `redPenAccent` | `#C62828` | Fact-Checker's Red Pen errors, wrong stroke order, masthead accent |
| `stampGreen` | `#2E6F40` | Valid socket snap, completed block, "Published" stamp |
| `hintAmber` | `#B87300` | mastery hint-penalty indicator, Stage 2 start-circle highlight |
| `strokeGhost` | `#D8D4CC` | Stage 1 guided KanjiVG ghost stroke path |

### 3.2 Japanese-First Typography (`MonolithTypography.kt`)
Load subsetted `Noto Serif JP` (editorial feel) and `Noto Sans JP` (clean radical legibility) from `assets/fonts/`.

| Token Name | Font Family | Size / Line Height | Usage |
| :--- | :--- | :--- | :--- |
| `masthead` | `Noto Serif JP` (Bold) | `28.sp` / `34.sp` | Newspaper Edition header |
| `headline` | `Noto Serif JP` (SemiBold) | `22.sp` / `30.sp` | Lead story & Headline Press slots |
| `articleBody` | `Noto Serif JP` (Regular) | `18.sp` / `32.sp` | Scrollable column text (extra line height reserves space for ruby furigana) |
| `kanjiDisplay` | `Noto Sans JP` (Medium) | `40.sp` / `48.sp` | **THE RIP** & Kana Super Identifier focal character |
| `furiganaRuby` | `Noto Sans JP` (Medium) | `10.sp` / `12.sp` | Aligned hiragana above kanji |
| `uiLabel` | `Noto Sans JP` (SemiBold) | `14.sp` / `18.sp` | Buttons, POS tags (`ru-verb`), Word Anatomy labels |
| `microDiagnostic` | `Noto Sans JP` (Regular) | `13.sp` / `18.sp` | 1–2 line inline grammar/stroke diagnostic hints |

### 3.3 Spacing, Borders & Custom Shapes (`MonolithSpacing.kt`, `MonolithShapes.kt`)
* **Spacing Scale:** `xs = 4.dp`, `sm = 8.dp`, `md = 16.dp`, `lg = 24.dp`, `xl = 32.dp`.
* **Border Widths:** `hairline = 1.dp` (standard column/tile border), `mastheadRule = 2.dp` (double-rule header divider), `activeSocket = 2.dp` (highlighted drop target).
* **Custom Shapes:** Keep corners crisp (`2.dp`–`4.dp` for editorial print feel) and expose a `tornPaperShape: Shape` slot in `MonolithShapes` so you can later implement a custom `GenericShape` jagged/torn edge for **THE RIP** clippings without touching any screen code.

---

## 4. Centralized Motion & Animation Tokens (`MonolithMotion.kt`)

To let you refine game feel and animations in future iterations without hunting through screens, **all animations must reference `MonolithMotion` presets**:

```kotlin
@Immutable
data class MonolithMotion(
    // 1. Tactile tile snap into a valid Headline Press socket
    val socketSnap: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    ),
    // 2. Horizontal shake on wrong grammar attachment or wrong stroke order
    val errorReject: TweenSpec<Float> = tween(durationMillis = 280, easing = FastOutSlowInEasing),
    // 3. Elevation & scale lift when dragging a word tile from the Typesetter Tray
    val tileLift: SpringSpec<Float> = spring(stiffness = Spring.StiffnessHigh),
    // 4. "Published" / block-complete ink stamp slam
    val stampSlam: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    ),
    // 5. Gentle pulse on the active Circle-Drag stroke start dot
    val strokePulseDurationMs: Int = 900,
    // 6. Standard UI fade/expand (Word Anatomy sheet, furigana toggle)
    val standardTransition: TweenSpec<Float> = tween(durationMillis = 200)
)
```

---

## 5. Theme Accessor & Custom Primitives Pattern

### 5.1 Accessing Tokens (`MonolithTheme.kt`)
Expose a clean singleton accessor so writing styled Compose code feels as fast as writing CSS classes:

```kotlin
object MonolithTheme {
    val colors: MonolithColors
        @Composable @ReadOnlyComposable get() = LocalMonolithColors.current
    val typography: MonolithTypography
        @Composable @ReadOnlyComposable get() = LocalMonolithTypography.current
    val spacing: MonolithSpacing
        @Composable @ReadOnlyComposable get() = LocalMonolithSpacing.current
    val shapes: MonolithShapes
        @Composable @ReadOnlyComposable get() = LocalMonolithShapes.current
    val motion: MonolithMotion
        @Composable @ReadOnlyComposable get() = LocalMonolithMotion.current
}
```

### 5.2 Future-Proof Iteration Workflow
Because every screen is built strictly from `ui/components/primitives/` + `MonolithTheme`:
* **Want a brand-new visual theme?** Add a new `MonolithColors` instance in `MonolithColors.kt` (e.g., `MidnightBroadsheetColors`) and pass it to `MonolithTheme(colors = ...)`.
* **Want custom paper grain or ink-bleed shaders later?** Add a `Modifier.drawWithContent` overlay inside `MonolithCard.kt` once—every newspaper block and clipping inherits it automatically.
* **Want snappier or juicier animations?** Tune the spring damping/stiffness values inside `MonolithMotion.kt` once—every tile drag, socket snap, and stamp animation updates globally.