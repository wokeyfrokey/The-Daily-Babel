# Specification 11: Japanese-First Parallel Execution Roadmap (3 Persistent Worktree Lanes)

## 1. Scope & Persistent Worktree Topology

### Scope Focus: Japanese v1.0 (`ja`, JLPT N5–N1)
* **Active Build Target:** Full Japanese proficiency ladder (**92 Kana + JLPT N5 through N1**), offline-first SQLite (`daily_babel.db`), Dual-Track SM-2, Kumon scaffolding fade, 6 newspaper minigames, and **THE RIP** stroke/edge-case lab.
* **Future-Language Readiness (Dormant Skeletons Only):** `language_code = 'ja'` and empty `laboratory/packs/{de,fr,it,zh}/.gitkeep` + `verifier/packs/{de,fr,it,zh}/.gitkeep` placeholders stay in place so future language projects plug in cleanly, with **zero** non-Japanese parsing or UI work during v1.0.

### The 3 Persistent Worktree Workers (Long-Lived Branches)
Instead of creating and deleting throwaway branches every few days, you maintain **3 permanent sibling worktree folders** that advance milestone-by-milestone and synchronize with `main` at each integration gate:

```text
JapaneseLearningGame/
├── The-Daily-Babel/          ──▶ Branch: main              (Integration Hub & Contract Freeze)
├── babel-worker-data/        ──▶ Branch: track/data        (Worker 1: laboratory/, verifier/, assets/, fonts)
├── babel-worker-kmp/         ──▶ Branch: track/kmp         (Worker 2: shared/src/commonMain & androidMain)
└── babel-worker-ui/          ──▶ Branch: track/ui          (Worker 3: clients/android-app/src/main/kotlin/.../ui/)