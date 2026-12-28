# Testing, QA and CI gates

Status: Draft for approval
Date: 2026-12-21
Related: [CI workflow](../../.github/workflows/ci.yml), [PR template](../../.github/PULL_REQUEST_TEMPLATE.md), [Approval Matrix](approval-matrix.md), [Architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [AGENTS.md](../../AGENTS.md), [Evals](../../scripts/evals/README.md)

Purpose: describe the minimal active-development CI gate, Definition-of-Done expectations and flaky-test discipline. The approval matrix, `AGENTS.md` and app `AGENTS.md` files remain authoritative.

## Minimal CI on pull requests (`ci.yml`)

| Job                            | Trigger                             | What it does                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ------------------------------ | ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `scope`                        | Every PR                            | `scripts/ci/changed-scope.mjs` derives per-app targets with `backend`/`frontend` flags (`gateway`, `blog`, `store`, `orders`, `payments`, `mfg`). Ignores `*.md`, `<app>/src/main/resources/config/application-dev.yml`, docker/k8s and unknown infra. Root `package-lock.json` or dependency-changing root `package.json` selects all apps frontend-only. App `package.json` script-only changes select no targets. Backend flag for Java/test/resources/Gradle changes; frontend flag for `src/main/webapp`, `src/test/javascript` and frontend config files (`vite`/`vitest`/`cypress`/`module-federation` configs, `tsconfig`, `tsconfig.vitest`, `postcss` configs). |
| `validate`                     | Every PR                            | `npm ci`; changed-file Prettier check (`verify-changed-format.mjs`, excluding append-only retro logs); `npm run test:sdlc`; CI script tests (`node --test scripts/ci/scripts.test.mjs`); PR closing guard (`verify-pr-closing.mjs`, ignores keywords/references inside backticks or fenced code as GitHub does, `parseClosingIssues`/`parseReferencedIssues`/`parseNonClosingRefs` strip code formatting; fails when the PR references an open issue without a plain-text closing keyword unless marked Refs #N); secret scan (`security:scan`) on changed files. No `npm audit`, validator tests or `verify:evals`.                                                      |
| `test` (matrix per target app) | Only when `scope` finds app changes | Runs in parallel per target app. If backend: `npm run backend:unit:test --workspace <app>` (Gradle unit tests only, no Docker). If frontend: `npm run webapp:test --workspace <app>`, then `npm run build --workspace <app>`.                                                                                                                                                                                                                                                                                                                                                                                                                                             |

- Workflow uses only `pull_request` (types `opened`, `synchronize`, `reopened`, `edited`, `ready_for_review` so PR description edits re-run the closing guard), `permissions: contents: read`, `issues: read`, `pull-requests: read`, pinned action commit SHAs, npm/Gradle caches and no repository secrets or LLM calls. Fork PRs receive no secrets.
- Commands call existing root/app scripts; test/lint/build logic is not reimplemented in YAML.
- **Deferred non-essential gates:** Sonar wiring, CodeQL, e2e in PRs, scheduled/nightly jobs, SBOM/provenance, `npm audit`, validator tests and Dependabot enablement. Add them only with explicit owner approval; when value outweighs cost.
- **Formatting scope:** changed files are checked for supported extensions; `docs/superpowers/retrospectives.md`/`retrospectives-archive.md` are excluded because historical entries are immutable and must not be reformatted. Root `AGENTS.md` formatting debt is not opportunistically fixed.

## Definition of Done enforcement

- The PR template records a concise summary, affected areas, actual verification output and any risks. Issue/spec/plan links and risk/rollback notes are optional when useful.
- A change is ready when targeted tests for changed behavior pass and the lightweight CI checks are green; failures are not bypassed by skipping tests, suppressing type errors or rerun-to-green.
- Branch protection/required checks are configured in GitHub repository settings by the owner (not repo files). The workflow surfaces checks; owner merge approval remains required.
- Agent evals run outside CI and are optional local/reviewer checks. When touching skills/prompts/`AGENTS.md`/router/evals, they are available to gather advisory evidence, not a mandatory merge gate.

## Flaky-test and failure protocol

1. **Never rerun-to-green as closure.** Capture the failure output/saved log; record the failing test and command in the PR/task notes.
2. **Reproduce and classify:** run the targeted class/test; if related to a touched app, investigate root cause with systematic debugging. If an untouched app fails at branch end, diff/fetch against the base to determine whether it is pre-existing; report it rather than silently fixing unrelated code.
3. **Fix at the right layer:** fix product code or our own test fixtures/cleanup; never edit generated `*ResourceIT` to make it pass, never skip/ignore without recorded owner approval.
4. **Shared resources:** tests that share Docker Testcontainers/data must clean or derive seeded allowlists; use unique data or isolated cleanup to avoid order dependence.
5. **Document evidence:** PR description lists the failure, classification (caused / pre-existing / flake), root cause and fix/verification command. A flaky test that cannot be fixed immediately is escalated to the owner; it is not hidden.

## Local verification commands

- Targeted backend test: `./gradlew test --tests "<FullyQualifiedTestName>"` in the app directory, or `npm run backend:unit:test --workspace <app>` for the app's unit tests.
- Targeted frontend test: `npx vitest run <spec path>` in the app directory, or `npm run webapp:test --workspace <app>` for the app's webapp tests.
- Integration tests (optional; requires Docker): `npm run backend:integration:test --workspace <app>` (Testcontainers).
- E2E (optional): `npm run ci:e2e:prepare`, `npm run ci:e2e:run`, `npm run ci:e2e:teardown`.
- Build: `npm run build --workspace <app>`.
- Formatting/diff: `npx prettier --check <changed files>` and `git diff --check`.
- Security: `npm run security:scan` (secrets; optional `-- <base> <head>` for changed files).
- Optional local checks: `npm run verify:evals`, `npm run verify:triage-evals`, `npm run verify:design-evals`, `npm run verify:harness-teaching`, `npm run verify:issue-templates`, `node --test scripts/ci/scripts.test.mjs`.
