# Session Worktree Isolation Rule Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add one written rule to root `AGENTS.md` so each session works in its own branch/worktree and never edits `main`.

**Architecture:** Documentation-only change in the existing Git & PR workflow / Worktree policy sections. No code, hooks, plugins, or configuration.

**Tech Stack:** Markdown.

**Spec:** `docs/superpowers/specs/2026-11-29-session-worktree-isolation-design.md`

## Global Constraints

- Never push directly to `main`; every change goes through a feature branch and a PR.
- Work in the isolated worktree created with the native OpenCode worktree tool.
- No git hooks, OpenCode plugin, config, scripts, or per-service `AGENTS.md` changes.

## Review Focus

- The rule says "before the first write or modification" — a read-only session must not create a worktree.
- The rule says "one branch and one worktree per session/task" — the main checkout stays the integration branch.
- No branch-naming convention was requested — do not add one.
- No technical enforcement was requested — do not add hooks or plugins.
- Root `AGENTS.md` is the only file with git-workflow rules — do not duplicate rules into `gateway/`, `blog/`, or `store/`.

---

### Task 1: Add the session isolation rule to root `AGENTS.md`

**Files:**

- Modify: `AGENTS.md` (Git & PR workflow / Worktree policy sections)

**Interfaces:**

- Consumes: approved design at `docs/superpowers/specs/2026-11-29-session-worktree-isolation-design.md`
- Produces: a single written rule visible to every session in the monorepo

- [ ] **Step 1: Read the current `AGENTS.md` in this worktree**

Confirm the Git & PR workflow and Worktree policy sections and their exact text before editing.

- [ ] **Step 2: Add the approved rule**

Insert this block in the Git & PR workflow section, immediately after the "never push directly to `main`" bullet:

```markdown
- **Session isolation:** One branch and one worktree per session/task. Never edit files on `main`. Before the first write or modification, create a worktree with `opencode.worktree_create` and work there. If the session only reads or explores, create nothing. Keep the main checkout on `main` and merge completed work there.
```

Do not add anything else. Do not modify the Worktree policy section.

- [ ] **Step 3: Verify the change**

Run: `git diff -- AGENTS.md`
Expected: exactly one added bullet, no other changes to the file.

- [ ] **Step 4: Commit**

```bash
git add AGENTS.md docs/superpowers/specs/2026-11-29-session-worktree-isolation-design.md docs/superpowers/plans/2026-11-29-session-worktree-isolation.md
git commit -m "docs: add session worktree isolation rule"
```

### Task 2: Open the PR

**Files:** none

- [ ] **Step 1: Push the feature branch**

Run: `git push -u origin session-branch-isolation`
Expected: branch pushed; `main` untouched.

- [ ] **Step 2: Open a pull request against `main`**

Use the repository's PR mechanism with a short title and body referencing the design doc.
