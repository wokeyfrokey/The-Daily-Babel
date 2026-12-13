---
description: Split a milestone into non-overlapping worker task files from .agent/workers.json and launch supervised OpenCode workers
---

## Approved Worker Models & Agent (STRICT — no substitutions)
- OpenCode Agent: `--agent build --variant low`
- Data Worker (`laboratory-workspace`, `../laboratory-workspace`): `deepseek-direct/deepseek-flash` (`--variant low`)
- KMP Worker (`app-core-kmp`, `../app-core-kmp`): `deepseek-direct/deepseek-flash` (`--variant low`)
- UI Worker (`ui-ux`, `../ui-ux`): `qwen/qwen3.8-flash` (`--variant low`)

## Execution Steps
1. Read `.agent/workers.json`, `AGENTS.md`, and only the target milestone section in `Project Specs/`.
2. Write 3 concise task files (< 35 lines each) into `.agent/tasks/`: `data.md` (`../laboratory-workspace`), `kmp.md` (`../app-core-kmp`), and `ui.md` (`../ui-ux`).
3. Each task file must specify: Goal, Target Files, Constraints (obey `.agent/tasks/AGENTS.md` incl. §4 Heartbeat Contract, 100% English output, strict directory boundaries), Verification Command, and Done Output (`DONE | EXIT=0` / `FAILED | EXIT=1` 5-line summary in `.agent/tasks/status.txt`).
4. Launch the deterministic watchdog (`.agent/scripts/watch-workers.ps1`), which stages `.agent/tasks/{AGENTS.md,task.md}`, spawns visible semicolon-free `wt -w 0` panes, monitors PIDs + `log.txt` growth, auto-restarts stalls, and writes `.agent/tasks/health_summary.txt`:
```powershell
$r = (Get-Location).Path
if (Get-Command wt -ErrorAction SilentlyContinue) {
  wt -w 0 new-tab --title "Watchdog: Workers" -d "$r" powershell -NoExit -File .agent\scripts\watch-workers.ps1
} else {
  Start-Process powershell -WorkingDirectory "$r" -WindowStyle Normal -ArgumentList "-NoExit", "-File", ".agent\scripts\watch-workers.ps1"
}
```
5. When `.agent/tasks/health_summary.txt` shows all tracks `DONE | EXIT=0`, review `..\{laboratory-workspace,app-core-kmp,ui-ux}\.agent\tasks\status.txt` and `git diff --stat`, merge `laboratory-workspace` -> `app-core-kmp` -> `ui-ux` into `main`, and run Gradle verification.

## Monitoring & Recovery
```powershell
# Watchdog health summary
Get-Content .agent/tasks/health_summary.txt -ErrorAction SilentlyContinue

# Heartbeat / final state of every worker
Get-Content ..\laboratory-workspace\.agent\tasks\status.txt, ..\app-core-kmp\.agent\tasks\status.txt, ..\ui-ux\.agent\tasks\status.txt -ErrorAction SilentlyContinue

# Live tail of a single worker; add -Wait to follow
Get-Content ..\laboratory-workspace\.agent\tasks\log.txt -Tail 20
Get-Content ..\app-core-kmp\.agent\tasks\log.txt -Tail 20
Get-Content ..\ui-ux\.agent\tasks\log.txt -Tail 20

# Running worker processes
Get-Process opencode -ErrorAction SilentlyContinue | Select-Object Id, StartTime, CPU
```
