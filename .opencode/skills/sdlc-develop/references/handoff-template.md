# Development handoff

Use this template when pausing work, ending a session, or when context may compact. Keep it in the plan's git-ignored SDD workspace (or paste it in the session) and point to repo artifacts instead of copying whole files or logs.

- **Plan:** `<docs/superpowers/plans/YYYY-MM-DD-slug.md>`
- **Ledger:** `<repo-root>/.superpowers/sdd/<plan-basename>/progress.md>`
- **Issue / approvals:** `<Issue link; DoR sign-off + ready-for-agents (optional, if present); design approval>`
- **Spec / ADR:** `<paths or none>`
- **Worktree:** `<absolute path>`
- **Branch / base / HEAD:** `<branch> · <base sha> · <HEAD sha>`
- **Working tree:** `<clean | exact changed/staged/untracked files>`

## Current state

- **Task:** `<N — title>`
- **Step:** `<reading | RED | GREEN | refactor | verification | review | PR | blocked>`
- **Completed tasks/commits:** `<N: short sha..short sha; test command -> actual result>`
- **Files in flight:** `<paths>`
- **Last commands and actual results:** `<command -> result/output tail; never "should pass">`
- **Current failing test/error:** `<none | test name + failure reason>`

## Decisions and questions

- **Rulings/deviations from plan:** `<Ruling: finding — decision — cost if wrong>`
- **Open questions/blockers:** `<owner question or none>`
- **Owner approvals still needed:** `<gate; or none>`

## Next action

- **Next concrete step:** `<read task brief / write test X / run command Y / ask owner Z>`
- **Do not redo:** `<completed tasks/commits>`
- **Relevant constraints/risk flags:** `<repo rules/gates that affect the next step>`
