# General Multi-Agent Rules & Execution Policy (`AGENTS.md`)

> **Prime Directive — Prompt Sovereignty:**
> The rules in this file are **general default guardrails and baseline conventions** designed to keep multi-agent work clean, predictable, and conflict-free. However, **everything hinges upon the user's active prompt**. Whenever the user requests a different architecture, more flexible execution, fewer/more workers, different models, sequential debugging, or custom task scoping, **the user's prompt overrides these defaults immediately** without pushback.

---

## 1. How Agents Must Use This File

1. **Read Automatically on Session Start:** Both the **Lead Orchestrator** (on `main`) and any **CLI / Sub-Agent Workers** (in worktrees or local branches) read this file before planning or editing code.
2. **Apply Defaults When Unspecified:** If the user gives a high-level goal (e.g., *"Build feature X"* or *"/dispatch-workers"*), follow the default rules below (English-only output, thin control plane, isolated worktrees, approved Flash models, watchdog supervision, and dependency-order merges).
3. **Adapt Dynamically When Instructed:** If the user specifies a different approach in their prompt (e.g., *"Do this directly on `main` without worktrees,"* *"Use a single worker,"* *"Run an exploratory refactor across folders,"* or *"Use a different model/variant"*), treat the user's explicit instruction as the authoritative override for that run.
4. **Never Invent Scope:** Do not silently add features, database migrations, third-party dependencies, or UI redesigns beyond what the user's prompt and project specs explicitly request.

---

## 2. Universal Output & Hygiene Rules

* **100% English Output (STRICT):** Output all thoughts, progress markers, commit messages, status files, and code comments in **English only** unless the user explicitly asks for another language or target-language game content.
* **Spec-First Alignment:** Before modifying schemas, shared contracts, or UI design tokens, inspect the repository's specification documents (e.g., `specs/`, `Project Specs/`, `README.md`) to ensure alignment with established conventions.
* **Clean Working Trees & Secret Safety:** Never commit `.env` files, API keys, local machine paths, or temporary runtime scratchpads (keep `.agent/tasks/` gitignored across all branches and worktrees).

---

## 3. Control-Plane vs. Worker Execution Model

### A. Default Thin Control Plane (Lead Orchestrator on `main`)
* **Role:** Decomposes goals, locks shared contracts/schemas on `main` first, writes concise task briefs (`< 35` lines), launches workers via the deterministic watchdog, audits 5-line summaries + `git diff --stat`, and merges verified branches in dependency order.
* **Token Discipline:** Avoid ingesting massive raw logs or writing repetitive boilerplate directly when delegating to workers—unless the user explicitly asks the orchestrator to handle the task directly.

### B. Default Parallel Worker Roster (Max 3 Workers Unless Overridden)
When executing `/dispatch-workers` (or parallel worktree tasks), default to **at most 3 non-overlapping tracks** covering **Building**, **Testing**, and/or **Auditing**:
* **OpenCode CLI Agent:** `--agent build`
* **Smart Implementation / Core Logic / Testing (`track1`, `track2`):**
  * `deepseek-direct/deepseek-flash` with `--variant low` (high coding accuracy with controlled reasoning cost)
* **Fast UI / Boilerplate / Independent Auditing (`track3`):**
  * `qwen/qwen3.8-flash` with `--variant low` (ultra-fast, low-cost execution and read-only verification)

*(If the user's prompt specifies a 1-worker, 2-worker, or custom-model workflow, follow the user's prompt.)*

---

## 4. Worktree Isolation & Contract-First Boundaries

1. **Freeze Shared Contracts First:** Schemas, API/JSON payload contracts, DI wiring, and global config belong to `main` (the Hub) and must be agreed upon before parallel branches modify dependent code.
2. **Non-Overlapping Directory Ownership:** Each worktree defined in `.agent/workers.json` owns only its assigned directories (`owns`). Workers must never modify files outside their owned paths unless explicitly authorized by the user's prompt.
3. **Self-Contained Local Task Files:** Copy `AGENTS.md` and the track's `task.md` into `<worktree>/.agent/tasks/` before launching CLI workers so workers operate completely inside their own directory without triggering cross-directory permission prompts.
4. **Dependency-Order Integration:** Merge completed worktrees back into `main` in dependency order (e.g., `data/backend` $\rightarrow$ `core/domain` $\rightarrow$ `ui/client`), run the project's full test/build verification on `main`, and fast-forward all worktrees (`git merge main`).

---

## 5. Observability, Watchdog Supervision & Completion Gates

1. **Watchdog-First Launching:** Whenever running parallel CLI workers, launch them through `.agent/scripts/watch-workers.ps1` (reading `.agent/workers.json`) rather than unmonitored fire-and-forget terminals, so PIDs, `log.txt` stall detection, and automatic retries are handled deterministically.
2. **Worker Heartbeat Protocol (MANDATORY for CLI Workers):**
   * Emit `[STAGE] START <step>` and `[STAGE] END <step> (PASS|FAIL)` markers to stdout.
   * Write `RUNNING | PID=<pid> | STARTED=<ISO-8601>` to local `.agent/tasks/status.txt` at startup and update at major stages.
   * Overwrite `.agent/tasks/status.txt` on completion with a **5-line summary** starting with `DONE | EXIT=0` (or `FAILED | EXIT=1`).
3. **Three-Tier Completion Distinction:**
   * **Implementation Complete:** Files and code exist on the worker branch.
   * **Validation Complete:** Local verification commands, unit tests, and independent audits pass.
   * **Integration Complete:** Branches are merged into `main` and end-to-end application/build tests pass.

---

## 6. Flexibility & Escalation Matrix (How to Adapt to Any Prompt)

| User Prompt Intent | How the Agent Should Adjust Behavior |
| :--- | :--- |
| **"Use `/dispatch-workers` for [Milestone/Task]"** | Run the full 3-worker parallel pipeline using `.agent/workers.json`, `deepseek-direct/deepseek-flash --variant low`, `qwen/qwen3.8-flash --variant low`, and `watch-workers.ps1`. |
| **"Just do a quick fix / handle this directly"** | Skip worktrees and watchdog fan-out; execute cleanly on the current branch with minimal overhead while still obeying English-only and spec guardrails. |
| **"Use a different split / different models / sequential steps"** | Override `.agent/workers.json` defaults for that session and follow the user's exact topology, model choices, or sequential order. |
| **"Audit / review only (do not edit)"** | Switch to read-only inspection mode (`git diff`, tests, static checks) and report defects without mutating files. |
| **"Explore options / brainstorm architecture"** | Pause rigid task-file generation; collaborate openly on trade-offs until the user locks a decision. |