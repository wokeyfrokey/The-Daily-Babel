---
description: Split a milestone into 3 worker task files and launch DeepSeek Flash and Qwen 3.8 Flash in visible, logged parallel worktree panes
---

## Approved Worker Models & Agent (STRICT — no substitutions)
- OpenCode Agent: `--agent build`
- Data Worker (`track/data`, `../babel-worker-data`): `deepseek-direct/deepseek-flash`
- KMP Worker (`track/kmp`, `../babel-worker-kmp`): `deepseek-direct/deepseek-flash`
- UI Worker (`track/ui`, `../babel-worker-ui`): `qwen/qwen3.8-flash`

## Execution Steps
1. Read only the target milestone section in `Project Specs/`.
2. Write 3 concise task files (< 35 lines each) into `.agent/tasks/`: `data.md`, `kmp.md`, `ui.md`.
3. Each task file must specify: Goal, Target Files, Constraints (obey `AGENTS.md` incl. §4 Heartbeat Contract, 100% English output, strict directory boundaries), Verification Command, and Done Output (`DONE | EXIT=0` / `FAILED | EXIT=1` 5-line summary in `../The-Daily-Babel/.agent/tasks/status_<track>.txt`).
4. Clear stale state: `Remove-Item .agent/tasks/status_*.txt, .agent/tasks/log_*.txt -ErrorAction SilentlyContinue`
5. Launch all 3 workers in **visible** panes with live log capture (run from `The-Daily-Babel/`):
```powershell
if (Get-Command wt -ErrorAction SilentlyContinue) {
  wt -w 0 new-tab --title "Worker: Data (DeepSeek)" powershell -NoExit -Command "cd ..\babel-worker-data; opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/data.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_data.txt"
  wt -w 0 split-pane -V --title "Worker: KMP (DeepSeek)" powershell -NoExit -Command "cd ..\babel-worker-kmp; opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/kmp.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_kmp.txt"
  wt -w 0 split-pane -H --title "Worker: UI (Qwen)" powershell -NoExit -Command "cd ..\babel-worker-ui; opencode run --agent build -m qwen/qwen3.8-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/ui.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_ui.txt"
} else {
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-data; opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/data.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_data.txt"
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-kmp; opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/kmp.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_kmp.txt"
  Start-Process powershell -WindowStyle Normal -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-ui; opencode run --agent build -m qwen/qwen3.8-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/ui.md' 2>&1 | Tee-Object -FilePath ../The-Daily-Babel/.agent/tasks/log_ui.txt"
}
```
6. When all 3 status files read `DONE | EXIT=0`, review `.agent/tasks/status_*.txt` and `git diff --stat`, merge `track/data` -> `track/kmp` -> `track/ui` into `main`, and run Gradle verification.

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
