---
description: Split a milestone into 3 worker task files and launch DeepSeek Flash and Qwen 3.8 Flash in parallel worktrees
---

## Approved Worker Models & Agent (STRICT)
- OpenCode Agent: `build`
- Data Worker (track/data): `deepseek-direct/deepseek-flash`
- KMP Worker (track/kmp): `deepseek-direct/deepseek-flash`
- UI Worker (track/ui): `qwen/qwen3.8-flash`

## Execution Steps
1. Read only the target milestone section in `Project Specs/`.
2. Write 3 concise task files (< 35 lines each) into `.agent/tasks/`: `data.md` (../babel-worker-data), `kmp.md` (../babel-worker-kmp), and `ui.md` (../babel-worker-ui).
3. Each task file must specify: Goal, Target Files, Constraints (obey `AGENTS.md`, 100% English output, strict directory boundaries), Verification Command, and Done Output (write 5-line summary to `../The-Daily-Babel/.agent/tasks/status_<track>.txt`).
4. Launch all 3 workers concurrently:
```powershell
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-data; opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/data.md'"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-kmp;  opencode run --agent build -m deepseek-direct/deepseek-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/kmp.md'"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd ..\babel-worker-ui;   opencode run --agent build -m qwen/qwen3.8-flash 'Read ../The-Daily-Babel/AGENTS.md and execute ../The-Daily-Babel/.agent/tasks/ui.md'"
```
5. When all 3 finish, read `.agent/tasks/status_*.txt` and `git diff --stat`, merge `track/data` -> `track/kmp` -> `track/ui` into `main`, and run Gradle verification.
