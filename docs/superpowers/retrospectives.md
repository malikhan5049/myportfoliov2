# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### place-a-rule-where-its-topic-lives

- **Statement:** Place a new rule beside the existing text that already teaches the same topic, instead of starting a new section or repeating the fact.
- **Count:** 3 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · agents-md-retro-lessons · Went well · `#6ad34f` (open) · 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Continue · `#92f495` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#893ba0` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the retro-lesson materialization: the property rule joined the Boot 4.1 paragraph while the login rule became a Conventions bullet, keeping one topic in one place; matched again at the 2026-12-12 generated-entity-contract-guards analysis, where the contract-guard rule sat beside the generated-entity-test bullet it extends; matched again at the 2026-12-13 mfg-foundation analysis, where each generator trap joined the existing generator gotchas rather than opening a new section; queued 2026-12-12 · chore/retro-test-hand-written-contracts · deferred 2026-12-12 · dequeued without implementation · links: 3 open, 0 materialized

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

### hide-empty-section-controls

- **Statement:** Hide or disable a UI control when the section it drives would render nothing, instead of leaving it clickable with no effect.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle · Stop · `#929337` (open)
- **Meta:** first_seen 2026-12-21 · implementation_ref — · notes new from the mfg Khobar nearby fix: the Cards/Map toggle stayed visible and persisted the chosen view while an empty nearby list rendered nothing, so the control looked active with no effect · links: 1 open, 0 materialized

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

## 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle

<!-- scanned: #9b27b3 -->

**Headline:** Fixed the dead cards/map toggle on the mfg home when a city has no nearby offers, and seeded a Khobar branch so the fresh Tamimi CORE flyers resolve nearby there.

**Went well:**

- Traced the dead toggle through state, rendered conditional, CSS and the Khobar seed data before editing, ruling out the map component and lazy loader.
- Hid the Cards/Map toggle when nearby offers are empty and added a translated empty-nearby state with a red-first frontend test.
- Added a Khobar branch for an existing merchant-wide CORE merchant rather than a new CORE offer row, keeping the seed contract's 15-row cap and drift guard intact.

**Continue:**

- Check whether a branch's pull request already merged and its remote branch was deleted before finishing; cut the follow-up fix branch from current main.
- Run the full mfg webapp and backend suites after the fix wave before opening the pull request.

**Stop:**

- Leaving a UI control visible and clickable when its data section renders nothing, so the toggle appears active with no effect.

## 2026-12-21 · Plan 18 · feat-mfg-offer-map

<!-- scanned: #179c4c -->

**Headline:** Implemented Plan 3a.6 offer map view — persisted cards/map toggle on landing and browse, lazily loaded MapLibre map with MapTiler/OSM fallback, live vehicle marker with heading, nearby branch pins with ResultCard popup, nullable branch coordinates in the nearby API, and hardened Cypress coverage — verified by the full mfg backend suite, 464 frontend tests, Vite build, and two review passes.

**Went well:**

- Adding nullable branch coordinates to the existing nearby `OfferSummary` mapping with typed `NULL` online columns kept nearby and online queries consistent and covered by repository integration assertions.
- Splitting MapLibre into its own Vite vendor chunk with a lazy `OfferMap` loader kept the map bundle out of the initial cards load and gave chunk-load failures a translated fallback.
- The final review's four Important findings — vehicle heading, throwing `localStorage` access, lazy chunk rejection fallback and headless WebGL e2e risk — were fixed with targeted tests before the PR.

**Continue:**

- Run the full touched-app test suites and build after review-fix waves before opening the pull request.
- Give fix waves a per-finding plan and resume the same implementation subagent when it hits its tool budget.

**Stop:**

- Relying on a summarized spec section instead of quoting each pinned requirement into the implementation plan; the missed vehicle-heading requirement surfaced only in review.

## 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle

<!-- scanned: #364956 -->

**Headline:** Implemented Plan 3a.5 offer lifecycle foundation — governance ADR, materialized expiry/withdrawal/history, locked hourly ready-marker file-drop ingestion with run persistence and metrics, and read-time CORE freshness TTL — verified by the full mfg backend suite on the final-review-hardened HEAD.
- **Meta:** first_seen 2026-12-20 · implementation_ref `AGENTS.md` § Git & PR workflow — MFG timeline at branch finish and `docs/superpowers/mfg-timeline.md` How to maintain · notes new from the feat-mfg-lifecycle-defects branch: the timeline snapshot still said 3a was unmerged and the 3a.5 backlog uncommitted after PR #30 landed; the branch refreshed it from git history and wrote the branch-finish trigger into root AGENTS.md; rule retired 2026-12-21 per owner request; timeline archived at `docs/superpowers/archive/mfg-timeline.md` · links: 0 open, 2 materialized

### resume-exhausted-subagent-with-plan

- **Statement:** When an implementation subagent exhausts its tool budget before editing, resume the same session with its recorded plan and a fresh budget instead of re-exploring from scratch.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — Resume an exhausted implementation subagent
- **Sources:** 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects · Continue · `#495d0c` (materialized) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Continue · `#3f9e26` (materialized) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Stop · `#65e9af` (materialized)
- **Meta:** first_seen 2026-12-20 · implementation_ref `AGENTS.md` § Git & PR workflow — Resume an exhausted implementation subagent · notes new from the feat-mfg-lifecycle-defects branch: the child-replacement implementer exhausted its read budget before editing; resuming the same session with its recorded plan and a fresh budget applied the test and transaction fix without re-exploration; target proposed, not implemented; matched at the 2026-12-20 feat-mfg-offer-lifecycle analysis, where most implementation tasks and the final-review fix wave resumed the same session with their recorded plan and fresh budget; ready 2026-12-20 · feat/mfg-offer-lifecycle; queued 2026-12-20 · feat/mfg-offer-lifecycle; implemented 2026-12-21 · chore/retro-resume-exhausted-subagent-with-plan · links: 0 open, 3 materialized

## 2026-12-21 · Plan 24 · chore-retro-defer-evaluate-historical

<!-- scanned: #cbff2a -->

**Headline:** Applied the owner decision to defer `evaluate-historical-requirements-at-pre-change-snapshot` and verified the newly configured GitHub gates via read-only API checks — flagged an extra required-check entry and the environment branch-policy gap for owner correction.

**Went well:**

- Recorded the deferral without changing the lesson count, target or open source links.
- Verified the `protect-main` ruleset, protected `release` environment and `ready-for-agents` label with read-only `gh api` checks instead of assuming the UI steps matched.

**Continue:**

- Re-list `evaluate-historical-requirements-at-pre-change-snapshot` as deferred in the next branch-end batch.

**Stop:**

- Treating a "Protected branches only" environment policy as branch protection when `main` is protected by a ruleset only.

## 2026-12-21 · Plan 23 · chore-retro-close-materialized-standing

<!-- scanned: #815f0b -->

**Headline:** Closed out the materialization bookkeeping by moving the already-materialized `resume-exhausted-subagent-with-plan` lesson out of Standing lessons and restoring count ordering — verified by Prettier, changed-file format, validators and secret scan.

**Went well:**

- Removed the stale standing copy left behind when PR #39 materialized the lesson; the materialized entry and its three closed source links remain under Materialized lessons.
- Re-sorted the five active slots by descending count, placing evaluate-historical-requirements-at-pre-change-snapshot above the count-1 candidate.

**Continue:**

- resume-exhausted-subagent-with-plan is materialized and lives only in Materialized lessons; the remaining standing list holds three deferred lessons, one ready lesson (evaluate-historical-requirements-at-pre-change-snapshot) and one candidate.

**Stop:**

- Leaving a ready copy in Standing lessons after the same lesson is recorded as materialized.

## 2026-12-21 · Plan 22 · docs-agentic-sdlc-module-7

<!-- scanned: #3a2dd8 -->

**Headline:** Added the Module 7 operating manual, maturity rubric and capstone/audit walkthrough checklist, consolidating roles, gates, policies, runbooks and open gaps — verified by Prettier and link checks; capstone execution and owner-recorded maturity scoring remain open.

**Went well:**

- Consolidating roles, gates, policies, runbooks, eval/cost status and RACI in one linked operating manual instead of duplicating rules.
- Scoring every phase and layer provisionally while separating existing evidence from next-level gaps.
- Keeping the capstone checklist explicit so unexecuted deploy, rollback and Kubernetes validation are not claimed complete.

**Continue:**

- Use the maturity rubric to pick the lowest-scoring area and create owner-approved Issues for missing evidence.
- Run one real capstone Issue through every gate before claiming operational L3.

**Stop:**

- Marking the project L4/self-improving when eval/cost telemetry, capstone and rollback drill are not yet measured.
- Closing owner gates or claiming release/K8s deployment without recorded target evidence.
