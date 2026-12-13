# Portable Multi-Agent Git Worktree Orchestrator Setup

> **Agent Instruction:** When the user asks you to set up or bootstrap multi-agent orchestration using this document, inspect the current repository structure, infer the natural architectural tracks (e.g., `data`/`backend`, `core`/`domain`, `ui`/`frontend`), and generate all required configuration, scripts, and workflow files listed below—tailored to this repository's actual folders, branches, and build commands.

---

## 1. Architecture Overview

This setup turns the primary IDE/CLI model into a **thin, low-token Control Plane (Orchestrator)** on `main` while delegating heavy implementation to **parallel external CLI workers** (`opencode run`) isolated inside sibling **Git worktrees**, supervised by a **deterministic PowerShell watchdog (`watch-workers.ps1`)** that consumes zero LLM tokens while polling.

* **Orchestrator (`main` in repo root):** Decomposes milestones, writes concise `< 35`-line task briefs, launches the deterministic watchdog, audits 5-line status summaries + `git diff --stat`, and merges branches in dependency order. Never reads huge logs or writes bulk boilerplate.
* **Parallel Workers (`../<worktree>` on `<branch>`):** Execute strictly inside their own worktree directory and owned paths, reading local `.agent/tasks/AGENTS.md` and `.agent/tasks/task.md` (zero cross-directory permission prompts) and writing `.agent/tasks/status.txt` + `.agent/tasks/log.txt`.
* **Deterministic Watchdog (`.agent/scripts/watch-workers.ps1`):** Reads `.agent/workers.json`, spawns visible Windows Terminal (`wt.exe`) split panes, monitors PIDs and `log.txt` byte growth every 15s, auto-restarts crashed or stalled workers (up to `maxRetries`), and writes `.agent/tasks/health_summary.txt`.

---

## 2. Bootstrap Execution Checklist (For the Agent to Run)

When initializing a repository with this blueprint, execute these 6 steps in order:

### Step 1: Analyze Repository Topology
1. Run `git status`, `git branch -a`, and `git worktree list` to check existing branches and worktrees.
2. Inspect the top-level directory tree to partition the codebase into **2 to 4 non-overlapping ownership tracks** (e.g., `backend`/`data`, `core`/`shared`, `ui`/`client`).
3. Check available OpenCode models/agents if needed (`opencode models`, `opencode agent list`), defaulting to `--agent build` and fast coding models (`deepseek-direct/deepseek-flash`, `qwen/qwen3.8-flash`, or project-configured equivalents).

### Step 2: Create Directory Structure & `.gitignore` Rules
Create `.agent/scripts/`, `.agent/workflows/`, and `.agent/tasks/` in the repository root, and ensure `.agent/tasks/` is ignored in `.gitignore` (both in `main` and inside every worktree).

### Step 3: Generate `.agent/workers.json` (Project-Specific Topology Config)
Create `.agent/workers.json` defining this repository's tracks, worktree paths, branches, models, and owned directories:

```json
{
  "projectName": "<REPO_NAME>",
  "agent": "build",
  "variant": "low",
  "pollSeconds": 15,
  "stallTimeoutSeconds": 180,
  "maxRetries": 2,
  "tracks": [
    {
      "name": "track1",
      "worktreeDir": "../<repo>-worker-1",
      "branch": "track/track1",
      "model": "deepseek-direct/deepseek-flash",
      "title": "Worker 1: <Track1 Label>",
      "owns": ["<dir1>/", "<dir2>/"],
      "verifyCmd": "<single CLI verification command>"
    },
    {
      "name": "track2",
      "worktreeDir": "../<repo>-worker-2",
      "branch": "track/track2",
      "model": "qwen/qwen3.8-flash",
      "title": "Worker 2: <Track2 Label>",
      "owns": ["<dir3>/"],
      "verifyCmd": "<single CLI verification command>"
    }
  ]
}
```

### Step 4: Generate `AGENTS.md` (Shared House Rules & Heartbeat Contract)
Create or update `AGENTS.md` in the repository root with:
1. **Language Rule:** Output 100% of responses, thoughts, commit messages, and comments in English only.
2. **Directory Ownership Boundaries:** Exact list of what `main` owns (schemas, DI wiring, lockfiles, merges) vs. what each track in `.agent/workers.json` owns. Workers must never modify files outside `owns`.
3. **Project Guardrails:** Architecture, design-token, and dependency rules specific to this repo.
4. **Worker Observability & Heartbeat Contract (MANDATORY):**
   * Print `[STAGE] START <step>` and `[STAGE] END <step> (PASS|FAIL)` to stdout at major steps.
   * On startup, write `RUNNING | PID=<pid> | STARTED=<ISO-8601>` to `.agent/tasks/status.txt` (inside the worker's own worktree).
   * Overwrite `.agent/tasks/status.txt` at major milestones: `RUNNING | PID=<pid> | STARTED=<ISO> | STAGE=<step> | UPDATED=<ISO>`.
   * Upon completion (or fatal error), overwrite `.agent/tasks/status.txt` with a **5-line summary**:
     1. `DONE | EXIT=0` (or `FAILED | EXIT=1`)
     2. `Files changed: <list>`
     3. `Verification: <command> -> <PASS/FAIL>`
     4. `Commit: <hash or none>`
     5. `Blockers: <none or details>`

### Step 5: Generate `.agent/scripts/watch-workers.ps1` (Project-Agnostic Supervisor)
Save this exact project-agnostic supervisor script to `.agent/scripts/watch-workers.ps1`:

```powershell
param(
    [string]$ConfigPath = ".agent\workers.json"
)

if (-not (Test-Path $ConfigPath)) {
    Write-Error "Missing $ConfigPath. Create .agent/workers.json first."
    exit 1
}

$RepoRoot = (Get-Location).Path
$Cfg      = Get-Content $ConfigPath -Raw | ConvertFrom-Json
$PollSec  = if ($Cfg.pollSeconds) { [int]$Cfg.pollSeconds } else { 15 }
$StallSec = if ($Cfg.stallTimeoutSeconds) { [int]$Cfg.stallTimeoutSeconds } else { 180 }
$MaxRetry = if ($Cfg.maxRetries) { [int]$Cfg.maxRetries } else { 2 }
$Agent    = if ($Cfg.agent) { $Cfg.agent } else { "build" }
$Variant  = if ($Cfg.variant) { $Cfg.variant } else { "low" }

$State = @{}
foreach ($t in $Cfg.tracks) {
    $State[$t.name] = @{
        Retries      = 0
        LastLogSize  = -1
        LastProgress = Get-Date
        Finished     = $false
    }
}

function Launch-WorkerPane($track, [int]$index, [bool]$isRetry) {
    $workDir = [IO.Path]::GetFullPath((Join-Path $RepoRoot $track.worktreeDir))
    if (-not (Test-Path $workDir)) {
        Write-Warning "[WATCHDOG] Creating missing worktree $workDir on branch $($track.branch)..."
        git worktree add "$workDir" "$($track.branch)" 2>$null
        if ($LASTEXITCODE -ne 0) {
            git worktree add "$workDir" -b "$($track.branch)"
        }
    }

    $taskDir = Join-Path $workDir ".agent\tasks"
    New-Item -ItemType Directory -Force -Path $taskDir | Out-Null

    if (Test-Path (Join-Path $RepoRoot "AGENTS.md")) {
        Copy-Item (Join-Path $RepoRoot "AGENTS.md") (Join-Path $taskDir "AGENTS.md") -Force
    }
    $srcTask = Join-Path $RepoRoot ".agent\tasks\$($track.name).md"
    if (-not (Test-Path $srcTask)) {
        Write-Error "Missing task brief: $srcTask"
        return
    }
    Copy-Item $srcTask (Join-Path $taskDir "task.md") -Force

    if (-not $isRetry) {
        Remove-Item (Join-Path $taskDir "status.txt"), (Join-Path $taskDir "log.txt") -ErrorAction SilentlyContinue
    }

    $prompt = if ($isRetry) {
        "Previous run timed out or exited early. Inspect .agent/tasks/log.txt and git status, resume from where it stopped, obey .agent/tasks/AGENTS.md, and complete .agent/tasks/task.md."
    } else {
        "Read .agent/tasks/AGENTS.md and execute .agent/tasks/task.md"
    }

    # Semicolon-free command string for Windows Terminal (wt.exe)
    $psCmd = "`$ErrorActionPreference='Continue'; opencode run --agent$Agent -m $($track.model) --variant $Variant '$prompt' | Tee-Object -FilePath .agent/tasks/log.txt"

    if (Get-Command wt -ErrorAction SilentlyContinue) {
        if ($isRetry -or$index -eq 0) {
            wt -w 0 new-tab --title "$($track.title)" -d "$workDir" powershell -NoExit -Command $psCmd
        } elseif ($index % 2 -eq 1) {
            wt -w 0 split-pane -V --title "$($track.title)" -d "$workDir" powershell -NoExit -Command $psCmd
        } else {
            wt -w 0 split-pane -H --title "$($track.title)" -d "$workDir" powershell -NoExit -Command $psCmd
        }
    } else {
        Start-Process powershell -WorkingDirectory "$workDir" -WindowStyle Normal -ArgumentList "-NoExit", "-Command", $psCmd
    }
}

for ($i = 0; $i -lt $Cfg.tracks.Count; $i++) {
    Launch-WorkerPane -track $Cfg.tracks[$i] -index $i -isRetry$false
}

Write-Host "[WATCHDOG] Monitoring $($Cfg.tracks.Count) tracks for $($Cfg.projectName) every ${PollSec}s (stall limit:${StallSec}s)..." -ForegroundColor Cyan

while ($true) {
    Start-Sleep -Seconds $PollSec
    $allDone =$true
    $summaryLines = @("PROJECT: $($Cfg.projectName) \vert{} UPDATED:$(Get-Date -Format 'o')")

    foreach ($t in$Cfg.tracks) {
        $s          =$State[$t.name]
        $workDir    = [IO.Path]::GetFullPath((Join-Path $RepoRoot$t.worktreeDir))
        $statusFile = Join-Path$workDir ".agent\tasks\status.txt"
        $logFile    = Join-Path$workDir ".agent\tasks\log.txt"

        $statusLine = if (Test-Path $statusFile) { (Get-Content$statusFile -TotalCount 1) } else { "NO_STATUS" }
        $logSize    = if (Test-Path $logFile) { (Get-Item$logFile).Length } else { 0 }

        $workerPid =$null
        if ($statusLine -match 'PID=(\d+)') {$workerPid = [int]$Matches[1] }$isAlive = ($null -ne$workerPid) -and ($null -ne (Get-Process -Id$workerPid -ErrorAction SilentlyContinue))

        if ($statusLine -match '^DONE \Vert{} EXIT=0') {$s.Finished = $true$summaryLines += "$($t.name): DONE (retries=$($s.Retries))"
            continue
        }

        $allDone =$false

        if ($logSize -ne $s.LastLogSize) {$s.LastLogSize  = $logSize$s.LastProgress = Get-Date
        }
        $idleSec = [int]((Get-Date) -$s.LastProgress).TotalSeconds

        if (-not $isAlive -and$idleSec -gt 20) {
            if ($s.Retries -lt $MaxRetry) {$s.Retries++
                Write-Host "[WATCHDOG] $($t.name) exited early ($statusLine). Relaunching ($($s.Retries)/$MaxRetry)..." -ForegroundColor Yellow
                Launch-WorkerPane -track $t -index 0 -isRetry $true$s.LastProgress = Get-Date
                $summaryLines += "$($t.name): RELAUNCHED ($($s.Retries)/$MaxRetry)"
            } else {
                $summaryLines += "$($t.name): FAILED_MAX_RETRIES ($statusLine)"
            }
        } elseif ($isAlive -and $idleSec -ge$StallSec) {
            Write-Host "[WATCHDOG] $($t.name) stalled for ${idleSec}s (PID$workerPid). Restarting..." -ForegroundColor Red
            Stop-Process -Id $workerPid -Force -ErrorAction SilentlyContinue
            if ($s.Retries -lt $MaxRetry) {$s.Retries++
                Launch-WorkerPane -track $t -index 0 -isRetry $true$s.LastProgress = Get-Date
                $summaryLines += "$($t.name): RESTARTED_AFTER_STALL ($($s.Retries)/$MaxRetry)"
            } else {
                $summaryLines += "$($t.name): STALLED_MAX_RETRIES"
            }
        } else {
            $summaryLines += "$($t.name): HEALTHY | pid=$workerPid \vert{} idle=${idleSec}s | log=${logSize}B \vert{}$statusLine"
        }
    }

    $summaryLines \vert{} Set-Content -Encoding UTF8 (Join-Path$RepoRoot ".agent\tasks\health_summary.txt")
    Clear-Host
    $summaryLines \vert{} ForEach-Object { Write-Host$_ }

    if ($allDone) {
        Write-Host "[WATCHDOG] All tracks completed cleanly (DONE | EXIT=0)." -ForegroundColor Green
        break
    }
}
```

### Step 6: Generate `.agent/workflows/dispatch-workers.md` & Provision Worktrees
Save this slash-command workflow to `.agent/workflows/dispatch-workers.md`:

```markdown
---
description: Split a milestone into non-overlapping worker task files from .agent/workers.json and launch supervised OpenCode workers
---

## Execution Steps
1. **Load Project Topology:** Read `.agent/workers.json` and `AGENTS.md` to get active tracks, worktree paths, directory ownership boundaries, approved models, and guardrails.
2. **Read Targeted Specs Only:** Read only the requested milestone/feature section in the project's spec docs—never ingest the entire codebase.
3. **Write Concise Task Files (`< 35 lines` each) into `.agent/tasks/<track.name>.md`:**
   For every active track in `.agent/workers.json`, write `.agent/tasks/<track.name>.md` containing only:
   - **Goal:** 1 sentence.
   - **Target Files:** Exact file paths inside `track.owns` only.
   - **Constraints:** Obey `.agent/tasks/AGENTS.md` (100% English output, strict directory boundaries, project guardrails).
   - **Verification Command:** Exact single CLI command (`track.verifyCmd`) to verify before exiting.
   - **Done Output:** Write `RUNNING | PID=<pid> | STARTED=<ISO>` to `.agent/tasks/status.txt` at start, emit `[STAGE]` markers, and overwrite `.agent/tasks/status.txt` upon completion with a 5-line summary starting with `DONE | EXIT=0` (or `FAILED | EXIT=1`).
4. **Launch Supervised Watchdog:** Start the deterministic supervisor in Windows Terminal (or background PowerShell):
   ```powershell
   $r = (Get-Location).Path
   if (Get-Command wt -ErrorAction SilentlyContinue) {
     wt -w 0 new-tab --title "Watchdog: Workers" -d "$r" powershell -NoExit -File .agent\scripts\watch-workers.ps1
   } else {
     Start-Process powershell -WorkingDirectory "$r" -WindowStyle Normal -ArgumentList "-NoExit", "-File", ".agent\scripts\watch-workers.ps1"
   }
   ```
5. **Merge & Verify When Watchdog Reports All `DONE | EXIT=0`:**
   - Read `.agent/tasks/health_summary.txt`, each `<worktree>/.agent/tasks/status.txt`, and `git -C <worktree> diff --stat`.
   - Merge each track branch into `main` in `.agent/workers.json` dependency order.
   - Run the repository's full build/test suite on `main`, commit, and fast-forward all worktrees (`git -C <worktree> merge main`).
```

Finally, run `git worktree prune`, create/attach each worktree defined in `.agent/workers.json`, fast-forward them with `main`, copy any gitignored local environment files (such as `local.properties` or `.env.example` templates if needed), and print a confirmation summary of all created files and `git worktree list`.