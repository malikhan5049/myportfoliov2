# Guard Generated-Entity Contracts Rule Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Write the deferred retro lesson `test-hand-written-contracts-against-generated-source` into root `AGENTS.md` as a Conventions rule and mark it materialized in the retrospective file.

**Architecture:** Two documentation edits. One bullet inserted after the generated-entity-test bullet in `## Conventions`; then the lesson block moves to `## Materialized lessons` with its four source links closed. Branch-end retro entry and PR follow.

**Tech Stack:** Markdown (`AGENTS.md`, `docs/superpowers/retrospectives.md`), Prettier for formatting checks.

**Spec:** `docs/superpowers/specs/2026-12-12-generated-entity-contract-guards-design.md`

## Global Constraints

- Branch: `chore/retro-test-hand-written-contracts` cut from `origin/main` (`edce79b`). Never push to `main`.
- Use the spec's exact bullet wording; do not paraphrase.
- Do not change any app code, test, config, or `gateway/AGENTS.md`.
- Do not touch the three `candidate` lessons.
- Lesson count stays `3`; status becomes `materialized`; all four source links become `materialized`.
- Every changed markdown file passes `npx prettier --check`.

## Review Focus

- **Placement:** the bullet sits inside `## Conventions`, directly after the "If a generated-entity test fails validation…" bullet, not in `## Source of truth and entity generation` and not in `## Architecture`.
- **Empty contracts:** the wording must not imply an empty menu is a bug — a service with no gateway-reachable entity route legitimately serves an empty list (the archived internal-card lesson says so).
- **Source of truth named:** the rule points at generated `entities/menu.tsx` / `entities/routes.tsx`, not at `.jhipster/*.json` or `.yo-rc.json`.
- **No new obligation:** the rule describes a test requirement and the preferred derive pattern; it must not demand converting `blog`/`store`/`orders` in this branch.
- **Bookkeeping integrity:** the lesson appears exactly once, in `## Materialized lessons`, with hashes `#97048b`, `#010a46`, `#1a08cf`, `#486cd1` intact and all four marked `(materialized)`.

---

### Task 1: Add the generated-entity contract rule to `AGENTS.md`

**Files:**
- Modify: `AGENTS.md` — `## Conventions`, insert one bullet after the generated-entity-test bullet (currently line 53)

**Interfaces:**
- Consumes: nothing.
- Produces: the literal rule text the bookkeeping task's `implementation_ref` names — `AGENTS.md` § Conventions.

- [ ] **Step 1: Confirm the rule is absent and the file is formatted**

Run:
```powershell
Select-String -Path AGENTS.md -Pattern 'Guard contracts on generated entities'
npx prettier --check AGENTS.md
```
Expected: no match and Prettier clean.

- [ ] **Step 2: Insert the bullet**

In `AGENTS.md` `## Conventions`, directly after the bullet ending "…fix the test data — never the test architecture." and before the Module federation bullet, insert:

```markdown
- **Guard contracts on generated entities:** a hand-written list that mirrors what the entity generator produces — landing menu links, federation exposes, route lists — gets a test that derives its expected values from the generated source (`entities/menu.tsx`, `entities/routes.tsx`), never from a frozen copy of the generator's output. Prefer deriving the list itself, as the `payments` landing menu does, over maintaining it by hand.
```

- [ ] **Step 3: Verify placement and formatting**

Run:
```powershell
Select-String -Path AGENTS.md -Pattern 'Guard contracts on generated entities'
Select-String -Path AGENTS.md -Pattern '^## |^- \*\*Guard contracts'
npx prettier --check AGENTS.md
```
Expected: one match for the new bullet, positioned under `## Conventions` and after `## Build & test prerequisites`; Prettier clean.

- [ ] **Step 4: Commit**

```powershell
git add AGENTS.md
git commit -m "docs(agents): guard hand-written contracts on generated entities"
```

---

### Task 2: Materialize the lesson in the retrospective file

**Files:**
- Modify: `docs/superpowers/retrospectives.md` — remove the lesson from `## Standing lessons`, append it to `## Materialized lessons`

**Interfaces:**
- Consumes: the rule text and section name produced by Task 1.
- Produces: the final `## Standing lessons` state (three candidates) for Task 3.

- [ ] **Step 1: Record the baseline**

Run:
```powershell
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^### test-hand-written-contracts-against-generated-source$'
```
Expected: one match under `## Standing lessons`, with `- **Status:** deferred` and `links: 4 open, 0 materialized` on the following lines.

- [ ] **Step 2: Move the lesson block**

Cut the whole `### test-hand-written-contracts-against-generated-source` block from `## Standing lessons` and paste it at the end of `## Materialized lessons`, then change only:

- `- **Status:** deferred` → `- **Status:** materialized`
- `- **Target:** \`AGENTS.md\` (repo root)` → `- **Target:** \`AGENTS.md\` (repo root) — rule added in § Conventions`
- Each of the four source links `#97048b`, `#010a46`, `#1a08cf`, `#486cd1` changes `(open)` → `(materialized)`.
- `**Meta:**` line: `implementation_ref —` → `implementation_ref \`AGENTS.md\` § Conventions`; append ` · implemented 2026-12-12 · chore/retro-test-hand-written-contracts`; tally becomes `links: 0 open, 4 materialized`.

- [ ] **Step 3: Verify the move**

Run:
```powershell
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^## |^### '
Select-String -Path docs/superpowers/retrospectives.md -Pattern '97048b|010a46|1a08cf|486cd1'
```
Expected: the lesson appears once, under `## Materialized lessons`; `## Standing lessons` holds exactly the three candidates; all four hashes appear once and each is followed by `(materialized)`.

- [ ] **Step 4: Verify formatting and commit**

```powershell
npx prettier --check docs/superpowers/retrospectives.md
git add docs/superpowers/retrospectives.md
git commit -m "docs(retro): materialize the generated-entity contract guard lesson"
```

---

### Task 3: Branch-end retro entry and pull request

**Files:**
- Modify: `docs/superpowers/retrospectives.md` — new entry at the top of the retro-entries section
- Modify: `docs/superpowers/retrospectives-archive.md` — move the oldest main-file entry (2026-12-11 · Plan 9) there

**Interfaces:**
- Consumes: Task 1 and Task 2 commits (`git log --format='%s%n%b' edce79b..HEAD`).
- Produces: the shipped branch and PR.

- [ ] **Step 1: Read the branch commits**

Run: `git log --format='%s%n%b' edce79b..HEAD`
Expected: the docs commits from Tasks 1 and 2 (plus the design/plan commit).

- [ ] **Step 2: Prepend the entry**

Add, newest first, above the existing `## 2026-12-12 · Ad-hoc · agents-md-retro-lessons` entry:

```markdown
## 2026-12-12 · Ad-hoc · generated-entity-contract-guards

<!-- scanned: <six-hex scan marker> -->

**Headline:** <one sentence from the branch's commits>

**Went well:**

- <item>

**Continue:**

- <item>

**Stop:**

- <item>
```

Write the three groups from what the branch did, then run the ritual analysis: mark the entry scanned (SHA-1 over its heading without `## `, first six lowercase hex), match its bullets to lessons by meaning, and link any contributor.

- [ ] **Step 3: Archive the oldest entry**

Move `## 2026-12-11 · Plan 9 · fix-docker-compose-runtime` (heading, scan marker and all bullets) from the main file to the top of the archived entries list in `docs/superpowers/retrospectives-archive.md`, above `## 2026-12-09 · Ad-hoc · expired-session-redirect-host`, unchanged.

- [ ] **Step 4: Verify the retro files**

```powershell
npx prettier --check docs/superpowers/retrospectives.md docs/superpowers/retrospectives-archive.md
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^## \d{4}-' | ForEach-Object { $_.Line }
```
Expected: Prettier clean; exactly three entries remain in the main file, the new one first; the archived entry appears once in the archive file.

- [ ] **Step 5: Commit, push, open the PR**

```powershell
git add docs/superpowers/retrospectives.md docs/superpowers/retrospectives-archive.md
git commit -m "docs(retro): record the generated-entity contract guard lesson"
git push -u origin chore/retro-test-hand-written-contracts
gh pr create --base main --title "docs: add generated-entity contract guard rule" --body "Writes the deferred retro lesson test-hand-written-contracts-against-generated-source into AGENTS.md § Conventions and marks it materialized with all four source links closed. Spec: docs/superpowers/specs/2026-12-12-generated-entity-contract-guards-design.md. Plan: docs/superpowers/plans/2026-12-12-generated-entity-contract-guards.md."
```
Expected: PR opens against `main` containing `AGENTS.md`, both retro files, the spec and the plan.
