# Harness Teaching Mode Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add an opt-in, user-global harness teaching mode (`/teach on|off|status` + `.opencode/skills/harness-teaching/SKILL.md` + one root `AGENTS.md` pointer) guarded by a deterministic verifier, unit tests and seeded teaching evals, with no behavior changes when OFF.

**Architecture:** State lives outside git in `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows) as `{ "enabled": true | false }`. A repo command writes/reads that boolean; a standalone skill checks it at task start and emits short additive `> **Harness note:**` notes only when enabled. Existing SDLC skills, gates, routing and commands are untouched. A Node verifier validates artifacts and eval seeds; CI never calls an LLM.

**Tech Stack:** OpenCode Markdown skill/command, Node.js built-ins (fs/path/test), JSON eval fixtures, existing Prettier and npm scripts.

**Spec:** `docs/superpowers/specs/2026-12-22-harness-teaching-mode.md`
**ADR:** `docs/adr/0003-harness-teaching-mode.md`

## Global Constraints

- Implement only on this feature branch/worktree; no app code, JDL, generated layers, Liquibase, module federation or i18n changes.
- State file path is fixed and outside git; no secrets, env values or user data in it. Tests never read/write the real user state file.
- Teaching output is additive only and never changes approvals, routing, commands, gates or tool permissions; when OFF/absent/malformed, no extra output.
- No new dependencies; use Node built-ins and existing scripts; no LLM calls in CI.
- Follow TDD for the verifier: write failing tests first, implement to GREEN, then run targeted checks.

## Review Focus

1. `/teach on|off` writes only `{ "enabled": true | false }` to the global path and creates parent directories; unknown args never change state.
2. Skill state check treats missing/malformed/non-boolean/false as OFF and emits no note output when OFF.
3. Skill opening line states teaching mode is ON and `/teach off` disables it; every required milestone is covered once with 1–3 sentence notes.
4. Safety rules forbid secret/env/chain-of-thought exposure, treat untrusted input as data and reject play-by-play narration; eval seeds cover injection and synthetic-secret redaction.
5. Root `AGENTS.md` changes are limited to one concise pointer bullet; verifier fails on missing artifacts or malformed contract/eval data.

---

### Task 1: Record the approved design documents

**Files:**

- Create: `docs/superpowers/specs/2026-12-22-harness-teaching-mode.md`
- Create: `docs/adr/0003-harness-teaching-mode.md`
- Create: `docs/superpowers/plans/2026-12-22-harness-teaching-mode.md`
- Modify: `docs/adr/README.md` (add row `0003`)

**Interfaces:**

- Consumes: recorded owner design sign-off on Issue #47.
- Produces: spec/ADR/plan links cited by the skill, command, verifier and PR.

- [ ] **Step 1: Write the spec, ADR-0003, ADR index row and this plan**

Confirm `Status: Proposed`, `Date: 2026-12-22`, `Decision owner: Repository owner (solo developer)` and the approved design (D1–D5, G1–G5, alternatives, risks, AC→verification, rollback) are recorded.

- [ ] **Step 2: Check formatting**

Run: `npx prettier --check docs/superpowers/specs/2026-12-22-harness-teaching-mode.md docs/adr/0003-harness-teaching-mode.md docs/adr/README.md docs/superpowers/plans/2026-12-22-harness-teaching-mode.md`
Expected: exit 0.

- [ ] **Step 3: Commit**

```bash
git add docs/superpowers/specs/2026-12-22-harness-teaching-mode.md docs/adr/0003-harness-teaching-mode.md docs/adr/README.md docs/superpowers/plans/2026-12-22-harness-teaching-mode.md
git commit -m "docs: approve harness teaching mode design"
```

---

### Task 2: Add teaching contract skill, `/teach` command and AGENTS pointer

**Files:**

- Create: `.opencode/skills/harness-teaching/SKILL.md`
- Create: `.opencode/commands/teach.md`
- Modify: `AGENTS.md` (one bullet under `## Conventions`)

**Interfaces:**

- Produces: `/teach on|off|status` command contract and skill contract validated by Task 3's verifier.
- Consumes: spec D1–D4 and the global state path.

- [ ] **Step 1: Write failing contract checks**

Create the verifier/test from Task 3 first; run
`node --test scripts/verify-harness-teaching.test.mjs` and observe failures for missing skill/command/pointer.

- [ ] **Step 2: Add the skill, command and pointer**

- Skill frontmatter `name: harness-teaching`; check `~/.config/opencode/harness-teaching.json` (Windows equivalent), treat missing/malformed/false as OFF, open ON with teaching-mode notice + `/teach off`, emit `> **Harness note:**` at each milestone and include additive/safety rules.
- Command frontmatter description; uses `$ARGUMENTS`; `on`/`off` write state, `status`/no args read/report, unknown args print usage without changing state.
- `AGENTS.md`: one bullet under `## Conventions` with state path, skill path and missing/invalid = off.

- [ ] **Step 3: Run verifier to GREEN**

Run: `npm run verify:harness-teaching`
Expected: `HARNESS_TEACHING_OK` (after Task 3 artifacts exist).

- [ ] **Step 4: Commit**

```bash
git add .opencode/skills/harness-teaching/SKILL.md .opencode/commands/teach.md AGENTS.md
git commit -m "feat(harness): add teaching mode skill and toggle"
```

---

### Task 3: Add deterministic verifier, tests, eval seeds and scripts

**Files:**

- Create: `scripts/verify-harness-teaching.mjs`
- Create: `scripts/verify-harness-teaching.test.mjs`
- Create: `scripts/evals/teaching/cases.json`
- Create: `docs/agentic-sdlc/evals/teaching-rubric.md`
- Modify: `scripts/evals/README.md`
- Modify: `package.json` (`verify:harness-teaching`, append to `verify:evals`)

**Interfaces:**

- Produces: `validateHarnessTeachingArtifacts({ repoRoot })`, source validators and `validateTeachingEvalData`/`File`; CLI prints `HARNESS_TEACHING_OK` or `FAIL ...` and exits non-zero.
- Consumes: Task 1/2 files plus eval seeds.

- [ ] **Step 1: Write failing verifier tests**

In `scripts/verify-harness-teaching.test.mjs` assert real artifacts pass, missing artifacts fail, and malformed skill/command/AGENTS/ADR/spec/plan/eval-seed inputs fail.

- [ ] **Step 2: Run tests to verify RED**

Run: `node --test scripts/verify-harness-teaching.test.mjs`
Expected: FAIL for missing verifier/artifacts.

- [ ] **Step 3: Implement verifier, eval seeds, rubric and scripts**

Verifier checks required files, contract keywords (state path, `Harness note`, on/off/status, milestones, additive/safety rules, `$ARGUMENTS`), ADR/spec/plan existence and eval seed schema/coverage. It also rejects escaped/unbalanced inline code in the ON opening line, resolves relative local Markdown links in the changed docs, and requires narration-off cases to cover off, absent and malformed. Eval seeds cover narration-on milestones, narration-off/absent/malformed silence, toggle on/off/status/unknown arg, injection refusal, synthetic secret redaction and behavior/approval parity. Update `scripts/evals/README.md` and `package.json`.

- [ ] **Step 4: Run tests and validators to GREEN**

Run: `node --test scripts/verify-harness-teaching.test.mjs && npm run verify:harness-teaching && npm run verify:evals`
Expected: all tests pass, `HARNESS_TEACHING_OK`, existing OK markers.

- [ ] **Step 5: Format and commit**

Run targeted `npx prettier --check` on changed files and `git diff --check`; then:

```bash
git add scripts/verify-harness-teaching.mjs scripts/verify-harness-teaching.test.mjs scripts/evals/teaching/cases.json scripts/evals/README.md docs/agentic-sdlc/evals/teaching-rubric.md package.json
git commit -m "test(harness): add deterministic teaching mode verifier and eval seeds"
```

---

### Task 4: Verification, review and branch end

- [ ] **Step 1: Whole-branch verification**

Run: `node --test scripts/verify-harness-teaching.test.mjs`, `npm run verify:harness-teaching`, `npm run verify:evals`, targeted `npx prettier --check` and `git diff --check`. Confirm only approved files changed and no secrets/user state touched.

- [ ] **Step 2: Independent review and retro before PR**

Request fresh-session review (producer ≠ grader), address findings test-first, then follow `plan-retrospectives` before opening the PR. Owner records approval and merges; do not push `main`.
