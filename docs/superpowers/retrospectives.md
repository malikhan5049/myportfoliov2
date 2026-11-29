# Retrospectives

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
