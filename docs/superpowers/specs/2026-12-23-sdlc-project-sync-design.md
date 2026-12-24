# SDLC Issue Intake & Project Sync — Design

Date: 2026-12-23
Status: Draft for owner approval
Scope: Repo-wide agentic-SDLC harness; first adopter `mfg`; designed for shell + every service as its own GitHub Project
Affected areas: cross-cutting / docs / infra; `mfg` (first adoption)
Related: `AGENTS.md`, `docs/agentic-sdlc/approval-matrix.md`, `docs/superpowers/specs/2026-12-20-agentic-sdlc-architecture.md`, `.github/ISSUE_TEMPLATE/feature.yml`, MFG project `https://github.com/users/malikhan5049/projects/3`

## Intent and why

MFG specs, plans and ADRs live in `docs/superpowers/` and `docs/adr/`, but their visibility is poor: no timeline, no single view of done / in progress / remaining / backlog, no assignee or WBS breakdown. The MFG board was populated by hand (#55–#73), so it drifts whenever new superpowers docs are written or a plan completes.

At the same time, work done in a session has no durable record until someone creates an issue manually: the feature-template questions get skipped, and tracking starts late or never.

This design fixes both with **one lean, issue-first flow** built into the existing harness:

- Every repo-changing task in a session gets a GitHub issue (feature / planning request for substantial work, a compact task/bug issue for small changes), with the template's required questions asked up front and the answers handed to Superpowers.
- The issue is tracked on the right GitHub Projects — one umbrella project plus one project per app — with status and fields moving as the session progresses, and is closed when its PR merges.
- The project is in an early, fast-moving phase, so v1 deliberately avoids a separate roadmap/manifest database or a full reconciliation engine. GitHub issues and the existing plan docs are the source of truth.

## Goals, non-goals, anti-goals

**Goals**

- Issue-first for every repo change, with intake depth matched to the change: fast for small/bug work, full feature-template interview for substantial work.
- Visibility on GitHub Projects: Status (Backlog, Ready, In progress, In review, Done), Priority, Size, Estimate, Start date, Target date, assignees; Board, Roadmap and Table views; slice issues with task sub-issues (WBS).
- Structure that scales from `mfg` to shell + services + an umbrella project by configuration only.
- Closure tied to PR merge via GitHub closing keywords (`Closes #N`).
- Keep the process light: fast change cycles, minimal new files/code, no parallel source of truth.

**Non-goals**

- No roadmap YAML manifests, schema validator framework, bulk reconcile/orphan-scan engine, or write-back of issue numbers into tracked files (v1).
- No two-way sync from GitHub into docs; docs link to issues and issues link to docs.
- No GitHub Actions write path or stored PAT (owner/local `gh` auth with `project` scope only).
- No automatic creation of projects, fields or views (owner creates from a checklist; the script verifies required fields/options).
- No label management, PR/merge automation, issue deletion, or dependency-field modelling in v1.
- No issue for info-only requests (questions, lookups, explanations, read-only investigation).

**Anti-goals**

- Ceremony that slows small changes or makes the owner route around the harness.
- A second copy of plan/spec content to keep in sync.
- Per-service code paths or a monolith config for all services.
- Silently creating/closing issues without owner-provided answers or confirmation in the session.

## Decisions already made by the owner

- Visibility target is GitHub Projects: timeline, done / in progress / remaining / backlog, WBS, assignees and planning fields.
- The pipeline is part of the existing harness, not a separate tool.
- Structure: **shell, services, and every service is a project**; an **umbrella project** is wanted.
- **Slice issue + task sub-issues** granularity.
- **Local owner-run** `gh` auth; no cloud PAT.
- `mfg` is the first synced service; other services may stay unsynced until wanted.
- Every task in a session gets an issue from the feature / planning request template; required questions are asked before Superpowers processing; the issue is tracked during the session and closed when the work lands.
- Bug fixes follow the same lifecycle with a compact bug/task template (not the feature interview).
- PR merge is the closure trigger: merging a PR with `Closes #N` closes the issue; a session ending with an open PR leaves the issue open (In review).
- Threshold: info-only requests create no issue; repo changes do. Small/bug work gets compact intake by default; substantial or risk-flagged work gets the full feature interview + Superpowers planning. Borderline defaults to compact and upgrades if it grows.
- Early-phase project: prioritise faster change cycles and avoid over-engineering.

## Current state (observed 2026-12-23)

- **Harness**: OpenCode skills `.opencode/skills/sdlc-{triage,design,develop,review}`, `docs/agentic-sdlc/*` (approval matrix, DoR, checklists, evals), `scripts/verify-*.mjs`, root `package.json` gates (`verify:issue-templates`, `verify:triage-evals`, `verify:design-evals`, `verify:harness-teaching`, `verify:evals`). No automation touches GitHub issues or Projects; `gh project`/`projectV2` do not appear in the repo.
- **Docs**: specs `docs/superpowers/specs/YYYY-MM-DD-<slug>.md` with prose `Date:` / `Status:` / `Scope:` headers; plans `docs/superpowers/plans/YYYY-MM-DD-<slug>.md` with `**Goal:**`, `**Spec:**`, `### Task N:` headings and `- [ ]` checkboxes; ADRs at `docs/adr/NNNN-<slug>.md`. No front-matter.
- **Issue template** (`.github/ISSUE_TEMPLATE/feature.yml`): Problem / current pain, Desired outcome, Testable acceptance criteria, Affected app(s) (`gateway, blog, store, orders, payments, mfg, cross-cutting / docs / infra`), In scope, Out of scope, Constraints and assumptions, Risk flags (`auth/identity, secrets/config/infra, database migration, module federation/UI, none identified`), optional References.
- **Approval matrix** (`docs/agentic-sdlc/approval-matrix.md`): issue create/edit/close is owner-only today; issue comments/trace links are autonomous; `ready-for-agents` label is owner-only; spec/ADR/plan drafts are autonomous in a worktree/branch.
- **Repo rules**: never push to `main` — every change goes through a branch and PR; one branch + one worktree per task; never edit the main checkout.
- **MFG project #3** (private, user-level, `@malikhan5049's My Finance Guy`): fields Status (Backlog, Ready, In progress, In review, Done), Priority (P0–P2), Size (XS–XL), Estimate, Start date, Target date, plus built-ins (Assignees, Parent issue, Sub-issues progress, …); views Backlog, Priority board, Team items, Roadmap, My items.
- **Existing MFG issues**: #55–#62 done slices (closed, Done), #63–#68 done spec/timeline issues (closed, Done), #69–#73 open backlog, #52 open "data readiness deferred". All are project items.

## Structure: projects and scopes

| Concept              | GitHub                                                                                | Config scope                                                                                                          |
| -------------------- | ------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| Umbrella (portfolio) | One user-level Project, e.g. `myportfoliov2 — Portfolio` (owner creates/names)        | `umbrella` in config; receives every enabled scope's **slice** issues + all `cross-cutting` slices + standalone items |
| Shell                | Project for `gateway` (the microfrontend shell) — optional, disabled initially        | app `gateway`                                                                                                         |
| Service              | One Project per microservice (`mfg` now; `blog`, `store`, `orders`, `payments` later) | app key matching the feature-template affected-app vocabulary                                                         |
| Cross-cutting        | No own project                                                                        | implicit `cross-cutting`; synced to the umbrella only                                                                 |
| Work item            | Slice issue (parent) + optional task sub-issues                                       | GitHub issues                                                                                                         |

Rules:

- A slice issue for an app is added to that app's project (when enabled) **and** to the umbrella. A slice affecting several apps is added to **every enabled affected app project + the umbrella**. A cross-cutting slice is added to the umbrella only.
- Task sub-issues inherit the slice's affected apps and are added to the same set of projects (owning app project(s), umbrella if cross-cutting). The umbrella shows task progress through the slice's built-in `Sub-issues progress` / `Parent issue` fields instead of listing every task.
- Script-managed project fields are **Status** plus the optional **Priority, Size, Estimate, Start date, Target date** written when passed (v1 has no cross-project field-sync guarantee beyond the projects the script itself added the item to; the owner can also edit fields on the board). **Assignees** is an issue-level field (set via issue edit). **Parent issue** and **Sub-issues progress** are GitHub built-ins, not writable project fields.
- Disabled or unconfigured apps are skipped.
- **Design call (verify at review):** "shell" = `gateway` (it hosts the microfrontends; `mfg/AGENTS.md` says mfg is a remote and "never a gateway itself"). Gateway project stays disabled until created.

Each enabled project needs the same six fields/options as MFG project #3. Views are documented, not created by the script: **Board** by Status, **Roadmap** by Start/Target date, **Table** with Parent issue, Sub-issues progress, Priority, Size, Assignees. The GitHub built-in **closed→Done** project workflow is configured manually (GitHub exposes no API to query project workflows), so it is checked in the bootstrap checklist and manual acceptance. Bootstrap checklist lives in `docs/agentic-sdlc/projects.md`.

## Config and templates (minimal)

### `docs/agentic-sdlc/projects.yml`

Single small file; no tokens. Owner is the GitHub user that owns the projects.

```yaml
schema: 1
owner: malikhan5049
umbrella:
  title: myportfoliov2 — Portfolio # suggested; owner may rename
  project_number: null # owner sets after creating the project
  enabled: true
apps:
  mfg:
    title: "@malikhan5049's My Finance Guy"
    project_number: 3
    enabled: true
  gateway: # shell
    title: myportfoliov2 — Shell
    project_number: null
    enabled: false
  blog: { enabled: false }
  store: { enabled: false }
  orders: { enabled: false }
  payments: { enabled: false }
```

- App keys are exactly the affected-app options: `gateway, blog, store, orders, payments, mfg`. `cross-cutting` is implicit (umbrella only).
- A scope syncs only when `enabled: true` and `project_number` is a number. Enabled + `project_number: null` is a **pending** scope: skipped with a warning, not an error (so the config can land before the umbrella is created).
- Before using a project, the script fetches it by number under `owner` and fails if its title differs from `title` (wrong-project guard).
- Adding a service later: create its project from the checklist, add `title`/`project_number`/`enabled: true`. No code changes.

### Issue templates

- **`feature.yml`** stays as-is — full feature / planning interview for substantial work.
- **New `.github/ISSUE_TEMPLATE/task.yml`** — compact "Task / bug fix" form: Type (bug / chore), What and why, Affected app(s), Testable acceptance criteria, Risk flags (same vocabulary, `none identified` default), optional Repro steps / evidence (bugs), optional Constraints. One template covers small changes and bug fixes; no separate chore/bug forms.
- **Bug fixes** keep the same issue-first lifecycle, project tracking and PR-merge closure; they only differ in the compact intake (repro/expected/actual/evidence collected in the task questions).

Issue bodies created by the harness mirror these template sections (with hidden marker below). Formatting follows existing repo style; a dedicated renderer is avoided where simple section text suffices.

## Session intake and lifecycle

The harness (root `AGENTS.md` rule + new `sdlc-intake` skill) drives this at the start of every task in a session:

### 1. Classify (one quick look, no ceremony)

- **Info-only** — question, explanation, lookup, read-only analysis, status check: **no issue**. Answer/explore directly.
- **Repo change** — anything that changes files (code, docs, config, tests) or otherwise needs a branch/PR: **create an issue**.
  - **Compact (default for small/bug/chore):** bounded change, no design choice, no risk flag, not multi-app, expected to fit one short session.
  - **Substantial (feature / planning):** new behaviour or capability, design/architecture choice, uncertain scope, multi-app or multi-session, or any risk flag (`auth/identity`, `secrets/config/infra`, `database migration`, `module federation/UI`). Risk flags force Substantial even when the diff looks small.
  - The harness proposes the lane with a one-line reason. Borderline defaults to **compact**; the owner can override. If a compact task grows into a Substantial one mid-task, stop, tell the owner, upgrade the issue and run the full intake before continuing.

### 2. Intake questions

- **Substantial:** ask all required questions from `feature.yml` (Problem/current pain, Desired outcome, Testable acceptance criteria, Affected app(s), In scope, Out of scope, Constraints and assumptions, Risk flags, References) before any Superpowers brainstorming/planning starts. Answers are recorded in the issue body and then handed to Superpowers (brainstorming → design/plan via `writing-plans`).
- **Compact:** prefill from the request and ask only what is missing — 1–3 confirmations (what/why, acceptance, affected app, type bug/chore, repro/evidence for bugs, risk flags). Then proceed to fix/TDD.
- **Issue timing:** create the issue as soon as the task is classified as a repo change (title + skeleton body, status Backlog), add it to the project(s), then fill/update the body as answers arrive; once answers are complete, hand off to Superpowers and move Status to **Ready**.

### 3. Tracking during the session

- Status transitions via the script: **Backlog** (created) → **Ready** (intake complete; feature design approved) → **In progress** (implementation starts) → **In review** (PR opened) → **Done** (PR merged / work completed).
- Short milestone updates: append spec/plan/PR links to the issue body; post a brief comment at spec/plan handoff and at PR open (no chatter). Optional fields (Priority, Size, Estimate, Start, Target) are written when passed/known (e.g. from the plan's delivery sequence); assignees are set on the issue. None of this blocks intake.
- For substantial work with a plan: `plan-tasks` reads `### Task N:` headings from the plan doc and creates/updates task sub-issues linked to the slice issue (idempotent via deterministic marker key `<plan-slug>#task-<n>`), added to the app project. The plan stays the source of truth; task issues link to the plan heading. Task issues close only through PR merge (`Closes #N`); ticking a plan checkbox never auto-closes an issue.
- No parallel manifest: the issue marker with its deterministic key is the only identity; no tracked files are rewritten by the script.

### 4. Closure

- **PR merge is the close trigger.** Update `PULL_REQUEST_TEMPLATE.md` so the "Issue root" line uses a closing keyword (`Closes #<issue>`). Merging to `main` closes the issue; the project's built-in closed→Done workflow (configured/verified in bootstrap) or a status sync sets **Done**.
- Task sub-issues close with their own task PR. The slice issue closes when the final task PR merges (`Closes #<slice>` alongside the last task's `Closes #<task>`), or for a single-PR slice the same PR closes both.
- Session ends with a PR still open → issue stays open as **In review**. PR closed unmerged → issue stays open/backlog; owner decides. Session end alone never closes an issue.
- No-PR tasks (e.g. design/spec work): closed by the merge of the docs PR with `Closes #N`; purely non-PR completion (e.g. decision-only or abandoned work) is closed/updated by the script only on explicit owner confirmation (`update --status done` / close as not planned).
- Closing keywords only fire on merges into the default branch.

## Script: `scripts/sdlc/issue.mjs`

One small Node ESM script (thin `gh` adapter, pure functions unit-testable), called directly as `node scripts/sdlc/issue.mjs` (no npm alias required). Uses local `gh` auth (`repo`, `project` scopes); no token storage. Discovers project/field/option ids dynamically by title/name; fails clearly if a required field/option is missing (pointing to the bootstrap checklist).

Small CLI contract: `--template feature|task`, `--scope <app|cross-cutting|comma-list>`, `--body-file <path|->` (stdin), `--key <stable-key>`, `--status`, optional `--priority/--size/--estimate/--start/--target/--assignee`, `--json` output, `--dry-run` to print actions without writes. `cross-cutting` renders the affected-app label `cross-cutting / docs / infra`. Multi-app routing follows the Structure rule. Skills invoke the script directly and read the printed issue URL/number (or JSON).

Commands:

- `create` — create an issue from the compact (`task`) or `feature` template sections, add the sync marker using the deterministic `--key` (required; if omitted, builder derives `<scope>:<title-slug>` and prints it), add it to the owning project(s) + umbrella per the scope, set Status (default Backlog) and any optional fields passed; prints issue number/URL.
- `update` — update title/body/status/optional fields/assignees and append spec/plan/PR links or a short comment; sets project fields only on the projects the script itself added the issue to. Used for lifecycle transitions. Only issues the script created or the owner explicitly passes are touched.
- `plan-tasks` — given the slice issue (number + plan doc path + scope), parse `### Task N:` headings from the existing plan convention and create/update task sub-issues with deterministic keys `<plan-slug>#task-<n>`; list the slice's existing sub-issues to find/update them (no repo-wide scan); link them as sub-issues of the slice; add to the app project (umbrella if cross-cutting). Never closes issues based on checkbox ticks.

No `backfill-umbrella` command in v1: the owner adds existing MFG items to the umbrella via the Project UI (a one-time, small list). No issue/body changes to existing issues.

Idempotency and safety:

- Hidden marker at the end of managed issue bodies: `<!-- sdlc-sync:v1 scope=<app|cross-cutting> id=<stable-key> -->`. Retries match by the same deterministic key (checked against the relevant project items / recent issues the script created, and for tasks against the slice's sub-issues) — never GitHub search (it ignores HTML comments). No issue numbers stored in tracked files.
- The script never edits or closes issues it did not create unless the owner explicitly passes the issue number for an update; existing #52/#55–#73 stay unmanaged (bodies untouched) until opted in.
- Partial failures: each create is independent; a retry finds the existing marker key and updates instead of duplicating.
- No labels managed; `ready-for-agents` remains owner-only and is not required for owner-present session work (the owner's answers/confirmation in the session are the approval record).

## Harness integration

1. **New skill `.opencode/skills/sdlc-intake/SKILL.md`** — classification rules, intake questions (feature vs compact), script commands, lifecycle transitions, escalation/upgrade rule, closure rules. This is the entry point for every session task.
2. **Root `AGENTS.md`** — short "Session intake" rule near the top: classify every request (info-only → no issue; repo change → issue via `sdlc-intake`), never start implementation/planning before the required intake answers are recorded, create the issue via the script, keep status current, close via PR merge.
3. **Existing skills** get one-line pointers, not rewrites: `sdlc-triage`/`sdlc-design` record spec/ADR/plan artifacts into the session issue (links + status); `sdlc-develop` moves status to In progress/In review and runs `plan-tasks` when a plan exists; `sdlc-review` checks the issue links/status against evidence. All four reference `sdlc-intake` for issue lifecycle operations.
4. **Approval matrix** (`docs/agentic-sdlc/approval-matrix.md`) — add rows using the existing **Approve-then-act** class:
   - Create/edit/update/close session issues (via `scripts/sdlc/issue.mjs`) and set project fields/status — **Approve-then-act**: the owner's answers/confirmations in the session (recorded in the issue body/comments) are the recorded approval; writes happen only while the owner is present, each logged with the issue URL.
   - Run `plan-tasks` / `update` — same Approve-then-act session rule.
   - Create/configure GitHub projects, fields and views — Owner-only (manual bootstrap, Forbidden for agents).
   - Existing rows for detached agent runs (no owner in session) stay owner-only/propose-only; `ready-for-agents` remains owner-only.
5. **Docs** — `docs/agentic-sdlc/projects.md`: project structure, bootstrap checklist (fields/options/views + built-in closed→Done workflow), config reference, intake lanes/lifecycle, script usage, how to add a service, migration/backfill notes.
6. **PR template** — change the Issue root line to use `Closes #<issue>`; mention task sub-issue closure for multi-PR slices.

## Rollout

**Phase 1 — MFG + umbrella:**

- Owner creates the umbrella project and configures fields/views/closed→Done workflow; sets `umbrella.project_number` in `projects.yml` (until then it is skipped with a warning). MFG project #3 is already configured.
- Backfill existing MFG item set to the umbrella via the Project UI: #55–#62, #69–#73 at least; #63–#68 and #52 optional. They stay unmanaged (no body rewrites, no new sub-issues for done slices).
- Update the templates (add `task.yml`, tweak PR template), script, skill, AGENTS rule, approval matrix, docs; add pure-function unit tests for the script (no network).
- First real use: the next task in a session goes through intake; a new plan run verifies `plan-tasks` sub-issues and PR-merge closure end to end.

**Phase 2 — future services (no code changes):**

- Create the project + fields/views; add `title`/`project_number`/`enabled: true` in `projects.yml`; optionally add `cross-cutting` items; run backfill if wanted. `gateway` (shell) enables the same way.

## Testing and verification

- Pure-function unit tests (no network, no mocked CLI smoke test in v1): compact/feature body rendering, `cross-cutting` label mapping; marker/key generation and matching; config loading + pending/mismatch validation; plan `### Task N:` parsing and task-key generation; create/update action planning and idempotent retry; field option mapping; dry-run output.
- Runner: Node's built-in test runner (`node --test scripts/sdlc/`), following the existing `scripts/` test pattern where one exists; add a root npm script (e.g. `test:sdlc`) and wire it into the existing CI validate/test job. `--dry-run` covers the CLI contract without a fake `gh` harness.
- Existing harness gates still pass (`npm run verify:evals`, `verify:issue-templates`, prettier).
- Manual acceptance on live projects: create a compact task and a feature issue → appears in MFG + umbrella with Status Backlog/fields; intake update → Ready; plan-tasks → task sub-issues linked to slice, in app project; PR with `Closes #N` merged → issue closed, Status Done; open-PR session end leaves In review; existing unmanaged issues and disabled services untouched.
- No application (Java/React) code is touched; app backend/frontend suites are not affected.

## Risks, assumptions and builder calls

- **Manual project bootstrap**: GitHub view/workflow creation via API is limited; project/fields/views creation stays manual with a checklist, and the built-in closed→Done workflow is checklist-verified only (no API query). Script verifies required fields/options and fails with an actionable message.
- **YAML dependency**: root `devDependencies` already contains `yaml` 2.9.1 — use it for config reading; no new dependency. No write-back, so no YAML mutation concerns.
- **GraphQL via `gh`**: project field updates (`updateProjectV2ItemFieldValue`), adding items, sub-issue links (`addSubIssue`), issue search/listing and assignees go through `gh api graphql`/`gh issue` wrapped in one thin adapter so tests can stub it. Handle pagination; adequate for dozens of items.
- **Owner-present writes**: session writes use the owner's local `gh` auth; the approval matrix lists them as **Approve-then-act** with in-session owner answers/confirmations recorded in the issue as the approval. Detached/autonomous runs remain owner-only for issue writes.
- **Early-phase simplicity**: if the compact intake feels slow, the first tuning lever is reducing confirmation questions, not adding process. Review the lane split after real usage rather than pre-optimising.
- **Design calls** (check at review): shell = `gateway`; umbrella lists slices + cross-cutting; multi-app slices/tasks go to every enabled affected app project + umbrella; existing issues stay unmanaged/backfill-only via Project UI; project/field/view creation manual; task sub-issues created only when a plan with `### Task N:` exists; statuses/fields updated by script during the session under Approve-then-act.
