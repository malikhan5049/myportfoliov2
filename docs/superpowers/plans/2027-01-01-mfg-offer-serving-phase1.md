# MFG Offer Serving Phase 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Complete the Phase 1 architecture follow-ups for the mfg offer-serving hotpath: hardened ingestion, precomputed insights read model, bounded/concurrent/timeout search with observability, explicit package boundaries, and build memory hygiene.

**Architecture:** Keep the single `mfg` service but separate write/ingest work from read/serving work explicitly: ingestion becomes bounded and time-boxed, insights are precomputed into a snapshot table refreshed by the existing hourly lifecycle pass (CQRS read model for analytics), search is wrapped in a configurable timeout + bulkhead with phase timers, and package boundaries are enforced by ArchUnit. No new schedules, no JDL/generated-layer changes.

**Tech Stack:** Java 21 / Spring WebFlux / R2DBC / PostgreSQL + PostGIS / Liquibase / Micrometer / JUnit 5 / Reactor / Testcontainers (Docker available) / ArchUnit.

**Spec:** GitHub issue #130 + `docs/superpowers/specs/2027-01-01-mfg-offer-serving-phase1-design.md`

## Global Constraints

- Never modify `reactive-mf.jdl`; never regenerate apps/generated layers.
- Only the existing hourly `OfferLifecycleScheduler` trigger may run ingestion/precompute (no new schedules, fixtures or direct insert paths).
- New Liquibase changelogs are date-prefixed and registered in `master.xml`; never raw SQL outside changelogs; naive UTC timestamps use `now() AT TIME ZONE 'UTC'`.
- Jackson databind in mfg is Jackson 3 (`tools.jackson.databind.ObjectMapper`).
- Keep `/api/offers/nearby`, `/api/offers/insights` response shapes compatible.
- Integration tests (`*IT`) run with Docker/Testcontainers; run targeted ITs for changed DB/lifecycle/search paths.

---

### Task 1: Ingestion hardening + lifecycle observability [tier:medium]

**Files:**

- `mfg/src/main/java/com/okta/developer/mfg/config/OfferLifecycleProperties.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferBackfillService.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleMetrics.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/WebFeedClient.java`
- `mfg/src/main/resources/config/application.yml`
- Tests: `OfferLifecyclePropertiesTest`, `OfferLifecycleServiceTest`, `OfferLifecycleMetricsTest`, `OfferBackfillServiceTest` (new), `WebFeedClientTest`, `OfferBackfillServiceIT`, `OfferLifecycleServiceIT`

**Changes:**

- Add `OfferLifecycleProperties`: `@DefaultValue("PT2M") Duration sourceTimeout`, `@DefaultValue("200") int backfillMaxBatches`, `@DefaultValue("PT2M") Duration backfillTimeout`; validate positive; add matching `mfg.lifecycle.*` yml entries.
- `OfferLifecycleService`: resolve drop files on `Schedulers.boundedElastic()` (`Mono.fromCallable(...).subscribeOn(...)`); wrap each `ingestion.ingest(adapter)` with `.timeout(properties.sourceTimeout())` mapping timeout to FAILED metric + warn log and continue; record overall lifecycle run timer (`mfg.lifecycle.run.duration`) via `OfferLifecycleMetrics.recordRun(Duration)` and backfill timer (`mfg.lifecycle.backfill.duration`) via `recordBackfill(Duration)`; warn log when run exceeds 60s.
- `OfferBackfillService`: `recomputeAll()` enforces `backfillMaxBatches` AND `backfillTimeout` deadline (nanoTime/Clock); stop recursion when exhausted and return partial totals. Add `OfferBackfillServiceTest` with mocked repo returning non-empty batches proving stop at max batches and time budget.
- `WebFeedClient`: reject early when `Content-Length > maxBytes`; read body incrementally (`bodyToFlux(DataBuffer.class)` or `exchangeToMono` streaming accumulator) aborting as soon as accumulated bytes exceed `maxBytes`, releasing buffers; record fetch duration timer `mfg.feed.fetch.duration` tagged `source`; keep existing tests passing + add test for content-length/stream oversize.

### Task 2: Precomputed insights snapshot (CQRS read model for analytics) [tier:medium]

**Files:**

- New changelog `mfg/src/main/resources/config/liquibase/changelog/20270101120000_offer_insights_snapshot.xml` + `master.xml`
- New `mfg/src/main/java/com/okta/developer/mfg/repository/OfferInsightsSnapshotRepository.java`
- New `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsSnapshotService.java`
- Modify `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsService.java`
- Modify `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java` (refresh hook after backfill, swallowed errors + warn log)
- Tests: new `OfferInsightsSnapshotServiceTest`, new `OfferInsightsSnapshotRepositoryIT`, update `OfferInsightsServiceTest`, `OfferLifecycleSchemaIT`, `OfferInsightsResourceIT`

**Changes:**

- Table `offer_insights_snapshot(scope_key varchar(32) primary key, payload text not null, generated_at timestamp not null)`.
- Repository finds by scope key and upserts (`INSERT ... ON CONFLICT (scope_key) DO UPDATE`), plus `findActiveCountryCodes(freshnessTtlDays)` query.
- Snapshot service: `Mono<Void> refresh()` computes ALL aggregate plus per-country aggregates, maps to `OfferInsightsResponse` (shared mapper extracted from `OfferInsightsService.toResponse`), serializes with Jackson 3 `ObjectMapper`, writes snapshot rows with `clock.instant()`. `Mono<OfferInsightsResponse> read(String country)` returns snapshot when present and younger than 15 minutes; parse errors logged and treated as miss.
- `OfferInsightsService.insights`: after validation/flag, try snapshot; on hit return it; on miss fall back to existing single-flight/TTL aggregate path (snapshot failures never fail the request).
- Lifecycle refresh hook after `backfillSafely()` in the locked pass, errors swallowed with warn log; add lifecycle IT assertion or unit test that refresh is invoked.

### Task 3: Search resilience, timeouts, bulkhead and phase observability [tier:medium]

**Files:**

- New `mfg/src/main/java/com/okta/developer/mfg/config/OfferSearchProperties.java` (prefix `mfg.search`: `timeout` default `PT5S`, `maxConcurrent` default 32, `slowThreshold` default `PT1S`; add to `TechnicalStructureTest` ignoreDependency)
- `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchMetrics.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsService.java` (counter for snapshot hits if clean)
- `mfg/src/main/resources/config/application.yml` (`mfg.search.*`; update dev/prod only if needed)
- Tests: `OfferSearchServiceTest`, new `OfferSearchMetricsTest` (if absent), `OfferSearchProps` test

**Changes:**

- `OfferSearchMetrics`: `recordPhase(String phase, Duration)` using `Timer.builder("mfg.offer.search.phase").tag("phase", phase)`; `recordRejected(String reason)` counter `mfg.offer.search.rejected`; `recordTimeout()` counter `mfg.offer.search.timeout`; keep existing meters.
- `OfferSearchService`: wrap entire `search()` pipeline in a semaphore bulkhead (`maxConcurrent`, non-blocking `tryAcquire`, release in `doFinally`); when full return `ResponseStatusException(503, "search_busy")` + rejected metric; apply overall timeout (`timeout`); map `TimeoutException` to `ResponseStatusException(504, "search_timeout")` + timeout metric; record phase timers (`candidate_fetch`, `build_response`, `total`) and warn log when exceeding `slowThreshold`.
- Unit tests: bulkhead rejection with configurable `maxConcurrent=1` and a `Mono.never()` repository; timeout with short timeout + never repo; phase timers recorded; existing tests updated for new constructor dependency.

### Task 4: Package boundaries + documentation [tier:medium]

**Files:**

- `mfg/src/test/java/com/okta/developer/mfg/TechnicalStructureTest.java`
- `docs/superpowers/specs/2027-01-01-mfg-offer-serving-phase1-design.md`
- `mfg/AGENTS.md` (short Phase 1 architecture note)
- Root `gradle.properties` with `org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8`

**Changes:**

- Extend ArchUnit with package rules: `..service.search..` must not depend on `..service.lifecycle..`/`..service.importer..`; `..service..` classes must not depend on `..web.rest..`; `..repository..` must not depend on `..service..` (keep existing layered rules).
- Add short spec documenting bounded contexts (Catalogue/Ingestion, Discovery Search, Insights/Analytics, Personalisation), CQRS snapshot for insights, resilience/deadline model, and observability meters.
- Add root `gradle.properties` for Gradle daemon heap (fixes 512m daemon OOM dumps).

### Task 5: Verification and PR update [tier:medium]

- Run backend unit tests: `npm run backend:unit:test --workspace mfg`.
- Run targeted integration tests (Docker): `cd mfg && .\gradlew.bat test --tests "*OfferInsightsRepositoryIT" --tests "*OfferInsightsResourceIT" --tests "*OfferInsightsFlagOffIT" --tests "*OfferInsightsSnapshotRepositoryIT" --tests "*OfferLifecycleServiceIT" --tests "*OfferBackfillServiceIT" --tests "*OfferLifecycleSchemaIT" --tests "*OfferSearchStreamIT" --tests "*OfferSearchBrowseIT" --tests "*OfferNearbyMatchIT" --tests "*OfferNearbyResourceIT" --tests "*OfferNearbyNationalIT" --tests "*OfferNearbyMatchFlagOffIT" --tests "*SchemaIndexIT" --tests "*OfferSchemaColumnsIT" -x webapp -x webapp_test` (check how ITs are wired; adapt task/filters; report actual output).
- Run `npx prettier --check` on changed web/doc files and `.\gradlew.bat spotlessCheck -x webapp -x webapp_test`.
- Commit on `feat/mfg-real-live-offers`, push to origin, update PR #113 body with Phase 1 summary + verification; wait for CI green.
