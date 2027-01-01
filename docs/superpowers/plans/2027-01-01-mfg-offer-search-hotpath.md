# MFG Offer Search Hotpath Implementation Plan (Phase 0)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bound and cache the post-login mfg offer search hotpath so `/api/offers/nearby` and `/api/offers/insights` no longer do catalogue-wide work per request.

**Architecture:** Keep the existing public API shape. Bound the candidate window by the requested `limit`/`offset` and order candidates by distance/freshness in SQL. Offload synchronous ranking/matching work to `boundedElastic` with a timeout, stop calling Overpass on the request path, coalesce concurrent insights computations (single-flight), and lazy-load insights in the browse UI after the first nearby page resolves.

**Tech Stack:** Java 21 / Spring WebFlux / R2DBC / PostgreSQL + PostGIS, JUnit 5 + Reactor StepVerifier + Mockito; React + Redux Toolkit (createAsyncThunk) + axios + Vitest.

**Spec:** GitHub issue #130 (mfg:offer-search-hotpath) — https://github.com/malikhan5049/myportfoliov2/issues/130

## Global Constraints

- Never edit `reactive-mf.jdl`; never regenerate apps or generated layers.
- Keep `/api/offers/nearby` response shape (`nearby`, `online`, `unmatched`, `total`, `returned`, `hasMore`, `nextOffset`, `facets`, `applied`, …) and `/api/offers/insights` response shape unchanged.
- Follow existing mfg conventions: hand-rolled Clock + `ConcurrentHashMap` TTL caches (no Spring Cache; `@EnableCaching` is not present), Caffeine only where already used.
- Backend unit tests are JUnit 5 (`*Test`, no Docker); `*IT` need Testcontainers and are not run locally for this hotfix.
- Frontend tests use Vitest + Testing Library; every new UI string needs i18n keys in all locale JSON files.
- Targeted verification only: affected backend unit test classes and affected webapp spec files.

## Review Focus

- Requesting `limit=6` must fetch a small candidate window, not 2,000 rows; requesting a high `offset` must still not exceed `MAX_CANDIDATES` (2,000).
- Newly imported offers with high ids must be able to appear in nearby results (ordering is not lowest-id first).
- A slow/failing Overpass provider must not delay or fail `/api/offers/nearby`; matching must still degrade to cached/internal places.
- Concurrent cold `/api/offers/insights` requests must invoke `repository.aggregate` once, and the 60 s cache + duration metric must still work.
- A 429 with a `Retry-After` header must retry once after backoff when the delay is small, and must not hang when `Retry-After` is huge or missing.
- The browse page must render nearby results before requesting insights; insights failure must still hide only the insights section.

---

### Task 1: Bound the nearby candidate window and order by distance/freshness [tier:medium]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchServiceTest.java` (new)

**Interfaces:**

- `OfferSearchService.search(NearbyQuery)` still returns `Mono<NearbySearchResponse>`.
- Add package-private static helper `static int candidateCap(int limit, int offset)` in `OfferSearchService`: returns `Math.min(MAX_CANDIDATES, Math.max(limit * 5, offset + limit))` (clamp limit/offset first via existing `clamp`).
- `OfferCandidateRepository.findCandidates` / `findMatchingCandidates` signatures unchanged; they receive the capped value as `maxCandidates`.

- [ ] **Step 1: Write failing unit test for candidate window**
  - New `OfferSearchServiceTest` (Mockito mocks for `OfferCandidateRepository`, `OfferLifecycleProperties`, `CityRegistry`, `OfferMarketPolicy`, `OfferRankingService`, `MfgFeatureProperties`, `OfferTaxonomyService`, `NearbyBusinessService`, `OfferMatchService`, `OfferMatchRepository`, `CityResolver`, `OfferSearchMetrics`, `Clock`).
  - Assert `OfferSearchService.candidateCap(6, 0) == 30`, `candidateCap(50, 0) == 250`, `candidateCap(200, 2000) == 2000`.
  - Assert `search(...)` with `limit=6, offset=0` and empty candidate flux invokes `offerCandidateRepository.findMatchingCandidates(any(), anyInt(), eq(30))` (or `findCandidates` with matching disabled), not `2000`; stub empty results so response builds.
- [ ] **Step 2: Run the test to confirm it fails** (`.\gradlew.bat test --tests "com.okta.developer.mfg.service.search.OfferSearchServiceTest"` in `mfg/`; expected: compile failure/`candidateCap` missing).
- [ ] **Step 3: Implement in `OfferSearchService.search`**
  - Compute `int candidateCap = candidateCap(limit, offset);` after clamping and pass it to `findMatchingCandidates`/`findCandidates` instead of `MAX_CANDIDATES`.
- [ ] **Step 4: Change `CANDIDATE_SQL` ordering in `OfferCandidateRepository`**
  - Replace `ORDER BY o.id` with `ORDER BY nb.distance_m NULLS LAST, COALESCE(o.last_observed_at, o.last_verified_at) DESC NULLS LAST, o.id`.
  - Keep `LIMIT :max_candidates`.
- [ ] **Step 5: Run the unit test and verify PASS.**
- [ ] **Step 6: Commit** `fix(mfg): bound nearby candidate window by requested page`.

### Task 2: Cache freshness-excluded metric and facets with TTL + single-flight [tier:medium]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchServiceTest.java`, `mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyServiceTest.java` (new if none)

**Interfaces:**

- Add `Mono<FacetCounts> facets(NearbyQuery query, int ttl)` (existing signature) stays; internally cache by `(query, ttl)` for 60 s using `Clock`, single-flight with `ConcurrentHashMap<N, Mono<FacetCounts>>` (bounded: clear map if size > 500).
- `OfferSearchService` caches `countFreshnessExcludedBySource(ttl)` result for 60 s keyed by ttl; the metric still records on first load per TTL window; errors still swallowed.

- [ ] **Step 1: Write failing tests**
  - `OfferSearchServiceTest`: calling `search` twice with same config results in `countFreshnessExcludedBySource` invoked once; different TTL after clock advance recomputes.
  - `OfferTaxonomyServiceTest`: two concurrent/sequential `facets(query, ttl)` calls cause one `OfferCandidateRepository.computeFacets` invocation; after fake clock advances 61 s it recomputes.
- [ ] **Step 2: Run tests and verify they fail.**
- [ ] **Step 3: Implement TTL caches** using `Clock` + `ConcurrentHashMap` (mirror `OfferInsightsService`/`OfferTaxonomyService.activeTerms` style). Ensure errors are not cached (or evicted on error).
- [ ] **Step 4: Run tests and verify PASS.**
- [ ] **Step 5: Commit** `perf(mfg): cache facets and freshness metric per TTL`.

### Task 3: Offload search processing, add timeout, stop Overpass on request path [tier:medium]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyBusinessService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java` (switch `findWithin` call to local-only variant)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchServiceTest.java`, `mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyBusinessServiceTest.java`

**Interfaces:**

- Add `public Mono<List<BusinessPlace>> findWithinLocalBranches(double latitude, double longitude, int radiusMetres)` to `NearbyBusinessService`: same internal branch query/merge, never calls `overpassPlaceService`. Existing `findWithin` unchanged for compatibility/tests.
- `OfferSearchService.search`: after `loaded`, run response-building on `Schedulers.boundedElastic()` with `timeout(Duration.ofSeconds(3))`; on timeout fail with `TimeoutException` (maps to 5xx/timeout instead of hanging). `buildMatchingResponse` calls `nearbyBusiness.findWithinLocalBranches(...)`.

- [ ] **Step 1: Write failing tests**
  - `NearbyBusinessServiceTest`: with Overpass `enabled=true` and mock `overpassPlaceService`, `findWithinLocalBranches(...)` returns internal places and `verifyNoInteractions(overpassPlaceService)`.
  - `OfferSearchServiceTest`: assert `nearbyBusiness.findWithinLocalBranches` used (not `findWithin`) when matching enabled.
- [ ] **Step 2: Run tests and verify they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the affected unit test classes and verify PASS.**
- [ ] **Step 5: Commit** `perf(mfg): offload search matching and keep Overpass off request path`.

### Task 4: Single-flight insights aggregation [tier:medium]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferInsightsServiceTest.java`

**Interfaces:**

- `OfferInsightsService.insights(String countryCodeOrNull)` signature unchanged.
- Concurrent cache-miss calls for the same key share one `repository.aggregate` invocation (`ConcurrentHashMap<String, Mono<OfferInsightsResponse>> inFlight` + `.cache()`), while existing 60 s TTL cache, validation, feature flag, and duration metric behavior remain.

- [ ] **Step 1: Write failing test** in `OfferInsightsServiceTest`: mock `repository.aggregate` returning `Mono.defer(() -> { counter.incrementAndGet(); return Mono.just(aggregate); })`; subscribe to two `insights(null)` calls concurrently (e.g. `Flux.merge(service.insights(null), service.insights(null)).collectList()`); assert both responses equal and counter == 1. Keep existing tests untouched.
- [ ] **Step 2: Run test and verify it fails (counter == 2).**
- [ ] **Step 3: Implement single-flight** with cache put on completion and in-flight map cleanup in `doFinally`; errors must not poison cache.
- [ ] **Step 4: Run `OfferInsightsServiceTest` and verify ALL tests PASS.**
- [ ] **Step 5: Commit** `perf(mfg): coalesce concurrent insights aggregations`.

### Task 5: Webapp lazy-load insights and 429 retry-backoff [tier:medium]

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts`
- Test: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`, `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts`

**Interfaces:**

- `BrowseResults` mount no longer dispatches `loadInsights()`; once the first nearby load completes (`loading` transitions true→false / first response), dispatch `loadInsights()` exactly once (guard ref), preserving existing "loads insights once, keeps graph values when filters or pagination change" behavior.
- `fetchNearby` in `browse-api.ts`: on axios error with `response.status === 429`, read `Retry-After` header (seconds; default 1); if `<= 5` wait that long then retry the request once; otherwise throw immediately. Non-429 errors unchanged. Works for both `UserHome` and browse.

- [ ] **Step 1: Write failing tests**
  - `BrowseResults.spec.tsx`: with deferred nearby axios response, assert `/api/offers/insights` is NOT called before nearby resolves; resolve nearby, `waitFor` insights called once and rendered. Update existing insights test if ordering assumptions changed.
  - `browse-core.spec.ts`: `fetchNearby` retries once after `Retry-After: 1` (fake timers / mock axios rejection then success), and does not retry when `Retry-After` exceeds cap (e.g. 60) — rejects after one call.
- [ ] **Step 2: Run the affected Vitest specs and verify new tests fail.**
- [ ] **Step 3: Implement the BrowseResults effect ordering and `fetchNearby` retry.**
- [ ] **Step 4: Run affected specs (`BrowseResults.spec.tsx`, `browse-core.spec.ts`, `UserHome.spec.tsx`) and verify PASS.**
- [ ] **Step 5: Commit** `perf(mfg-web): lazy-load insights and retry 429 with backoff`.

### Task 6: Targeted verification and issue handoff [tier:medium]

**Files:** none (verification only).

- [ ] Run mfg backend unit tests for touched classes:
      `cd mfg && .\gradlew.bat test --tests "com.okta.developer.mfg.service.search.OfferSearchServiceTest" --tests "com.okta.developer.mfg.service.search.OfferInsightsServiceTest" --tests "com.okta.developer.mfg.service.matching.NearbyBusinessServiceTest" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyServiceTest"` (or workspace npm script equivalent).
- [ ] Run mfg webapp targeted specs: `npm run webapp:test --workspace mfg -- --run src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx src/main/webapp/app/modules/browse/browse-core.spec.ts src/main/webapp/app/modules/home/components/UserHome.spec.tsx` (confirm script args; fall back to `npx vitest run <specs>` in `mfg`).
- [ ] Update issue #130 with verification evidence and open PR with `Closes #130`.

---

## Self-review notes

- Spec coverage: (1) -> Task 1; (2) -> Tasks 2+4; (3) -> Task 3; (4) -> Task 5; (5) -> Task 6.
- Type consistency: `candidateCap(int,int)` used in Task 1 tests; `FacetCounts`, `NearbyQuery`, `BusinessPlace` reused from existing code; no new types conflict.
- Review Focus lines each map to a task test (Tasks 1–5).
