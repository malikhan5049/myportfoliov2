# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### derive-datastore-host-ports-from-existing-services

- **Statement:** When adding a service that uses a datastore an earlier service already publishes, derive the next free host port and move every localhost connection URL with it.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-03 · Ad-hoc · orders-postgres-host-port · Went well · `#36c62e` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Went well · `#5fbb0c` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Continue · `#514aea` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Continue · `#83f893` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Stop · `#a91465` (open) · 2026-12-14 · Ad-hoc · mfg-foundation-followups · Went well · `#bdbe8e` (open) · 2026-12-14 · Ad-hoc · mfg-foundation-followups · Stop · `#ef563f` (open)
- **Meta:** first_seen 2026-12-03 · implementation_ref — · notes new from the orders PostgreSQL host-port fix; the matching rule was added to the global jhipster-create-microservice skill, which is not an allowed repo-local materialization target; evicted at the 2026-12-07 docker-compose-runtime-fixes analysis under the five-active-slot cap (count 1 tie, earliest first_seen, lexicographic slug); revived 2026-12-14 at the mfg-foundation-followups analysis, where mfg's 5434 collided with a payments dev database running from another worktree and the port is now derived by bind-probing `127.0.0.1` with `scripts/verify-datastore-ports.mjs`; deferred 2026-12-14 · owner decision at the mfg-foundation-followups batch, re-listed at the next branch end · links: 7 open, 0 materialized

### restore-exact-destination-and-scope-after-external-redirect

- **Statement:** Restore the exact page, query and service scope a user left before an external sign-in, and test the round trip.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `gateway/AGENTS.md`
- **Sources:** 2026-12-12 · Plan 10 · site-footer · Went well · `#c76890` (open) · 2026-12-12 · Plan 10 · site-footer · Continue · `#b62057` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#6ce873` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the site-footer round-trip fixes: five separate commits repaired path, query and service-scope restoration across sign-out/sign-in, so the rule is recorded before it recurs; matched at the 2026-12-13 mfg-foundation analysis, where the sign-in redirect was ported from the reference app instead of rediscovered; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end · links: 3 open, 0 materialized

### place-a-rule-where-its-topic-lives

- **Statement:** Place a new rule beside the existing text that already teaches the same topic, instead of starting a new section or repeating the fact.
- **Count:** 3 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · agents-md-retro-lessons · Went well · `#6ad34f` (open) · 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Continue · `#92f495` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#893ba0` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the retro-lesson materialization: the property rule joined the Boot 4.1 paragraph while the login rule became a Conventions bullet, keeping one topic in one place; matched again at the 2026-12-12 generated-entity-contract-guards analysis, where the contract-guard rule sat beside the generated-entity-test bullet it extends; matched again at the 2026-12-13 mfg-foundation analysis, where each generator trap joined the existing generator gotchas rather than opening a new section; queued 2026-12-12 · chore/retro-test-hand-written-contracts · deferred 2026-12-12 · dequeued without implementation · links: 3 open, 0 materialized

### write-the-convention-with-the-practice

- **Statement:** When a change establishes a cross-app convention, write it into the repo guidance in that change instead of leaving it in one app's code.
- **Count:** 2 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-12 · Ad-hoc · generated-entity-contract-guards · Stop · `#194bd2` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#34968d` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the contract-guard materialization: `payments` followed the derive-from-generated-source practice for a full task before the rule was written, and the earlier zero-entity guard had already broken on the first generated entity; matched at the 2026-12-13 mfg-foundation analysis, where the JDL and ar-ly rules were written into `mfg/AGENTS.md` inside the change that established them; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end · links: 2 open, 0 materialized

### reconcile-a-branch-tip-with-its-merge-commit

- **Statement:** When a branch's pull request merges, compare its tip with the merge commit and port or park anything the merge left behind before the branch is deleted.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-14 · Ad-hoc · mfg-foundation-followups · Went well · `#991785` (open) · 2026-12-14 · Ad-hoc · mfg-foundation-followups · Continue · `#0920b4` (open) · 2026-12-14 · Ad-hoc · mfg-foundation-followups · Stop · `#ebf84f` (open)
- **Meta:** first_seen 2026-12-14 · implementation_ref — · notes new from the stranded mfg commit: the PR merged one commit short of the local tip, the commit reached no remote, and nothing recorded it; the tip was ported by cherry-pick onto current `origin/main` · links: 3 open, 0 materialized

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

## 2026-12-14 · Ad-hoc · mfg-foundation-followups

<!-- scanned: #dccc26 -->

**Headline:** Rescued the single commit that never reached `main` from the merged `feat/mfg` branch, ported it onto a fresh branch, and verified the port with the repo's own guards.

**Went well:**

- Prove where a branch ended before rewriting history: `df074f1`'s parent was the merge commit's second parent, so only that one commit was missing.
- Derive mfg's datastore host port by probing the host with `scripts/verify-datastore-ports.mjs` instead of counting apps, after 5434 turned out to be payments' from another worktree.
- Guard the federation contract by deriving the loaded remotes from the `loadRemote` calls in `routes.tsx` and `entities.tsx`, so a registration drift fails by name.
- Re-run the repo's own guards after porting (port script `OK`, 38 gateway tests, both app builds) instead of trusting the original commit.
- Fix the four guard gaps an independent review of the ported commit found, proving the strongest one by breaking mfg's dev URL on purpose and watching the new check fail.

**Continue:**

- Cherry-pick a stale branch tip onto current `origin/main` instead of pushing the branch its pull request already merged.
- Restore a shared worktree's branch after a short errand so the other session finds its checkout as it left it.

**Stop:**

- Leaving a commit only on a local branch after its pull request merges; nothing recorded it and it surfaced only when someone asked.
- Choosing a datastore host port by counting the apps before it: 5434 belonged to payments' dev database in another worktree and `backend:start` died on the collision.

## 2026-12-13 · Plan 11 · mfg-foundation

<!-- scanned: #eb9396 -->

**Headline:** The sixth application went from JDL to a wired, PostGIS-backed, bilingual microfrontend, and every generator trap it exposed is now written down.

**Went well:**

- Reuse the reference app's sign-in redirect fix instead of rediscovering it: the ported getLoginUrl returns a root-relative /sign-in.
- Dry-run a JDL before writing it: the first run surfaced the relationship syntax error in seconds instead of after a full regeneration.
- Register a remote before its routes exist, so the wiring guard fails on five named assertions instead of passing silently.
- Prove a database extension with real queries (postgis_version and SRID 4326) instead of an assertion that returns true.
- Record each generator trap in mfg/AGENTS.md beside the existing facts about the same generator, not in a new section.
- Write the JDL and ar-ly conventions into mfg/AGENTS.md in the change that established them.

**Continue:**

- Generate a new service and its entities in the same JDL pass: creation is the only moment the JDL can do it.
- Diff a new app against a reference app before porting its shell, so the port follows the reference implementation.
- Verify a delegated workstream with commands when it ends before running any.

**Stop:**

- Chain node -e one-liners inside double-quoted PowerShell: the shell expands $1 and $2, and a JSON repair silently corrupted the file.
- Treat a JDL languages list as proof the non-native bundle was generated: enableTranslation defaults to false.

## 2026-12-12 · Ad-hoc · generated-entity-contract-guards

<!-- scanned: #8fa6ab -->

**Headline:** Wrote the generated-entity contract guard convention into `AGENTS.md` after recon showed all four remotes already test hand-written landing links against the generated entity menu, and closed the deferred lesson's four sources.

**Went well:**

- Checking what the repo already did before writing the rule, and finding the guard existed in all four remotes, so the change stayed documentation-only.

**Continue:**

- Keeping the rule beside the generated-entity-test convention it extends instead of opening a new section.
- Compare a hand-written contract to the generated source it mirrors (`entities/menu.tsx`, `entities/routes.tsx`) instead of a frozen copy of the generator's output.

**Stop:**

- Leaving a cross-cutting convention unwritten while the practice ships in one app — the payments derive pattern had no repo rule, so the earlier zero-entity guard broke on the first generated entity.
