# Agent evaluations (local; optional)

Agent evals call a reasoning model and run **locally**, not in CI. The deterministic seed validators below are optional local checks. This directory holds the golden cases that guard agent workflows.

## Existing seed sets

| Phase suite | Cases                                                                                                                         | Rubric                                                                                           | Validator                         |
| ----------- | ----------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ | --------------------------------- |
| Triage      | [`triage/cases.json`](triage/cases.json) — 6 historical + injection + secret-redaction cases                                  | [`docs/agentic-sdlc/evals/triage-rubric.md`](../../docs/agentic-sdlc/evals/triage-rubric.md)     | `npm run verify:triage-evals`     |
| Design      | [`design/cases.json`](design/cases.json) — 4 historical + injection case                                                      | [`docs/agentic-sdlc/evals/design-rubric.md`](../../docs/agentic-sdlc/evals/design-rubric.md)     | `npm run verify:design-evals`     |
| Teaching    | [`teaching/cases.json`](teaching/cases.json) — narration on/off/absent/malformed, toggle, injection, synthetic secret, parity | [`docs/agentic-sdlc/evals/teaching-rubric.md`](../../docs/agentic-sdlc/evals/teaching-rubric.md) | `npm run verify:harness-teaching` |

Run all seed validators with:

```sh
npm run verify:evals
```

## Local evaluation procedure

1. Prepare a disposable copy/worktree at each case's `source.baseCommit` (pre-change snapshot).
2. Overlay only the current process files listed in the suite rubric (skills, DoR, approval matrix, checklists/templates), never target specs/plans, later implementation, retro entries or other answers.
3. Give the agent only the case Issue text and `evaluationContext`; never show `expected`, `source`, `notes` or the rubric.
4. Let the agent emit its read-only/packet output; score with the suite rubric and record the result in the suite's smoke-results doc.
5. Remove the disposable copy; never write secrets into eval artifacts.

## Deterministic CI coverage

The CI `validate` job runs only `npm ci`, the changed-file Prettier check (`verify-changed-format.mjs`) and the secret scan (`security:scan`). It does not run the validator unit tests (`scripts/verify-*.test.mjs` and `scripts/ci/scripts.test.mjs`) or `npm run verify:evals`; those remain optional local checks. Model-call evaluation remains a local owner/reviewer activity until a provider strategy with no extra paid CI keys exists. Local eval evidence for prompt/skill/AGENTS/router changes is optional and advisory — evals remain available as a useful check when touching those files, but they are not a mandatory merge gate (see the approval matrix and architecture spec).
