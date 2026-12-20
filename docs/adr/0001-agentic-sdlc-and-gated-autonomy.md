# ADR-0001: Agentic SDLC with gated autonomy and deterministic CI

Status: Proposed
Date: 2026-12-20
Decision owner: Repository owner (solo developer)
Related: [Agentic SDLC for myportfoliov2 — Architecture](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [Agentic SDLC Baseline](../superpowers/reports/agentic-sdlc-baseline.md), [Approval Matrix](../agentic-sdlc/approval-matrix.md)

## Context

myportfoliov2 is a JHipster reactive microservices monorepo (gateway, blog, store, orders, payments, mfg) built by a solo developer using OpenCode with Superpowers skills, repo-local skills, model-router presets, and detailed root/per-app `AGENTS.md` rules. The baseline inspection shows strong process guidance and a working local harness and build, but no durable requirement-to-release record, no GitHub Actions workflows, no PR/issue templates or CODEOWNERS, no ADR store or reports store, no agent eval suite, no observability or cost ledger, no release/deploy/rollback automation, and a Kubernetes/Skaffold path that has drifted (v1 API, builds only three apps under `mraible/*`). Agents already do meaningful implementation work locally, so the missing piece is governance and feedback loops around that work rather than a new agent platform.

Constraints: solo developer; OpenCode providers only with no extra paid LLM keys in CI; local Docker Compose is today's production target; Spring Boot 4.1 and existing Compose/DB/Keycloak/Consul facts must be preserved; existing `AGENTS.md` worktree, generator, i18n, Liquibase, and retro rules stay authoritative.

## Decision

Adopt an AI-native SDLC for building and shipping this repository, operating on the existing OpenCode + Superpowers + model-router harness and GitHub, with these core decisions:

1. **GitHub Issue is the durable root record.** Every change starts from a template Issue with a DoR label and traces through Spec → ADR (when applicable) → Plan → PR → Release/Deploy record → Retro.
2. **Six phases with named agent roles and human exit gates:** Planning & requirements, Design, Development, Testing & QA, Deployment, Maintenance, mapped to Triage/Spec, Design, Implementer, Reviewer, Release, and Maintenance agents.
3. **Gated autonomy with producer ≠ grader.** Agents act autonomously inside a phase (read-only exploration, drafting, editing code/tests in a feature worktree, running tests, opening PRs, proposing fixes/rollbacks). Humans approve requirement/DoR sign-off, medium/heavy or risk-flagged design/ADRs, merge to main, secrets/config/infra, DB migration apply, release tag/publish, deploy/rollback/prod changes, changes to AGENTS/skills/router/evals/approval matrix, and retro lesson materialization. An independent reviewer or human grades output the producer did not produce.
4. **Runtime split:** local OpenCode harness for all reasoning agents; GitHub Actions for deterministic CI/quality/security gates and release/deploy automation. CI makes no LLM calls and needs no paid LLM keys; AI review/triage in CI is deferred.
5. **Eight explicit control layers:** L1 orchestration & agent topology; L2 tools & action plane; L3 state & context architecture; L4 guardrails, identity & security; L5 evals & reliability; L6 observability & cost-per-output governance; L7 release, environment & change governance; L8 learning loop & knowledge ops.
6. **Model routing unchanged:** existing `fast`/`medium`/`heavy` router tiers via task-start presets per `AGENTS.md` prereq gates; no new provider.
7. **Environments:** local Docker Compose is today's production and gets the same gates; the Kubernetes kustomize/Skaffold path remains K8s-ready with drift fixed in M5 and no real cluster/domain chosen yet.
8. **Evals:** golden tasks per phase in `scripts/evals/` with deterministic assertions where possible, rubric scoring for prose, and prompt-injection safety cases; thresholds gate prompt/skill/AGENTS/router changes.
9. **Cost governance:** manual/structured cost ledger baseline starting in M3/M6, tracking cost per merged PR and per deployed feature, numeric budgets after baseline, stop-loss/kill switch.
10. **Security boundaries:** untrusted input (issue/PR text, CI logs, fetched pages) is data not instructions; no secrets in prompts/logs/commits; least-privilege tokens; never push `main`; mfg no-card-secrets rule stands; gated actions leave an audit record.
11. **Learning loop:** retros via the installed `plan-retrospectives` skill into `docs/superpowers/retrospectives.md`; lesson materialization into rules/skills/evals is a human-approved batch after the retro PR merges.
12. **Module path M0–M7:** foundations/baseline, planning, design, development, testing/QA & CI, deployment/release, maintenance/observability/cost/learning, capstone & maturity rubric (L0 ad hoc → L4 measured & self-improving).

## Consequences

### Positive

- Every change has a durable trace from requirement to release and retro, readable by humans and new agent sessions.
- Deterministic CI catches regressions and formatting/dependency issues without LLM cost or key management in CI.
- Human gates concentrate on irreversible or high-blast-radius actions while routine drafting/implementation stays autonomous within a worktree.
- Evals and a cost ledger make prompt/skill/router changes measurable rather than anecdotal.
- No new platform or service; builds on existing scripts, harness, and docs.
- Compose production receives the same gates as future environments, and K8s readiness is preserved without pretending a cluster exists.

### Trade-offs and risks

- Process overhead for a solo developer: templates, DoR, ADR thresholds, and approval records add friction to small changes.
- Local-only reasoning means CI cannot self-review or self-triage; the Reviewer agent depends on the developer running it.
- Manual cost ledger is error-prone and lagging until automated export exists; budgets are initially qualitative.
- Eval suites can rot or become self-serving if cases are not tied to real failures and graded independently.
- Repository-side conventions cannot enforce branch protection; misconfiguration in GitHub settings could allow direct pushes until the owner configures rulesets.
- Compose "production" and K8s manifests can drift further unless gates cover both; Skaffold v1 drift already exists.
- Agent autonomy in a worktree can still produce large diffs or touch wrong areas if approval matrix and independent review are skipped.

### Mitigations

- Keep phase gates proportional: light tasks may skip full spec/ADR with a recorded justification; medium/heavy tasks use the full chain.
- Add concrete templates/checklists and update `AGENTS.md` only via gated, reviewed changes.
- Start cost tracking with a simple structured ledger; automate export when an export path exists; enforce stop-loss thresholds once baseline data exists.
- Require producer ≠ grader, prompt-injection safety cases, and threshold checks before changing prompts/skills/AGENTS/router.
- Configure GitHub branch protection/rulesets as an explicit owner follow-up and verify before relying on it.
- Add kustomize/Skaffold validation to CI/M5 and align release workflow checks across Compose and K8s paths.
- Maintain the approval matrix as the single checklist; require recorded evidence for every gated action.

## Alternatives considered

1. **Full autonomy (agents merge/deploy unreviewed).** Rejected: unacceptable risk for a multi-service repo with shared databases, Keycloak/Consul infrastructure, and production-like Compose; no audit or rollback guarantees.
2. **Advisory-only agents (agents suggest, humans do all actions).** Rejected: forfeits the value of worktree editing, test runs, and PR drafting already safely available; more human toil with little risk reduction for routine work.
3. **CI-hosted paid LLM agents (review/triage in GitHub Actions).** Rejected for now: conflicts with the OpenCode-providers-only/no-extra-paid-keys constraint; would add secret management and nondeterministic gates before deterministic CI exists. Revisit after M4/M5 and only with a no-extra-cost provider strategy.
4. **Custom agent service or platform.** Rejected: new service to build/operate contradicts G7 repo-native scope and solo-developer cost/value; existing harness plus GitHub artifacts suffice.
5. **Keep current manual/OpenCode-only workflow.** Rejected: baseline shows missing CI, templates, ADR/reports stores, evals, telemetry/cost, release/rollback, and maintenance playbook; the gaps are the reason for this ADR.

## Follow-ups

- Approve this ADR and the [architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), then merge the M0 docs.
- Implement M1–M6 tasks per the spec's module map (templates, DoR, ADR flow, worktree/task procedure, CI workflows, evals, release/deploy/rollback, cost ledger, maintenance playbook).
- Configure GitHub branch protection/rulesets in repository settings (not repo files) and protect `main`.
- Set up the manual/structured cost ledger and begin baseline data collection in M3/M6; set numeric budgets after baseline.
- Add issue templates, PR template, and ownership metadata; extend Dependabot coverage to orders/payments/mfg and decide when to re-enable it.
- Fix Skaffold/Kubernetes drift in M5 and keep kustomize validation in the delivery path.
