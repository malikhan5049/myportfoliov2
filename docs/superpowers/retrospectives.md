# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### check-selected-state-contrast-in-host-themes

- **Statement:** Check a browse control's selected state for contrast in both light and dark host themes, covering chips, checkboxes, filter rows and the slider together before merge.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `mfg/AGENTS.md` — browse UI styles
- **Sources:** 2027-01-02 · Plan 32 · feat-mfg-real-live-offers · Stop · `#af7932` (open)
- **Meta:** first_seen 2027-01-02 · implementation_ref — · notes new from the feat-mfg-real-live-offers branch: selected-state styles for category chips, filter rows in the dark host theme, facet checkboxes and the radius slider each needed a follow-up contrast fix commit across issues #145, #147 and #141; target proposed for mfg/AGENTS.md browse UI styling notes · links: 1 open, 0 materialized

### decouple-offer-search-total-from-candidate-window

- **Statement:** Bound the offer-search candidate window by the requested page and compute totals and `hasMore` from an uncapped count independent of that window.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `mfg/AGENTS.md` — offer search serving notes
- **Sources:** 2027-01-02 · Plan 32 · feat-mfg-real-live-offers · Went well · `#0a24fc` (open) · 2027-01-02 · Plan 32 · feat-mfg-real-live-offers · Continue · `#111a32` (open)
- **Meta:** first_seen 2027-01-02 · implementation_ref — · notes new from the feat-mfg-real-live-offers branch: repeated hot-path fixes (bounded candidate window, cached facets and insights, phase 1 hardening) ended with the search response still deriving its total and `hasMore` from the fetched window, which mismatched the UI count until commit 6e1095e added uncapped SQL counts for both legacy and matching flows and grew the window with offset; target proposed for mfg/AGENTS.md offer search serving notes · links: 2 open, 0 materialized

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

### verify-document-contracts-structurally

- **Statement:** Verify a document contract's inline code, relative links and state variants with deterministic tests instead of substring checks alone.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Continue · `#c44a9e` (materialized) · 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Stop · `#3701d5` (materialized) · 2026-12-25 · Plan 30 · feat-sdlc-project-sync · Stop · `#f40708` (materialized)
- **Meta:** first_seen 2026-12-22 · implementation_ref `AGENTS.md` § Conventions — Verify document contracts structurally · notes new from the harness teaching mode branch: independent review caught a malformed escaped-backtick opening line and broken relative links in the skill/spec/rubric even though the substring verifier passed; the verifier gained structural link and inline-code tests; matched at the 2026-12-25 feat-sdlc-project-sync analysis, where Prettier rewrote escaped backticks inside a plan's inline code span into broken text and only the branch-end review caught it; ready 2026-12-25 · feat/sdlc-project-sync; queued 2026-12-25 · feat/sdlc-project-sync; implemented 2026-12-28 · chore/retro-verify-document-contracts-structurally · links: 0 open, 3 materialized

### close-referenced-issues-in-pr-description

- **Statement:** Add `Closes #N` to the PR description for every open issue the PR fixes, including follow-ups folded into the branch mid-way, not only `Refs #N` in commit bodies.
- **Count:** 1 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — existing PR closing rule
- **Sources:** 2027-01-02 · Plan 32 · feat-mfg-real-live-offers · Stop · `#553fda` (materialized)
- **Meta:** first_seen 2027-01-02 · implementation_ref `AGENTS.md` § Git & PR workflow — "PRs close issues with `Closes #N` when an Issue exists." · notes mapped to the existing rule; on PR #113 the validate gate failed because follow-up issue #148 was folded in with `Refs #148` in a commit body but never added to the PR description's closing list, and the fix was adding `Closes #148` to the body so the existing rule applied · links: 0 open, 1 materialized

### place-a-rule-where-its-topic-lives

- **Statement:** Place a new rule beside the existing text that already teaches the same topic, instead of starting a new section or repeating the fact.
- **Count:** 6 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · agents-md-retro-lessons · Went well · `#6ad34f` (materialized) · 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Continue · `#92f495` (materialized) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#893ba0` (materialized) · 2026-12-22 · Plan 27 · docs-harness-teaching-mode · Went well · `#dd8621` (materialized) · 2026-12-25 · Ad-hoc · fix-budget-gate-options · Went well · `#f21c3c` (materialized) · 2026-12-28 · Plan 31 · feat-mfg-plan-5 · Went well · `#4f14a1` (materialized)
- **Meta:** first_seen 2026-12-12 · implementation_ref `AGENTS.md` § Where rules live · notes new from the retro-lesson materialization: the property rule joined the Boot 4.1 paragraph while the login rule became a Conventions bullet, keeping one topic in one place; matched again at the 2026-12-12 generated-entity-contract-guards analysis, where the contract-guard rule sat beside the generated-entity-test bullet it extends; matched again at the 2026-12-13 mfg-foundation analysis, where each generator trap joined the existing generator gotchas rather than opening a new section; matched at the 2026-12-22 docs-harness-teaching-mode analysis, where the one-line AGENTS pointer joined existing Conventions bullets and the teaching contract stayed in one skill; matched at the 2026-12-25 fix-budget-gate-options analysis, where the budget-mode and verification-ownership rules joined the existing AGENTS.md workflow bullets; matched at the 2026-12-28 feat-mfg-plan-5 analysis, where the budget/preset fit-check update edited the existing AGENTS.md workflow bullet in place and wrote the same gate into the sdlc-intake skill (bullet also matched write-the-convention-with-the-practice; linked by highest count); queued 2026-12-12 · chore/retro-test-hand-written-contracts · deferred 2026-12-12 · dequeued without implementation; ready 2027-01-02 · chore/retro-deferred-lessons; queued 2027-01-02 · chore/retro-deferred-lessons; implemented 2027-01-02 · chore/retro-deferred-lessons · links: 0 open, 6 materialized

### write-the-convention-with-the-practice

- **Statement:** When a change establishes a cross-app convention, write it into the repo guidance in that change instead of leaving it in one app's code.
- **Count:** 3 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Stop · `#194bd2` (materialized) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#34968d` (materialized) · 2026-12-25 · Plan 30 · feat-sdlc-project-sync · Went well · `#27add3` (materialized)
- **Meta:** first_seen 2026-12-12 · implementation_ref `AGENTS.md` § Where rules live · notes new from the contract-guard materialization: `payments` followed the derive-from-generated-source practice for a full task before the rule was written, and the earlier zero-entity guard had already broken on the first generated entity; matched at the 2026-12-13 mfg-foundation analysis, where the JDL and ar-ly rules were written into `mfg/AGENTS.md` inside the change that established them; matched at the 2026-12-25 feat-sdlc-project-sync analysis, where the intake contract was written into AGENTS.md, the approval matrix and the SDLC skill pointers in the same change that added the CLI; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end; ready 2027-01-02 · chore/retro-deferred-lessons; queued 2027-01-02 · chore/retro-deferred-lessons; implemented 2027-01-02 · chore/retro-deferred-lessons · links: 0 open, 3 materialized

### evaluate-historical-requirements-at-pre-change-snapshot

- **Statement:** When evaluating an agent against a historical requirement, run it from a pre-change snapshot with only current process inputs overlaid, never against the current tree.
- **Count:** 2 / threshold 2
- **Status:** materialized
- **Target:** `AGENTS.md` (repo root) — agent-evaluation rule
- **Sources:** 2026-12-20 · Plan 16 · docs-agentic-sdlc-module-1 · Continue · `#ee350e` (materialized) · 2026-12-20 · Plan 16 · docs-agentic-sdlc-module-1 · Stop · `#9834ba` (materialized) · 2026-12-20 · Plan 17 · docs-agentic-sdlc-module-2 · Went well · `#c8f463` (materialized)
- **Meta:** first_seen 2026-12-20 · implementation_ref `AGENTS.md` § Conventions — Evaluate agents from a pre-change snapshot · notes new from the Module 1 triage eval: the first smoke ran against today's tree and saw already-implemented gateway status and an existing AGENTS rule; further snapshots still contained feature commits, so four case base commits were corrected; the rubric now requires a pre-change snapshot with only the four process inputs overlaid and treats contaminated runs as invalid; matched at the 2026-12-20 docs-agentic-sdlc-module-2 design eval, where all five cases used clean pre-change snapshots with six process files overlaid and no hard fails; ready 2026-12-20 · docs-agentic-sdlc-module-2; deferred 2026-12-21 · owner decision at the PR #44 retro batch, re-listed at the next branch end; ready 2027-01-02 · chore/retro-deferred-lessons; queued 2027-01-02 · chore/retro-deferred-lessons; implemented 2027-01-02 · chore/retro-deferred-lessons · links: 0 open, 3 materialized

## 2027-01-02 · Plan 32 · feat-mfg-real-live-offers

<!-- scanned: #e9c522 -->

**Headline:** Delivered live KSA/Gulf offer ingestion, offer matching with taxonomy v1 and the browse redesign, hardened the offer-serving hot path, and fixed browse count totals and selected-state styles on PR #113.

**Went well:**

- Shipped live KSA/Gulf offer ingestion end to end (source/market schema, per-source identity and withdrawal, six live feed adapters and market/city-scoped deduped serving) after writing the ingestion, matching, taxonomy and browse UX design and plan first.
- Delivered the matching engine, taxonomy v1, insights charts and the cards-only browse redesign with facet filters, chips and a mobile drawer, covered by Vitest/Cypress specs and full unit/webapp suites.
- Hardened offer serving with a page-sized candidate window, cached facets and insights, bulkhead and deadline timers, a materialized insights snapshot and ArchUnit package boundaries, and fixed the KSA voucher issuer mapping (#143).
- Committed the remaining browse/search work, SDLC docs and the installed microservices-architect skill as three logical commits and pushed PR #113.
- Merged `origin/main` into the branch with the three conflicted docs/skill files resolved in favour of the branch, confirming PR #113 mergeable and clean.
- Cleared the failed `validate` gate by adding `Closes #148` to the PR description for the open cross-referenced issue, re-triggering CI to all green.

**Continue:**

- Bound the offer-search candidate window by the requested page and compute totals and `hasMore` from an uncapped count independent of that window, so totals and deeper pages never depend on the fetched rows.
- Complete shared in-flight Overpass lookups for late joiners when one subscriber cancels instead of leaving the probe half-open.

**Stop:**

- Shipping browse selected-state styles a control at a time — chips, checkboxes, filter rows and the radius slider each needed a follow-up contrast fix — instead of checking selected states in light and dark host themes together before merge.
- Folding follow-up issue #148 into the branch while referencing it only as `Refs` in the commit body and leaving the PR description's closing list unchanged, so the validate gate failed until the body was edited.

## 2026-12-28 · Plan 31 · feat-mfg-plan-5

<!-- scanned: #7df21f -->

**Headline:** Delivered Plan 5 (gateway PWA shell, mfg metering and map-session gate, share card, axe accessibility specs and route-scoped manifests) plus the budget/preset task-start gate, verified through targeted frontend/backend tests and CI fixes.

**Went well:**

- Shipped the gateway PWA shell with scoped anonymous-offer and tile caching, explicit update prompt and logout cache clearing, then added route-scoped `/` and `/mfg` manifests served in dev and build with a drift guard mirroring `mfg/src/main/webapp/manifest.webapp`.
- Reused the existing `usage_event` table and `/api/me/**` identity flow for metering with a pure `QuotaPolicy`, entitlements/usage endpoints and a browse map-session gate that degrades to the cards list — no migration or security-pattern change.
- Updated the existing `AGENTS.md` budget/preset bullet in place and wrote the same task-start gate into the `sdlc-intake` skill in that change.

**Continue:**

- Mirror a new `application.yml` configuration block in the app's `src/test/resources/config/application.yml` (the test profile is standalone), or a fail-fast binder breaks the test context.

**Stop:**

- Leaving a new service-worker TypeScript entry outside the ESLint project; the CI follow-up added `gateway/tsconfig.sw.json` to `parserOptions.project`.

## 2026-12-25 · Plan 30 · feat-sdlc-project-sync

<!-- scanned: #bf542f -->

**Headline:** Added the SDLC issue-intake and project-sync harness (design, plan, `scripts/sdlc` config/plan/GitHub/CLI modules with 30 tests, task template, projects guide, intake skill, approval-matrix rows and CI step).

**Went well:**

- Built each `scripts/sdlc` module test-first and wired `npm run test:sdlc` into CI, ending with 30 passing tests plus template, harness and Prettier checks green.
- Wrote the intake contract into AGENTS.md, the approval matrix and the SDLC skill pointers in the same change that added the CLI.

**Continue:**

- Resolve task sub-issue project targets separately from umbrella targets so app-only scopes never create umbrella project items.

**Stop:**

- Leaving escaped backticks inside a Markdown inline-code span for Prettier to rewrite into broken text.

