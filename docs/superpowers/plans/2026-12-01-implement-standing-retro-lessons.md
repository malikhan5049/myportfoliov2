# Implement Standing Retro Lessons — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Encode the ready and deferred standing retro lessons into the repo-root `AGENTS.md` and run a post-edit duplication analysis.

**Architecture:** Docs-only change: additive procedural rules in root `AGENTS.md` plus duplication analysis of the edited file.

**Tech Stack:** Markdown documentation only.

**Spec:** `docs/superpowers/specs/2026-12-01-implement-standing-lessons-design.md`

## Global Constraints

- Never push directly to `main`; feature branch + PR required.
- Work in the current session worktree; session isolation rules apply.
- Per the lesson-implementation workflow, retro bookkeeping travels in the same branch/PR as the target change.

## Review Focus

- Lesson statements map faithfully to the added rules.
- No duplication or overlap is introduced or left unresolved.
- Design/plan/spec alignment; scope stays limited to the two lessons.

## Tasks

### Task 1: Write the approved design doc

**Files:**

- Create: `docs/superpowers/specs/2026-12-01-implement-standing-lessons-design.md`

- [ ] **Step 1: Write the design doc**

Write the approved design content (intent, in-scope lessons, goals/non-goals, chosen approach, design, post-edit requirement).

- [ ] **Step 2: Verify the design doc was written**

Check the file exists at the expected path.

- [ ] **Step 3: Commit**

Stage and commit the design doc.

### Task 2: Add lesson rules to root AGENTS.md

**Files:**

- Modify: `AGENTS.md` — repo root, within the current worktree

- [ ] **Step 1: Draft the rule wording**

Draft concise procedural wording for both in-scope lessons.

- [ ] **Step 2: Insert the rules**

Insert the rules into appropriate existing sections of `AGENTS.md`.

- [ ] **Step 3: Commit**

Stage and commit the `AGENTS.md` change.

### Task 3: Run duplication analysis and resolve overlaps

**Files:**

- Modify: `AGENTS.md` — repo root, within the current worktree

- [ ] **Step 1: Analyze the edited `AGENTS.md`**

Compare edited content against existing guidance for duplication/overlaps.

- [ ] **Step 2: Resolve overlaps**

Merge, reword, or remove duplicated content as needed.

- [ ] **Step 3: Verify final file state**

Check final content and formatting (e.g., markdown lint/format check).

- [ ] **Step 4: Commit**

Stage and commit the deduplicated final state.

## Execution Handoff

After saving and self-reviewing the plan, link it for your human partner
to read. If they have already explicitly supplied an execution method, ask
them to review the plan and confirm it captures what they want; wait for that
review before implementation, then use the preserved method. Otherwise, ask
them to review the plan and choose an execution method before implementation.

**When no execution method has already been supplied:**

**"Plan complete and saved to `docs/superpowers/plans/2026-12-01-implement-standing-retro-lessons.md`. Please review the plan. Which execution approach would you prefer?**

- **Subagent-driven** - A fresh subagent implements each task and a fresh reviewer checks it before the next one starts, then a whole-branch review at the end. Most thorough; costs a fresh context per task and per review.
- **Native** - I implement every task myself in this session, the way this harness runs work, then one fresh reviewer on the most capable model checks the whole branch. Cheapest and fastest; no independent review until the end. Runs well with a mid-tier session model, since the plan carries the design.

**For this plan I recommend subagent-driven, because the tasks are sequential doc edits whose boundaries a fresh reviewer should gate.**

Does the plan capture what you want, and which approach should we use?
