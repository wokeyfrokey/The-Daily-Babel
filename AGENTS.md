# The Daily Babel — Multi-Agent Orchestration Rules

## 1. Language & Output Rule (MANDATORY)
- Output **100% of all responses, thoughts, progress updates, commit messages, and code comments in English only**. Never emit Chinese characters anywhere.

## 2. Worktree & Directory Ownership (Zero Collision Rule)
- **`main` (`The-Daily-Babel/` — Lead Architect / Antigravity):** Owns `specs/`, `BabelDatabase.sq`, Koin DI wiring (`clients/android-app/.../di/`), `assets/daily_babel.db`, merge integration, and final audit gates.
- **`track/data` (`../babel-worker-data` — Worker 1 / DeepSeek):** Owns `laboratory/packs/ja/`, `verifier/packs/ja/`, and `clients/android-app/src/main/res/font/` only. Never modify `.kt` or `.sq` files.
- **`track/kmp` (`../babel-worker-kmp` — Worker 2 / DeepSeek):** Owns `shared/src/commonMain/` and `shared/src/androidMain/` only. Never modify `BabelDatabase.sq`, `laboratory/`, `verifier/`, or `clients/android-app/src/main/kotlin/.../ui/`.
- **`track/ui` (`../babel-worker-ui` — Worker 3 / DeepSeek):** Owns `clients/android-app/src/main/kotlin/.../ui/` and `res/` only. Never modify `shared/`, `laboratory/`, or `verifier/`.

## 3. Architectural Guardrails
- Preserve `BabelTheme`, `BabelMotion`, `BabelCard`, `BabelWordTile`, `FuriganaRubyText`, and `CircleDragCanvas` tokens (zero hardcoded `Color(0x...)`, `.dp`, `.sp`, `tween()`, or `spring()`).
- Zero Android/Java imports in `shared/src/commonMain/`.
- Zero cross-loop imports across `ui/{home,script,newspaper,therip,library}/`.
- Zero English text on primary Newspaper canvases outside `LocalEnglishVisible` (`?` drawer) and brand names (`THE RIP` / masthead).