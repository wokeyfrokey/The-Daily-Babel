---
description: Split a milestone into 3 worker task files and launch DeepSeek Flash and Qwen 3.8 Flash in visible, logged parallel worktree panes
---

## Approved Worker Models & Agent (STRICT — no substitutions)
- OpenCode Agent: `--agent build --variant low`
- Data Worker (`laboratory-workspace`, `../laboratory-workspace`): `deepseek-direct/deepseek-flash` (`--variant low`)
- KMP Worker (`app-core-kmp`, `../app-core-kmp`): `deepseek-direct/deepseek-flash` (`--variant low`)
- UI Worker (`ui-ux`, `../ui-ux`): `qwen/qwen3.8-flash` (`--variant low`)

## Execution Steps
1. Read only the target milestone section in `Project Specs/`.
2. Write 3 concise task files (< 35 lines each) into `.agent/tasks/`: `data.md` (`../laboratory-workspace`), `kmp.md` (`../app-core-kmp`), and `ui.md` (`../ui-ux`).
3. Each task file must specify: Goal, Target Files, Constraints (obey `AGENTS.md` incl. §4 Heartbeat Contract, 100% English output, strict directory boundaries), Verification Command, and Done Output (`DONE | EXIT=0` / `FAILED | EXIT=1` 5-line summary in `../The-Daily-Babel/.agent/tasks/status_<track>.txt`).
4. Clear stale state: `Remove-Item .agent/tasks/status_*.txt, .agent/tasks/log_*.txt -ErrorAction SilentlyContinue`
5. Launch all 3 workers in **visible** panes with live log capture (run from `The-Daily-Babel/`):
```powershell
if (Get-Command wt -ErrorAction SilentlyContinue) {
  $r = (Get-Location).Path  # NOTE: wt treats ';' as its own command separator, so never put ';' in a wt command; use -d for the working dir.
  wt -w 0 new-tab -d "$r\..\laboratory-workspace" --title "Worker: Data (DeepSeek)" powershell -NoExit -Command "opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/data.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_data.txt"
  wt -w 0 split-pane -V -d "$r\..\app-core-kmp" --title "Worker: KMP (DeepSeek)" powershell -NoExit -Command "opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/kmp.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_kmp.txt"
  wt -w 0 split-pane -H -d "$r\..\ui-ux" --title "Worker: UI (Qwen)" powershell -NoExit -Command "opencode run --agent build -m qwen/qwen3.8-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/ui.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_ui.txt"
} else {
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\laboratory-workspace; opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/data.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_data.txt"
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\app-core-kmp; opencode run --agent build -m deepseek-direct/deepseek-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/kmp.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_kmp.txt"
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\ui-ux; opencode run --agent build -m qwen/qwen3.8-flash --variant low 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/ui.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_ui.txt"
}
```
6. When all 3 status files read `DONE | EXIT=0`, review `.agent/tasks/status_*.txt` and `git diff --stat`, merge `laboratory-workspace` -> `app-core-kmp` -> `ui-ux` into `main`, and run Gradle verification.

## Monitoring & Recovery
```powershell
# Heartbeat / final state of every worker
Get-Content .agent/tasks/status_*.txt

# Live tail of a single worker (data | kmp | ui); add -Wait to follow
Get-Content .agent/tasks/log_data.txt -Tail 20
Get-Content .agent/tasks/log_kmp.txt -Tail 20
Get-Content .agent/tasks/log_ui.txt -Tail 20

# Latest stage markers per worker
Select-String -Path .agent/tasks/log_*.txt -Pattern '^\[STAGE\]' | Select-Object -Last 9

# Running worker processes
Get-Process opencode -ErrorAction SilentlyContinue | Select-Object Id, StartTime, CPU
```
- **Stalled worker** (status `RUNNING` but no new log lines for > 10 min): `Stop-Process -Id <PID>` (PID from its status file), then relaunch only that track's line from Step 5.
- **Failed worker** (`FAILED | EXIT=1`): read the last 50 log lines, fix the task file, relaunch only that track.
- **Missing status file** after launch: the worker never started — check the pane for errors (bad worktree path, model auth) and relaunch.
