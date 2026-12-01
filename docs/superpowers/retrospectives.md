# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### suite-level-timeout-for-shared-setup

- **Statement:** Raise the timeout for a whole test suite when every test in the file pays the same setup cost, instead of patching one test at a time.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 4 · Stop · `#9cb231` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes new from Plan 4; target proposed, not implemented · links: 1 open, 0 materialized

### test-hand-written-contracts-against-generated-source

- **Statement:** Guard hand-written federation contracts with tests that compare them to generated entity definitions.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Continue · `#97048b` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes new from the gateway card fix; target proposed, not implemented · links: 1 open, 0 materialized

### trace-no-op-ui-settings-to-compiled-styles

- **Statement:** Trace a no-op UI setting through state, rendered classes, and compiled styles before editing.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Went well · `#c575b7` (open) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Stop · `#f562e0` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes new from the density-selector fix; target proposed, not implemented · links: 2 open, 0 materialized

## Materialized lessons

### create-branch-before-first-write

- **Statement:** Create the branch, and the worktree when isolation helps, before the first write of a task.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing session-isolation rule
- **Sources:** 2026-11-29 · Plan 2 · Went well · `#c8e589` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Git & PR workflow — Session isolation · notes mapped to an existing rule; no new implementation needed · links: 0 open, 1 materialized

### never-edit-main-directly

- **Statement:** Never change files on `main`; go through a feature branch and pull request, even for small docs edits.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing branch/PR rule
- **Sources:** 2026-11-29 · Plan 1 · Stop · `#8bb733` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Git & PR workflow — branch/PR rule · notes mapped to an existing rule; no new implementation needed · links: 0 open, 1 materialized

### task-loop-then-branch-verification

- **Statement:** Run each task through implement, review, and fix loops, then verify the whole branch before integrating it.
- **Count:** 3 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 4 · Went well · `#ad1891` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Went well · `#865498` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Continue · `#3823ca` (materialized)
- **Meta:** first_seen 2026-11-30 · implementation_ref `AGENTS.md` § Git & PR workflow — Task loop before integration · notes implemented in this change · links: 0 open, 3 materialized

### verify-claims-with-command-checks

- **Statement:** Check a document's key factual claims against a command run before publishing them.
- **Count:** 9 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Went well · `#090ca6` (materialized) · 2026-11-29 · Plan 3 · Went well · `#a9874a` (materialized) · 2026-11-29 · Plan 3 · Stop · `#48ad7b` (materialized) · 2026-11-30 · Plan 4 · Continue · `#6bcba5` (materialized) · 2026-11-30 · Plan Ad-hoc · Went well · `#672b7b` (materialized) · 2026-11-30 · Plan Ad-hoc · Continue · `#377668` (materialized) · 2026-11-30 · Plan Ad-hoc · Stop · `#d9df35` (materialized) · 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Stop · `#f806e8` (materialized) · 2026-11-30 · Plan 5 · gateway-app-card-restyle · Went well · `#9e4832` (materialized) · 2026-11-30 · Plan 5 · gateway-app-card-restyle · Continue · `#f52b7e` (materialized) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Continue · `#e6aee3` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Went well · `#b9f797` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Continue · `#a8ea94` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Stop · `#05f7ae` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Went well · `#98d779` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Went well · `#67d8f9` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Continue · `#1c455e` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Conventions — Verify claims with commands · notes implemented in this change; backfilled from the pre-pipeline entry · links: 0 open, 17 materialized

## 2026-11-30 · Plan 7 · app-card-cover-upload

**Headline:** Added server-persisted cover-image uploads for catalog cards with admin-only editing, a widened column, default covers, and end-to-end size limits.

**Went well:**

- Caught a vacuous re-selection test by deleting the production line it claimed to guard, then strengthened it to fail without that line.
- Derived the Spring Boot 4 codec property from the resolved jar's configuration metadata instead of guessing the key.
- Replaced a Liquibase rollback-then-reapply assertion with deterministic rollback-only assertions after measuring the library's warm-JVM behaviour.

**Continue:**

- Verify framework property renames and reviewer claims with a command against the real artifact before changing code or config.
- Run the affected integration tests independently after a delegated task reports green.

**Stop:**

- Reusing one Liquibase instance and warm database state for rollback-then-reapply assertions.
- Encoding an absence check as a `fileExists` acceptance rule on a path known to be missing.

## 2026-11-30 · Plan 6 · admin-app-form-dropdowns

**Headline:** Replaced the admin add-service form's free-text Classification and Developer fields with data-backed selects and added dimmed example placeholders for Menu links and Tags.

**Went well:**

- Checked every reviewer finding against the actual consuming code before applying a fix.
- Ran all three tasks through tests and a fresh whole-branch review, then verified the full frontend suite before handoff.

**Continue:**

- Prove a claimed defect with a regression test before changing production code.

**Stop:**

- Trusting a review finding about data keys without first reading the parser that consumes the data.

## 2026-11-30 · Ad-hoc · gateway-density-compact-selector

**Headline:** Fixed the display-settings Compact option by correcting a dead nested SCSS selector and adding a regression test.

**Went well:**

- Traced the no-op density control from the drawer through the stored class to the compiled SCSS selector before editing.

**Continue:**

- Confirm a verification gate that cannot run tests with a direct Vitest run in the gateway workspace before reporting done.

**Stop:**

- Accepting a nested CSS modifier selector when both classes are applied to the same element.

## 2026-11-30 · Plan 5 · gateway-app-card-restyle

**Headline:** Restyled the gateway service catalog card into a theme-adaptive editorial tile without changing its data or behavior.

**Went well:**

- Kept the restyle theme-safe by expressing every new color as a Bootstrap variable and proving it with a diff inspection.

**Continue:**

- Confirm key factual claims from a fresh reviewer with direct commands when the verification gate is unverifiable.

**Stop:**

- Style cross-component counts with a semantic class rather than data-cy test hooks.
