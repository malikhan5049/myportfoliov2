# Design: Implement Standing Retro Lessons into Repo Rules

Date: 2026-12-01
Status: Approved — user selected approach A (2026-12-01)

## Intent

Codify the standing lessons from `docs/superpowers/retrospectives.md` that reached `ready` or were reopened for implementation into durable, always-loaded repo rules, so future agent sessions run tasks through full loops and verify claims before publishing.

## Lessons in scope

1. `task-loop-then-branch-verification` — Status: `ready` (count 3/2).
   Statement: "Run each task through implement, review, and fix loops, then verify the whole branch before integrating it."
2. `verify-claims-with-command-checks` — Status: `deferred` (count 9/2); reopened via user directive to implement all ready and deferred lessons.
   Statement: "Check a document's key factual claims against a command run before publishing them."

Out of scope: candidate lessons below threshold (suite-level-timeout-for-shared-setup, test-hand-written-contracts-against-generated-source, trace-no-op-ui-settings-to-compiled-styles).

## Goals / Non-goals / Anti-goals

- Goals: durable always-loaded enforcement; consistent behavior across sessions.
- Non-goals: new tooling or automation; behavior changes; implementing candidates.
- Anti-goals: duplicating existing guidance; scope creep beyond the two lessons.

## Approaches considered

- A: Concise procedural rules in root `AGENTS.md`. **Chosen (user-approved).**
- B: Repo-local `.opencode/` skill. Rejected — lesson targets specify `AGENTS.md`.
- C: New tooling/scripts. Out of scope.

## Design

- Lesson 1 → add procedural rule in root `AGENTS.md` (§ Git & PR workflow / Conventions): before integrating or completing a task, run the task through implement → review → fix loops and verify the whole branch before integration.
- Lesson 2 → add procedural rule in root `AGENTS.md` (Conventions): before publishing a document or claim containing factual content, run the relevant command to verify key claims.

## Post-edit requirement (user directive)

After changing `AGENTS.md`, analyze the file for duplication with existing content and resolve overlaps.

## Remaining steps

Design doc written and approved → implementation plan → implementer/reviewer → retro bookkeeping → PR.
