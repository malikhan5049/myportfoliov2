# Agentic SDLC Baseline — myportfoliov2

Date: 2026-12-20
Base: baseline inspection at `a596774` (`main`, after `feat/mfg-consumer-core` merged); branch rebased onto `main` at `d093f75` (after PR #32) before PR
Method: Direct repository inspection and command checks in this worktree on 2026-12-20.
Related: [Agentic SDLC for myportfoliov2 — Architecture](../specs/2026-12-20-agentic-sdlc-architecture.md), [ADR-0001: Agentic SDLC with gated autonomy and deterministic CI](../../adr/0001-agentic-sdlc-and-gated-autonomy.md), [Approval Matrix](../../agentic-sdlc/approval-matrix.md)

## Summary

myportfoliov2 has strong process and domain guidance (`AGENTS.md` root + per-app) and a working local agent harness (OpenCode + Superpowers + repo skills + model-router profiles), plus a verified build and a configured Compose stack (not runtime-verified in this baseline). It is missing the machinery that turns those into a governed, measurable SDLC: GitHub Actions CI, Issue/PR templates and ownership, an ADR/reports store (seeded in M0), an agent evaluation suite, agent-process telemetry and a cost/token ledger, release/deploy/rollback automation, and a maintenance playbook. Product/app runtime observability was not assessed in this baseline. This report records the verified starting point for modules M0–M7.

## Verified assets

### Stack and applications

- JHipster reactive microservices monorepo built with npm workspaces; Spring Boot 4.1 WebFlux (gateway 4.1.3, services 4.1.1); Gradle build per app.
- Apps: gateway (8080, dev webapp 9000, PostgreSQL, AppCard entity, gateway + microfrontend shell); blog (8081/9001, Neo4j, Blog/Post/Tag); store (8082/9002, MongoDB, Product); orders (8083/9003, PostgreSQL, Order); payments (8084/9004, PostgreSQL, Payment); mfg (8085/9005, PostgreSQL + PostGIS, CardProduct/Offer/Merchant/Branch + 11 more).
- Auth via OAuth2/Keycloak; service discovery via Consul; both configured via Docker Compose.
- Keycloak advertises the host it was reached with; browser must resolve `keycloak:9080` (e.g. hosts entry) for login to complete.
- Direct browser requests to a service port are 302-redirected to the gateway route when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); direct protected `/api/**` calls return 401 without a bearer token.

### Agent harness

- `opencode.jsonc` contains only `$schema` and `worktree.directory: "../myportfoliov2.worktrees"`.
- Repo-local skills: `.opencode/skills/jhipster-create-microservice`, `.opencode/skills/plan-retrospectives`, `.opencode/skills/router-tune`.
- `.opencode/router-profiles/` exists.
- Superpowers skills are available at harness level.
- No `.mcp.json`, no custom agents/commands/plugins, no repo `opencode-model-router.overrides.jsonc`.
- `opencode.jsonc` has no permission/tool-allowlist config; current tool/action controls are prose in `AGENTS.md` plus worktree isolation only.

### Process guidance

- Root `AGENTS.md` plus per-app `AGENTS.md` for gateway, blog, store, orders, payments, mfg.
- Rules cover: architecture and ports; JDL/generator source-of-truth boundaries (use JHipster entity sub-generator, never regenerate apps); worktree policy with pre-flight checks; Superpowers prereq gates (`/budget`, `/preset` with model-router presets); implement → review → fix task loop and branch verification before integration; never push to `main`; verification of claims with commands; i18n keys for all UI strings; Liquibase rules; module-federation shared-import rule; retro record in `docs/superpowers/retrospectives.md` via `plan-retrospectives`.

### Knowledge and state

- `docs/superpowers/`: `assets/`, `plans/` (29 Markdown files), `specs/` (pre-M0: 27 Markdown spec files tracked; 42 tracked files recursively including assets; current branch after M0: 28 Markdown / 43 tracked files), `mfg-timeline.md`, `retrospectives.md`, `retrospectives-archive.md`.
- Specs follow a `DATE` / `Status` / `Scope` header with Intent, Goals, Non-goals, numbered decisions, Testing/Delivery sections (variations exist across files).
- No `docs/superpowers/reports/` and no `docs/adr/` existed before this module.

### Build and test scripts

Root `package.json` scripts include: `build`, `ci:backend:test`, `ci:frontend:test`, `webapp:test`, `ci:e2e:package`, `ci:e2e:prepare`, `ci:e2e:run`, `ci:e2e:teardown`, `java:docker`, `java:docker:arm64`, `docker-compose`, `docker-compose:down`, `prettier:check`, `prettier:format`, `verify:deps`, `watch`, plus per-app build/watch/cleanup scripts. Per-app tooling: Gradle tests/checkstyle/spotless, Vitest, Cypress. Prettier 3.9.6 is a root devDependency; frontend unit tests use Vitest, e2e uses Cypress.

### Docker Compose

- Files: `docker-compose/docker-compose.yml`, `.env.example`, `README-DOCKER-COMPOSE.md`, `.yo-rc.json`.
- Services configured: gateway, gateway-postgresql, blog, blog-neo4j, store, store-mongodb, orders, orders-postgresql, payments, payments-postgresql, mfg, mfg-postgresql, consul, consul-config-loader, keycloak, keycloak-data.
- Configured Compose stack (not runtime-verified in this baseline); this records configuration only, not runtime health.
- `COMPOSE_PROJECT_NAME` is required (copy `.env.example` → `.env`, unique per checkout); named volumes are prefixed with the project name.
- Spring Boot 4.1 property names apply (e.g. `spring.mongodb.*`, not `spring.data.mongodb.*`); stale names are silently ignored.

### Kubernetes

- `kubernetes/` entries: `blog-k8s`, `gateway-k8s`, `mfg-k8s`, `orders-k8s`, `payments-k8s`, `registry-k8s`, `store-k8s`, `kustomization.yml`, `namespace.yml`, `skaffold.yml`, `kubectl-apply.sh`, `K8S-README.md`, `.yo-rc.json`.
- `kubernetes/skaffold.yml` is `apiVersion: skaffold/v1` and builds only `mraible/gateway`, `mraible/blog`, `mraible/store` — not all six apps.
- No release workflow; deployment is via manual scripts.

### CI and quality

- `.github/` contains only `.github/dependabot.yml` (tracked); there are no `.github/workflows`, no PR template, no Issue templates, and no CODEOWNERS.
- `.github/dependabot.yml`: all entries are disabled (`open-pull-requests-limit: 0`); the root `npm` entry at `/` covers the npm workspace; `gradle` entries exist only for `/gateway`, `/blog`, `/store`, missing `/orders`, `/payments`, `/mfg`.
- Sonar config exists for all six apps: `<app>/buildSrc/src/main/groovy/jhipster.code-quality-conventions.gradle` and `<app>/src/main/docker/sonar.yml`, but no CI workflow runs Sonar.
- Root `npm run prettier:check` currently exits 1 and warns `AGENTS.md` (pre-existing formatting issue); its script glob covers root files + `.blueprint/**` only and excludes `docs/**`. `AGENTS.md` is not edited in M0; the five M0 docs pass targeted `npx prettier --check`.

### Verification snapshot from this checkout

- Branch `docs/agentic-sdlc-module-0` inspected at base `a596774` (`main`, after `feat/mfg-consumer-core` merged); rebased onto `main` at `d093f75` before PR.
- `npm ci` succeeded and reported 45 vulnerabilities including 6 critical in output; `npm run build` succeeded and emitted module-federation/chunk-size warnings.
- `docs/superpowers/specs/`: pre-M0 27 Markdown spec files (42 tracked files recursively including assets); current branch after M0 28 Markdown / 43 tracked files. `docs/superpowers/plans/`: 29 Markdown files.
- Root `prettier:check` exits 1 on `AGENTS.md` and excludes `docs/**`; targeted `npx prettier --check` on the five M0 docs passes.
- Docker Compose stack configured but not started/runtime-verified.

## Baseline scope notes

- Inspection was read-only against this checkout plus the command checks above; Docker Compose services (Keycloak, Consul, databases), backend integration tests, and browser e2e flows were not started for this baseline.
- `npm ci` and `npm run build` succeeded on 2026-12-20; the vulnerability counts (45 total, 6 critical) and warnings (module-federation/chunk-size) are reported from that command output and are not remediated in M0.
- Branch protection/ruleset state in GitHub settings is not visible from repository files and is left as an owner action.
- There is no agent evaluation suite and no agent-process telemetry or cost ledger; product/app runtime observability was not assessed in this baseline.
- Root `prettier:check` fails on pre-existing `AGENTS.md` formatting and does not cover `docs/**`; `AGENTS.md` and other existing docs are not edited in M0. M4 adds a recursive docs format check and decides how to handle the pre-existing formatting debt.
- No agent run/token history was collected for this baseline, so there are no historical cost or phase-time values yet.
- No release has been produced from this workflow yet, so time-to-rollback and deployment metrics have no historical values.

## Gap map

| Gap                                                        | Evidence                                                                                                                                                                    | Layer(s)   | Planned module                                                                    |
| ---------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------- | --------------------------------------------------------------------------------- |
| No CI workflow                                             | `.github/` has no `workflows/`; scripts exist but are not run automatically                                                                                                 | L7, L5     | M4                                                                                |
| No Issue templates / DoR label; Issue not root record      | No `.github/ISSUE_TEMPLATE/`; no issue-first trace chain, owner-only DoR/`ready-for-agents` label, or recorded light-task gate                                              | L3, L1, L4 | M1                                                                                |
| No PR template / CODEOWNERS                                | Missing from `.github/` and repo root                                                                                                                                       | L4, L7     | M1, M4                                                                            |
| Root formatting check fails and ignores docs               | `npm run prettier:check` exits 1 warning `AGENTS.md` (pre-existing); glob covers root files + `.blueprint/**` only, excludes `docs/**`                                      | L5, L7     | M4 (recursive docs format check + decide pre-existing formatting debt)            |
| No ADR store                                               | No `docs/adr/` before this module                                                                                                                                           | L3, L1     | M2 (extend/apply M0 convention; no re-create)                                     |
| No reports store / baseline reporting                      | No `docs/superpowers/reports/` before this baseline                                                                                                                         | L3, L6     | M0, M6                                                                            |
| No agent evaluation suite / golden tasks / injection cases | Before M0: no `scripts/evals/`, no eval thresholds, and no repo-documented independent review protocol (M0 defines the protocol in the spec)                                | L5, L1     | M3, M4                                                                            |
| No agent-process telemetry or metrics                      | No telemetry for agent phases, CI duration, eval pass rate, interventions; product/app runtime observability not assessed in this baseline                                  | L6         | M6                                                                                |
| No cost/token ledger or interim cost stop enforcement      | No cost tracking for runs/PRs/deployed features; no ledger at `docs/superpowers/reports/agentic-sdlc-cost-ledger.md`; no numeric caps/kill switch                           | L6         | M3 (manual baseline + interim stop rule), M6 (numeric caps)                       |
| L2 tool/action controls are prose-only                     | Tool/action controls are prose in `AGENTS.md` + worktree isolation only; `opencode.jsonc` has no machine-enforced permissions/tool allowlists                               | L2         | M3 (tool/action policy + enforcement; MCP/custom agents deferred until justified) |
| Release/deploy records and rollback unautomated            | No release workflow; deployment is manual scripts; no release/deploy record, SBOM/provenance flow, or incident rollback runbook                                             | L7, L8     | M5, M6                                                                            |
| Skaffold/Kubernetes drift                                  | `kubernetes/skaffold.yml` is `apiVersion: skaffold/v1` and builds only `mraible/gateway`, `mraible/blog`, `mraible/store`                                                   | L7         | M5                                                                                |
| Sonar configured but not run                               | `<app>/buildSrc/src/main/groovy/jhipster.code-quality-conventions.gradle` and `<app>/src/main/docker/sonar.yml` exist for all six apps; no workflow runs Sonar              | L5, L7     | Deferred — owner decision after minimal M4 CI                                     |
| No automated dependency/secret security scan               | No workflow exists; no automated dependency or secret scan runs today                                                                                                       | L4, L5     | M4 — minimal security scan stays in the first CI gate                             |
| Dependabot disabled and incomplete                         | All entries `open-pull-requests-limit: 0`; root `npm` at `/` covers workspace; `gradle` entries only `/gateway`, `/blog`, `/store` (missing `/orders`, `/payments`, `/mfg`) | L7, L4     | M6 (stay disabled unless owner opts in after maintenance begins)                  |
| No maintenance playbook / incident loop                    | No documented triage/incident/rollback/lifecycle procedure beyond retros                                                                                                    | L8, L7     | M6                                                                                |
| Branch protection not in repo                              | Configured in GitHub settings, not tracked in files; not verified here                                                                                                      | L4, L7     | M0/M4 (owner action)                                                              |
| No custom OpenCode agents/commands/plugins or MCP          | Harness has only config + skills; not required for current workflow                                                                                                         | L1, L2     | Deferred — add only when justified, not a defect                                  |

## Baseline metrics to start tracking

No historical values exist yet for these; collection starts with the planned manual cost ledger at `docs/superpowers/reports/agentic-sdlc-cost-ledger.md` (manual baseline in M3, numeric caps in M6) and process records. Planned ledger columns: Date, Issue, Phase/Module, Agent/Model tier, Preset/Budget, Elapsed, Usage/tokens if available, Estimated cost, Human interventions, Outcome, Notes.

- Time per phase (Issue opened → phase exit; per phase and total).
- Human interventions (count and reason per task/phase).
- CI duration and result (per workflow/run; pass/fail and failure cause).
- Eval pass rate (per phase/case set and by change type: prompt/skill/AGENTS/router).
- Tokens and cost per output (per Issue/PR/phase; cost per merged PR; cost per deployed feature).
- Rework (review fix loops, failed verifications, reopened issues/PRs).
- Time to rollback (detection → rollback/deploy restored, when a release/deploy record exists).

## Open owner decisions

- Approve the [architecture spec](../specs/2026-12-20-agentic-sdlc-architecture.md), [ADR-0001](../../adr/0001-agentic-sdlc-and-gated-autonomy.md), and [approval matrix](../../agentic-sdlc/approval-matrix.md), then merge the M0 docs.
- Configure GitHub branch protection/rulesets in repository settings (not repo files), including protection of `main`.
- Choose a real host/cluster/domain later; until then keep Kubernetes K8s-ready and manifest-validated only.
- Set numeric per-phase budgets and kill-switch caps in M6 after the manual M3 baseline exists; until then the interim cost stop rule applies (owner selects `/budget` + `/preset`; agent stops and asks before heavy-tier batches or apparent overrun; owner can halt any run; record partial result and wait for recorded approval to resume).
- Keep Dependabot disabled during active development and extend Gradle coverage to orders/payments/mfg only if the owner later decides to enable it (all entries currently disabled; root `npm` at `/` covers the workspace).
- Decide in M4 whether a docs format check can reuse existing tooling without editing the pre-existing `AGENTS.md` formatting debt; otherwise defer it.
- Decide whether AI-driven CI review/triage is ever added (deferred under the no-paid-LLM-keys-in-CI constraint).

## Verification appendix

- **Branch/base:** `git status`/`git log` show branch `docs/agentic-sdlc-module-0` based on `main` at `d093f75` (after PR #32); the baseline inspection ran at `a596774` (after `feat/mfg-consumer-core` merged).
- **Spec and plan counts:** `git ls-tree -r --name-only a596774 docs/superpowers/specs` returns 42 tracked files at base, of which 27 are Markdown spec files (recursive, includes assets); on the current branch, `git ls-files docs/superpowers/specs` returns 43 tracked files / 28 Markdown after adding this module's spec. `git ls-files docs/superpowers/plans` returns 29 Markdown files.
- **`.github` inventory:** `git ls-files .github` returns `.github/dependabot.yml` only; no workflows directory, PR template, issue templates, or CODEOWNERS.
- **Dependabot:** `.github/dependabot.yml` has `open-pull-requests-limit: 0` on all entries; root `npm` entry at `/`; `gradle` entries only `/gateway`, `/blog`, `/store`; `/orders`, `/payments`, `/mfg` absent.
- **Sonar:** `Test-Path` returned `True` for `<app>/buildSrc/src/main/groovy/jhipster.code-quality-conventions.gradle` and `<app>/src/main/docker/sonar.yml` for all six apps (gateway, blog, store, orders, payments, mfg); no workflow file references Sonar.
- **Prettier:** `npm run prettier:check` exited 1 and warned `AGENTS.md` (pre-existing); its script glob covers root files + `.blueprint/**` only, excluding `docs/**`. Targeted `npx prettier --check` on the five M0 docs passes.
- **Compose/Kubernetes:** inspected `docker-compose/` files and `kubernetes/skaffold.yml`; Compose services were not started/runtime-verified; `skaffold.yml` shows `apiVersion: skaffold/v1` and builds only `mraible/gateway`, `mraible/blog`, `mraible/store`.
- **Build verification:** `npm ci` and `npm run build` succeeded in this worktree on 2026-12-20 (45 vulnerabilities incl. 6 critical reported; module-federation/chunk-size warnings emitted).
