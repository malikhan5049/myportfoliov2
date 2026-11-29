# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### verify-claims-with-command-checks

- **Statement:** Check a document's key factual claims against a command run before publishing them.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Went well · `#090ca6` (open) · 2026-11-29 · Plan 3 · Went well · `#a9874a` (open) · 2026-11-29 · Plan 3 · Stop · `#48ad7b` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes backfilled from the pre-pipeline entry, scanned once; presented in the Plan 3 session-end batch and awaiting approval · links: 3 open, 0 materialized

### apply-retro-guidance-before-planning

- **Statement:** Apply the existing retrospective guidance before planning, and hold documentation changes to the verified minimum.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Continue · `#af509b` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes backfilled from the pre-pipeline entry, scanned once · links: 1 open, 0 materialized

### keep-docs-requests-to-their-own-scope

- **Statement:** Keep a docs-only request inside its own scope instead of bundling hooks, plugins, or per-service rules into it.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Stop · `#05d16a` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes backfilled from the pre-pipeline entry, scanned once · links: 1 open, 0 materialized

### ground-docs-in-repo-facts

- **Statement:** Ground documentation commands, ports, and paths in the repo's package manifest, compose files, and agent facts before writing them.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Continue · `#391e0d` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes backfilled from the pre-pipeline entry, scanned once · links: 1 open, 0 materialized

### keep-all-adapter-copies-byte-synced

- **Statement:** Keep canonical ritual prose byte-synced across every adapter and verify the installed copy is byte-identical before publishing.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 3 · Continue · `#e88365` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes new from Plan 3; target proposed, not implemented · links: 1 open, 0 materialized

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
