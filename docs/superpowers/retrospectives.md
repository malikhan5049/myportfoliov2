# Retrospectives

<!-- source_id = '#' + first 6 lowercase hex chars of SHA-1 over UTF-8 "<entry heading without the leading '## '>|<section>|<whitespace-normalized bullet text>"; section is Went well|Continue|Stop; whitespace-normalized = trimmed with internal runs of spaces collapsed to one space. -->

## Standing lessons

### keep-teardown-consistent-with-persistent-data

- **Statement:** When you make service data persistent, keep routine teardown non-destructive and expose a separate reset that removes volumes.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Stop · `#599219` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes new from the keycloak-persist-data fix; target proposed, not implemented · links: 1 open, 0 materialized

### single-app-jdl-generates-into-its-own-directory

- **Statement:** Keep a single-application JDL inside the app directory it targets, because the generator uses the JDL file's directory as the destination root.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-03 · Plan 8 · orders-microservice · Stop · `#200ce5`
- **Meta:** first_seen 2026-12-03 · implementation_ref — · notes new from the orders scaffold; target proposed, not implemented · links: 1 open, 0 materialized

### derive-datastore-host-ports-from-existing-services

- **Statement:** When adding a service that uses a datastore an earlier service already publishes, derive the next free host port and move every localhost connection URL with it.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-03 · Ad-hoc · orders-postgres-host-port · Went well · `#36c62e` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Went well · `#5fbb0c` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Continue · `#514aea` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Continue · `#83f893` (open) · 2026-12-03 · Ad-hoc · orders-postgres-host-port · Stop · `#a91465` (open)
- **Meta:** first_seen 2026-12-03 · implementation_ref — · notes new from the orders PostgreSQL host-port fix; the matching rule was added to the global jhipster-create-microservice skill, which is not an allowed repo-local materialization target · links: 5 open, 0 materialized

### align-every-expiry-clock-that-ends-the-login

- **Statement:** When a login dies after idle time, measure the idle interval and align every expiry clock (gateway session timeout and IdP SSO idle) that ends the same login before changing config.
- **Count:** 1 / threshold 2
- **Status:** candidate
- **Target:** —
- **Sources:** 2026-12-05 · Ad-hoc · dev-session-timeout · Went well · `#7ad921` (open) · 2026-12-05 · Ad-hoc · dev-session-timeout · Continue · `#1d2e7f` (open) · 2026-12-05 · Ad-hoc · dev-session-timeout · Stop · `#48e648` (open)
- **Meta:** first_seen 2026-12-05 · implementation_ref — · notes new from the dev-session-timeout fix; target not yet decided · links: 3 open, 0 materialized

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

## 2026-12-05 · Ad-hoc · dev-session-timeout

**Headline:** Root-caused local re-logins after ~30 minutes idle to the gateway WebSession and Keycloak SSO idle clocks, then raised both to 4 hours in dev config and in the running realm.

**Went well:**

- Correlated the reported ~30-minute idle failure with the two 30-minute clocks (Spring reactive session default and Keycloak `ssoSessionIdleTimeout`) before editing any config.
- Checked which compose project was actually running (`gateway-keycloak-1`) before choosing which realm copy to change.
- Applied the realm change through the Keycloak Admin API and read the values back, so the running instance matched the committed config without a data wipe.

**Continue:**

- Measure how long a session had been idle, and align every expiry clock (gateway session timeout and IdP SSO idle) that expires the same login, before changing config.
- Confirm a config change is picked up by the running instance, not just present in the file.

**Stop:**

- Raising only the IdP SSO timeout or only the gateway session timeout when both expire the same login.

## 2026-12-03 · Ad-hoc · orders-postgres-host-port

**Headline:** Moved orders' PostgreSQL from the gateway-colliding host port 5432 to 5433 and taught the microservice skill to derive the next free datastore host port.

**Went well:**

- Mapped every host-port reference with grep before editing so the port change and connection URLs stayed in sync.
- Kept container-internal and Kubernetes ports at the datastore default while moving only the host publish.
- Proved the skill edit with the same scenario before and after the change instead of trusting a read-back.

**Continue:**

- Derive the next free host port when an earlier service already publishes the same datastore.
- Update every localhost connection URL together with the published host port.

**Stop:**

- Reusing an earlier service datastore host port because both services use the same database engine.

## 2026-12-03 · Plan 8 · orders-microservice

**Headline:** Added the `orders` microservice (PostgreSQL + Liquibase, React microfrontend, `Order` entity) and wired it through the gateway, compose, Kubernetes, the service catalog and the docs.

**Went well:**

- Scaffolded the app JDL-first, then added the entity with the entity sub-generator so each step stayed with its own generator.
- Split the convergence checklist into four parallel batches partitioned by file ownership, so no batch edited another's files.

**Continue:**

- Re-run the browser build, Vitest, Gradle unit and integration tests, and the asset scripts as the final whole-branch verification.
- Check a suspected formatting or lint regression against a pristine HEAD copy before attributing it to the change.

**Stop:**

- Passing a root-level single-application JDL to jhipster jdl, which generates in place at the JDL file's directory.
- Treating a verification-gate timeout as a passing acceptance result.


