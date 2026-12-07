# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### test-hand-written-contracts-against-generated-source

- **Statement:** Guard hand-written federation contracts with tests that compare them to generated entity definitions.
- **Count:** 3 / threshold 2
- **Status:** deferred
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-card-remote-entries · Continue · `#97048b` (open) · 2026-12-06 · Ad-hoc · payments-entity-skill-validation · Stop · `#010a46` (open) · 2026-12-06 · Ad-hoc · payments-entity-skill-validation · Went well · `#1a08cf` (open) · 2026-12-06 · Ad-hoc · payments-landing-menu-drift · Continue · `#486cd1` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes revived at the 2026-12-06 payments-entity-skill-validation analysis; the payments landing guard asserted zero entity routes, so the first generated entity broke it; the payments-landing-menu-drift change implemented the derive-from-generated-source practice in `payments/` but the repo-wide rule is still unwritten · links: 4 open, 0 materialized

### single-app-jdl-generates-into-its-own-directory

- **Statement:** Keep a single-application JDL inside the app directory it targets, because the generator uses the JDL file's directory as the destination root.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-03 · Plan 8 · orders-microservice · Stop · `#200ce5`
- **Meta:** first_seen 2026-12-03 · implementation_ref — · notes new from the orders scaffold; target proposed, not implemented · links: 1 open, 0 materialized

### align-every-expiry-clock-that-ends-the-login

- **Statement:** When a login dies after idle time, measure the idle interval and align every expiry clock (gateway session timeout and IdP SSO idle) that ends the same login before changing config.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** —
- **Sources:** 2026-12-05 · Ad-hoc · dev-session-timeout · Went well · `#7ad921` (open) · 2026-12-05 · Ad-hoc · dev-session-timeout · Continue · `#1d2e7f` (open) · 2026-12-05 · Ad-hoc · dev-session-timeout · Stop · `#48e648` (open)
- **Meta:** first_seen 2026-12-05 · implementation_ref — · notes new from the dev-session-timeout fix; target not yet decided · links: 3 open, 0 materialized

### internal-app-card-links-come-from-the-remote

- **Statement:** Read an internal app card's menu from the remote's `landing-menu-links` payload, and treat an empty list as legitimate when the service has no gateway-reachable route.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `.opencode/skills/jhipster-create-microservice/references/gotchas.md`
- **Sources:** 2026-12-06 · Ad-hoc · payments-landing-menu-drift · Continue · `#c11b52` (open)
- **Meta:** first_seen 2026-12-06 · implementation_ref — · notes new from the payments card fix; target proposed, not implemented · links: 1 open, 0 materialized

### check-framework-config-metadata-before-property-changes

- **Statement:** Check the framework's configuration metadata for a renamed property when an env override is silently ignored, before editing the application config.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Went well · `#b833d8` (open) · 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Continue · `#92fac5` (open) · 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes · Stop · `#473185` (open)
- **Meta:** first_seen 2026-12-07 · implementation_ref — · notes Spring Boot 4.1 moved `spring.data.mongodb.*` to `spring.mongodb.*`; the compose env var was the outdated side, so the config edit was reverted after reading the metadata · links: 3 open, 0 materialized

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

## 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes

<!-- scanned: #7ef0b7 -->

**Headline:** Root-caused four docker-compose symptoms to a Boot 4 property rename, stale seeded service links and missing production assets, then fixed them and verified each against the built artifacts and the running stack.

**Went well:**

- Treating the store's `localhost` address as evidence and confirming the Boot 4 property move from the `spring-boot-mongodb-4.1.1` configuration metadata.
- Running the new changeset on a Testcontainers PostgreSQL and the store jar on the compose network before claiming the fixes worked.
- Proving the covers were in the built jar under `BOOT-INF/classes/static/content/images` instead of trusting the dev server.

**Continue:**

- Read the framework's configuration metadata when an env override is silently ignored.
- Verify a production asset from the built jar or container before calling it fixed.
- Check which host ports compose publishes before treating an unreachable service as a bug.

**Stop:**

- Renaming an app config key to match an env var without checking which property name the framework version binds.
- Assuming `npm run watch` proves production asset paths resolve.

## 2026-12-06 · Ad-hoc · payments-landing-menu-drift

<!-- scanned: #3be26d -->

**Headline:** Restored the throwaway `Payment` entity and made the payments app card derive its links from the generated entity menu, so the gateway card shows Payment and future entities need no manual edit.

**Went well:**

- Traced a source-missing entity to a deliberate throwaway cleanup and found the gitignored build still serving it.
- Drove the change through per-task implement and review loops, then caught the tracked coverage artifacts and a dropped assertion in the final review.
- Derived the card links from the generated entity menu, so the next generated entity needs no manual edit.

**Continue:**

- Compare a UI-visible entity against source and build output before assuming the source tree is the whole story.
- Assert guards against generated source instead of a hand-coded empty list.
- Check an internal card's link source — the remote's landing-menu-links payload — before treating 'No menu links' as a wiring bug.

**Stop:**

- Treating a flyout entry as proof the entity exists in source.
- Hand-maintaining a per-service contract the generator can produce.

## 2026-12-06 · Ad-hoc · payments-entity-skill-validation

<!-- scanned: #92f5b8 -->

**Headline:** Validated the entity sub-generator end to end in `payments` with a throwaway `Payment` entity — generator, Liquibase registration, 61/61 backend tests, ESLint and Prettier green — and surfaced that the hand-written landing guard fails as soon as payments has any entity.

**Went well:**

- Proved the generator's real output paths (`entities/payments/payment/` and `paymentsPayment.json`) before trusting the plan's guessed layout.
- Read per-class JUnit counts from the backend run instead of trusting the BUILD SUCCESSFUL line alone.
- Treated the drift-guard failure as the finding and left the hand-written landing spec untouched.

**Continue:**

- Derive generated file paths from an existing generated entity in a sibling app before writing existence checks.
- Pass `--force` with `--regenerate` when the entity generator would rewrite a needle file such as `master.xml`.

**Stop:**

- Writing acceptance paths from expectation where the microservice `clientRootFolder` prefix changes them.
- Assuming a throwaway validation leaves the suite green when a repo-level guard encodes the entity-free state.


