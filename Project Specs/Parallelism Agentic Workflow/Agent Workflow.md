# Repository Setup & Workflow Authoring Standard (`AGENT_WORKFLOW_SETUP.md`)

> **Purpose:** This document defines the standard `.agent/` directory layout, slash-command workflow format, `.agent/workers.json` configuration schema, and worktree environment setup rules for any repository using multi-agent orchestration.

---

## 1. Standard `.agent/` Repository Layout

Every orchestrated repository uses a hidden `.agent/` directory in the repository root alongside `AGENTS.md`:

```text
<repo-root>/
├── AGENTS.md                          # Universal rules, prompt sovereignty, & heartbeat contract (committed)
├── .gitignore                         # Must ignore .agent/tasks/ and local secrets
└── .agent/
    ├── workers.json                   # Project-specific worktree topology, models, & verifyCmds (committed)
    ├── scripts/
    │   └── watch-workers.ps1          # Project-agnostic deterministic watchdog supervisor (committed)
    ├── workflows/
    │   ├── dispatch-workers.md        # /dispatch-workers slash command (committed)
    │   └── <custom-workflow>.md       # Additional project slash commands (committed)
    └── tasks/                         # Runtime task briefs, logs, & health_summary.txt (GITIGNORED)
```

* **What Gets Committed (`git add`):** `AGENTS.md`, `.agent/workers.json`, `.agent/scripts/*.ps1`, and `.agent/workflows/*.md`.
* **What Must Be Gitignored (`.gitignore`):** `.agent/tasks/` in both `main` and every sibling worktree so runtime logs (`log.txt`), heartbeats (`status.txt`), and `health_summary.txt` never pollute `git status`[cite: 1, 3, 4].

---

## 2. How to Author Slash-Command Workflows (`.agent/workflows/*.md`)

Any Markdown file placed inside `.agent/workflows/` (or globally in `~/.gemini/antigravity/global_workflows/`) is automatically registered as a `/<filename>` slash command[cite: 4].

### Required Workflow File Template
Every workflow file **must** begin with YAML frontmatter containing a single-line `description`:

```markdown
---
description: Short 1-line summary shown in the slash-command autocomplete menu
---

# Command: `/<workflow-name>`

## Inputs & Preconditions
- Specify what files, specs, or arguments the agent should read before acting.

## Execution Steps
1. **Step 1:** Concrete, deterministic action.
2. **Step 2:** Verification or delegation step.
3. **Step 3:** Exit / merge / reporting gate.
```

### Workflow Authoring Rules for Lead Agents
1. **Keep Workflows Thin & Deterministic:** Never instruct an agent to ingest the entire repository. Point it to `.agent/workers.json`, `AGENTS.md`, and targeted spec sections[cite: 1, 2, 3].
2. **Semicolon-Free Windows Terminal (`wt.exe`) Commands:** When launching Windows Terminal panes (`wt -w 0 new-tab` / `split-pane`), never put raw `;` inside the `wt` argument list (because `wt` treats `;` as its own command delimiter)[cite: 3, 4]. Encapsulate logic inside a `.ps1` script or single-quoted string.
3. **Local Worktree Self-Containment:** Before launching external CLI workers (`opencode run`), always copy `AGENTS.md` and the worker's task brief into `<worktree>/.agent/tasks/` so workers never trigger `external_directory` permission prompts[cite: 1, 2, 3, 4].

---

## 3. `.agent/workers.json` Configuration Schema

When setting up a new repository (or adding tracks), generate `.agent/workers.json` using this exact schema:

```json
{
  "projectName": "<RepoName>",
  "agent": "build",
  "variant": "low",
  "pollSeconds": 15,
  "stallTimeoutSeconds": 180,
  "maxRetries": 2,
  "localEnvFiles": [".env", "local.properties"],
  "tracks": [
    {
      "name": "track1",
      "role": "BUILD",
      "worktreeDir": "../<repo>-track1",
      "branch": "track/track1",
      "model": "deepseek-direct/deepseek-flash",
      "title": "Worker 1: Build",
      "owns": ["src/core/", "src/data/"],
      "verifyCmd": "<single CLI test/build command>"
    },
    {
      "name": "track2",
      "role": "TEST",
      "worktreeDir": "../<repo>-track2",
      "branch": "track/track2",
      "model": "deepseek-direct/deepseek-flash",
      "title": "Worker 2: Test",
      "owns": ["tests/"],
      "verifyCmd": "<single CLI test command>"
    },
    {
      "name": "track3",
      "role": "AUDIT",
      "worktreeDir": "../<repo>-track3",
      "branch": "track/track3",
      "model": "qwen/qwen3.8-flash",
      "title": "Worker 3: UI / Audit",
      "owns": ["src/ui/"],
      "verifyCmd": "<single CLI lint/compile command>"
    }
  ]
}
```

### Schema Field Reference
* `tracks` **(Max 3 by default):** Each track defines an isolated Git worktree (`worktreeDir`), dedicated branch (`branch`), approved model (`deepseek-direct/deepseek-flash` or `qwen/qwen3.8-flash`), strict directory ownership (`owns`), and local verification command (`verifyCmd`)[cite: 1, 2, 3].
* `localEnvFiles`: Gitignored local configuration files (e.g., `local.properties`, `.env`) that must be copied from `main` into each worktree during provisioning so local builds and tests succeed inside sibling directories[cite: 3, 4].
* `stallTimeoutSeconds` / `maxRetries`: Watchdog thresholds (`180s` log-stall detection and `2` automatic relaunches per track)[cite: 2, 3].

---

## 4. Worktree Provisioning & Sync Checklist

Whenever initializing or resetting worktrees for a repository:
1. **Prune Stale Metadata:** Run `git worktree prune`[cite: 3, 4].
2. **Attach or Create Sibling Worktrees:** For each track in `.agent/workers.json`, run `git worktree add <worktreeDir> <branch>` (adding `-b <branch>` if the branch does not exist yet)[cite: 3, 4].
3. **Sync With `main`:** Fast-forward every worktree (`git -C <worktreeDir> merge main`)[cite: 3, 4].
4. **Copy Local Env Files & Verify `.gitignore`:** Copy every file listed in `localEnvFiles` (if present in `main`) into each `<worktreeDir>`, and confirm `.agent/tasks/` is ignored in every worktree[cite: 1, 3, 4].