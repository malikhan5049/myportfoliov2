# Observability and cost governance policy

Date: 2026-12-21
Status: Draft for approval
Related: [Cost ledger](../superpowers/reports/agentic-sdlc-cost-ledger.md), [Maintenance playbook](maintenance.md), [Architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [Approval Matrix](approval-matrix.md), [Evals](../../scripts/evals/README.md)

Purpose: define the M6 baseline for agent-process observability, cost tracking, initial numeric guardrails and monthly review. No new telemetry platform or paid model provider is introduced. A product/app runtime observability stack was not assessed in the baseline and is out of scope for this policy.

## 1. Process metrics (structured records first)

Record metrics from existing artifacts; never add secrets/card data to reports.

| Metric                                | Definition                                                     | Source                                                             | Cadence                        |
| ------------------------------------- | -------------------------------------------------------------- | ------------------------------------------------------------------ | ------------------------------ |
| CI duration/result                    | Wall time and pass/fail of each `ci.yml` job                   | GitHub Actions run                                                 | Per PR; monthly summary        |
| Eval pass rate                        | Per-case score and seed-set pass rate by suite                 | Local eval results in `docs/agentic-sdlc/evals/*-smoke-results.md` | Per run / monthly              |
| Human interventions                   | Count and type of owner gates/fix requests/approvals           | Issue/PR comments, cost ledger                                     | Per Issue/phase                |
| Rework                                | Review fix loops, failed verifications, reopened work          | PR/task ledger, retro entries                                      | Per task/PR                    |
| Time per phase                        | Issue opened → each phase exit                                 | Issue/PR timestamps, ledger                                        | Per Issue; monthly             |
| Cost per merged PR / deployed feature | Sum estimated ledger cost & preset usage for contributing rows | Cost ledger                                                        | Monthly / per release          |
| Time to rollback                      | Detection → rollback/deploy restored                           | Incident/release record                                            | Per incident (when applicable) |

Reports can live under `docs/superpowers/reports/`; keep observed values separate from estimates and mark `N/A — not instrumented/exported` rather than inventing numbers.

## 2. Cost ledger and calculation

- Use [`docs/superpowers/reports/agentic-sdlc-cost-ledger.md`](../superpowers/reports/agentic-sdlc-cost-ledger.md) with columns `Date | Issue | Phase/Module | Agent/Model tier | Preset/Budget | Elapsed | Usage/tokens if available | Estimated cost | Human interventions | Outcome | Notes`.
- Automated token/cost export is not available today; do not fabricate values. When usage export exists, record tokens/cost per Issue/phase; otherwise manual `N/A — not exported` and owner-selected preset/budget are recorded for every task.
- Billing guardrail: **$0 additional external model spend** — only models/providers available through the owner-selected OpenCode configuration/preset; no extra paid LLM keys in CI or scripts.

## 3. Initial numeric caps and kill switch (M6 baseline)

Until three recorded release/maintenance cycles provide real cost data:

- **Per Issue/phase soft cap:** stop and ask the owner before usage exceeds **25%** of the selected preset's 5-hour allowance (e.g. `myopencode-ms-base`/`myopencode-ms-mid`: ≈43,300 units/5h → ≈10,825 units; `myopencode-ms-top`: ≈1,700 units/5h → ≈425 units).
- **Hard stop/kill switch:** stop the run at **50%** of the selected preset's 5-hour allowance (or immediately when the selected `/budget` is projected to be exceeded), before dispatching further agents; any heavy-tier batch requires documented owner selection/approval.
- **Cost ceiling:** **$0** new external model spend/credentials; if a task cannot stay within the selected preset/budget, stop and ask rather than switching to a paid provider.
- **Kill-switch steps:** halt the current OpenCode run; dispatch no further subagents; record partial result in the Issue and cost ledger; do not resume until recorded owner approval.
- Caps apply to agent usage in this repo; `AGENTS.md` preset/budget gates and owner selected `/budget` remain authoritative if different. Recalibrate after three cycles and record the decision in the Issue/PR/ledger.

## 4. Review and change control

- Run a monthly review (or at each release/maintenance milestone): inspect ledger rows, CI/eval pass rates, interventions/rework, rollback time; record findings and any follow-ups in an Issue/Report.
- Update caps/kill-switch thresholds, routing presets or eval thresholds only with recorded owner approval and eval evidence where required.
- Retrospective-derived process improvements follow `plan-retrospectives` consent/batch/materialization gates.
- Open telemetry/usage export, dashboards and app runtime observability remain deferred follow-ups; do not claim them until implemented and verified.
