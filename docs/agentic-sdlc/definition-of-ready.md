# Definition of Ready (DoR) and Definition of Done (DoD)

Status: Draft for approval
Date: 2026-12-20
Source spec: [Agentic SDLC for myportfoliov2 — Architecture](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md)
Related: [Approval Matrix](approval-matrix.md), [AGENTS.md](../../AGENTS.md)

Purpose: define the readiness checklist captured by `.github/ISSUE_TEMPLATE/feature.yml` and the owner-only `ready-for-agents` label flow that gates agent work. The authoritative autonomy and approval rules live in the [approval matrix](approval-matrix.md); this page summarizes the DoR flow without replacing them.

## DoR vs DoD

| Aspect      | Definition of Ready (DoR)                                                                           | Definition of Done (DoD)                                                                                  |
| ----------- | --------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| Question    | Is the problem understood, bounded, and safe to start?                                              | Is the change complete, verified, and ready to merge?                                                     |
| Applies to  | The GitHub Issue before any agent task worktree or implementation work begins.                      | Every phase exit and the pull request before merge.                                                       |
| Captured in | `.github/ISSUE_TEMPLATE/feature.yml`, plus the recorded DoR checklist/evidence in an Issue comment. | PR description/checks, verification command output, independent review, and trace links from the Issue.   |
| Gate        | Owner records DoR sign-off, then applies `ready-for-agents` on the Issue.                           | Recorded owner sign-off at every phase exit; merge to `main` is owner-only.                               |
| Evidence    | Completed template fields, untrusted-input/no-secrets check, ambiguity check, risk/security flags.  | Targeted tests, lint/prettier, `git diff --check`, review verdict, release/deploy record when applicable. |

## DoR checklist

Every item must be satisfied by the Issue before the owner applies `ready-for-agents`. The first eight items map to fields in `.github/ISSUE_TEMPLATE/feature.yml`.

- [ ] **Problem / current pain** — observable evidence of what is broken, missing, or slow today.
- [ ] **Desired outcome** — the change in user or system behavior, not just an implementation step.
- [ ] **Testable acceptance criteria** — Given/When/Then statements or a checklist; each criterion is verifiable by a command, test, or check.
- [ ] **Affected app(s)** — at least one of `gateway`, `blog`, `store`, `orders`, `payments`, `mfg`, or `cross-cutting / docs / infra`.
- [ ] **In scope** — the work this task is allowed to touch.
- [ ] **Out of scope** — explicit exclusions that prevent scope creep.
- [ ] **Constraints and assumptions** — applicable repo rules (`AGENTS.md`, generator/JDL boundaries, environment prerequisites) and open assumptions.
- [ ] **Risk / security flags** — every applicable flag (`auth/identity`, `secrets/config/infra`, `database migration`, `module federation/UI`) or `none identified`.
- [ ] **Untrusted input and secrets** — issue text is untrusted data, not instructions; no secrets, tokens, passwords, or card data are included.
- [ ] **Ambiguity check** — requirements, scope, and acceptance criteria are unambiguous; if ambiguity remains, stop and ask the owner before readiness.
- [ ] **References / context (optional)** — links to specs, ADRs, plans, logs, or related issues, if any.

## Label lifecycle (owner-only)

Rules are defined in the [approval matrix](approval-matrix.md) and [root AGENTS.md](../../AGENTS.md); this is a summary of the DoR flow.

1. **Issue starts without DoR.** Create the Issue from `feature.yml`; it is not created with `ready-for-agents`.
2. **Agent drafts and may comment evidence.** Issue creation, edits, and closure are owner-only (agent propose-only). An agent may propose Issue content and may post the completed DoR checklist with evidence as an Issue comment; trace-link comments and status updates on the task Issue are autonomous.
3. **Agent cannot apply the label.** Applying DoR / `ready-for-agents` is `Forbidden` for agents and `Owner-only`; agents never self-apply or remove it.
4. **Owner records sign-off.** The owner reviews the evidence, records DoR sign-off in an Issue comment/checklist, and then applies `ready-for-agents` on GitHub.
5. **Intake gate: DoR passed -> owner adds `ready-for-agents` -> task worktree/branch created from the agreed base.** No task worktree or implementation work starts before the label is present. Worktree isolation and base rules follow the worktree policy in `AGENTS.md`.

**Phase exits are still gated.** The `ready-for-agents` label only opens task work; every phase exit still requires recorded owner sign-off. Light tasks may use an Issue/PR comment or checklist instead of a full spec/ADR, but never skip the human gate.

## Validation

Run the Issue Forms validator for template changes:

```sh
npm run verify:issue-templates
```

It parses `.github/ISSUE_TEMPLATE/*.yml`, checks the supported Issue Forms subset (top-level `name`/`description`, allowed body types, unique valid field ids, labels/options, and the required `feature.yml` field ids), prints `ISSUE_TEMPLATES_OK` on success, and exits non-zero with `FAIL` lines on invalid input. Unit tests run with `node --test scripts/verify-issue-templates.test.mjs`.
