# MFG Offer Lifecycle Foundation (Plan 3a.5) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give `mfg` a governed offer lifecycle — a locked, observable hourly ingestion job behind the existing `SourceAdapter`, persisted import runs and rejections, materialized expiry/withdrawal timestamps with an append-only status history, and a read-time freshness TTL — without changing the consumer browse contracts built in Plan 3a.

**Architecture:** One new layered slice inside `mfg`: three repository classes own all new SQL (`OfferLifecycleRepository` for history/timestamps, `ImportRunRepository` for run/rejection persistence, `LifecycleLockRepository` for PostgreSQL session advisory locks); services own orchestration and transactions (`OfferIngestionService`, `OfferReconciliationService`, `OfferLifecycleService`, `OfferLifecycleMetrics`, `OfferLifecycleScheduler`). Existing `OfferImportService` gains an import-wide advisory lock, a per-offer transaction around upsert + child replacement, lifecycle timestamps/history, and timestamped withdrawal. Serving stays read-time safe: the existing `EXPIRY_FILTER` remains, with a new shared freshness-TTL predicate on the CORE serving queries.

**Tech Stack:** Java 21, Spring Boot 4.1.1 WebFlux, Spring Data R2DBC, PostgreSQL + PostGIS (Testcontainers `postgis/postgis:18-3.6`), Liquibase, Micrometer/Prometheus (already on classpath), JUnit 5 + AssertJ + WebTestClient, Reactor.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` § "Deferred architecture backlog — Plan 3a.5 (offer lifecycle)" (lines 421–463), implementing the owner decisions below. The governance ADR created in Task 1 records the rule revisions.

**Owner decisions settled 2026-12-20:**

- **Sources/cadence:** scheduled file-drop CSV, hourly default; real affiliate/partner feeds remain P1.
- **Archived:** soft history only (`expired_at`, `withdrawn_at`, `last_seen_at` + append-only `offer_status_history`); no offer row is deleted, no separate archive table, no purge.
- **Freshness SLA:** 7-day TTL for CORE offers (`mfg.lifecycle.freshness-ttl-days=7`, configurable); no-window / open-ended `valid_to` offers are not eternal.
- **Anonymous browse:** stays anonymous through the gateway via PR #32's GET-only permitAll; no gateway change in this slice.
- **Weekday/time-of-day windows:** informational only in 3a.5; enforcement/UTC-vs-Riyadh semantics stay P1.
- **Scale/dataset:** single `mfg` replica, demo scale; PostgreSQL session advisory locks, no ShedLock/leader election yet; builder/curator maintains demo seed, owner supplies production dataset later.

## Settled decisions for Plan 3a.5

1. **D3.5-1 — Governance ADR:** `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` revises "never a schedule", "freshness is a write-time guarantee only" and "`EXPIRED` is never written" while keeping "nothing is deleted"; design spec and `mfg/AGENTS.md` data-import rules are amended to match.
2. **D3.5-2 — Soft lifecycle truth:** `offer.expired_at`, `offer.withdrawn_at`, `offer.last_seen_at` are naive-UTC timestamps; `offer_status_history` is append-only with `(offer_id, from_status nullable, to_status, reason, occurred_at)`; reactivation clears `expired_at`/`withdrawn_at` and records the transition.
3. **D3.5-3 — Reconciliation:** an `ACTIVE` offer is materialized `EXPIRED` only when it has at least one window and **all** windows have a non-null `valid_to < now UTC`; no-window, open-ended and future-window offers are not expired by reconciliation. Already-`WITHDRAWN` rows with null `withdrawn_at` are stamped.
4. **D3.5-4 — Freshness guard:** every CORE serving query (`findNearby`, `findOnline`, `findServableById`) adds `o.last_verified_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => :freshness_ttl_days)`; existing `EXPIRY_FILTER` stays as the display safety net.
5. **D3.5-5 — Ingestion:** `OfferLifecycleScheduler` runs hourly (`mfg.lifecycle.cron`, default `0 0 * * * *`) when `mfg.lifecycle.enabled=true`; `OfferLifecycleService.runOnce(now)` takes a scheduler advisory lock, ingests `<mfg.lifecycle.drop-directory>/offers.csv` when present, then reconciles, and always releases the lock. Ingestion retries up to `max-attempts` total attempts with `retry-backoff` delay and persists one `import_run` row per invocation plus one `import_rejected_row` per rejection.
6. **D3.5-6 — Import serialization:** `OfferImportService.importOffers` holds a PostgreSQL advisory lock for the whole run; the upsert offer + replace children step is one transaction. Scheduled ingestion holds a separate scheduler lock so reconciliation never overlaps another scheduled invocation.
7. **D3.5-7 — Test profile:** `mfg/src/test/resources/config/application.yml` disables the scheduler (`mfg.lifecycle.enabled: false`) and sets `mfg.lifecycle.freshness-ttl-days: 3650` so fixed-date seed fixtures stay servable; freshness behaviour is proven by a dedicated IT overriding the TTL to 7 with relative timestamps.

## Global Constraints

- **No offer row is deleted.** Archival stays soft; no retention/purge change.
- **Timestamps are naive UTC wall clocks.** All new SQL compares against `now() AT TIME ZONE 'UTC'` and binds Java `Instant` values as `LocalDateTime.ofInstant(instant, ZoneOffset.UTC)`; never use plain `now()`.
- **SQL lives in `repository` classes** (`TechnicalStructureTest` forbids Persistence→Service); services orchestrate transactions with `TransactionalOperator` (already auto-configured; see PR #32).
- **Liquibase only:** new changelogs are date-prefixed `yyyyMMddHHmmss_<description>.xml` in `mfg/src/main/resources/config/liquibase/changelog/`, registered in `master.xml` before the incremental needle; include `<rollback>`. No raw DDL outside changelogs.
- **No entity regeneration:** `Offer`/`OfferDTO` follow the existing needle/field conventions; never regenerate `mfg` or edit `reactive-mf.jdl`.
- **Generated entity endpoints stay admin-only; public GET allowlist unchanged.** No gateway changes in this slice (PR #32 already permits anonymous GET `/services/mfg/api/offers/nearby` and `/services/mfg/api/public/**`).
- **Weekday/time-of-day windows stay informational**; no enforcement in this slice.
- **Single replica:** PostgreSQL session advisory locks only; no ShedLock/Quartz/leader election dependencies.
- **No UI/i18n change** in this slice; admin entity screens/DTOs may expose the new nullable lifecycle fields, but no new screen is required.
- **Test fixtures:** any new table must be added to `TestDataCleaner.PURGE_ORDER` in FK order, and tests that insert rows use relative timestamps.

## Review Focus

Five implied input/failure classes that the task tests must pin:

1. **Stale open-ended / no-window CORE offer** — a far-future or absent `valid_to` must not keep an unverified offer visible past the TTL; covered in Task 6 (`OfferFreshnessIT`).
2. **Re-import of a WITHDRAWN or EXPIRED offer** — reactivates to `ACTIVE`, clears `expired_at`/`withdrawn_at`, records one transition, and adds no duplicate history while already ACTIVE; covered in Task 4.
3. **Mixed/no windows during reconciliation** — only offers whose every window is bounded and past become `EXPIRED`; offers with a current, future, open-ended or no window stay `ACTIVE`; covered in Task 5.
4. **Failure after a brand-new offer upsert** — a child-insert failure must roll back the offer row, its timestamps/history and children together, not leave a windowless offer; covered in Task 3.
5. **Concurrent/stale lock** — a second scheduled run is skipped while the lock is held and the lock is released on success and failure so the next run proceeds; covered in Tasks 3 and 8.

---

## File Structure

**Create**

- `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` — governance ADR.
- `mfg/src/main/resources/config/liquibase/changelog/20261220100000_added_offer_lifecycle_columns.xml` — lifecycle columns + `offer_status_history`.
- `mfg/src/main/resources/config/liquibase/changelog/20261220100100_added_import_run_tables.xml` — `import_run` + `import_rejected_row`.
- `mfg/src/main/java/com/okta/developer/mfg/config/OfferLifecycleProperties.java` — `mfg.lifecycle.*` properties record.
- `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/ImportRunStatus.java` — `RUNNING, SUCCEEDED, FAILED`.
- `mfg/src/main/java/com/okta/developer/mfg/repository/LifecycleLockRepository.java` — advisory lock acquire/try/release on a dedicated connection.
- `mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java` — history insert, withdrawal/expiry/stamp SQL.
- `mfg/src/main/java/com/okta/developer/mfg/repository/ImportRunRepository.java` — run/rejected-row persistence.
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferReconciliationService.java` and `ReconciliationReport.java`.
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionService.java` and `ImportRunOutcome.java`.
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java` and `LifecycleRunSummary.java`.
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetrics.java`.
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleScheduler.java`.
- Tests: `OfferLifecycleSchemaIT`, `LifecycleLockRepositoryIT`, `OfferReconciliationServiceIT`, `OfferFreshnessIT`, `ImportRunRepositoryIT`, `OfferIngestionServiceIT`, `OfferLifecycleMetricsTest`, `OfferLifecycleServiceIT`, `OfferLifecycleServiceTest`, `OfferLifecyclePropertiesTest`.

**Modify**

- `mfg/src/main/resources/config/liquibase/master.xml` — register both changelogs before line 46 needle.
- `mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java`, `service/dto/OfferDTO.java` — lifecycle fields.
- `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` — import advisory lock, per-offer transaction, `last_seen_at`/history/withdrawal changes, new constructor deps.
- `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java` — withdrawal-only exit 0.
- `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java`, `OfferDetailRepository.java` — freshness predicate and TTL parameter.
- `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`, `service/browse/PublicCatalogueService.java` — pass configured TTL.
- `mfg/src/main/java/com/okta/developer/mfg/MfgApp.java` — register `OfferLifecycleProperties`.
- `mfg/src/main/resources/config/application.yml` and `mfg/src/test/resources/config/application.yml` — lifecycle config defaults/test overrides.
- `mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java` — purge order + Javadoc.
- Existing tests: `OfferImportServiceIT`, `WithdrawalScopeIT`, `ReferenceKeyIndexTest`, `BranchSpatialRepositoryIT`, `OfferDetailResourceIT` (and any call sites surfaced by compile), `OfferImportRunnerTest`.
- `docs/superpowers/specs/2026-12-12-mfg-design.md`, `mfg/AGENTS.md` — governance rule amendments.

---

### Task 1: Governance ADR and rule amendments

**Files:**

- Create: `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`
- Modify: `docs/superpowers/specs/2026-12-12-mfg-design.md` (D7 lines ~242–248; add "Plan 3a.5 decisions (2026-12-20)" after D7/Plan 2 decisions; update 3a.5 backlog status wording)
- Modify: `mfg/AGENTS.md` (Data import rules lines ~34–37)

**Interfaces:**

- Produces: the governance rules the later tasks implement; no code interfaces.

- [ ] **Step 1: Write the ADR**

Create `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` with sections: Context, Decision, Superseded rules, Consequences, Owner decisions (2026-12-20). Record verbatim: schedule allowed via the DB-locked hourly job (admin endpoint and `--mfg.import.dir` runner remain); import lock + per-offer transaction; read-time freshness TTL of 7 days for CORE offers; materialized `EXPIRED`/`withdrawn_at` with read-time `EXPIRY_FILTER` retained as display safety net; append-only `offer_status_history`; soft archive only; weekday/time windows informational; single replica PostgreSQL advisory locks; hourly file-drop CSV first source; runner exits 0 on withdrawal-only success.

- [ ] **Step 2: Amend the design spec**

In D7, replace the "never a schedule" sentence (line 240) with a reference to the ADR and the locked lifecycle job; add a "Plan 3a.5 decisions (2026-12-20)" subsection near the Plan 2 decisions recording D3.5-1…D3.5-7 from this plan. Keep the existing "nothing is deleted" rule; note `EXPIRED` is now materialized by reconciliation but still computed read-time by `EXPIRY_FILTER` as safety net; note `last_verified_at` freshness is now also a read-time TTL for CORE offers.

- [ ] **Step 3: Amend `mfg/AGENTS.md` Data import rules**

Update lines 34, 36, 37 and add a schedule/ADR line:

- line 34: replace "**Never add a schedule**..." with the allowed trigger list — admin endpoint, `--mfg.import.dir` runner, and the DB-locked `OfferLifecycleScheduler`; update runner exit-code sentence to "exits 0 when it imported or withdrew at least one offer and 1 only when it changed nothing or threw";
- line 36: keep write-time provenance rule and add "CORE serving queries also require `last_verified_at >= now UTC - freshness-ttl-days` (7 days default)";
- line 37: replace "`EXPIRED` ... is never written to `status`" with "reconciliation writes `EXPIRED`/`expired_at` for offers whose windows are all in the past; read-time `EXPIRY_FILTER` remains the display safety net; withdrawal stamps `withdrawn_at`; `offer_status_history` is append-only; no `offer` row is deleted"; note per-offer upsert + child replacement is one transaction and imports are serialized by an advisory lock.

- [ ] **Step 4: Verify docs and commit**

Run: `npx prettier --check mfg/AGENTS.md docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md docs/superpowers/specs/2026-12-12-mfg-design.md`
Expected: no new formatting warnings (pre-existing root failures are out of scope). Then grep the ADR and `mfg/AGENTS.md` for `hourly`, `freshness`, `offer_status_history`, `withdrawn`. Commit:

```bash
git add docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md docs/superpowers/specs/2026-12-12-mfg-design.md mfg/AGENTS.md
git commit -m "docs(mfg): add offer lifecycle governance ADR and amend import rules"
```

---

### Task 2: Lifecycle schema, entity/DTO fields, import-run tables

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261220100000_added_offer_lifecycle_columns.xml`
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261220100100_added_import_run_tables.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (before line 46 needle)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java` (field needle ~138, accessor needle ~594, `toString`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/dto/OfferDTO.java` (fields ~L22–77, accessors, `toString`)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java` (`PURGE_ORDER`, Javadoc FK list)
- Test: `mfg/src/test/java/com/okta/developer/mfg/OfferLifecycleSchemaIT.java`

**Interfaces:**

- Produces: columns `offer.expired_at`, `offer.withdrawn_at`, `offer.last_seen_at` (all nullable `timestamp without time zone`); tables `offer_status_history(id, offer_id, from_status, to_status, reason, occurred_at)`, `import_run(id, source_name, status, started_at, finished_at, rows_read, offers_created, offers_updated, offers_withdrawn, rows_rejected, attempts, error_message)`, `import_rejected_row(id, run_id, row_number, offer_key, reasons)`; `Offer`/`OfferDTO` getters/setters `getExpiredAt/setExpiredAt`, `getWithdrawnAt/setWithdrawnAt`, `getLastSeenAt/setLastSeenAt` typed `Instant`.

- [ ] **Step 1: Write the failing schema IT**

Create `OfferLifecycleSchemaIT` (`@IntegrationTest`, autowire `DatabaseClient db`):

- `offer_lifecycle_columns_and_status_history_exist()`: query `information_schema.columns` for `table_name='offer'` and column names `expired_at, withdrawn_at, last_seen_at`; assert exactly those three; query `information_schema.tables` for `offer_status_history`; assert `to_status`/`reason`/`occurred_at` NOT NULL and `fk_offer_status_history__offer_id` exists in `information_schema.table_constraints`.
- `import_run_tables_exist()`: assert tables `import_run` and `import_rejected_row` exist and FK `fk_import_rejected_row__import_run_id` exists.

- [ ] **Step 2: Run it to verify RED**

Run from `mfg/`: `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.OfferLifecycleSchemaIT" -x webapp -x webapp_test --console=plain`
Expected: FAIL (columns/tables absent).

- [ ] **Step 3: Add Liquibase changelogs and register them**

Changelog 1 (`20261220100000_added_offer_lifecycle_columns.xml`): `<addColumn tableName="offer">` for `expired_at`, `withdrawn_at`, `last_seen_at` type `${datetimeType}`; `<createTable tableName="offer_status_history">` with id `bigint autoIncrement startWith 1500` PK, `offer_id bigint NOT NULL`, `from_status varchar(255)`, `to_status varchar(255) NOT NULL`, `reason varchar(255) NOT NULL`, `occurred_at ${datetimeType} NOT NULL`; FK `fk_offer_status_history__offer_id` → `offer(id)`; index `idx_offer_status_history__offer_id_occurred_at` on `(offer_id, occurred_at)`; rollback drops index, FK, table and columns.

Changelog 2 (`20261220100100_added_import_run_tables.xml`): `import_run` columns as in Interfaces with defaults `0` on count columns, `error_message varchar(1024)`, id PK startWith 1500; `import_rejected_row` columns as in Interfaces, `reasons varchar(2048) NOT NULL`; FK `fk_import_rejected_row__import_run_id`; indexes `idx_import_run__started_at(started_at)` and `idx_import_rejected_row__run_id(run_id)`; rollback drops index/tables.

Register both in `master.xml` before `<!-- jhipster-needle-liquibase-add-incremental-changelog` (line 46) using the existing `relativeToChangelogFile="false"` include style.

- [ ] **Step 4: Add Offer/DTO fields and cleanup order**

In `Offer.java` add at the needle: `@Column("expired_at") private Instant expiredAt;`, `@Column("withdrawn_at") private Instant withdrawnAt;`, `@Column("last_seen_at") private Instant lastSeenAt;` plus standard getters/setters and `toString` entries. Mirror the same three fields/getters/setters/`toString` in `OfferDTO.java`.

In `TestDataCleaner.PURGE_ORDER` add `"offer_status_history"` before `"offer"`, and append `"import_rejected_row", "import_run"` at the end (children before parent); update its Javadoc FK list to mention `offer_status_history -> offer` and `import_rejected_row -> import_run`.

- [ ] **Step 5: Run the schema IT to verify GREEN**

Run: `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.OfferLifecycleSchemaIT" -x webapp -x webapp_test --console=plain`
Expected: PASS. Also run `.\gradlew.bat compileJava compileTestJava -x webapp -x webapp_test --console=plain` to catch DTO mapper compile issues. Commit:

```bash
git add mfg/src/main/resources/config/liquibase/master.xml mfg/src/main/resources/config/liquibase/changelog/20261220100000_added_offer_lifecycle_columns.xml mfg/src/main/resources/config/liquibase/changelog/20261220100100_added_import_run_tables.xml mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java mfg/src/main/java/com/okta/developer/mfg/service/dto/OfferDTO.java mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java mfg/src/test/java/com/okta/developer/mfg/OfferLifecycleSchemaIT.java
git commit -m "feat(mfg): add lifecycle columns and import run tables"
```

---

### Task 3: Advisory lock repository and whole-offer transaction

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/LifecycleLockRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (constructor, `importOffers`, `persist`, `replaceChildren`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/LifecycleLockRepositoryIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/ReferenceKeyIndexTest.java` (new constructor deps)

**Interfaces:**

- Consumes: `DatabaseClient`/`ConnectionFactory` (R2DBC), `TransactionalOperator`.
- Produces `LifecycleLockRepository`:
  - `public static final long IMPORT_LOCK_KEY = 720261220L;`
  - `public static final long SCHEDULER_LOCK_KEY = 720261221L;`
  - `public Mono<LockHandle> acquire(long key)` — blocking `SELECT pg_advisory_lock(:key)` on a dedicated connection, held until release.
  - `public Mono<LockHandle> tryAcquire(long key)` — `SELECT pg_try_advisory_lock(:key)`; returns empty when another session holds it.
  - `public Mono<Void> release(LockHandle handle)` — runs `SELECT pg_advisory_unlock(:key)` on the **same** connection then closes it (pooled connections must never return with a session lock still held).
  - `LockHandle` is an opaque type owned by the repository.
- Produces `OfferImportService.importOffers(SourceAdapter)` holding `LifecycleLockRepository.acquire(IMPORT_LOCK_KEY)` for the whole run and wrapping the offer upsert + `replaceChildren` chain in one `tx.transactional(...)`; `replaceChildren` keeps its delete→insert→warn body without its own transaction wrapper.

- [ ] **Step 1: Write the failing tests**

`LifecycleLockRepositoryIT` (`@IntegrationTest`, autowire `LifecycleLockRepository locks`):

```java
@Test
void tryAcquire_is_exclusive_and_release_frees_the_lock() {
    var first = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block();
    assertThat(first).isNotNull();
    assertThat(locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block()).isNull();
    locks.release(first).block();
    var second = locks.tryAcquire(LifecycleLockRepository.IMPORT_LOCK_KEY).block();
    assertThat(second).isNotNull();
    locks.release(second).block();
}
```

In `OfferImportServiceIT` add `failed_child_replacement_rolls_back_a_new_offer_upsert`: import a new key with a valid row and a 300-char `eligibility_text_en` (reuse the existing oversized-value pattern from `failed_child_replacement_keeps_the_offers_previous_window_and_rule`); assert the import throws and `SELECT count(*) FROM offer WHERE offer_key = :key` is `0` (before this task the offer row remains because only `replaceChildren` was transactional).

- [ ] **Step 2: Run both to verify RED**

Run from `mfg/`: `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.repository.LifecycleLockRepositoryIT" --tests "com.okta.developer.mfg.service.importer.OfferImportServiceIT" -x webapp -x webapp_test --console=plain`
Expected: lock IT fails (class missing / compile), new-rollback test fails with offer count 1.

- [ ] **Step 3: Implement `LifecycleLockRepository` and rework `OfferImportService` transactions/lock**

Implement `LifecycleLockRepository` with `ConnectionFactory` (constructor injection), using `connectionFactory.create()` once per acquire; bind `:key` as `long`; on failed `tryAcquire`, close the connection and return `Mono.empty()`; `release` must unlock then always close in `doFinally`/error path. Annotate `@Repository`.

In `OfferImportService`:

- add constructor deps `LifecycleLockRepository locks` (and later Task 4 adds `OfferLifecycleRepository lifecycle`; update `ReferenceKeyIndexTest` mocks accordingly);
- wrap the body of `importOffers(SourceAdapter)` in the import lock and release on complete/error/cancel (e.g. `Mono.usingWhen(locks.acquire(IMPORT_LOCK_KEY), ...)`); keep `Mono.defer` + `Run` creation inside;
- in `persist`, change the offer step to `tx.transactional(upsert(draft, merchantId, branchId, verifiedAt, run).flatMap(offer -> replaceChildren(offer, draft, resolved, adapterWarnings, run)))` (merchant/branch upsert stay outside);
- remove the `tx.transactional(...)` wrapper from `replaceChildren` so there is one transaction boundary per offer.

- [ ] **Step 4: Run tests to verify GREEN and commit**

Run the two tests above plus `ReferenceKeyIndexTest` and existing `OfferImportServiceIT`; expected all PASS (existing child-replacement rollback still passes under the new outer transaction). Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/LifecycleLockRepository.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/test/java/com/okta/developer/mfg/repository/LifecycleLockRepositoryIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/ReferenceKeyIndexTest.java
git commit -m "feat(mfg): serialize imports and make per-offer upsert transactional"
```

---

### Task 4: Lifecycle history repository, `last_seen_at`, timestamped withdrawal

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (`persist`, `upsert`, `withdrawMissing`, `withdrawTier`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/WithdrawalScopeIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/ReferenceKeyIndexTest.java`

**Interfaces:**

- Produces `OfferLifecycleRepository` (`@Repository`, constructor takes `DatabaseClient`; converts `Instant` binds via `LocalDateTime.ofInstant(instant, ZoneOffset.UTC)`):
  - `public static final String REASON_IMPORT = "IMPORT";`
  - `public static final String REASON_WITHDRAWN_MISSING = "WITHDRAWN_MISSING";`
  - `public static final String REASON_WINDOWS_EXPIRED = "WINDOWS_EXPIRED";`
  - `public Mono<Void> appendStatusHistory(long offerId, OfferStatus fromStatus, OfferStatus toStatus, String reason, Instant occurredAt)` — `INSERT INTO offer_status_history (offer_id, from_status, to_status, reason, occurred_at) ...` with `from_status` nullable.
  - `public Flux<Long> markWithdrawnMissing(SourceTier sourceTier, Set<String> presentKeys, Instant now)` — `UPDATE offer SET status='WITHDRAWN', withdrawn_at = COALESCE(withdrawn_at, :now) WHERE source_tier=:tier AND status='ACTIVE' [AND offer_key NOT IN (:seenKey0…)] RETURNING id`; dynamic `NOT IN` built identically to the existing `withdrawTier` code and omitted when `presentKeys` is empty; return row ids.
- Consumer `OfferImportService` behavior:
  - `persist` uses `Instant seenAt = Instant.now()`; accepted upserts set `offer.setLastSeenAt(seenAt)`, clear `expiredAt` and `withdrawnAt`, and on save append history `null → ACTIVE` (new offer) or `previousStatus → ACTIVE` (existing non-ACTIVE offer) with `REASON_IMPORT` and `seenAt`; an already-ACTIVE offer gets no history row.
  - `withdrawTier` runs `markWithdrawnMissing` and the per-id `appendStatusHistory(ACTIVE, WITHDRAWN, REASON_WITHDRAWN_MISSING, now)` inside one `tx.transactional(...)`, counts ids to update `run.withdrawn`, and writes no history when zero rows changed.

- [ ] **Step 1: Write failing tests**

Add to `OfferImportServiceIT`:

```java
@Test
void import_sets_last_seen_at_and_records_initial_history() throws Exception {
    importRows("lifecycle-initial.csv", row("lifecycle-history-probe"));
    assertThat(countByKey("SELECT count(*) FROM offer WHERE offer_key = :key AND last_seen_at IS NOT NULL", "lifecycle-history-probe")).isEqualTo(1);
    assertThat(countByKey("SELECT count(*) FROM offer_status_history h JOIN offer o ON o.id = h.offer_id WHERE o.offer_key = :key AND h.from_status IS NULL AND h.to_status = 'ACTIVE' AND h.reason = 'IMPORT'", "lifecycle-history-probe")).isEqualTo(1);
}
```

Add `reimport_of_an_active_offer_does_not_duplicate_history` (import same key twice; history count remains 1, `last_seen_at` not null) and `withdrawn_offer_reimport_records_reactivation_and_clears_timestamps` (import, withdraw by re-importing a different key for same tier, re-import original; assert status ACTIVE, `withdrawn_at IS NULL`, `expired_at IS NULL`, history has `ACTIVE→WITHDRAWN` and `WITHDRAWN→ACTIVE` rows). Add to `WithdrawalScopeIT`: `withdrawal_stamps_withdrawn_at_and_records_history` (status WITHDRAWN, `withdrawn_at IS NOT NULL`, one history row `ACTIVE→WITHDRAWN` reason `WITHDRAWN_MISSING`).

- [ ] **Step 2: Run to verify RED**

Run: `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.service.importer.OfferImportServiceIT" --tests "com.okta.developer.mfg.service.importer.WithdrawalScopeIT" -x webapp -x webapp_test --console=plain`
Expected: new tests fail (history/timestamps absent; old withdrawal path writes no history/withdrawn_at).

- [ ] **Step 3: Implement repository and import-service changes**

Create `OfferLifecycleRepository` with the two methods above; inject it into `OfferImportService` (alongside `LifecycleLockRepository`). Rework `upsert` to capture the previous status (find-by-id optional pattern using `Optional`/`switchIfEmpty`), apply draft + set `lastSeenAt(seenAt)`, clear `expiredAt`/`withdrawnAt`, save, then append history conditionally as described. Rework `withdrawTier` to call the repository inside `tx.transactional(...)` as described; delete the old inline SQL. Update `ReferenceKeyIndexTest` with mocks for the new repository/lock deps.

- [ ] **Step 4: Run tests to verify GREEN and commit**

Run the same two test classes plus `ImportContractIT` and `ReferenceKeyIndexTest`; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/WithdrawalScopeIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/ReferenceKeyIndexTest.java
git commit -m "feat(mfg): record offer status history and lifecycle timestamps"
```

---

### Task 5: Reconciliation service — materialize expiry and stamp withdrawals

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/ReconciliationReport.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferReconciliationService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferReconciliationServiceIT.java`

**Interfaces:**

- Extends `OfferLifecycleRepository`:
  - `public Flux<Long> expireOffersWithAllWindowsPast(Instant now)`:
    ```sql
    UPDATE offer o
       SET status = 'EXPIRED', expired_at = :now
     WHERE o.status = 'ACTIVE'
       AND EXISTS (SELECT 1 FROM offer_window w WHERE w.offer_id = o.id)
       AND NOT EXISTS (
           SELECT 1 FROM offer_window w
            WHERE w.offer_id = o.id
              AND (w.valid_to IS NULL OR w.valid_to >= :now)
       )
    RETURNING o.id
    ```
  - `public Mono<Integer> stampWithdrawnAt(Instant now)` — `UPDATE offer SET withdrawn_at = :now WHERE status = 'WITHDRAWN' AND withdrawn_at IS NULL` returning `rowsUpdated()`.
- `public record ReconciliationReport(int expired, int withdrawnStamped)`.
- `OfferReconciliationService` (`@Service`, constructor `(OfferLifecycleRepository lifecycle, TransactionalOperator tx)`):
  - `public Mono<ReconciliationReport> reconcile(Instant now)` — one `tx.transactional(...)`: `expireOffersWithAllWindowsPast(now).flatMap(id -> lifecycle.appendStatusHistory(id, OfferStatus.ACTIVE, OfferStatus.EXPIRED, OfferLifecycleRepository.REASON_WINDOWS_EXPIRED, now)).count()` then `stampWithdrawnAt(now).map(stamped -> new ReconciliationReport(Math.toIntExact(expired), stamped))`.

- [ ] **Step 1: Write the failing IT**

`OfferReconciliationServiceIT` (`@IntegrationTest`, autowire `OfferReconciliationService reconciliation`, `DatabaseClient db`, `TestDataCleaner cleaner`; `@BeforeEach` purge, `@AfterEach` purge). Use `Fixtures.insertMerchant/insertOffer/insertWindow` with `Instant now = Instant.parse("2026-12-20T12:00:00Z")` and `LocalDateTime at = LocalDateTime.ofInstant(now, ZoneOffset.UTC)`. Insert:

- `recon-expired` ACTIVE with window `[null, at.minusDays(1)]`;
- `recon-current` ACTIVE with window `[at.minusHours(1), at.plusHours(1)]`;
- `recon-future` ACTIVE with window `[at.plusDays(1), at.plusDays(2)]`;
- `recon-open` ACTIVE with window `[at.minusDays(1), null]`;
- `recon-none` ACTIVE with no window;
- `recon-withdrawn` status WITHDRAWN with `withdrawn_at` null.
  Test asserts `report.expired() == 1`, `report.withdrawnStamped() == 1`, statuses (`ACTIVE` for current/future/open/none; `EXPIRED` for expired), `expired_at` not null on expired, history row `ACTIVE→EXPIRED` reason `WINDOWS_EXPIRED`, `withdrawn_at` set on withdrawn, then a second `reconcile(now)` returns `(0,0)` and history count stays 1.

- [ ] **Step 2: Run to verify RED**

Run: `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.service.lifecycle.OfferReconciliationServiceIT" -x webapp -x webapp_test --console=plain`
Expected: FAIL (class/methods absent).

- [ ] **Step 3: Implement repository methods and service**

Add the two SQL methods to `OfferLifecycleRepository` (bind `now` as `LocalDateTime.ofInstant(now, ZoneOffset.UTC)`; `expireOffersWithAllWindowsPast` maps returned `id` column). Create the record and service exactly per Interfaces; annotate `@Service`.

- [ ] **Step 4: Run to verify GREEN and commit**

Run the IT; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/ReconciliationReport.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferReconciliationService.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferReconciliationServiceIT.java
git commit -m "feat(mfg): reconcile expired offers and stamp withdrawals"
```

---

### Task 6: Lifecycle properties and read-time freshness TTL

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/config/OfferLifecycleProperties.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/MfgApp.java` (line 24 `@EnableConfigurationProperties`)
- Modify: `mfg/src/main/resources/config/application.yml` (`mfg:` block L226–233) and `mfg/src/test/resources/config/application.yml`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java`, `OfferDetailRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`, `service/browse/PublicCatalogueService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferLifecyclePropertiesTest.java`, `mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java`, update `BranchSpatialRepositoryIT.java`, `OfferDetailResourceIT.java` if call sites change

**Interfaces:**

- `OfferLifecycleProperties` record in `com.okta.developer.mfg.config`, `@ConfigurationProperties(prefix = "mfg.lifecycle")`, registered in `MfgApp`:
  ```java
  public record OfferLifecycleProperties(
      @DefaultValue("true") boolean enabled,
      @DefaultValue("0 0 * * * *") String cron,
      @DefaultValue("") String dropDirectory,
      @DefaultValue("7") int freshnessTtlDays,
      @DefaultValue("3") int maxAttempts,
      @DefaultValue("PT30S") Duration retryBackoff
  ) { /* validate freshnessTtlDays >= 1, maxAttempts >= 1, retryBackoff non-null/positive; null dropDirectory -> "" */ }
  ```
- Main `application.yml` under `mfg:` adds:
  ```yaml
  lifecycle:
    enabled: true
    cron: '0 0 * * * *'
    drop-directory: ''
    freshness-ttl-days: 7
    max-attempts: 3
    retry-backoff: PT30S
  ```
  Test `application.yml` adds top-level `mfg: { lifecycle: { enabled: false, freshness-ttl-days: 3650 } }` (or nested block) so tests never schedule in the background and fixed seed dates remain servable.
- `BranchSpatialRepository` adds package-private `static final String FRESHNESS_FILTER = "AND o.last_verified_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))"`; method signatures become:
  - `public Flux<OfferSummary> findNearby(NearbyQuery query, int freshnessTtlDays)`
  - `public Flux<OfferSummary> findOnline(NearbyQuery query, int freshnessTtlDays)`
    and bind `freshness_ttl_days` on both queries.
- `OfferDetailRepository`:
  - `public Mono<OfferDetail> findServableById(Long id, int freshnessTtlDays)`; add `%s` freshness placeholder using `BranchSpatialRepository.FRESHNESS_FILTER` and bind `freshness_ttl_days`.
- `OfferSearchService` ctor `(BranchSpatialRepository spatial, OfferLifecycleProperties properties)` calls `spatial.findNearby(query, properties.freshnessTtlDays())` / `findOnline(...)`.
- `PublicCatalogueService` ctor adds `OfferLifecycleProperties properties`; `offerDetail(Long)` calls `offerDetails.findServableById(offerId, properties.freshnessTtlDays())`.

- [ ] **Step 1: Write failing tests**

`OfferLifecyclePropertiesTest` (plain JUnit): constructs record with defaults/valid values; asserts validation throws `IllegalArgumentException` for `freshnessTtlDays=0`, `maxAttempts=0`, `retryBackoff=Duration.ZERO`, and blank/null dropDirectory normalized to `""`.

`OfferFreshnessIT` (`@IntegrationTest`, `@TestPropertySource(properties = "mfg.lifecycle.freshness-ttl-days=7")`, autowire `WebTestClient` with `@AutoConfigureWebTestClient`, `OfferSearchService`/`OfferDetailRepository` or use `BranchSpatialRepository`, `DatabaseClient`, `TestDataCleaner`; relative times `LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC)`):

- Insert one merchant/branch and probe CORE offers: fresh (`last_verified_at = now.minusDays(1)`, window `valid_to = now.plusDays(30)`), stale (`last_verified_at = now.minusDays(8)`, same far-future `valid_to`), fresh-open-ended (`last_verified_at = now.minusDays(1)`, window `valid_to = null`), stale-no-window (`last_verified_at = now.minusDays(8)`, no window).
- Assert detail endpoint `GET /api/public/offers/{id}` returns 200 for fresh and fresh-open-ended, 404 for stale and stale-no-window; assert `BranchSpatialRepository.findNearby(query, 7)`/`findOnline(query, 7)` include only fresh ones (and `findNearby(..., 3650)` would include stale if needed to prove TTL drives it).
- Update `BranchSpatialRepositoryIT` helper call sites to pass a constant `TTL_DAYS = 3650` (so fixed-date seed/probe tests stay stable) and `OfferDetailResourceIT`/other callers compile; add/confirm existing expiry tests still pass.

- [ ] **Step 2: Run to verify RED**

Run: `.\gradlew.bat test --tests "com.okta.developer.mfg.config.OfferLifecyclePropertiesTest" -x webapp -x webapp_test` and `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.OfferFreshnessIT" -x webapp -x webapp_test --console=plain`
Expected: compile/RED (properties/freshness filter absent; stale probes served).

- [ ] **Step 3: Implement properties, config, and freshness predicates**

Create `OfferLifecycleProperties` (follow `PublicRateLimitProperties` style: `@DefaultValue`, compact constructor validation, no `@Component`), add it to `MfgApp`'s `@EnableConfigurationProperties` list, add the main/test YAML blocks. Add `FRESHNESS_FILTER` and TTL params/binds to `BranchSpatialRepository` (include `%s` placeholder in both SQL constants before optional filters; bind `freshness_ttl_days` as Integer) and `OfferDetailRepository`; inject `OfferLifecycleProperties` into `OfferSearchService` and `PublicCatalogueService` and pass `freshnessTtlDays()`; update existing direct call sites/tests.

- [ ] **Step 4: Run tests to verify GREEN and commit**

Run `OfferLifecyclePropertiesTest`, `OfferFreshnessIT`, `BranchSpatialRepositoryIT`, `OfferSearchBrowseIT`, `OfferDetailResourceIT`, `OfferNearbyResourceIT`, `PublicCatalogueResourceIT`; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/config/OfferLifecycleProperties.java mfg/src/main/java/com/okta/developer/mfg/MfgApp.java mfg/src/main/resources/config/application.yml mfg/src/test/resources/config/application.yml mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java mfg/src/test/java/com/okta/developer/mfg/config/OfferLifecyclePropertiesTest.java mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java
git commit -m "feat(mfg): enforce read-time CORE offer freshness TTL"
```

---

### Task 7: Import run persistence, ingestion retries/backoff, and lifecycle metrics

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/ImportRunStatus.java` (`RUNNING, SUCCEEDED, FAILED`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/ImportRunRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/ImportRunOutcome.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetrics.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/ImportRunRepositoryIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionServiceIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetricsTest.java`

**Interfaces:**

- `ImportRunRepository` (`@Repository`, constructor `DatabaseClient`):
  - `public Mono<Long> startRun(String sourceName, Instant startedAt)` — INSERT `import_run (source_name, status, started_at)` values `(name, 'RUNNING', startedAt)` RETURNING id.
  - `public Mono<Void> finishRun(long runId, ImportRunStatus status, Instant finishedAt, int rowsRead, int offersCreated, int offersUpdated, int offersWithdrawn, int rowsRejected, int attempts, String errorMessage)` — UPDATE row.
  - `public Mono<Void> insertRejectedRow(long runId, int rowNumber, String offerKey, List<String> reasons)` — INSERT `import_rejected_row (run_id, row_number, offer_key, reasons)` with `String.join(" | ", reasons)`.
- `ImportRunOutcome` record: `(long runId, ImportRunStatus status, int attempts, ImportReport report, String errorMessage)`; `report` is null on failure.
- `OfferIngestionService` (`@Service`, constructor `(OfferImportService imports, ImportRunRepository runs, OfferLifecycleProperties properties)`):
  - `public Mono<ImportRunOutcome> ingest(SourceAdapter adapter, String sourceName)` — start a run with `Instant.now()`; retry `imports.importOffers(adapter)` up to `properties.maxAttempts()` total attempts with `Mono.delay(properties.retryBackoff())` between failures, counting attempts; wrap the import attempt in `subscribeOn(Schedulers.boundedElastic())` because `CsvOfferSourceAdapter` parses synchronously; on success finish `SUCCEEDED` with `rowsRead/created/updated/sum(withdrawnByTier non-null)/rejected` and attempts, insert each report rejection, return outcome; on final failure finish `FAILED` with zero counts, attempts, error message truncated to 1024 chars, return failed outcome (do not throw to the caller).
- `OfferLifecycleMetrics` (`@Component`, constructor `MeterRegistry`):
  - `public void recordIngestion(String outcome, ImportReport report)` — increment counters `mfg.lifecycle.ingest.runs` tag `outcome`; when report != null increment `mfg.lifecycle.ingest.offers` tags `outcome=created|updated|withdrawn|rejected` by corresponding counts (withdrawn summed across tiers).
  - `public void recordIngestionSkipped(String outcome)` — increment `mfg.lifecycle.ingest.runs` tag `outcome` (`SKIPPED`/`LOCKED`).
  - `public void recordReconciliation(ReconciliationReport report)` — increment `mfg.lifecycle.reconcile.offers` tags `outcome=expired` and `outcome=withdrawn_stamped`.

- [ ] **Step 1: Write failing tests**

`ImportRunRepositoryIT` (`@IntegrationTest`, autowire `ImportRunRepository runs`, `DatabaseClient db`, `TestDataCleaner cleaner`): start run, finish `SUCCEEDED` with sample counts, insert rejected row with reasons `List.of("missing city", "bad url")`; assert `import_run` columns/values and `import_rejected_row` has `reasons = "missing city | bad url"`. Test `FAILED` finish stores `error_message`.

`OfferIngestionServiceIT` (`@IntegrationTest`, `@TestPropertySource(properties = {"mfg.lifecycle.max-attempts=3", "mfg.lifecycle.retry-backoff=PT0.01S"})`, autowire `OfferIngestionService ingestion`, `DatabaseClient db`, `TestDataCleaner cleaner`; use `ListSourceAdapter`/`SourceRow.Valid` + `Drafts.of` or a tiny custom `SourceAdapter` returning `Flux.defer` and counting subscriptions):

- success run persists one `SUCCEEDED` run row with counts and one rejected row per `ImportReport.rejections()`;
- transient adapter fails first attempt then succeeds -> outcome attempts 2, one `SUCCEEDED` run, adapter subscribed twice;
- always-failing adapter -> outcome `FAILED`, attempts 3, one `FAILED` row with non-null truncated `error_message`, no rejections.

`OfferLifecycleMetricsTest` (plain JUnit with `new SimpleMeterRegistry()`): call `recordIngestion("SUCCEEDED", new ImportReport(3, 1, 1, Map.of(SourceTier.SEED, 2), 1, List.of(), Map.of()))`, `recordIngestionSkipped("LOCKED")`, `recordReconciliation(new ReconciliationReport(2, 1))`; assert exact counter values for each meter/tag.

- [ ] **Step 2: Run to verify RED**

Run: `.\gradlew.bat test --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleMetricsTest" -x webapp -x webapp_test` and the two ITs; expected compile/RED.

- [ ] **Step 3: Implement enum, repository, ingestion service, metrics**

Create files per Interfaces. Use naive-UTC `LocalDateTime` conversion for `Instant` SQL binds, and map `ImportRunStatus` as `status.name()`. Keep retry attempts counted explicitly (increment on each subscription/attempt) so `attempts` equals adapter invocation count.

- [ ] **Step 4: Run tests to verify GREEN and commit**

Run all three; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/ImportRunStatus.java mfg/src/main/java/com/okta/developer/mfg/repository/ImportRunRepository.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/ImportRunOutcome.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionService.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetrics.java mfg/src/test/java/com/okta/developer/mfg/repository/ImportRunRepositoryIT.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionServiceIT.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetricsTest.java
git commit -m "feat(mfg): persist ingestion runs, retries and lifecycle metrics"
```

---

### Task 8: Locked lifecycle service and hourly scheduler

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/LifecycleRunSummary.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleScheduler.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java`

**Interfaces:**

- `LifecycleRunSummary` record: `(boolean acquiredLock, boolean ingestionRan, ImportRunOutcome ingestion, ReconciliationReport reconciliation)`.
- `OfferLifecycleService` (`@Service`, constructor `(OfferLifecycleProperties properties, LifecycleLockRepository locks, OfferIngestionService ingestion, OfferReconciliationService reconciliation, OfferLifecycleMetrics metrics)`):
  - `public Mono<LifecycleRunSummary> runOnce(Instant now)`:
    1. `locks.tryAcquire(LifecycleLockRepository.SCHEDULER_LOCK_KEY)`; if empty -> `metrics.recordIngestionSkipped("LOCKED")`, return `LifecycleRunSummary(false, false, null, new ReconciliationReport(0, 0))`.
    2. With lock held: resolve `dropDirectory`; if blank or `<dir>/offers.csv` is not a regular file -> `metrics.recordIngestionSkipped("SKIPPED")`, `ingestionRan=false`; else ingest with `new CsvOfferSourceAdapter(offersCsv)` and source name `"FILE_DROP_CSV"`, then `metrics.recordIngestion(outcome.status().name(), outcome.report())`.
    3. Always run `reconciliation.reconcile(now)` and `metrics.recordReconciliation(report)`.
    4. Always `locks.release(handle)` on success, error, cancellation, and return the summary; a failed ingestion never prevents reconciliation or lock release.
- `OfferLifecycleScheduler` (`@Component`, `@ConditionalOnProperty(name = "mfg.lifecycle.enabled", havingValue = "true", matchIfMissing = true)`, constructor `OfferLifecycleService lifecycle`):
  - `@Scheduled(cron = "${mfg.lifecycle.cron:0 0 * * * *}") public void runScheduled()` -> `lifecycle.runOnce(Instant.now()).subscribe(summary -> log.info(...), error -> log.error(...))`.

- [ ] **Step 1: Write failing tests**

`OfferLifecycleServiceIT` (`@IntegrationTest`, `@TestPropertySource(properties = "mfg.lifecycle.enabled=false")` or default test config disables scheduler; autowire `OfferLifecycleService lifecycle`, `LifecycleLockRepository locks`, `DatabaseClient`, `TestDataCleaner`; test config `drop-directory` blank):

- `run_without_a_source_still_reconciles_and_releases_the_lock`: insert an active offer with all-past window via `Fixtures`, call `lifecycle.runOnce(fixedNow).block()`, assert `acquiredLock=true`, `ingestionRan=false`, `reconciliation.expired()==1`, status EXPIRED; then call a second time and assert it also acquires the lock (lock released).
- `run_is_skipped_while_the_scheduler_lock_is_held`: `LockHandle held = locks.tryAcquire(SCHEDULER_LOCK_KEY).block();` call `runOnce`, assert `acquiredLock=false` and the offer was not reconciled; release and assert next run acquires.

`OfferLifecycleServiceTest` (plain JUnit/Mockito, `@TempDir Path dir`): with mocked `LifecycleLockRepository`, `OfferIngestionService`, `OfferReconciliationService`, `OfferLifecycleMetrics`, and `OfferLifecycleProperties` whose `dropDirectory` is `dir.toString()`, create `offers.csv` (write a minimal header row; no parse needed because ingestion is mocked); stub `tryAcquire` -> mock handle, ingestion -> succeeded outcome, reconcile -> report, release -> `Mono.empty()`; call `runOnce(now)`; verify ingestion called with a `CsvOfferSourceAdapter`, metrics recorded, reconcile called with `now`, lock released. Second test stubs ingestion failure outcome -> reconcile still called and lock still released. Third test stubs reconciliation error -> `locks.release(handle)` still called.

- [ ] **Step 2: Run to verify RED**

Run: `.\gradlew.bat test --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceTest" -x webapp -x webapp_test` and `.\gradlew.bat integrationTest --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceIT" -x webapp -x webapp_test --console=plain`
Expected: compile/RED.

- [ ] **Step 3: Implement service and scheduler**

Implement per Interfaces; use `Mono.usingWhen` (or equivalent `flatMap` with explicit release on both success/error/cancel) around the held lock so `release` always runs. Use `Files.isRegularFile(offersCsv)` in the service; wrap the entire locked work so errors propagate only after release. Scheduler bean must not be created when `mfg.lifecycle.enabled=false`.

- [ ] **Step 4: Run tests to verify GREEN and commit**

Run both test classes; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/LifecycleRunSummary.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleScheduler.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceIT.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java
git commit -m "feat(mfg): schedule locked hourly lifecycle ingestion and reconciliation"
```

---

### Task 9: Withdrawal-only runner exit code

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java` (line ~90)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java`

**Interfaces:**

- Consumes: `ImportReport` (unchanged record).
- Produces: runner exit code `0` when `report.created() + report.updated() > 0` **or** any value in `report.withdrawnByTier()` is non-null and `> 0`; otherwise `1` on report with nothing changed; exceptions/null report still `1`.

- [ ] **Step 1: Write the failing test**

Add to `OfferImportRunnerTest` (existing `RecordingRunner` pattern):

```java
@Test
void withdrawalOnlyRunExitsZero() {
    ImportReport report = new ImportReport(56, 0, 0, Map.of(SourceTier.SEED, 2), 0, List.of(), Map.of());
    // stub offerImportService.importOffers / branchRegistryImportService to return report, start runner, assert exitCodes contains 0
}
```

Keep/confirm `nothingImportedExitsOne` still expects `1` when `created=0, updated=0, withdrawnByTier={}`.

- [ ] **Step 2: Run to verify RED**

Run from `mfg/`: `.\gradlew.bat test --tests "com.okta.developer.mfg.service.importer.OfferImportRunnerTest" -x webapp -x webapp_test --console=plain`
Expected: new test fails (exit code 1).

- [ ] **Step 3: Implement the exit condition**

In `OfferImportRunner.run` replace line 90 with a `changed` boolean including `withdrawals > 0`:

```java
boolean changed = report.created() + report.updated() > 0
    || report.withdrawnByTier().values().stream().anyMatch(count -> count != null && count > 0);
terminate(changed ? 0 : 1);
```

Update any runner log summary if needed; do not change retry/error paths.

- [ ] **Step 4: Run to verify GREEN and commit**

Run `OfferImportRunnerTest`; expected PASS. Commit:

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java
git commit -m "fix(mfg): exit zero after a withdrawal-only offer import"
```

---

## Final branch verification (before hand-off)

- [ ] Run the whole mfg backend suite from the repo worktree root:
      `npm run backend:unit:test --workspace mfg` — Expected: `BUILD SUCCESSFUL`, all unit + integration tests green.
- [ ] Run `npm run backend:nohttp:test --workspace mfg` — Expected: checkstyle/spotless/nohttp clean for touched Java.
- [ ] Run `npx prettier --check mfg/AGENTS.md docs/superpowers/archive/mfg-timeline.md docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` — Expected: no new formatting warnings (root `AGENTS.md`/`retrospectives.md` baseline warnings pre-existing).
- [ ] Run the runtime checks from the design spec: confirm a fresh CORE offer serves without auth through gateway (PR #32 coverage remains), a stale/no-window offer is hidden by freshness TTL, an all-past offer becomes `EXPIRED` with history, and a withdrawal-only runner exits 0.
- [ ] Update `docs/superpowers/archive/mfg-timeline.md` at branch finish (slice 3a.5 status, decisions/commits, owner answers, deferrals); follow `finishing-a-development-branch` and the retrospective ritual before opening the PR.

## Open questions / owner dependencies

- Production dataset and affiliate/partner accounts remain owner dependencies (P1); this slice runs on the demo seed / file-drop CSV.
- Retention/purge policy intentionally deferred (P2); soft archive only.
- Weekday/time-of-day enforcement and UTC-vs-`Asia/Riyadh` semantics intentionally P1.
- MapTiler key / 3a.6 work remains untouched and ordered after this slice.

## Plan self-review

- **Spec coverage:** Governance ADR (Task 1); materialized lifecycle truth/soft archive + `offer_status_history` (Tasks 2–5); continuous ingestion skeleton + file-drop CSV hourly + DB-locked observable job + run/rejected-row persistence + retries/backoff + lifecycle metrics (Tasks 7–8); withdrawal-only runner exit code (Task 9); read-time freshness TTL (Task 6); import lock + per-offer transaction (Tasks 3–4); owner answers and P1/P2 deferrals recorded in header.
- **Step scan:** Each step names the failing test/assertion or exact file/signature/value; no "handle edge cases" placeholders; SQL predicates and metric names/tags are fixed values.
- **Type consistency:** `OfferLifecycleRepository` methods shared by Tasks 4–5 (`appendStatusHistory`, `markWithdrawnMissing`, `expireOffersWithAllWindowsPast`, `stampWithdrawnAt`); `OfferLifecycleProperties` created in Task 6 and consumed unchanged by Tasks 7–8; `ReconciliationReport`/`ImportRunOutcome`/`LifecycleRunSummary` records match call sites; `BranchSpatialRepository`/`OfferDetailRepository` TTL parameter updated in all call sites named.
- **Review Focus:** All five uncovered input classes have named tests in the owning tasks (freshness stale/open-ended Task 6; reactivation Task 4; mixed/no-window reconciliation Task 5; new-offer rollback Task 3; lock skip/release Tasks 3 and 8).
- **Proportion:** Decisions and interfaces are explicit; bodies are left to the implementer where tests/signatures determine them; docs/queries match the existing mfg patterns rather than restating existing code.
