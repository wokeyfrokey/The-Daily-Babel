---

## Addendum: UI Styling & Design System Note (`04_DESIGN_AND_STYLING_SPEC.md`)

Before generating any Jetpack Compose UI screens inside `clients/android-app/`, the agent **MUST** also read and follow `specs/04_DESIGN_AND_STYLING_SPEC.md`.

### Mandatory Styling Guardrails for Agent Execution
1. **Design-Token-First Rule:** Never hardcode hex colors, `dp` spacing, font families, or raw `sp` sizes inside feature screens (`ui/kana/`, `ui/therip/`, `ui/newspaper/`). Always reference centralized tokens via `MonolithTheme` (`colors`, `typography`, `spacing`, `shapes`).
2. **Stylesheet Swappability:** Keep all visual theme definitions isolated inside `ui/theme/` so the developer can swap palettes, newspaper paper/ink styles, or typography in one place without touching feature code.
3. **Centralized Motion:** Route all drag-and-drop springs, stroke-drawer feedback, and tile snap animations through `ui/theme/MonolithMotion.kt` for easy future iteration.
4. **Primitive Isolation:** Build custom visual elements (newspaper cards, draggable word tiles, red-pen underlines, furigana ruby text) as reusable wrappers inside `ui/components/primitives/` rather than styling raw Material 3 composables inline.