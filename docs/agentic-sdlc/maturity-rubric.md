# Agentic SDLC maturity rubric

Date: 2026-12-21
Status: Draft for owner assessment
Related: [Agentic SDLC operating manual](../superpowers/reports/agentic-sdlc-operating-manual.md), [Architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [Approval Matrix](approval-matrix.md), [Cost ledger](../superpowers/reports/agentic-sdlc-cost-ledger.md)

Purpose: score each SDLC phase (Planning & requirements, Design, Development, Testing & QA, Deployment, Maintenance) and each control layer (L1–L8) on a 0–4 scale using evidence, not aspiration. Scores are provisional until the owner records them; raise the next level only when the evidence exists and is linked.

## Levels

| Level                              | State                                                          | Evidence expectations                                                                                                                                                                |
| ---------------------------------- | -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **L0 — Ad hoc**                    | Chat-only/manual; no durable record                            | No templates/contracts; actions untraceable.                                                                                                                                         |
| **L1 — Documented**                | Process and artifacts documented                               | Spec/ADR/plan/checklists/runbooks exist and are linked; owner gates described.                                                                                                       |
| **L2 — Assisted**                  | Agents draft/triage/design/implement with deterministic checks | Skills exist; CI/validators run deterministically; human still performs most analysis; tools not fully enforced.                                                                     |
| **L3 — Gated autonomous**          | Agents run each phase end-to-end inside recorded gates         | Issue root → spec → ADR → plan → PR → CI/review → owner merge; independent producer≠grader; security/owner gates enforced; retro recorded per branch.                                |
| **L4 — Measured & self-improving** | Outcomes measured and fed back                                 | Evals/cost/CI/reliability metrics tracked with thresholds; production failures/lessons become regression/eval cases; routing/caps/rules updated with recorded approval and evidence. |

## Assessment questions by layer

| Layer                                  | What to prove                                           | Level 1                            | Level 2                                                        | Level 3                                                                       | Level 4                                                         |
| -------------------------------------- | ------------------------------------------------------- | ---------------------------------- | -------------------------------------------------------------- | ----------------------------------------------------------------------------- | --------------------------------------------------------------- |
| **L1 Orchestration & topology**        | Named roles, handoffs, producer ≠ grader                | Roles/gates documented             | Skills for triage/design/develop/review exist                  | Phase workflow runs end-to-end on an Issue with owner gates                   | Handoff/rework metrics tune roles/handoffs                      |
| **L2 Tools & action plane**            | Least-privilege tools, paths, commands                  | Policy documented                  | Skills + worktree/CI guardrails constrain actions              | Action history auditable; gated actions have recorded approval                | Machine-enforced permissions/allowlists proven                  |
| **L3 State & context**                 | Issue root, trace chain, context handoff, compaction    | Templates/ADR store/specs linked   | Issue/DoR + spec/ADR/plan artifacts used                       | Every phase links Issue→spec→ADR→plan→PR→deploy→retro                         | Trace quality and context handoff measured/improved             |
| **L4 Guardrails, identity & security** | Untrusted input, secrets, least privilege, supply chain | Rules/approval matrix documented   | Security checklist + secret/dependency scan in CI              | Threat/owner gates enforced on real PRs; security incidents handled           | Security metrics/eval thresholds improve continuously           |
| **L5 Evals & reliability**             | Golden tasks, rubrics, regression, safety cases         | Eval policy/rubrics drafted        | Seed cases + validators exist locally; CI validates seeds      | Eval results gate prompt/skill/AGENTS/router changes with thresholds          | Production failures feed eval suite; pass rate tracked/reviewed |
| **L6 Observability & cost**            | Metrics, ledger, budgets, kill switch                   | Metrics/ledger defined             | Manual ledger + recorded presets/caps                          | Cost/metrics recorded per Issue/PR/phase with kill-switch use tested          | Automated export/dashboards drive routing/cost optimization     |
| **L7 Release & environments**          | Repeatable release, deploy, rollback, K8s-ready         | Runbook + env contracts documented | Release preflight/build manifest + CI green; K8s manifest-only | Owner-approved release/deploy/smoke/rollback executed and recorded            | Release/rollback metrics and gates reviewed/improved            |
| **L8 Learning loop**                   | Retro → lesson → materialization                        | Retro skill/file/archive in use    | Branch-end retros + candidates/ready lessons managed           | Lessons materialized into rules/skills/evals with owner approval; trace links | Recurrence trends drive roadmap; quality improves measurably    |

## Provisional self-assessment (as of Module 7 foundation)

These scores reflect artifacts present in the repo; they do not replace the owner's recorded assessment or a real capstone run.

| Area                      | Provisional | Evidence / gap                                                                                                                                            |
| ------------------------- | ----------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Planning & requirements   | L2          | Issue Form, DoR, triage skill and triage eval seed set/validators exist; no live Issue has yet completed the new flow.                                    |
| Design                    | L2          | ADR gate/checklists, design skill, design eval seed set/validators exist; real design run pending.                                                        |
| Development               | L2          | Develop/review skills, PR template, policy, handoff, cost ledger; end-to-end Issue→PR with independent review still pending capstone.                     |
| Testing & QA              | L2          | Minimal CI, security scan, format/validator/eval tests; actual CI app-matrix run depends on merge/GitHub run; full code/review eval harness pending.      |
| Deployment                | L2          | Release runbook, manual preflight workflow, manifest and Skaffold update; Compose deploy/smoke/rollback/K8s validation not yet executed in this phase.    |
| Maintenance               | L1–L2       | Maintenance/incident playbook, metrics/cost policy, Dependabot decision; incident drill pending.                                                          |
| **L1 Orchestration**      | L2          | Four SDLC skills + logical roles; completion metrics pending capstone.                                                                                    |
| **L2 Tools/actions**      | L2          | Policy + worktree/CI guardrails; no machine-enforced OpenCode permissions yet.                                                                            |
| **L3 State/context**      | L3          | Issue-first artifacts, ADR store, specs/plans/retros, retro archive; capstone completion still needed for full trace.                                     |
| **L4 Security**           | L2–L3       | Approval matrix, untrusted-input/secret rules, CI secret/dependency scan; incident handling not yet exercised.                                            |
| **L5 Evals**              | L2          | Triage/design seeds + validators; model evals local; thresholds not yet enforced on live skill change.                                                    |
| **L6 Observability/cost** | L2          | Manual ledger/caps/kill-switch policy; no automated usage export/dashboard.                                                                               |
| **L7 Release**            | L2          | Runbook/preflight; no real release deploy/rollback/K8s validation run.                                                                                    |
| **L8 Learning**           | L3          | `plan-retrospectives` active across branches with lessons/archive; ready lessons await owner approval; materialization loop not yet exercised end-to-end. |

## Scoring sheet template

| Area                    | Level (0–4) | Evidence links | Gaps to next level | Owner decision recorded |
| ----------------------- | ----------- | -------------- | ------------------ | ----------------------- |
| Planning & requirements |             |                |                    |                         |
| Design                  |             |                |                    |                         |
| Development             |             |                |                    |                         |
| Testing & QA            |             |                |                    |                         |
| Deployment              |             |                |                    |                         |
| Maintenance             |             |                |                    |                         |
| L1–L8 summary           |             |                |                    |                         |

## Exit / maturity targets

- **Foundation complete (this program):** every phase/layer has documented artifacts and deterministic validation; no area below L1.
- **Operational target:** capstone executes Issue→deploy→retro end-to-end with recorded gates; target L3 for every phase/layer, with L4 metrics/eval/cost mechanisms explicitly tracked as follow-ups.
- **Next-level action:** select the lowest-scoring areas and create owner-approved Issues for the missing evidence (e.g., run the capstone, add code/review eval cases, automate usage export, configure branch protection/environment approvals).
