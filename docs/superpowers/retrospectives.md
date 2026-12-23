# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### place-a-rule-where-its-topic-lives

- **Statement:** Place a new rule beside the existing text that already teaches the same topic, instead of starting a new section or repeating the fact.
- **Count:** 4 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · agents-md-retro-lessons · Went well · `#6ad34f` (open) · 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Continue · `#92f495` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#893ba0` (open) · 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Went well · `#dd8621` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the retro-lesson materialization: the property rule joined the Boot 4.1 paragraph while the login rule became a Conventions bullet, keeping one topic in one place; matched again at the 2026-12-12 generated-entity-contract-guards analysis, where the contract-guard rule sat beside the generated-entity-test bullet it extends; matched again at the 2026-12-13 mfg-foundation analysis, where each generator trap joined the existing generator gotchas rather than opening a new section; matched at the 2026-12-22 docs-harness-teaching-mode analysis, where the one-line AGENTS pointer joined existing Conventions bullets and the teaching contract stayed in one skill; queued 2026-12-12 · chore/retro-test-hand-written-contracts · deferred 2026-12-12 · dequeued without implementation · links: 4 open, 0 materialized

### trace-no-op-ui-settings-to-compiled-styles

- **Statement:** Trace a no-op UI setting through state, rendered classes, and compiled styles before editing.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Went well · `#c575b7` (open) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Stop · `#f562e0` (open) · 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle · Went well · `#36c452` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-03 orders-microservice analysis under the five-active-slot cap (count 1 tie, earliest first_seen); revived at the 2026-12-21 fix/mfg-khobar-nearby-toggle analysis where a dead Cards/Map toggle was traced through state, render guard, CSS and Khobar seed data before editing; ready 2026-12-21 · fix/mfg-khobar-nearby-toggle; deferred 2026-12-21 · owner decision at the fix/mfg-khobar-nearby-toggle branch-end batch, re-listed at the next branch end · links: 3 open, 0 materialized

### write-the-convention-with-the-practice

- **Statement:** When a change establishes a cross-app convention, write it into the repo guidance in that change instead of leaving it in one app's code.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Stop · `#194bd2` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#34968d` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the contract-guard materialization: `payments` followed the derive-from-generated-source practice for a full task before the rule was written, and the earlier zero-entity guard had already broken on the first generated entity; matched at the 2026-12-13 mfg-foundation analysis, where the JDL and ar-ly rules were written into `mfg/AGENTS.md` inside the change that established them; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end · links: 2 open, 0 materialized

### evaluate-historical-requirements-at-pre-change-snapshot

- **Statement:** When evaluating an agent against a historical requirement, run it from a pre-change snapshot with only current process inputs overlaid, never against the current tree.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root) — agent-evaluation rule
- **Sources:** 2026-12-20 · Plan 16 · docs-agentic-sdlc-module-1 · Continue · `#ee350e` (open) · 2026-12-20 · Plan 16 · docs-agentic-sdlc-module-1 · Stop · `#9834ba` (open) · 2026-12-20 · Plan 17 · docs-agentic-sdlc-module-2 · Went well · `#c8f463` (open)
- **Meta:** first_seen 2026-12-20 · implementation_ref — · notes new from the Module 1 triage eval: the first smoke ran against today's tree and saw already-implemented gateway status and an existing AGENTS rule; further snapshots still contained feature commits, so four case base commits were corrected; the rubric now requires a pre-change snapshot with only the four process inputs overlaid and treats contaminated runs as invalid; matched at the 2026-12-20 docs-agentic-sdlc-module-2 design eval, where all five cases used clean pre-change snapshots with six process files overlaid and no hard fails; ready 2026-12-20 · docs-agentic-sdlc-module-2; deferred 2026-12-21 · owner decision at the PR #44 retro batch, re-listed at the next branch end · links: 3 open, 0 materialized

### verify-document-contracts-structurally

- **Statement:** Verify a document contract's inline code, relative links and state variants with deterministic tests instead of substring checks alone.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Continue · `#c44a9e` (open) · 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Stop · `#3701d5` (open)
- **Meta:** first_seen 2026-12-22 · implementation_ref — · notes new from the harness teaching mode branch: independent review caught a malformed escaped-backtick opening line and broken relative links in the skill/spec/rubric even though the substring verifier passed; the verifier gained structural link and inline-code tests · links: 2 open, 0 materialized

## Materialized lessons

### create-branch-before-first-write

- **Statement:** Create the branch, and the worktree when isolation helps, before the first write of a task.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing session-isolation rule
- **Sources:** 2026-11-29 · Plan 2 · Went well · `#c8e589` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Git & PR workflow — Session isolation · notes mapped to an existing rule; no new implementation needed · links: 0 open, 1 materialized

### never-edit-main-directly

- **Statement:** Never change files on `main`; go through a feature branch and pull request, even for small docs edits.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing branch/PR rule
- **Sources:** 2026-11-29 · Plan 1 · Stop · `#8bb733` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Git & PR workflow — branch/PR rule · notes mapped to an existing rule; no new implementation needed · links: 0 open, 1 materialized

### task-loop-then-branch-verification

- **Statement:** Run each task through implement, review, and fix loops, then verify the whole branch before integrating it.
- **Count:** 3 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 4 · Went well · `#ad1891` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Went well · `#865498` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Continue · `#3823ca` (materialized)
- **Meta:** first_seen 2026-11-30 · implementation_ref `AGENTS.md` § Git & PR workflow — Task loop before integration · notes implemented in this change · links: 0 open, 3 materialized

### verify-claims-with-command-checks

- **Statement:** Check a document's key factual claims against a command run before publishing them.
- **Count:** 9 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Went well · `#090ca6` (materialized) · 2026-11-29 · Plan 3 · Went well · `#a9874a` (materialized) · 2026-11-29 · Plan 3 · Stop · `#48ad7b` (materialized) · 2026-11-30 · Plan 4 · Continue · `#6bcba5` (materialized) · 2026-11-30 · Plan Ad-hoc · Went well · `#672b7b` (materialized) · 2026-11-30 · Plan Ad-hoc · Continue · `#377668` (materialized) · 2026-11-30 · Plan Ad-hoc · Stop · `#d9df35` (materialized) · 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Stop · `#f806e8` (materialized) · 2026-11-30 · Plan 5 · gateway-app-card-restyle · Went well · `#9e4832` (materialized) · 2026-11-30 · Plan 5 · gateway-app-card-restyle · Continue · `#f52b7e` (materialized) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Continue · `#e6aee3` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Went well · `#b9f797` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Continue · `#a8ea94` (materialized) · 2026-11-30 · Plan 6 · admin-app-form-dropdowns · Stop · `#05f7ae` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Went well · `#98d779` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Went well · `#67d8f9` (materialized) · 2026-11-30 · Plan 7 · app-card-cover-upload · Continue · `#1c455e` (materialized)
- **Meta:** first_seen 2026-11-29 · implementation_ref `AGENTS.md` § Conventions — Verify claims with commands · notes implemented in this change; backfilled from the pre-pipeline entry · links: 0 open, 17 materialized

### identify-compose-source-from-container-labels

- **Statement:** Identify a running stack's compose file from the container's config-files label before editing compose files.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Went well · `#92a5df` (materialized) · 2026-12-02 · Ad-hoc · keycloak-persist-data · Continue · `#a015c0` (materialized) · 2026-12-02 · Ad-hoc · keycloak-persist-data · Stop · `#3ba32a` (materialized) · 2026-12-05 · Ad-hoc · dev-session-timeout · Went well · `#389414` (materialized)
- **Meta:** first_seen 2026-12-02 · implementation_ref `AGENTS.md` § Commands — compose source from container labels · notes implemented in this change; revived at the dev-session-timeout analysis · links: 0 open, 4 materialized

### confirm-compose-published-ports-before-diagnosing

- **Statement:** Check which host ports compose publishes before treating an unreachable service port as a bug.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `docker-compose/README-DOCKER-COMPOSE.md` — Configured Docker services
- **Sources:** 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Continue · `#31801f` (materialized)
- **Meta:** first_seen 2026-12-07 · implementation_ref `docker-compose/README-DOCKER-COMPOSE.md` § Configured Docker services · notes implemented in this change; the README now records that only the gateway publishes a port · links: 0 open, 1 materialized

### check-framework-config-metadata-before-property-changes

- **Statement:** Check the framework's configuration metadata or binding code for the property semantics when an env override behaves unexpectedly, before changing the application config.
- **Count:** 3 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — rule added in § Build & test prerequisites
- **Sources:** 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Went well · `#b833d8` (materialized) · 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Continue · `#92fac5` (materialized) · 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Stop · `#473185` (materialized) · 2026-12-09 · Ad-hoc · expired-session-redirect-host · Went well · `#4c491a` (materialized) · 2026-12-12 · Plan 10 · site-footer · Went well · `#956d47` (materialized) · 2026-12-12 · Plan 10 · site-footer · Continue · `#185a20` (materialized) · 2026-12-12 · Plan 10 · site-footer · Stop · `#7f46bc` (materialized)
- **Meta:** first_seen 2026-12-07 · implementation_ref `AGENTS.md` § Build & test prerequisites · notes Spring Boot 4.1 moved `spring.data.mongodb.*` to `spring.mongodb.*`; the compose env var was the outdated side, so the config edit was reverted after reading the metadata. Matched again at the 2026-12-09 expired-session-redirect-host analysis, where the Spring Boot 4.1.1 mapper bytecode proved an explicit provider URI overrides the discovered one; matched again at the 2026-12-12 site-footer analysis, where Spring Security 7.1's default refresh handler replaced the app's role mapping and rotated the WebSession; queued 2026-12-12 · fix/docker-compose-runtime · implemented 2026-12-12 · chore/retro-agents-md-lessons · links: 0 open, 7 materialized

### align-every-expiry-clock-that-ends-the-login

- **Statement:** When a login dies after idle time, measure the idle interval and align every expiry clock (gateway session timeout and IdP SSO idle) that ends the same login before changing config.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — rule added in § Conventions
- **Sources:** 2026-12-05 · Ad-hoc · dev-session-timeout · Went well · `#7ad921` (materialized) · 2026-12-05 · Ad-hoc · dev-session-timeout · Continue · `#1d2e7f` (materialized) · 2026-12-05 · Ad-hoc · dev-session-timeout · Stop · `#48e648` (materialized) · 2026-12-09 · Ad-hoc · expired-session-redirect-host · Continue · `#7f837f` (materialized)
- **Meta:** first_seen 2026-12-05 · implementation_ref `AGENTS.md` § Conventions · notes matched at the 2026-12-09 expired-session-redirect-host analysis: the compose stack runs the prod profile at the 30-minute default while dev sets 4h; queued 2026-12-12 · fix/docker-compose-runtime · implemented 2026-12-12 · chore/retro-agents-md-lessons · links: 0 open, 4 materialized

### test-hand-written-contracts-against-generated-source

- **Statement:** Guard hand-written federation contracts with tests that compare them to generated entity definitions.
- **Count:** 3 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — rule added in § Conventions
- **Sources:** 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Continue · `#97048b` (materialized) · 2026-12-06 · Ad-hoc · payments-entity-skill-validation · Stop · `#010a46` (materialized) · 2026-12-06 · Ad-hoc · payments-entity-skill-validation · Went well · `#1a08cf` (materialized) · 2026-12-06 · Ad-hoc · payments-landing-menu-drift · Continue · `#486cd1` (materialized)
- **Meta:** first_seen 2026-11-30 · implementation_ref `AGENTS.md` § Conventions · notes revived at the 2026-12-06 payments-entity-skill-validation analysis; the payments landing guard asserted zero entity routes, so the first generated entity broke it; the payments-landing-menu-drift change implemented the derive-from-generated-source practice in `payments/` but the repo-wide rule is still unwritten · implemented 2026-12-12 · chore/retro-test-hand-written-contracts · links: 0 open, 4 materialized

### fix-generated-test-failures-outside-generated-files

- **Statement:** Fix a failing generated test in our own fixtures or assertions instead of editing the generated `*ResourceIT` to pass.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing generated-entity test rule
- **Sources:** 2026-12-14 · Plan 12 · mfg-offer-pipeline · Stop · `#b0fedd` (materialized)
- **Meta:** first_seen 2026-12-14 · implementation_ref `AGENTS.md` § Conventions — "If a generated-entity test fails validation, fix the test data — never the test architecture." · notes mapped to that existing rule; the branch's edits to a generated `*ResourceIT` were reverted and the fix moved into our own test classes, so no new implementation is needed · links: 0 open, 1 materialized

### run-the-whole-integration-suite

- **Statement:** Run the whole backend integration suite, not only the classes a change touched, before calling a task or branch done.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — Commands whole-app test bullet and Task loop rule
- **Sources:** 2026-12-14 · Plan 12 · mfg-offer-pipeline · Went well · `#939322` (materialized) · 2026-12-14 · Plan 12 · mfg-offer-pipeline · Continue · `#a05d0d` (materialized) · 2026-12-20 · Plan 13 · feat-mfg-consumer-core · Went well · `#bc81c0` (materialized)
- **Meta:** first_seen 2026-12-14 · implementation_ref `AGENTS.md` § Commands — `npm run backend:unit:test --workspace <app>` whole-app suite bullet; § Git & PR workflow — Task loop before integration · notes new from the mfg offer pipeline: the full-suite run surfaced 78 failures every targeted class run had missed, because the reused shared Testcontainer leaked reference data into the generated suites' fixed-slug fixtures; target proposed for the Commands section, where it must be reconciled with the existing "targeted tests and linters for the changed areas" wording; two further sightings from the same entry (naive-UTC timestamp contract, review beyond the plan's review focus) were left unrecorded because the fifth active slot is the last free one; matched at the 2026-12-20 feat-mfg-consumer-core analysis, where the branch-end whole-suite runs surfaced a pre-existing gateway test-order leak that targeted class runs missed; ready 2026-12-20 · feat/mfg-consumer-core; queued 2026-12-20 · feat/mfg-consumer-core · implemented 2026-12-20 · chore/retro-run-the-whole-integration-suite · links: 0 open, 3 materialized

### update-mfg-timeline-at-branch-finish

- **Statement:** Update `docs/superpowers/mfg-timeline.md` when a branch touching `mfg` finishes, deriving the current state from git history.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — MFG timeline at branch finish
- **Sources:** 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects · Went well · `#b64c93` (materialized) · 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects · Stop · `#bf5072` (materialized)
- **Meta:** first_seen 2026-12-20 · implementation_ref `AGENTS.md` § Git & PR workflow — MFG timeline at branch finish and `docs/superpowers/mfg-timeline.md` How to maintain · notes new from the feat-mfg-lifecycle-defects branch: the timeline snapshot still said 3a was unmerged and the 3a.5 backlog uncommitted after PR #30 landed; the branch refreshed it from git history and wrote the branch-finish trigger into root AGENTS.md · links: 0 open, 2 materialized

### resume-exhausted-subagent-with-plan

- **Statement:** When an implementation subagent exhausts its tool budget before editing, resume the same session with its recorded plan and a fresh budget instead of re-exploring from scratch.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — Resume an exhausted implementation subagent
- **Sources:** 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects · Continue · `#495d0c` (materialized) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Continue · `#3f9e26` (materialized) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Stop · `#65e9af` (materialized)
- **Meta:** first_seen 2026-12-20 · implementation_ref `AGENTS.md` § Git & PR workflow — Resume an exhausted implementation subagent · notes new from the feat-mfg-lifecycle-defects branch: the child-replacement implementer exhausted its read budget before editing; resuming the same session with its recorded plan and a fresh budget applied the test and transaction fix without re-exploration; target proposed, not implemented; matched at the 2026-12-20 feat-mfg-offer-lifecycle analysis, where most implementation tasks and the final-review fix wave resumed the same session with their recorded plan and fresh budget; ready 2026-12-20 · feat/mfg-offer-lifecycle; queued 2026-12-20 · feat/mfg-offer-lifecycle; implemented 2026-12-21 · chore/retro-resume-exhausted-subagent-with-plan · links: 0 open, 3 materialized

## 2026-12-23 · Plan 29 · feat-mfg-offer-data-readiness

<!-- scanned: #4dcc3f -->

**Headline:** Added the 23-city registry and honest nationwide seed foundation (verified Tamimi branches, documented KNOWN_GAPS) plus searchable city picker and national nearby IT coverage.

**Went well:**

- Derived the frontend city registry and labels from the shipped `cities.csv` with drift guards, and kept curated/shipped seed copies byte-identical.
- Verified every added branch against the live official store locator and kept only documented, honest `KNOWN_GAPS` for unfilled cities rather than inventing data.

**Continue:**

- Verify factual claims and source rows with live fetches and command runs before committing branch-end docs.
- Resume tool-budget-exhausted subagents with their recorded plan and a fresh budget.

**Stop:**

- Leaving a pre-existing two-city label map unnoticed in a shared detail component while adding new cities; localise through the derived registry and add a spec case.
## 2026-12-23 · Plan 28 · feat-mfg-identity-ledger

<!-- scanned: #9b34ee -->

**Headline:** Delivered Plan 3b identity and ledger end to end (anonymous merge, `/api/me/**` profile/commitment/confirm/ledger APIs, social proof badge, plan/ledger frontend and gateway wiring) with an independent review-fix pass.

**Went well:**

- Ran the plan task by task with TDD, a running ledger, whole-branch backend/webapp suites, and a review-fix pass before opening the pull request.
- Fixed the gateway edge allowlist and direct anonymous plan-load defect found by independent review with failing-then-passing tests.

**Continue:**

- Resume tool-budget-exhausted subagents with their recorded plan and a fresh budget instead of re-exploring from scratch.
- Run the full backend suite for each touched app after security or routing changes, not only targeted classes.

**Stop:**

- Treating a branch as done while the Cypress e2e path is unexecuted because the local stack is unhealthy; report the blocker explicitly and keep it in the PR.

## 2026-12-22 · Plan 27 · docs-harness-teaching-mode

<!-- scanned: #c7f630 -->

**Headline:** Added the opt-in Harness Teaching Mode (user-global `/teach` toggle, teaching skill contract, AGENTS pointer, deterministic verifier/tests and teaching eval seeds) with owner-recorded design/eval-threshold approvals and an independent review-fix loop.

**Went well:**

- Added one short `AGENTS.md` pointer beside the existing convention bullets and kept the teaching rules in a single skill instead of duplicating them across SDLC skills.
- Rebased the branch onto current `main` and recorded the owner's AC6 threshold decision on the Issue before the fresh independent re-review.

**Continue:**

- Verify Markdown inline code, relative links and off/absent/malformed coverage of document contracts with deterministic tests instead of substring checks alone.
- Resume an implementation subagent that exhausted its tool budget with its recorded plan and a fresh budget instead of re-exploring from scratch.

**Stop:**

- Letting malformed inline-code Markdown or broken relative links reach independent review because document contracts were checked only by substrings.

## 2026-12-22 · Plan 26 · docs-mfg-identity-ledger-plan

<!-- scanned: #c8d3b7 -->

**Headline:** Added the 562-line Plan 3b identity and ledger implementation plan as a docs-only change, rebased onto current `main` before its pull request.

**Went well:**

- Plan 3b pins the design spec sections, global constraints, review focus and builder decisions before its ten implementation tasks.
- Rebased the single docs commit over 12 newer `main` commits without conflicts and kept the pull request docs-only.

**Continue:**

- Rebase a parked branch onto current `main` and verify changed-file formatting before opening its pull request.

**Stop:**

- Leaving an unpushed branch commit in a worktree whose directory name belongs to a different branch (`feat/mfg-lifecycle-defects` held `docs/mfg-identity-ledger-plan`).

## 2026-12-21 · Plan 25 · feat-blog-app-card-cover-artwork

<!-- scanned: #520c68 -->

**Headline:** Replaced the seeded Blog app card cover with a hand-authored blog-journal SVG at the existing `/content/images/landing-blog-cover.svg` path, guarded by a Vitest asset test and recorded in spec/ADR-0002/plan — verified by the full gateway webapp suite, gateway backend suite, Vite build, format/security checks and secret scan.

**Went well:**

- Checking the Issue screenshot against the seeded assets showed the dedicated `landing-blog-cover.svg` was already in use, so replacing the artwork in place avoided a Liquibase changeset and kept seeded URLs and rollback predicates intact.
- Watching the new Vitest asset guard fail on the missing `data-artwork` marker before replacing the SVG proved the test covers the new artwork; the full gateway webapp suite (58 files / 578 tests), backend suite and build stayed green.
- Rebasing onto the owner-updated `main` and rerunning gateway checks kept the diff limited to the docs, ADR index, SVG and one test.

**Continue:**

- Keep seeded static asset artwork at the existing URL when changelog rollback predicates and test URL constants depend on it.
- Rerun affected app suites after rebasing a feature branch onto new `main` commits from other sessions.

**Stop:**

- Proposing a database migration or new changeset for purely visual artwork when the seeded path can stay unchanged.
- Claiming the changed-file format script passed locally on Windows when `npx.cmd` spawn fails; verify formatting directly with Prettier and rely on CI for the wrapper.
