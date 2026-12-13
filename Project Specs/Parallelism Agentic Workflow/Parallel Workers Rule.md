---
description: Execute up to 3 parallel workers (building, testing, auditing) using DeepSeek Flash Low and Qwen 3.8 Flash Low supervised by the deterministic watchdog
---

# Command: `/dispatch-workers` — Parallel Worker & Watchdog Execution

## 1. Strict Worker Roster & Model Policy (MAX 3 WORKERS)
Never launch more than **3 parallel workers** at once, and never substitute unapproved models:
* **OpenCode Agent:** `--agent build`
* **Smart Implementation / Core Logic / Testing (`track1`, `track2`):**
  * **Exact Model & Effort:** `deepseek-direct/deepseek-flash` with `--variant low`[cite: 1]
  * **Why & When:** Smartest for complex implementation, data pipelines, domain engines, and automated test suites, while `--variant low` keeps token costs controlled. Use for up to 2 heavy build/test tracks.
* **Fast UI / Auditing / Boilerplate (`track3`):**
  * **Exact Model & Effort:** `qwen/qwen3.8-flash` with `--variant low`[cite: 1]
  * **Why & When:** Very cheap and fast. Use for UI views, lightweight tasks, or independent read-only auditing across worktrees.
* **Control Plane (Orchestrator on `main`):** Plans specs, writes concise `< 35`-line task files, launches `watch-workers.ps1`, reviews 5-line summaries + `git diff --stat`, and merges in dependency order[cite: 1].

---

## 2. Dynamic Role Allocation (Up to 3 Tracks: Building, Testing, Auditing)
Read `.agent/workers.json` (if present) or partition the current request into **at most 3 non-overlapping tracks** spanning **building**, **testing**, and/or **auditing**:
1. **Worker 1 (`deepseek-direct/deepseek-flash --variant low`):** Primary Implementation / Backend / Data Build.
2. **Worker 2 (`deepseek-direct/deepseek-flash --variant low`):** Secondary Implementation / Core Logic / Integration Testing.
3. **Worker 3 (`qwen/qwen3.8-flash --variant low`):** UI / Presentation Implementation OR Independent Read-Only Audit & Verification Gate.

*(If fewer than 3 tracks are needed for a smaller milestone, only populate the active tracks in `.agent/workers.json`—never spawn idle workers.)*

---

## 3. Exact Parallel Code Execution & Watchdog Connection Protocol

When `/dispatch-workers` is invoked, execute these exact steps in order:

### Step 1: Load Topology & Target Spec Only
1. Read `.agent/workers.json` and `AGENTS.md` to confirm worktree paths, branches, directory ownership boundaries, and project guardrails.
2. Read only the targeted milestone/feature section in the project's spec docs—never ingest the entire codebase[cite: 1].

### Step 2: Write Self-Contained Task Briefs (`< 35 lines` each)
For each active track (`1` to `3`), write `.agent/tasks/<track.name>.md` in the repo root (which `watch-workers.ps1` copies into `<worktree>/.agent/tasks/task.md` alongside `AGENTS.md` so workers never trigger `external_directory` permission prompts[cite: 1]). Each brief must contain only:
* **Goal:** 1 sentence[cite: 1].
* **Role:** `BUILD` | `TEST` | `AUDIT`[cite: 1].
* **Target Files:** Exact file paths inside `track.owns` only (or read-only paths if `AUDIT`)[cite: 1].
* **Constraints:** Obey `.agent/tasks/AGENTS.md` (100% English output, strict directory boundaries, project design/architecture guardrails, zero unapproved files)[cite: 1].
* **Verification Command:** Exact single CLI command (`track.verifyCmd`) to run before exiting[cite: 1].
* **Heartbeat & Done Output (MANDATORY):**
  1. Immediately write `RUNNING | PID=<pid> | STARTED=<ISO-8601>` to `.agent/tasks/status.txt` inside the local worktree[cite: 1].
  2. Emit `[STAGE] START <step>` and `[STAGE] END <step> (PASS|FAIL)` markers to stdout at every major stage[cite: 1].
  3. On completion, overwrite `.agent/tasks/status.txt` with a **5-line summary** starting with `DONE | EXIT=0` (or `FAILED | EXIT=1`)[cite: 1].

### Step 3: Connect & Launch the Deterministic Watchdog (`watch-workers.ps1`)
Do **NOT** spawn raw fire-and-forget `wt` or `Start-Process` worker commands directly. Connect all active tracks through `.agent/scripts/watch-workers.ps1`, which spawns the visible semicolon-free Windows Terminal (`wt -w 0`) split panes and supervises PIDs, `log.txt` byte growth (180s stall timeout), and auto-restarts (`maxRetries: 2`) while writing `.agent/tasks/health_summary.txt`:

```powershell
$r = (Get-Location).Path
if (Get-Command wt -ErrorAction SilentlyContinue) {
  wt -w 0 new-tab --title "Watchdog: Workers" -d "$r" powershell -NoExit -File .agent\scripts\watch-workers.ps1
} else {
  Start-Process powershell -WorkingDirectory "$r" -WindowStyle Normal -ArgumentList "-NoExit", "-File", ".agent\scripts\watch-workers.ps1"
}
```

**Exact Reference Commands Executed Per Pane Inside `watch-workers.ps1`:**
* **Worker 1 (Build — DeepSeek Flash Low):**
  ```powershell
  opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read .agent/tasks/AGENTS.md and execute .agent/tasks/task.md' | Tee-Object -FilePath .agent/tasks/log.txt
  ```
* **Worker 2 (Build/Test — DeepSeek Flash Low):**
  ```powershell
  opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read .agent/tasks/AGENTS.md and execute .agent/tasks/task.md' | Tee-Object -FilePath .agent/tasks/log.txt
  ```
* **Worker 3 (UI/Audit — Qwen 3.8 Flash Low):**
  ```powershell
  opencode run --agent build -m qwen/qwen3.8-flash --variant low 'Read .agent/tasks/AGENTS.md and execute .agent/tasks/task.md' | Tee-Object -FilePath .agent/tasks/log.txt
  ```

### Step 4: Post-Watchdog Audit & Dependency-Order Merge
Once `.agent/tasks/health_summary.txt` shows all active tracks have reached `DONE | EXIT=0`:
1. Read `.agent/tasks/health_summary.txt`, each `<worktree>/.agent/tasks/status.txt`, and `git -C <worktree> diff --stat`[cite: 1].
2. Merge branches into `main` in dependency order (`build` tracks $\rightarrow$ `test`/`ui` tracks), run the repository's full test/build suite on `main`, commit, and fast-forward all worktrees (`git -C <worktree> merge main`)[cite: 1].