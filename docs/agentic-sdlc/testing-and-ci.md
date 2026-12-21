# Testing, QA and CI gates

Status: Draft for approval
Date: 2026-12-21
Related: [CI workflow](../../.github/workflows/ci.yml), [PR template](../../.github/PULL_REQUEST_TEMPLATE.md), [Approval Matrix](approval-matrix.md), [Architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [AGENTS.md](../../AGENTS.md), [Evals](../../scripts/evals/README.md)

Purpose: describe the minimal active-development CI gate, Definition-of-Done enforcement and flaky-test discipline. The approval matrix, `AGENTS.md` and app `AGENTS.md` files remain authoritative.

## Minimal CI on pull requests (`ci.yml`)

| Job                              | Trigger                             | What it does                                                                                                                                                                                                                                   |
| -------------------------------- | ----------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `scope`                          | Every PR                            | `scripts/ci/changed-scope.mjs` derives affected app workspaces from the PR diff (`gateway`, `blog`, `store`, `orders`, `payments`, `mfg`); root `package.json`/`package-lock.json` select all apps; docs/CI-only changes select none.          |
| `validate`                       | Every PR                            | `npm ci`; changed-file Prettier check (`verify-changed-format.mjs`, excluding append-only retro logs); secret scan (`security:scan`) on changed files; `npm audit --omit=dev --audit-level=critical`; validator tests; `npm run verify:evals`. |
| `test` (matrix per affected app) | Only when `scope` finds app changes | `npm ci`; whole backend unit + integration suite (`npm run backend:unit:test --workspace <app>`, Docker/Testcontainers); webapp tests (`npm run webapp:test --workspace <app>`); app build (`npm run build --workspace <app>`).                |

- Workflow uses only `pull_request`, `permissions: contents: read`, pinned action commit SHAs, npm/Gradle caches and no repository secrets or LLM calls. Fork PRs receive no secrets.
- Commands call existing root/app scripts; test/lint/build logic is not reimplemented in YAML.
- **Deferred non-essential gates:** Sonar wiring, CodeQL, e2e in PRs, scheduled/nightly jobs, SBOM/provenance, and Dependabot enablement (all entries remain disabled by owner decision). Add them only with explicit owner approval; when value outweighs cost.
- **Formatting scope:** changed files are checked for supported extensions; `docs/superpowers/retrospectives.md`/`retrospectives-archive.md` are excluded because historical entries are immutable and must not be reformatted. Root `AGENTS.md` formatting debt is not opportunistically fixed.

## Definition of Done enforcement

- The PR template requires Issue/spec/ADR/plan links, risk/rollback, actual command output, independent review and owner gates.
- Branches are ready only when the touched backend app's whole suite, changed frontend tests/lint, build, targeted format, `git diff --check`, validator tests and relevant local evals pass; failures are not bypassed by skipping tests, suppressing type errors or rerun-to-green.
- Branch protection/required checks are configured in GitHub repository settings by the owner (not repo files). The workflow surfaces checks; owner merge approval remains required.
- Local agent evals run outside CI; changes to prompts/skills/`AGENTS.md`/router/evals must attach local eval evidence and meet the owner-approved threshold.

## Flaky-test and failure protocol

1. **Never rerun-to-green as closure.** Capture the failure output/saved log; record the failing test and command in the PR/task ledger.
2. **Reproduce and classify:** run the targeted class/test; if related to a touched app, investigate root cause with systematic debugging. If an untouched app fails at branch end, diff/fetch against the base to determine whether it is pre-existing; report it rather than silently fixing unrelated code.
3. **Fix at the right layer:** fix product code or our own test fixtures/cleanup; never edit generated `*ResourceIT` to make it pass, never skip/ignore without recorded owner approval.
4. **Shared resources:** tests that share Docker Testcontainers/data must clean or derive seeded allowlists; use unique data or isolated cleanup to avoid order dependence.
5. **Document evidence:** PR description lists the failure, classification (caused / pre-existing / flake), root cause and fix/verification command. A flaky test that cannot be fixed immediately is escalated to the owner; it is not hidden.

## Local verification commands

- Backend whole app: `npm run backend:unit:test --workspace <app>` (Docker running for Testcontainers).
- Frontend: `npm run webapp:test --workspace <app>` and app lint script.
- Build: `npm run build --workspace <app>`.
- Formatting/diff: `npx prettier --check <changed files>` and `git diff --check`.
- Validators/tests: `npm run verify:evals`, `npm run verify:issue-templates`, `node --test scripts/ci/scripts.test.mjs`.
- Security: `npm run security:scan` (secrets; optional `-- <base> <head>` for changed files) and `npm audit --omit=dev --audit-level=critical`.
