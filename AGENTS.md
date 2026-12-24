# AGENTS.md

Repo-wide guidance for AI agents working in this repository. Per-service detail lives in each app's own `AGENTS.md` (`gateway/`, `blog/`, `store/`, `orders/`, `payments/`).

## Architecture

JHipster microservices monorepo built with npm workspaces, originally scaffolded from `reactive-mf.jdl` (repo root). Every app is reactive (Spring WebFlux) and builds with Gradle. Auth is OAuth2 via Keycloak; service discovery uses Consul.

| App        | Kind                          | HTTP port | Webapp dev port | Database             | Entities                                  |
| ---------- | ----------------------------- | --------- | --------------- | -------------------- | ----------------------------------------- |
| `gateway`  | gateway + microfrontend shell | 8080      | 9000            | PostgreSQL           | AppCard                                   |
| `blog`     | microservice                  | 8081      | 9001            | Neo4j                | Blog, Post, Tag                           |
| `store`    | microservice                  | 8082      | 9002            | MongoDB              | Product                                   |
| `orders`   | microservice                  | 8083      | 9003            | PostgreSQL           | Order                                     |
| `payments` | microservice                  | 8084      | 9004            | PostgreSQL           | Payment                                   |
| `mfg`      | microservice                  | 8085      | 9005            | PostgreSQL + PostGIS | CardProduct, Offer, Merchant, Branch, +11 |

Infrastructure via Docker Compose (`docker-compose/docker-compose.yml`): Consul 8500, Keycloak 9080 (HTTPS 9443).

The compose stack publishes every app port on the host: the gateway on 8080 and each service on its port from the table above. A browser document request to a service's own port is 302-redirected to its gateway route when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); protected `/api/**` calls made directly to a service return 401 without a bearer token, so direct access is for debugging only.

Keycloak advertises the host it was reached with: OIDC discovery, token and JWKS traffic use `http://keycloak:9080` over the compose network, and the gateway does not override the authorization endpoint. The browser must therefore be able to resolve `keycloak:9080` — for example with a hosts entry `127.0.0.1 keycloak` — or login cannot complete.

## Source of truth and entity generation

`reactive-mf.jdl` and each app's `.yo-rc.json` record the original scaffold only. Never modify the JDL to add entities, and never regenerate an app from it — regeneration overwrites local work.

To add a new entity, always use the JHipster **entity sub-generator** (`jhipster entity <Name>` in the owning app; load the `jhipster-add-entity` skill first). Its JDL-import/regeneration default does not apply here — this repo rule wins. Never hand-write the generated layers as a substitute for generation; use the generator's needles for follow-up changes. For gateway-owned data, generate in `gateway` (PostgreSQL + Liquibase); `orders` uses PostgreSQL + Liquibase the same way, while `blog` and `store` have no SQL/Liquibase.

## Commands

Run npm only from the repo root; the root workspaces forward to each app.

- `npm run watch` — dev servers for the apps.
- `npm run build` — production build for the apps; run it after creating a worktree (see `## Worktree policy`).
- `npm run docker-compose` / `npm run docker-compose:down` — start the compose stack (waits for health) / stop it.
- `npm run ci:backend:test --workspaces --if-present` / `npm run ci:frontend:test --workspaces --if-present` — backend / frontend tests.
- `npm run backend:unit:test --workspace <app>` — the whole backend unit + integration suite for one app, always the whole suite rather than only the changed test classes. PR CI runs it for every touched backend app; a local merge runs it once on the merged result (see `## Git & PR workflow`).
- `npm run webapp:test --workspace <app>` — frontend tests for a single app.
- e2e flow: `ci:e2e:prepare` → `ci:e2e:run` → `ci:e2e:teardown` (all via `npm run`).
- `npm run java:docker` — build the jib container images.
- `npm run prettier:format` / `npm run prettier:check` — format / verify formatting.
- The compose stack is per-checkout: copy `docker-compose/.env.example` to `docker-compose/.env` and set a unique `COMPOSE_PROJECT_NAME`. Compose refuses to start without it, and named volumes are prefixed with the project name, so reusing a name shares containers and volumes with another checkout. Before editing a compose file, still confirm which project actually runs the stack from container labels (`docker inspect --format '{{ index .Config.Labels "com.docker.compose.project.config_files" }}' <container>`), not from the documented entrypoint.

## Build & test prerequisites

Use the Gradle wrapper shipped with each app (`gradlew` on Windows); never a system Gradle installation. Docker must be running for integration tests that use Testcontainers. All apps are on Spring Boot 4.1 (gateway 4.1.3, the services 4.1.1). Boot 4.1 renamed property namespaces — for example `spring.data.mongodb.*` became `spring.mongodb.*` — so use the 4.1 names in config and compose overrides; an old name is silently ignored and the app falls back to its localhost default. When an env override or compose override does not take effect, check the framework's configuration metadata or binding code for the property's real name and semantics before changing the application config — a stale property name is ignored without error.

## Conventions

- Frontend unit tests use Vitest — not the outdated test runner named in upstream docs. e2e tests use Cypress.
- i18n: every UI string gets a translation key in the JSON i18n files; never hardcode strings.
- **Verify claims with commands:** before publishing a document, or stating a factual claim (test/command results, file contents, behaviour), run the relevant command and report what it actually output — never report from memory or inference.
- **Align every clock that ends a login:** when a login dies after idle time, measure the idle interval and align every clock that expires the same login — the gateway reactive session timeout and the IdP's `ssoSessionIdleTimeout` — before changing config; compose runs the prod profile at the 30-minute default while dev sets 4h.
- If a generated-entity test fails validation, fix the test data — never the test architecture.
- **Guard contracts on generated entities:** a hand-written list that mirrors what the entity generator produces — landing menu links, federation exposes, route lists — gets a test that derives its expected values from the generated source (`entities/menu.tsx`, `entities/routes.tsx`), never from a frozen copy of the generator's output. Prefer deriving the list itself, as the `payments` landing menu does, over maintaining it by hand.
- Module federation: in each app's `module-federation.config.ts`, shared-mapping `import` paths must be relative to the Vite `root` (`src/main/webapp`), e.g. `` `./${map}` `` — never prefix them with `./src/main/webapp/`, or the virtual `mf-localSharedImportMap` imports resolve to a doubled path and the dev server fails.
- **Harness teaching mode (opt-in):** at the start of every task — **before any exploration, planning or first tool call** — read the shared state file outside git at `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows); it holds `{ "enabled": true | false }`. When it parses to an object with `"enabled": true`, invoke the `harness-teaching` skill and follow `.opencode/skills/harness-teaching/SKILL.md` — open with `Teaching mode is ON — /teach off disables it.` and add brief additive `> **Harness note:**` blocks at harness milestones without changing approvals, routing, commands or gates. Treat a state file that is missing or malformed, unreadable or non-boolean as off (emit nothing). Toggle or inspect the state only with `/teach on|off|status`; never write the file yourself.

## Clarifying questions

For every non-trivial request, ask clarifying questions before starting any work (including exploration). Skip them only when the request is fully specified with no room for interpretation, and say so when you skip. When Superpowers is invoked, also follow the prereq list in `## Superpowers prereq list`.

## Superpowers prereq list

Before starting any Superpowers task, work through this prereq list. Goal for every recommendation: maximum value at the least possible cost — the cheapest adequate option, never premium by default.

1. **Classify task** (from the request, no exploration): light (no `@medium`/`@heavy` dispatch — e.g. quick lookup, tiny doc edit) or medium/heavy. If ambiguous, treat as medium. Light skips items 2–4. If a light task grows into medium/heavy, stop and run them before continuing.
2. **Confirm scope and Definition of Done** (medium/heavy): resolve ambiguities (see `## Clarifying questions`) and state what "done" and its verification are. Fold this into the same prereq prompt as items 3–4 so the user answers once.
3. **Budget — hard gate** (medium/heavy): recommend `/budget` with a one-line reason — available modes are `normal`, `budget`, `quality`, and `deep`: `normal` (default tier `@medium`) balances quality and cost, routing by task complexity and returning to preset tier defaults for substantial/heavy work; `budget` (default tier `@fast`) aggressively saves cost, defaulting to the cheapest tier and escalating only when needed (`@medium` for multi-file edits, refactors, test suites and build fixes; `@heavy` only when user-requested or after ≥2 `@medium` failures) for routine medium work; `quality` (default tier `@medium`) is quality-first, using stronger tiers liberally (`@medium`/`@heavy`, with uncapped dispatches when justified) and preferring thoroughness over speed when output quality matters more than cost; `deep` (default tier `@heavy`) is deep-analysis mode, heavy-first for architecture/debug/security/tradeoff analysis with long heavy runs and no premature downshift, for high-risk or project-scale work or after cheaper attempts fail. Ask the user to select one with `/budget <mode>` and wait before task work.
4. **Preset — hard gate** (medium/heavy): recommend `/preset` from `opencode-model-router.overrides.jsonc` with a one-line reason and quota note; ask the user to confirm/select it and wait. Keep every preset listed as a selectable option; the table gives the recommended default, not an exclusion:

   | Task shape                                             | Recommend                   | Why / quota                                                                                    |
   | ------------------------------------------------------ | --------------------------- | ---------------------------------------------------------------------------------------------- |
   | Routine backend/microservice                           | `myopencode-ms-base`        | Value pick: deepseek-v4.1-flash, rank 90, ≈43,300/5h                                           |
   | Heavy backend (architecture, RCA, security, migration) | `myopencode-ms-top`         | step-5 heavy-only, rank 95, ≈1,700/5h — batch heavy calls; medium stays on deepseek-v4.1-flash |
   | Backend alternative / step-5 quota tight               | `myopencode-ms-mid`         | Value alternative: deepseek-v4.1-flash, rank 90, ≈43,300/5h                                    |
   | Routine frontend                                       | `myopencode-fe-base`        | Value pick: deepseek-v4.1-flash, rank 90, ≈43,300/5h, #3 webdev                                |
   | Complex UI / design system / redesign                  | `myopencode-fe-top`         | qwen4-max heavy-only, #1 LMArena webdev, ≈463/5h; medium stays on deepseek-v4.1-flash          |
   | Frontend alternative / top quota tight                 | `myopencode-fe-mid`         | minimax-m4 heavy-only, #2 webdev, rank 86, ≈790/5h; medium stays on deepseek-v4.1-flash        |
   | All ranked models exhausted/unavailable                | `myopencode-quota-fallback` | Automatic terminal fallback (free deepseek-v4.1-flash-free, rank 48; no Go allowance)          |

5. **Workspace & environment pre-flight** (agent-side, before writes): confirm worktree isolation per `## Worktree policy`; only if the task needs Docker/Compose/Testcontainers/Keycloak, confirm those are ready.

## Git & PR workflow

- Default branch is `main`. **Never push directly to `main`** — every change, no matter how small, goes through a feature branch and a pull request. Enforcement lives in the GitHub repo settings (branch protection / rulesets), not in any file here.
- **Task loop before integration:** never integrate or complete a task on its first pass. Drive each task through implement → review → fix loops, then verify the whole branch before it merges: PR-bound work is verified by PR CI as the single owner of those checks, while a local merge runs the suites once on the merged result (see `### Verification ownership` below).
- **Resume an exhausted implementation subagent:** when an implementation subagent exhausts its tool budget before editing, resume the same session with its recorded plan and a fresh budget instead of re-exploring from scratch.
- **Session isolation:** One branch and one worktree per _task_, not per session. Never edit files on `main`. Integrate finished work through a pull request from the feature branch; the main checkout stays on `main` and only fast-forwards via `git pull` after that PR merges — never merge into `main` locally and push it. Several sessions may deliberately share one worktree (for example one implementing, one reviewing); say so in your summary when you reuse one. Read-only sessions create nothing. The detection guard lives in `## Worktree policy` below; do not restate it here.

- Dependabot is pre-configured in `.github/dependabot.yml` (monthly, currently disabled via `open-pull-requests-limit: 0`); see the comments in that file to enable it.

### Verification ownership

Each quality check has one owner; never rerun a check locally that PR CI already runs as the finishing gate. Normal TDD runs while implementing are unaffected.

- **PR-bound work:** `.github/workflows/ci.yml` is the single verifier. Its `validate` job checks changed-file formatting, secret scan/`npm audit`, repository validator tests and eval seeds; its `test` matrix runs `backend:unit:test`, `webapp:test` and `build` for every app changed in the PR diff. Do not run those suites, builds or format checks locally as a finishing gate before pushing to a PR — push, open the PR, and use the CI checks as the merge gate. Fix failures from CI output and push again.
- **Local merge (no PR):** no PR CI runs, so after merging locally run the whole-branch checks once on the merged result (backend suites and frontend tests/build for touched apps, changed-file formatting, `git diff --check`) before deleting the branch/worktree. Do not also run them before the merge.
- **Deviation from `finishing-a-development-branch`:** skip Step 1 (run the project's full test suite before the menu) in this repo. For push + PR and keep-as-is, run no local suite; for merge locally, run the tests only after merging in Step 5. Steps 2–4 and 6 stay as written.

## Worktree policy

The Step 0 guard in the `using-git-worktrees` skill is authoritative for detection. This section records the repo-specific overrides: where the skill's defaults are wrong for this repo, and what to do in the states the skill leaves open.

**Pre-flight — run before the first write of any task:**

1. `git rev-parse --git-dir` and `git rev-parse --git-common-dir`
2. `git rev-parse --show-superproject-working-tree` (non-empty ⇒ submodule, treat as a normal checkout)
3. `git status --short --branch`

**Decision — first matching row wins:**

| Pre-flight result                                 | Action                                                                                                                                                           |
| ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `git-dir` ≠ `common-dir`, no superproject         | **Already isolated. Reuse this worktree; do not create another.** Detached HEAD is normal here — `git switch -c <type>/<task>` in place when a branch is needed. |
| `git-dir` == `common-dir`, working tree dirty     | **Stop and ask.** Never start a worktree from uncommitted work; stash or commit first.                                                                           |
| `git-dir` == `common-dir`, on `main`              | Create exactly one with `opencode.worktree_create`, then work there.                                                                                             |
| `git-dir` == `common-dir`, on a non-`main` branch | Reuse it when it is this task's branch; otherwise ask before switching or creating.                                                                              |

**Hard rules:**

- Never edit files in the main checkout. The skill permits "work in place"; this repo does not.
- Never create a worktree when pre-flight says you are already in one — regardless of branch name or HEAD state. Branch state is not evidence of isolation; the two-path comparison is. Creating one while already isolated is a policy violation, not extra safety.
- A worktree with uncommitted changes **is** the task's workspace. Reuse it; never start a fresh tree beside it.
- Do not hand-roll worktrees with `git worktree add` unless the native tool is unavailable — and if you must, still place them in one of the two allowed locations above.

**Bootstrap a new worktree — always:** immediately after a worktree is created, run `npm ci` and then `npm run build` from the repo root, before any other work in it. Both must succeed; a failing install or build is fixed first, never worked around.

## Where rules live

- Per-service guidance: `gateway/AGENTS.md`, `blog/AGENTS.md`, `store/AGENTS.md`, `orders/AGENTS.md`, `payments/AGENTS.md`, `mfg/AGENTS.md`.
- Infrastructure docs: `docker-compose/README-DOCKER-COMPOSE.md`, `kubernetes/K8S-README.md`.
- Kubernetes uses raw manifests with kustomize and skaffold — no Helm.

## Retrospectives

- The retrospective record for this repo is `docs/superpowers/retrospectives.md` — it holds `## Standing lessons`, `## Materialized lessons`, and newest-first entries. Archived entries and older lessons live in `docs/superpowers/retrospectives-archive.md`. Never create a second retro file, and never delete entries. Before opening the pull request, agents follow the installed `plan-retrospectives` skill at `.opencode/skills/plan-retrospectives/SKILL.md` to record and analyze the branch's work and request one batched approval; approved lessons are queued and implemented only after that PR merges (subject to the skill's consent gate; if the file carries the opt-out marker, never record). No retro content is injected at session start.
- One data file for the whole monorepo — do not install per-app copies in `gateway/`, `blog/`, `store/`.
