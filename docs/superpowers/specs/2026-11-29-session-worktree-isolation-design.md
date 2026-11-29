# Design: session worktree isolation rule

**Date:** 2026-11-29
**Status:** Approved

## Intent

Multiple agent sessions were editing `main` before creating branches, so uncommitted changes from different sessions became indistinguishable. One written rule should make ownership explicit and keep `main` as the integration branch.

## Goals

- One branch and one worktree per session/task.
- Never edit files on `main`.
- Create the worktree/branch before the first write or modification.
- Read-only sessions create nothing.
- Merges happen on the main checkout.

## Non-goals

- No git hooks, OpenCode plugin, config, scripts, or per-service rules.
- No branch-naming convention beyond "one branch per session/task".
- No change to JDL, generated code, or app code.

## Constraints

- Root `AGENTS.md` is the only git-workflow rule file; per-service `AGENTS.md` files have none.
- All changes go through a feature branch and PR; never push to `main`.

## Approaches considered

1. **Written rule in root `AGENTS.md` (chosen).** Smallest change, applies to every session in the monorepo, no machinery. Trade-off: compliance depends on sessions following the instruction; no technical block.
2. **Git hooks.** Reject commits/pushes on `main`, but fire at commit time, not at first edit, and add machinery outside the requested scope.
3. **OpenCode plugin guard.** Technically blocks writes on `main`, but adds a plugin/config and is more than requested.

## Design

Amend root `AGENTS.md` in the existing **Git & PR workflow** and **Worktree policy** sections with this rule:

> **Session isolation:** One branch and one worktree per session/task. Never edit files on `main`. Before the first write or modification, create a worktree with `opencode.worktree_create` and work there. If the session only reads or explores, create nothing. Keep the main checkout on `main` and merge completed work there.

## Left to the builder

Nothing. The change is the single rule above, committed on a feature branch and opened as a PR.
