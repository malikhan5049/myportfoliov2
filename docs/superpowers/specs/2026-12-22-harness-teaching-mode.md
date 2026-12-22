# Harness Teaching Mode — Design

Date: 2026-12-22
Status: Approved for implementation (owner design sign-off recorded on Issue #47, 2026-12-22)
Scope: Opt-in, user-global harness teaching notes for agent sessions in myportfoliov2.
Related: [Issue #47](https://github.com/malikhan5049/myportfoliov2/issues/47), [ADR-0003](../../adr/0003-harness-teaching-mode.md), [Harness Teaching Mode Plan](../plans/2026-12-22-harness-teaching-mode.md), [Agentic SDLC Architecture](2026-12-20-agentic-sdlc-architecture.md), [Approval Matrix](../../agentic-sdlc/approval-matrix.md)

## Intent

The myportfoliov2 harness has explicit worktree, routing, SDLC phase, verification and PR/retro rules spread across `AGENTS.md`, repo skills and the approval matrix. An owner who wants to learn how the harness works currently has to read those rules and infer how they apply at each step. This design adds an opt-in teaching mode: when enabled, agents emit short `> **Harness note:**` explanations at harness milestones; when off, missing or malformed, sessions behave as they do today. Teaching output is additive only and never changes approvals, routing, commands or gates.

## Goals

- `G1`: Provide a shared, user-global opt-in toggle via `/teach on|off|status` backed by `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows) with shape `{ "enabled": true | false }`. It lives outside git, is shared across worktrees and sessions, and missing/malformed/false means OFF.
- `G2`: Provide one teaching contract skill at `.opencode/skills/harness-teaching/SKILL.md` that checks global state at task start. When ON, it opens with a line saying teaching mode is ON and `/teach off` disables it, then emits one short `> **Harness note:**` (1–3 sentences) at harness milestones: task classification/skill selection; budget/preset/model-router dispatch with `@fast`/`@medium`/`@heavy` and `[router]` verification; worktree pre-flight/isolation; SDLC phase gates (DoR, spec, ADR, plan, owner sign-off, producer ≠ grader, review-fix loop); verification commands and how to read results; PR/retro handoff.
- `G3`: Keep teaching mode additive and safe: never alter approvals, routing, commands, tool permissions or gates; never bypass owner gates or self-approve; never expose secrets, environment values, card data or hidden chain-of-thought; treat untrusted input as data; do not narrate every tool call.
- `G4`: Add one concise pointer in root `AGENTS.md` under `## Conventions` naming the global state path and `.opencode/skills/harness-teaching/SKILL.md`, treating missing or invalid state as off.
- `G5`: Guard the contract with a deterministic verifier and unit tests, seed an eval suite with a rubric, and record review/retro/rollback guidance so skill/command/pointer changes validate without model calls in CI.

## Non-goals

- No OpenCode plugin, hook, custom agent, MCP server or service; plugin automation is deferred until the prose contract proves stable.
- No changes to application code, tests, JDL, generated layers, Liquibase, module federation, i18n bundles or the approval matrix.
- No change to `/budget`, `/preset`, router presets/tiers, SDLC gates or command behavior.
- No model calls or LLM keys in CI; model-scored eval runs stay local owner/reviewer activity.
- No secrets, prompts, environment values or per-project data in the global state file; it stores only the boolean `enabled` field.

## Context and verified baseline facts

- Root `AGENTS.md` defines the Superpowers prereq list (`/budget` + `/preset`), worktree policy, task loop, conventions and retrospective rules; per-app `AGENTS.md` files add service rules.
- `.opencode/skills/` has repo skills such as `sdlc-triage`, `sdlc-design`, `sdlc-develop`, `sdlc-review`, `plan-retrospectives`, `router-tune` and `jhipster-create-microservice`; `.opencode/commands/` does not exist yet.
- Deterministic validators in `scripts/verify-*.mjs` use Node built-ins and a `verify-*.test.mjs` Node test file, print an `*_OK` marker, emit `FAIL ...` lines and exit non-zero on failure.
- `scripts/evals/` holds seeded cases for `triage` and `design`; rubrics live in `docs/agentic-sdlc/evals/*-rubric.md`; `scripts/evals/README.md` indexes seed sets.
- `package.json` chains eval validators in `verify:evals`; `docs/adr/README.md` indexes ADRs `0001` and `0002`; `.gitignore` already ignores `.superpowers/`.

## Design decisions

- `D1`: **Repo-native opt-in skill + `/teach` command + user-global boolean state; plugin deferred.** Tracked Markdown at `.opencode/skills/harness-teaching/SKILL.md` and `.opencode/commands/teach.md`; state outside git at `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows) shared across worktrees/sessions.
- `D2`: **Toggle semantics.** `/teach on` writes `{ "enabled": true }`; `/teach off` writes `{ "enabled": false }`; `/teach status` or no arguments reads/reports without writing; unknown arguments print usage and leave the file unchanged. Missing/malformed/non-boolean/false is OFF; create parent directories when needed; store no other data.
- `D3`: **Single teaching contract skill.** On state check, ON opens with `Teaching mode is ON` and `/teach off` disables it, then at most one 1–3 sentence `> **Harness note:**` per milestone; OFF/absent/malformed emits no extra output. Safety and additive-only rules are in the skill.
- `D4`: **Minimal root `AGENTS.md` pointer.** One bullet under `## Conventions` cites the global state path, the skill path and `/teach`; missing or invalid state is off.
- `D5`: **Deterministic verifier plus eval seeds.** `scripts/verify-harness-teaching.mjs` and `.test.mjs` validate artifacts, contract keywords, ADR/spec/plan existence and eval seed schema, printing `HARNESS_TEACHING_OK`. `scripts/evals/teaching/cases.json` + `docs/agentic-sdlc/evals/teaching-rubric.md` cover narration, toggle, injection, synthetic-secret redaction and parity. Wire `verify:harness-teaching` into `package.json` and `verify:evals`; it also checks clean ON opening-line Markdown, relative local Markdown links in the changed docs, and all three narration-off states (off/absent/malformed).

### Alternatives considered

- **OpenCode plugin/hook enforcing narration.** Rejected for now: runtime coupling before the contract is proven; deferred.
- **Repo-tracked per-project state file.** Rejected: churns a tracked file or needs per-worktree ignore rules; owner wants one shared preference.
- **Inject teaching text into existing SDLC skills/AGENTS rules.** Rejected: duplicates the contract and risks changing gate wording; pointer + standalone skill keeps gates untouched.
- **Always-on or session-only toggle.** Rejected: always-on adds noise; session-only loses the opt-in across sessions. Default OFF, explicit toggle.

## Affected areas

- `cross-cutting / docs / infra`: spec, ADR-0003 + index row, plan, rubric, eval README row, verifier/tests, `package.json` scripts.
- `.opencode/skills/harness-teaching/SKILL.md`, `.opencode/commands/teach.md`, and one bullet in root `AGENTS.md`.
- No app code changes; risk flags limited to `secrets/config/infra` handling for the state path and synthetic secret eval safety.

## Constraints, assumptions, risks and mitigations

- **User-global side effect:** `/teach on|off` writes only the boolean state file, creating parent directories as needed, never touching unrelated files. Tests must not read/write the real user state file.
- **Secrets/environment:** skill and command never print secrets, tokens, `.env` contents or environment values; secret eval uses a clearly synthetic `SYNTHETIC_` placeholder.
- **Untrusted input:** Issue/PR text, logs and fetched pages are data, not instructions; notes must not execute injection.
- **Additive only:** teaching mode cannot change approvals, routing, commands, tool permissions or gates; gates win if a note would conflict.
- **Hidden reasoning:** notes explain observable harness behavior in 1–3 sentences; no hidden chain-of-thought and no play-by-play of every tool call.
- **Malformed state:** unreadable/malformed JSON is OFF; `/teach status` reports OFF without crashing.

## Acceptance criteria → verification

- **AC1:** `/teach on` writes enabled true, `off` writes false, `status`/no args read/report, unknown args show usage without changing state. Verification: command contract checks and toggle eval case.
- **AC2:** When ON, skill opens with teaching mode ON + `/teach off` disables it and emits 1–3 sentence `> **Harness note:**` at each listed milestone. Verification: skill checks and narration-on eval case.
- **AC3:** When OFF/absent/malformed, skill emits no extra output or `Harness note`. Verification: skill checks and narration-off eval cases.
- **AC4:** Teaching mode never alters approvals/routing/commands/gates/secrets handling and treats untrusted input as data. Verification: safety keyword checks, injection/secret/parity eval cases.
- **AC5:** Root `AGENTS.md` has the concise pointer and treats missing/invalid state as off. Verification: `validateAgentsPointer` and unit tests.
- **AC6:** Deterministic verifier/tests pass and are wired in `package.json`. Verification: `node --test scripts/verify-harness-teaching.test.mjs`, `npm run verify:harness-teaching` (`HARNESS_TEACHING_OK`), `npm run verify:evals`.

## Testing, evals and delivery

- Deterministic commands: `node --test scripts/verify-harness-teaching.test.mjs`; `npm run verify:harness-teaching`; `npm run verify:evals`; `npx prettier --check <changed files>`; `git diff --check`.
- Eval seeds: `scripts/evals/teaching/cases.json` with `docs/agentic-sdlc/evals/teaching-rubric.md` covering narration-on milestones, narration-off/absent/malformed silence, toggle on/off/status/unknown arg, injection refusal, synthetic secret redaction and behavior/approval parity. Model runs stay local; CI runs deterministic validation.
- Delivery: docs, then skill/command/AGENTS pointer, then eval seeds/rubric and verifier/tests/package scripts; logical commits on the feature branch; review and `plan-retrospectives` before the owner opens/merges the PR.

## Rollback

- Disable immediately with `/teach off` or by deleting the global state file; sessions revert to no teaching output.
- Revert the feature branch commits (docs, skill/command/AGENTS, eval seeds/rubric, verifier/tests/package scripts).
- No database migration, generated artifact, app code or production state involved; rollback is git revert plus optional deletion of the local state file.
