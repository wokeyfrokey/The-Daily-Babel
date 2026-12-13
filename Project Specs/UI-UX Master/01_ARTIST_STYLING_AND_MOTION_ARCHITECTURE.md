# Artist-Open UI & Styling Architecture (`01_ARTIST_STYLING_AND_MOTION_ARCHITECTURE.md`)

## 1. Core Principle: Coding Agents Are NOT the Artist
Coding agents must never invent custom visual styles, decorative illustrations, bespoke color palettes, or opinionated animations. All visual, typographic, spacing, shape, and motion decisions belong exclusively to the creator/artist.

## 2. Token-Driven & Unopinionated Surface Contract
- **Tokens Only:** Every UI screen and component must consume `BabelTheme` (`colors`, `typography`, `spacing`, `shapes`) and `BabelMotion` tokens exclusively—zero hardcoded `Color(0x...)`, `.dp`, `.sp`, `FontFamily`, `tween()`, or `spring()` literals.
- **Clean Slot Hooks (`ui/components/slots/`):** Expose clean, unopinionated composable slots (e.g., character portrait slots, stamp/badge slots, newsprint header slots) so the artist can drop in illustrations, custom shaders, or character personality without touching business logic or `StateHolder`s.
- **Motion:** Use `BabelMotion` defaults (`Enter`/`Exit`, `Press`, `Stamp`) cleanly without ad-hoc physics or decorative flourish.
