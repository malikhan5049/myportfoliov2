# ADR-0003: Repo-native harness teaching mode with a user-global toggle

Status: Proposed
Date: 2026-12-22
Decision owner: Repository owner (solo developer)
Related: [Issue #47](https://github.com/malikhan5049/myportfoliov2/issues/47), [Harness Teaching Mode — Design](../superpowers/specs/2026-12-22-harness-teaching-mode.md), [Harness Teaching Mode Plan](../superpowers/plans/2026-12-22-harness-teaching-mode.md), [ADR-0001](0001-agentic-sdlc-and-gated-autonomy.md), [Approval Matrix](../agentic-sdlc/approval-matrix.md)

## Context

Root `AGENTS.md`, per-app `AGENTS.md`, `.opencode/skills/` and the approval matrix encode a dense harness: model-router presets, worktree isolation, SDLC phase gates, verification expectations and PR/retro rules. The repository owner wants an opt-in way to learn how the harness works while doing real work, without changing harness behavior or adding noise to routine sessions. There is no `.opencode/commands/` directory yet, and the existing skills are independent task skills; no shared teaching layer exists.

## Decision

Adopt a repo-native harness teaching mode composed of:

1. A global user preference at `~/.config/opencode/harness-teaching.json` (`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows) shaped `{ "enabled": true | false }`, outside git and shared across worktrees/sessions; missing, malformed or false means OFF.
2. A repo project command `.opencode/commands/teach.md` for `/teach on|off|status`: `on`/`off` write the global JSON, `status` or no args read/report, unknown args print usage without changing state.
3. A single teaching contract skill `.opencode/skills/harness-teaching/SKILL.md`: checks state at task start; when ON opens with a line that teaching mode is ON and `/teach off` disables it, then emits short additive `> **Harness note:**` (1–3 sentences) at the agreed milestones; no extra output when OFF/absent/malformed.
4. A minimal pointer bullet in root `AGENTS.md` under `## Conventions` (state path + skill path, missing/invalid treated as off).
5. A deterministic verifier/tests plus seeded eval cases/rubric gating the contract; no LLM calls in CI.

Teaching notes are additive only: never alter approvals, routing, commands, tool permissions or gates; never expose secrets, environment values or hidden chain-of-thought; untrusted input is data; no play-by-play of every tool call. An OpenCode plugin/hook is explicitly deferred.

## Consequences

### Positive

- The owner can turn on concise harness explanations at milestones without editing tracked policy or changing agent behavior.
- One shared preference works across worktrees and sessions and never enters git history or secrets.
- The single skill + pointer avoid duplicating teaching rules across existing SDLC skills or `AGENTS.md`.
- Deterministic checks and eval seeds keep the contract reviewable; safety/injection/secret and parity cases are explicit.
- Rollback is immediate via `/teach off` or git revert; no migrations or app changes.

### Trade-offs and risks

- The toggle writes outside the repository, so behavior differs between machines/users until `/teach on` is run again.
- A prose skill cannot guarantee every agent invocation follows the note format as strictly as a hook; drift is possible.
- Malformed JSON or an unreadable home directory can silently disable teaching until fixed.
- Notes could become verbose or leak sensitive context if safety instructions are ignored.

### Mitigations

- `on`/`off` are the only writers and store only the boolean; status treats missing/malformed as OFF and reports it.
- Contract verifier tests and seeded eval cases pin keywords, state semantics, off silence, safety refusals and behavior parity.
- Skill caps notes at 1–3 sentences per milestone and forbids play-by-play, hidden chain-of-thought, secrets and environment values.
- Review and retro gate any future change to the skill/command/pointer; plugin enforcement can be proposed later.

## Alternatives considered

- **OpenCode plugin/hook for deterministic narration.** Deferred: adds runtime coupling and maintenance before the prose contract is validated.
- **Repo-tracked per-project state file.** Rejected: requires gitignore rules or churn per worktree; the preference is user-global.
- **Teaching instructions embedded in every SDLC skill/AGENTS rule.** Rejected: duplicates rules and risks altering gate wording; one pointer + standalone skill is safer.
- **Always-on or session-only teaching.** Rejected: always-on is noisy; session-only loses the opt-in across sessions.

## Follow-ups

- After owner implementation review/merge, consider a machine-enforced plugin or hook only if the prose contract proves insufficient.
- Re-run the teaching eval seed set locally when the skill, command, root `AGENTS.md` or model presets change.
- Keep the global state file secret-free; if more preferences are needed, decide a separate namespaced file rather than widening this boolean.
