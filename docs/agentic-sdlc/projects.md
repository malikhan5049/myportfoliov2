# SDLC Projects and Issue Intake Guide

Status: Draft for approval
Date: 2026-12-23
Source spec: `docs/superpowers/specs/2026-12-23-sdlc-project-sync-design.md`

Operating guide for GitHub Projects structure, session issue intake, and the `scripts/sdlc/issue.mjs` CLI.

## Project structure

- **Umbrella project** (`myportfoliov2 — Portfolio`): every slice and cross-cutting issue lands here.
- **Shell project** (`gateway` → `myportfoliov2 — Shell`): disabled by default in `docs/agentic-sdlc/projects.yml`.
- **App projects**: one per app (`mfg`, `blog`, `store`, `orders`, `payments`, ...). `mfg` (`@malikhan5049's My Finance Guy`, project #3) is enabled and configured.
- **Cross-cutting / docs / infra** scopes go to the **umbrella only**.
- **Multi-app slices** go to **every enabled affected app project plus the umbrella**.

## Bootstrap checklist (manual, per project)

GitHub project/field/view creation stays manual; GitHub exposes no API to query project workflows.

1. Create a user-level project named after the scope (e.g. `myportfoliov2 — Portfolio` for the umbrella).
2. Add these fields with exactly these names and options (verified by the script):

   | Field       | Type          | Options / format                                       |
   | ----------- | ------------- | ------------------------------------------------------ |
   | Status      | Single select | `Backlog`, `Ready`, `In progress`, `In review`, `Done` |
   | Priority    | Single select | `P0`, `P1`, `P2`                                       |
   | Size        | Single select | `XS`, `S`, `M`, `L`, `XL`                              |
   | Estimate    | Number        | numeric                                                |
   | Start date  | Date          | `YYYY-MM-DD`                                           |
   | Target date | Date          | `YYYY-MM-DD`                                           |

3. Add views:
   - **Board** grouped by Status.
   - **Roadmap** by Start date / Target date.
   - **Table** showing Parent issue, Sub-issues progress, Priority, Size, Assignees.
4. Enable the built-in project workflow **Item closed → Status Done** (closed → Done).
5. Record the project in `docs/agentic-sdlc/projects.yml`: set `title`, `project_number`, and `enabled: true`.

## Config reference (`docs/agentic-sdlc/projects.yml`)

Schema (`schema: 1`):

```yaml
schema: 1
owner: malikhan5049
umbrella:
  title: myportfoliov2 — Portfolio
  project_number: null
  enabled: true
apps:
  mfg:
    title: "@malikhan5049's My Finance Guy"
    project_number: 3
    enabled: true
  gateway:
    title: myportfoliov2 — Shell
    project_number: null
    enabled: false
```

Rules:

- A scope syncs only when `enabled: true` **and** `project_number` is a number.
- **Pending warning rule:** `enabled: true` with `project_number: null` is a pending scope — the script skips it with a warning, not an error, so the config can land before the project exists.
- **Title check:** the project's actual GitHub title must match the configured `title` for an enabled scope; a mismatch fails with an actionable error.

## Issue templates and intake lanes

Templates live in `.github/ISSUE_TEMPLATE/`:

- `feature.yml` — full Feature / planning request form (Definition of Ready fields).
- `task.yml` — compact **Task / bug fix** form: Task type, What and why, Affected app(s), Testable acceptance criteria, Risk / security flags, optional Repro evidence and Constraints/assumptions.

Session intake lanes:

- **Info-only** (question, explanation, lookup, read-only analysis, status check) → **no issue**; answer directly.
- **Small/non-substantial repo change** (bounded single-file or docs-only edit with no design choice and no risk flag) → **no Issue and no worktree**; on `main`, create a short-lived feature branch in the main checkout (`git switch -c <type>/<task>`); on a non-`main` branch, make the change in that same branch (see the worktree policy in `AGENTS.md`).
- **Substantial repo change** → **creates a GitHub Issue and its own worktree**:
  - **Compact task / bug fix** (default for bounded substantial tasks) → compact `task` template.
  - **Planning / feature or any risk/security flag** → feature interview (`feature` template) plus Superpowers flow.
- **Escalation rule:** small work that grows substantial stops, creates the Issue and worktree, and follows the substantial intake before implementation; start substantial work in the compact lane, and if answers reveal multiple apps, unclear scope, or a risk flag, escalate to the feature interview before implementation.

## Lifecycle

Statuses flow **Backlog → Ready → In progress → In review → Done**:

- Created via script at intake (default `Backlog`).
- **Ready** once intake is complete (and feature design approved).
- **In progress** when implementation starts.
- **In review** when the PR opens; a session ending with an open PR leaves the issue open **In review**.
- **Done** on PR merge: every issue the PR fixes must be listed in the PR body with its own plain-text closing keyword (Closes #N outside backticks/code blocks — GitHub ignores code-formatted keywords and the CI guard strips code formatting to match, per `.github/PULL_REQUEST_TEMPLATE.md`), including follow-up issues folded into the branch/PR after it opened; the closing keyword closes each issue and the built-in closed → Done workflow sets the status. CI runs `scripts/ci/verify-pr-closing.mjs` and fails when an open issue is referenced by the PR without a closing keyword (mark intentional non-closing references with Refs #N). `node scripts/sdlc/issue.mjs update --issue N --state closed --state-reason completed` now defaults project Status to `Done` when `--status` is omitted. Session end alone never closes an issue.

## Script reference

`node scripts/sdlc/issue.mjs <command>` with commands `create`, `update`, `plan-tasks`. `--dry-run` prints planned actions without writes (default guidance: dry-run first, then apply). All writes are Approve-then-act and happen only while the owner is present; each logs the issue URL.

Flags:

- Global: `--config <path>`, `--dry-run`, `--json`.
- `create`: `--scope <app|cross-cutting|comma-list>`, `--template feature|task`, `--title <text>`, `--body-file <path|->`, `--key <stable-key>`, `--status`, `--priority`, `--size`, `--estimate`, `--start`, `--target`, `--assignee` (repeatable).
- `update`: `--issue <number>`, `--title`, `--body-file`, `--append-link <url>` (repeatable), `--comment <text>`, `--status`, `--priority`, `--size`, `--estimate`, `--start`, `--target`, `--assignee` (repeatable), `--state`, `--state-reason`.
- `plan-tasks`: `--slice <number>`, `--plan <path>`, `--status`.

Examples:

```bash
# create a compact task in MFG (dry-run first)
node scripts/sdlc/issue.mjs create --scope mfg --template task --title "Fix invoice export" \
  --body-file issue-body.md --key mfg:fix-invoice-export --priority P2 --dry-run

# update lifecycle status and append a PR link
node scripts/sdlc/issue.mjs update --issue 74 --status "In review" \
  --append-link https://github.com/malikhan5049/myportfoliov2/pull/123

# create task sub-issues from a Superpowers plan
node scripts/sdlc/issue.mjs plan-tasks --slice 74 --plan docs/superpowers/plans/2026-12-23-example.md --status Backlog
```

## Adding a new service

1. Create its project from the bootstrap checklist.
2. Edit `docs/agentic-sdlc/projects.yml`: add `title`, `project_number`, and `enabled: true` under `apps`.
3. No code changes needed.

## Backfill existing MFG issues to the umbrella

Backfill is manual via the GitHub Project UI (existing issues stay unmanaged — no body rewrites, no new sub-issues for done slices):

- At least: #55–#62 and #69–#73.
- Optional: #63–#68 and #52.

## Troubleshooting

- **Missing field or option:** the script fails with an actionable error — add or rename the field/option on the project to match the table above.
- **Title mismatch:** the project's title must match `title` in `projects.yml`; fix the config or rename the project.
- **`gh auth` scopes:** ensure `gh auth status` shows both `repo` and `project` scopes (e.g. `gh auth refresh -s project`).
- **Deterministic key retries:** `create` matches by the deterministic key in the hidden marker (`<!-- sdlc-sync:v1 scope=... id=... -->`), so retry with the same `--key`; never rely on GitHub search, which ignores HTML comments.
- **Open issue left In progress / In review / Ready after its PR merged:** the PR body lacked `Closes #N` for that issue. After confirming the work landed, close it with `node scripts/sdlc/issue.mjs update --issue N --status Done --state closed --state-reason completed`.
