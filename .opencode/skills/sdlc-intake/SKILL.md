---
name: sdlc-intake
description: Use at the start of every request in a session, before any implementation or planning — classify info-only vs small vs substantial repo change, ask compact or feature intake questions for substantial work, and create/update the session GitHub Issue via scripts/sdlc/issue.mjs while the owner is present (Approve-then-act). Small/non-substantial repo changes create no Issue and no worktree.
---

# SDLC session intake

Session intake front door for the myportfoliov2 agentic SDLC. Classify every
request before doing any work: answer info-only requests directly, and track
every **substantial** repo change in a GitHub Issue from the first answer
through closure. Small/non-substantial repo changes create no GitHub Issue and
no worktree.

## When to use

- At the start of **every request** in a session (including info-only and
  non-Superpowers tasks), before any implementation, planning, exploration
  that leads to edits, or Superpowers flow.
- Re-run the classification when a task's scope grows mid-flight.
- Do not skip intake because a request seems small: info-only requests and
  small/non-substantial repo changes still get classified (and create no Issue
  and no worktree).

## Task-start budget/preset fit check

Before classifying, exploring, planning or implementing **any** request —
including info-only and non-Superpowers tasks — check that the current budget
mode and preset fit the task:

- Analyze task complexity from the request alone, with no exploration.
- Compare it with the current `/budget` mode and `/preset` from the router
  header. The header reflects persisted global state, not an owner choice made
  this session — never skip the check because values appear active.
- If they fit: proceed without asking.
- If they do not fit (for example `quality` + `myopencode-ms-top` or
  `mycopilot-ms-top` for a very simple task, or `budget` +
  `myopencode-ms-base`/`mycopilot-ms-mid` for complex architecture/design):
  briefly state the mismatch, recommend the best-suited budget mode and preset
  from the provider tables in root `AGENTS.md` (include the matching
  `mycopilot-*` preset when GitHub Copilot is available/preferred), and ask the
  owner to select the budget mode and preset or confirm keeping the current
  values. Wait for the owner's decision before continuing.
- When the owner selects or confirms new values in-session, apply them
  yourself: merge `activeMode` and `activePreset` into
  `~/.config/opencode/opencode-model-router.state.json` as valid JSON while
  preserving existing keys, verify the file, report the applied values, and
  proceed. Never tell the owner to run `/budget` or `/preset` after they
  already chose; the state file is re-read on the next turn and overrides
  `opencode-model-router.overrides.jsonc` defaults (do not edit overrides for
  a session selection).
- Never change the budget mode or preset without the owner's explicit
  selection or confirmation. If applying the state fails or a selected name is
  undefined, ask the owner to run `/budget <mode>` and `/preset <preset>`.

## Classification

Classify from the request first, with no repository exploration. Ask the owner
only when the lane is genuinely ambiguous.

- **Info-only** — a question, explanation, lookup, read-only investigation or
  status check. **No issue is created.** Answer directly.
- **Small/non-substantial repo change** — a bounded single-file or docs-only
  edit with no design choice and no risk flag. **Creates no GitHub Issue and no
  worktree.** If the current branch is `main`, create a short-lived feature
  branch in the main checkout (`git switch -c <type>/<task>`) and make the
  change there; if the current branch is a non-`main` branch, make the change
  in that same branch. See `## Worktree policy` in root `AGENTS.md`.
- **Substantial repo change** — any other requested change to code, tests,
  config, docs, skills, infra or repo settings, including any
  `feature.yml`/Superpowers planning-lane task, multi-file or code change,
  architecture/design choice, risk flag, or work spanning apps or sessions.
  **Always creates a GitHub Issue and its own worktree.** Two lanes:
  - **Compact task/bug** (default for bounded substantial tasks) — uses the
    compact `.github/ISSUE_TEMPLATE/task.yml` form.
  - **Substantial feature/planning** — uses `.github/ISSUE_TEMPLATE/feature.yml`
    and the full Superpowers flow. Choose this lane when the request involves
    any of:
    - new behaviour or capability (feature work);
    - an architecture or design choice;
    - uncertain or open-ended scope;
    - work spanning multiple apps or multiple sessions;
    - any risk/security flag: `auth/identity`, `secrets/config/infra`,
      `database migration`, or `module federation/UI`.
- **Borderline defaults to compact**, so it is treated as substantial (Issue +
  worktree). The owner can override the lane up or down; record the choice in
  the Issue.
- **Mid-task growth → stop.** If working answers or implementation reveals new
  scope, design choice, multiple apps or a risk flag (small → substantial, or
  compact → feature), stop, create the Issue if none exists (or upgrade the
  Issue: compact → feature template/answers), follow the worktree policy, and
  run the full substantial intake before continuing.
- **Follow-up absorbed into an open PR:** when follow-up work for another
  issue is folded into an open PR, add Closes #<n> (plain text, never inside
  backticks/code blocks — GitHub ignores code-formatted closing keywords; the
  CI guard strips code formatting to match) for it in that PR body and keep
  its status `In review`. A PR that fixes multiple issues lists each with its
  own closing keyword; update the PR body whenever scope grows. CI runs
  `scripts/ci/verify-pr-closing.mjs` and fails open issues referenced by the
  PR without a closing keyword (override intentionally with Refs #<n>).

## Intake questions

- **Substantial lane (feature):** ask **all required `feature.yml` questions**
  before starting any Superpowers flow (problem/pain, desired outcome, testable
  acceptance criteria, affected app(s), in/out of scope, constraints and
  assumptions, risk/security flags).
- **Compact lane (task):** prefill the `task.yml` fields from the request
  itself (what and why, acceptance criteria, affected app(s), task type
  bug/chore, risk flags, repro/evidence for bugs) and ask the owner **only for
  what is missing**.
- **Record answers in the Issue.** The Issue body is the durable record: create
  it as soon as the request is classified as a substantial repo change (title +
  template skeleton, status `Backlog`), update it as answers arrive, then move
  it to `Ready` once intake is complete. Small/non-substantial repo changes
  create no Issue — ask the owner only on genuine ambiguity and proceed
  directly.
- After answers are recorded, hand off to the Superpowers flow (prereq list in
  `AGENTS.md`); do not keep requirements only in chat.

## Script workflow

Use `node scripts/sdlc/issue.mjs` for every Issue write. Run from the repo
root; prefer `--dry-run` first when validating input. The script is
idempotent by deterministic key for `create` (retry with the same `--key`).

```bash
# Create the session Issue as soon as the request is a substantial repo change
# (compact task example; --body-file accepts a path or - for stdin)
node scripts/sdlc/issue.mjs create --scope mfg --template task \
  --title "Fix invoice export" --body-file issue-body.md \
  --key mfg:fix-invoice-export --priority P2 --dry-run

# Update lifecycle status, append links, or add a milestone comment
node scripts/sdlc/issue.mjs update --issue 74 --status "In review" \
  --append-link https://github.com/malikhan5049/myportfoliov2/pull/123
node scripts/sdlc/issue.mjs update --issue 74 --comment "Spec and plan linked."

# Substantial plans: create task sub-issues from the plan's "### Task N:" headings
node scripts/sdlc/issue.mjs plan-tasks --slice 74 \
  --plan docs/superpowers/plans/2026-12-23-example.md --status Backlog
```

- **Flags:** `create` accepts `--scope`, `--template`, `--title`,
  `--body-file`, `--key`, `--assignee`, plus optional `--status`, `--priority`,
  `--size`, `--estimate`, `--start`, `--target`; `update` accepts `--issue`,
  `--status`, `--append-link`, `--comment`, `--body-file`, `--title`, optional
  fields, `--assignee`, `--state`, `--state-reason`; `plan-tasks` accepts
  `--slice`, `--plan`, `--status`. Global: `--config`, `--dry-run`, `--json`.
- **Always read the printed URL/number** from script output and report it to
  the owner (and log it in the session).
- Use `--dry-run` when validating input or a command shape; never assume
  success without reading the output.
- **Never store tokens** in files, prompts, commits or Issue text. Do not pass
  credentials to the script; rely on `gh auth` with `repo` and `project`
  scopes.

## Lifecycle

Flow: **Backlog → Ready → In progress → In review → Done**.

- Create in `Backlog` at intake; move to `Ready` when intake (and, for
  substantial work, design sign-off) is complete.
- Move to `In progress` when implementation starts and `In review` when the PR
  opens. Post a short milestone comment at spec/plan handoff and at PR open.
- Append doc/PR links with `--append-link`.
- Fill optional fields (Priority, Size, Estimate, Start date, Target date,
  Assignee) when known — **never block** intake or handoff on them.
- `plan-tasks` creates task sub-issues from a plan with `### Task N:` headings
  using idempotent marker keys; re-running does not duplicate them.
  **Checkboxes never close issues** — only a merged closing PR (or an explicit
  owner-confirmed closure) closes an Issue.
- See `docs/agentic-sdlc/projects.md` for project/field setup and
  `docs/agentic-sdlc/approval-matrix.md` for the autonomy gates.

## Closure

These rules apply when an Issue exists (substantial work); small/non-substantial
work has no Issue to update or close.

- PR bodies close issues with Closes #<issue> (per
  `.github/PULL_REQUEST_TEMPLATE.md`). Write closing keywords as plain text
  outside backticks/code blocks — GitHub ignores code-formatted keywords, and
  the CI guard strips code formatting to match.
- Task PRs close their task sub-issues; the final PR of a multi-PR slice
  includes Closes #<slice>.
- A PR that fixes multiple issues lists each with its own closing keyword
  (Closes #<n>), including follow-ups folded into the branch/PR after it
  opened; update the PR body whenever scope grows. CI runs
  `scripts/ci/verify-pr-closing.mjs` and fails open issues referenced by the
  PR without a closing keyword (override intentionally with Refs #<n>).
- A session ending with an open PR leaves the Issue open in **In review**.
- An unmerged closed PR leaves the Issue open (Backlog) — never close it just
  because a PR was abandoned.
- **No-PR completion** is closed only on explicit owner confirmation:
  `node scripts/sdlc/issue.mjs update --issue N --status Done --state closed --state-reason completed`
  (use `--state-reason not_planned` for abandoned work). `--state closed`
  now defaults project Status to `Done` when `--status` is omitted; pass
  `--status` only to override.
- Never close an Issue for an info-only or small/non-substantial request or on
  your own initiative.

## Approval boundary

- Session Issue writes (`create`, `update`, `plan-tasks`) are
  **Approve-then-act**: only while the owner is present in the session, after
  their answers/confirmation. The owner's intake answers and confirmations are
  the recorded approval; log the Issue URL(s) in the session. They apply only
  to substantial repo changes, which are the ones that create a session Issue;
  small/non-substantial repo changes need no Issue write.
- **Detached/autonomous runs must not create, edit, or close Issues** (or run
  `plan-tasks`); draft content only and hand it to the owner.
- `ready-for-agents` and DoR sign-off remain **owner-only** — an agent never
  applies or removes the label.
- Creating/configuring GitHub projects, fields, views and workflows is
  owner-only (manual bootstrap per `docs/agentic-sdlc/projects.md`).

## References

- `.github/ISSUE_TEMPLATE/task.yml` (compact) and
  `.github/ISSUE_TEMPLATE/feature.yml` (substantial)
- `docs/agentic-sdlc/projects.md` — intake lanes, lifecycle, script reference
- `docs/agentic-sdlc/definition-of-ready.md` and
  `docs/agentic-sdlc/approval-matrix.md`
- Root `AGENTS.md` and the affected app's `AGENTS.md`
