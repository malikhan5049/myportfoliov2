# Agentic SDLC operating manual

Date: 2026-12-21
Status: Draft for owner approval
Audience: Repository owner (solo developer) and agents working in `myportfoliov2`

Related: [Architecture spec](../specs/2026-12-20-agentic-sdlc-architecture.md), [Baseline report](agentic-sdlc-baseline.md), [Approval Matrix](../../agentic-sdlc/approval-matrix.md), [DoR guidance](../../agentic-sdlc/definition-of-ready.md), [Design checklists](../../agentic-sdlc/design-review-checklist.md), [Tool/action policy](../../agentic-sdlc/tool-action-policy.md), [Testing and CI](../../agentic-sdlc/testing-and-ci.md), [Maintenance playbook](../../agentic-sdlc/maintenance.md), [Release runbook](../../runbooks/release.md), [Cost ledger](agentic-sdlc-cost-ledger.md), [Maturity rubric](../../agentic-sdlc/maturity-rubric.md)

## 1. System at a glance

The process is repo-native: local OpenCode reasoning agents use Superpowers and the phase skills under `.opencode/skills/`; GitHub Issues/PRs are the durable state and approval record; GitHub Actions run only deterministic checks (no LLM calls or paid CI keys); local Docker Compose is today's configured "production" target; Kubernetes stays K8s-ready/validate-only until a real host/cluster/domain is chosen.

```text
GitHub Issue (template + owner DoR sign-off + ready-for-agents)
  -> Spec + ADR (when required) + design review
  -> Plan (writing-plans) -> isolated feature worktree/branch
  -> TDD implementation + whole-branch verification
  -> independent reviewer (fresh session, producer != grader)
  -> PR (template + evidence) -> CI (minimal deterministic gates)
  -> recorded owner approval -> merge to main
  -> owner-approved release preflight / Compose deploy / smoke
  -> release/deploy record -> branch-end retro -> lessons/evals
```

## 2. Agent/role catalog

| Role                                  | Skill / mechanism                                                  | Default tier                                                           | May do                                                                                                           | Must not do                                                                                            |
| ------------------------------------- | ------------------------------------------------------------------ | ---------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| Triage / spec scout                   | `.opencode/skills/sdlc-triage/SKILL.md`                            | `@medium`                                                              | Read Issue/repo/rules, produce scope summary, DoR gaps, questions, slices, test/eval seeds                       | Edit files, apply labels, start implementation                                                         |
| Design                                | `.opencode/skills/sdlc-design/SKILL.md`                            | `@medium` (design heavy per task rule)                                 | Read approved Issue/repo, draft spec, ADR proposal(s), review checklist, plan via `writing-plans`                | Edit application code/files, self-approve, apply migrations                                            |
| Implementer                           | `.opencode/skills/sdlc-develop/SKILL.md`                           | `@medium`                                                              | TDD code/tests/docs in current feature worktree, run commands, update ledger, open PR                            | Edit `main`/JDL/generated layers/generated tests; merge/deploy; read secrets                           |
| Independent reviewer                  | `.opencode/skills/sdlc-review/SKILL.md`                            | `@heavy` fresh session (`@medium` only for light with owner selection) | Read diff + Issue/spec/ADR/plan + evidence; return Critical/Important/Minor findings and merge-readiness verdict | Edit files, approve on owner's behalf, reuse producer context                                          |
| Release / maintenance agent (logical) | Release + maintenance runbooks; human/owner executes gated actions | owner-selected                                                         | Prepare release plan/manifest, triage symptoms read-only, propose fix/rollback, verify smoke evidence            | Publish tags/images, deploy/rollback, apply migrations, change secrets without recorded owner approval |
| Orchestrator / owner                  | OpenCode session + approval matrix                                 | `@medium`/`@heavy` per task preset                                     | Route tasks, enforce gates, record approvals, resolve escalations                                                | Bypass gates or merge without recorded approval                                                        |

Custom OpenCode agents/commands/plugins and MCP servers remain deferred until justified; the prompt skills and repo rules are the current agent definitions.

## 3. Phase gates and artifacts

| Phase                   | Entry                                               | Primary artifacts                                                                                                                           | Exit gate (recorded owner approval)                                                   |
| ----------------------- | --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- |
| Planning & requirements | New Issue from `.github/ISSUE_TEMPLATE/feature.yml` | Issue, DoR checklist/evidence, triage report                                                                                                | Owner records DoR sign-off + applies `ready-for-agents`                               |
| Design                  | Approved Issue                                      | Spec under `docs/superpowers/specs/`, ADR under `docs/adr/` if threshold met, design review checklist, plan under `docs/superpowers/plans/` | Recorded design/ADR approval; no unresolved gaps                                      |
| Development             | Approved design/plan                                | Feature worktree/branch, commits, tests, ledger, PR                                                                                         | Independent review + green verification; owner merge approval                         |
| Testing & QA            | PR/branch ready                                     | Test/eval evidence, CI results                                                                                                              | Required checks green, failures triaged, owner merge                                  |
| Deployment              | Merged PR + release approval                        | Release preflight, manifest, image metadata, Compose smoke, release record                                                                  | Recorded approval for tag/publish/deploy/rollback                                     |
| Maintenance             | Issue/log/incident                                  | Triage, fix PR, incident/release record, retro/lessons                                                                                      | Owner approves prod-affecting actions; corrective actions merged/deferred with record |

## 4. State, policy and evaluation registry

- **State/trace:** Issue root; `docs/superpowers/specs/`, `docs/adr/`, `docs/superpowers/plans/`, PRs, `docs/superpowers/reports/`, `docs/superpowers/retrospectives.md` (+ archive), `.superpowers/sdd/<plan>/progress.md` ledgers and handoff template.
- **Autonomy/security:** [Approval matrix](../../agentic-sdlc/approval-matrix.md), [tool/action policy](../../agentic-sdlc/tool-action-policy.md), [maintenance playbook](../../agentic-sdlc/maintenance.md). Producer ≠ grader; recorded approvals required for gated actions.
- **Templates/contracts:** `.github/ISSUE_TEMPLATE/feature.yml`, `.github/PULL_REQUEST_TEMPLATE.md`, [DoR](../../agentic-sdlc/definition-of-ready.md), [design checklists](../../agentic-sdlc/design-review-checklist.md), [PR template](../../../.github/PULL_REQUEST_TEMPLATE.md).
- **CI/security:** [CI workflow](../../../.github/workflows/ci.yml), [testing/CI policy](../../agentic-sdlc/testing-and-ci.md), [release preflight](../../../.github/workflows/release.yml); minimal active-development CI only.
- **Evals:** local golden sets and rubrics under [`scripts/evals/`](../../../scripts/evals/README.md) — triage (8 cases) and design (5 cases) seeded with validators; code/review/maintenance eval expansion and calibrated thresholds remain follow-ups.
- **Cost/observability:** [cost ledger](agentic-sdlc-cost-ledger.md) and [observability/cost policy](../../agentic-sdlc/observability-and-cost.md) — manual baseline, initial 25%/50% preset-allowance caps, $0 new external model spend, monthly review.
- **Learning loop:** `.opencode/skills/plan-retrospectives/SKILL.md` + `retrospectives.md`/archive; materialization only after recorded approval and merge.

## 5. RACI (owner = solo developer)

| Activity                                        | Agent                      | Owner                                        |
| ----------------------------------------------- | -------------------------- | -------------------------------------------- |
| Triage/draft spec/ADR/plan                      | Responsible                | Accountable; approves                        |
| Implement/tests in feature worktree             | Responsible                | Accountable; reviews approval                |
| Independent review                              | Reviewer agent (fresh)     | Accountable; adjudicates                     |
| Merge/tag/publish/deploy/rollback               | Propose/prepare            | Responsible & Accountable                    |
| Secrets/infra/config/migration apply            | Propose only               | Responsible & Accountable                    |
| Rules/skills/router/evals/approval-matrix edits | Propose                    | Responsible & Accountable                    |
| Retro recording/analysis                        | Responsible (orchestrator) | Accountable; approves lesson materialization |

## 6. Capstone walkthrough and audit evidence checklist

Run on a real small Issue after the owner confirms branch protection/required checks and release environment settings:

- [ ] Issue created from `feature.yml`; DoR evidence + owner sign-off; `ready-for-agents` label applied.
- [ ] Triage report produced; spec + plan written (ADR if threshold met); design checklist passed; owner design approval recorded.
- [ ] Isolated feature branch; TDD commits; ledger/handoff current; PR with template + actual verification output.
- [ ] Independent reviewer report; Critical/Important findings fixed test-first; whole-branch verification green; CI success.
- [ ] Owner merge approval recorded; PR merged; no direct `main` push.
- [ ] Owner-approved release preflight/manifest, Compose deploy/smoke evidence, release record; rollback drill performed with time recorded (or documented blocker if tooling unavailable).
- [ ] Incident/rollback simulation run and recorded.
- [ ] Branch-end retro; lessons candidates/ready/approved materialization recorded; eval/cost ledger updated.
- [ ] Maturity rubric scored with evidence links; open gaps assigned to owner/next module.

**Capstone status:** not yet executed end-to-end on a live Issue as of this manual draft; the course foundation branches established the artifacts. The owner should run one real Issue through this checklist and fill in links before claiming operational L3 maturity.

## 7. Open gaps and roadmap

- **Tool enforcement:** `opencode.jsonc` has no permission/allowlist config; policy is enforced by skills + worktree + reviewer + approvals. Add machine enforcement when harness supports it; custom agents/MCP remain deferred.
- **Eval expansion:** triage/design seed sets exist; add code/review/maintenance golden tasks with rubrics and calibrated thresholds, and record local eval results per change.
- **Cost/observability:** manual ledger with N/A usage/cost export; set up automated export/dashboards when available and recalibrate caps after three recorded cycles.
- **Release/K8s:** release preflight workflow and Skaffold/kustomize config are ready for owner validation; Compose deploy/smoke/rollback and K8s manifest validation must be run with target tooling/cluster choice; do not claim K8s deployment until a real host/cluster/domain exists.
- **Branch protection/environment approval/Dependabot:** owner must configure GitHub rulesets/required checks/release environment; Dependabot stays disabled unless owner opts in later.
- **Backlog hygiene:** complete capstone, rollback drill, and first monthly cost/metrics review; materialize owner-approved ready lessons.
