# AGENTS.md

Repo-wide guidance for AI agents working in this repository. Per-service detail lives in each app's own `AGENTS.md` (`gateway/`, `blog/`, `store/`, `orders/`).

## Architecture

JHipster microservices monorepo built with npm workspaces, originally scaffolded from `reactive-mf.jdl` (repo root). Every app is reactive (Spring WebFlux) and builds with Gradle. Auth is OAuth2 via Keycloak; service discovery uses Consul.

| App       | Kind                          | HTTP port | Webapp dev port | Database   | Entities        |
| --------- | ----------------------------- | --------- | --------------- | ---------- | --------------- |
| `gateway` | gateway + microfrontend shell | 8080      | 9000            | PostgreSQL | —               |
| `blog`    | microservice                  | 8081      | 9001            | Neo4j      | Blog, Post, Tag |
| `store`   | microservice                  | 8082      | 9002            | MongoDB    | Product         |
| `orders`  | microservice                  | 8083      | 9003            | PostgreSQL | Order           |

Infrastructure via Docker Compose (`docker-compose/docker-compose.yml`): Consul 8500, Keycloak 9080 (HTTPS 9443).

## Source of truth and entity generation

`reactive-mf.jdl` and each app's `.yo-rc.json` record the original scaffold only. Never modify the JDL to add entities, and never regenerate an app from it — regeneration overwrites local work.

To add a new entity, always use the JHipster **entity sub-generator** (`jhipster entity <Name>` in the owning app; load the `jhipster-add-entity` skill first). Its JDL-import/regeneration default does not apply here — this repo rule wins. Never hand-write the generated layers as a substitute for generation; use the generator's needles for follow-up changes. For gateway-owned data, generate in `gateway` (PostgreSQL + Liquibase); `orders` uses PostgreSQL + Liquibase the same way, while `blog` and `store` have no SQL/Liquibase.

## Commands

Run npm only from the repo root; the root workspaces forward to each app.

- `npm run watch` — dev servers for all three apps.
- `npm run ci:backend:test --workspaces --if-present` / `npm run ci:frontend:test --workspaces --if-present` — backend / frontend tests.
- `npm run webapp:test --workspace <app>` — frontend tests for a single app.
- e2e flow: `ci:e2e:prepare` → `ci:e2e:run` → `ci:e2e:teardown` (all via `npm run`).
- `npm run java:docker` — build the jib container images.
- `npm run prettier:format` / `npm run prettier:check` — format / verify formatting.

## Build & test prerequisites

Use the Gradle wrapper shipped with each app (`gradlew` on Windows); never a system Gradle installation. Docker must be running for integration tests that use Testcontainers.

## Conventions

- Frontend unit tests use Vitest — not the outdated test runner named in upstream docs. e2e tests use Cypress.
- i18n: every UI string gets a translation key in the JSON i18n files; never hardcode strings.
- **Verify claims with commands:** before publishing a document, or stating a factual claim (test/command results, file contents, behaviour), run the relevant command and report what it actually output — never report from memory or inference.
- If a generated-entity test fails validation, fix the test data — never the test architecture.
- Module federation: in each app's `module-federation.config.ts`, shared-mapping `import` paths must be relative to the Vite `root` (`src/main/webapp`), e.g. `` `./${map}` `` — never prefix them with `./src/main/webapp/`, or the virtual `mf-localSharedImportMap` imports resolve to a doubled path and the dev server fails.

## Clarifying questions

For every non-trivial request, ask clarifying questions before starting any work (including exploration). Skip them only when the request is fully specified with no room for interpretation, and say so when you skip.

## Git & PR workflow

- Default branch is `main`. **Never push directly to `main`** — every change, no matter how small, goes through a feature branch and a pull request. Enforcement lives in the GitHub repo settings (branch protection / rulesets), not in any file here.
- **Task loop before integration:** never integrate or complete a task on its first pass. Drive each task through implement → review → fix loops, then verify the whole branch (targeted tests and linters for the changed areas) before it merges.
- **Session isolation:** One branch and one worktree per _task_, not per session. Never edit files on `main`. Integrate finished work through a pull request from the feature branch; the main checkout stays on `main` and only fast-forwards via `git pull` after that PR merges — never merge into `main` locally and push it. Several sessions may deliberately share one worktree (for example one implementing, one reviewing); say so in your summary when you reuse one. Read-only sessions create nothing. The detection guard lives in `## Worktree policy` below; do not restate it here.

- Dependabot is pre-configured in `.github/dependabot.yml` (monthly, currently disabled via `open-pull-requests-limit: 0`); see the comments in that file to enable it.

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
- Allowed locations: `opencode.worktree_create` (preferred), else a repo-sibling `<repo-name>.worktrees/<task-name>`. Existing worktrees under `V:\Dev\Projects\myportfoliov2.worktrees\` are grandfathered. On Windows the native tool places worktrees under `C:\Users\<user>\.local\share\opencode\worktree`.
- Never create worktrees anywhere else — not on another drive, not inside the checkout, and not in a committed `.worktrees/` folder. **This overrides the skill's Step 1b default of `.worktrees/` at the project root.**
- Do not hand-roll worktrees with `git worktree add` unless the native tool is unavailable — and if you must, still place them in one of the two allowed locations above.

**Bootstrap a new worktree — always:** immediately after a worktree is created, run `npm ci` and then `npm run build` from the repo root, before any other work in it. Both must succeed; a failing install or build is fixed first, never worked around.

## Where rules live

- Per-service guidance: `gateway/AGENTS.md`, `blog/AGENTS.md`, `store/AGENTS.md`, `orders/AGENTS.md`.
- Infrastructure docs: `docker-compose/README-DOCKER-COMPOSE.md`, `kubernetes/K8S-README.md`.
- Kubernetes uses raw manifests with kustomize and skaffold — no Helm.

## Retrospectives

- The retrospective record for this repo is `docs/superpowers/retrospectives.md` — it holds `## Standing lessons`, `## Materialized lessons`, and newest-first entries. Archived entries and older lessons live in `docs/superpowers/retrospectives-archive.md`. Never create a second retro file, and never delete entries. At work end, agents follow the installed `plan-retrospectives` skill at `.opencode/skills/plan-retrospectives/SKILL.md` to analyze the work, request one batched approval, and materialize lessons (subject to the skill's consent gate; if the file carries the opt-out marker, never record). No retro content is injected at session start.
- One data file for the whole monorepo — do not install per-app copies in `gateway/`, `blog/`, `store/`.
