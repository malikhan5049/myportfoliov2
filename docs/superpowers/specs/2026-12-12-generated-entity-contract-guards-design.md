# Design: Rule for Guards on Generated-Entity Contracts

Date: 2026-12-12
Status: Awaiting approval — user selected approach A (2026-12-12)

## Intent

Record the deferred retro lesson `test-hand-written-contracts-against-generated-source` as an always-loaded rule, so a future change that hand-writes a list mirroring generator output is required to prove it against the generated source instead of a frozen copy.

## Lesson in scope

`test-hand-written-contracts-against-generated-source` — `deferred`, count 3/2, 4 source links, target `AGENTS.md` (repo root).
Statement: "Guard hand-written federation contracts with tests that compare them to generated entity definitions."

Out of scope: the three `candidate` lessons below threshold.

## What the repo already does (recon)

- `blog`, `store`, `orders` each have `src/main/webapp/app/landing/menu-links.spec.tsx` that reads the generated `entities/menu.tsx` with `fs.readFileSync` and asserts the hand-written links match the generated paths.
- `payments/src/main/webapp/app/landing/menu-links.tsx` derives its links from the generated `entities/menu.tsx?raw`; its spec also checks every link maps to a route in generated `entities/routes.tsx`.
- No test reads `.jhipster/*.json` or `.yo-rc.json` directly — none needs to.
- The gap is documentation only: the practice is unwritten, which is how the payments predecessor shipped a zero-entity guard that broke on the first generated entity.

## Goals / Non-goals / Anti-goals

- Goals: one written rule beside the existing generated-entity-test convention; lesson materialized with its evidence closed.
- Non-goals: changing app code or tests, extracting a shared parser, converting `blog`/`store`/`orders` to the payments derive pattern.
- Anti-goals: a rule that forbids legitimate empty contracts, or that demands tests against `.jhipster` JSON where the rendered `entities/menu.tsx` is the real contract.

## Approaches considered

- A: one `## Conventions` bullet after the "If a generated-entity test fails validation…" bullet. **Chosen (user-approved).**
- B: doc bullet plus a shared parser helper. Rejected — separate npm workspaces with no shared test package.
- C: doc bullet plus deriving links in `blog`/`store`/`orders`. Rejected — those already have passing drift guards; that is a separate consistency refactor.

## Design

`AGENTS.md` § Conventions — insert directly after the "If a generated-entity test fails validation, fix the test data — never the test architecture." bullet:

```markdown
- **Guard contracts on generated entities:** a hand-written list that mirrors what the entity generator produces — landing menu links, federation exposes, route lists — gets a test that derives its expected values from the generated source (`entities/menu.tsx`, `entities/routes.tsx`), never from a frozen copy of the generator's output. Prefer deriving the list itself, as the `payments` landing menu does, over maintaining it by hand.
```

## Retro bookkeeping (same branch, same PR)

- Move `test-hand-written-contracts-against-generated-source` to `## Materialized lessons`: `Status: materialized`, `implementation_ref` = `AGENTS.md` § Conventions, count stays 3, all four source links marked `materialized`, `Meta` gains `implemented 2026-12-12 · chore/retro-test-hand-written-contracts`.
- Standing lessons is left with the three candidates (3 active slots).

## Verification

- `npx prettier --check AGENTS.md docs/superpowers/retrospectives.md` clean.
- Read back: bullet sits under `## Conventions`; every `#` source id in the moved lesson resolves; no entry deleted.

## Remaining steps

Design approval → implementation plan → implement → review → branch-end retro entry → PR.
