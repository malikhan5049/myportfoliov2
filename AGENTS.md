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
- `npm run docker-compose` / `npm run docker-compose:down` — start the compose stack (waits for health) / stop it. Starts gateway only by default; name services after `--` (e.g. `npm run docker-compose -- mfg blog payments`).
- `npm run ci:backend:test --workspaces --if-present` / `npm run ci:frontend:test --workspaces --if-present` — backend / frontend tests.
- `npm run backend:unit:test --workspace <app>` — backend unit tests for one app (no Docker required).
- `npm run backend:integration:test --workspace <app>` — optional backend integration tests (Testcontainers, Docker required; run when touching repository/DB/migrations/auth/integration wiring, before release, or on request).
- `npm run webapp:test --workspace <app>` — frontend tests for a single app.
- e2e flow: `ci:e2e:prepare` → `ci:e2e:run` → `ci:e2e:teardown` (all via `npm run`).
- `npm run java:docker` — build the jib container images.
- `npm run prettier:format` / `npm run prettier:check` — format / verify formatting.
- The compose stack is per-checkout: copy `docker-compose/.env.example` to `docker-compose/.env` and set a unique `COMPOSE_PROJECT_NAME`. Compose refuses to start without it, and named volumes are prefixed with the project name, so reusing a name shares containers and volumes with another checkout. Before editing a compose file, still confirm which project actually runs the stack from container labels (`docker inspect --format '{{ index .Config.Labels "com.docker.compose.project.config_files" }}' <container>`), not from the documented entrypoint.

## Build & test prerequisites

Use the Gradle wrapper shipped with each app (`gradlew` on Windows); never a system Gradle installation. Docker is needed only for integration tests (Testcontainers) and e2e tests — not for backend unit tests or webapp tests/build. All apps are on Spring Boot 4.1 (gateway 4.1.3, the services 4.1.1). Boot 4.1 renamed property namespaces — for example `spring.data.mongodb.*` became `spring.mongodb.*` — so use the 4.1 names in config and compose overrides; an old name is silently ignored and the app falls back to its localhost default. When an env override or compose override does not take effect, check the framework's configuration metadata or binding code for the property's real name and semantics before changing the application config — a stale property name is ignored without error.

## Conventions

- Frontend unit tests use Vitest — not the outdated test runner named in upstream docs. e2e tests use Cypress.
- i18n: every UI string gets a translation key in the JSON i18n files; never hardcode strings.
- **Verify claims with commands:** before publishing a document, or stating a factual claim (test/command results, file contents, behaviour), run the relevant command and report what it actually output — never report from memory or inference.
- **Verify document contracts structurally:** when a test or review checks a Markdown or skill document contract, assert inline code, relative links and state variants with deterministic tests instead of substring checks alone.
- **Align every clock that ends a login:** when a login dies after idle time, measure the idle interval and align every clock that expires the same login — the gateway reactive session timeout and the IdP's `ssoSessionIdleTimeout` — before changing config; compose runs the prod profile at the 30-minute default while dev sets 4h.
- If a generated-entity test fails validation, fix the test data — never the test architecture.
- **Guard contracts on generated entities:** when a hand-written list mirrors what the entity generator produces — landing menu links, federation exposes, route lists — prefer deriving it from the generated source (`entities/menu.tsx`, `entities/routes.tsx`) rather than a frozen copy of the generator's output; add a test when the contract is non-obvious.
- Module federation: in each app's `module-federation.config.ts`, shared-mapping `import` paths must be relative to the Vite `root` (`src/main/webapp`), e.g. `` `./${map}` `` — never prefix them with `./src/main/webapp/`, or the virtual `mf-localSharedImportMap` imports resolve to a doubled path and the dev server fails.
- **Harness teaching mode (opt-in):** at the start of every task — **before any exploration, planning or first tool call** — read the shared state file outside git at `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows); it holds `{ "enabled": true | false }`. When it parses to an object with `"enabled": true`, invoke the `harness-teaching` skill and follow `.opencode/skills/harness-teaching/SKILL.md` — open with `Teaching mode is ON — /teach off disables it.` and add brief additive `> **Harness note:**` blocks at harness milestones without changing approvals, routing, commands or gates. Treat a state file that is missing or malformed, unreadable or non-boolean as off (emit nothing). Toggle or inspect the state only with `/teach on|off|status`; never write the file yourself.
- **AI-native solutions architect (always-on):** at the start of every task and whenever architecture, agents, MCP/tools, model routing, evals, cost/latency, data/privacy or guardrails decisions arise, invoke the `ai-native-solutions-architect` skill and follow `.opencode/skills/ai-native-solutions-architect/SKILL.md`. It is advisory only: give concise `> **Architect note:**` guidance without derailing the current task, and never edit code, change routing or approvals, or override other skills.
- **Evaluate agents from a pre-change snapshot:** when evaluating an agent against a historical requirement, run it from a pre-change snapshot with only the current process inputs overlaid — never against the current tree.

## Clarifying questions

Ask clarifying questions only for genuinely ambiguous or irreversible decisions. When a request is clear, state your assumptions briefly and proceed without waiting for confirmation. When Superpowers is invoked, also follow the prereq list in `## Superpowers prereq list`.

## Session intake

Every request in a session is classified via the `sdlc-intake` skill (`.opencode/skills/sdlc-intake/SKILL.md`) before any implementation or planning. Info-only requests create no issue. **Only substantial repo changes create a GitHub Issue and its own worktree** (see `## Worktree policy`), and the Issue URL is recorded in the session. Small/non-substantial repo changes create no Issue and no worktree — on `main`, create a short-lived feature branch in the main checkout (`git switch -c <type>/<task>`) and make the change there; on a non-`main` branch, make the change in that same branch.

- Substantial work creates the Issue: compact `task.yml` is the default lane; planning/feature or risk-flagged work uses `feature.yml` with its full required questions before Superpowers runs. Borderline work defaults to the compact lane, so it is treated as substantial (Issue + worktree).
- Issue lifecycle and project fields are updated with `node scripts/sdlc/issue.mjs` while the owner is present (Approve-then-act); `ready-for-agents` remains owner-only and detached/autonomous runs never create, edit, or close issues.
- PRs close issues with `Closes #N` when an Issue exists.
- See `.opencode/skills/sdlc-intake/SKILL.md` and `docs/agentic-sdlc/projects.md` for the full workflow.

## Superpowers prereq list

Before starting any Superpowers task, work through this lightweight list. Goal for every recommendation: maximum value at the least possible cost — the cheapest adequate option, never premium by default.

1. **Classify task** (from the request, no exploration): light (no `@medium`/`@heavy` dispatch — e.g. quick lookup, tiny doc edit) or medium/heavy. If ambiguous, treat as medium. If a light task grows into medium/heavy, run items 2–3 before continuing.
2. **State scope and verification briefly** (medium/heavy): resolve genuine ambiguities (see `## Clarifying questions`) in the same prompt and state what "done" and its verification are; proceed once stated unless the decision is irreversible.
3. **Budget and preset (task-start gate):** applies to every request/task, including info-only and non-Superpowers tasks (`sdlc-intake` applies it at session start). Before exploring, planning or implementing, analyze task complexity from the request alone and compare it with the current `/budget` mode and `/preset` from the router header. The router header reflects persisted global state, not an owner choice made this session — never skip the check because values appear active. If the budget mode and preset fit the task, proceed without asking. If they do not fit (for example `quality` + `myopencode-ms-top` or `mycopilot-ms-top` for a very simple task, or `budget` + `myopencode-ms-base`/`mycopilot-ms-mid` for complex architecture/design), briefly state the mismatch, recommend the best-suited budget mode and preset from the provider tables below (include the matching `mycopilot-*` preset when GitHub Copilot is available or preferred; never switch providers silently), and ask the owner to select the budget mode and preset (or confirm keeping the current values). Wait for the owner's decision before continuing. Once the owner selects or confirms values in-session, apply them yourself — never tell the owner to run `/budget` or `/preset` after they already chose: merge the selected `activeMode` and `activePreset` into `~/.config/opencode/opencode-model-router.state.json` (`%USERPROFILE%\.config\opencode\opencode-model-router.state.json` on Windows) as valid JSON while preserving existing keys, verify the file contains the chosen values, report them, and proceed (the router re-reads the state file per turn, so the new values apply from the next turn and override `opencode-model-router.overrides.jsonc` defaults — do not edit the overrides file for a session selection). Never change the budget mode or preset without the owner's explicit selection or confirmation; if applying the state fails or a selected name is undefined, tell the owner and ask them to run `/budget <mode>` and `/preset <preset>` instead:
   - Budget modes: `normal` (default `@medium`), `budget` (cheapest tier, escalate only when needed), `quality` (`@medium`/`@heavy` freely), `deep` (`@heavy`, high-risk/architecture/debug analysis).
   - Provider families:
     - `myopencode-*` — OpenCode Go allowance. Quota step-down per family: `-top`/`-mid` → `-base` → `myopencode-quota-fallback`; when any shared Go meter is rate-limited or ≥85%, skip paid rungs and use `myopencode-quota-fallback` directly.
     - `mycopilot-*` — GitHub Copilot models, with blended token-price proxy cost (`0.25*input + 0.75*output`) and no published monthly quota. Fallback chains (full remaining chains; plugin 2.17 fallback is advisory prompt guidance only, provider-keyed, non-recursive):
       - `mycopilot-fe-top -> myopencode-fe-top -> myopencode-fe-base -> myopencode-quota-fallback`
       - `mycopilot-fe-mid -> myopencode-fe-mid -> myopencode-fe-base -> myopencode-quota-fallback`
       - `mycopilot-ms-top -> myopencode-ms-top -> myopencode-ms-base -> myopencode-quota-fallback`
       - `mycopilot-ms-mid -> myopencode-ms-mid -> myopencode-ms-base -> myopencode-quota-fallback`
     - Selection rule: suggest the matching `mycopilot-*` preset alongside the `myopencode-*` default when GitHub Copilot is available or preferred; otherwise `myopencode-*`. Never switch providers silently.
     - Verify live model picks, ranks and costs with `router-tune` (e.g. `capabilities --provider <id>` / `status`) before quoting numbers.
   - Preset reference table (picks from the 2027-01-01 refresh; ranks 0-99):

   | Task shape                                             | OpenCode Go preset          | GitHub Copilot preset | Why / quota / fallback                                                                                                                                                                                                                                                                                                             |
   | ------------------------------------------------------ | --------------------------- | --------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
   | Routine backend/microservice                           | `myopencode-ms-base`        | `mycopilot-ms-mid`    | Go: medium/heavy deepseek-v4.1-flash (rank 88, ≈1,454,880/wk (43,300/5h) · $100/mo). Copilot: gpt-6-luna on fast/medium/heavy (rank 48, blended $0.400/1M) → `myopencode-ms-mid` → `myopencode-ms-base` → `myopencode-quota-fallback`.                                                                                             |
   | Heavy backend (architecture, RCA, security, migration) | `myopencode-ms-top`         | `mycopilot-ms-top`    | Go: heavy step-5 (rank 95, ≈14,314/wk (426/5h) · $15/mo), medium deepseek-v4.1-flash — batch heavy calls. Copilot: gpt-6-luna fast/medium, claude-opus-5.5 heavy (rank 99, blended $16.000/1M) → `myopencode-ms-top` → `myopencode-ms-base` → `myopencode-quota-fallback`.                                                         |
   | Backend alternative / step-5 quota tight               | `myopencode-ms-mid`         | `mycopilot-ms-mid`    | Go: medium/heavy deepseek-v4.1-flash (rank 88, ≈1,454,880/wk (43,300/5h) · $100/mo). Copilot: gpt-6-luna on fast/medium/heavy (rank 48, blended $0.400/1M) → `myopencode-ms-mid` → `myopencode-ms-base` → `myopencode-quota-fallback`.                                                                                             |
   | Routine frontend                                       | `myopencode-fe-base`        | `mycopilot-fe-mid`    | Go: medium/heavy deepseek-v4.1-flash (rank 88, #4 webdev, ≈1,454,880/wk (43,300/5h) · $100/mo). Copilot: gpt-6-luna on fast/medium/heavy (rank 48, blended $0.400/1M) → `myopencode-fe-mid` → `myopencode-fe-base` → `myopencode-quota-fallback`.                                                                                  |
   | Complex UI / design system / redesign                  | `myopencode-fe-top`         | `mycopilot-fe-top`    | Go: fast free deepseek-v4.1-flash-free; medium deepseek-v4.1-flash (rank 88); heavy kimi-k3.2-flash (rank 99, #1 LMArena webdev, ≈89,040/wk (2,650/5h) · $15/mo). Copilot: gpt-6-luna fast/medium, claude-opus-5.5 heavy (rank 99, blended $16.000/1M) → `myopencode-fe-top` → `myopencode-fe-base` → `myopencode-quota-fallback`. |
   | Frontend alternative / top quota tight                 | `myopencode-fe-mid`         | `mycopilot-fe-mid`    | Go: same models as fe-top (kimi-k3.2-flash heavy, rank 99, ≈89,040/wk (2,650/5h) · $15/mo; medium deepseek-v4.1-flash). Copilot: gpt-6-luna on fast/medium/heavy (rank 48, blended $0.400/1M) → `myopencode-fe-mid` → `myopencode-fe-base` → `myopencode-quota-fallback`.                                                          |
   | All ranked models exhausted/unavailable                | `myopencode-quota-fallback` | — (chain terminus)    | Automatic terminal fallback: free deepseek-v4.1-flash-free (rank 48; no Go allowance). Every Copilot chain ends here.                                                                                                                                                                                                              |

4. **Workspace & environment pre-flight** (agent-side, before writes): follow `## Worktree policy` for isolation — only substantial work creates a GitHub Issue and its own worktree; small work creates no worktree or Issue and stays on the existing non-`main` branch (or a short-lived feature branch from `main` in the main checkout); only if the task needs Docker/Compose/Testcontainers/Keycloak, confirm those are ready.

## Git & PR workflow

- Default branch is `main`. **Never push directly to `main`** — every change, no matter how small, goes through a feature branch and a pull request. Enforcement lives in the GitHub repo settings (branch protection / rulesets), not in any file here.
- **Task loop before integration:** self-review your diff and run targeted tests for changed code. Ask for independent review only for risky changes (DB migrations, auth/security, cross-service contracts) or when the user asks. Do not gate every task on a separate implement → review → fix pass.
- **Resume an exhausted implementation subagent:** when an implementation subagent exhausts its tool budget before editing, resume the same session with its recorded plan and a fresh budget instead of re-exploring from scratch.
- **Session isolation:** One branch per _task_, not per session. Never edit files on `main`. Substantial tasks create a GitHub Issue and their own worktree; small/compact tasks create no Issue and no worktree — on `main` they use a short-lived feature branch in the main checkout, and on a non-`main` branch they make the change in that same branch (see `## Worktree policy`). Integrate finished work through a pull request from the feature branch; the main checkout returns to `main` and only fast-forwards via `git pull` after that PR merges — never merge into `main` locally and push it. Several sessions may deliberately share one worktree or feature branch (for example one implementing, one reviewing); say so in your summary when you reuse one. Read-only sessions create nothing. The detection guard lives in `## Worktree policy` below; do not restate it here.

- Dependabot is pre-configured in `.github/dependabot.yml` (monthly, currently disabled via `open-pull-requests-limit: 0`); see the comments in that file to enable it.

### Verification ownership

Verification is minimal and targeted: run checks for what changed, at the cheapest layer that proves it.

- **PR-bound work:** the lightweight `.github/workflows/ci.yml` is the single finish verifier. Its `scope` job maps changed files to affected apps (backend and/or frontend flags, ignoring docs and unrelated infra); `validate` checks changed-file formatting and runs the secret scan; `test` runs `backend:unit:test` for backend-flagged apps and `webapp:test` plus `build` for frontend-flagged apps. Do not run whole-app suites, builds or format checks locally as a finishing gate before pushing — push, open the PR, and use CI output; fix failures from CI and push again.
- **Local merge (no PR):** after merging locally, run targeted tests/build for the touched areas once on the merged result (and changed-file formatting, `git diff --check`); no whole-app or integration suites.
- **Local during implementation:** run the targeted test class/spec for changed code and/or the build when shared frontend code changed. Integration tests (Docker/Testcontainers) and e2e runs are optional — run them when the changed area requires it (DB/repository/migrations/auth/integration wiring, before release) or when the user asks.
- **Deviation from `finishing-a-development-branch`:** skip Step 1 (run the project's full test suite before the menu) in this repo. For push + PR and keep-as-is, run no local suite; for merge locally, run targeted tests only after merging in Step 5. Steps 2–4 and 6 stay as written.

## Worktree policy

The Step 0 guard in the `using-git-worktrees` skill is authoritative for detection; this repo narrows when a worktree is created. **Only substantial work creates a GitHub Issue and its own worktree.** A **worktree** is for **substantial work** (any `feature.yml`/Superpowers planning-lane task, multi-file or code change, architecture/design choice, risk flag such as auth/secrets/DB migration/module federation, or work spanning apps or sessions). A **small/compact task** (bounded single-file or docs-only edit with no design choice and no risk flag) does **not** create a worktree or an Issue — it uses a short-lived feature branch in the main checkout when starting from `main`, or the same branch when already on a non-`main` branch. Borderline work defaults to the compact lane, which is substantial (Issue + worktree). Small work that grows substantial stops, creates the Issue, and follows the substantial intake and worktree rules.

**Pre-flight — run before the first write of any task:**

1. `git rev-parse --git-dir` and `git rev-parse --git-common-dir`
2. `git rev-parse --show-superproject-working-tree` (non-empty ⇒ submodule, treat as a normal checkout)
3. `git status --short --branch`

**Decision — first matching row wins:**

| Pre-flight result                                                   | Action                                                                                                                                                           |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `git-dir` ≠ `common-dir`, no superproject                           | **Already isolated. Reuse this worktree; do not create another.** Detached HEAD is normal here — `git switch -c <type>/<task>` in place when a branch is needed. |
| `git-dir` == `common-dir`, working tree dirty                       | **Stop and ask.** Never start a branch or worktree from uncommitted work; stash or commit first.                                                                 |
| `git-dir` == `common-dir`, on `main`, substantial task              | Create the Issue, then create exactly one worktree with `opencode.worktree_create` and work there.                                                               |
| `git-dir` == `common-dir`, on `main`, small task                    | Create a short-lived feature branch in the main checkout (`git switch -c <type>/<task>`) and work there; do **not** create a worktree or Issue.                  |
| `git-dir` == `common-dir`, on a non-`main` branch, small task       | Make the change in that same branch; do **not** create a worktree or Issue.                                                                                      |
| `git-dir` == `common-dir`, on a non-`main` branch, substantial task | Create the Issue; reuse the branch when it is this task's branch (create a worktree if isolation is needed); otherwise ask before switching or creating.         |

**Hard rules:**

- **Only substantial work creates a GitHub Issue and its own worktree.** Small/non-substantial work creates no Issue and no worktree: on `main` it uses a short-lived feature branch in the main checkout, on a non-`main` branch it makes the change in that same branch.
- Never edit files directly on `main` in any checkout. Small tasks edit the main checkout only on their own feature branch; substantial tasks work only in their worktree.
- Never create a worktree when pre-flight says you are already in one — regardless of branch name or HEAD state. Branch state is not evidence of isolation; the two-path comparison is. Creating one while already isolated is a policy violation, not extra safety.
- A worktree with uncommitted changes **is** the task's workspace. Reuse it; never start a fresh tree beside it.
- Do not hand-roll worktrees with `git worktree add` unless the native tool is unavailable — and if you must, still place them in one of the two allowed locations above.

**Bootstrap a new worktree — only when the task needs it:** immediately after a worktree is created, run `npm ci` and then `npm run build` from the repo root before work that depends on installed dependencies, workspace build outputs, application code, shared frontend/build inputs, dependency manifests/lockfiles, or application test/build commands. Both must succeed; a failing install or build is fixed first, never worked around. Skip `npm ci` and `npm run build` for docs-only, plan-only, issue-only, or standalone Node-script/skill edits that use only built-in Node tooling and do not require `node_modules` or a build; record the skip reason. When in doubt, if the task may need installed dependencies or a build, treat bootstrap as required. Small tasks working on a branch in the main checkout skip the worktree bootstrap.

## Where rules live

- Per-service guidance: `gateway/AGENTS.md`, `blog/AGENTS.md`, `store/AGENTS.md`, `orders/AGENTS.md`, `payments/AGENTS.md`, `mfg/AGENTS.md`.
- Infrastructure docs: `docker-compose/README-DOCKER-COMPOSE.md`, `kubernetes/K8S-README.md`.
- Kubernetes uses raw manifests with kustomize and skaffold — no Helm.
- Place a new rule beside the existing text that already teaches the same topic instead of starting a new section or repeating the fact.
- When a change establishes a cross-app convention, write it into the repo guidance in that change instead of leaving it only in one app's code.

## Retrospectives

- The retrospective record for this repo is `docs/superpowers/retrospectives.md` — it holds `## Standing lessons`, `## Materialized lessons`, and newest-first entries. Archived entries and older lessons live in `docs/superpowers/retrospectives-archive.md`. Never create a second retro file, and never delete entries. Running the `plan-retrospectives` skill (`.opencode/skills/plan-retrospectives/SKILL.md`) is optional: use it when the user asks or explicitly wants to record lessons. There is no mandatory retrospective or approval gate before opening a PR. No retro content is injected at session start.
- One data file for the whole monorepo — do not install per-app copies in `gateway/`, `blog/`, `store/`.
