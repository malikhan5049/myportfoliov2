# Design: Materialize Two Ready Retro Lessons into Root AGENTS.md

Date: 2026-12-12
Status: Awaiting approval — user selected approach B (2026-12-12)

## Intent

Queue-drain the two lessons left `ready` (both queued 2026-12-12 on `fix/docker-compose-runtime`, merged via PR #22) into always-loaded repo rules, so a future session reads the rule instead of rediscovering the framework behaviour.

## Lessons in scope

1. `check-framework-config-metadata-before-property-changes` — `ready`, count 3/2, 7 source links.
   Statement: "Check the framework's configuration metadata or binding code for the property semantics when an env override behaves unexpectedly, before changing the application config."
2. `align-every-expiry-clock-that-ends-the-login` — `ready`, count 2/2, 4 source links.
   Statement: "When a login dies after idle time, measure the idle interval and align every expiry clock (gateway session timeout and IdP SSO idle) that ends the same login before changing config."

Out of scope: `test-hand-written-contracts-against-generated-source` (`deferred`; not approved in the batch) and the two `candidate` lessons below threshold.

## Goals / Non-goals / Anti-goals

- Goals: two one-sentence rules placed where their topic already lives; retro bookkeeping updated in the same PR.
- Non-goals: new tooling, config changes, editing `gateway/AGENTS.md`, touching deferred or candidate lessons.
- Anti-goals: duplicating the existing Boot 4.1 paragraph; growing root `AGENTS.md` with a new section for two bullets.

## Approaches considered

- A: Both rules as `## Conventions` bullets. Rejected — lesson 1 duplicates the existing Boot 4.1 property-rename sentence in `## Build & test prerequisites`.
- B: Split by topic — lesson 1 extends the Boot 4.1 paragraph; lesson 2 becomes a `## Conventions` bullet. **Chosen (user-approved).**
- C: New `## Debugging framework behaviour` section. Rejected — a top-level section for two bullets splits property naming away from the paragraph that already teaches it.

## Design

`AGENTS.md` § Build & test prerequisites — append after "…falls back to its localhost default.":

> When an env override or compose override does not take effect, check the framework's configuration metadata or binding code for the property's real name and semantics before changing the application config — a stale property name is ignored without error.

`AGENTS.md` § Conventions — new bullet after the **Verify claims with commands** bullet:

> - **Align every clock that ends a login:** when a login dies after idle time, measure the idle interval and align every clock that expires the same login — the gateway reactive session timeout and the IdP's `ssoSessionIdleTimeout` — before changing config; compose runs the prod profile at the 30-minute default while dev sets 4h.

## Retro bookkeeping (same branch, same PR)

- Move both lessons from `## Standing lessons` to `## Materialized lessons`: `Status: materialized`, `implementation_ref` = `AGENTS.md` § Build & test prerequisites / § Conventions, counts unchanged (3, 2), all 11 source links marked `materialized`.
- Append `implemented 2026-12-12 · chore/retro-agents-md-lessons` to each lesson's `Meta` notes.
- Standing lessons is left with the `deferred` contract lesson and the two candidates (3 active slots).
- The branch itself records its own retro entry at branch end, per the ritual.

## Verification

- `npx prettier --check AGENTS.md docs/superpowers/retrospectives.md` is clean (markdown formatting only; no code or tests affected).
- Read back both files: lessons moved exactly once, every `#` source id resolves, no entry deleted.

## Remaining steps

Design approval → implementation plan → implement (doc edits + bookkeeping) → code/spec review → retro entry for this branch → PR.
