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

### restore-exact-destination-and-scope-after-external-redirect

- **Statement:** Restore the exact page, query and service scope a user left before an external sign-in, and test the round trip.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `gateway/AGENTS.md`
- **Sources:** 2026-12-12 · Plan 10 · site-footer · Went well · `#c76890` (open) · 2026-12-12 · Plan 10 · site-footer · Continue · `#b62057` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#6ce873` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the site-footer round-trip fixes: five separate commits repaired path, query and service-scope restoration across sign-out/sign-in, so the rule is recorded before it recurs; matched at the 2026-12-13 mfg-foundation analysis, where the sign-in redirect was ported from the reference app instead of rediscovered; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end · links: 3 open, 0 materialized

### write-the-convention-with-the-practice

- **Statement:** When a change establishes a cross-app convention, write it into the repo guidance in that change instead of leaving it in one app's code.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Stop · `#194bd2` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#34968d` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the contract-guard materialization: `payments` followed the derive-from-generated-source practice for a full task before the rule was written, and the earlier zero-entity guard had already broken on the first generated entity; matched at the 2026-12-13 mfg-foundation analysis, where the JDL and ar-ly rules were written into `mfg/AGENTS.md` inside the change that established them; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end · links: 2 open, 0 materialized

### resume-exhausted-subagent-with-plan

- **Statement:** When an implementation subagent exhausts its tool budget before editing, resume the same session with its recorded plan and a fresh budget instead of re-exploring from scratch.
- **Count:** 2 / threshold 2
- **Status:** ready
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects · Continue · `#495d0c` (open) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Continue · `#3f9e26` (open) · 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle · Stop · `#65e9af` (open)
- **Meta:** first_seen 2026-12-20 · implementation_ref — · notes new from the feat-mfg-lifecycle-defects branch: the child-replacement implementer exhausted its read budget before editing; resuming the same session with its recorded plan and a fresh budget applied the test and transaction fix without re-exploration; target proposed, not implemented; matched at the 2026-12-20 feat-mfg-offer-lifecycle analysis, where most implementation tasks and the final-review fix wave resumed the same session with their recorded plan and fresh budget; ready 2026-12-20 · feat/mfg-offer-lifecycle; queued 2026-12-20 · feat/mfg-offer-lifecycle · links: 3 open, 0 materialized

### update-seeded-row-preserve-lists-with-each-seed

- **Statement:** When a new seeded service or entity is added, update every test cleanup allowlist that preserves seeded rows, or derive the preserved keys from the seed source.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `gateway/AGENTS.md` — Liquibase gotchas
- **Sources:** 2026-12-20 · Plan 13 · feat-mfg-consumer-core · Continue · `#df5101` (open) · 2026-12-20 · Plan 13 · feat-mfg-consumer-core · Stop · `#e5ff18` (open)
- **Meta:** first_seen 2026-12-20 · implementation_ref — · notes new from branch-end verification: the seeded mfg AppCard predates this branch, but AppCardResourceIT's SEEDED_SERVICE_KEYS preserve list still named only blog, store, orders and payments, so its @AfterEach cleanup deleted the mfg seed whenever it ran before AppCardTargetUrlChangelogIT; the permit-mfe-build-assets-and-401-xhr-paths duplicate was dropped from the standing list (already archived) to free the fifth slot · links: 2 open, 0 materialized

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

## 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle

<!-- scanned: #364956 -->

**Headline:** Implemented Plan 3a.5 offer lifecycle foundation — governance ADR, materialized expiry/withdrawal/history, locked hourly ready-marker file-drop ingestion with run persistence and metrics, and read-time CORE freshness TTL — verified by the full mfg backend suite on the final-review-hardened HEAD.

**Went well:**

- Resolving the six owner decisions before planning fixed hourly ready-marker file-drop ingestion, 7-day CORE freshness TTL, soft history and single-replica advisory locks up front, so the plan carried exact schema, SQL predicates, config defaults and test-profile values.
- Running the full mfg backend suite before and after the final-review fix wave verified all unit and integration tests; task reviews plus the final whole-branch review's one fix wave closed a Critical and five Important findings.
- Keeping fixed-date seed fixtures servable by disabling the scheduler and using a long TTL in the test profile, while a dedicated relative-timestamp IT pinned the 7-day freshness boundary.

**Continue:**

- Resume a tool-budget-exhausted implementation subagent with its recorded plan and a fresh budget instead of re-exploring from scratch.
- Give a final-review fix wave one fixer with a prepared per-finding plan and resume that same session for verification and commit.

**Stop:**

- Starting implementation subagent tasks without enough budget to reach edits, tests and commit in one turn — most tasks needed a resume.
- Chaining ingestion with flatMap so a thrown ingestion error skipped reconciliation; the final review caught it and the fix made reconciliation run before propagating the error.

## 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects

<!-- scanned: #f3fbf4 -->

**Headline:** Fixed the two immediate MFG lifecycle defects — GET-only gateway permitAll for anonymous mfg browse and a reactive transaction around offer child replacement — and brought the mfg timeline and root AGENTS.md workflow rules up to date, verified by the full mfg and gateway backend suites.

**Went well:**

- Encoding the gateway public surface as GET-only `permitAll` mirroring mfg's allowlist, with negative controls proving POST and protected routes still return 401.
- Proving child-replacement rollback by failing the re-import on an oversized `eligibility_rule.text_en` after both deletes; the pre-fix test left zero windows and the `TransactionalOperator` wrap restored the old window and rule.
- Updating the mfg timeline from git history (PR #30/#31, Plan 13 retro, committed 3a.5/3a.6) and adding the branch-finish update trigger to root `AGENTS.md`.

**Continue:**

- Resume an implementation subagent that hits its tool budget by sending back its recorded plan and a fresh budget instead of re-exploring from scratch.

**Stop:**

- Leaving the timeline's snapshot stale after merges — it still said 3a was unmerged and the 3a.5 backlog was uncommitted after PR #30 landed.

## 2026-12-20 · Plan 13 · feat-mfg-consumer-core

<!-- scanned: #226542 -->

**Headline:** Delivered the anonymous MFG consumer core and role-aware landing — public browse/detail/catalogue APIs behind a token-bucket rate limit, CORE seed and dataset-tier schema, browse and detail microfrontends with Arabic fallback, and role-filtered gateway card links — verified by 523 mfg and 126 gateway backend tests plus 1,549 frontend tests across six workspaces.

**Went well:**

- Locking generated entity endpoints to ROLE_ADMIN with a derived access-control matrix test and one enumerated public GET allowlist.
- Curating the Riyadh and Khobar CORE seed with a derived contract test and a real ST_DWithin/GiST proof instead of frozen assertions.
- Filtering gateway app card menu links by authority metadata while deriving admin landing shortcuts from generated entities/menu.tsx.
- Running the whole per-app backend suites at branch end surfaced a pre-existing gateway test-order leak: AppCardResourceIT cleanup deleted the seeded mfg card because its preserved-key list omitted mfg.

**Continue:**

- Derive seeded-key allowlists and contract assertions from the seed or changelog source rather than hand-maintained copies.
- When a branch-end suite fails in an untouched app, diff the failing files against main to prove pre-existing status before deciding the fix.
- Exercise the ar-ly fallback with an explicit English-title plus D17 badge test so missing Arabic never renders an empty title.

**Stop:**

- Adding a seeded service card without updating every test cleanup list that preserves seeded rows; the stale AppCardResourceIT list broke a later integration test.
- Reporting a delegated test run from its summary alone without checking the saved output when the gate times out on a long workspace command.


