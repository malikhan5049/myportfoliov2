# Verify Document Contracts Structurally Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the approved document-contract verification rule to root `AGENTS.md` and materialize the matching retrospective lesson.

**Architecture:** A single Conventions bullet records the rule directly after `Verify claims with commands`; the retro bookkeeping moves the lesson from Standing lessons to Materialized lessons in the same branch and closes its three source links.

**Tech Stack:** Markdown docs, Prettier, existing repo verification scripts.

**Spec:** Chat-approved design from 2026-12-28 (one new bullet in `AGENTS.md` § Conventions after `Verify claims with commands`) and the approved lesson `verify-document-contracts-structurally` in `docs/superpowers/retrospectives.md`.

## Global Constraints

- Docs-only change: modify only `AGENTS.md`, `docs/superpowers/retrospectives.md`, and this plan file.
- Precondition: PR #100 (`chore/retro-mfg-plan-5`) is merged before implementation so the branch rebases cleanly onto the repaired retro record.
- The new rule uses the exact wording approved in chat and stays inside the existing Conventions list.
- Retro bookkeeping travels in the same branch and pull request as the rule change.
- Run targeted checks only; CI is the finish verifier.

## Review Focus

- Rule placement: the bullet must land directly after `Verify claims with commands` in § Conventions, not in a new section.
- Wording drift: the exact sentence must be preserved, including inline-code terms, without duplicating an existing rule.
- Retro integrity: the lesson must be moved (not copied) from Standing lessons to Materialized lessons, with its three sources marked `(materialized)` and `links: 0 open, 3 materialized`.
- Conflict safety: no retro entry text and no other lesson may change.
- Scope: no secrets, app code, scripts, or unrelated files are touched.

---

### Task 0: Sync onto the merged retro record

**Files:**

- No file changes; git state only.

**Interfaces:**

- Consumes: merged PR #100 (`chore/retro-mfg-plan-5`) on `origin/main`.
- Produces: branch rebased on merged base with lesson `verify-document-contracts-structurally` present in `## Standing lessons`.

- [ ] **Step 1: Confirm PR #100 merged, then rebase**

Run:

```bash
gh pr view 100 --json state --jq .state
git fetch origin --prune
git rebase origin/main
```

Expected: `MERGED`; rebase completes cleanly. If PR #100 is still open, stop and report the blocker.

- [ ] **Step 2: Confirm the lesson is present in Standing lessons**

Run:

```bash
git grep -n '^### verify-document-contracts-structurally$' -- docs/superpowers/retrospectives.md
```

Expected: one heading line inside `## Standing lessons`.

### Task 1: Add the document-contract verification rule to AGENTS.md

**Files:**

- Modify: `AGENTS.md` § Conventions (directly after the `**Verify claims with commands:**` bullet)

**Interfaces:**

- Consumes: existing `AGENTS.md` § Conventions bullet list.
- Produces: new `**Verify document contracts structurally:**` bullet referenced by lesson `verify-document-contracts-structurally`.

- [ ] **Step 1: Insert the approved bullet**

Insert this line directly after the `**Verify claims with commands:**` bullet in `AGENTS.md`:

```markdown
- **Verify document contracts structurally:** when a test or review checks a Markdown or skill document contract, assert inline code, relative links and state variants with deterministic tests instead of substring checks alone.
```

- [ ] **Step 2: Verify formatting and whitespace**

Run:

```bash
npx prettier --check AGENTS.md
git diff --check
git diff -- AGENTS.md
```

Expected: `All matched files use Prettier code style!`; no `git diff --check` output; `git diff -- AGENTS.md` shows exactly one added bullet directly after `**Verify claims with commands:**`.

- [ ] **Step 3: Commit**

```bash
git add AGENTS.md
git commit -m "docs(agents): require deterministic document-contract tests"
```

### Task 2: Materialize the retrospective lesson

**Files:**

- Modify: `docs/superpowers/retrospectives.md` (move the lesson from `## Standing lessons` to the end of `## Materialized lessons`)

**Interfaces:**

- Consumes: lesson `verify-document-contracts-structurally` with open sources `#c44a9e`, `#3701d5`, `#f40708`.
- Produces: materialized lesson record with `implementation_ref` and closed source links.

- [ ] **Step 1: Move the lesson block to Materialized lessons**

Remove this block from `## Standing lessons` and append it at the end of `## Materialized lessons` with these exact fields (Statement, Count, Target and source descriptions unchanged):

```markdown
### verify-document-contracts-structurally

- **Statement:** Verify a document contract's inline code, relative links and state variants with deterministic tests instead of substring checks alone.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Continue · `#c44a9e` (materialized) · 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Stop · `#3701d5` (materialized) · 2026-12-25 · Plan 30 · feat-sdlc-project-sync · Stop · `#f40708` (materialized)
- **Meta:** first_seen 2026-12-22 · implementation_ref `AGENTS.md` § Conventions — Verify document contracts structurally · notes new from the harness teaching mode branch: independent review caught a malformed escaped-backtick opening line and broken relative links in the skill/spec/rubric even though the substring verifier passed; the verifier gained structural link and inline-code tests; matched at the 2026-12-25 feat-sdlc-project-sync analysis, where Prettier rewrote escaped backticks inside a plan's inline code span into broken text and only the branch-end review caught it; ready 2026-12-25 · feat/sdlc-project-sync; queued 2026-12-25 · feat/sdlc-project-sync; implemented 2026-12-28 · chore/retro-verify-document-contracts-structurally · links: 0 open, 3 materialized
```

- [ ] **Step 2: Verify retro bookkeeping read-back**

Run:

```bash
node -e "const fs=require('fs');const t=fs.readFileSync('docs/superpowers/retrospectives.md','utf8');const standing=t.slice(t.indexOf('## Standing lessons'),t.indexOf('## Materialized lessons'));const mat=t.slice(t.indexOf('## Materialized lessons'),t.indexOf('## 2026-12-28'));if(standing.includes('### verify-document-contracts-structurally'))throw new Error('still standing');if(!mat.includes('### verify-document-contracts-structurally'))throw new Error('not materialized');if(!mat.includes('links: 0 open, 3 materialized'))throw new Error('links not closed');if((mat.match(/\(materialized\)/g)||[]).length<3)throw new Error('sources not materialized');console.log('RETRO_MATERIALIZED_OK');"
```

Expected: `RETRO_MATERIALIZED_OK`.

- [ ] **Step 3: Commit**

```bash
git add docs/superpowers/retrospectives.md
git commit -m "docs(retro): materialize verify-document-contracts-structurally"
```

### Task 3: Run branch checks

**Files:**

- No file changes.

**Interfaces:**

- Consumes: both commits from Tasks 1 and 2 on `chore/retro-verify-document-contracts-structurally`.
- Produces: verified docs-only branch ready for PR.

- [ ] **Step 1: Run targeted repo checks**

Run:

```bash
node scripts/ci/changed-scope.mjs origin/main HEAD
node scripts/ci/verify-changed-format.mjs origin/main HEAD
node scripts/security-scan.mjs origin/main HEAD
git diff --check origin/main..HEAD
```

Expected: `targets=[]` and `has_targets=false`; changed-format exits 0 with AGENTS.md and the plan formatted; `SECRET_SCAN_OK`; no `git diff --check` output.

- [ ] **Step 2: Confirm final branch history**

Run:

```bash
git log --oneline origin/main..HEAD
git status --short --branch
```

Expected: plan commit plus the two task commits; clean working tree.
