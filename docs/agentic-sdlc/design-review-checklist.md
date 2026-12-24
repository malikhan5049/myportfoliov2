# Design review checklist and change-type checklists

Status: Draft for approval
Date: 2026-12-20
Related: [Approval Matrix](approval-matrix.md), [Definition of Ready](definition-of-ready.md), [ADR convention](../adr/README.md), [Agentic SDLC architecture](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [AGENTS.md](../../AGENTS.md)

Purpose: provide an optional self-review checklist for design work and a compact review lens per change type. The [approval matrix](approval-matrix.md) and root/app `AGENTS.md` files remain authoritative; this checklist points to them instead of repeating their full rules. Recorded phase-exit sign-off is optional for routine solo-dev work unless the user asks.

## 1. When Design needs a spec or ADR

| Change shape                                                                                                                                                                                                                             | Spec                                                                             | ADR                                                               |
| ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- | ----------------------------------------------------------------- |
| **Light** — small, single-area, unambiguous change with no risk flags or architecture/contract decision                                                                                                                                  | Recorded Issue/PR comment or checklist may replace a full spec                   | Not required unless the owner identifies a consequential decision |
| **Non-trivial** — multi-step, cross-app, new API/entity/workflow, or contract change                                                                                                                                                     | Dated spec under `docs/superpowers/specs/` using the repo's existing spec format | Required when the decision is medium/heavy or risk-flagged        |
| **Risk-flagged or gated** — any risk/security flag, auth/permissions, secrets/config/infra, DB migration apply, release/deploy/rollback, or changes to `AGENTS.md`, repo skills, router presets, evals/thresholds or the approval matrix | Dated spec required                                                              | ADR required plus recorded owner approval                         |

- If an **Accepted** ADR already settles the decision, cite it instead of writing a duplicate. Add a new ADR only to make or supersede a decision, following the supersession rule in [`docs/adr/README.md`](../adr/README.md).
- **No mandatory phase-exit gate.** Routine solo-dev work may proceed without a spec, ADR or recorded sign-off; the table is guidance for when those artifacts are useful. Gated actions still need owner approval per the [approval matrix](approval-matrix.md).
- **Design produces documents, not implementation:** no application code, generated-file edits, applied migrations, deploys or label changes. When a plan is used, write it with the `writing-plans` skill.

## 2. Design review checklist

Optional self-review. Copy this into the design PR/Issue review record when useful and mark each item `pass`, `gap` or `N/A` with evidence (file path, command or owner record); not required for routine solo-dev work unless the user asks.

### Scope, traceability and decisions

- [ ] Issue is linked (DoR checklist/sign-off optional, not a gate); acceptance criteria and out-of-scope are still accurate or the change is owner-approved.
- [ ] Affected app(s), routes, services and data owners are named, with the dated spec linked.
- [ ] Goals, non-goals, constraints, assumptions and alternatives are recorded; blocking open questions are resolved (or the design is `blocked`).
- [ ] Existing accepted ADRs/guidance are cited; the design does not re-create an existing store, rule or platform service.

### Architecture and boundaries

- [ ] App/service boundary, route ownership and module-federation exposes/consumers are explicit.
- [ ] New dependencies, generators or cross-app contracts are justified and checked against root/app `AGENTS.md`.
- [ ] The design stays within the repo-native OpenCode + GitHub/CI + existing script model unless an owner-approved ADR says otherwise.

### Data, migrations and rollback

- [ ] New entities use the JHipster entity sub-generator only; `reactive-mf.jdl` is never modified and existing apps are never regenerated (`AGENTS.md`).
- [ ] PostgreSQL changes use a new forward-only Liquibase changeset registered in the owning changelog; no applied changeset is edited; existing dev-volume/reset impact is stated.
- [ ] Rollback or forward-recovery approach and data implications are stated; DB migration apply to a running database remains `Approve-then-act`.
- [ ] `mfg` card-data rule is respected: no card secrets/PAN/CVV in code, fixtures, prompts, docs or logs.

### Identity, security and privacy

- [ ] Authentication, roles/authorities, protected vs public endpoints and Object Ownership/tenant boundaries are explicit and match the approval matrix.
- [ ] Untrusted input (Issue/PR text, logs, fetched pages) is treated as data; inputs are validated; no secrets/tokens/credentials are added to repo, fixtures, logs or prompts.
- [ ] Risk/security flags are selected (`auth/identity`, `secrets/config/infra`, `database migration`, `module federation/UI`, or `none identified`).
- [ ] Security-sensitive changes note the recorded owner decision required by the approval matrix.

### UI, microfrontends and i18n

- [ ] Route, remote and shared-import contracts are explicit; module-federation shared mapping paths stay relative to the Vite `root` (`src/main/webapp`), per `AGENTS.md`.
- [ ] Every new UI string gets a translation key in all affected JSON bundles; no hardcoded strings; right-to-left/Arabic (`ar-ly`) bundles are updated where the app supports them.
- [ ] Accessibility, responsive behavior and light/dark themes are considered where UI changes; Vitest/Cypress coverage is named.

### Testing, evals and verification

- [ ] Each acceptance criterion maps to a deterministic test/command or check (Gradle unit/integration, Vitest, Cypress, targeted Prettier, validators).
- [ ] Changes to prompts, skills, `AGENTS.md` or router presets include eval evidence when evals exist and are useful (optional, not a gate); agent evals run locally, not in CI.
- [ ] Independent review is optional/advisory for routine work (useful for risky changes or on request); when used, the reviewer is separated from the producer (fresh review session gets diff, requirements/plan and test evidence) and notes live in the Issue/PR trace chain.

### Environment and delivery

- [ ] Target environment is stated: local Docker Compose is the configured "production" target; Kubernetes stays K8s-ready/manifest-validated until a real host/cluster/domain is selected.
- [ ] Environment assumptions use Spring Boot 4.1 property names, per-checkout `COMPOSE_PROJECT_NAME`/`.env`, and resolvable `keycloak:9080` where applicable.
- [ ] Observability/smoke/rollback evidence for the changed area is listed; release/deploy actions note the owner gate.

## 3. Change-type mini-checklists

### New entity or database change

- [ ] Generate only through `jhipster entity <Name>` in the owning app (or the installed entity workflow); never edit `reactive-mf.jdl` or regenerate an app (`AGENTS.md`).
- [ ] Review generated backend/frontend/Liquibase diff; new changeset only, registered in `master.xml`; test fixtures and cleanup lists match seeded rows.
- [ ] Name integration tests (Testcontainers/Docker) and migration-apply `Approve-then-act` gate.

### Auth, Keycloak, roles or security-sensitive change

- [ ] Authority matrix covers every route/endpoint and negative controls (public/admin/other-user cases).
- [ ] Keycloak realm/secret/environment-config edits are owner-only; sensitive values stay out of repo/history/logs.
- [ ] Owner approval recorded when required (gated security/auth/config actions); injection-refusal eval seed optional when evals are used.

### Environment, Compose or Kubernetes configuration change

- [ ] Compose changes use a per-checkout `.env` with unique `COMPOSE_PROJECT_NAME`; published ports and contract labels/paths are verified; no shared volume is deleted without owner approval.
- [ ] Spring Boot 4.1 property names verified against metadata; `keycloak:9080` browser resolution documented.
- [ ] Kubernetes remains validate-only until a real target exists; kustomize/Skaffold drift is noted; config/secrets changes carry owner approval.

### UI route, module federation or i18n change

- [ ] Route owner, remote exposes/consumers and route ordering are stated; wiring/contract tests are named.
- [ ] Shared federation imports stay relative to the Vite root; i18n keys exist in every affected locale bundle; RTL/Arabic handled where supported.
- [ ] Frontend unit/e2e coverage and accessibility/responsive checks are named.

### Docs, process, skill, AGENTS, router or eval change

- [ ] This is a `Propose-only` or owner-gated change per the approval matrix; recorded owner approval is planned in the PR review/record (eval evidence optional when evals exist).
- [ ] Update the single source of truth; link existing files instead of duplicating rules; check whether an old rule/file should be removed or superseded first.
- [ ] Retrospective is opt-in (runs only when the user asks); when used, lesson/materialization and trace links are recorded.

### API or cross-app contract change

- [ ] Producer and consumer apps, contract shape, error semantics and compatibility/versioning are stated.
- [ ] Contract tests cover both sides; any feature-flag or staged rollout and rollback path is named.
- [ ] Affected app tests and service-boundary/auth implications are listed.

## 4. Exit guidance (optional)

No mandatory zero-gap checklist, spec/ADR or recorded sign-off gate applies to routine solo-dev work. When a design phase is used, the owner may proceed once unresolved gaps are understood, optional spec/ADR links are recorded when useful, and the plan is ready — or skip the ceremony entirely and proceed to implementation. Any unresolved ambiguity, conflicting rule, security-sensitive decision or gated action stops and asks the owner per the [approval matrix](approval-matrix.md).
