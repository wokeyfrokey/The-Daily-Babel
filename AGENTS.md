# The Daily Babel — Multi-Agent Orchestration Rules

## 1. Language & Output Rule (MANDATORY)
- Output **100% of all responses, thoughts, progress updates, commit messages, and code comments in English only**. Never emit Chinese characters anywhere.

## 2. Worktree & Directory Ownership (Zero Collision Rule)
- **`main` (`The-Daily-Babel/` — Lead Architect / Antigravity):** Owns `specs/`, `BabelDatabase.sq`, Koin DI wiring (`clients/android-app/.../di/`), `assets/daily_babel.db`, merge integration, and final audit gates.
- **`track/data` (`../babel-worker-data` — Worker 1 / DeepSeek):** Owns `laboratory/packs/ja/`, `verifier/packs/ja/`, and `clients/android-app/src/main/res/font/` only. Never modify `.kt` or `.sq` files.
- **`track/kmp` (`../babel-worker-kmp` — Worker 2 / DeepSeek):** Owns `shared/src/commonMain/` and `shared/src/androidMain/` only. Never modify `BabelDatabase.sq`, `laboratory/`, `verifier/`, or `clients/android-app/src/main/kotlin/.../ui/`.
- **`track/ui` (`../babel-worker-ui` — Worker 3 / Qwen):** Owns `clients/android-app/src/main/kotlin/.../ui/` and `res/` only. Never modify `shared/`, `laboratory/`, or `verifier/`.

## 3. Architectural Guardrails
- Preserve `BabelTheme`, `BabelMotion`, `BabelCard`, `BabelWordTile`, `FuriganaRubyText`, and `CircleDragCanvas` tokens (zero hardcoded `Color(0x...)`, `.dp`, `.sp`, `tween()`, or `spring()`).
- Zero Android/Java imports in `shared/src/commonMain/`.
- Zero cross-loop imports across `ui/{home,script,newspaper,therip,library}/`.
- Zero English text on primary Newspaper canvases outside `LocalEnglishVisible` (`?` drawer) and brand names (`THE RIP` / masthead).

## 4. Worker Observability & Heartbeat Contract (MANDATORY)
Every worker (`track/data`, `track/kmp`, `track/ui`) must be fully visible and trackable. Silent or hidden execution is forbidden.

### 4.1 Live Progress & Status Protocol
- **Stage markers:** Print a clear `[STAGE] <step>` line to stdout at the **start and end** of each major step, e.g.:
  - `[STAGE] START read-task`
  - `[STAGE] END read-task`
  - `[STAGE] START verification` / `[STAGE] END verification (PASS)`
- **Startup heartbeat:** Immediately upon starting, write exactly one line to `../The-Daily-Babel/.agent/tasks/status_<track>.txt`:
  - `RUNNING | PID=<pid> | STARTED=<ISO-8601 timestamp>`
- **Milestone heartbeats:** Overwrite the status file at each major milestone:
  - `RUNNING | PID=<pid> | STARTED=<ISO> | STAGE=<step> | UPDATED=<ISO>`
- **Completion:** Overwrite the status file with a 5-line summary whose first line is `DONE | EXIT=0` (success) or `FAILED | EXIT=1` (failure):
  1. `DONE | EXIT=0` or `FAILED | EXIT=1`
  2. Files changed
  3. Verification command + result
  4. Commit hash (or `none`)
  5. Open issues / blockers (or `none`)
- `<track>` is one of `data`, `kmp`, `ui`. Never leave a status file in `RUNNING` state on exit; on any fatal error write `FAILED | EXIT=1` before stopping.
