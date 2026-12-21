# Agentic SDLC cost ledger

Status: Active manual baseline (started in Module 3)
Date: 2026-12-21
Related: [Agentic SDLC architecture](../specs/2026-12-20-agentic-sdlc-architecture.md), [Approval Matrix](../../agentic-sdlc/approval-matrix.md), [Baseline report](agentic-sdlc-baseline.md), [Observability and cost policy](../../agentic-sdlc/observability-and-cost.md), [Develop skill](../../../.opencode/skills/sdlc-develop/SKILL.md)

Purpose: track agent-process cost and effort per Issue/phase/PR until automated usage export exists. This is a manual/structured baseline; numeric per-phase caps and kill-switch thresholds are set in Module 6 after enough entries exist. Never record secrets, tokens, card data or confidential prompts here.

## Columns

`Date | Issue | Phase/Module | Agent/Model tier | Preset/Budget | Elapsed | Usage/tokens if available | Estimated cost | Human interventions | Outcome | Notes`

- **Date:** date the work/phase completed (or last updated for in-progress rows).
- **Issue:** linked Issue (or explicit `No Issue — course branch ...` while building the SDLC itself).
- **Agent/Model tier:** implementing/reviewing role and tier (`@fast`, `@medium`, `@heavy`, orchestrator).
- **Preset/Budget:** task-start preset and selected `/budget` value (or `not selected` if none).
- **Elapsed:** wall-clock or attended time if recorded; `N/A — not instrumented` otherwise.
- **Usage/tokens:** captured usage if the harness exports it; never guess numbers.
- **Estimated cost:** from available usage/pricing only; `N/A — not exported` otherwise.
- **Human interventions:** count/type of owner review/fix/escalation gates when recorded; do not invent counts.
- **Outcome:** merged/closed/in-progress/abandoned, with PR/Issue link where available.
- **Notes:** concise evidence, eval result, retro entry or anomaly.

## Recording and stop rules

- Add/update a row per completed phase or meaningful task checkpoint; include branch/PR and retro evidence in Notes.
- Automated usage/token export is not available today; leave those cells `N/A — not exported` until capture exists. Do not fabricate cost estimates.
- **Interim cost stop rule (before numeric caps exist):** the owner selects `/budget` + `/preset` at task start per `AGENTS.md`; stop and ask before heavy-tier batches or when a run appears likely to exceed the selected budget. The owner can halt any active run. Concrete stop steps: halt the current OpenCode run; dispatch no further agents; record the partial result in the Issue and this ledger; wait for recorded owner approval to resume.
- Numeric per-phase budgets/kill-switch thresholds and monthly review are set in Module 6 after baseline data exists. The initial M6 caps are defined in [observability-and-cost.md](../../agentic-sdlc/observability-and-cost.md): soft cap 25% and hard stop 50% of the selected preset's 5-hour allowance, $0 new external model spend, plus the stop/halt/escalate steps above; recalibrate after three recorded cycles.
- Retrospective/lesson materialization is not implemented automatically from ledger rows; follow `plan-retrospectives` and the approval matrix.

## Baseline rows

| Date       | Issue                                                 | Phase/Module   | Agent/Model tier                       | Preset/Budget                   | Elapsed                | Usage/tokens if available | Estimated cost     | Human interventions                                               | Outcome                     | Notes                                                                                         |
| ---------- | ----------------------------------------------------- | -------------- | -------------------------------------- | ------------------------------- | ---------------------- | ------------------------- | ------------------ | ----------------------------------------------------------------- | --------------------------- | --------------------------------------------------------------------------------------------- |
| 2026-12-20 | No Issue — course branch `docs/agentic-sdlc-module-0` | M0 Foundations | Orchestrator; @medium/@heavy subagents | myopencode-ms-top; not selected | N/A — not instrumented | N/A — not exported        | N/A — not exported | Owner review loop + merge approval (exact count not instrumented) | Merged PR #33 (`1da05f4`)   | Retrospective Plan 15 recorded; baseline reconstructed at M3 before ledger existed.           |
| 2026-12-20 | No Issue — course branch `docs/agentic-sdlc-module-1` | M1 Planning    | Orchestrator; @medium subagents        | myopencode-ms-top; not selected | N/A — not instrumented | N/A — not exported        | N/A — not exported | Owner checkpoints + merge approval (exact count not instrumented) | Merged PR #34 (`c2db125`)   | Triage eval smoke 8/8 pass; retro Plan 16; one ready lesson queued by count not implemented.  |
| 2026-12-20 | No Issue — course branch `docs/agentic-sdlc-module-2` | M2 Design      | Orchestrator; @medium subagents        | myopencode-ms-top; not selected | N/A — not instrumented | N/A — not exported        | N/A — not exported | Owner review + merge approval (exact count not instrumented)      | Merged PR #36 (`d04b852`)   | Design eval smoke 4/4 historical + safety pass; retro Plan 17; ready lesson not materialized. |
| 2026-12-21 | No Issue — course branch `docs/agentic-sdlc-module-3` | M3 Development | Orchestrator; @medium/@heavy subagents | myopencode-ms-top; not selected | N/A — not instrumented | N/A — not exported        | N/A — not exported | Owner autopilot authorization; owner merge pending                | In progress (module branch) | Manual baseline ledger started here; cost/tokens not exported by harness.                     |

## Entry template

| Date       | Issue             | Phase/Module      | Agent/Model tier | Preset/Budget       | Elapsed            | Usage/tokens if available | Estimated cost   | Human interventions | Outcome                    | Notes        |
| ---------- | ----------------- | ----------------- | ---------------- | ------------------- | ------------------ | ------------------------- | ---------------- | ------------------- | -------------------------- | ------------ |
| YYYY-MM-DD | `<#issue / link>` | `<M0–M7 / phase>` | `<role + tier>`  | `<preset / budget>` | `<duration / N/A>` | `<counts / N/A>`          | `<amount / N/A>` | `<count/type>`      | `<merged/in-progress/...>` | `<evidence>` |
