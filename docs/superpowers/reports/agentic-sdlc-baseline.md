# Agentic SDLC Baseline — myportfoliov2

Date: 2026-12-20
Base: `docs/agentic-sdlc-module-0` at `b189ba1` (branched from `feat/mfg-consumer-core`)
Method: Direct repository inspection and command checks in this worktree on 2026-12-20. Only verified facts are recorded below.
Related: [Agentic SDLC for myportfoliov2 — Architecture](../specs/2026-12-20-agentic-sdlc-architecture.md), [ADR-0001: Agentic SDLC with gated autonomy and deterministic CI](../../adr/0001-agentic-sdlc-and-gated-autonomy.md)

## Summary

myportfoliov2 has strong process and domain guidance (`AGENTS.md` root + per-app) and a working local agent harness (OpenCode + Superpowers + repo skills + model-router profiles), plus a functional build and Compose stack. It is missing the machinery that turns those into a governed, measurable SDLC: GitHub Actions CI, issue/PR templates and ownership, an ADR store, an eval suite, observability/traces and a cost/token ledger, release/deploy/rollback automation, and a maintenance playbook. This baseline records the verified starting point for modules M0–M7.

## Verified assets

### Stack and applications

- JHipster reactive microservices monorepo built with npm workspaces; Spring Boot 4.1 WebFlux (gateway 4.1.3, services 4.1.1); Gradle build per app.
- Apps: gateway (8080, dev webapp 9000, PostgreSQL, AppCard entity, gateway + microfrontend shell); blog (8081/9001, Neo4j, Blog/Post/Tag); store (8082/9002, MongoDB, Product); orders (8083/9003, PostgreSQL, Order); payments (8084/9004, PostgreSQL, Payment); mfg (8085/9005, PostgreSQL + PostGIS, CardProduct/Offer/Merchant/Branch + 11 more).
- Auth via OAuth2/Keycloak; service discovery via Consul; both via Docker Compose.
- Keycloak advertises the host it was reached with; browser must resolve `keycloak:9080` (e.g. hosts entry) for login to complete.
- Direct browser requests to a service port are 302-redirected to the gateway route when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); direct protected `/api/**` calls return 401 without a bearer token.

### Agent harness

- `opencode.jsonc` contains only `$schema` and `worktree.directory: "../myportfoliov2.worktrees"`.
- Repo-local skills: `.opencode/skills/jhipster-create-microservice`, `.opencode/skills/plan-retrospectives`, `.opencode/skills/router-tune`.
- `.opencode/router-profiles/` exists.
- Superpowers skills are available at harness level.
- No `.mcp.json`, no custom agents/commands/plugins, no repo `opencode-model-router.overrides.jsonc`.

### Process guidance

- Root `AGENTS.md` plus per-app `AGENTS.md` for gateway, blog, store, orders, payments, mfg.
- Rules cover: architecture and ports; JDL/generator source-of-truth boundaries (use JHipster entity sub-generator, never regenerate apps); worktree policy with pre-flight checks; Superpowers prereq gates (`/budget`, `/preset` with model-router presets); implement → review → fix task loop and branch verification before integration; never push to `main`; verification of claims with commands; i18n keys for all UI strings; Liquibase rules; module-federation shared-import rule; retro record in `docs/superpowers/retrospectives.md` via `plan-retrospectives`.

### Knowledge and state

- `docs/superpowers/`: `assets/`, `plans/` (29 files), `specs/` (35 files), `mfg-timeline.md`, `retrospectives.md`, `retrospectives-archive.md`.
- Specs follow a `DATE` / `Status` / `Scope` header with Intent, Goals, Non-goals, numbered decisions, Testing/Delivery sections (variations exist across files).
- No `docs/superpowers/reports/` existed before this baseline; no `docs/adr/` existed before this module.

### Build and test scripts

Root `package.json` scripts include: `build`, `ci:backend:test`, `ci:frontend:test`, `webapp:test`, `ci:e2e:package`, `ci:e2e:prepare`, `ci:e2e:run`, `ci:e2e:teardown`, `java:docker`, `java:docker:arm64`, `docker-compose`, `docker-compose:down`, `prettier:check`, `prettier:format`, `verify:deps`, `watch`, plus per-app build/watch/cleanup scripts. Per-app tooling: Gradle tests/checkstyle/spotless, Vitest, Cypress. Prettier 3.9.6 is a root devDependency; frontend unit tests use Vitest, e2e uses Cypress.

### Docker Compose

- Files: `docker-compose/docker-compose.yml`, `.env.example`, `README-DOCKER-COMPOSE.md`, `.yo-rc.json`.
- Services: gateway, gateway-postgresql, blog, blog-neo4j, store, store-mongodb, orders, orders-postgresql, payments, payments-postgresql, mfg, mfg-postgresql, consul, consul-config-loader, keycloak, keycloak-data.
- `COMPOSE_PROJECT_NAME` is required (copy `.env.example` → `.env`, unique per checkout); named volumes are prefixed with the project name.
- Spring Boot 4.1 property names apply (e.g. `spring.mongodb.*`, not `spring.data.mongodb.*`); stale names are silently ignored.

### Kubernetes

- `kubernetes/` entries: `blog-k8s`, `gateway-k8s`, `mfg-k8s`, `orders-k8s`, `payments-k8s`, `registry-k8s`, `store-k8s`, `kustomization.yml`, `namespace.yml`, `skaffold.yml`, `kubectl-apply.sh`, `K8S-README.md`, `.yo-rc.json`.
- `kubernetes/skaffold.yml` is `apiVersion: skaffold/v1` and builds only `mraible/gateway`, `mraible/blog`, `mraible/store` — not all six apps.
- No release workflow; deployment is via manual scripts.

### CI and quality

- `.github/` contains only `modernize/` and `dependabot.yml`.
- No `.github/workflows`; no PR template; no issue templates; no CODEOWNERS.
- `dependabot.yml` is deliberately disabled (`open-pull-requests-limit: 0`) and covers npm root + gradle gateway/blog/store only (orders/payments/mfg missing).
- Sonar config exists in all six apps' `buildSrc/src/main/groovy/jhipster.code-quality-conventions.gradle` and `gateway/src/main/docker/sonar.yml`, but no CI workflow runs Sonar.

### Verification snapshot from this checkout

- Branch `docs/agentic-sdlc-module-0` at `b189ba1`, branched from `feat/mfg-consumer-core`.
- `npm ci` succeeded and reported 45 vulnerabilities including 6 critical in output.
- `npm run build` succeeded and emitted module-federation/chunk-size warnings.
- `docs/superpowers/specs/` has 35 files; `docs/superpowers/plans/` has 29 files.

## Baseline scope notes

- Inspection was read-only against this checkout plus the command checks above; Docker Compose services (Keycloak, Consul, databases), backend integration tests, and browser e2e flows were not started for this baseline.
- `npm ci` and `npm run build` succeeded on 2026-12-20; the vulnerability counts (45 total, 6 critical) and warnings (module-federation/chunk-size) are reported from that command output and are not remediated in M0.
- Branch protection/ruleset state in GitHub settings is not visible from repository files and is left as an owner action.
- No agent run/token history was collected for this baseline, so there are no historical cost or phase-time values yet.
- No release has been produced from this workflow yet, so time-to-rollback and deployment metrics have no historical values.

## Gap map

| Gap                                                   | Evidence                                                                                                       | Layer(s) | Planned module                                   |
| ----------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | -------- | ------------------------------------------------ |
| No CI workflow                                        | `.github/` has no `workflows/`; scripts exist but are not run automatically                                    | L7, L5   | M4                                               |
| No issue templates / DoR label; Issue not root record | No `.github/ISSUE_TEMPLATE/`; no issue-first trace chain                                                       | L3, L1   | M1                                               |
| No PR template / CODEOWNERS                           | Missing from `.github/` and repo root                                                                          | L4, L7   | M1, M4                                           |
| No ADR store                                          | No `docs/adr/` before this module                                                                              | L3, L1   | M2 (convention seeded in M0)                     |
| No reports store / baseline reporting                 | No `docs/superpowers/reports/` before this baseline                                                            | L3, L6   | M0, M6                                           |
| No agent eval suite / golden tasks / injection cases  | No `scripts/evals/`; no eval thresholds                                                                        | L5       | M3, M4                                           |
| No observability/traces or process metrics            | No telemetry for agent phases, CI duration, eval pass rate, interventions                                      | L6       | M6                                               |
| No cost/token ledger                                  | No cost tracking for runs/PRs/deployed features; no budgets or kill switch                                     | L6       | M3, M6                                           |
| No release workflow or release/deploy record          | No tag/publish automation; no release notes/SBOM flow                                                          | L7       | M5                                               |
| No deploy/rollback runbook                            | Deployment is manual scripts; no incident rollback procedure                                                   | L7, L8   | M5, M6                                           |
| Skaffold/Kubernetes drift                             | `skaffold.yml` is `apiVersion: skaffold/v1` and builds only `mraible/gateway`, `mraible/blog`, `mraible/store` | L7       | M5                                               |
| Sonar configured but not run                          | Sonar config in six apps + `gateway/src/main/docker/sonar.yml`; no CI workflow invokes it                      | L5, L7   | M4                                               |
| Dependabot disabled and incomplete                    | `open-pull-requests-limit: 0`; covers npm root + gradle gateway/blog/store only                                | L7, L4   | M6 (coverage), M4 (CI checks)                    |
| No maintenance playbook / incident loop               | No documented triage/incident/rollback/lifecycle procedure beyond retros                                       | L8, L7   | M6                                               |
| Branch protection not in repo                         | Configured in GitHub settings, not tracked in files; not verified here                                         | L4, L7   | M0/M4 (owner action)                             |
| No custom OpenCode agents/commands/plugins or MCP     | Harness has only config + skills; not required for current workflow                                            | L1, L2   | Deferred — add only when justified, not a defect |
| Manual ledger may be needed initially                 | No known automated usage/cost export; ledger starts manual/structured                                          | L6       | M3, M6                                           |

## Baseline metrics to start tracking

No historical values exist yet for these; collection starts with the M3/M6 cost ledger and process records.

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
- Set numeric per-phase budgets and stop-loss thresholds after the manual/structured cost baseline exists.
- Decide when to enable Dependabot and extend its coverage to orders/payments/mfg.
- Decide whether AI-driven CI review/triage is ever added (deferred under the no-paid-LLM-keys-in-CI constraint).
