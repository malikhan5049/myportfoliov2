<!--
Agentic SDLC pull request template. Link the Issue root, paste actual command output/evidence, and never include secrets or card data. Use "N/A — <reason>" where a check does not apply.
-->

## Summary

- **Issue root:** `Closes #<issue>` — DoR sign-off + `ready-for-agents` confirmed (or owner-present session intake recorded); merging this PR closes the issue (final PR of a multi-PR slice also includes `Closes #<slice>`).
- **Spec:** `<docs/superpowers/specs/... or N/A — light-task checklist linked>`
- **ADR:** `<docs/adr/NNNN-... or N/A — existing decision cited>`
- **Plan:** `<docs/superpowers/plans/... or N/A — light task>`
- **Affected apps/areas:** `<gateway | blog | store | orders | payments | mfg | cross-cutting / docs / infra>`

<!-- What changed and why, in a few bullets. -->

## Risk, scope and rollback

- **Change type:** `<light | non-trivial | risk-flagged/gated>`
- **Risk/security flags:** `<auth/identity | secrets/config/infra | database migration | module federation/UI | none identified>`
- **Out of scope / not changed:** `<...>`
- **Rollback / recovery:** `<revert commit / forward fix / data or migration implications / N/A>`

## Verification evidence (actual results required)

- **Targeted tests:** `<command>` → `<actual result>`
- **Backend suites for every touched backend app:** `npm run backend:unit:test --workspace <app>` → `<actual result / N/A — no backend app changed>`
- **Frontend tests/lint for changed areas:** `npm run webapp:test --workspace <app>` and/or app lint → `<actual result / N/A>`
- **Formatting:** `npx prettier --check <changed files>` → `<actual result>`
- **Whitespace:** `git diff --check` → `<clean / output>`
- **Repo validators:** `<npm run verify:issue-templates | verify:triage-evals | verify:design-evals | N/A — result>`
- **UI / e2e / manual smoke:** `<Cypress run, screenshots, Compose smoke evidence / N/A — reason>`

## Review, gates and retrospective

- [ ] Independent reviewer session used; producer ≠ grader; findings and fixes: `<summary / link>`
- [ ] Owner approvals recorded where required (DoR, design/ADR, migration apply, deploy/rollback, `AGENTS.md`/skills/router/evals, etc.): `<Issue/PR links>`
- [ ] Branch-end retrospective recorded via `plan-retrospectives`; entry/lesson links: `<docs/superpowers/retrospectives.md ... / N/A — no commits>`

## Guardrail checklist

- [ ] No direct push or merge to `main`; every change is on a feature branch and PR (owner merges).
- [ ] No edits to `reactive-mf.jdl` or regeneration of existing apps; new entities use the JHipster entity sub-generator only.
- [ ] No hand-edits to generated `*ResourceIT` tests to make them pass; no skipped/weakened tests, type-error suppression or rerun-to-green.
- [ ] No secrets, tokens, credentials, `.env` values or card data in code, tests, fixtures, prompts, logs or commits.
- [ ] Gated configuration/deploy/rollback actions were not performed without recorded owner approval (secrets/config/infra, DB migration apply, release/deploy, destructive deletes).
- [ ] Diff matches the Issue/spec/plan scope; no unrelated or stray files staged; out-of-scope files untouched.
- [ ] Every new UI string has an i18n key in all affected bundles; module-federation shared-import rules followed where applicable.
- [ ] No claim of success without the command output above.
