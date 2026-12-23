# The Daily Babel — Multi-Agent Orchestration Rules

## 1. Language & Output Rule (MANDATORY)
- Output **100% of all responses, thoughts, progress updates, commit messages, and code comments in English only**. Never emit Chinese characters anywhere.

## 2. Worktree & Directory Ownership (Zero Collision Rule)
- **`main` (`The-Daily-Babel/` — Lead Architect / Antigravity):** Owns `specs/`, `BabelDatabase.sq`, Koin DI wiring (`clients/android-app/.../di/`), `assets/daily_babel.db`, merge integration, and final audit gates.
- **`laboratory-workspace` (`../laboratory-workspace` — Data Worker / DeepSeek):** Owns `laboratory/` and `verifier/` (and `clients/android-app/src/main/res/font/` if needed). Never modify `.kt` or `.sq` files.
- **`app-core-kmp` (`../app-core-kmp` — KMP Worker / DeepSeek):** Owns `shared/` (`shared/src/commonMain/` and `shared/src/androidMain/`) only. Never modify `BabelDatabase.sq`, `laboratory/`, `verifier/`, or `clients/android-app/src/main/kotlin/.../ui/`.
- **`ui-ux` (`../ui-ux` — UI Worker / Qwen):** Owns `clients/android-app/src/main/kotlin/.../ui/` and `res/` only. Never modify `shared/`, `laboratory/`, or `verifier/`.

### 2.1 Approved Worker Models & Low-Effort Rule (STRICT)
- **Data (`laboratory-workspace`) & KMP (`app-core-kmp`):** `--agent build -m deepseek-direct/deepseek-flash --variant low`
- **UI (`ui-ux`):** `--agent build -m qwen/qwen3.8-flash --variant low`
- **Why `--variant low` is enforced:** The orchestrator already supplies exact target files, line-level specs, and verification commands in `.agent/tasks/<track>.md`, so workers must execute deterministically without spending extra reasoning tokens re-planning architecture.

### 2.2 Orchestrator Integration Exception (Colab packaging + execution tooling on `main`)
The Lead Architect on `main` owns the Google Colab **build/transport/attestation tooling**, even though it lives inside `laboratory/` and `verifier/` (which section 2 assigns to the Data Worker). Approved scope of this exception:
- `laboratory/temp/` (`prepare_colab_bundle.bat`, `make_manifest.py`, `COLAB_SETUP.md`),
- `laboratory/packs/ja/notebooks/*.ipynb` and `laboratory/packs/ja/COLAB_RUNBOOK.md`,
- `.gitignore` rules for the above,
- comment/docstring **accuracy** fixes in `laboratory/packs/ja/src/download_sources.py` and `verifier/packs/ja/scripts/*` (wording only — never gate logic, thresholds, or assertions).

Explicitly **out of scope** (still Data Worker territory): content generators, gate/validator behaviour, `schema_ddl.py`, and `BabelDatabase.sq`. Workers must not edit the paths above from their own branches. After any change here, fast-forward all three worker worktrees (`git -C ..\<worktree> merge --ff-only main`) so no branch diverges from the packaging tooling.

## 3. Architectural Guardrails
- Preserve `BabelTheme`, `BabelMotion`, `BabelCard`, `BabelWordTile`, `FuriganaRubyText`, and `CircleDragCanvas` tokens (zero hardcoded `Color(0x...)`, `.dp`, `.sp`, `tween()`, or `spring()`).
- Zero Android/Java imports in `shared/src/commonMain/`.
- Zero cross-loop imports across `ui/{home,script,newspaper,therip,library}/`.
- **Chrome vs. Content Rule (amended 2026-12-23 per Figma design pass, owner decision):**
  - **Navigation Chrome (English-First Required):** Bottom nav tabs (`Home`, `Script`, `Newspaper`, `THE RIP`, `Library`), top bars (`Edition Desk`, `Editorial Hub`, `← Back to Editions`), desk headers, progress counters, hint triggers (`? Hint` / `? Close`), **task instructions/prompts, drop-zone labels (`COLUMN · WRITTEN`, `INTERVIEW · SPOKEN`), action buttons (`Reset`, `Check Placement`, `→ Column`/`→ Interview`), and slot role labels** MUST be clear, single-line English.
  - **Gameplay Content (Japanese-First Required):** Japanese headlines, sentences, word tiles, kana/kanji prompts, and in-game feedback copy stay Japanese-first (zero romaji; `QuoteVsColumn` in-game label `"引用とコラム"`), with English translations/explanations of *content* strictly inside the opt-in `? Hint` drawer (`LocalEnglishVisible`) or brand names (`The Daily Babel`, `THE RIP`).
  - **Boundary test:** If the string tells the player *how to operate* the game, it is chrome (English). If the string *is the Japanese being learned*, it is content (Japanese-first, gated English secondary).

## 4. Worker Observability & Heartbeat Contract (MANDATORY)
Every worker (`laboratory-workspace`, `app-core-kmp`, `ui-ux`) must be fully visible and trackable. Silent or hidden execution is forbidden.

### 4.1 Live Progress & Status Protocol
- **Stage markers:** Print a clear `[STAGE] <step>` line to stdout at the **start and end** of each major step, e.g.:
  - `[STAGE] START read-task`
  - `[STAGE] END read-task`
  - `[STAGE] START verification` / `[STAGE] END verification (PASS)`
- **Startup heartbeat:** Immediately upon starting, write exactly one line to `.agent/tasks/status.txt`:
  - `RUNNING | PID=<pid> | STARTED=<ISO-8601 timestamp>`
- **Milestone heartbeats:** Overwrite the status file at each major milestone:
  - `RUNNING | PID=<pid> | STARTED=<ISO> | STAGE=<step> | UPDATED=<ISO>`
- **Completion:** Overwrite the status file with a 5-line summary whose first line is `DONE | EXIT=0` (success) or `FAILED | EXIT=1` (failure):
  1. `DONE | EXIT=0` or `FAILED | EXIT=1`
  2. Files changed
  3. Verification command + result
  4. Commit hash (or `none`)
  5. Open issues / blockers (or `none`)
- `<track>` is one of `data` (`laboratory-workspace`), `kmp` (`app-core-kmp`), `ui` (`ui-ux`). Never leave a status file in `RUNNING` state on exit; on any fatal error write `FAILED | EXIT=1` before stopping.
