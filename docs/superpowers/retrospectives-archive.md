# Retrospectives archive

## Archived retro entries

<!-- Older entries moved here from the main retro file, newest first. -->

## 2026-12-02 · Ad-hoc · keycloak-persist-data

**Headline:** Persisted Keycloak's dev H2 database in a named volume across all compose entrypoints and made teardown data-safe after a container recreation wiped a registered account.

**Went well:**

- Identified the live stack's defining compose file from container labels instead of the documented entrypoint.
- Proved persistence with a probe user surviving a forced container recreation, then deleted it.
- The review loop surfaced the identical bug in blog/store and the data-wiping teardown scripts before merge.

**Continue:**

- Verify reviewer findings against the actual files before applying the fixes.
- Check container labels to find the compose file that defines a running stack before editing compose files.

**Stop:**

- Assuming the documented compose entrypoint is the one actually running.
- Persisting service data while leaving `down -v` as the everyday teardown.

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

## 2026-11-30 · Ad-hoc · gateway-card-remote-entries

**Headline:** Fixed the gateway blog card kebab menu so it lists every remote entity the blog service exposes.

**Went well:**

- Traced the kebab-menu symptom through the federation loader to the hand-written landing links before editing.

**Continue:**

- Guard hand-written federation contracts with tests that compare them to generated entity definitions.

**Stop:**

- Trusting a verification gate that timed out without direct command checks.

## 2026-11-30 · Plan Ad-hoc · gateway-liquibase-id-collision

**Headline:** Diagnosed and fixed a faker/seed primary-key collision that blocked gateway startup on a seeded database.

**Went well:**

- Verified the root causes with live process, container, and database command checks before editing.

**Continue:**

- Keep diagnosis claims grounded in command output from the worktree before publishing them.

**Stop:**

- Trusting an agent report whose verification timed out without direct command checks.

## 2026-11-30 · Plan 4 · gateway-service-catalog

**Headline:** Built and verified a gateway service-catalog landing page across 12 tasks with generated entities, widgets, and federation menus.

**Went well:**

- Ran each of the 12 tasks through implement, review, and fix commits, then verified the whole branch before merging main.

**Continue:**

- Verify factual claims with direct commands in the worktree, including the committed lockfile and the layout opt-out, before pushing.

**Stop:**

- Raising a single test timeout when every test in the file pays the same setup cost.

## 2026-11-29 · Plan 3 · retro-lesson-pipeline

**Headline:** Replaced the plan-start retro ritual with a work-end lesson pipeline across six adapters and one consumer project.

**Went well:**

- Verified adapter byte-sync and installed-skill hashes mechanically before publishing.

**Continue:**

- Keep canonical prose byte-synced across every adapter and verify installed copies by hash.

**Stop:**

- Checking only a fixed file list for stale wording before publishing.

## 2026-11-29 · Plan 2 · session-worktree-isolation

**Headline:** Added one written session-isolation rule to root `AGENTS.md` via a dedicated branch and worktree.

**Went well:**

- Created the worktree and branch before the first write, then verified the diff was exactly one added line.

**Continue:**

- Apply the existing retro guidance before planning; keep documentation changes to the verified minimum.

**Stop:**

- Bundling extra machinery (hooks, plugins, per-service rules) into a docs-only request.

## 2026-11-29 · Plan 1 · root-readme

**Headline:** Added a factual root README with a practical dev-setup quickstart, verified against repo scripts and paths.

**Went well:**

- Gathered repo facts before drafting and verified key claims with command checks.

**Continue:**

- Ground documentation commands/ports in `package.json`, compose, and AGENTS facts before writing.

**Stop:**

- Making file changes directly on `main`; create a branch (and worktree when isolation is useful) before editing, even for small docs.

## Archived lessons

<!-- Evicted lessons with their counts and first-seen dates. -->

### prove-durability-with-recreate-probe

- **Statement:** Prove a data-persistence fix with a create, recreate, verify-survival and clean-up probe instead of trusting the volume config.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Went well · `#d9ba74` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes evicted at the dev-session-timeout analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### verify-reviewer-findings-against-code

- **Statement:** Check each reviewer finding against the actual code or files before applying the fix.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Continue · `#a1efe6` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes evicted at the dev-session-timeout analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### keep-all-adapter-copies-byte-synced

- **Statement:** Keep canonical ritual prose byte-synced across every adapter and verify the installed copy is byte-identical before publishing.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 3 · Continue · `#e88365` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 5 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### apply-retro-guidance-before-planning

- **Statement:** Apply the existing retrospective guidance before planning, and hold documentation changes to the verified minimum.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Continue · `#af509b` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 4 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### keep-docs-requests-to-their-own-scope

- **Statement:** Keep a docs-only request inside its own scope instead of bundling hooks, plugins, or per-service rules into it.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Stop · `#05d16a` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 4 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### ground-docs-in-repo-facts

- **Statement:** Ground documentation commands, ports, and paths in the repo's package manifest, compose files, and agent facts before writing them.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Continue · `#391e0d` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the gateway-card analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### style-cross-component-counts-with-semantic-classes

- **Statement:** Style another component's internals through semantic classes rather than data-cy test hooks.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 5 · gateway-app-card-restyle · Stop · `#d89551` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the gateway-density analysis under the five-active-slot cap (count 1 tie, earliest standing) · links: 1 open, 0 materialized

### suite-level-timeout-for-shared-setup

- **Statement:** Raise the timeout for a whole test suite when every test in the file pays the same setup cost, instead of patching one test at a time.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 4 · Stop · `#9cb231` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-02 keycloak-persist-data analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### test-hand-written-contracts-against-generated-source

- **Statement:** Guard hand-written federation contracts with tests that compare them to generated entity definitions.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Continue · `#97048b` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-02 keycloak-persist-data analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### trace-no-op-ui-settings-to-compiled-styles

- **Statement:** Trace a no-op UI setting through state, rendered classes, and compiled styles before editing.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Went well · `#c575b7` (open) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Stop · `#f562e0` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-03 orders-microservice analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 2 open, 0 materialized
