# Materialize Two Ready Retro Lessons Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the two queued retro lessons to root `AGENTS.md` as always-loaded rules and record them as materialized in the retrospective file, in one `chore/retro-*` branch.

**Architecture:** Two documentation edits only — one sentence appended to the existing Boot 4.1 paragraph in `## Build & test prerequisites`, one bullet in `## Conventions`. The retrospective file then moves both lessons to the Materialized section with all source links closed. No code, config, or new sections.

**Tech Stack:** Markdown (`AGENTS.md`, `docs/superpowers/retrospectives.md`), Prettier for formatting checks.

**Spec:** `docs/superpowers/specs/2026-12-12-agents-md-retro-lessons-design.md`

## Global Constraints

- Branch: `chore/retro-agents-md-lessons` cut from `origin/main` (`5745f32`). Never push to `main`.
- Use the exact rule wording from the spec; do not paraphrase.
- Do not edit `gateway/AGENTS.md`, any config, or any code.
- Do not touch `test-hand-written-contracts-against-generated-source` (`deferred`) or the two `candidate` lessons.
- Lesson counts stay `3` and `2`; status becomes `materialized`; all 11 source links become `materialized`.
- Every changed markdown file passes `npx prettier --check`.

## Review Focus

- **Rule 1 placement:** appended inside the existing Boot 4.1 paragraph, not as a new paragraph or section — a reviewer should see one topic in one place (`AGENTS.md:43-45`).
- **Rule 1 semantics:** the rule must say a stale property name fails _silently_, so a reader knows why the override looked ignored.
- **Rule 2 placement:** a `## Conventions` bullet directly after **Verify claims with commands**, not duplicated in `## Architecture` (which already discusses Keycloak hosts).
- **Rule 2 values:** names both clocks (`gateway reactive session timeout`, IdP `ssoSessionIdleTimeout`) and the 30m-prod / 4h-dev contrast.
- **Bookkeeping integrity:** both lessons appear exactly once (in Materialized, not duplicated in Standing); every `#` source id in them keeps its hash and gains `(materialized)`.

---

### Task 1: Add the two rules to root `AGENTS.md`

**Files:**

- Modify: `AGENTS.md:45` (append to the Boot 4.1 paragraph)
- Modify: `AGENTS.md:50-51` (insert one bullet after the **Verify claims with commands** bullet)

**Interfaces:**

- Consumes: nothing.
- Produces: the literal strings the bookkeeping task's `implementation_ref` names — `AGENTS.md` § Build & test prerequisites and § Conventions.

- [ ] **Step 1: Confirm the rules are absent and the file is formatted**

Run:

```powershell
Select-String -Path AGENTS.md -Pattern 'configuration metadata','Align every clock'
npx prettier --check AGENTS.md
```

Expected: no `Select-String` matches (exit 1) and Prettier reports the file is clean.

- [ ] **Step 2: Append the configuration-metadata sentence**

In `AGENTS.md`, immediately after `…an old name is silently ignored and the app falls back to its localhost default.` in `## Build & test prerequisites`, append to the same paragraph:

```
When an env override or compose override does not take effect, check the framework's configuration metadata or binding code for the property's real name and semantics before changing the application config — a stale property name is ignored without error.
```

- [ ] **Step 3: Add the expiry-clock bullet**

In `AGENTS.md` `## Conventions`, insert directly after the `**Verify claims with commands:**` bullet and before the generated-entity bullet:

```markdown
- **Align every clock that ends a login:** when a login dies after idle time, measure the idle interval and align every clock that expires the same login — the gateway reactive session timeout and the IdP's `ssoSessionIdleTimeout` — before changing config; compose runs the prod profile at the 30-minute default while dev sets 4h.
```

- [ ] **Step 4: Verify placement and formatting**

Run:

```powershell
Select-String -Path AGENTS.md -Pattern 'configuration metadata','Align every clock'
npx prettier --check AGENTS.md
```

Expected: exactly one match per pattern, both inside their intended section, and Prettier clean.

- [ ] **Step 5: Commit**

```powershell
git add AGENTS.md
git commit -m "docs(agents): add config-metadata and login-expiry-clock rules"
```

---

### Task 2: Materialize both lessons in the retrospective file

**Files:**

- Modify: `docs/superpowers/retrospectives.md` — `## Standing lessons` (remove two blocks), `## Materialized lessons` (append them)

**Interfaces:**

- Consumes: the rule text and section names produced by Task 1.
- Produces: the file's final state for the branch-end retro entry (Task 3), with `## Standing lessons` holding exactly 3 lessons.

- [ ] **Step 1: Record the baseline**

Run:

```powershell
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^### (check-framework-config-metadata-before-property-changes|align-every-expiry-clock-that-ends-the-login)$'
```

Expected: two matches, both under `## Standing lessons` (line numbers below the `## Materialized lessons` heading).

- [ ] **Step 2: Move the config-metadata lesson**

Cut the whole `### check-framework-config-metadata-before-property-changes` block from `## Standing lessons` and paste it at the end of `## Materialized lessons`, then change only:

- `- **Status:** ready` → `- **Status:** materialized`
- `- **Target:** \`AGENTS.md\` (repo root)`→`- **Target:** \`AGENTS.md\` (repo root) — rule added in § Build & test prerequisites`
- Every source link gains `(materialized)` instead of `(open)`.
- `**Meta:**` line: `implementation_ref —` → `implementation_ref \`AGENTS.md\` § Build & test prerequisites`; append ` · implemented 2026-12-12 · chore/retro-agents-md-lessons`; link tally becomes `links: 0 open, 7 materialized`.

- [ ] **Step 3: Move the expiry-clock lesson**

Same operation for `### align-every-expiry-clock-that-ends-the-login`:

- `- **Status:** ready` → `- **Status:** materialized`
- `- **Target:** \`AGENTS.md\` (repo root)`→`- **Target:** \`AGENTS.md\` (repo root) — rule added in § Conventions`
- All four source links gain `(materialized)`.
- `**Meta:**` line: `implementation_ref —` → `implementation_ref \`AGENTS.md\` § Conventions`; append ` · implemented 2026-12-12 · chore/retro-agents-md-lessons`; tally becomes `links: 0 open, 4 materialized`.

- [ ] **Step 4: Verify the move**

Run:

```powershell
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^## |^### '
Select-String -Path docs/superpowers/retrospectives.md -Pattern '\(open\)'
```

Expected: `Select-String` on headings lists `## Standing lessons` followed by the three remaining lessons (the `deferred` one and both candidates), then `## Materialized lessons` containing both moved slugs. No `(open)` link remains in either moved lesson. Also read both blocks back in full and confirm the source hashes were not altered.

- [ ] **Step 5: Verify formatting and commit**

```powershell
npx prettier --check docs/superpowers/retrospectives.md
git add docs/superpowers/retrospectives.md
git commit -m "docs(retro): materialize config-metadata and login-expiry lessons"
```

---

### Task 3: Branch-end retro entry and pull request

**Files:**

- Modify: `docs/superpowers/retrospectives.md` — one new entry at the top of the retro-entries section

**Interfaces:**

- Consumes: Task 1 and Task 2 commits (`git log --format='%s%n%b' 5745f32..HEAD`).
- Produces: the shipped branch and PR.

- [ ] **Step 1: Read the branch's commits**

Run: `git log --format='%s%n%b' 5745f32..HEAD`
Expected: two docs commits; use them as the primary evidence for the entry.

- [ ] **Step 2: Prepend the entry**

Add, newest first, above the existing `## 2026-12-12 · Plan 10 · site-footer` entry:

```markdown
## 2026-12-12 · Ad-hoc · agents-md-retro-lessons

<!-- scanned: <six-hex scan marker> -->

**Headline:** <one sentence from the branch's commits>

**Went well:**

- <item>

**Continue:**

- <item>

**Stop:**

- <item>
```

Write the three question groups from what the branch actually did, then run the ritual's analysis: write the scan marker (SHA-1 over the entry heading without `## `, first six lowercase hex chars), match its bullets to lessons, and keep the main file at 3 newest entries.

- [ ] **Step 3: Verify the retro file**

Run:

```powershell
npx prettier --check docs/superpowers/retrospectives.md
Select-String -Path docs/superpowers/retrospectives.md -Pattern '^## 2026-'
```

Expected: Prettier clean; the new entry is first and only the three newest entries remain in the main file.

- [ ] **Step 4: Commit, push, open the PR**

```powershell
git add docs/superpowers/retrospectives.md
git commit -m "docs(retro): record the agents-md lesson materialization"
git push -u origin chore/retro-agents-md-lessons
gh pr create --base main --title "docs: materialize two retro lessons into AGENTS.md" --body "Adds the two queued retro rules to root AGENTS.md (config-metadata check in Build & test prerequisites, login-expiry clocks in Conventions) and moves both lessons to Materialized with all source links closed. Spec: docs/superpowers/specs/2026-12-12-agents-md-retro-lessons-design.md. Plan: docs/superpowers/plans/2026-12-12-agents-md-retro-lessons.md."
```

Expected: PR opens against `main` with the design doc, plan, both `AGENTS.md` rules and the bookkeeping in it.
