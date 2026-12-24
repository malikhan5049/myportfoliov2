# ADR-0001: Agentic SDLC with gated autonomy and deterministic CI

Status: Proposed
Date: 2026-12-20
Decision owner: Repository owner (solo developer)
Related: [Agentic SDLC for myportfoliov2 — Architecture](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [Agentic SDLC Baseline](../superpowers/reports/agentic-sdlc-baseline.md), [Approval Matrix](../agentic-sdlc/approval-matrix.md)

> **Solo-dev pre-release override:** this is a historical design record. For day-to-day work, `AGENTS.md` and `docs/agentic-sdlc/testing-and-ci.md` supersede routine solo-dev verification and review gates below (mandatory phase sign-off, DoR/label gates, producer ≠ grader independent review, whole-suite and eval-threshold requirements); those are optional/advisory unless the user asks. Safety and destructive/DB/release owner rules (never push to main, no secrets/card data, gated destructive/DB/release actions) still apply.

## Context

myportfoliov2 is a JHipster reactive microservices monorepo (gateway, blog, store, orders, payments, mfg) built by a solo developer using OpenCode with Superpowers skills, repo-local skills, model-router presets, and detailed root/per-app `AGENTS.md` rules. The baseline inspection shows strong process guidance, a working local harness, and a verified build and configured Compose stack (not runtime-verified in this baseline). It is missing the machinery that turns those into a governed, measurable SDLC: no durable requirement-to-release record; `.github/` contains only `.github/dependabot.yml` with all entries disabled (`open-pull-requests-limit: 0`), the root `npm` entry covering the npm workspace, and Gradle entries only for `/gateway`, `/blog`, `/store` (missing `/orders`, `/payments`, `/mfg`); no `.github/workflows`, PR template, issue templates, or CODEOWNERS; no ADR or reports store before this module; Sonar is configured for all six apps (`<app>/buildSrc/src/main/groovy/jhipster.code-quality-conventions.gradle` and `<app>/src/main/docker/sonar.yml`) but no CI workflow runs it; root `npm run prettier:check` currently exits 1 on pre-existing `AGENTS.md` formatting and its glob excludes `docs/**`; there is no agent evaluation suite and no agent-process telemetry or cost ledger (product/app runtime observability was not assessed in this baseline); no release/deploy/rollback automation; and the Kubernetes/Skaffold path has drifted (`apiVersion: skaffold/v1`, builds only `mraible/gateway`, `mraible/blog`, `mraible/store`). Agents already do meaningful implementation work locally, so the missing piece is governance and feedback loops around that work rather than a new agent platform.

Constraints: solo developer; OpenCode providers only with no extra paid LLM keys in CI; local Docker Compose is today's configured production target (not runtime-verified in the baseline); Spring Boot 4.1 and existing Compose/DB/Keycloak/Consul facts must be preserved; existing `AGENTS.md` worktree, generator, i18n, Liquibase, and retro rules stay authoritative.

## Decision

Adopt an AI-native SDLC for building and shipping this repository, operating on the existing OpenCode + Superpowers + model-router harness and GitHub, with these core decisions.

This is a foundational/umbrella ADR: each numbered decision below is individually numbered and can be superseded independently by a later ADR that references its number (e.g. `supersedes ADR-0001 decision 6`), matching the convention in [README.md](README.md); the remaining numbered decisions stay in force.

1. **GitHub Issue is the durable root record.** Every change starts from a template Issue with an owner-applied DoR label and traces through Spec → ADR (when applicable) → Plan → PR → Release/Deploy record → Retro. Issue creation/edit/close is agent propose-only and owner-executed; trace-link comments are autonomous; applying the DoR/`ready-for-agents` label is owner-only after recorded sign-off (agent cannot self-apply).
2. **Six phases with named agent roles and recorded owner exit gates:** Planning & requirements, Design, Development, Testing & QA, Deployment, Maintenance, mapped to Triage/Spec, Design, Implementer, Reviewer, Release, and Maintenance agents. **Recorded owner sign-off is required at every phase exit, including light tasks.** A light path may record its sign-off in an Issue/PR comment or checklist instead of requiring a full spec/ADR, but it never bypasses the human gate.
3. **Gated autonomy with producer ≠ grader.** Agents act autonomously inside a phase (read-only exploration, drafting, editing code/tests in a feature worktree, running tests, opening PRs, proposing fixes/rollbacks). Actions are classified in the approval matrix as `Autonomous`, `Propose-only`, `Approve-then-act` (execute only after explicit recorded owner approval), or `Forbidden`, with the Repository owner (solo developer) as approver. Recorded owner approval is required for requirement/DoR sign-off, medium/heavy or risk-flagged design/ADRs, merge to main, secrets/config/infra, DB migration apply, release tag/publish, deploy/rollback/prod changes, changes to AGENTS/skills/router/evals/approval matrix, and retro lesson materialization. An independent reviewer or human grades output the producer did not produce: the Reviewer agent runs in a fresh session receiving only the diff, requirements/plan, and test evidence (not producer rationale), read-only, returning categorized findings plus a ready-to-merge verdict.
4. **Runtime split and minimal automation:** local OpenCode harness for all reasoning agents; GitHub Actions for a minimal deterministic CI and release/deploy automation. CI makes no LLM calls and needs no paid LLM keys; AI review/triage in CI is deferred. M4 adds only the smallest required gates for active development, as thin callers of existing root npm/Gradle scripts (no duplicated test/lint/build logic in YAML); a minimal deterministic security scan covering dependency and secret checks stays in the first CI, while Sonar wiring, CodeQL, e2e in PRs, scheduled jobs, SBOM/provenance, and other non-essential checks are deferred until explicitly approved. A docs format check is added only if it reuses existing tooling without editing unrelated legacy docs. Pin Actions, use minimal workflow permissions and explicit fork/secret handling. Dependabot stays disabled during active development; enabling it requires an explicit owner decision.
5. **Eight explicit control layers:** L1 orchestration & agent topology; L2 tools & action plane; L3 state & context architecture; L4 guardrails, identity & security; L5 evals & reliability; L6 observability & cost-per-output governance; L7 release, environment & change governance; L8 learning loop & knowledge ops. Today's L2 controls are prose in `AGENTS.md` plus worktree isolation; `opencode.jsonc` has no machine-enforced permission/tool-allowlist config, so M3 adds tool/action policy and enforcement where the harness supports it; MCP/custom agents stay deferred until justified.
6. **Model routing unchanged:** existing `fast`/`medium`/`heavy` router tiers via task-start presets per `AGENTS.md` Superpowers prereq gates; no new provider. The owner selects `/budget` + `/preset` at task start.
7. **Environments:** local Docker Compose is today's configured production target and gets the same gates; the Compose stack is configured but was not runtime-verified in the baseline. The Kubernetes kustomize/Skaffold path remains K8s-ready with drift fixed in M5 and no real cluster/domain chosen yet.
8. **Evals:** golden tasks per phase in `scripts/evals/` with deterministic assertions where possible, rubric scoring for prose, and prompt-injection safety cases; thresholds gate prompt/skill/AGENTS/router changes.
9. **Cost governance and interim cost stop rule:** use a manual/structured cost ledger at `docs/superpowers/reports/agentic-sdlc-cost-ledger.md` with columns Date, Issue, Phase/Module, Agent/Model tier, Preset/Budget, Elapsed, Usage/tokens if available, Estimated cost, Human interventions, Outcome, Notes; manual baseline starts in M3 and numeric per-phase caps/kill-switch thresholds are set in M6 after baseline data. Until numeric budgets exist, the interim stop rule applies: the owner selects `/budget` + `/preset` per `AGENTS.md` at task start; the agent stops and asks before heavy-tier batches or when a run appears likely to exceed the selected budget; the owner can halt any active run. Concrete stop steps: halt the current OpenCode run, dispatch no further agents, record the partial result in the Issue and cost ledger, and wait for recorded owner approval to resume. Track cost per merged PR and per deployed feature.
10. **Security boundaries:** untrusted input (issue/PR text, CI logs, fetched pages) is data not instructions; no secrets in prompts/logs/commits; least-privilege tokens; never push `main`; mfg no-card-secrets rule stands; gated actions leave an audit record.
11. **Learning loop:** retros via the installed `plan-retrospectives` skill into `docs/superpowers/retrospectives.md`; lesson materialization into rules/skills/evals is a human-approved batch after the retro PR merges.
12. **Module path M0–M7:** M0 foundations/baseline; M1 planning/requirements; M2 design; M3 development; M4 testing/QA & CI; M5 deployment/release; M6 maintenance/observability/cost/learning loop; M7 capstone & maturity rubric (L0 ad hoc → L4 measured & self-improving).

## Consequences

### Positive

- Every change has a durable trace from requirement to release and retro, readable by humans and new agent sessions.
- Deterministic CI catches regressions without LLM cost or key management in CI.
- Human gates concentrate on irreversible or high-blast-radius actions while routine drafting/implementation stays autonomous within a worktree.
- Evals and a cost ledger make prompt/skill/router changes measurable rather than anecdotal; the interim stop rule bounds spend before numeric caps exist.
- No new platform or service; builds on existing scripts, harness, and docs.
- Compose production receives the same gates as future environments, and K8s readiness is preserved without pretending a cluster exists.

### Trade-offs and risks

- Process overhead for a solo developer: templates, DoR, ADR thresholds, and recorded sign-offs add friction to small changes, including light tasks (mitigated by a comment/checklist sign-off path, not by skipping the gate).
- Local-only reasoning means CI cannot self-review or self-triage; the Reviewer agent depends on the developer running it.
- Manual cost ledger is error-prone and lagging until automated export exists; numeric budgets do not exist yet and depend on the interim stop rule.
- Eval suites can rot or become self-serving if cases are not tied to real failures and graded independently.
- Repository-side conventions cannot enforce branch protection; misconfiguration in GitHub settings could allow direct pushes until the owner configures rulesets.
- Compose "production" and K8s manifests can drift further unless gates cover both; Skaffold v1 drift already exists, and the Compose stack was not runtime-verified in the baseline.
- Root `prettier:check` debt on `AGENTS.md` and non-coverage of `docs/**` could hide formatting problems until M4 decides whether a docs check can be added without unrelated legacy edits.
- Agent autonomy in a worktree can still produce large diffs or touch wrong areas if approval matrix and independent review are skipped.

### Mitigations

- Keep phase gates proportionate to change size without removing them: recorded owner sign-off at every phase exit, including light tasks; light tasks may use a recorded Issue/PR comment/checklist instead of a full spec/ADR, but never bypass the gate.
- Add concrete templates/checklists and update `AGENTS.md` only via gated, reviewed changes; do not edit `AGENTS.md` or other existing docs opportunistically to silence formatting debt.
- Start cost tracking with the simple structured ledger; apply the interim cost stop rule (owner selects `/budget` + `/preset`; stop and ask before heavy-tier batches or apparent overrun; halt run, dispatch no further agents, record partial result, wait for recorded approval); automate export when available; set numeric caps in M6.
- Require producer ≠ grader, fresh-session independent review, prompt-injection safety cases, and threshold checks before changing prompts/skills/AGENTS/router.
- Configure GitHub branch protection/rulesets as an explicit owner follow-up and verify before relying on it.
- Decide in M4 whether a docs formatting check can reuse existing tooling without pre-existing formatting edits; add kustomize/Skaffold validation in CI/M5 and align release workflow checks across Compose and K8s paths.
- Maintain the approval matrix as the single checklist; require recorded evidence for every gated action.

## Alternatives considered

1. **Full autonomy (agents merge/deploy unreviewed).** Rejected: unacceptable risk for a multi-service repo with shared databases, Keycloak/Consul infrastructure, and production-like Compose; no audit or rollback guarantees.
2. **Advisory-only agents (agents suggest, humans do all actions).** Rejected: forfeits the value of worktree editing, test runs, and PR drafting already safely available; more human toil with little risk reduction for routine work.
3. **CI-hosted paid LLM agents (review/triage in GitHub Actions).** Rejected for now: conflicts with the OpenCode-providers-only/no-extra-paid-keys constraint; would add secret management and nondeterministic gates before deterministic CI exists. Revisit after M4/M5 and only with a no-extra-cost provider strategy.
4. **Custom agent service or platform.** Rejected: new service to build/operate contradicts G7 repo-native scope and solo-developer cost/value; existing harness plus GitHub artifacts suffice.
5. **Keep current manual/OpenCode-only workflow.** Rejected: baseline shows missing CI, templates, ADR/reports stores (before this module), agent evals, agent-process telemetry/cost ledger, release/rollback, and maintenance playbook; the gaps are the reason for this ADR.

## Follow-ups

- Approve this ADR and the [architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), then merge the M0 docs; execute the M0–M7 path in the spec's module map.
- M1: add Issue templates, PR template, ownership metadata, DoR checklist and owner-only `ready-for-agents` labelling flow, spec/plan templates.
- M2: extend and apply the ADR convention/store seeded in M0 (do not re-create it), design agent workflow, design/ADR approval threshold checklist.
- M3: implement implementer workflow, worktree/branch task procedure, tool/action (L2) policy + enforcement, eval scaffolding, and start the manual cost ledger baseline at `docs/superpowers/reports/agentic-sdlc-cost-ledger.md`.
- M4: build minimal GitHub Actions deterministic CI as thin callers of existing root scripts (pinned Actions, minimal permissions, fork/secret handling); keep golden eval tasks and prompt-injection safety cases, and keep a minimal dependency/secret security scan; defer Sonar, CodeQL, e2e-in-PR, scheduled jobs, and SBOM/provenance unless explicitly approved; add a docs format check only if it avoids unrelated legacy-doc edits.
- M5: build release/deploy workflow and rollback runbook, Jib images + SBOM/provenance, Compose deploy/smoke verification, and fix Skaffold/Kubernetes drift while keeping kustomize validation in the delivery path.
- M6: add maintenance/incident playbook, keep Dependabot disabled unless the owner explicitly opts in after maintenance begins (entries currently disabled; root `npm` at `/` covers the workspace; Gradle entries missing for orders/payments/mfg), set numeric cost budgets/caps after the manual baseline, and close the retro/lesson materialization loop.
- M7: define the capstone and maturity rubric (L0 ad hoc → L4 measured & self-improving) with audit evidence.
- Configure GitHub branch protection/rulesets in repository settings (not repo files) and protect `main`.
- Decide whether AI-driven CI review/triage is ever added (deferred under the no-paid-LLM-keys-in-CI constraint).
