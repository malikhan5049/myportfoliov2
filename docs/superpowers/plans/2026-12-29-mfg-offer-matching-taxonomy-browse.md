# MFG Offer Matching, Taxonomy, and Browse UX Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make every active, fresh, unexpired MFG offer discoverable near a user — via branch/city/brand/product/category matching, a shared taxonomy, aggregate insights, and a cards-only browse/home experience — while keeping ingestion, migrations, and flags safe and reversible.

**Architecture:** Serving-contract fixes (observation freshness, explicit redirects, v2 dedupe, eligibility, ranking/diversity, pagination stream) ship first as unconditional backend changes. A versioned taxonomy and nearby-business matching stack (internal branches, optional cached Overpass places, city boundaries) build on additive Liquibase tables and hand-written SQL repositories under `service.taxonomy`, `service.matching`, and `service.search`. Insights aggregate the same eligible set globally; the React/Vite remote is redesigned to cards-only browse with radius, facets, counts, insights, and map anchors for matched offers only.

**Tech Stack:** Spring Boot 4.1 (gateway 4.1.3, mfg 4.1.1), Java 25, WebFlux + R2DBC, PostgreSQL/PostGIS 18-3.6, Liquibase, Flyway-free additive changelogs, React/Vite module federation remote, Redux Toolkit, MapLibre GL, Micrometer, React-Jhipster i18n (`en` + `ar-ly`), JUnit 5, AssertJ, Testcontainers (PostGIS), Vitest, Cypress.

**Spec:** `docs/superpowers/specs/2026-12-29-mfg-offer-matching-taxonomy-browse-design.md`

## Global Constraints

- Spring Boot 4.1 (gateway 4.1.3, services 4.1.1), Java 25, reactive Spring WebFlux + R2DBC; PostGIS (`postgis/postgis:18-3.6`) with SRID 4326 geometry `geography(Point, 4326)` / `geography(MultiPolygon, 4326)`; no JPA/blocking JDBC.
- Schema changes **only** through Liquibase changelogs in `mfg/src/main/resources/config/liquibase/changelog/yyyyMMddHHmmss_description.xml`, registered in `mfg/src/main/resources/config/liquibase/master.xml`; no raw DDL/SQL outside changelogs; no destructive rollback migrations. All new changelogs are additive.
- Never modify `reactive-mf.jdl` or `mfg/mfg.jdl` and never regenerate the app from JDL. The new `taxonomy_term`, `offer_taxonomy_term`, `brand_registry`, `brand_alias`, `offer_brand`, `offer_match_term`, `business_place`, `nearby_grid_cell`, `city_boundary` tables are query-side schema tables defined in the three changelogs of spec §8.5 and accessed **only** through hand-written SQL in `repository`; do not run `jhipster entity` for them. Existing `Offer`/`Merchant` columns get entity fields in the same task that adds the Liquibase column.
- Timestamps are naive UTC wall clocks (`timestamp without time zone`); every SQL time predicate uses `now() AT TIME ZONE 'UTC'`, never plain `now()`.
- Query contracts live in `repository`; a service calls repositories, never the reverse. `TechnicalStructureTest` layers: Config may not be accessed by any layer; Web only by Config; Service only by Web/Config; Persistence only by Service/Security/Web/Config; Domain only by Persistence/Service/Security/Web/Config. Add new `config` property records to the `TechnicalStructureTest` ignore list beside `OfferLifecycleProperties`.
- Offer ingestion continues through `OfferImportService` only (admin upload, CLI `mfg.import.dir`, hourly `OfferLifecycleScheduler` file-drop/configured sources). No new schedule, no Liquibase fixture offer rows, no direct offer insert path. Base `application.yml` keeps every live source `enabled: false`; tests never reach the network (use local `com.sun.net.httpserver.HttpServer` or fixtures under `mfg/src/test/resources/fixtures/offers/`).
- Serving-contract fixes (§6.2 `last_observed_at`, §6.3 redirects, §6.4 `dedupe_key_v2`, §6.5/§6.6 ranking + diversity, §6.7 market semantics) are unconditional bug fixes — no feature flag — and ship before the flagged features.
- Feature flags in base `application.yml` default `false`: `mfg.features.taxonomy.enabled`, `mfg.features.nearby-business-matching.enabled`, `mfg.features.insights.enabled`; `application-dev.yml`/`application-prod.yml` turn them on after backfill; Overpass has its own `mfg.nearby.overpass.enabled` kill switch `MFG_NEARBY_OVERPASS_ENABLED` (dev default `true`, prod default `false`).
- Every new UI string needs `en` and `ar-ly` translation keys in the same JSON structure; no hardcoded strings. Taxonomy labels live in `mfg-offerTaxonomy.json`; browse strings in `mfgBrowse.json`; new home strings in `mfgHome.json`.
- Frontend unit tests use Vitest; e2e uses Cypress. No new charting library (pure CSS/SVG bars + accessible table/list); keep MapLibre GL and never add `maplibre-gl` to the shared list in `mfg/module-federation.config.ts`.
- Radius/location contract: default 10 km (`DEFAULT_RADIUS_M = 10000`), min 1 km (`MIN_RADIUS_M = 1000`), max 50 km (`MAX_RADIUS_M = 50000`), slider step 1 km; API clamps `radius` `1000..50000`, `limit` `1..200`, `offset` `0..2000`; initial page size 50; load-more appends 50.
- Exact matching/serving constants: freshness TTL `7` days (`mfg.lifecycle.freshness-ttl-days`); source quota `max(1, ceil(limit / 3))` (`limit=6 → 2`, `50 → 17`, `120 → 40`); market boxes via existing `GeoMarketResolver`; city fallback `15000` m (`mfg.nearby.city-fallback-radius-metres`); Overpass cell `0.05°`, fresh TTL 24 h, stale retention 7 days, 1 concurrent, min 2 s between starts, max 120/hour, connect 1 s / total 4 s, circuit open after 5 failures in 5 min with half-open probe after 60 s; confidence tiers `BRANCH 1.00`, `CITY 0.95`, `BRAND 0.90`, `PRODUCT_EXACT 0.85`, `WEBSITE 0.80`, `PRODUCT_CATEGORY 0.60`, `KEYWORD 0.20`, `NONE 0.00`.
- Do not log raw latitude/longitude; log coarse grid keys and country only. OSM attribution: display `© OpenStreetMap contributors` linking `https://www.openstreetmap.org/copyright` whenever an OSM anchor is used; preserve `osm_type` and `osm_id`; never send raw user queries to Overpass.
- Security: add only `/api/offers/insights` and `/api/public/offers/taxonomy` to `SecurityConfiguration.PUBLIC_GET_PATTERNS` and add `OfferInsightsResource`/`TaxonomyResource` to `ApiAccessControlMatrixIT.CUSTOM_RESOURCES`; generated entity endpoints stay admin-only.
- Seed data guard: do not touch `mfg/src/main/resources/seed/` (byte-identical to `docs/superpowers/specs/2026-12-13-mfg-seed/`, checked by `SeedDriftGuardTest`); new reference data lives under `mfg/src/main/resources/reference/`.
- Test commands from `mfg/AGENTS.md` (run from repo root):
  - `npm run backend:unit:test --workspace mfg` (targeted: append `-- --tests "com.okta.developer.mfg.<Class>"`)
  - `npm run backend:integration:test --workspace mfg` (Docker/Testcontainers; targeted: append `-- --tests "com.okta.developer.mfg.<Class>"`)
  - `npm run webapp:test --workspace mfg` (targeted: append `-- <relative-spec-path>`)
  - `npm run e2e:headless --workspace mfg` (Docker/stack as configured by the existing Cypress setup)

## Review Focus

- **Redirect to a loopback, link-local, or private-address target (and redirect URLs carrying credentials) must be rejected in production mode**, not silently followed; only tests may allowlist private targets — pinned by `FeedRedirectPolicyTest` and `WebFeedClientTest` in Task 2.
- **Malformed or partial Overpass records** (way/relation without `center`, missing tags/name, unknown element type, non-JSON body) must not crash a lookup — malformed records are skipped; non-JSON is a provider failure that degrades — pinned by `OverpassResponseParserTest` in Task 12 and `OverpassPlaceServiceIT` in Task 13.
- **Overpass outage / 429 / 504 / timeout / open circuit never fails the offer search**: fresh cache → stale cache + internal branches → internal branches only; `429`/`504` with `Retry-After` respected — pinned by `OverpassPlaceServiceIT` in Task 13 and `OfferMatchServiceTest` in Task 15.
- **Concurrent identical bounding-box lookups issue a single Overpass request (single-flight)** and store only coarse grid cells/places, never raw user coordinates — pinned by `OverpassPlaceServiceIT` in Task 13.
- **An offer without an anchor never gets a fabricated pin, and unmatched offers stay off the map**: only `nearby` offers (including matched `ONLINE` offers) pin at a real branch/business/city anchor; `online`/`unmatched` never pin — pinned by `OfferMap.spec.tsx` in Task 25 and `OfferNearbyMatchIT` in Task 16.
- **Zero-count active taxonomy terms stay returned and disabled**, facet counts count distinct offers and ignore the facet's own dimension selection, and disabled taxonomy filters return `400` with `errorKey: taxonomy_disabled` — pinned by `OfferTaxonomyFacetIT` in Task 7, `TaxonomyResourceIT` in Task 8, and `FacetGroup.spec.tsx`/`FacetFilterPanel.spec.tsx` in Task 22.

---

## Slice 1 — Serving and ranking fixes

### Task 1: Observation freshness (`last_observed_at`) and dedupe v2 (`dedupe_key_v2`)

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261229120000_offer_observation_and_dedupe.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (register the changelog before `<!-- jhipster-needle-liquibase-add-incremental-changelog ... -->`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java` (`lastObservedAt`, `dedupeKeyV2` fields + getters/setters)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (set `lastObservedAt = seenAt` on upsert; set `dedupeKeyV2` in `applyDraft`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDedupeKeyV2.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java` (append `Instant lastObservedAt`, `String sourceId` after `dedupeKey`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java` (`FRESHNESS_FILTER`, select `o.last_observed_at`, `o.source_id`, `COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key`, summary mapper)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java` (`withCityScope` constructs extended `OfferSummary`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferDedupeKeyV2Test.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java` (Modify)
- Test: `mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java` (Modify)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferSchemaColumnsIT.java` (Modify expected columns), `mfg/src/test/java/com/okta/developer/mfg/config/SchemaIndexIT.java` (Modify index assertions)

**Interfaces:**

- Consumes: existing `OfferImportService.importOffers(SourceAdapter)` transaction (`persist` -> `upsert` -> `applyDraft`), existing `BranchSpatialRepository.FRESHNESS_FILTER` shared with `OfferDetailRepository`, existing `OfferDedupeKey.compute(...)` legacy key.
- Produces:
  - `public final class OfferDedupeKeyV2 { public record Inputs(String merchantSlug, String merchantNameEn, String brandKey, OfferChannel channel, String marketScope, String countryCode, String cityKey, String titleEn, String titleAr, OfferBenefitType benefitType, BigDecimal benefitValue, String promoCode, LocalDate validFrom, LocalDate validTo, String daysOfWeek, LocalTime startTime, LocalTime endTime, EligibilityKind eligibilityKind, String cardFingerprint, String programmeKey, String eligibilityTextEn, String eligibilityTextAr) {} public static String compute(Inputs inputs); }`
  - `OfferSummary` components appended in this order: `Instant lastObservedAt, String sourceId` (after `String dedupeKey`).
  - Freshness predicate in SQL exactly: `COALESCE(o.last_observed_at, o.last_verified_at) >= (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))`.

- [ ] **Step 1: Write failing tests**

`OfferDedupeKeyV2Test`:

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
// imports: OfferChannel, OfferBenefitType, EligibilityKind, LocalDate, LocalTime, BigDecimal

class OfferDedupeKeyV2Test {
    private static OfferDedupeKeyV2.Inputs base(String title) {
        return new OfferDedupeKeyV2.Inputs("lulu", "LuLu", "lulu", OfferChannel.ONLINE, "GLOBAL", "SA", null,
            title, null, OfferBenefitType.PERCENT, new BigDecimal("10"), "SAVE10",
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), null, null, null,
            EligibilityKind.NONE, "", null, null, null);
    }

    @Test
    void same_canonical_inputs_produce_same_lowercase_sha256() {
        assertThat(OfferDedupeKeyV2.compute(base("10% off"))).isEqualTo(OfferDedupeKeyV2.compute(base("  10% OFF "))).matches("[0-9a-f]{64}");
    }

    @Test
    void distinct_title_or_window_or_promo_or_eligibility_produces_different_key() {
        String key = OfferDedupeKeyV2.compute(base("10% off"));
        assertThat(OfferDedupeKeyV2.compute(base("20% off"))).isNotEqualTo(key);
        var otherWindow = new OfferDedupeKeyV2.Inputs("lulu", "LuLu", "lulu", OfferChannel.ONLINE, "GLOBAL", "SA", null,
            "10% off", null, OfferBenefitType.PERCENT, new BigDecimal("10"), "SAVE10",
            LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 31), null, null, null,
            EligibilityKind.NONE, "", null, null, null);
        assertThat(OfferDedupeKeyV2.compute(otherWindow)).isNotEqualTo(key);
        var otherPromo = new OfferDedupeKeyV2.Inputs("lulu", "LuLu", "lulu", OfferChannel.ONLINE, "GLOBAL", "SA", null,
            "10% off", null, OfferBenefitType.PERCENT, new BigDecimal("10"), "SAVE20",
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), null, null, null,
            EligibilityKind.NONE, "", null, null, null);
        assertThat(OfferDedupeKeyV2.compute(otherPromo)).isNotEqualTo(key);
        var otherEligibility = new OfferDedupeKeyV2.Inputs("lulu", "LuLu", "lulu", OfferChannel.ONLINE, "GLOBAL", "SA", null,
            "10% off", null, OfferBenefitType.PERCENT, new BigDecimal("10"), "SAVE10",
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), null, null, null,
            EligibilityKind.CARD, "card:alrajhi:mada", null, null, null);
        assertThat(OfferDedupeKeyV2.compute(otherEligibility)).isNotEqualTo(key);
    }

    @Test
    void missing_title_does_not_collapse_distinct_offers() {
        String noTitle = OfferDedupeKeyV2.compute(base(""));
        var otherPromo = new OfferDedupeKeyV2.Inputs("lulu", "LuLu", "lulu", OfferChannel.ONLINE, "GLOBAL", "SA", null,
            "", null, OfferBenefitType.PERCENT, new BigDecimal("10"), "SAVE20",
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), null, null, null,
            EligibilityKind.NONE, "", null, null, null);
        assertThat(noTitle).isEqualTo(OfferDedupeKeyV2.compute(base("")));
        assertThat(OfferDedupeKeyV2.compute(otherPromo)).isNotEqualTo(noTitle);
    }
}
```

`OfferImportServiceIT` add:

```java
@Test
void import_sets_last_observed_at_to_transaction_time_and_keeps_source_last_verified_at() { /* import row with last_verified_at 2026-11-01; assert offer.last_observed_at is within 5 min of Instant.now(), last_verified_at == 2026-11-01T00:00Z, dedupe_key_v2 is 64-char hex */ }

@Test
void failed_adapter_import_never_advances_last_observed_at() { /* import one row via OfferImportService, read last_observed_at, then call importOffers(adapter returning Flux.error(new RuntimeException("boom"))) and assert unchanged */ }

@Test
void import_persists_distinct_dedupe_key_v2_for_different_titles_or_promos() { /* two rows same merchant/channel differing only title or promo -> dedupe_key_v2 differ; legacy dedupe_key may match */ }
```

`OfferFreshnessIT` add:

```java
@Test
void old_source_date_with_current_observation_is_servable() {
    // insert offer: status ACTIVE, dataset_tier BACKGROUND, channel ONLINE, last_verified_at = now - 30 days, last_observed_at = now - 1 hour, source_url set, no window
    // search(lat=24.7136, lon=46.6753, radius=10000, limit=50) includes the offerKey
}

@Test
void null_observation_falls_back_to_last_verified_at_legacy() {
    // last_observed_at NULL, last_verified_at = now - 1 hour -> servable; last_verified_at = now - 30 days -> excluded
}
```

`OfferSchemaColumnsIT` add `"last_observed_at"` (`timestamp without time zone`) and `"dedupe_key_v2"` (`character varying`, length 64) expected; `SchemaIndexIT` add assertions that `ix_offer__serving`, `ix_offer__dedupe_v2`, `ix_offer__merchant`, `ix_offer__source_freshness` exist.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.importer.OfferDedupeKeyV2Test"` (and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.OfferFreshnessIT"`)
Expected: FAIL — compilation error `OfferDedupeKeyV2` not found / assertions on missing `lastObservedAt` fields and columns.

- [ ] **Step 3: Implement changelog, entity fields, dedupe v2, freshness SQL**

Changelog `20261229120000_offer_observation_and_dedupe.xml` changeSet `20261229120000-1`:

- `addColumn tableName="offer"`: `last_observed_at timestamp` nullable, `dedupe_key_v2 varchar(64)` nullable.
- `<sql>UPDATE offer SET last_observed_at = last_verified_at WHERE last_observed_at IS NULL</sql>`
- indexes: `ix_offer__serving` (`status`, `last_observed_at`, `market_scope`, `country_code`), `ix_offer__dedupe_v2` (`dedupe_key_v2`), `ix_offer__merchant` (`merchant_id`), and `<sql>CREATE INDEX ix_offer__source_freshness ON offer (source_id, last_observed_at DESC)</sql>`.

`Offer` entity: `@Column("last_observed_at") private Instant lastObservedAt;` and `@Column("dedupe_key_v2") private String dedupeKeyV2;` with getters/setters. `OfferImportService.upsert`: `offer.setLastObservedAt(seenAt);` (only accepted rows reach upsert; a failed source never calls `persist`). `OfferImportService.applyDraft`: after `setDedupeKey(...)`, set `dedupeKeyV2 = OfferDedupeKeyV2.compute(new OfferDedupeKeyV2.Inputs(draft.merchantSlug(), draft.merchantNameEn(), offer.getBrandKeyIfAny? null, draft.channel(), marketScope, countryCode, cityKey, draft.titleEn(), draft.titleAr(), draft.benefitType(), draft.benefitValue(), draft.promoCode(), draft.validFrom(), draft.validTo(), joinPipeList(draft.daysOfWeek()), draft.startTime(), draft.endTime(), draft.eligibilityKind(), eligibilityFingerprint(draft), draft.programmeKey(), draft.eligibilityTextEn(), draft.eligibilityTextAr()))` where `eligibilityFingerprint(draft)` joins sorted card keys/issuers/networks/types with `|` (deterministic, empty string when none). `OfferDedupeKeyV2` uses SHA-256 lowercase hex over `name=value` pairs (same field-separator style as `OfferDedupeKey`), normalizing title whitespace/case/punctuation, nullable fields to `""`, benefit value `stripTrailingZeros().toPlainString()`.

`BranchSpatialRepository`: change `FRESHNESS_FILTER` to the exact `COALESCE(...)` predicate from Interfaces; add `o.last_observed_at`, `o.source_id`, `COALESCE(o.dedupe_key_v2, o.dedupe_key) AS dedupe_key` to the select list of `NEARBY_SQL`, `ONLINE_SQL`, `CITY_SCOPED_SQL` and the `summary(Row)` constructor. Update `OfferSearchService.withCityScope` to copy `lastObservedAt` and `sourceId`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.importer.OfferDedupeKeyV2Test"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.OfferFreshnessIT --tests com.okta.developer.mfg.service.importer.OfferImportServiceIT --tests com.okta.developer.mfg.config.OfferSchemaColumnsIT --tests com.okta.developer.mfg.config.SchemaIndexIT"`
Expected: PASS. Update any existing `OfferImportServiceIT` tests that assert exact column/field sets only where the new fields are intentional.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/resources/config/liquibase/changelog/20261229120000_offer_observation_and_dedupe.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDedupeKeyV2.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferDedupeKeyV2Test.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java mfg/src/test/java/com/okta/developer/mfg/config/OfferSchemaColumnsIT.java mfg/src/test/java/com/okta/developer/mfg/config/SchemaIndexIT.java
git commit -m "feat(mfg): track offer observation time and v2 dedupe key"
```

---

### Task 2: Safe feed redirect handling (`SAUDI_CAR_OFFERS` 301 -> 200 and SSRF guard)

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/FeedRedirectPolicy.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceUrlPolicy.java` (add `isSafeRedirectUri(URI, boolean allowPrivateTargets)`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/FeedHttpClient.java` (add default 4-arg `getText(String sourceId, ...)`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/WebFeedClient.java` (manual redirect loop, timeouts/size per hop, logging, metric)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/OfferSourcesProperties.java` (`boolean allowPrivateRedirectTargets` default `false`)
- Modify: `mfg/src/main/resources/config/application.yml` (`mfg.allow-private-redirect-targets: false`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/AbstractRssOfferAdapter.java`, `CouponsRadarAdapter.java`, `CouponKhassmAdapter.java`, `KsaVoucherBankAdapter.java`, `KsaVoucherCodesAdapter.java`, `SaudiTawfeerAdapter.java` (call the 4-arg `getText(sourceId, ...)`)
- Create: `mfg/src/test/resources/fixtures/offers/saudicar-redirect.rss` (recorded 200 RSS body used after the recorded redirect)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/live/FeedRedirectPolicyTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/live/WebFeedClientTest.java` (Modify — local `HttpServer` redirect tests)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/live/SaudiCarOffersRssAdapterTest.java` (Modify — fixture mapping after redirect)

**Interfaces:**

- Consumes: `SourceUrlPolicy`, `OfferSourcesProperties`, `WebFeedClient.FeedHttpException`, adapter `sourceId` values (`SAUDI_CAR_OFFERS`, `COUPONS_RADAR`, `KSA_VOUCHER_BANK`, `KSA_VOUCHER_CODES`, `COUPON_KHASSM`, `SAUDI_TAWFEER`, etc. — use each adapter's existing source-id constant).
- Produces:
  - `public final class FeedRedirectPolicy { public static final int MAX_HOPS = 3; public record Next(URI target) {} public static Next next(URI current, String locationHeader, java.util.Set<URI> visited, boolean allowPrivateTargets); }` — throws `IllegalArgumentException` for invalid scheme, missing/invalid Location, credentials (`userInfo != null`), disallowed private/loopback/link-local/site-local/multicast/unspecified host, loop (`visited.contains(target)`), or exceeding `MAX_HOPS` (caller counts hops).
  - `SourceUrlPolicy.isSafeRedirectUri(URI target, boolean allowPrivateTargets)` — `http`/`https` only, no `userInfo`, host resolved by literal IP inspection (loopback `127.0.0.0/8`, `::1`, link-local `169.254.0.0/16`, `fe80::/10`, private `10/8`, `172.16/12`, `192.168/16`, `fc00::/7`, `0.0.0.0`) rejected unless allowlisted; hostnames resolving to those address classes rejected when not allowlisted (resolve via `InetAddress.getAllByName`, skip only when `allowPrivateTargets`).
  - `FeedHttpClient`: `default Mono<String> getText(String sourceId, String url, Duration timeout, int maxBytes) { return getText(url, timeout, maxBytes); }`; `WebFeedClient` overrides the 4-arg method and keeps the 3-arg method delegating to the 4-arg (`sourceId = "UNKNOWN"`).
  - `WebFeedClient` Spring constructor: `public WebFeedClient(WebClient.Builder builder, MeterRegistry registry, OfferSourcesProperties properties)`; test constructors: `public WebFeedClient(WebClient.Builder builder)` and `public WebFeedClient(WebClient.Builder builder, boolean allowPrivateRedirectTargets)` (SimpleMeterRegistry).
  - Metric counter `mfg.feed.redirects` with tags `source`, `status` (exports as `mfg_feed_redirects_total{source,status}`).
- Decision recorded: the configured `saudicaroffers` URL stays `https://saudicaroffers.com/feed`; the spec names no permanent destination and none is invented. Redirects are followed at fetch time by `WebFeedClient`.

- [ ] **Step 1: Write failing tests**

`FeedRedirectPolicyTest`:

```java
package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.net.URI;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FeedRedirectPolicyTest {
    @Test
    void allows_https_redirect_to_public_host() {
        var next = FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "https://b.example/feed.xml", Set.of(), false);
        assertThat(next.target()).isEqualTo(URI.create("https://b.example/feed.xml"));
    }

    @Test
    void rejects_invalid_scheme_credentials_loop_and_private_target() {
        assertThatThrownBy(() -> FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "ftp://b.example/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "https://u:p@b.example/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("credentials");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "https://a.example/feed", Set.of(URI.create("https://a.example/feed")), false))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("loop");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "http://127.0.0.1/feed", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("private");
        assertThatThrownBy(() -> FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "http://169.254.169.254/latest", Set.of(), false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(FeedRedirectPolicy.next(URI.create("https://a.example/feed"), "http://127.0.0.1/feed", Set.of(), true).target())
            .isEqualTo(URI.create("http://127.0.0.1/feed"));
    }
}
```

Extend `WebFeedClientTest` (using local `HttpServer` + `new WebFeedClient(WebClient.builder(), true)`):

```java
@Test
void follows_301_to_200_and_records_redirect_metric() { /* /old -> 301 Location /feed ; /feed -> 200 body "ok"; assert body "ok"; assert registry counter mfg.feed.redirects{source,status="301"} == 1 */ }

@Test
void rejects_redirect_loop_and_fourth_hop() { /* /loop -> 302 /loop; assert FeedRedirectPolicy/FeedRedirectException with "loop"; /h1->/h2->/h3->/h4 -> error */ }

@Test
void rejects_invalid_scheme_and_credentials_in_redirect() { /* Location ftp://..., http://u:p@127.0.0.1/... -> error */ }

@Test
void rejects_oversized_redirected_response() { /* /big -> 302 /large ; /large body 256 bytes, maxBytes 64 -> FeedPayloadTooLargeException */ }

@Test
void rejects_private_redirect_target_when_not_allowlisted() { /* new WebFeedClient(WebClient.builder()) hitting 127.0.0.1 redirect /old -> /feed on 127.0.0.1 must throw private-target error; direct 200 to 127.0.0.1 still works */ }
```

`SaudiCarOffersRssAdapterTest`: add `maps_recorded_301_then_200_body_fixture()` reading `saudicar-redirect.rss` via `stub(body)` and asserting the parsed rows' `sourceUrl`/title are non-empty (same assertions as the existing fixture test).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.importer.live.FeedRedirectPolicyTest" --tests "com.okta.developer.mfg.service.importer.live.WebFeedClientTest"`
Expected: FAIL — `FeedRedirectPolicy` missing, redirects not followed / private target not rejected.

- [ ] **Step 3: Implement redirect policy and WebFeedClient loop**

Implement `FeedRedirectPolicy.next(...)` and `SourceUrlPolicy.isSafeRedirectUri(...)` per Interfaces. In `WebFeedClient.getText(sourceId, url, timeout, maxBytes)`:

- Validate `timeout > 0`, `1 <= maxBytes <= MAX_BUFFER_BYTES`.
- Build `WebClient` with Reactor Netty `HttpClient.create().followRedirect(false)` and connect timeout 1 s (keep 3 s connect or set `CONNECT_TIMEOUT_MILLIS` to min(connect, timeout)); per hop call `.exchangeToMono(...)`:
  - status `2xx`: read body, check `body.length > maxBytes` → `FeedPayloadTooLargeException`, return body.
  - status `301,302,303,307,308`: read/release body, if hops == `FeedRedirectPolicy.MAX_HOPS` or missing Location → throw `FeedRedirectException`; compute `FeedRedirectPolicy.next(current, location, visited, allowPrivate)`; count metric `mfg.feed.redirects` tags `(sourceId, String.valueOf(status))`; log `originalUrl`, `finalUrl`, `statusChain`, `sourceId` (log sanitized `scheme://host/path` with query stripped; never log tokens/user-info); recurse with remaining/whole timeout per hop (reapply `timeout` and `maxBytes` for each hop) until 2xx.
  - other status: release body → `FeedHttpException(status, currentUrl)` (log redirect chain metric with status? emit metric for redirect status only; final failure is existing behavior).
- Add nested `public static class FeedRedirectException extends RuntimeException`.
- Each adapter passes its source-id constant through `http.getText(SOURCE_ID, config.getUrl(), ...)`. Keep 3-arg implementations in test stubs compiling via the default method.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.importer.SourceUrlPolicyTest" --tests "com.okta.developer.mfg.service.importer.live.FeedRedirectPolicyTest" --tests "com.okta.developer.mfg.service.importer.live.WebFeedClientTest" --tests "com.okta.developer.mfg.service.importer.live.SaudiCarOffersRssAdapterTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/live/FeedRedirectPolicy.java mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceUrlPolicy.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/FeedHttpClient.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/WebFeedClient.java mfg/src/main/java/com/okta/developer/mfg/config/OfferSourcesProperties.java mfg/src/main/resources/config/application.yml mfg/src/main/java/com/okta/developer/mfg/service/importer/live/AbstractRssOfferAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/CouponsRadarAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/CouponKhassmAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/KsaVoucherBankAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/KsaVoucherCodesAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/live/SaudiTawfeerAdapter.java mfg/src/test/resources/fixtures/offers/saudicar-redirect.rss mfg/src/test/java/com/okta/developer/mfg/service/importer/live/FeedRedirectPolicyTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/live/WebFeedClientTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/live/SaudiCarOffersRssAdapterTest.java
git commit -m "fix(mfg): follow safe feed redirects explicitly with ssrf and loop guards"
```

---

### Task 3: Eligibility contract, market semantics, candidate query, and feature/nearby properties

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/config/MfgFeatureProperties.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/config/NearbyProperties.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/MfgApp.java` (`@EnableConfigurationProperties` add both)
- Modify: `mfg/src/main/resources/config/application.yml` (`mfg.features.*` false, `mfg.nearby.*` defaults)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/TechnicalStructureTest.java` (ignore list add `MfgFeatureProperties`, `NearbyProperties`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferMarketPolicy.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java` (serving predicate in existing `findNearby`/`findOnline`/`findCityScoped`: drop `dataset_tier = 'CORE'`, apply market filter to all groups, explicit branch gate, freshness `COALESCE`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java` (drop `dataset_tier = 'CORE'`, shared `EXPIRY_FILTER`/`FRESHNESS_FILTER`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/NearbyQuery.java` (append `int offset, Set<String> categoryCodes, Set<String> offerTypeCodes, Set<Long> merchantIds, Set<String> brandKeys, Set<String> issuers`; keep existing 9-arg and 6-arg compatibility constructors; update `withLimit`, add `withOffset(int)`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/MfgFeaturePropertiesTest.java` (Create), `NearbyPropertiesTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferMarketPolicyTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferEligibilityIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMarketIT.java` (Modify), `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchBrowseIT.java` (Modify), `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java` (Modify), `mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java` (Modify)

**Interfaces:**

- Consumes: `GeoMarketResolver.resolveCountry(double, double) -> Optional<String>`; existing `BranchSpatialRepository.EXPIRY_FILTER`, `OfferDetailRepository.findServableById`.
- Produces:
  - `MfgFeatureProperties` record bound to `mfg.features`: components `Toggle taxonomy`, `Toggle nearbyBusinessMatching`, `Toggle insights` with `public record Toggle(boolean enabled) {}`; compact constructor defaults null toggles to `new Toggle(false)`; accessors `taxonomyEnabled()`, `nearbyBusinessMatchingEnabled()`, `insightsEnabled()`.
  - `NearbyProperties` record bound to `mfg.nearby`: components `int cityFallbackRadiusMetres` (default 15000, must be > 0), `OverpassProperties overpass` (default non-null) with `OverpassProperties(boolean enabled, String url, int cacheTtlHours, int staleRetentionDays, int timeoutMillis, int maxConcurrentRequests, long minRequestIntervalMillis, int maxRequestsPerHour)` defaults `false`, `https://overpass-api.de/api/interpreter`, `24`, `7`, `4000`, `1`, `2000`, `120`; validations throw `IllegalArgumentException` naming the property (mirroring `OfferLifecycleProperties`).
  - `OfferMarketPolicy` (`@Component`): `public MarketResolution resolve(double latitude, double longitude, String countryCodeOverride)` returning `record MarketResolution(boolean marketResolved, String resolvedCountry)`; validates override is 2 ASCII letters (uppercase) else throws `IllegalArgumentException("countryCode must be a 2-letter ISO code")`; `public boolean visible(String marketScope, String countryCode, MarketResolution resolution)` implementing §6.7 (`GLOBAL`/null always visible; `GCC` visible when resolvedCountry in `SA,AE,KW,QA,BH,OM`; `COUNTRY` visible when `countryCode.equals(resolvedCountry)`; unresolved shows only GLOBAL).
  - `OfferCandidateRepository` (`@Repository`): `public Flux<OfferSummary> findCandidates(NearbyQuery query, int freshnessTtlDays, int maxCandidates)` — returns servable candidates (no `LIMIT` below `maxCandidates = 2000`), columns include `last_observed_at`, `source_id`, `COALESCE(dedupe_key_v2, dedupe_key) AS dedupe_key`, nearest matching branch lateral (explicit `offer.branch_id` must match a branch within radius of the user point; branchless or merchant-branch offers get nearest branch of same merchant within radius for legacy grouping/anchor), and filters applied: status ACTIVE, `source_url IS NOT NULL`, `COALESCE(last_observed_at, last_verified_at)` freshness, `EXPIRY_FILTER`, market filter using `query.countryCode()` (empty means unresolved), `eligibilityKind`, card ids, merchantIds, issuers, `categories` legacy enum (`o.category`), `q`. `categoryCodes`/`offerTypeCodes`/`brandKeys` accepted but ignored until Tasks 7/16 add their tables/filters.
  - `NearbyQuery` fields (canonical 17 components): `double latitude, double longitude, int radiusMetres, EligibilityKind eligibilityKind, Long cardProductId, int limit, Set<OfferCategory> categories, String q, List<Long> cardProductIds, String countryCode, Set<String> cityKeys, int offset, Set<String> categoryCodes, Set<String> offerTypeCodes, Set<Long> merchantIds, Set<String> brandKeys, Set<String> issuers`; nulls normalized to empty sets/`0` offset; `countryCode` uppercased/trimmed as today.
- Base `application.yml` addition (exact):

```yaml
features:
  nearby-business-matching:
    enabled: false
  taxonomy:
    enabled: false
  insights:
    enabled: false
nearby:
  city-fallback-radius-metres: 15000
  overpass:
    enabled: false
    url: https://overpass-api.de/api/interpreter
    cache-ttl-hours: 24
    stale-retention-days: 7
    timeout-millis: 4000
    max-concurrent-requests: 1
    min-request-interval-millis: 2000
    max-requests-per-hour: 120
```

- [ ] **Step 1: Write failing tests**

`MfgFeaturePropertiesTest` / `NearbyPropertiesTest`: construct records with values and assert defaults (`new MfgFeatureProperties(null, null, null).taxonomyEnabled()` false; `new NearbyProperties(0, null)` throws `IllegalArgumentException` containing `city-fallback-radius-metres`; invalid overpass timeout/limits throw). Use `ApplicationContextRunner` + `@EnableConfigurationProperties(MfgFeatureProperties.class)` with `mfg.features.taxonomy.enabled=true` to prove binding, and same for `NearbyProperties` with defaults.
`OfferMarketPolicyTest`:

```java
@Test void global_and_null_scope_visible_in_every_market_and_unresolved_country() { /* GLOBAL visible with resolution(false, null) and (true,"SA") */ }
@Test void gcc_visible_only_for_gcc_resolved_countries() { /* GCC visible for SA,QAT etc? exact set SA,AE,KW,QA,BH,OM; not for "" */ }
@Test void country_scope_requires_matching_resolved_country() { /* COUNTRY SA visible with SA, not AE; override AE changes resolution */ }
@Test void invalid_country_code_override_is_rejected() { assertThatThrownBy(() -> policy.resolve(24.7, 46.7, "SAU")).isInstanceOf(IllegalArgumentException.class); }
```

`OfferEligibilityIT` (real SQL, Testcontainers):

```java
void dataset_tier_channel_category_and_eligibility_do_not_implicitly_filter() // insert BACKGROUND + ONLINE + NONE + no card + channel ONLINE and IN_STORE + active fresh; both returned by search near Riyadh and detail
void withdrawn_expired_and_no_source_url_offers_are_excluded()
void explicit_market_restriction_is_honoured_for_all_channels() // COUNTRY SA visible at Riyadh not Dubai; GCC visible in both; GLOBAL visible in London; unresolved London reports marketResolved=false, resolvedCountry=null, only GLOBAL
void explicit_branch_restriction_outside_radius_excludes_offer_but_same_brand_branch_does_not_satisfy_it() // offer.branch_id = branch B outside radius, branch A same merchant inside radius -> absent
void categories_enum_filter_still_filters_legacy_enum() // existing behavior retained
```

Modify existing expectations: `OfferSearchMarketIT.online_market_gating_by_resolved_country` remains valid for ONLINE; add non-online market assertion; `OfferSearchBrowseIT.anonymous_nearby_returns_only_core_offers_and_never_background` is replaced by `anonymous_nearby_serves_background_and_core_offers` (assert a fresh BACKGROUND offer with source_url is returned); `OfferDetailResourceIT` adjust `non_servable_offers...` (BACKGROUND now servable; expired/withdrawn/missing source_url/stale remain 404).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferMarketPolicyTest" --tests "com.okta.developer.mfg.config.MfgFeaturePropertiesTest" --tests "com.okta.developer.mfg.config.NearbyPropertiesTest"`
Expected: FAIL — classes not found. (Integration tests in this task also fail until the SQL change.)

- [ ] **Step 3: Implement properties, market policy, candidate repository, eligibility SQL**

Implement the records exactly as in Interfaces; add `@ConfigurationProperties` annotations and validation in compact constructors. Register in `MfgApp` and `TechnicalStructureTest`. Apply `application.yml` block under `mfg:`.

`OfferMarketPolicy` uses `GeoMarketResolver`; `OfferSearchService` uses it (in Task 4) to set `resolution`. `OfferCandidateRepository` builds SQL with the serving predicate:

```sql
WHERE o.status = 'ACTIVE'
  AND o.source_url IS NOT NULL
  AND COALESCE(o.last_observed_at, o.last_verified_at) >= (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))
  /* EXPIRY_FILTER */
  AND (o.market_scope IS NULL OR o.market_scope = 'GLOBAL'
       OR (o.market_scope = 'GCC' AND :country IN ('SA','AE','KW','QA','BH','OM'))
       OR (o.market_scope = 'COUNTRY' AND o.country_code = :country))
```

with `LEFT JOIN LATERAL` nearest branch same merchant within `:radius_m` whose id equals `o.branch_id` when `o.branch_id IS NOT NULL`, filter `AND (o.branch_id IS NULL OR nb.branch_id IS NOT NULL)`; select branch fields from `nb` (`NULL` when none). Add explicit user filters: `merchantIds` (`o.merchant_id = ANY(string_to_array(:merchant_ids, ',')::bigint[])`), `issuers` (EXISTS `eligibility_rule er` with `er.kind='CARD'` and token match on `er.card_issuer` or joined `card_product.issuer`), legacy `categories`, `cardProductIds`, `eligibilityKind`, `q` (reuse `Q_FILTER` pattern from `BranchSpatialRepository`). Bound parameters only; never string-interpolate values.

In `BranchSpatialRepository`, replace the old CORE/channel predicates with the serving predicate for the legacy flag-off queries (keep their group shape: branch-nearby, online, city-scoped non-online); add market filter to nearby/city queries; `OfferDetailRepository` drops `o.dataset_tier = 'CORE'` and continues using shared `EXPIRY_FILTER` + `FRESHNESS_FILTER`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferMarketPolicyTest" --tests "com.okta.developer.mfg.config.MfgFeaturePropertiesTest" --tests "com.okta.developer.mfg.config.NearbyPropertiesTest" --tests "com.okta.developer.mfg.TechnicalStructureTest"`
and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferEligibilityIT --tests com.okta.developer.mfg.service.search.OfferSearchMarketIT --tests com.okta.developer.mfg.web.rest.OfferSearchBrowseIT --tests com.okta.developer.mfg.web.rest.OfferDetailResourceIT --tests com.okta.developer.mfg.OfferFreshnessIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/config/MfgFeatureProperties.java mfg/src/main/java/com/okta/developer/mfg/config/NearbyProperties.java mfg/src/main/java/com/okta/developer/mfg/MfgApp.java mfg/src/main/resources/config/application.yml mfg/src/test/java/com/okta/developer/mfg/TechnicalStructureTest.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferMarketPolicy.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/NearbyQuery.java mfg/src/test/java/com/okta/developer/mfg/config/MfgFeaturePropertiesTest.java mfg/src/test/java/com/okta/developer/mfg/config/NearbyPropertiesTest.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferMarketPolicyTest.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferEligibilityIT.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMarketIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchBrowseIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java mfg/src/test/java/com/okta/developer/mfg/OfferFreshnessIT.java
git commit -m "feat(mfg): enforce serving eligibility and explicit market semantics"
```

---

### Task 4: Ranking comparator, source diversity, global pagination stream, and response contract

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferRankingService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferCategoryTerm.java`, `OfferMatch.java`, `MatchAnchor.java`, `AppliedFilters.java`, `FacetEntry.java`, `FacetCounts.java` (all in `repository` package; `OfferMatch` and `MatchAnchor` may be created empty-shaped now and populated in Tasks 15/16)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java` (append `List<List<String>> categoryPaths, List<OfferCategoryTerm> categoryTerms, List<String> offerTypes, String brandKey, OfferMatch match, String anchorType`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetail.java` (append same taxonomy/brand/match/anchor/distance components: `Instant lastObservedAt, List<List<String>> categoryPaths, List<OfferCategoryTerm> categoryTerms, List<String> offerTypes, String brandKey, OfferMatch match, String anchorType, Double distanceMetres`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbySearchResponse.java` (add `List<OfferSummary> unmatched, int total, int returned, boolean hasMore, int nextOffset, boolean marketResolved, String resolvedCountry, int taxonomyVersion, AppliedFilters applied, FacetCounts facets`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java` + `OfferCandidateRepository.java` (selects/new summary constructor defaults for new fields; `OfferDetailRepository` defaults for `OfferDetail`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java` (global stream, dedupe by serving key, rank, diversify, slice, partition; `withCityScope` copies all fields)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java` (add `offset`, `merchantIds`, `issuers`, `countryCode`; clamp offset `0..2000`; validate countryCode; reject negative offset? clamp negative to 0; pass full `NearbyQuery`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferRankingServiceTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchStreamIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java` (Modify), `OfferSearchBrowseIT.java` (Modify), `OfferSearchMarketIT.java` (Modify)

**Interfaces:**

- Consumes: `OfferCandidateRepository.findCandidates(NearbyQuery, int, int)`; `OfferMarketPolicy.resolve(...)`; `BranchSpatialRepository` legacy flag-off queries; `OfferSummary` extended (Task 1 fields).
- Produces:
  - `public class OfferRankingService { public OfferRankingService(Clock clock); public Comparator<OfferSummary> comparator(String q); public List<OfferSummary> rank(List<OfferSummary> candidates, String q); public List<OfferSummary> diversify(List<OfferSummary> ranked, int limit); public List<OfferSummary> page(List<OfferSummary> diversified, int offset, int limit); public static int sourceQuota(int limit); public static String servingDedupeKey(OfferSummary offer); }`
  - `repository` records: `OfferCategoryTerm(String code, String dimension, BigDecimal confidence, boolean isPrimary)`, `MatchAnchor(String type, Long businessPlaceId, String nameEn, String nameAr, Double latitude, Double longitude, String source)`, `OfferMatch(String method, String reasonCode, BigDecimal confidence, String restriction, String restrictionMatch, MatchAnchor anchor, Integer distanceMetres)`, `AppliedFilters(List<String> category, List<String> offerTypes, List<Long> merchantIds, List<String> issuers)`, `FacetEntry(String code, long count)`, `FacetCounts(List<FacetEntry> domain, List<FacetEntry> offerType)`.
  - `NearbySearchResponse` full canonical signature in this order: `(List<OfferSummary> nearby, List<OfferSummary> online, List<OfferSummary> unmatched, double centreLatitude, double centreLongitude, int radiusMetres, int total, int returned, boolean hasMore, int nextOffset, boolean marketResolved, String resolvedCountry, int taxonomyVersion, AppliedFilters applied, FacetCounts facets)`.
  - `OfferRankingService` comparator order (ascending keys, lower is better): (1) `BRANCH` (`match.method == "BRANCH"` or, when `match == null`, `branchId != null && distanceMetres != null && channel != ONLINE`), (2) `CITY` (`match.method == "CITY"` or `match == null && cityKey != null && branchId == null`), (3) `BRAND`, (4) `PRODUCT_EXACT`, (5) `PRODUCT_CATEGORY` (including `WEBSITE` grouped with product match tier 4/5; exact method order `BRANCH,CITY,BRAND,PRODUCT_EXACT,WEBSITE,PRODUCT_CATEGORY`), (6) unanchored `ONLINE` (`match == null || match.anchor() == null` and `channel == ONLINE`), (7) unmatched non-online, (8) text relevance from `q`: exact `merchantNameEn`/`merchantNameAr`/`brandKey` match (normalized) = 0, title contains token = 1, summary contains token = 2, none = 3, (9) freshness bucket from `lastObservedAt` vs `clock.instant()`: `<=24h` = 0, `<=3d` = 1, `<=7d` = 2, else 3, (10) `distanceMetres` ascending nulls last, (11) `match.confidence` descending nulls last, (12) `sourcePriority` ascending nulls last, (13) `sourceId` ascending nulls last then `id` ascending. `servingDedupeKey(offer)` returns `id`-independent key = `dedupeKey` (repository already supplies `COALESCE(dedupe_key_v2, dedupe_key)` into `dedupeKey`; fall back to `sourceId + ":" + one of fields` only when null: use `"offer:" + offer.id()`).
  - `OfferNearbyResource.nearby(...)` query params final (for Task 3/4 params; Task 7 adds `category`/`offerTypes`, Task 16 adds `brandKeys`): `lat`, `lon`, `radius` default `10000`, `limit` default `50`, `offset` default `0`, `categories` (legacy enum alias), `q`, `cardProductId`, `cardProductIds`, `eligibilityKind`, `merchantIds`, `issuers`, `countryCode`.
- Decision recorded: `taxonomyVersion` in the response is `0` while the taxonomy flag is off and `1` when on (filled in Task 7); `facets` is empty lists until Task 7; `unmatched` is always `[]` until Task 16 (flag-off grouping).

- [ ] **Step 1: Write failing tests**

`OfferRankingServiceTest`:

```java
package com.okta.developer.mfg.service.search;

class OfferRankingServiceTest {
    // helper: summary(id, sourceId, sourcePriority, match, anchorType, channel, lastObservedAt, distanceMetres, titleEn, lastVerifiedAt, cityKey, branchId)
    @Test void comparator_orders_branch_then_city_then_brand_then_product_then_category_then_unanchored_online_then_unmatched() { /* synthetic list shuffled; assert ranked ids order exact */ }
    @Test void freshness_buckets_tie_break_after_text_relevance_and_distance() { /* clock fixed 2026-12-29T12:00Z; offers observed now, 2d ago, 5d ago; same relevance -> now first, 2d second, 5d third; distance ascending before confidence descending */ }
    @Test void deterministic_under_equal_timestamps_uses_source_priority_then_source_id_then_offer_id() { /* identical everything except priority/sourceId/id -> exact order */ }
    @Test void source_quota_is_at_least_two_at_six_seventeen_at_fifty_and_forty_at_one_twenty() { assertThat(OfferRankingService.sourceQuota(6)).isEqualTo(2); assertThat(OfferRankingService.sourceQuota(50)).isEqualTo(17); assertThat(OfferRankingService.sourceQuota(120)).isEqualTo(40); assertThat(OfferRankingService.sourceQuota(1)).isEqualTo(1); }
    @Test void diversity_limits_each_source_in_first_pass_and_fills_normally() { /* 4 sources same ranks, limit 6 -> first 6 of diversified has max 2 per source; single-source list unchanged */ }
    @Test void page_slices_global_stream_by_offset_and_limit() { /* diversify 10 rows, page(0,3), page(3,3) disjoint, order stable */ }
}
```

`OfferSearchStreamIT`:

```java
@Test void repo_does_not_limit_before_ranking_and_stream_pages_are_stable_with_total_and_next_offset() { /* insert 5 fresh eligible offers from 3 sources with fixed priorities; GET /api/offers/nearby?lat=24.7136&lon=46.6753&limit=2&offset=0 -> returned=2,total=5,hasMore=true,nextOffset=2; offset=2 -> next page disjoint and ordered; offset=4 -> nextOffset=5,hasMore=false */ }
@Test void limit_six_includes_multiple_sources_from_same_day_imports() { /* 4 sources each 3 offers same-day identical timestamps; limit=6 -> first 6 contains at most 2 per source and >=3 distinct sources */ }
@Test void page_slicing_partitions_into_nearby_online_unmatched_without_breaking_global_order() { /* flag off in this task: only nearby+online; assert online/nearby partition by channel and distance rules; unmatched empty */ }
@Test void market_resolved_and_resolved_country_are_reported() { /* Riyadh -> marketResolved=true,resolvedCountry="SA"; London -> marketResolved=false,resolvedCountry=null */ }
@Test void country_code_override_changes_market_resolution_and_invalid_override_is_400() { /* countryCode=AE at Riyadh -> resolvedCountry AE; countryCode=SAU -> 400 */ }
```

Update `OfferNearbyResourceIT` existing assertions that depended on defaults `returns_six_nearby_and_nine_online_core_offers_with_defaults` (new total includes BACKGROUND/non-CORE fresh eligible offers: assert groups by `channel`/branch presence and response fields `total`, `returned`, `hasMore`, `nextOffset`, `unmatched=[]`; keep counts consistent with seed data after recomputing expected counts from the new contract); add `clamps_offset_and_accepts_merchant_ids_and_issuers_filters`; `rejects_invalid_browse_filters` add invalid countryCode 400.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferRankingServiceTest"`
Expected: FAIL — `OfferRankingService` missing.

- [ ] **Step 3: Implement ranking, stream, and response contract**

Implement `OfferRankingService` exactly to the comparator order; use `Locale.ROOT` normalization for text comparison and `Clock` for freshness buckets. `OfferSearchService.search(NearbyQuery)`:

- Resolve market: `OfferMarketPolicy.resolve(lat, lon, query country code override)`. When override present validate first via `OfferMarketPolicy` (maps `IllegalArgumentException` to `ResponseStatusException(BAD_REQUEST, ...)` in resource). Build effective query with `countryCode = resolution.resolvedCountry() == null ? "" : resolution.resolvedCountry()`, `offset` clamped, `limit` clamped.
- Fetch candidates from `OfferCandidateRepository.findCandidates(effective, ttl, 2000)` (flag off and on both use candidate stream; flag-off grouping implemented in Task 16 semantics: `nearby` = non-online rows with `branchId != null` or city-scoped non-online with cityKey in `cityKeysWithin`, `online` = channel ONLINE, `unmatched` = empty; rows with no branch/city/non-online excluded).
- Dedupe: sort candidates by `RANK_ORDER` then keep first per `OfferRankingService.servingDedupeKey`; rank with comparator(q); diversify(limit); page(offset, limit); partition page into groups; compute `total` = deduped eligible count; `returned` = page size; `hasMore = offset + returned < total`; `nextOffset = offset + returned`. Response `unmatched` is `List.of()` until Task 16 (flag off path); `applied` = `new AppliedFilters(List.copyOf(query.categoryCodes()), List.copyOf(query.offerTypeCodes()), List.copyOf(query.merchantIds()), List.copyOf(query.issuers()))`; `taxonomyVersion = 0` until Task 7; `facets = new FacetCounts(List.of(), List.of())` until Task 7.
- `OfferNearbyResource` validates/constructs full `NearbyQuery`, maps validation errors to 400.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferRankingServiceTest"`
and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferSearchStreamIT --tests com.okta.developer.mfg.web.rest.OfferNearbyResourceIT --tests com.okta.developer.mfg.web.rest.OfferSearchBrowseIT --tests com.okta.developer.mfg.service.search.OfferSearchMarketIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search/OfferRankingService.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferCategoryTerm.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferMatch.java mfg/src/main/java/com/okta/developer/mfg/repository/MatchAnchor.java mfg/src/main/java/com/okta/developer/mfg/repository/AppliedFilters.java mfg/src/main/java/com/okta/developer/mfg/repository/FacetEntry.java mfg/src/main/java/com/okta/developer/mfg/repository/FacetCounts.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetail.java mfg/src/main/java/com/okta/developer/mfg/service/search/NearbySearchResponse.java mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferRankingServiceTest.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchStreamIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchBrowseIT.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMarketIT.java
git commit -m "feat(mfg): rank offers globally with source diversity and cursor paging"
```

---

## Slice 2 — Taxonomy foundation

### Task 5: Taxonomy schema, v1 seed terms, and weighted classifier

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261229121000_offer_taxonomy.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (register after the Task 1 changelog)
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyTerm.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyAssignment.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferTaxonomyView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyClassifier.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java` (`offer_taxonomy_term` before `offer`; `taxonomy_term` after it)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferTaxonomySchemaIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyClassifierTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferSchemaColumnsIT.java` (Modify expected `taxonomy_version` integer)

**Interfaces:**

- Consumes: `OfferCategory` (15 enum values `DINING, GROCERY, SHOPPING, ENTERTAINMENT, TRAVEL, AUTOMOTIVE, TELECOM, EDUCATION, FINANCE, HEALTH, BEAUTY, HOME, FAMILY, SERVICES, OTHER`), `EligibilityKind`, `OfferBenefitType`, `OfferChannel`.
- Produces:
  - Changelog `20261229121000_offer_taxonomy.xml` changeSet `20261229121000-1`: `offer.taxonomy_version integer` nullable; `taxonomy_term` (`code varchar(64)` PK, `dimension varchar(16)` not null, `parent_code varchar(64)` FK `taxonomy_term(code)`, `label_en varchar(128)` not null, `label_ar varchar(128)` not null, `sort_order integer` not null, `active boolean` not null default true, unique `(dimension, parent_code, code)`); `offer_taxonomy_term` (`offer_id bigint` FK `offer(id)`, `term_code varchar(64)` FK `taxonomy_term(code)`, `confidence numeric(4,3)`, `derived_by varchar(24)`, `taxonomy_version integer`, `is_primary boolean` not null default false, PK `(offer_id, term_code)`); indexes `ix_offer_taxonomy_term__term(term_code, offer_id)`, `ix_offer_taxonomy_term__offer(offer_id)`. Seed **all 68** terms from spec §9.1 (55 `DOMAIN`: 11 roots + 44 children) and §9.3 (13 `OFFER_TYPE`: `card_offer, membership, coupon_code, discount, cashback, free_delivery, bogo, free_item, bundle, upgrade, trial, points, other`) with exact `label_en`/`label_ar`/`parent_code`; sibling `sort_order` 10, 20, 30, ... in table order; `active = true`.
  - `public record TaxonomyTerm(String code, String dimension, String parentCode, String labelEn, String labelAr, int sortOrder, boolean active) {}`
  - `public record TaxonomyAssignment(String termCode, BigDecimal confidence, String derivedBy, int taxonomyVersion, boolean primary) {}` (`derivedBy` values `"SOURCE" | "RULES" | "BACKFILL"`; classifier emits `"RULES"`).
  - `public record OfferTaxonomyView(List<List<String>> categoryPaths, List<OfferCategoryTerm> categoryTerms, List<String> offerTypes) { public static OfferTaxonomyView empty() { return new OfferTaxonomyView(List.of(), List.of(), List.of()); } }` — `categoryPaths` is root-to-leaf code arrays e.g. `[["food_drink", "food_drink.grocery"]]`; `categoryTerms` DOMAIN terms only; `offerTypes` OFFER_TYPE codes only.
  - `public class OfferTaxonomyClassifier { public static final int VERSION = 1; public record TaxonomyInput(OfferCategory category, OfferChannel channel, String titleEn, String titleAr, String summaryEn, String summaryAr, EligibilityKind eligibilityKind, boolean hasCardProduct, boolean hasProgramme, String promoCode, OfferBenefitType benefitType, String merchantCategoryCode, String categoryText) {} public List<TaxonomyAssignment> classify(TaxonomyInput input, String derivedBy); public List<TaxonomyAssignment> classify(TaxonomyInput input); }` — weighted pipeline: explicit `merchantCategoryCode`/`categoryText` (source category when valid) → structured fields (benefit type, promo code, eligibility, card/programme linkage) → English/Arabic title+summary lexicon → merchant/brand category (`merchantCategoryCode`) → `other.general`; keep scores `>= 0.55` (except the always-kept primary domain), max 3 `DOMAIN` terms, max 4 `OFFER_TYPE` terms, exactly one `DOMAIN` assignment with `primary = true` and all `OFFER_TYPE` rows `primary = false`; legacy `OfferCategory` default mapping per spec §9.2 (`SHOPPING` maps `shopping.general` only with shopping evidence in text/category text, else `other.general`; `EDUCATION` → `education_family.schools` when school/مدرسة/مدارس present else `education_family.classes`); offer-type derivation per spec §9.3 (multi-valued: `card_offer` when `eligibilityKind == CARD` or `hasCardProduct`; `membership` when `PROGRAMME` / `hasProgramme` / explicit membership wording; `coupon_code` when promo code non-blank; `discount` for `PERCENT|FIXED_AMOUNT|PROMO_PRICE`; each other benefit type maps to its code; `other` when `benefitType == OTHER` or no stronger type evidence; a coupon code + discount + card offer yields 3 offer-type assignments). Legacy `OfferSourceSupport.classifyCategory` stays as-is (legacy enum hint); this classifier is authoritative for taxonomy rows.
- Decision recorded: `taxonomy_version` lives in `20261229121000_offer_taxonomy.xml` and starts `NULL` so every existing row is stale for the Task 26 backfill.

- [ ] **Step 1: Write failing tests**

`OfferTaxonomySchemaIT`:

```java
@IntegrationTest
class OfferTaxonomySchemaIT {
    @Autowired DatabaseClient db;
    @Test void seeds_fifty_five_domains_and_thirteen_offer_types_with_bilingual_labels() { /* GROUP BY dimension -> DOMAIN 55, OFFER_TYPE 13; food_drink.grocery en "Groceries" ar "البقالة"; food_drink root en "Food & drink"; coupon_code ar non-blank; card_offer dimension OFFER_TYPE */ }
    @Test void offer_taxonomy_term_has_composite_pk_and_indexes() { /* pg_indexes/indexdef assertions for ix_offer_taxonomy_term__term, ix_offer_taxonomy_term__offer; offer.taxonomy_version integer nullable */ }
    @Test void every_parent_code_references_an_existing_root() { /* 11 DOMAIN roots have parent_code IS NULL; no orphan parent_code rows */ }
}
```

`OfferTaxonomyClassifierTest`:

```java
class OfferTaxonomyClassifierTest {
    private final OfferTaxonomyClassifier classifier = new OfferTaxonomyClassifier();
    @Test void maps_all_fifteen_legacy_categories_to_v1_defaults() { /* every OfferCategory enum -> spec §9.2 default primary term (with evidence where required) */ }
    @Test void shopping_requires_shopping_evidence_else_other_general() { /* SHOPPING + title "Weekly deal" -> primary other.general; SHOPPING + "Fashion sale" -> shopping.fashion */ }
    @Test void classifies_arabic_title_and_summary() { /* titleAr "خصم 30% على البقالة", category DINING, PERCENT, promo SAVE30 -> food_drink.grocery primary + discount + coupon_code */ }
    @Test void multi_label_output_caps_domains_and_offer_types_and_keeps_single_primary() { /* <=3 DOMAIN, <=4 OFFER_TYPE, exactly one primary DOMAIN, non-fallback confidences >= 0.55, OFFER_TYPE primary false */ }
    @Test void structured_fields_drive_offer_types() { /* CARD+cardProduct+PERCENT+promo -> card_offer, discount, coupon_code; FREE_DELIVERY -> free_delivery; PROGRAMME wording membership -> membership */ }
}
```

`OfferSchemaColumnsIT` add `"taxonomy_version"` expected integer nullable.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifierTest"`
Expected: FAIL — `OfferTaxonomyClassifier` not found. Schema IT fails until changelog applies.

- [ ] **Step 3: Implement schema changelog, seed rows, classifier**

Author the changelog with seed rows via `<insert tableName="taxonomy_term">` (or one `<sql>` multi-row `INSERT`); copy exact labels/parents from spec §9.1/§9.3. Register in `master.xml`; update `TestDataCleaner.PURGE_ORDER`. Implement `OfferTaxonomyClassifier`: normalize Arabic (strip diacritics/tatweel, unify alef/ya/ta marbuta, lowercase English), static v1 lexicon per domain leaf + offer-type wording, score structured > explicit merchant category > title > summary, merge duplicate codes by max score, sort descending score then spec order, select top 3 domains / top 4 offer types >= 0.55, set primary = highest scoring domain, ensure at least one domain (`other.general` 0.40 allowed as primary when nothing reaches 0.55); pass `derivedBy` through.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifierTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.config.OfferTaxonomySchemaIT" --tests "com.okta.developer.mfg.config.OfferSchemaColumnsIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/resources/config/liquibase/changelog/20261229121000_offer_taxonomy.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyTerm.java mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyAssignment.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferTaxonomyView.java mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyClassifier.java mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java mfg/src/test/java/com/okta/developer/mfg/config/OfferTaxonomySchemaIT.java mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyClassifierTest.java mfg/src/test/java/com/okta/developer/mfg/config/OfferSchemaColumnsIT.java
git commit -m "feat(mfg): add taxonomy v1 schema, seed terms and weighted classifier"
```

---

### Task 6: Taxonomy persistence and import-time recomputation

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (constructor gains `OfferTaxonomyService` and `MfgFeatureProperties`; inside the per-offer transaction after `replaceChildren`, recompute when `features.taxonomyEnabled()`, otherwise clear taxonomy rows and leave `offer.taxonomy_version` null)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyImportIT.java` (Create), `OfferTaxonomyImportFlagOffIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/TaxonomyRepositoryIT.java` (Create)

**Interfaces:**

- Consumes: `OfferTaxonomyClassifier.TaxonomyInput`, `TaxonomyAssignment`, `OfferImportService` `persist`/`applyDraft`/`replaceChildren` transaction (`tx.transactional`), `MfgFeatureProperties.taxonomyEnabled()`.
- Produces:
  - `public class TaxonomyRepository`:
    - `public Flux<TaxonomyTerm> findActiveTerms()` (ordered `dimension, sort_order, code`);
    - `public Mono<TaxonomyTerm> findByCode(String code)`;
    - `public Mono<Boolean> existsActiveCode(String code, String dimension)`;
    - `public Mono<Void> replaceOfferTerms(Long offerId, List<TaxonomyAssignment> assignments, int taxonomyVersion)` (DELETE existing offer rows, INSERT assignments, `UPDATE offer SET taxonomy_version = :version WHERE id = :offerId`, inside caller tx);
    - `public Mono<Void> clearOfferTerms(Long offerId)` (delete rows + `taxonomy_version = NULL`);
    - `public Mono<OfferTaxonomyView> findOfferTaxonomy(Long offerId)` and `public Mono<Map<Long, OfferTaxonomyView>> findOfferTaxonomy(Collection<Long> offerIds)` (recursive CTE over `taxonomy_term.parent_code` producing root-to-leaf `categoryPaths`, `categoryTerms` ordered primary first then code, `offerTypes` ordered by term sort_order/code; missing → `OfferTaxonomyView.empty()`).
  - `public class OfferTaxonomyService` (`@Service`): constructor `OfferTaxonomyService(TaxonomyRepository repository, OfferTaxonomyClassifier classifier)`; `public Mono<Void> recompute(Long offerId, OfferTaxonomyClassifier.TaxonomyInput input, String derivedBy)`; `public Mono<Void> clear(Long offerId)`; `public Mono<OfferTaxonomyView> view(Long offerId)`; `public Mono<Map<Long, OfferTaxonomyView>> views(Collection<Long> offerIds)`.
  - `OfferImportService` builds `TaxonomyInput` from draft + `resolved` card/programme linkage (`hasCardProduct = resolved.cardProductId() != null || !draft.cardKeys().isEmpty() || !draft.cardIssuers().isEmpty() || !draft.cardNetworks().isEmpty() || !draft.cardTypes().isEmpty()`, `hasProgramme = resolved.programmeId() != null || !blank(draft.programmeKey())`, `merchantCategoryCode = null` in this task, `categoryText = String.join(" ", draft.titleEn(), draft.titleAr(), draft.summaryEn(), draft.summaryAr())`).
- Decision recorded: flag off ⇒ imports do not classify and clear prior taxonomy rows, so every offer's taxonomy fields are empty (§10.1).

- [ ] **Step 1: Write failing tests**

`TaxonomyRepositoryIT`: `replaceOfferTerms_replaces_rows_and_sets_offer_taxonomy_version`, `findOfferTaxonomy_builds_root_to_leaf_paths_and_primary_first_terms` (`food_drink.grocery` primary + `shopping` secondary + `coupon_code`,`discount` → paths `[["food_drink","food_drink.grocery"],["shopping"]]`, primary first, `offerTypes == ["coupon_code","discount"]`), `findOfferTaxonomy_returns_empty_view_when_no_rows`, `clearOfferTerms_removes_rows_and_nulls_version`.
`OfferTaxonomyImportIT` (`@IntegrationTest @TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")`):

```java
@Test void import_writes_taxonomy_rows_and_version_one() { /* import CARD + promo SAVE10 + PERCENT draft via ListSourceAdapter; assert offer_taxonomy_term has primary domain, coupon_code, discount, card_offer; derived_by RULES; offer.taxonomy_version = 1 */ }
@Test void reimport_replaces_prior_taxonomy_rows_without_duplicates() { /* re-import changed title/benefit; old terms gone, new set present */ }
```

`OfferTaxonomyImportFlagOffIT` (default profile): `import_writes_no_taxonomy_rows_and_version_stays_null` (table count 0, `taxonomy_version IS NULL`).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.TaxonomyRepositoryIT" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyImportIT"`
Expected: FAIL — missing `TaxonomyRepository`/`OfferTaxonomyService` and no rows written.

- [ ] **Step 3: Implement repository, service, import hook**

Implement `TaxonomyRepository` with `DatabaseClient` SQL (bounded max 7 rows per offer inserted with bound parameters). Implement `OfferTaxonomyService`. In `OfferImportService.persist` chain inside `tx.transactional`: `upsert(...).flatMap(offer -> replaceChildren(...).then(recomputeTaxonomy(offer, draft, resolved))).thenReturn(offer)` so rollback keeps children and taxonomy consistent; when flag off call `taxonomy.clear(offer.getId())`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.TaxonomyRepositoryIT" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyImportIT" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyImportFlagOffIT" --tests "com.okta.developer.mfg.service.importer.OfferImportServiceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyRepository.java mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyImportIT.java mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyImportFlagOffIT.java mfg/src/test/java/com/okta/developer/mfg/repository/TaxonomyRepositoryIT.java
git commit -m "feat(mfg): persist offer taxonomy on import and expose taxonomy views"
```

---

### Task 7: Taxonomy filters (`category`, `offerTypes`), parent expansion, facets, and response taxonomy fields

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java` (add `category` and `offerTypes`; validate; 400 `taxonomy_disabled` when flag off; unknown codes 400)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java` (taxonomy filters via `offer_taxonomy_term`; `computeFacets`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyRepository.java` (`expandWithDescendants`, `fillZeroCounts`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java` (`expandCodes`, `facets`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java` (enrich summaries with taxonomy, facets, applied, `taxonomyVersion`, legacy `categories` mapping when flag on)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java`, `mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java` (merge `OfferTaxonomyView` into `OfferDetail`; empty when flag off)
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/errors/FeatureDisabledException.java`; modify `mfg/src/main/java/com/okta/developer/mfg/web/rest/errors/ExceptionTranslator.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferTaxonomyFilterIT.java` (Create), `OfferTaxonomyFlagOffIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyFacetIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java` (Modify assertions), `OfferNearbyResourceIT.java` (Modify)

**Interfaces:**

- Consumes: `OfferTaxonomyService`, `TaxonomyRepository`, `OfferSearchService`, `OfferSummary`/`OfferDetail` taxonomy components (Task 4), `NearbyQuery.categoryCodes`/`offerTypeCodes` (Task 3), `MfgFeatureProperties`.
- Produces:
  - `OfferNearbyResource.nearby(...)` adds `@RequestParam(name = "category", required = false) List<String> category` and `@RequestParam(name = "offerTypes", required = false) List<String> offerTypes`.
  - `TaxonomyRepository.expandWithDescendants(Set<String> codes) -> Mono<Set<String>>` (recursive CTE; seed codes + all descendants via `parent_code`); `fillZeroCounts(List<FacetEntry> counts, String dimension) -> Mono<List<FacetEntry>>` (all active terms of dimension present, count 0 when absent, sorted `sort_order, code`; parent rollup counts distinct offers).
  - `OfferCandidateRepository.computeFacets(NearbyQuery baseQuery, int freshnessTtlDays, boolean includeCategoryFilter, boolean includeOfferTypeFilter) -> Mono<FacetCounts>`: same serving/filter predicate as `findCandidates`; domain facet ignores `baseQuery.categoryCodes()` (applies offer-type + other filters); offer_type facet ignores `offerTypeCodes()` (applies category + other filters); counts DISTINCT offers per term and ancestor (an offer with two terms under one parent counts once under the parent); never paginated or limited.
  - `OfferTaxonomyService.facets(NearbyQuery query, int freshnessTtlDays) -> Mono<FacetCounts>` fills zero counts for every active `DOMAIN` and `OFFER_TYPE` term.
  - `FeatureDisabledException(String errorKey)` handled by `ExceptionTranslator` with HTTP 400 `ProblemDetail` property `errorKey` (detail = errorKey).
- Behaviour:
  - Flag off: `category` or `offerTypes` present → `FeatureDisabledException("taxonomy_disabled")`; summary/detail taxonomy components `categoryPaths=[]`, `categoryTerms=[]`, `offerTypes=[]`, `brandKey=null`; `facets = new FacetCounts(List.of(), List.of())`; `taxonomyVersion = 0`; legacy `categories` enum still filters `o.category`.
  - Flag on: comma-separated codes; every requested code must exist active in its dimension else 400; parent codes expand to all descendants; OR within dimension, AND across dimensions; legacy `categories` enum maps to its §9.2 default v1 term codes (e.g. `SHOPPING` → `shopping.general` only, no parent expansion) and ORs with `category` codes; `taxonomyVersion = OfferTaxonomyClassifier.VERSION` (1); `applied.category` echoes effective `category` codes, `applied.offerTypes` echoes requested `offerTypes`; `facets` filled for all active terms.

- [ ] **Step 1: Write failing tests**

`OfferTaxonomyFilterIT` (`@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")`):

```java
@Test void parent_category_includes_descendant_terms() { /* food_drink.grocery + food_drink.dining + shopping.fashion offers; category=food_drink -> first two, not fashion; applied.category == ["food_drink"] */ }
@Test void leaf_category_excludes_siblings_and_or_within_dimension_and_across_dimensions() { /* category=food_drink.grocery,shopping.fashion -> grocery+fashion; + offerTypes=coupon_code -> grocery AND coupon_code only */ }
@Test void deprecated_categories_enum_maps_to_v1_default_terms_when_taxonomy_enabled() { /* categories=SHOPPING -> shopping.general offer only, not shopping.fashion */ }
@Test void unknown_category_or_offer_type_code_is_400() { /* category=not_a_term -> 400; offerTypes=not_a_type -> 400 */ }
@Test void summary_carries_category_paths_terms_offer_types_and_brand_key() { /* categoryTerms[0].isPrimary == true; categoryPaths[0] == ["food_drink","food_drink.grocery"]; offerTypes contains coupon_code; taxonomyVersion == 1 */ }
```

`OfferTaxonomyFlagOffIT` (default profile):

```java
@Test void taxonomy_flag_off_rejects_category_and_offer_types_with_error_key() { /* GET ...?category=food_drink -> 400, JSONPath $.errorKey == "taxonomy_disabled"; GET ...?offerTypes=coupon_code -> 400 same errorKey */ }
@Test void taxonomy_flag_off_returns_empty_taxonomy_fields_and_empty_facets() { /* via existing default-profile nearby answer: categoryPaths [], categoryTerms [], offerTypes [], brandKey null, taxonomyVersion 0, facets.domain [], facets.offerType [] */ }
```

`OfferTaxonomyFacetIT`:

```java
@Test void facets_count_distinct_offers_including_ancestors_and_zero_count_terms() { /* 2 grocery offers each also tagged shopping.general: food_drink ancestor == 2, shopping.general == 2, travel.flights present with count 0 */ }
@Test void facets_apply_the_other_dimension_filter_but_not_their_own() { /* category=food_drink.grocery&offerTypes=coupon_code: domain facet reflects offerTypes filter (ignores category selection); offerType facet reflects category filter (ignores offerTypes selection) */ }
@Test void facets_are_independent_of_limit_and_offset() { /* limit=1 vs limit=50 identical facets */ }
```

`OfferDetailResourceIT`: flag-on detail has `categoryTerms`, `categoryPaths`, `offerTypes`, `brandKey`; default profile has empty arrays.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferTaxonomyFilterIT" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyFacetIT"`
Expected: FAIL — `category`/`offerTypes` unhandled, facets empty, `FeatureDisabledException` absent.

- [ ] **Step 3: Implement filters, facets, enrichment, error mapping**

Add `FeatureDisabledException` + `ExceptionTranslator` handler:

```java
ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.errorKey());
problem.setProperty("errorKey", ex.errorKey());
return ResponseEntity.badRequest().body(problem);
```

In `OfferNearbyResource`: if flag off and (`category`/`offerTypes` non-null) throw `FeatureDisabledException("taxonomy_disabled")`; if on validate codes via `TaxonomyRepository.existsActiveCode`, expand parent codes with `OfferTaxonomyService.expandCodes`, map legacy `categories` to v1 defaults (only when flag on) and pass `categories = Set.of()` to `NearbyQuery` in that case; combine legacy-mapped codes with expanded `categoryCodes`. In `OfferCandidateRepository`, add `EXISTS (SELECT 1 FROM offer_taxonomy_term ott WHERE ott.offer_id = o.id AND ott.term_code = ANY(string_to_array(:category_codes, ',')))` and analogous offer-type predicate; implement `computeFacets`. In `OfferSearchService`, enrich page summaries using `OfferTaxonomyService.views(ids)` and set `facets` via `OfferTaxonomyService.facets(query, ttl)`; set `facets` to empty and taxonomy fields empty when flag off. `OfferDetailRepository`/`PublicCatalogueService` enrich detail with `views(List.of(id))` when flag on else `OfferTaxonomyView.empty()`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferTaxonomyFilterIT" --tests "com.okta.developer.mfg.web.rest.OfferTaxonomyFlagOffIT" --tests "com.okta.developer.mfg.service.taxonomy.OfferTaxonomyFacetIT" --tests "com.okta.developer.mfg.web.rest.OfferDetailResourceIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyResourceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/TaxonomyRepository.java mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java mfg/src/main/java/com/okta/developer/mfg/web/rest/errors/FeatureDisabledException.java mfg/src/main/java/com/okta/developer/mfg/web/rest/errors/ExceptionTranslator.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferTaxonomyFilterIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferTaxonomyFlagOffIT.java mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyFacetIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java
git commit -m "feat(mfg): filter offers by taxonomy and return facet counts"
```

---

### Task 8: Taxonomy metadata endpoint and taxonomy i18n bundles

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/TaxonomyResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java` (`public Mono<List<TaxonomyTerm>> activeTerms()` cached 60 s)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java` (`PUBLIC_GET_PATTERNS` add `"/api/public/offers/taxonomy"` and `"/api/offers/insights"`)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java` (`CUSTOM_RESOURCES` add `TaxonomyResource`, `OfferInsightsResource`)
- Create: `mfg/src/main/webapp/i18n/en/mfg-offerTaxonomy.json`, `mfg/src/main/webapp/i18n/ar-ly/mfg-offerTaxonomy.json`
- Create: `mfg/src/main/webapp/app/modules/browse/taxonomy.ts`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/TaxonomyResourceIT.java` (Create), `TaxonomyFlagOffIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/TaxonomyMetadataCacheTest.java` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/taxonomy-i18n.spec.ts` (Create)

**Interfaces:**

- Consumes: `TaxonomyRepository.findActiveTerms()`, `MfgFeatureProperties.taxonomyEnabled()`, `SecurityConfiguration` public GET filter.
- Produces:
  - `@RestController @RequestMapping("/api/public/offers") public class TaxonomyResource { public TaxonomyResource(OfferTaxonomyService taxonomy); @GetMapping("/taxonomy") public Mono<List<TaxonomyTerm>> taxonomy(); }` — active terms ordered `dimension, sort_order, code`; flag off → `ResponseStatusException(HttpStatus.NOT_FOUND)`.
  - `OfferTaxonomyService.activeTerms()` caches one list 60 s (Clock-based cache with package-private test constructor or `Mono.cache(Duration.ofSeconds(60))`).
  - `taxonomy.ts`: `export const taxonomyLabelKey = (code: string, dimension: 'DOMAIN' | 'OFFER_TYPE'): string => dimension === 'DOMAIN' && !code.includes('.') ? \`mfgApp.OfferTaxonomy.${code}.label\` : \`mfgApp.OfferTaxonomy.${code}\`;`
  - i18n JSON (both locales, identical key sets, non-blank values, top-level `mfgApp.OfferTaxonomy`): all 68 codes; leaf domain codes nested (`mfgApp.OfferTaxonomy.food_drink.grocery`), OFFER_TYPE codes flat (`mfgApp.OfferTaxonomy.card_offer`, `mfgApp.OfferTaxonomy.coupon_code`, …); root domain labels at `mfgApp.OfferTaxonomy.<root>.label`; labels from spec §9.1/§9.3, Arabic offer-type labels e.g. `card_offer` "عرض بطاقة", `membership` "عضوية", `coupon_code` "كود خصم", `discount` "خصم", `cashback` "استرداد نقدي", `free_delivery` "توصيل مجاني", `bogo` "اشترِ واحداً واحصل على واحد", `free_item` "منتج مجاني", `bundle` "باقة", `upgrade` "ترقية", `trial` "تجربة", `points` "نقاط", `other` "أخرى".
- Decision recorded: root-domain label uses `.label` suffix because JSON cannot hold a string and child object at one key; all spec-named non-root keys match exactly.

- [ ] **Step 1: Write failing tests**

`TaxonomyResourceIT` (`@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")`): `anonymous_get_returns_all_active_terms_ordered_by_dimension_sort_order_code` (200, array length 68, `food_drink.grocery` parent `food_drink`, labels non-blank, sortOrder present); `taxonomy_and_insights_paths_are_public_get`.
`TaxonomyFlagOffIT` (default profile): `taxonomy_metadata_is_404_when_flag_off`.
`TaxonomyMetadataCacheTest`: `active_terms_are_cached_for_sixty_seconds` (repository called once within 60 s, twice after advancing clock > 60 s).
`taxonomy-i18n.spec.ts`: flatten keys of both JSON bundles, assert deep-equal key sets and non-blank values, pinned keys `mfgApp.OfferTaxonomy.food_drink.label`, `mfgApp.OfferTaxonomy.food_drink.grocery`, `mfgApp.OfferTaxonomy.card_offer`, `mfgApp.OfferTaxonomy.coupon_code`; `taxonomyLabelKey('food_drink','DOMAIN') === 'mfgApp.OfferTaxonomy.food_drink.label'`, `taxonomyLabelKey('food_drink.grocery','DOMAIN') === 'mfgApp.OfferTaxonomy.food_drink.grocery'`, `taxonomyLabelKey('card_offer','OFFER_TYPE') === 'mfgApp.OfferTaxonomy.card_offer'`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.TaxonomyResourceIT" --tests "com.okta.developer.mfg.web.rest.TaxonomyFlagOffIT"` and `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/taxonomy-i18n.spec.ts`
Expected: FAIL — endpoint missing, JSON files missing.

- [ ] **Step 3: Implement endpoint, cache, security entries, i18n JSON, helper**

Implement `TaxonomyResource`, `OfferTaxonomyService.activeTerms()` 60 s cache, security public pattern + `CUSTOM_RESOURCES`, both `mfg-offerTaxonomy.json` files with all 68 terms, and `taxonomy.ts`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.taxonomy.TaxonomyMetadataCacheTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.TaxonomyResourceIT" --tests "com.okta.developer.mfg.web.rest.TaxonomyFlagOffIT" --tests "com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT"` and `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/taxonomy-i18n.spec.ts`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/web/rest/TaxonomyResource.java mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java mfg/src/main/webapp/i18n/en/mfg-offerTaxonomy.json mfg/src/main/webapp/i18n/ar-ly/mfg-offerTaxonomy.json mfg/src/main/webapp/app/modules/browse/taxonomy.ts mfg/src/test/java/com/okta/developer/mfg/web/rest/TaxonomyResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/TaxonomyFlagOffIT.java mfg/src/test/java/com/okta/developer/mfg/service/taxonomy/TaxonomyMetadataCacheTest.java mfg/src/main/webapp/app/modules/browse/taxonomy-i18n.spec.ts
git commit -m "feat(mfg): expose taxonomy metadata endpoint and taxonomy i18n bundles"
```

---

## Slice 3 — Nearby-business provider

### Task 9: Nearby matching schema (`brand_registry`, `brand_alias`, `offer_brand`, `offer_match_term`, `business_place`, `nearby_grid_cell`, `city_boundary`)

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261229122000_nearby_business_matching.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (register after the Task 5 changelog)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java` (purge order add `offer_brand`, `offer_match_term` before `offer`; `business_place`, `brand_alias`, `brand_registry` after `branch`/`merchant`; `nearby_grid_cell`, `city_boundary` at end)
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/BusinessPlace.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/BrandRow.java`, `BrandAliasRow.java`, `OfferBrandRow.java`, `OfferMatchTermRow.java`, `OfferMatchProfile.java`, `NearbyGridCell.java`, `OsmPlaceRow.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Merchant.java` (add `brandKey` field `@Column("brand_key")`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/NearbyMatchingSchemaIT.java` (Create)

**Interfaces:**

- Consumes: existing `branch`, `merchant`, `offer` tables; Task 5 taxonomy tables; `BrandNormalizer` (created in Task 10; schema itself has no code dependency).
- Produces (exact changelog contents, all additive):
  - `brand_registry(brand_key varchar(64) PK, canonical_name_en varchar(160) not null, canonical_name_ar varchar(160), category_code varchar(64), active boolean not null default true)`
  - `brand_alias(brand_key varchar(64) FK brand_registry, alias_norm varchar(160), locale varchar(8), match_type varchar(16), priority integer, PK(brand_key, alias_norm, locale))` + index `ix_brand_alias__norm(alias_norm, locale)`
  - `offer_brand(offer_id bigint FK offer, brand_key varchar(64) FK brand_registry, evidence varchar(24), confidence numeric(4,3), PK(offer_id, brand_key))` + index `ix_offer_brand__brand(brand_key, offer_id)`
  - `offer_match_term(offer_id bigint FK offer, term_norm varchar(120), term_type varchar(16), weight integer, source_field varchar(32), PK(offer_id, term_norm, term_type))` + index `ix_offer_match_term__term(term_norm, term_type)`
  - `business_place(id bigserial PK, branch_id bigint FK branch unique nullable, osm_type char(1), osm_id bigint, name_en varchar(255), name_ar varchar(255), normalized_name varchar(255), brand_key varchar(64) FK brand_registry, category_code varchar(64), website_host varchar(255), address_text varchar(512), city_key varchar(64), latitude double precision, longitude double precision, geom geography(Point,4326), source varchar(16), first_seen_at timestamp, last_seen_at timestamp, expires_at timestamp, unique(source, osm_type, osm_id))` + GIST index `ix_business_place__geom(geom)`, btree indexes `ix_business_place__brand(brand_key)`, `ix_business_place__city(city_key)`, `ix_business_place__expiry(expires_at)`
  - `nearby_grid_cell(grid_x integer, grid_y integer, provider varchar(16), status varchar(16), fetched_at timestamp, expires_at timestamp, result_count integer, last_error_code varchar(64), PK(grid_x, grid_y, provider))` + index `ix_nearby_grid_cell__expiry(expires_at)`
  - `city_boundary(city_key varchar(64) PK, boundary geography(MultiPolygon,4326), source varchar(32), fetched_at timestamp)` + GIST index `ix_city_boundary__boundary(boundary)`
  - `merchant.brand_key varchar(64)` nullable FK `brand_registry(brand_key)`
  - Repository records (exact shapes used by Tasks 10–16):
    - `BusinessPlace(Long id, Long branchId, String osmType, Long osmId, String nameEn, String nameAr, String normalizedName, String brandKey, String categoryCode, String websiteHost, String addressText, String cityKey, Double latitude, Double longitude, String source, Double distanceMetres)`
    - `BrandRow(String brandKey, String canonicalNameEn, String canonicalNameAr, String categoryCode, boolean active)`
    - `BrandAliasRow(String brandKey, String aliasNorm, String locale, String matchType, int priority)`
    - `OfferBrandRow(String brandKey, String evidence, BigDecimal confidence)`
    - `OfferMatchTermRow(String termNorm, String termType, int weight, String sourceField)`
    - `OfferMatchProfile(Long offerId, String brandKey, String brandCategoryCode, String merchantWebsiteHost, List<OfferMatchTermRow> terms)`
    - `NearbyGridCell(int gridX, int gridY, String provider, String status, Instant fetchedAt, Instant expiresAt, int resultCount, String lastErrorCode)`
    - `OsmPlaceRow(String osmType, Long osmId, String name, String nameEn, String nameAr, String website, String addressText, String categoryCode, double latitude, double longitude)`
- Decision recorded: `business_place.branch_id` is nullable and only OSM rows are persisted there (internal branches are read directly from `branch` + `merchant` + `brand_registry`), so internal branches are always fresh and never duplicated by sync.

- [ ] **Step 1: Write failing test**

```java
@IntegrationTest
class NearbyMatchingSchemaIT {
    @Autowired DatabaseClient db;
    @Test void creates_all_matching_tables_columns_and_indexes() { /* query information_schema.tables for the 7 tables; check unique indexes (offer_brand PK, offer_match_term PK, brand_alias PK, nearby_grid_cell PK, ux business_place(source,osm_type,osm_id)); check indexdef for ix_business_place__geom contains USING gist and ix_city_boundary__boundary USING gist; merchant.brand_key nullable */ }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.config.NearbyMatchingSchemaIT"`
Expected: FAIL — tables/columns do not exist.

- [ ] **Step 3: Implement changelog, records, Merchant field, cleaner order**

Author the changelog with ordered changeSets (create referenced tables first; add `merchant.brand_key` after `brand_registry`); register in `master.xml`; add records in `repository`; add `brandKey` to `Merchant`; update `TestDataCleaner.PURGE_ORDER` so children precede parents (`offer_taxonomy_term`, `offer_brand`, `offer_match_term` before `offer`; `business_place` before `branch`; `merchant` before `brand_registry`; `brand_alias` before `brand_registry`).

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.config.NearbyMatchingSchemaIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/resources/config/liquibase/changelog/20261229122000_nearby_business_matching.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java mfg/src/main/java/com/okta/developer/mfg/repository/BusinessPlace.java mfg/src/main/java/com/okta/developer/mfg/repository/BrandRow.java mfg/src/main/java/com/okta/developer/mfg/repository/BrandAliasRow.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferBrandRow.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferMatchTermRow.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferMatchProfile.java mfg/src/main/java/com/okta/developer/mfg/repository/NearbyGridCell.java mfg/src/main/java/com/okta/developer/mfg/repository/OsmPlaceRow.java mfg/src/main/java/com/okta/developer/mfg/domain/Merchant.java mfg/src/test/java/com/okta/developer/mfg/config/NearbyMatchingSchemaIT.java
git commit -m "feat(mfg): add nearby business matching schema"
```

---

### Task 10: Brand normalization, brand reference data, city boundaries, and city resolution

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/BrandNormalizer.java`
- Create: `mfg/src/main/resources/reference/brands.csv`, `mfg/src/main/resources/reference/brand_aliases.csv`
- Create: `mfg/src/main/resources/reference/city-boundaries.geojson` (bundled simplified OSM-derived administrative boundaries; ODbL attribution header `© OpenStreetMap contributors — ODbL`; include a Feature per CityRegistry city available; missing cities are valid — the 15 km centre fallback covers them)
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/BrandRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/CityBoundaryRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/BrandReferenceImportService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/CityBoundaryLoader.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/CityResolver.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/ReferenceDataMaintenanceService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java` (inject `ReferenceDataMaintenanceService`; call `refresh()` at the start of `runLocked` after the lock is acquired, before ingestion; failures logged and never block ingestion/reconciliation)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java` (new mock dependency + ordering/failure test)
- Create: `mfg/src/test/resources/fixtures/offers/city-boundaries-test.geojson` (small polygon around Riyadh centre for tests)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/BrandNormalizerTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/BrandReferenceImportIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/CityBoundaryIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/CityResolverIT.java` (Create)

**Interfaces:**

- Consumes: `TaxonomyTerm` codes (`brand_registry.category_code` must be a taxonomy v1 `DOMAIN` leaf), `CityRegistry.City(key, nameEn, nameAr, latitude, longitude, region)`, `NearbyProperties.cityFallbackRadiusMetres()`, `CsvTable.read(...)`.
- Produces:
  - `public final class BrandNormalizer { public static String normalize(String raw); public static String normalizeArabic(String raw); public static String websiteHost(String url); }` — lowercase English; strip punctuation, legal suffixes (`llc`, `l.l.c`, `co`, `company`, `inc`, `ltd`, `corp`, `establishment`, `مؤسسة`, `شركة`, `ذ.م.م`, `محدودة`), collapse whitespace; normalize Arabic diacritics/tatweel, alef variants `أإآٱ→ا`, ya `ى→ي`, ta marbuta `ة→ه`; preserve meaningful digits/model tokens (`iphone 15` stays `iphone 15`); `websiteHost`: strip protocol, `www.`, path/query/fragment, lowercase.
  - `BrandRepository` (`@Repository`): `public Flux<BrandRow> findAllBrands()`; `public Flux<BrandAliasRow> findAllAliases()` (ordered priority asc); `public Mono<Void> upsertBrand(BrandRow row)`; `public Mono<Void> upsertAlias(BrandAliasRow row)`; `public Mono<Optional<BrandRow>> findBrand(String brandKey)`.
  - `CityBoundaryRepository` (`@Repository`): `public Mono<Boolean> isInsideCity(String cityKey, double latitude, double longitude)` (`ST_Contains(cb.boundary::geometry, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326))`); `public Mono<Void> upsertBoundary(String cityKey, String geoJsonGeometry, String source, Instant fetchedAt)` (`ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geojson), 4326))::geography`); `public Flux<String> findCityKeysWithBoundary()`.
  - `BrandReferenceImportService` (`@Service`): `public Mono<BrandReferenceImportReport> importBundled()` reads classpath `reference/brands.csv` (header `brand_key,canonical_name_en,canonical_name_ar,category_code,active`) and `reference/brand_aliases.csv` (header `brand_key,alias,locale,match_type,priority`), normalizes each alias with `BrandNormalizer.normalize(alias)` into `alias_norm`, upserts brands before aliases; idempotent. Starter seed content: include `lulu` (`LuLu`, `لولو`, `food_drink.grocery`) with aliases `Lulu` (en EXACT 10), `Lulu Hypermarket` (en EXACT 20), `لولو` (ar EXACT 10); plus starter top KSA/GCC brands with category codes: `tamimi` (`Tamimi Markets`, `التميمي`, `food_drink.grocery`), `carrefour` (`Carrefour`, `كارفور`, `food_drink.grocery`), `panda` (`Panda`, `بنده`, `food_drink.grocery`), `othaim` (`Al Othaim`, `العثيم`, `food_drink.grocery`), `danube` (`Danube`, `الدانوب`, `food_drink.grocery`), `extra` (`Extra`, `إكسترا`, `shopping.electronics`), `jarir` (`Jarir`, `جرير`, `shopping.electronics`), `apple` (`Apple`, `أبل`, `shopping.electronics`), `samsung` (`Samsung`, `سامسونج`, `shopping.electronics`), `starbucks` (`Starbucks`, `ستاربكس`, `food_drink.cafe`), `mcdonalds` (`McDonald's`, `ماكدونالدز`, `food_drink.dining`), `kfc` (`KFC`, `كنتاكي`, `food_drink.dining`), `nahdi` (`Nahdi`, `النهدي`, `health_beauty.pharmacy`), `aldawaa` (`Al Dawaa`, `الدواء`, `health_beauty.pharmacy`), `ikea` (`IKEA`, `ايكيا`, `shopping.home_goods`), `noon` (`noon`, `نون`, `shopping.marketplace`), `shein` (`SHEIN`, `شي إن`, `shopping.fashion`), `namshi` (`Namshi`, `نمشي`, `shopping.fashion`), `almarai` (`Almarai`, `المراعي`, `food_drink.grocery`). Expand toward the top 50 in follow-up data edits.
  - `public record BrandReferenceImportReport(int brands, int aliases) {}`
  - `CityBoundaryLoader` (`@Service`): `public Mono<Integer> loadBundled()` reads classpath `reference/city-boundaries.geojson` (`FeatureCollection`; each feature `properties.city_key`, geometry `Polygon` or `MultiPolygon`), validates `city_key` exists in `CityRegistry`, skips unknown/malformed features, upserts geometry JSON + `source="OSM_ODBL"` + `fetchedAt = Instant.now(clock)`; missing resource → `Mono.just(0)`.
  - `CityResolver` (`@Service`): `public CityResolver(CityBoundaryRepository boundaries, CityRegistry cities, NearbyProperties properties)`; `public Mono<CityResolution> resolve(String cityKey, double latitude, double longitude)`; `public record CityResolution(String cityKey, boolean insideCity, boolean centreProximity) {}`. If `city_boundary` has a row for `cityKey`, `insideCity = ST_Contains` and `centreProximity = false` (no centre fallback when a boundary exists). Otherwise compute nearest `CityRegistry` centre by haversine; `insideCity = nearest.key().equals(cityKey) && distance <= cityFallbackRadiusMetres()`; `centreProximity = true` when `insideCity` via fallback.
  - `ReferenceDataMaintenanceService` (`@Service`): `public Mono<ReferenceDataMaintenanceReport> refresh()` calls brand import then boundary load, each error-logged and isolated, never failing the lifecycle pass.
  - `OfferLifecycleService` adds the call before `ingestIfPresent()` inside `runLocked`; update `OfferLifecycleServiceTest` constructor mocks.
- Decisions recorded: `city-boundaries.geojson` ships as a small bundled OSM-derived feature set for the cities whose simplified boundaries are available (all 23 eventually; missing entries fall back to the 15 km centre rule as spec §7.5 allows). The bundle is reference data under `mfg/src/main/resources/reference/`, never `seed/`.

- [ ] **Step 1: Write failing tests**

`BrandNormalizerTest`:

```java
@Test void normalizes_lulu_latin_and_arabic_variants_and_legal_suffixes() { assertThat(BrandNormalizer.normalize("LuLu")).isEqualTo("lulu"); assertThat(BrandNormalizer.normalize("LULU LLC")).isEqualTo("lulu"); assertThat(BrandNormalizer.normalize("Lulu   Hypermarket")).isEqualTo("lulu hypermarket"); assertThat(BrandNormalizer.normalize("لولو")).isEqualTo("لولو"); assertThat(BrandNormalizer.normalize("لُولُو")).isEqualTo("لولو"); }
@Test void normalizes_arabic_alef_ya_and_ta_marbuta() { assertThat(BrandNormalizer.normalize("أحمد")).isEqualTo(BrandNormalizer.normalize("احمد")); assertThat(BrandNormalizer.normalize("مصطفى")).isEqualTo(BrandNormalizer.normalize("مصطفي")); assertThat(BrandNormalizer.normalize("مكتبة")).isEqualTo(BrandNormalizer.normalize("مكتبه")); }
@Test void preserves_digits_and_model_tokens() { assertThat(BrandNormalizer.normalize("iPhone 15 Pro")).isEqualTo("iphone 15 pro"); }
@Test void strips_protocol_www_path_and_query_from_website_host() { assertThat(BrandNormalizer.websiteHost("https://www.LuLu.com.sa/en/store?utm_source=x")).isEqualTo("lulu.com.sa"); }
```

`BrandReferenceImportIT`: `import_bundled_seeds_lulu_and_top_brands_idempotently` (two imports → same row counts, `findAllAliases` contains `brandKey=lulu, aliasNorm="لولو"` and `aliasNorm="lulu"`, `brands.csv` category codes all exist in `taxonomy_term` where `dimension='DOMAIN'`), `import_bundled_normalizes_aliases_and_maps_lulu_hypermarket`.
`CityBoundaryIT` (`@TestPropertySource` for path? use repository directly): `upserts_multipolygon_and_point_in_polygon_uses_srid_4326` (insert test GeoJSON polygon around Riyadh; inside point true, outside false).
`CityResolverIT`:

```java
@Test void uses_point_in_polygon_when_boundary_exists_and_does_not_fall_back_to_centre() { /* insert Riyadh boundary; point inside -> insideCity true centreProximity false; point 2km outside boundary (even within 15km centre) -> insideCity false centreProximity false */ }
@Test void falls_back_to_nearest_city_centre_within_fifteen_km_when_boundary_missing() { /* no boundary for MECCA; point within 10km of Mecca centre -> insideCity true centreProximity true; 16km away near another city -> false; cityKey of different nearest city -> false */ }
```

`OfferLifecycleServiceTest` add `reference_data_refresh_runs_before_sources_and_failure_does_not_block_ingestion`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.BrandNormalizerTest"`
Expected: FAIL — `BrandNormalizer` missing.

- [ ] **Step 3: Implement normalizer, repositories, reference import/loader, resolver, lifecycle hook**

Implement classes per Interfaces. `BrandReferenceImportService.importBundled()` reads CSV rows with `CsvTable.read`, validates every `category_code` is an active `DOMAIN` term (throw `IllegalArgumentException` listing invalid code), normalizes alias to `alias_norm`, upserts brands then aliases in a transaction (`TransactionalOperator`). `CityBoundaryLoader.loadBundled()` uses Jackson `ObjectMapper`; for each feature with known `city_key` and Polygon/MultiPolygon geometry, wrap single Polygon as `MultiPolygon` coordinates and call `upsertBoundary(cityKey, geometryJson, "OSM_ODBL", now)`. Copy `city-boundaries-test.geojson` fixture polygon into tests only; bundle a valid FeatureCollection for `city-boundaries.geojson` (at minimum Riyadh; include other cities as simplified OSM data is curated; unknown/missing tolerated).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.BrandNormalizerTest" --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.BrandReferenceImportIT" --tests "com.okta.developer.mfg.service.matching.CityBoundaryIT" --tests "com.okta.developer.mfg.service.matching.CityResolverIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/matching/BrandNormalizer.java mfg/src/main/resources/reference/brands.csv mfg/src/main/resources/reference/brand_aliases.csv mfg/src/main/resources/reference/city-boundaries.geojson mfg/src/main/java/com/okta/developer/mfg/repository/BrandRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/CityBoundaryRepository.java mfg/src/main/java/com/okta/developer/mfg/service/matching/BrandReferenceImportService.java mfg/src/main/java/com/okta/developer/mfg/service/matching/CityBoundaryLoader.java mfg/src/main/java/com/okta/developer/mfg/service/matching/CityResolver.java mfg/src/main/java/com/okta/developer/mfg/service/matching/ReferenceDataMaintenanceService.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java mfg/src/test/resources/fixtures/offers/city-boundaries-test.geojson mfg/src/test/java/com/okta/developer/mfg/service/matching/BrandNormalizerTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/BrandReferenceImportIT.java mfg/src/test/java/com/okta/developer/mfg/service/matching/CityBoundaryIT.java mfg/src/test/java/com/okta/developer/mfg/service/matching/CityResolverIT.java
git commit -m "feat(mfg): add brand reference data, city boundaries and city resolution"
```

---

### Task 11: Internal branch places and `NearbyBusinessService` (internal-only)

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/NearbyBusinessRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyBusinessService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/NearbyBusinessRepositoryIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyBusinessServiceTest.java` (Create)

**Interfaces:**

- Consumes: `BusinessPlace`, `BranchSpatialRepository` SRID-4326 geography idiom, `BrandNormalizer.normalize`/`websiteHost`, `MfgFeatureProperties`, `NearbyProperties`.
- Produces:
  - `NearbyBusinessRepository` (`@Repository`):
    - `public Flux<BusinessPlace> findInternalBranches(double latitude, double longitude, int radiusMetres)` — SQL `branch b JOIN merchant m ON m.id = b.merchant_id LEFT JOIN brand_registry br ON br.brand_key = m.brand_key WHERE ST_DWithin(ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :radius_m)` returning `BusinessPlace(id=null, branchId=b.id, osmType=null, osmId=null, nameEn=m.name_en, nameAr=m.name_ar, normalizedName=BrandNormalizer.normalize(m.name_en), brandKey=m.brand_key, categoryCode=br.category_code, websiteHost=BrandNormalizer.websiteHost(m.website), addressText=b.address_en, cityKey=null, latitude=b.latitude, longitude=b.longitude, source="INTERNAL", distanceMetres=distance)`.
    - `public Flux<BusinessPlace> findOsmPlacesInBox(GeoBox box, Instant now)` (fresh + stale rows where `expires_at >= now`; Task 13 uses it; return now)
    - `public Mono<Void> upsertOsmPlaces(Collection<BusinessPlace> places, Instant firstSeen, Instant lastSeen, Instant expiresAt)` (upsert on `(source, osm_type, osm_id)` for `source='OSM'`; preserve `first_seen_at` on conflict; Task 13 implements; declare now)
  - `NearbyBusinessService` (`@Service`): constructor `NearbyBusinessService(NearbyBusinessRepository repository, NearbyProperties properties)`; `public Mono<List<BusinessPlace>> findWithin(double latitude, double longitude, int radiusMetres)` — currently internal-only; later Task 13 adds Overpass merge. Always returns a list (never errors); sorted by `distanceMetres` ascending.

- [ ] **Step 1: Write failing tests**

`NearbyBusinessRepositoryIT`:

```java
@Test void returns_internal_branch_places_within_radius_with_brand_category_and_website_host() { /* insert merchant (brand_key lulu seeded) + branch at 24.7136,46.6753; findInternalBranches(24.7136,46.6753,10000) returns one with source INTERNAL, branchId set, categoryCode food_drink.grocery, websiteHost stripped host, normalizedName lulu, distanceMetres ~0 */ }
@Test void excludes_branches_outside_radius_and_uses_geography_4326() { /* branch 0.2 degrees away (> 20km) not returned for 10000m, returned for 50000m */ }
```

`NearbyBusinessServiceTest`:

```java
@Test void returns_sorted_internal_places_and_never_propagates_provider_errors() { /* stub repository returning two branches and one error flux; assert sorted by distance; when repository errors, findWithin returns empty list (mono completes) */ }
```

(Use a test subclass/stub of `NearbyBusinessRepository` or Mockito `@Mock`; follow existing unit-test mocking style in `OfferLifecycleServiceTest`.)

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.NearbyBusinessRepositoryIT"`
Expected: FAIL — `NearbyBusinessRepository` missing.

- [ ] **Step 3: Implement repository internal query and internal-only service**

Implement `findInternalBranches` with bound parameters only; map rows with `BrandNormalizer`; implement `NearbyBusinessService.findWithin` with `onErrorResume(error -> Mono.just(List.of()))` and sorted list.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.NearbyBusinessRepositoryIT"` and `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.NearbyBusinessServiceTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/NearbyBusinessRepository.java mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyBusinessService.java mfg/src/test/java/com/okta/developer/mfg/repository/NearbyBusinessRepositoryIT.java mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyBusinessServiceTest.java
git commit -m "feat(mfg): serve internal branch business places within radius"
```

---

### Task 12: Overpass query, response parser, OSM tag mapping, and client

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OsmCategoryMapper.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassQueryBuilder.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassResponseParser.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassClient.java`
- Create: `mfg/src/test/resources/fixtures/offers/overpass-riyadh.json` (recorded nodes/ways/relations with `center`, Lulu/supermarket, restaurant, cafe, electronics, school, pharmacy, car_repair, clothes + malformed records: way without center, node without tags/name, missing geometry, unknown type; no live network)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassQueryBuilderTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OsmCategoryMapperTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassResponseParserTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassClientTest.java` (Create)

**Interfaces:**

- Consumes: `GeoBox.around(lat, lon, radius)` (`minLat, maxLat, minLon, maxLon`), `NearbyProperties.overpass()`, `OsmPlaceRow`, `ObjectMapper`.
- Produces:
  - `OsmCategoryMapper.toTaxonomyCode(Map<String,String> tags) -> String`: check `shop` then `amenity` then `office` then `leisure` then `craft`; mapping table includes `shop=supermarket → food_drink.grocery`, `shop=convenience → food_drink.grocery`, `shop=bakery → food_drink.bakery`, `amenity=restaurant → food_drink.dining`, `amenity=fast_food → food_drink.dining`, `amenity=cafe → food_drink.cafe`, `shop=electronics → shopping.electronics`, `shop=mobile_phone → shopping.electronics`, `shop=clothes → shopping.fashion`, `shop=mall → shopping.general`, `shop=department_store → shopping.general`, `shop=furniture → shopping.home_goods`, `shop=toys → shopping.kids_products`, `shop=car_repair → automotive.maintenance`, `shop=car → automotive.car_deals`, `amenity=fuel → automotive.fuel`, `amenity=school → education_family.schools`, `amenity=college → education_family.classes`, `amenity=pharmacy → health_beauty.pharmacy`, `amenity=cinema → entertainment.cinema`, `office=bank → finance.banking`, `office=telecom → telecom.general`, `leisure=fitness_centre → health_beauty.fitness`, `shop=travel_agency → travel.general`, `craft=*` → `home_services.maintenance`; unmapped → `other.general`. All returned codes are taxonomy v1 `DOMAIN` codes.
  - `OverpassQueryBuilder.build(GeoBox box) -> String`: `[out:json][timeout:4];` + `nwr["name"]["shop"](south,west,north,east);`, `nwr["name"]["amenity"~"restaurant|cafe|fast_food|school|college|cinema|pharmacy|fuel"](bbox);`, `nwr["name"]["office"](bbox);`, `nwr["name"]["leisure"](bbox);`, `nwr["name"]["craft"](bbox);`, `out center tags;` (bbox values `box.minLat(), box.minLon(), box.maxLat(), box.maxLon()` formatted with `Locale.ROOT`).
  - `OverpassResponseParser` (`@Component`): constructor `OverpassResponseParser(ObjectMapper mapper)`; `public List<OsmPlaceRow> parse(String body)` — accepts nodes (`lat`,`lon`), ways/relations (`center.lat`,`center.lon`); requires non-blank `tags.name`; extracts `name`, `name:en`, `name:ar`, `website` / `contact:website`, `addr:full` or joined `addr:street`+`addr:housenumber`+`addr:city`; `osmType` = `"N" | "W" | "R"`; maps category via `OsmCategoryMapper`; skips records missing required fields/unknown type/geometry without throwing; invalid JSON body throws `OverpassResponseException` (caught by caller as provider failure).
  - `OverpassClient` (`@Component`): constructor `OverpassClient(WebClient.Builder builder, OverpassResponseParser parser, NearbyProperties properties)`; `public Mono<List<OsmPlaceRow>> fetch(GeoBox box)` POSTs to `properties.overpass().url()` with form body `data=<query>`, Reactor Netty connect timeout `1000` ms, total timeout `properties.overpass().timeoutMillis()` (4 s), response size cap; on HTTP `429`/`504` throws `OverpassClient.OverpassException(statusCode, retryAfterMillis)` parsing `Retry-After` seconds header; other non-2xx throws `OverpassException(status, null)`; network/timeout errors mapped to `OverpassException(0, null)`; never calls external network in tests (local `HttpServer`).
  - `public static class OverpassException extends RuntimeException { public OverpassException(int statusCode, Long retryAfterMillis); public int statusCode(); public Long retryAfterMillis(); }`

- [ ] **Step 1: Write failing tests**

`OverpassQueryBuilderTest`: query contains `[out:json][timeout:4]`, `"shop"`, `"amenity"` regex with restaurant/cafe/fast_food/school/college/cinema, `"office"`, `"leisure"`, `"craft"`, `out center tags;`, and bbox `(24.6,46.5,24.8,46.8)` for `new GeoBox(24.6, 24.8, 46.5, 46.8)`.
`OsmCategoryMapperTest`: exact mapping assertions for all rules listed above + unknown `{"shop":"unknown_shop"}` → `other.general` + empty tags → `other.general`.
`OverpassResponseParserTest`:

```java
@Test void parses_nodes_ways_and_relations_from_recorded_riyadh_fixture() { /* parse fixture -> contains 9 valid places, osmType N/W/R, way/relation use center lat/lon, website host/text preserved */ }
@Test void skips_malformed_records_without_throwing() { /* fixture has missing tags, missing name, way without center, unknown element type -> absent from result, valid records still returned */ }
@Test void throws_overpass_response_exception_on_non_json_body() { assertThatThrownBy(() -> parser.parse("<html>bad gateway</html>")).isInstanceOf(OverpassResponseException.class); }
```

`OverpassClientTest` (local `HttpServer`):

```java
@Test void posts_form_data_query_and_parses_fixture_response() { /* server asserts method POST, body starts data=..., returns overpass-riyadh.json -> places non-empty */ }
@Test void maps_429_and_504_with_retry_after_to_overpass_exception() { /* Retry-After: 7 -> OverpassException(429, 7000L); 504 -> status 504 */ }
@Test void times_out_after_configured_total_timeout() { /* slow handler -> exception within ~timeout; no hanging */ }
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OverpassQueryBuilderTest" --tests "com.okta.developer.mfg.service.matching.OverpassResponseParserTest" --tests "com.okta.developer.mfg.service.matching.OsmCategoryMapperTest" --tests "com.okta.developer.mfg.service.matching.OverpassClientTest"`
Expected: FAIL — classes missing.

- [ ] **Step 3: Implement mapper, builder, parser, client, fixture**

Implement per Interfaces. Make `OverpassResponseException` a nested/own class in `service.matching`. Use `MediaType.APPLICATION_FORM_URLENCODED` body `data=<query>` and `HttpClient.option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 1000).responseTimeout(Duration.ofMillis(timeoutMillis))`; parse `Retry-After` header (delta-seconds) defensively. Author `overpass-riyadh.json` fixture (all places inside Riyadh bbox, includes malformed records).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OverpassQueryBuilderTest" --tests "com.okta.developer.mfg.service.matching.OverpassResponseParserTest" --tests "com.okta.developer.mfg.service.matching.OsmCategoryMapperTest" --tests "com.okta.developer.mfg.service.matching.OverpassClientTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/matching/OsmCategoryMapper.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassQueryBuilder.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassResponseParser.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassClient.java mfg/src/test/resources/fixtures/offers/overpass-riyadh.json mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassQueryBuilderTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OsmCategoryMapperTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassResponseParserTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassClientTest.java
git commit -m "feat(mfg): add Overpass query, response parser, tag mapping and client"
```

---

### Task 13: Overpass grid cache, rate limits, circuit breaker, single-flight, and degradation

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyGrid.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassRateLimiter.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassCircuitBreaker.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassPlaceService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/NearbyBusinessRepository.java` (grid-cell and OSM place persistence/read methods)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyBusinessService.java` (internal + Overpass merge, internal preferred when equivalent, sorted)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyGridTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassRateLimiterTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassCircuitBreakerTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassPlaceServiceIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyBusinessServiceTest.java` (Modify — merge preference assertions)

**Interfaces:**

- Consumes: `OverpassClient`, `OverpassQueryBuilder`, `OsmCategoryMapper`, `BrandRepository.findAllAliases()`, `BrandNormalizer.normalize`, `NearbyBusinessRepository`, `NearbyProperties.overpass()`, `GeoBox`, `MeterRegistry`.
- Produces:
  - `public final class NearbyGrid { public static final double CELL_DEGREES = 0.05; public static GridCell cellFor(double latitude, double longitude); public static List<GridCell> cellsFor(GeoBox box); public record GridCell(int gridX, int gridY) {} }` — `gridX = floor(lon / 0.05)`, `gridY = floor(lat / 0.05)`; `cellsFor` inclusive floor range between box corners.
  - `NearbyBusinessRepository` additions: `public Flux<NearbyGridCell> findCells(String provider, Collection<NearbyGrid.GridCell> cells)`; `public Mono<Void> upsertCells(String provider, Collection<NearbyGrid.GridCell> cells, String status, Instant fetchedAt, Instant expiresAt, int resultCount, String lastErrorCode)`; `public Mono<Long> deleteExpiredPlaces(Instant now)` (delete `business_place` where `source='OSM' AND expires_at < :now`; grid rows too); `upsertOsmPlaces` implementation.
  - `OverpassRateLimiter` (`@Component`): constructor `(NearbyProperties, Clock)`; `public Mono<Void> acquire()` enforces `maxConcurrentRequests = 1`, `minRequestIntervalMillis = 2000`, `maxRequestsPerHour = 120`; rejects with `OverpassBusyException` (or waits for min interval only) when concurrency unavailable or hourly cap reached; `public Mono<Void> release()` in `doFinally`.
  - `OverpassCircuitBreaker` (`@Component`): constructor `(Clock)` (or fixed thresholds: 5 failures in 5 minutes; open 60 s before half-open; half-open allows one probe; success closes, failure reopens); `public boolean allowRequest()`, `public void recordSuccess()`, `public void recordFailure(Instant now)`? Use Clock internally: `recordFailure()`, `recordSuccess()`; state metric gauge `mfg.overpass.circuit.state` with values 0 closed, 1 half-open, 2 open.
  - `OverpassPlaceService` (`@Service`): constructor `(OverpassClient client, NearbyBusinessRepository repository, OverpassRateLimiter limiter, OverpassCircuitBreaker breaker, BrandRepository brands, NearbyProperties properties, MeterRegistry registry, Clock clock)`; `public Mono<List<BusinessPlace>> findPlaces(double latitude, double longitude, int radiusMetres)`. Behaviour:
    1. Compute cell-snapped `GeoBox` + cells; read `nearby_grid_cell` rows for provider `"OSM"`. Fresh when every required cell has `status = 'FRESH'` and `expiresAt > now` → return `findOsmPlacesInBox(box, now)` converted to `BusinessPlace` (cache hit metric `mfg.overpass.cache.hit`). If some fresh and some stale/missing, still query only if overpass enabled; cache metric miss.
    2. If `!properties.overpass().enabled()` or `!breaker.allowRequest()` or limiter rejects → return stale cached places (`findOsmPlacesInBox` with `expires_at >= now` — stale retention keeps rows up to 7 d; if new request failed, cells recorded `STALE`/`ERROR`) or empty; never error.
    3. Single-flight: `ConcurrentHashMap<String, Mono<List<OsmPlaceRow>>> inFlight` keyed by snapped box (`minLat:minLon:maxLat:maxLon` to 4 decimals); `computeIfAbsent(key, k -> performFetch(box, cells, now).cache())`; remove key in `doFinally`; concurrent identical calls share one provider call.
    4. `performFetch`: limiter.acquire → timer `mfg.overpass.request.duration` around `client.fetch(box)` → on success map rows: resolve `brand_key` by normalized name against `BrandRepository.findAllAliases()` (alias_norm equality, highest priority), normalizedName, websiteHost, category from row; upsert OSM places with `first_seen`/`last_seen = now`, `expires_at = now + staleRetentionDays`; stamp **all** intersected cells `FRESH`, `fetched_at=now`, `expires_at=now+cacheTtlHours`, `result_count`; record breaker success; on error: stamp cells `ERROR` with `last_error_code` (status string or `"circuit_open"`/`"rate_limited"`/`"timeout"`), record breaker failure when provider failure, log source/coarse grid keys and country only (never raw lat/lon), return stale cached places or empty; respect `Retry-After` by delaying next allowed request until retry-after instant (`OverpassRateLimiter.deferUntil(Instant)`).
  - `NearbyBusinessService.findWithin`: internal branches always; if `properties.overpass().enabled()` call `OverpassPlaceService.findPlaces` with `.onErrorResume(e -> Mono.just(List.of()))`; merge drops OSM places equivalent to an internal place (`same non-blank brandKey` OR same `normalizedName`) within 150 m (haversine), preferring internal; result sorted by `distanceMetres` asc.
- Metrics (Micrometer names; Prometheus exports `_total`/`_seconds`): `mfg.overpass.cache.hit` counter, `mfg.overpass.cache.miss` counter, `mfg.overpass.request.duration` timer (`mfg_overpass_request_duration_seconds`), `mfg.overpass.circuit.state` gauge (`mfg_overpass_circuit_state`).

- [ ] **Step 1: Write failing tests**

`NearbyGridTest`: `cell_for_riyadh_is_x933_y494` (`NearbyGrid.cellFor(24.7136, 46.6753)` → `(933, 494)`), `cells_for_box_covers_every_intersected_cell` (bounds inclusive; single cell for tiny box), `cell_degrees_is_0_05`.
`OverpassRateLimiterTest`: `enforces_min_two_seconds_between_starts_and_hourly_cap_of_120` (with fake/mutable clock; 121st acquire in same hour fails with busy exception), `allows_only_one_concurrent_request` (second concurrent acquire fails/waits until release).
`OverpassCircuitBreakerTest`: `opens_after_five_failures_in_five_minutes_and_half_opens_after_sixty_seconds` (success doesn't open; 5 failures open; `allowRequest` false; advance 60 s → true once (half-open); probe success closes; probe failure reopens).
`OverpassPlaceServiceIT` (`@IntegrationTest`, local `HttpServer` with `@DynamicPropertySource` setting `mfg.nearby.overpass.url` to `http://127.0.0.1:<port>`, `@TestPropertySource(properties = {"mfg.nearby.overpass.enabled=true", "mfg.nearby.overpass.min-request-interval-millis=0", "mfg.nearby.overpass.max-requests-per-hour=120"})`):

```java
@Test void fresh_cache_serves_second_lookup_without_another_provider_request() { /* server counts requests; call findPlaces twice same point -> requestCount == 1; second returns places; cache hit metric == 1 */ }
@Test void provider_failure_serves_stale_cached_places_and_never_fails() { /* first call succeeds; advance cached? simulate stale by SQL updating grid cells status STALE/expires_at past and place expires_at future; server returns 504; call findPlaces -> returns cached places, grid cell status ERROR */ }
@Test void provider_429_respects_retry_after_and_degrades() { /* server returns 429 Retry-After: 2 followed by 200; call sequence respects deferred start and returns stale/empty without error */ }
@Test void concurrent_identical_lookups_issue_one_provider_request() { /* server handler sleeps 200ms and counts; two subscribe together (Mono.zip) -> requestCount == 1 and both get same places */ }
@Test void provider_disabled_returns_empty_places_and_no_network() { /* separate service instance/properties enabled=false with a counting server or stub client -> no request, empty list */ }
```

`NearbyBusinessServiceTest` additions: `prefers_internal_branch_over_equivalent_osm_place_within_150m` (lulu internal + OSM lulu same brand at 50m → one internal place), `keeps_dissimilar_osm_place` (different brand/name → both), `overpass_exception_returns_internal_branches_only`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.NearbyGridTest" --tests "com.okta.developer.mfg.service.matching.OverpassRateLimiterTest" --tests "com.okta.developer.mfg.service.matching.OverpassCircuitBreakerTest"`
Expected: FAIL — classes missing.

- [ ] **Step 3: Implement grid, limiter, breaker, place service, merge, repository grid SQL**

Implement per Interfaces. Use `Clock` injection for deterministic tests. Keep raw lat/lon out of logs; log `grid_x/grid_y` and country only. Ensure `OverpassPlaceService.findPlaces` returns `Mono<List<BusinessPlace>>` that completes with empty on all error paths. Implement cell/place SQL:

```sql
SELECT grid_x, grid_y, provider, status, fetched_at, expires_at, result_count, last_error_code
FROM nearby_grid_cell WHERE provider = :provider AND (grid_x, grid_y) IN (...)
```

(prefer unnest arrays `grid_x = ANY(...) AND grid_y = ANY(...)` paired or one upsert per cell loop via `concatMap`); place upsert uses `ON CONFLICT (source, osm_type, osm_id) DO UPDATE SET ... last_seen_at = :lastSeen, expires_at = :expiresAt, geom = ST_SetSRID(ST_MakePoint(...), 4326)::geography`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.NearbyGridTest" --tests "com.okta.developer.mfg.service.matching.OverpassRateLimiterTest" --tests "com.okta.developer.mfg.service.matching.OverpassCircuitBreakerTest" --tests "com.okta.developer.mfg.service.matching.NearbyBusinessServiceTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OverpassPlaceServiceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyGrid.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassRateLimiter.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassCircuitBreaker.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OverpassPlaceService.java mfg/src/main/java/com/okta/developer/mfg/repository/NearbyBusinessRepository.java mfg/src/main/java/com/okta/developer/mfg/service/matching/NearbyBusinessService.java mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyGridTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassRateLimiterTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassCircuitBreakerTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OverpassPlaceServiceIT.java mfg/src/test/java/com/okta/developer/mfg/service/matching/NearbyBusinessServiceTest.java
git commit -m "feat(mfg): cache and rate-limit Overpass lookups with safe degradation"
```

---

## Slice 4 — Matching engine and nearby API

### Task 14: Offer brand and match-term derivation at import

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/MatchDerivationInput.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferDerivation.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchTermExtractor.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferMatchRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchTermService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (inject `OfferMatchTermService`; inside the per-offer transaction after taxonomy recompute call `matchTerms.refresh(offer.getId(), merchantId, input)`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java` (implement `brandKeys` filter: `EXISTS (SELECT 1 FROM offer_brand ob WHERE ob.offer_id = o.id AND ob.brand_key = ANY(string_to_array(:brand_keys, ','))) OR EXISTS (SELECT 1 FROM merchant mb WHERE mb.id = o.merchant_id AND mb.brand_key = ANY(...))`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java` (add `@RequestParam(name = "brandKeys", required = false) List<String> brandKeys`; normalize to lowercase/trim; unknown/blank ignored)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchTermExtractorTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchDerivationIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java` (Modify — brandKeys filter test)

**Interfaces:**

- Consumes: `BrandRepository.findAllAliases()`, `BrandNormalizer.normalize`, `OfferMatchRepository`, `OfferImportService` `persist` transaction, `OfferBrandRow`, `OfferMatchTermRow`, `OfferMatchProfile`, `Merchant` `brandKey`.
- Produces:
  - `public record MatchDerivationInput(Long offerId, Long merchantId, OfferCategory category, OfferChannel channel, String titleEn, String titleAr, String summaryEn, String summaryAr, String promoCode, OfferBenefitType benefitType, String merchantSlug, String merchantNameEn, String merchantNameAr, String merchantWebsite, String countryCode, String cityKey) {}`
  - `public record OfferDerivation(String brandKey, List<OfferBrandRow> brands, List<OfferMatchTermRow> terms) {}`
  - `public class OfferMatchTermExtractor { public static final Set<String> GENERIC_KEYWORDS = Set.of("weekend","family","sale","offer","offers","discount","deal","deals","save","خصم","عرض","عروض","عائلة","تخفيض"); public OfferDerivation extract(MatchDerivationInput input, List<BrandAliasRow> aliases); }` — brand detection: normalize merchantNameEn/Ar/slug and titleEn/titleAr; exact alias match on normalized field (`MERCHANT` evidence, confidence 0.90) or whole-token alias occurrence in title (`TITLE`, 0.85) / merchant (`ALIAS`, 0.80); choose highest confidence brand then priority asc then brand_key; emits `OfferBrandRow(brandKey, evidence, confidence)`. Terms: `BRAND` term for brand_key/canonical alias normalized (weight 100, sourceField `title_en|merchant_name`); `PRODUCT` terms from meaningful title/summary tokens (length >= 3, not stop words, not generic keywords, normalized, digits/model tokens preserved; weight 80; sourceField `title_en|title_ar|summary_en|summary_ar|promo_code`); `KEYWORD` terms for generic keywords present (weight 20, sourceField `title_en|summary_en|title_ar|summary_ar`). Generic keywords never produce `PRODUCT`/`BRAND` terms (they affect text ranking only, never anchor).
  - `OfferMatchRepository` (`@Repository`): `public Mono<Void> replaceOfferBrands(Long offerId, List<OfferBrandRow> rows)`; `public Mono<Void> replaceOfferMatchTerms(Long offerId, List<OfferMatchTermRow> rows)`; `public Mono<Void> updateMerchantBrandKey(Long merchantId, String brandKey)`; `public Mono<OfferMatchProfile> findProfile(Long offerId)`; `public Mono<Map<Long, OfferMatchProfile>> findProfiles(Collection<Long> offerIds)` — joins `merchant.website` (host via `BrandNormalizer.websiteHost`), `offer_brand.brand_key`, `brand_registry.category_code`, `offer_match_term` rows; missing brand → `brand_key = null`; profile always returned for every requested offer id (empty terms list when none).
  - `OfferMatchTermService` (`@Service`): constructor `(OfferMatchRepository repository, BrandRepository brands, MfgFeatureProperties features)`; `public Mono<Void> refresh(Long offerId, Long merchantId, MatchDerivationInput input)` — when `features.nearbyBusinessMatchingEnabled()` OR always when data write is desired? Contract: refresh always derives and persists `offer_brand`/`offer_match_term` and updates `merchant.brand_key` when a brand is found (safe additive data; the feature flag gates serving behavior, not data), replacing prior rows in one transaction. (Decision recorded: derivation runs on import even while the matching flag is off so enabling the flag/backfill needs no re-import; if the business forbids it, gate the call in `OfferImportService` with the same flag — Task 26 backfill calls `refresh` regardless.)
  - `OfferNearbyResource` `brandKeys` comma-separated canonical brand keys; echo not required in `applied` (spec example lists only category/offerTypes/merchantIds/issuers).

- [ ] **Step 1: Write failing tests**

`OfferMatchTermExtractorTest`:

```java
@Test void detects_lulu_brand_in_english_and_arabic() { /* aliases from brands.csv lulu rows; title "LuLu weekend groceries" -> brandKey lulu, evidence TITLE; titleAr "عرض لولو الأسبوعي" -> brandKey lulu */ }
@Test void extracts_products_models_and_generic_keywords_by_type() { /* title "iPhone 15 Pro 10% off weekend family sale" -> PRODUCT terms include iphone, 15, pro? (digits/models preserved; tokens >= 3), KEYWORD terms weekend/family/sale; no PRODUCT term for weekend/family/sale */ }
@Test void merchant_name_and_website_host_feed_brand_and_terms() { /* merchant tamimi -> MERCHANT evidence 0.90; generic keyword only title "Weekend sale" gives KEYWORD terms only and no brand */ }
```

`OfferMatchDerivationIT`:

```java
@Test void import_persists_offer_brand_offer_match_terms_and_merchant_brand_key() { /* seed brand reference via BrandReferenceImportService; import Lulu offer draft; assert offer_brand(lulu, TITLE/TITLE?, confidence), offer_match_term has BRAND lulu + PRODUCT tokens + KEYWORD; merchant.brand_key == "lulu" */ }
@Test void reimport_replaces_brand_and_match_term_rows_without_duplicates() { /* reimport changed title -> old product terms gone, new present */ }
```

`OfferNearbyResourceIT` add `brand_keys_filter_returns_only_offers_for_that_brand` (with flag on class or `@TestPropertySource`; use internal brands seeded via `BrandReferenceImportService`/`BrandReferenceMaintenanceService.refresh`).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OfferMatchTermExtractorTest"`
Expected: FAIL — extractor missing.

- [ ] **Step 3: Implement extractor, repository, service, import hook, brandKeys filter**

Implement per Interfaces; tokenization splits on non-alphanumeric Unicode boundaries, normalizes via `BrandNormalizer.normalize`, drops tokens that are pure generic keywords/stop words for PRODUCT, dedupes `(termNorm, termType)`. `OfferImportService.persist` builds `MatchDerivationInput` from draft, `merchantSlug/nameEn/nameAr/website` resolved merchant facts (use draft fields + `resolved`/stored merchant) and calls `matchTerms.refresh(offer.getId(), merchantId, input)` inside the transaction.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OfferMatchTermExtractorTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OfferMatchDerivationIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyResourceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/matching/MatchDerivationInput.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferDerivation.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchTermExtractor.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferMatchRepository.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchTermService.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferCandidateRepository.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchTermExtractorTest.java mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchDerivationIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java
git commit -m "feat(mfg): derive offer brand and match terms on import"
```

---

### Task 15: Offer matching engine — explicit restrictions, confidence tiers, and anchor selection

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/MatchContext.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchOutcome.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/ProductCategoryRules.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchService.java`
- Create: `mfg/src/test/resources/fixtures/offers/lulu-coupon.json`, `explicit-branch.json`, `explicit-city.json` (fixture payloads/drafts for Tasks 15–16 ITs and e2e)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchServiceTest.java` (Create)

**Interfaces:**

- Consumes: `OfferSummary`, `OfferMatchProfile`, `OfferMatchTermRow`, `BusinessPlace`, `CityResolution`, `CityResolver.CityResolution`, `CityRegistry`, `OfferMatch`, `MatchAnchor`, `BrNormalizer`/`BrandNormalizer`.
- Produces:
  - `public record MatchContext(double latitude, double longitude, int radiusMetres, String resolvedCountry, List<BusinessPlace> places, Map<String, CityResolver.CityResolution> cityResolutions) {}`
  - `public record OfferMatchOutcome(boolean eligible, OfferMatch match, String anchorType, Double distanceMetres) {}` — `eligible=false` only when an explicit branch/city restriction is not satisfied (search drops it); when no anchor is produced `match` is still non-null with method `KEYWORD` or `NONE`, `anchor=null`, `anchorType="NONE"`, `distanceMetres=null`.
  - `public final class ProductCategoryRules { public static boolean compatible(String termNorm, String categoryCode); }` — maps taxonomy v1 product words/rules: milk, rice, coffee, groceries → `food_drink.grocery` / `shopping.marketplace`; iphone, laptop, headphones → `shopping.electronics`; burger, pizza, coffee → `food_drink.dining` / `food_drink.cafe`; school supplies → `education_family.schools` / `shopping.kids_products`; car tyres/tyre, oil, accessories → `automotive.maintenance`; normalize term via `BrandNormalizer.normalize`.
  - `OfferMatchService` (`@Service`): constructor `OfferMatchService(CityRegistry cities)`; `public OfferMatchOutcome evaluate(OfferSummary offer, OfferMatchProfile profile, MatchContext context)`. Vector/format contract: `OfferMatch(method, reasonCode, confidence, restriction, restrictionMatch, anchor, distanceMetres)`:
    - Explicit branch (`offer.branchId() != null`): find `context.places()` place with `source="INTERNAL"` and `branchId == offer.branchId()`; if absent → `eligible=false`. If `offer.cityKey() != null`, city resolution must also pass (`insideCity=true`) else `eligible=false`. On success method `BRANCH`, reasonCode `EXPLICIT_BRANCH`, confidence `1.00`, restriction `BRANCH` (or `BRANCH_AND_CITY`), anchor type `BRANCH` (`businessPlaceId=null`, place name en/ar, lat/lon, source `INTERNAL`), anchorType `BRANCH`, distance = haversine/place distance rounded to Integer.
    - Explicit city only (`offer.cityKey() != null`, no branch): look up `context.cityResolutions().get(offer.cityKey())`; absent or `insideCity=false` → `eligible=false`. Find nearest matching business place (brand/product/website/category signals below) if any; if found anchorType `BUSINESS` (anchor from place); otherwise anchor at city centroid from `CityRegistry.byKey(cityKey)` anchorType `CITY`, anchor `type="CITY"`, `source="CITY"`, `businessPlaceId=null`, nameEn/nameAr from city; method `CITY`, reasonCode `CITY_OFFER`, confidence `0.95`, restriction `CITY`, `restrictionMatch = "CITY_CENTRE_PROXIMITY"` when `cityResolution.centreProximity()` else null; distance from user to chosen anchor.
    - No explicit restriction (`branchId == null && cityKey == null`): choose nearest place by signal priority: `BRAND` when `profile.brandKey() != null` and place `brandKey` equals profile brandKey (confidence 0.90, reason `NEARBY_BRAND`); `PRODUCT_EXACT` when a `PRODUCT`/`BRAND` term equals a normalized token of place `normalizedName`/brandKey (0.85, reason `NEARBY_PRODUCT`); `WEBSITE` when profile `merchantWebsiteHost != null` equals place `websiteHost` (0.80, reason `NEARBY_WEBSITE`); `PRODUCT_CATEGORY` when any `PRODUCT` term is `ProductCategoryRules.compatible(term, place.categoryCode)` (0.60, reason `PRODUCT_CATEGORY`); if none, `KEYWORD` (0.20, reason `KEYWORD_ONLY`, anchor null, anchorType `NONE`) when only `KEYWORD` terms exist; else `NONE` (0.00, reason `NO_MATCH`, anchor null). Anchor selection for matches: nearest place among those satisfying the chosen highest-priority method (ties by lower place id then name); anchor type `BUSINESS` with `businessPlaceId=place.id()`, nameEn/nameAr, lat/lon, source `place.source()` (`OSM` or `INTERNAL`), anchorType `BUSINESS`, restriction `NONE`; `distanceMetres` rounded from place.distanceMetres (or haversine when null). One anchor per offer only.
- Decisions recorded: `restrictionMatch` is `"CITY_CENTRE_PROXIMITY"` only for the 15 km centre fallback (otherwise null); `reasonCode` values are `EXPLICIT_BRANCH`, `CITY_OFFER`, `NEARBY_BRAND`, `NEARBY_PRODUCT`, `NEARBY_WEBSITE`, `PRODUCT_CATEGORY`, `KEYWORD_ONLY`, `NO_MATCH`.

- [ ] **Step 1: Write failing tests**

`OfferMatchServiceTest`:

```java
class OfferMatchServiceTest {
    // helpers: offer(id, branchId, cityKey, channel), place(id, branchId, brandKey, nameEn, categoryCode, websiteHost, lat, lon, dist, source), profile(brandKey, websiteHost, terms)
    @Test void explicit_branch_must_be_the_matching_nearby_branch() { /* branch place inside -> BRANCH 1.00 anchorType BRANCH distance rounded; same merchant other branch only -> eligible false; no nearby branch -> eligible false */ }
    @Test void explicit_branch_and_city_both_must_pass() { /* branch inside + city inside -> BRANCH_AND_CITY; city outside -> eligible false */ }
    @Test void explicit_city_uses_city_centroid_when_no_business_matches_and_reports_centre_proximity() { /* CityResolution(inside=true, centreProximity=true) -> CITY 0.95 anchorType CITY source CITY restrictionMatch CITY_CENTRE_PROXIMITY; boundary resolution -> restrictionMatch null; inside=false -> eligible false */ }
    @Test void explicit_city_anchors_at_matching_business_when_present() { /* city inside + lulu brand place -> method CITY reason CITY_OFFER anchorType BUSINESS anchor source OSM/INTERNAL */ }
    @Test void brand_match_is_lulu_english_and_arabic_alias_through_brand_key() { /* profile brandKey lulu + place brandKey lulu -> BRAND 0.90 reason NEARBY_BRAND anchor BUSINESS; place different brand -> NONE */ }
    @Test void product_website_and_category_matches_use_expected_confidences_and_reasons() { /* PRODUCT_EXACT 0.85; WEBSITE 0.80; milk + food_drink.grocery -> PRODUCT_CATEGORY 0.60 */ }
    @Test void generic_keyword_alone_never_creates_an_anchor() { /* KEYWORD term only + any place -> method KEYWORD 0.20 anchor null anchorType NONE distance null; NONE -> 0.00 */ }
    @Test void explicit_restriction_overrides_brand_match() { /* branch outside radius + lulu brand place inside -> eligible false */ }
    @Test void anchor_selection_picks_nearest_business_for_brand_and_one_anchor_only() { /* two lulu places at 400m and 820m -> anchor 400m place id, distanceMetres 400; explicit branch anchor chosen over nearer brand place */ }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OfferMatchServiceTest"`
Expected: FAIL — `OfferMatchService` missing.

- [ ] **Step 3: Implement match engine and fixtures**

Implement records/classes per Interfaces; use `CityRegistry` for city centroid names/coords and haversine when place distance is null. Add/json fixtures `lulu-coupon.json`, `explicit-branch.json`, `explicit-city.json` (offer shapes with `match` anchor examples for frontend/e2e/tests; e.g. `lulu-coupon.json` has title `"10% off groceries at LuLu"`, no branch, `brandKey: "lulu"`, match `{method:"BRAND", reasonCode:"NEARBY_BRAND", confidence:0.90, restriction:"NONE", anchor:{type:"BUSINESS", businessPlaceId:4812, nameEn:"LuLu", nameAr:"لولو", latitude:24.7121, longitude:46.6732, source:"OSM"}, distanceMetres:820}`).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.matching.OfferMatchServiceTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/matching/MatchContext.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchOutcome.java mfg/src/main/java/com/okta/developer/mfg/service/matching/ProductCategoryRules.java mfg/src/main/java/com/okta/developer/mfg/service/matching/OfferMatchService.java mfg/src/test/resources/fixtures/offers/lulu-coupon.json mfg/src/test/resources/fixtures/offers/explicit-branch.json mfg/src/test/resources/fixtures/offers/explicit-city.json mfg/src/test/java/com/okta/developer/mfg/service/matching/OfferMatchServiceTest.java
git commit -m "feat(mfg): add offer matching engine with restrictions, confidence tiers and anchors"
```

---

### Task 16: Nearby API integration — match groups, flag-off behaviour, metrics, and `brandKeys`

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchMetrics.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java` (inject `NearbyBusinessService`, `OfferMatchService`, `OfferMatchRepository`, `CityResolver`, `OfferSearchMetrics`, `Clock`; matching-enabled and matching-disabled flows; groups `nearby`/`online`/`unmatched`; match fields; metrics)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferRankingServiceTest.java` if comparator needs match fields (no change expected)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyMatchIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyMatchFlagOffIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMetricsTest.java` (Create)
- Test: existing `OfferNearbyResourceIT`, `OfferNearbyNationalIT`, `OfferSearchBrowseIT`, `OfferSearchMarketIT`, `OfferSearchStreamIT` (Modify expectations where flag-off/default grouping or match-null shapes change intentionally)

**Interfaces:**

- Consumes: `NearbyBusinessService.findWithin(lat, lon, radius) -> Mono<List<BusinessPlace>>`, `OfferMatchRepository.findProfiles(ids)`, `OfferMatchService.evaluate(OfferSummary, OfferMatchProfile, MatchContext)`, `CityResolver.resolve(cityKey, lat, lon)`, `OfferMatchProfile`, `OfferRankingService`, `OfferMarketPolicy`, `MfgFeatureProperties.nearbyBusinessMatchingEnabled()`, `OfferTaxonomyService`, `NearbyQuery`.
- Produces:
  - `OfferSearchMetrics` (`@Component`): constructor `(MeterRegistry registry)`; methods `recordServable(long count)`, `recordFreshnessExcluded(String sourceId)`, `recordSourceDistribution(List<OfferSummary> page)` (tag `source`), `recordMatch(String method)` (tag `method`), `recordUnmatched(String channel)` (tag `channel`); Micrometer meter names `mfg.offers.servable` (counter, `mfg_offers_servable_total`), `mfg.offers.freshness.excluded` (counter `mfg_offers_freshness_excluded_total{source}`), `mfg.offer.search.source.distribution` (counter `mfg_offer_search_source_distribution{source}`), `mfg.offer.match` (counter `mfg_offer_match_total{method}`), `mfg.offer.unmatched` (counter `mfg_offer_unmatched_total{channel}`).
  - `OfferSearchService.search(NearbyQuery)` matching-enabled flow (`features.nearbyBusinessMatchingEnabled()` true):
    1. fetch candidates (cap 2000) + profiles; places = `nearbyBusinessService.findWithin(lat, lon, radius)` (errors → empty); city resolutions for distinct non-null `cityKey` of candidates via `CityResolver.resolve` (only for those offers); build `MatchContext`.
    2. evaluate every candidate; drop `eligible=false`; for each outcome set `match`, `anchorType`, and replace `distanceMetres` with outcome distance (null when no anchor); fill `brandKey` from profile; taxonomy enrichment.
    3. Partition eligible offers: `match.anchor() != null` → `nearby` pool (includes matched `ONLINE` offers); else `channel == ONLINE` → `online` pool; else → `unmatched` pool.
    4. Combine pools; dedupe by serving key (rank order tie: source_priority then source_id then id); rank with `comparator(q)`; `diversify(limit)`; `page(offset, limit)`; partition the page rows back into the three response arrays preserving stream order. `total` = deduped eligible count; `returned = page.size()`; `hasMore = offset + returned < total`; `nextOffset = offset + returned`.
    5. Metrics: `recordServable(total)`, `recordSourceDistribution(page)`, `recordMatch(method)` per page row with match, `recordUnmatched(channel)` per page row without anchor; `recordFreshnessExcluded` for offers filtered by freshness during candidate load (candidate repository `countFreshnessExcluded`/sum; if not available, record during lifecycle reconciliation — do not block this task; add repository method `Mono<Map<String, Long>> countFreshnessExcludedBySource(int ttlDays)` in this task and call it).
  - Matching-disabled flow exactly as spec §10.1: `nearby` = non-online rows with nearby branch (`branchId != null` from candidate lateral) + city-scoped non-online rows with `branchId == null` and `cityKey` in `cityKeysWithin(lat, lon, radius)` (existing registry centre distance <= radius), `online` = online rows (fresh/eligible), `unmatched` = `[]`; every offer `match=null`, `anchorType="NONE"`, `distanceMetres` retains existing legacy value for branch-nearby (or null); same global stream dedupe/rank/diversify/page/total logic; branchless non-online without city excluded.
  - `OfferSearchMetricsTest` uses `SimpleMeterRegistry` and asserts exported meter names/tags.

- [ ] **Step 1: Write failing tests**

`OfferNearbyMatchIT` (`@IntegrationTest @TestPropertySource(properties = {"mfg.features.nearby-business-matching.enabled=true", "mfg.features.taxonomy.enabled=true"})`):

```java
@Test void lulu_coupon_without_branch_appears_nearby_via_brand_match_with_business_anchor() { /* seed brands (BrandReferenceImportService), insert Lulu branch at 24.7121,46.6732 (biz), insert branchless ONLINE offer "10% off groceries at LuLu" imported with brand; insert branchless online offer with brand key lulu (profile); search Riyadh 10km -> nearby contains offer with match.method BRAND, reasonCode NEARBY_BRAND, confidence 0.90, anchor.type BUSINESS, anchor.nameEn LuLu, anchorType BUSINESS, distanceMetres numeric; online does not contain it */ }
@Test void unmatched_online_enters_online_and_unmatched_non_online_enters_unmatched_without_anchor() { /* unmatched ONLINE offer -> online, match.method NONE, anchor null, anchorType NONE, distanceMetres null; unmatched IN_STORE/BOTH offer -> unmatched same null anchor; nearby does not contain either */ }
@Test void explicit_branch_offer_is_visible_only_inside_that_branch_radius() { /* offer with branch_id B near Riyadh 1km -> visible; same offer search from Khobar/far point -> absent entirely; same-brand other branch inside radius does not satisfy it */ }
@Test void explicit_city_offer_is_visible_inside_city_and_absent_outside_with_boundary_and_fallback() { /* Riyadh boundary fixture; offer city_key RIYADH; search point inside boundary + within radius -> nearby anchorType CITY or BUSINESS; point outside boundary -> absent; boundary missing city uses 15km centre fallback and sets restrictionMatch CITY_CENTRE_PROXIMITY */ }
@Test void product_exact_website_and_product_category_matches_are_anchored_with_expected_confidences() { /* offers with profile terms matching seeded business_place/branch names, brand website host, and milk+grocery category -> confidence 0.85/0.80/0.60, anchor BUSINESS; keyword-only offer ("weekend sale") has KEYWORD 0.20 no anchor and bucket unmatched/online by channel */ }
@Test void pagination_stream_is_shared_across_groups_and_global_offset_appends_rows() { /* 6 eligible offers (nearby/online/unmatched); limit=2 offset=0 then offset=2 then offset=4 -> returned 2 each, total 6, nextOffset 2/4/6, hasMore true/true/false; combined page rows preserve one stream order; no duplicate ids */ }
@Test void brand_keys_filter_restricts_to_selected_brand() { /* GET /nearby?brandKeys=lulu -> only lulu-offer; unknown key -> empty list total 0 */ }
```

`OfferNearbyMatchFlagOffIT` (default profile):

```java
@Test void matching_flag_off_returns_legacy_two_groups_with_null_match_and_empty_unmatched() { /* insert branch-nearby non-online offer, city-scoped non-online offer, online offer, branchless non-online no-city offer; search -> nearby has branch + city-scoped offers (match null, anchorType NONE), online has online offer (match null, anchorType NONE), unmatched == [] and branchless no-city absent; total/returned/hasMore/nextOffset/taxonomyVersion consistent */ }
```

`OfferSearchMetricsTest`:

```java
@Test void records_servable_source_distribution_match_and_unmatched_with_expected_meter_names() { /* SimpleMeterRegistry; call methods; find counters by Prometheus-style names mfg_offers_servable_total etc or Micrometer names; assert tags source/method/channel */ }
```

Update existing ITs only where the contract intentionally changes (e.g. `OfferNearbyResourceIT` default profile keeps legacy two groups so most existing assertions stay; `OfferNearbyNationalIT` city-scoped assertions stay).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferNearbyMatchIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyMatchFlagOffIT"`
Expected: FAIL — `unmatched` always empty, no match fields, no matching groups.

- [ ] **Step 3: Implement integration flow and metrics**

Implement per Interfaces. Add `NearbyBusinessRepository`/`OfferCandidateRepository` method `countFreshnessExcludedBySource(int freshnessTtlDays)`:

```sql
SELECT source_id, count(*) FROM offer
WHERE status = 'ACTIVE' AND source_url IS NOT NULL
  AND last_observed_at IS NOT NULL
  AND last_observed_at < (now() AT TIME ZONE 'UTC') - make_interval(days => CAST(:freshness_ttl_days AS integer))
GROUP BY source_id
```

Call `OfferSearchMetrics.recordFreshnessExcluded` once per source on search when non-zero (cheap indexed aggregate; acceptable) or in lifecycle reconciliation if preferred — contract: metrics test verifies `recordFreshnessExcluded` registers `mfg_offers_freshness_excluded_total{source}`. Ensure `withCityScope` not needed for matching-enabled flow; Office/availability of `OfferMatchProfile` defaults empty maps before Task 14? Task 14 runs earlier, so present.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferSearchMetricsTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferNearbyMatchIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyMatchFlagOffIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyResourceIT" --tests "com.okta.developer.mfg.web.rest.OfferNearbyNationalIT" --tests "com.okta.developer.mfg.web.rest.OfferSearchBrowseIT" --tests "com.okta.developer.mfg.service.search.OfferSearchMarketIT" --tests "com.okta.developer.mfg.web.rest.OfferSearchStreamIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchMetrics.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyMatchIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyMatchFlagOffIT.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMetricsTest.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyNationalIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchBrowseIT.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferSearchMarketIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchStreamIT.java
git commit -m "feat(mfg): match offers to nearby businesses in the nearby API"
```

---

### Task 17: Offer detail context parameters (`lat`, `lon`, `radius`) and match fields

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferDetailResource.java` (`@RequestParam lat`, `lon`, `radius` optional default 10000; validation; pass context)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java` (`offerDetail(Long, Double, Double, Integer)` overload; old `offerDetail(Long)` delegates with nulls; inject `NearbyBusinessService`, `OfferMatchRepository`, `OfferMatchService`, `CityResolver`, `MfgFeatureProperties`, `OfferTaxonomyService`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java` (select `o.last_observed_at`, taxonomy/brand placeholders; detail mapper; match fields filled by service)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailContextIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java` (Modify assertions)

**Interfaces:**

- Consumes: `OfferMatchService.evaluate`, `NearbyBusinessService.findWithin`, `OfferMatchRepository.findProfile`, `CityResolver.resolve`, `TaxonomyRepository`/`OfferTaxonomyService`, `OfferDetail` extended (Task 4), `OfferMatch`, `MatchAnchor`.
- Produces:
  - `OfferDetailResource.get(@PathVariable("id") Long id, @RequestParam(name="lat", required=false) Double lat, @RequestParam(name="lon", required=false) Double lon, @RequestParam(name="radius", required=false, defaultValue="10000") int radius)` — validation: lat/lon provided together (one only → 400), lat `-90..90`, lon `-180..180`, radius negative → 400, then clamp 1000..50000; all unmatched/absent → still 404/400 as existing.
  - `PublicCatalogueService.offerDetail(Long offerId, Double latitude, Double longitude, Integer radiusMetres)`:
    - Always loads servable detail + taxonomy (flag on; empty when off).
    - If `latitude != null && longitude != null && features.nearbyBusinessMatchingEnabled()`: places = `nearbyBusinessService.findWithin`; profile = `matchRepository.findProfile(id)`; city resolutions for `detail.cityKey()`; evaluate; if outcome `eligible=false` → detail returned with `match=null`, `anchorType="NONE"`, `distanceMetres=null` (never a synthetic anchor); else detail carries outcome `match`, `anchorType`, `distanceMetres` and `brandKey` from profile. When context absent or matching flag off → `match=null`, `anchorType="NONE"`, `distanceMetres=null`, `brandKey` from profile when flag on? Contract: `brandKey` filled from `offer_brand`/merchant brand_key regardless of context when matching data present (null when no brand); OSM attribution only when `match.anchor.source == "OSM"`.
- Decision recorded: detail for a restriction-excluded offer returns 200 with `match=null`/`anchorType=NONE`/`distanceMetres=null` (no anchor fabricated), matching §7.6/§10.4.

- [ ] **Step 1: Write failing tests**

`OfferDetailContextIT` (`@TestPropertySource(properties = {"mfg.features.nearby-business-matching.enabled=true", "mfg.features.taxonomy.enabled=true"})`):

```java
@Test void detail_with_context_returns_match_anchor_and_distance_for_matched_offer() { /* Lulu branchless offer + Lulu internal branch within radius; GET /api/public/offers/{id}?lat=24.7136&lon=46.6753&radius=10000 -> match.method BRAND, anchor.source INTERNAL, anchorType BUSINESS, distanceMetres not null; taxonomy terms present */ }
@Test void detail_without_context_returns_null_match_and_none_anchor_type() { /* GET /api/public/offers/{id} -> match null, anchorType NONE, distanceMetres null, no synthetic anchor */ }
@Test void detail_with_osm_anchor_preserves_osm_source_for_attribution() { /* business_place OSM row + branchless brand offer -> match.anchor.source OSM, anchor.osm fields preserved via place name */ }
@Test void detail_outside_explicit_restriction_returns_null_match_but_200() { /* explicit branch offer queried with far lat/lon -> 200, match null, anchorType NONE, distanceMetres null */ }
@Test void detail_with_half_or_invalid_context_is_400() { /* lat only -> 400; lat=95 -> 400; negative radius -> 400; radius 500000 clamps to 50000 (echo not in detail; match still computed within 50km) */ }
```

Update `OfferDetailResourceIT` existing field assertions for added JSON fields (additive; no existing removal).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferDetailContextIT"`
Expected: FAIL — query params ignored, `match` null always / missing fields.

- [ ] **Step 3: Implement detail context resolution**

Implement overload in `PublicCatalogueService`; keep old `offerDetail(Long)` delegating; wire `OfferDetailResource` validation; build `MatchContext` same as Task 16 (single offer); map outcome to detail fields; when flag off, skip matching and taxonomy merging (empty view). Ensure `OfferDetailRepository` maps all new columns with defaults (`lastObservedAt`, `brandKey`, taxonomy/match null/empty filled by service).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.web.rest.OfferDetailContextIT" --tests "com.okta.developer.mfg.web.rest.OfferDetailResourceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferDetailResource.java mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailContextIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java
git commit -m "feat(mfg): supply location context to offer detail matching"
```

---

## Slice 5 — Insights API

### Task 18: Global offer insights endpoint (`GET /api/offers/insights`) with cache and flag

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferInsightsRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferInsightsAggregate.java`, `BankInsightRow.java`, `StoreInsightRow.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsResponse.java` (with nested `BankInsight`, `StoreInsight`, `TermInsight`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferInsightsResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/taxonomy/OfferTaxonomyService.java` if needed for term ordering (no change expected)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/OfferInsightsServiceTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/OfferInsightsRepositoryIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferInsightsResourceIT.java` (Create), `OfferInsightsFlagOffIT.java` (Create)

**Interfaces:**

- Consumes: serving predicate columns (`last_observed_at`, `status`, `source_url`, `EXPIRY_FILTER`, `dedupe_key_v2`/`dedupe_key`), `eligibility_rule` + `card_product.issuer`, `offer_brand`/`merchant.brand_key`/`brand_registry`, `taxonomy_term`/`offer_taxonomy_term`, `MfgFeatureProperties.insightsEnabled()`, `MeterRegistry`, `Clock`, `SecurityConfiguration` public pattern `/api/offers/insights` (added Task 8), `ApiAccessControlMatrixIT.CUSTOM_RESOURCES` (added Task 8).
- Produces:
  - `public record BankInsight(String issuer, long offerCount, long cardCount) {}`, `public record StoreInsight(Long merchantId, String merchantSlug, String brandKey, String nameEn, String nameAr, long offerCount) {}`, `public record TermInsight(String code, long offerCount) {}`; `public record OfferInsightsResponse(String scope, Instant asOf, long totalOffers, long totalStores, long totalIssuers, List<BankInsight> banks, List<StoreInsight> stores, List<TermInsight> categories, List<TermInsight> offerTypes) {}` (`scope = "ALL_ACTIVE"`, `asOf = clock.instant().truncatedTo(SECONDS)`).
  - `OfferInsightsRepository` (`@Repository`): `public Mono<OfferInsightsAggregate> aggregate(String countryCodeOrNull, int freshnessTtlDays)` returning `OfferInsightsAggregate(long totalOffers, List<BankInsightRow> banks, List<StoreInsightRow> stores, List<FacetEntry> categories, List<FacetEntry> offerTypes)` where rows: `BankInsightRow(String issuer, long offerCount, long cardCount)`, `StoreInsightRow(Long merchantId, String merchantSlug, String brandKey, String nameEn, String nameAr, long offerCount)`. SQL rules:
    - Canonical servable-active set: `status='ACTIVE' AND source_url IS NOT NULL AND COALESCE(last_observed_at,last_verified_at) freshness AND EXPIRY_FILTER`; no market/channel/dataset-tier/eligibility gate; dedupe canonical offers by `COALESCE(dedupe_key_v2, dedupe_key)` (winner lowest source_priority, then source_id, then id) — `totalOffers` = distinct canonical offers; optional `countryCode` narrows `o.country_code = :country` (decision recorded: effective-country match is `offer.country_code`, including provenance on GLOBAL and restriction on COUNTRY; GCC rows without country code are not narrowed in).
    - Banks/issuers: attach offer to issuer tokens from `eligibility_rule er` where `er.kind='CARD'`: `card_product.issuer` (via `er.card_product_id`) and `unnest(string_to_array(er.card_issuer,'|'))`; offers with no card link absent; multi-issuer offer counts once per issuer; `cardCount` = distinct card products linked to that issuer across its counted offers; `totalIssuers` = distinct issuer count; bank counts do not sum to `totalOffers`.
    - Stores: group by canonical brand: `merchant.brand_key` when non-null else `merchant_id`; brand spanning multiple merchants is one row with brandKey and lowest merchant id/slug; names from `brand_registry.canonical_name_en/ar` when present else merchant names; `totalStores` = number of groups.
    - Categories/offerTypes: distinct canonical offers per taxonomy term code, rolled up to ancestors via `taxonomy_term.parent_code` (parent count includes offers whose leaf terms are descendants; an offer counts once per term/ancestor); `categories` = `DOMAIN` terms with count > 0 sorted descending by count then code; `offerTypes` = `OFFER_TYPE` terms count > 0 sorted descending; when taxonomy flag is off return empty lists for both.
  - `OfferInsightsService` (`@Service`): constructor `(OfferInsightsRepository repository, OfferLifecycleProperties lifecycle, MfgFeatureProperties features, MeterRegistry registry, Clock clock)`; `public Mono<OfferInsightsResponse> insights(String countryCodeOrNull)`:
    - If `!features.insightsEnabled()` → `Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))`.
    - If `countryCode` non-null: trim/uppercase; require 2 ASCII letters else `ResponseStatusException(BAD_REQUEST, "countryCode must be a 2-letter ISO code")`.
    - Cache 60 s per key (`"ALL"` or `countryCode` uppercase) using `Clock`; record Timer `mfg.offer.insights.duration` (`mfg_offer_insights_duration_seconds`) around repository call; cache store; concurrent-safety not required beyond synchronized/atomic map.
  - `OfferInsightsResource` (`@RestController @RequestMapping("/api/offers")`): `@GetMapping("/insights") public Mono<OfferInsightsResponse> insights(@RequestParam(name="countryCode", required=false) String countryCode)` — only `countryCode` parameter; extra `lat`/`lon`/`radius` are not accepted/used (Spring ignores undeclared params; do not add them).

- [ ] **Step 1: Write failing tests**

`OfferInsightsServiceTest`:

```java
@Test void caches_aggregate_for_sixty_seconds_per_key_and_records_duration_metric() { /* counting fake repository; two calls same key within 60s -> one repo call; different countryCode -> second repo call; advance clock 61s -> repo called again; SimpleMeterRegistry timer mfg.offer.insights.duration exists */ }
@Test void flag_off_returns_404() { /* features disabled -> Mono.error ResponseStatusException 404 */ }
@Test void invalid_country_code_is_rejected() { assertThatThrownBy/StepVerifier -> BAD_REQUEST; accepts "sa" normalized "SA" */ }
```

`OfferInsightsRepositoryIT` (real DB, servable offers inserted; taxonomy flag on for categories test via separate class or property):

```java
@Test void aggregates_servable_active_offers_globally_excluding_expired_withdrawn_stale_and_duplicates() { /* offers: fresh SA active, fresh AE active, expired, withdrawn, stale last_observed_at 8d, duplicate pair same dedupe_key_v2 diff sources (winner lowest source_priority) -> totalOffers counts canonical fresh only; expired/withdrawn/stale absent */ }
@Test void banks_count_offer_per_issuer_distinct_cards_and_multi_issuer_offers() { /* offer with CARD rules issuer SAIB + card_product SAIB card A; another offer multi-issuer SAIB|ALRAJHI; another with no card rules; banks rows: SAIB offerCount 2 cardCount distinct; ALRAJHI offerCount 1; no-card offer in no bank; totalIssuers 2; totalOffers includes no-card */ }
@Test void stores_group_by_brand_key_then_merchant_id_with_lowest_merchant_id_and_canonical_names() { /* two merchant rows brand_key lulu -> one store row brandKey lulu merchantId lowest, names from brand_registry; merchant without brand_key -> own store row by merchant_id; totalStores == rows */ }
@Test void categories_and_offer_types_roll_up_parents_and_count_distinct_offers_sorted_desc() { /* offers tagged food_drink.grocery and shopping.fashion: categories contain food_drink count >=1 and food_drink.grocery count; sorted desc; offerTypes contains coupon_code with count distinct */ }
@Test void country_code_narrows_aggregate_to_offers_with_that_country_code() { /* countryCode=SA -> only SA offers counted */ }
```

`OfferInsightsResourceIT` (`@TestPropertySource(properties = {"mfg.features.insights.enabled=true", "mfg.features.taxonomy.enabled=true"})`):

```java
@Test void anonymous_get_returns_all_active_insights_shape_and_ignores_location_params() { /* GET /api/offers/insights -> 200: $.scope ALL_ACTIVE, $.asOf non-null, $.totalOffers, $.banks[*].issuer/offerCount/cardCount, $.stores[*].merchantId/merchantSlug/brandKey/nameEn/nameAr/offerCount, $.categories[*].code/offerCount, $.offerTypes[*].code/offerCount; GET with lat/lon/radius still 200 and does not require them */ }
@Test void invalid_country_code_is_400_and_country_code_narrows() { /* ?countryCode=SAU -> 400; ?countryCode=SA -> 200 narrowed */ }
```

`OfferInsightsFlagOffIT` (default profile): `insights_is_404_when_flag_off`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferInsightsServiceTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.OfferInsightsRepositoryIT"`
Expected: FAIL — classes/endpoint missing.

- [ ] **Step 3: Implement repository aggregation, service cache, resource**

Implement SQL per Interfaces (use CTE for canonical deduped servable offers, then join aggregates); implement service cache + timer + flag/validation; implement resource; ensure `SecurityConfiguration.PUBLIC_GET_PATTERNS` already includes `/api/offers/insights` from Task 8 and `CUSTOM_RESOURCES` lists `OfferInsightsResource`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.service.search.OfferInsightsServiceTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.repository.OfferInsightsRepositoryIT" --tests "com.okta.developer.mfg.web.rest.OfferInsightsResourceIT" --tests "com.okta.developer.mfg.web.rest.OfferInsightsFlagOffIT" --tests "com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/OfferInsightsRepository.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferInsightsAggregate.java mfg/src/main/java/com/okta/developer/mfg/repository/BankInsightRow.java mfg/src/main/java/com/okta/developer/mfg/repository/StoreInsightRow.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsResponse.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferInsightsService.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferInsightsResource.java mfg/src/test/java/com/okta/developer/mfg/service/search/OfferInsightsServiceTest.java mfg/src/test/java/com/okta/developer/mfg/repository/OfferInsightsRepositoryIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferInsightsResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferInsightsFlagOffIT.java
git commit -m "feat(mfg): add global offer insights endpoint with caching"
```

---

## Slice 6 — Browse redesign

### Task 19: Shared radius/location components and removal of map toggle/city picker

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/location.ts` (`DEFAULT_RADIUS_M = 10000`, `MIN_RADIUS_M = 1000`, `MAX_RADIUS_M = 50000`, `MIN_RADIUS_KM = 1`, `MAX_RADIUS_KM = 50`, `DEFAULT_RADIUS_KM = 10`, `RADIUS_STEP_KM = 1`, `radiusKmToMetres`, `clampRadiusKm`; remove `LAST_VIEW_STORAGE_KEY`, `OfferView`, `readLastView`, `writeLastView`, `locationLabelKey`; keep `CITY_CENTRES`, `DEFAULT_CITY`, `getLocalStorage`; add `LAST_LOCATION_STORAGE_KEY = 'mfg.browse.location'`, `readLastLocation(storage): Coordinates | null`, `writeLastLocation(storage, coords): void` validating finite lat `-90..90`/lon `-180..180`; keep `readLastCity`/`writeLastCity` until Task 20 removes city persistence)
- Create: `mfg/src/main/webapp/app/modules/browse/components/RadiusSlider.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/LocationFallbackNotice.tsx`
- Delete: `mfg/src/main/webapp/app/modules/browse/components/OfferViewToggle.tsx`, `OfferViewToggle.spec.tsx`, `LocationPicker.tsx`, `LocationPicker.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx` and `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx` (remove `OfferViewToggle`/`LocationPicker` imports and usages; temporarily keep existing map/city wiring compiling until Tasks 21/25 rewrite them; replace removed view persistence with no persistence)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json` (add `radius.label` = `"Within {{km}} km"` / `"خلال {{km}} كم"`, `radius.ariaLabel` = `"Search radius in kilometres"` / `"نطاق البحث بالكيلومترات"`, `location.fallback` = `"Approximate area — showing offers near Riyadh"` / `"منطقة تقريبية — يتم عرض العروض القريبة من الرياض"`; keep existing keys needed by remaining code)
- Test: `mfg/src/main/webapp/app/modules/browse/components/RadiusSlider.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/LocationFallbackNotice.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/location.spec.ts` (Modify), `browse-core.spec.ts` (Modify — location helper expectations), `BrowseResults.spec.tsx`, `UserHome.spec.tsx` (Modify — removed toggle/picker)

**Interfaces:**

- Consumes: `Coordinates` from `./api/types`, `getLocalStorage`, `translate` from `react-jhipster`.
- Produces:
  - `export interface RadiusSliderProps { valueKm: number; onChange: (km: number) => void; minKm?: number; maxKm?: number; id?: string; className?: string; }` — default `minKm = MIN_RADIUS_KM (1)`, `maxKm = MAX_RADIUS_KM (50)`, step 1; `<input type="range">` with visible label `translate('mfgBrowse.radius.label', { km: valueKm })` and `aria-label={translate('mfgBrowse.radius.ariaLabel')}`; calls `onChange(clampRadiusKm(Number(event.target.value)))`.
  - `export interface LocationFallbackNoticeProps { onRetry: () => void; }` — renders `translate('mfgBrowse.location.fallback')` and a button labelled `translate('mfgBrowse.location.useMyLocation')` calling `onRetry` (`data-testid="location-fallback-notice"`).
  - `readLastLocation(storage: Storage | null | undefined): Coordinates | null`, `writeLastLocation(storage, coords)` — JSON `{lat,lon}` under `mfg.browse.location`, invalid/corrupt storage returns null.
- Decision recorded: `OfferViewToggle`, `LocationPicker` and `mfg.browse.view` persistence are deleted; `cities.ts` and existing city label keys remain for the city-centre fallback and city-offer labels (no city list UI).

- [ ] **Step 1: Write failing tests**

`RadiusSlider.spec.tsx`:

```tsx
it('renders a 1-50 km slider with default 10 km label Within 10 km', () => {
  /* render <RadiusSlider valueKm={10} onChange={fn} />; expect slider min "1", max "50", step "1"; label text "Within 10 km" */
});
it('clamps values to 1-50 and emits kilometres on change', () => {
  /* fireEvent.change to 50 -> onChange(50); value 60 -> onChange(50); 0 -> onChange(1) */
});
```

`LocationFallbackNotice.spec.tsx`: `shows the approximate area notice and retries geolocation` (renders fallback text; button calls `onRetry` once).
`location.spec.ts`: rewrite removed view tests to `max radius is 50000 metres and 50 km`, `clampRadiusKm clamps 0 to 1 and 60 to 50`, `readLastLocation/writeLastLocation round-trips valid coordinates and ignores corrupt or out-of-range entries`, `readLastLocation returns null when storage throws`. Update `browse-core.spec.ts` `pins city centres, default city and radius bounds` to new MAX 50.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/RadiusSlider.spec.tsx src/main/webapp/app/modules/browse/components/LocationFallbackNotice.spec.tsx src/main/webapp/app/modules/browse/location.spec.ts`
Expected: FAIL — components/module missing; old LocationPicker/OfferViewToggle specs still reference deleted files (deleted in Step 3).

- [ ] **Step 3: Implement shared components, constants, i18n, removals**

Implement per Interfaces; add en + ar-ly JSON keys in same structure; remove deleted files/imports from `BrowseResults.tsx` and `UserHome.tsx` (map toggle removed; `UserHome` keeps its current map view state until Task 25; `BrowseResults` renders cards by default now without toggle); update `browse-core.spec.ts`, `BrowseResults.spec.tsx`, `UserHome.spec.tsx` to remove view-toggle/city-picker expectations and match new constants.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/RadiusSlider.spec.tsx src/main/webapp/app/modules/browse/components/LocationFallbackNotice.spec.tsx src/main/webapp/app/modules/browse/location.spec.ts src/main/webapp/app/modules/browse/browse-core.spec.ts src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx src/main/webapp/app/modules/home/components/UserHome.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/location.ts mfg/src/main/webapp/app/modules/browse/components/RadiusSlider.tsx mfg/src/main/webapp/app/modules/browse/components/LocationFallbackNotice.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.tsx mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/RadiusSlider.spec.tsx mfg/src/main/webapp/app/modules/browse/components/LocationFallbackNotice.spec.tsx mfg/src/main/webapp/app/modules/browse/location.spec.ts mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx
git rm mfg/src/main/webapp/app/modules/browse/components/OfferViewToggle.tsx mfg/src/main/webapp/app/modules/browse/components/OfferViewToggle.spec.tsx mfg/src/main/webapp/app/modules/browse/components/LocationPicker.tsx mfg/src/main/webapp/app/modules/browse/components/LocationPicker.spec.tsx
git commit -m "feat(mfg-web): add shared radius slider and location fallback notice"
```

---

### Task 20: Browse types/API client, taxonomy intent mapping, filters, slice pagination and URL mirror

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts` (add types below; extend `NearbyQueryParams`, `OfferSummary`, `NearbySearchResponse`, `OfferDetail`, add `TaxonomyTerm`, `OfferCategoryTerm`, `OfferMatch`, `MatchAnchor`, `FacetEntry`, `FacetCounts`, `AppliedFilters`, `OfferInsights` types, `OfferDetailContext`)
- Modify: `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts` (`serializeNearbyParams`; `fetchNearby`; `fetchTaxonomy`; `fetchInsights`; `fetchOfferDetail(id, context?)`)
- Modify: `mfg/src/main/webapp/app/modules/browse/intent.ts` (`INTENT_CHIPS` taxonomy domain codes; `categoriesForChips` returns `string[]`)
- Create: `mfg/src/main/webapp/app/modules/browse/browse-filters.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/store/browse-slice.ts` (full state/thunks/reducers below; remove city/persistence from slice)
- Modify: `mfg/src/main/webapp/app/modules/browse/location.ts` (remove `readLastCity`/`writeLastCity` city persistence)
- Test: `mfg/src/main/webapp/app/modules/browse/browse-filters.spec.ts` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts` (Modify — API/serialization/slice expectations)
- Test: `mfg/src/main/webapp/app/modules/browse/browse-slice.spec.ts` (Create)

**Interfaces:**

- Consumes: `TaxonomyTerm` from `/api/public/offers/taxonomy`; `OfferInsightsResponse` from `/api/offers/insights`; `OfferDetail`/`OfferMatch` from Task 17 response shapes; `RadiusSlider`/location helpers Task 19.
- Produces (frontend types):

  ```ts
  export type TaxonomyDimension = 'DOMAIN' | 'OFFER_TYPE';
  export interface TaxonomyTerm {
    code: string;
    dimension: TaxonomyDimension;
    parentCode?: string | null;
    labelEn: string;
    labelAr: string;
    sortOrder: number;
    active?: boolean;
  }
  export interface OfferCategoryTerm {
    code: string;
    dimension: TaxonomyDimension;
    confidence: number;
    isPrimary: boolean;
  }
  export interface MatchAnchor {
    type: 'BRANCH' | 'BUSINESS' | 'CITY';
    businessPlaceId?: number | null;
    nameEn?: string | null;
    nameAr?: string | null;
    latitude?: number | null;
    longitude?: number | null;
    source: 'INTERNAL' | 'OSM' | 'CITY';
  }
  export interface OfferMatch {
    method: 'BRANCH' | 'CITY' | 'BRAND' | 'PRODUCT_EXACT' | 'WEBSITE' | 'PRODUCT_CATEGORY' | 'KEYWORD' | 'NONE';
    reasonCode: string;
    confidence: number;
    restriction: 'NONE' | 'BRANCH' | 'CITY' | 'BRANCH_AND_CITY';
    restrictionMatch?: string | null;
    anchor?: MatchAnchor | null;
    distanceMetres?: number | null;
  }
  export interface FacetEntry {
    code: string;
    count: number;
  }
  export interface FacetCounts {
    domain: FacetEntry[];
    offerType: FacetEntry[];
  }
  export interface AppliedFilters {
    category: string[];
    offerTypes: string[];
    merchantIds: number[];
    issuers: string[];
  }
  export interface OfferInsights {
    scope: 'ALL_ACTIVE';
    asOf: string;
    totalOffers: number;
    totalStores: number;
    totalIssuers: number;
    banks: { issuer: string; offerCount: number; cardCount: number }[];
    stores: {
      merchantId: number;
      merchantSlug?: string | null;
      brandKey?: string | null;
      nameEn?: string | null;
      nameAr?: string | null;
      offerCount: number;
    }[];
    categories: { code: string; offerCount: number }[];
    offerTypes: { code: string; offerCount: number }[];
  }
  export interface OfferDetailContext {
    lat: number;
    lon: number;
    radius?: number;
  }
  ```
  - `OfferSummary` additions: `lastObservedAt?: string | null; sourceId?: string | null; categoryPaths?: string[][]; categoryTerms?: OfferCategoryTerm[]; offerTypes?: string[]; brandKey?: string | null; match?: OfferMatch | null; anchorType?: 'BRANCH'|'BUSINESS'|'CITY'|'NONE'; distanceMetres?: number | null; sourceUrl/lastVerifiedAt existing`.
  - `NearbySearchResponse` additions: `unmatched: OfferSummary[]; total: number; returned: number; hasMore: boolean; nextOffset: number; marketResolved: boolean; resolvedCountry?: string | null; taxonomyVersion: number; applied: AppliedFilters; facets: FacetCounts;` (existing `nearby`, `online`, `centreLatitude`, `centreLongitude`, `radiusMetres` kept).
  - `OfferDetail` additions: `lastObservedAt?: string | null; categoryPaths?: string[][]; categoryTerms?: OfferCategoryTerm[]; offerTypes?: string[]; brandKey?: string | null; match?: OfferMatch | null; anchorType?: 'BRANCH'|'BUSINESS'|'CITY'|'NONE'; distanceMetres?: number | null;`.
  - `NearbyQueryParams`: `lat: number; lon: number; radius?: number; limit?: number; offset?: number; category?: string[]; offerTypes?: string[]; q?: string; cardProductIds?: number[]; merchantIds?: number[]; brandKeys?: string[]; issuers?: string[]; countryCode?: string;` (legacy `categories` removed from frontend params).
  - `serializeNearbyParams(params)` emits `lat, lon, radius` (default `DEFAULT_RADIUS_M`), `limit` if defined, `offset` if defined and > 0, comma-joined `category`, `offerTypes`, `cardProductIds`, `merchantIds`, `brandKeys`, `issuers`, trimmed `q` if non-blank, `countryCode` if present; omits empty/undefined keys; no envelope/amount/key fields ever forwarded.
  - `fetchTaxonomy(): Promise<TaxonomyTerm[]>` GET `/services/mfg/api/public/offers/taxonomy`; `fetchInsights(countryCode?): Promise<OfferInsights>` GET `/services/mfg/api/offers/insights` with optional countryCode param; `fetchOfferDetail(id, context?)` appends `lat`, `lon`, `radius` only when context present.
  - `intent.ts`: `INTENT_CHIPS: Record<IntentChip, string[]> = { EAT: ['food_drink'], FUN: ['entertainment'], SHOP: ['shopping'] }`; `categoriesForChips(chips): string[]` deduped in order.
  - `browse-filters.ts`: `export interface BrowseFilters { category: string[]; offerTypes: string[]; merchantIds: number[]; issuers: string[]; brandKeys: string[]; q: string; }`; `emptyFilters()`, `hasActiveFilters(filters)`, `toggleValue<T>(list: T[], value: T): T[]`, `withDescendants(code: string, terms: TaxonomyTerm[]): string[]` (code + all descendant codes where `parentCode === code`, recursive), `toggleCategory(filters, code, terms): BrowseFilters`, `toggleOfferType(filters, code, terms?)` (returns new filters), `removeFilter(filters, kind: keyof BrowseFilters, value?: string|number): BrowseFilters`, `clearAllFilters(): BrowseFilters`, `filtersToSearchParams(filters: BrowseFilters): URLSearchParams` (comma-joined values; omits empty; never empty-value keys), `filtersFromSearchParams(params: URLSearchParams): BrowseFilters` (parses comma lists, numbers for merchantIds dropping NaN), `applyInsightFilter(filters, kind: 'bank'|'store'|'category'|'offerType', item): BrowseFilters` (bank → `issuers=[issuer]`; store → `brandKeys=[brandKey]` when brandKey non-empty else `merchantIds=[merchantId]`; category → `category=[code]`; offerType → `offerTypes=[code]`; other dimensions cleared? Contract: replaces that dimension selection while keeping text + other dimensions).
  - `browse-slice.ts` `BrowseState`:
    ```ts
    export interface BrowseState {
      coords: Coordinates | null;
      locationSource: 'default' | 'geolocation';
      approximate: boolean;
      radiusMetres: number;
      filters: BrowseFilters;
      selectedChips: IntentChip[];
      queryText: string;
      taxonomyTerms: TaxonomyTerm[];
      nearby: OfferSummary[];
      online: OfferSummary[];
      unmatched: OfferSummary[];
      total: number;
      returned: number;
      hasMore: boolean;
      nextOffset: number;
      facets: FacetCounts;
      applied: AppliedFilters;
      marketResolved: boolean;
      resolvedCountry: string | null;
      taxonomyVersion: number;
      loading: boolean;
      loadingMore: boolean;
      error: string | null;
      insights: OfferInsights | null;
      insightsUnavailable: boolean;
      detail: OfferDetail | null;
      detailNotFound: boolean;
      socialProof?: SocialProof | null;
    }
    ```
    Initial state: `coords: null`, `locationSource: 'default'`, `approximate: false`, `radiusMetres: DEFAULT_RADIUS_M (10000)`, `filters: emptyFilters()`, lists empty, `total 0`, `hasMore false`, `nextOffset 0`, facets empty (`{domain: [], offerType: []}`), `taxonomyVersion 0`, `insights null`, `insightsUnavailable false`. Reducers: `setGeolocationCoords({lat,lon})` (persists last location; `approximate=false`), `setFallbackLocation()` (Riyadh centre from `CITY_CENTRES[DEFAULT_CITY]`, `locationSource='default'`, `approximate=true`), `setRadiusMetres(m)` (clamped 1000..50000), `setFilters(filters)` (resets `nextOffset=0` and triggers reload via thunk caller), `toggleDomainSelection(code)` (uses `taxonomyTerms` + `withDescendants`), `toggleOfferTypeSelection(code)`, `removeActiveFilter(kind, value?)`, `clearAllFilters()`, `setQueryText`, `applyInsightFilter(kind, item)` (resets nextOffset), `setIntentChips`, `clearIntent`. Thunks: `loadTaxonomy()` stores terms / catches silently leaving `[]`; `loadInsights()` stores insights or sets `insightsUnavailable=true` on error (including 404); `loadNearby(overrides?)` computes centre `coords ?? CITY_CENTRES[DEFAULT_CITY]`, sends `filters` (plus override `lat/lon/radius/limit/category/q`) with `offset: 0`, resets `loading`, keeps previous results on rejection and records `error`; success replaces `nearby/online/unmatched` + page metadata; `loadMoreNearby()` sends `offset: state.nextOffset` with current filters/centre/radius, sets `loadingMore`, appends arrays in order and updates `total/returned/hasMore/nextOffset`; `loadOfferDetail(arg: number | { id: number; context?: OfferDetailContext })` uses context when provided else active `coords` + `radiusMetres` when `coords` present, sends lat/lon/radius context; 404 sets `detailNotFound`.
  - URL mirror: `BrowseResults` (Task 21) calls `filtersFromSearchParams(searchParams)` on mount; on filter change writes `filtersToSearchParams(filters)` with `setSearchParams(..., { replace: true })`.

- [ ] **Step 1: Write failing tests**

`browse-filters.spec.ts`:

```ts
it('serializes OR within a dimension as comma lists and AND across dimensions as separate params', () => {
  /* filters {category:['food_drink.grocery','shopping.fashion'], offerTypes:['coupon_code'], merchantIds:[42], issuers:['SAIB'], brandKeys:['lulu'], q:'coffee'} -> category=...grocery,fashion & offerTypes=coupon_code & merchantIds=42 & issuers=SAIB & brandKeys=lulu & q=coffee */
});
it('round-trips filters through URLSearchParams and ignores empty values', () => {
  /* empty filters -> empty params; filtersFromSearchParams ignores blank, parses numbers safely */
});
it('expands a parent category to all descendants from taxonomy terms', () => {
  /* terms food_drink root + food_drink.grocery + food_drink.dining + shopping root + shopping.fashion -> withDescendants('food_drink') == ['food_drink','food_drink.grocery','food_drink.dining']; withDescendants('food_drink.grocery') == ['food_drink.grocery'] */
});
it('clear all resets category, offer type, merchant, issuer, brand and text filters', () => {
  /* hasActiveFilters(clearAllFilters()) === false */
});
it('applies insights click-through filters', () => {
  /* bank -> issuers=[issuer]; store with brandKey -> brandKeys=[brandKey]; store without brandKey -> merchantIds=[merchantId]; category -> category=[code]; offerType -> offerTypes=[code] */
});
```

`browse-slice.spec.ts`:

```ts
it('starts with default radius 10000, empty filters, empty result arrays and no city state', () => {
  /* reducer.getInitialState() fields; radiusMetres 10000; coords null */
});
it('loadNearby sends filters and offset 0 and loadMore sends nextOffset and appends groups', async () => {
  /* mock fetchNearby: page1 {nearby:[a], online:[b], unmatched:[c], total:4, returned:3, hasMore:true, nextOffset:3}; loadNearby fulfilled; dispatch loadMoreNearby with page2 {nearby:[d], online:[], unmatched:[], total:4, returned:1, hasMore:false, nextOffset:4} -> nearby [a,d], online [b], unmatched [c], nextOffset 4, hasMore false */
});
it('filter changes reset offset to 0 and keep previous results on error', async () => {
  /* setFilters resets nextOffset; rejected fetch sets error and keeps previous nearby/online/unmatched */
});
it('loadNearby serializes active taxonomy filters and default Riyadh centre', async () => {
  /* expect fetchNearby called with lat 24.7136, lon 46.6753, radius 10000, category codes, offerTypes codes */
});
it('setFallbackLocation uses Riyadh centre with approximate notice and setGeolocationCoords persists last location', async () => {
  /* action state + localStorage mfg.browse.location */
});
it('loadInsights hides section on error and loadOfferDetail forwards active context', async () => {
  /* fetchInsights rejects -> insightsUnavailable true; coords set -> fetchOfferDetail called with {lat,lon,radius} */
});
```

`browse-core.spec.ts` updates: `serializeNearbyParams` sends `category` codes not legacy `categories`, supports `offerTypes/merchantIds/brandKeys/issuers/offset`, omits empty values; `intent` maps chips to taxonomy codes `['food_drink']`, `['entertainment']`, `['shopping']`; `fetchTaxonomy`, `fetchInsights` URL assertions; `fetchOfferDetail` context params. Existing `PINNED_KEYS` extends with `mfgBrowse.filters.title`, `mfgBrowse.filters.domain`, `mfgBrowse.filters.offerType`, `mfgBrowse.filters.clearAll`, `mfgBrowse.radius.label`, `mfgBrowse.results.showing`, `mfgBrowse.location.fallback`, `mfgBrowse.insights.title`, `mfgBrowse.insights.banks`, `mfgBrowse.insights.stores`, `mfgBrowse.insights.categories`, `mfgBrowse.insights.offerTypes`, `mfgBrowse.match.nearbyBrand`, `mfgBrowse.match.nearbyProduct`, `mfgBrowse.match.cityOffer`, `mfgBrowse.attribution.osm` (add these keys to both en/ar-ly JSON in Tasks 19–24 before this spec passes; add all `mfgBrowse` keys in this task except those owned by later tasks listed below — coordinate by adding every pinned key across Tasks 19–24, with final parity green at Task 24).

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/browse-filters.spec.ts src/main/webapp/app/modules/browse/browse-slice.spec.ts src/main/webapp/app/modules/browse/browse-core.spec.ts`
Expected: FAIL — `browse-filters` missing, types/slice fields missing.

- [ ] **Step 3: Implement types, API, intent, filters, slice**

Implement per Interfaces. Keep `OfferCategory`/`OfferChannel` display unions for existing labels; do not send legacy `categories` from frontend. Remove city persistence from `location.ts` (keep `DEFAULT_CITY`/`CITY_CENTRES`). Update old tests that referenced `setCity`/`city`/`nearCitySetLocation`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/browse-filters.spec.ts src/main/webapp/app/modules/browse/browse-slice.spec.ts src/main/webapp/app/modules/browse/browse-core.spec.ts src/main/webapp/app/modules/browse/location.spec.ts`
Expected: PASS (targeted pure/slice specs; component specs are updated in Tasks 21–25).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/api/types.ts mfg/src/main/webapp/app/modules/browse/api/browse-api.ts mfg/src/main/webapp/app/modules/browse/intent.ts mfg/src/main/webapp/app/modules/browse/browse-filters.ts mfg/src/main/webapp/app/modules/browse/store/browse-slice.ts mfg/src/main/webapp/app/modules/browse/location.ts mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/test/java 2>/dev/null || true
git add mfg/src/main/webapp/app/modules/browse/browse-filters.spec.ts mfg/src/main/webapp/app/modules/browse/browse-slice.spec.ts mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts
git commit -m "feat(mfg-web): add taxonomy-aware browse client, filters and paged slice"
```

---

### Task 21: Cards-only browse layout with radius, counts, load more, and states

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx` (cards-only redesign; remove `OfferMap`/`OfferMapLoader`/map session metering and map mode; location fallback; radius slider; counts; load-more; skeletons; error; empty; ARIA live; URL mirror via `useSearchParams`; left rail slot + mobile filter drawer integration hook for Task 22)
- Delete: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.metering.spec.tsx` (browse map session no longer exists)
- Modify: `mfg/src/main/webapp/app/modules/browse/browse.tsx` (only ensure `BrowsePage` renders redesigned `BrowseResults`; no route change)
- Modify: `mfg/src/main/webapp/app/modules/browse/browse.scss` (desktop grid: header, full-width radius, left rail, main column; mobile single-column; `.browse-card-list { content-visibility: auto; }`; skeleton/card styles)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `ar-ly/mfgBrowse.json` (add `results.showing` = `"Showing {{returned}} of {{total}} offers"` / `"عرض {{returned}} من {{total}} عرض"`, `results.loadMore` = `"Load more"` / `"تحميل المزيد"`, `results.countAria` = `"{{total}} offers found"` / `"تم العثور على {{total}} عرض"`, `results.noOffersNearby` / `results.widenRadiusHint` existing, `results.clearFiltersHint`, `results.retry` existing, `results.nearbyHeading`, `results.onlineHeading`, `results.unmatchedHeading`; `filters.open` = `"Filters"` / `"الفلاتر"`, `filters.close`, `filters.title` = `"Filters"` / `"الفلاتر"`)
- Test: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx` (Rewrite/modify)

**Interfaces:**

- Consumes: `browse-slice` state/thunks (`loadNearby`, `loadMoreNearby`, `loadTaxonomy`, `setGeolocationCoords`, `setFallbackLocation`, `setRadiusMetres`, `setFilters`), `browse-filters.ts` (`filtersFromSearchParams`, `filtersToSearchParams`), `RadiusSlider`, `LocationFallbackNotice`, `ResultCard`, `readLastLocation`/`writeLastLocation`, `CITY_CENTRES[DEFAULT_CITY]`.
- Produces: `BrowseResults` component hooks:
  - On mount: taxonomy load; read URL filters (`filtersFromSearchParams`); read `readLastLocation(localStorage)` else request `navigator.geolocation.getCurrentPosition`; on success `setGeolocationCoords`; on denial/unavailable/error `setFallbackLocation()` (Riyadh centre + `approximate=true`) and show `LocationFallbackNotice onRetry={requestLocation}`; load nearby with resolved centre/radius/filters; `loadInsights()` once on mount (Task 23 renders section).
  - Header: `translate('mfgBrowse.title')` + location status (geolocation vs approximate notice) + result total.
  - `RadiusSlider valueKm={radiusMetres / 1000} onChange={km => setRadiusMetres(km * 1000)}` full width above results; changes re-query from offset 0.
  - Left rail desktop (`<aside data-testid="browse-filter-rail">`) renders `FacetFilterPanel` once Task 22 adds it; mobile button opens accessible drawer (Task 22); active chips rendered above results (Task 22).
  - Main column: results count `translate('mfgBrowse.results.showing', { returned, total })` with `aria-live="polite"` region; card grid renders `nearby`, `online`, `unmatched` groups in order (each section with heading, cards via `ResultCard`; all three groups displayed); `Load more` button rendered when `hasMore`, label `translate('mfgBrowse.results.loadMore')`, disabled while `loadingMore`, calls `loadMoreNearby()`; skeleton cards (`data-testid="offer-skeleton"`) while initial `loading` with no results; error alert with retry button that keeps previous results and calls `loadNearby()`; empty state when `!loading && total === 0` suggesting clearing filters or increasing radius (`mfgBrowse.results.widenRadiusHint` and clear-filters action).
  - URL sync: when filters change, `setSearchParams(filtersToSearchParams(filters), { replace: true })`.
  - No map toggle, no city dropdown/list.

- [ ] **Step 1: Write failing tests**

`BrowseResults.spec.tsx`:

```tsx
it('renders cards-only browse with radius slider label Within 10 km, count Showing 50 of 342 offers and no map toggle or city list', async () => {
  /* mock fetchNearby response {nearby:[...], online:[...], unmatched:[...], total:342, returned:50, hasMore:true, nextOffset:50, facets..., applied...}; render; expect queryByTestId('offer-map') null; queryByText(/map/i) null; queryByRole('combobox') null; getByText('Within 10 km'); getByText('Showing 50 of 342 offers') */
});
it('renders all three groups nearby online unmatched and never shows distance on unmatched or online without anchor', async () => {
  /* response with offer in each group; assert headings/order and ResultCard data-testids; unmatched card has no distance text */
});
it('requests initial page of 50 and load more appends 50 via offset', async () => {
  /* fetchNearby mock resolves page1 then page2; click Load more -> second call has offset 50, limit 50; new card appears after existing; button disappears when hasMore false */
});
it('radius slider changes query radius in metres and resets offset to 0', async () => {
  /* change slider to 25 -> fetchNearby called with radius 25000, offset 0; label Within 25 km */
});
it('location denial falls back to Riyadh with approximate notice and retry action', async () => {
  /* geolocation error -> fetchNearby with Riyadh coords; notice visible; click Use my location -> geolocation called again; success clears notice */
});
it('uses last approved location from localStorage before geolocation fallback', async () => {
  /* localStorage mfg.browse.location set -> fetchNearby called with those coords without requesting geolocation */
});
it('shows skeleton cards while loading, retains previous results on error with retry, and suggests clearing filters when empty', async () => {
  /* delayed promise -> skeletons; reject second call -> old cards remain + alert + retry works; empty response -> widen/clear hint */
});
it('mirrors active filters into URL query string and reads them on mount', async () => {
  /* MemoryRouter initialEntries with ?category=food_drink.grocery&offerTypes=coupon_code -> fetchNearby called with those codes; changing filter updates URL search */
});
```

Remove tests for map toggle, city picker, city labels, saved view.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`
Expected: FAIL — old layout/toggle expectations and missing new elements.

- [ ] **Step 3: Implement redesigned `BrowseResults` and styles**

Implement per Interfaces; use `useAppSelector`/`useAppDispatch` existing style; guard geolocation generation on unmount (pattern already in `UserHome`); no `OfferMap` import; no map session metering; remove `BrowseResults.metering.spec.tsx`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx src/main/webapp/app/modules/browse/browse.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx mfg/src/main/webapp/app/modules/browse/browse.tsx mfg/src/main/webapp/app/modules/browse/browse.scss mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx
git rm mfg/src/main/webapp/app/modules/browse/components/BrowseResults.metering.spec.tsx
git commit -m "feat(mfg-web): redesign browse as cards-only with radius, counts and load more"
```

---

### Task 22: Facet filter components (`FacetFilterPanel`, `FacetGroup`, `ActiveFilterChips`)

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/components/FacetGroup.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/FacetFilterPanel.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/ActiveFilterChips.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx` (replace rail slot with `FacetFilterPanel`; mobile drawer dialog; `ActiveFilterChips`; apply insight filter callback for Task 23)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `ar-ly/mfgBrowse.json` (add `filters.title` = `"Filters"`/`"الفلاتر"`, `filters.domain` = `"Category"`/`"الفئة"`, `filters.offerType` = `"Offer type"`/`"نوع العرض"`, `filters.clearAll` = `"Clear all"`/`"مسح الكل"`, `filters.apply` = `"Apply"`/`"تطبيق"`, `filters.remove` = `"Remove {{name}}"`/`"إزالة {{name}}"`, `filters.active` = `"Active filters"`/`"الفلاتر النشطة"`, `filters.disabledHint` = `"No matching offers"`/`"لا توجد عروض مطابقة"`, `filters.merchant`, `filters.issuer`, `filters.brand`, `filters.query`; `results.clearFilters` = `"Clear filters"`/`"مسح الفلاتر"`)
- Test: `mfg/src/main/webapp/app/modules/browse/components/FacetGroup.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/FacetFilterPanel.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/ActiveFilterChips.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx` (Modify — integration assertions)

**Interfaces:**

- Consumes: `TaxonomyTerm`, `FacetEntry`, `FacetCounts`, `AppliedFilters` types; `BrowseFilters`, `withDescendants`, `emptyFilters`; `taxonomyLabelKey` helper; `translate`.
- Produces:
  - `FacetGroupProps`: `{ titleKey: string; dimension: TaxonomyDimension; terms: TaxonomyTerm[]; counts: FacetEntry[]; selected: string[]; onToggle: (code: string) => void; locale: string; idPrefix: string; }` — renders parent/child tree from `terms` (`parentCode`); each term checkbox `id={`${idPrefix}-${code}`}` with label resolved by `translate(taxonomyLabelKey(code, dimension), { defaultValue: locale === 'ar-ly' ? term.labelAr : term.labelEn })`; count badge from `counts` (default 0); checkbox disabled when `count === 0 && !selected.includes(code)` (zero-count visible, disabled); checked when selected; onChange calls `onToggle(code)`; helper `descendantsOf(code, terms)` for parent expansion; aria group label `translate(titleKey)`.
  - `FacetFilterPanelProps`: `{ terms: TaxonomyTerm[]; facets: FacetCounts; filters: BrowseFilters; onToggleCategory: (code: string) => void; onToggleOfferType: (code: string) => void; onRemoveFilter: (kind: keyof BrowseFilters, value?: string | number) => void; onClearAll: () => void; locale: string; open?: boolean; onClose?: () => void; }` — desktop rail renders title `translate('mfgBrowse.filters.title')`, `FacetGroup` for DOMAIN (`titleKey='mfgBrowse.filters.domain'`, `idPrefix='domain'`) and OFFER_TYPE (`titleKey='mfgBrowse.filters.offerType'`, `idPrefix='offer-type'`), `ActiveFilterChips`, `Clear all` button (`translate('mfgBrowse.filters.clearAll')`), disabled when no active filters. Mobile drawer: when `open`, renders `<div role="dialog" aria-modal="true" aria-label={translate('mfgBrowse.filters.title')}>` with close button (`mfgBrowse.filters.close`), Escape closes, focus moves to dialog close button on open and restores trigger on close.
  - `ActiveFilterChipsProps`: `{ filters: BrowseFilters; terms: TaxonomyTerm[]; applied: AppliedFilters; locale: string; onRemove: (kind: keyof BrowseFilters, value?: string | number) => void; onClearAll: () => void; }` — renders one removable chip per selected category, offer type, merchantId, issuer, brandKey, and non-blank query; chip label localized term label or id/value; button aria-label `translate('mfgBrowse.filters.remove', { name })`; clicking chip removes exactly that value and resets pagination (caller `removeActiveFilter` reducer resets nextOffset; BrowseResults effect reloads).
  - `BrowseResults`: integrates `FacetFilterPanel` in desktop rail and mobile drawer toggled by a Filters button; `onToggleCategory` dispatches `toggleDomainSelection(code)` (parent code + descendants via `withDescendants`); `onToggleOfferType` dispatches `toggleOfferTypeSelection(code)`; `onClearAll` dispatches `clearAllFilters()`; changing filters triggers `loadNearby()` from offset 0 (effect on filters + coords + radius); facets come from response; graphs unchanged.
- Decision recorded: parent selection stores parent + all descendants in `filters.category` (so chips/URL are explicit) and the API also expands parents server-side (idempotent).

- [ ] **Step 1: Write failing tests**

`FacetGroup.spec.tsx`:

```tsx
it('renders zero-count terms visible but disabled and counts labels as checkboxes', () => {
  /* terms root+child with counts [child: 3, other: 0] -> checkbox disabled for count 0 unchecked; enabled count 3; label text from locale; count text 3 */
});
it('parent toggle selects all descendants and reports checkbox state', () => {
  /* click root -> onToggle(root); selected=['root','root.child1','root.child2'] -> all checked */
});
```

`FacetFilterPanel.spec.tsx`:

```tsx
it('shows domain and offer-type groups, active chips and clear all, invoking callbacks', () => {
  /* selected category + offerType -> chips visible; click remove chip -> onRemoveFilter('category', code); click Clear all -> onClearAll; filters disabled state when no active filters */
});
it('opens as an accessible modal drawer on mobile with Escape close and focus', () => {
  /* open -> role dialog aria-modal true; focus close button; keyDown Escape -> onClose; unmount restores focus to trigger element if provided */
});
```

`ActiveFilterChips.spec.tsx`: `renders one removable chip per active filter value with localized taxonomy labels and removes individual chips` (category child label from Arabic/English term, offer type, merchant, issuer, brand, query; removing query clears q; clear all button calls onClearAll).
`BrowseResults.spec.tsx` additions:

```tsx
it('applies OR within and AND across dimensions in the API request and resets offset on every filter change', async () => {
  /* check category child A then B -> fetchNearby called with category "A,B"; check offerType -> called with category and offerTypes both; offset 0; load more to offset 50 then toggle filter -> next request offset 0 */
});
it('selects a parent category and all descendants, shows active chips, removes a chip and clears all', async () => {
  /* taxonomy terms food_drink + grocery + dining; click parent -> fetchNearby category includes food_drink and both children (comma); chips rendered; click chip remove -> category without that code; Clear all -> no category/offerType/merchant/issuer/brand/q params */
});
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/FacetGroup.spec.tsx src/main/webapp/app/modules/browse/components/FacetFilterPanel.spec.tsx src/main/webapp/app/modules/browse/components/ActiveFilterChips.spec.tsx`
Expected: FAIL — components missing.

- [ ] **Step 3: Implement facet components and integrate into BrowseResults**

Implement per Interfaces; keep all strings via `translate`; add en + ar-ly JSON keys identical shape; update `BrowseResults` to mount panel (rail + mobile drawer trigger) and chips; ensure `aria-live` count updates on filter change.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/FacetGroup.spec.tsx src/main/webapp/app/modules/browse/components/FacetFilterPanel.spec.tsx src/main/webapp/app/modules/browse/components/ActiveFilterChips.spec.tsx src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/FacetGroup.tsx mfg/src/main/webapp/app/modules/browse/components/FacetFilterPanel.tsx mfg/src/main/webapp/app/modules/browse/components/ActiveFilterChips.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/FacetGroup.spec.tsx mfg/src/main/webapp/app/modules/browse/components/FacetFilterPanel.spec.tsx mfg/src/main/webapp/app/modules/browse/components/ActiveFilterChips.spec.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx
git commit -m "feat(mfg-web): add facet filter panel, chips and mobile drawer"
```

---

### Task 23: Offer insights graphs (`OfferInsights`, `InsightBarChart`)

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/components/InsightBarChart.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferInsights.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx` (render collapsible insights section above results count; hide when `insightsUnavailable` or `insights === null`; clicking an insight applies filter + scrolls results)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `ar-ly/mfgBrowse.json` (add `insights.title` = `"Offer insights"`/`"رؤى العروض"`, `insights.banks` = `"Banks"`/`"البنوك"`, `insights.stores` = `"Stores"`/`"المتاجر"`, `insights.categories` = `"Categories"`/`"الفئات"`, `insights.offerTypes` = `"Offer types"`/`"أنواع العروض"`, `insights.other` = `"Other"`/`"أخرى"`, `insights.totalOffers` = `"{{count}} offers"`/`"{{count}} عرض"`, `insights.collapse` = `"Hide offer insights"`/`"إخفاء رؤى العروض"`, `insights.expand` = `"Show offer insights"`/`"عرض رؤى العروض"`, `insights.chartAria` = `"{{title}} by offer count"`/`"{{title}} حسب عدد العروض"`, `insights.tableCaption` = `"{{title}} data table"`/`"جدول بيانات {{title}}"`)
- Test: `mfg/src/main/webapp/app/modules/browse/components/InsightBarChart.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/OfferInsights.spec.tsx` (Create)
- Test: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx` (Modify — insights integration assertions)

**Interfaces:**

- Consumes: `OfferInsights` type, `InsightBarChart` pure CSS/SVG (no chart library), `applyInsightFilter(filters, kind, item)` from `browse-filters.ts`, slice thunk `loadInsights()`, `applyInsightFilter` reducer (or dispatch `setFilters(applyInsightFilter(...))`), `translate`.
- Produces:
  - `InsightBarChartProps`: `{ titleKey: string; entries: { key: string; label: string; count: number }[]; onSelect?: (key: string) => void; }` — takes all entries, computes top 8 by count desc then label, aggregates remainder into one `Other` entry labelled `translate('mfgBrowse.insights.other')` when > 8; renders horizontal bars as CSS divs (or inline SVG) with numeric count text always visible (`data-testid="insight-bar"`, `data-testid="insight-bar-value"`); each bar (or `Other`) is a button when `onSelect` provided (Other not clickable) calling `onSelect(key)`; includes visually hidden (or `<details>`) accessible `<table>` with caption `translate('mfgBrowse.insights.tableCaption', { title: translate(titleKey) })`, columns label/count; `aria-label` chart group `translate('mfgBrowse.insights.chartAria', { title: translate(titleKey) })`.
  - `OfferInsightsProps`: `{ insights: OfferInsights | null; locale: string; onApplyFilter: (kind: 'bank'|'store'|'category'|'offerType', item: {issuer?: string; brandKey?: string | null; merchantId?: number; code?: string}) => void; }` — header `translate('mfgBrowse.insights.title')` collapsible (`aria-expanded`, button toggle); 2×2 responsive grid (`.offer-insights__grid`, mobile stacked); four `InsightBarChart`s: banks (label issuer, count offerCount, select kind `bank` with `{issuer}`), stores (label localized nameEn/nameAr fallback merchantSlug/merchantId, count offerCount, select `store` with `{brandKey, merchantId}`), categories (label localized via taxonomy terms/labels, count offerCount, select `category` with `{code}`), offerTypes (label localized, count offerCount, select `offerType` with `{code}`); renders `null` when `insights === null`.
  - `BrowseResults` effect: `loadInsights()` once on mount (not on filter/radius/pagination changes); renders `<OfferInsights insights={insights} locale={locale} onApplyFilter={...} />` above results count only when `!insightsUnavailable` and insights non-null; on apply: dispatch `setFilters(applyInsightFilter(filters, kind, item))`, trigger load from offset 0, `document.getElementById('browse-results')?.scrollIntoView({ behavior: 'smooth', block: 'start' })`.
- Decisions recorded: categories/offer types labels use taxonomy metadata when loaded (`terms` prop/lookup by code) with `translate(taxonomyLabelKey(code, dimension), { defaultValue: ... })`; store bars use canonical brandKey label when present.

- [ ] **Step 1: Write failing tests**

`InsightBarChart.spec.tsx`:

```tsx
it('shows top 8 entries plus Other with always-visible numeric labels', () => {
  /* 10 entries counts 100..1 -> 8 ranked bars, 9th/10th aggregated into Other count sum; every bar has visible count text */
});
it('renders an accessible table alternative and invokes onSelect for non-Other bars', () => {
  /* getByRole('table') rows count; click bar -> onSelect(key); click Other -> no onSelect */
});
```

`OfferInsights.spec.tsx`:

```tsx
it('renders four charts banks stores categories offer types with title and total', () => {
  /* insights payload -> headings translated, four chart regions, titles via titleKey */
});
it('is collapsible and returns null without insights', () => {
  /* click toggle -> bars hidden/aria-expanded false; render with null -> container empty */
});
it('applies click-through filters for bank store category and offer type', () => {
  /* click bank bar -> onApplyFilter('bank',{issuer}); store brandKey -> {brandKey}; store no brandKey -> {merchantId}; category -> {code}; offerType -> {code} */
});
```

`BrowseResults.spec.tsx` additions:

```tsx
it('loads insights once, keeps graph values when filters or pagination change, and hides the section on failure', async () => {
  /* fetchInsights called once on mount; apply filter triggers new nearby request but no new insights request; rejected fetchInsights (404) hides section and cards still render */
});
it('clicking an insight bar applies the corresponding API filter and scrolls to results', async () => {
  /* click bank bar -> fetchNearby called with issuers=issuer; scrollIntoView called on #browse-results */
});
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/InsightBarChart.spec.tsx src/main/webapp/app/modules/browse/components/OfferInsights.spec.tsx`
Expected: FAIL — components missing.

- [ ] **Step 3: Implement charts, insights section, and BrowseResults integration**

Implement per Interfaces; pure CSS class bars with width `${(count / max) * 100}%`, no new dependency; add en + ar-ly keys; ensure no insights refetch on filter/radius/page changes (`loadInsights` only in mount effect).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/InsightBarChart.spec.tsx src/main/webapp/app/modules/browse/components/OfferInsights.spec.tsx src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/InsightBarChart.tsx mfg/src/main/webapp/app/modules/browse/components/OfferInsights.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/InsightBarChart.spec.tsx mfg/src/main/webapp/app/modules/browse/components/OfferInsights.spec.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx
git commit -m "feat(mfg-web): add pure CSS/SVG offer insights charts with click-through"
```

---

### Task 24: Match reason and taxonomy presentation on cards and detail

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/components/MatchReason.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/ResultCard.tsx` (category breadcrumb/path, offer-type badges, brand name when available, `MatchReason`, distance to matched business, lower-confidence label, source credit/license link unchanged, OSM attribution when anchor source OSM)
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx` (pass active browse context `{lat, lon, radius}` to `loadOfferDetail` when coords present; render category path, offer-type badges, brand, `MatchReason`, distance, OSM attribution when anchor OSM; keep source credit/license)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `ar-ly/mfgBrowse.json` (add `match.nearbyBrand` = `"{{name}} brand match"` / `"مطابقة علامة {{name}}"`, `match.nearbyPlace` = `"Nearby {{name}}"` / `"بالقرب من {{name}}"`, `match.nearbyProduct` = `"Product match at nearby store"` / `"مطابقة المنتج في متجر قريب"`, `match.cityOffer` = `"{{city}} city offer"` / `"عرض مدينة {{city}}"`, `match.lowerConfidence` = `"Possible match based on category"` / `"مطابقة محتملة حسب الفئة"`, `match.distance` = `"{{distance}} away"` / `"على بعد {{distance}}"`, `attribution.osm` = `"© OpenStreetMap contributors"` / `"© مساهمو OpenStreetMap"`, `detail.categoryPath`, `detail.offerTypes`, `detail.brand`, `offer.typeBadge`, `match.none`)
- Create: `mfg/src/main/webapp/app/modules/browse/components/MatchReason.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/ResultCard.spec.tsx`, `OfferDetail.spec.tsx`
- Test: `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts` (i18n pinned keys final; full parity test green)

**Interfaces:**

- Consumes: `OfferMatch`, `MatchAnchor`, `OfferSummary`/`OfferDetail` taxonomy fields and `match`/`anchorType`/`distanceMetres`, `taxonomyLabelKey`, `taxonomyTerms` from browse slice, `translate`.
- Produces:
  - `MatchReasonProps`: `{ match?: OfferMatch | null; locale: string; terms?: TaxonomyTerm[]; }` — returns null when `!match` or `match.method === 'NONE'`; localized text:
    - `method === 'BRAND'`: `translate('mfgBrowse.match.nearbyBrand', { name })` when `match.anchor?.nameEn || nameAr` (name chosen by locale: `ar-ly` uses `nameAr || nameEn`, else `nameEn || nameAr`) or `translate('mfgBrowse.match.nearbyBrand', { name: translate('mfgBrowse.offer.brand') })` fallback? Contract: uses anchor name; if no anchor name falls back to `mfgBrowse.match.nearbyProduct`.
    - `method === 'BRANCH'`: `translate('mfgBrowse.match.nearbyPlace', { name: anchorName })` (e.g. `Nearby LuLu`).
    - `method === 'PRODUCT_EXACT' | 'WEBSITE' | 'PRODUCT_CATEGORY'`: `translate('mfgBrowse.match.nearbyProduct')`; when `PRODUCT_CATEGORY` (or confidence `<= 0.60`) also render lower-confidence label `translate('mfgBrowse.match.lowerConfidence')` (`data-testid="match-lower-confidence"`).
    - `method === 'CITY'`: `translate('mfgBrowse.match.cityOffer', { city: localized city/anchor name })` (e.g. `Riyadh city offer`).
    - distance: when `match.distanceMetres != null` show `translate('mfgBrowse.match.distance', { distance: formatted ≤999 m as "{{n}} m", ≥1 km as "{{km}} km" })`.
    - OSM attribution: when `match.anchor?.source === 'OSM'` render `<a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer" data-testid="osm-attribution">{translate('mfgBrowse.attribution.osm')}</a>`.
  - `ResultCard` additions: category breadcrumb from `offer.categoryPaths` (first path root-to-leaf) localized via taxonomy labels (use `taxonomyLabelKey`/term map or fallback code text); offer-type badges from `offer.offerTypes` (localized labels); brand name when `offer.brandKey`/anchor available (`data-testid="offer-brand"`); `<MatchReason match={offer.match} locale={locale} />`; lower-confidence/distance/OSM attribution via `MatchReason`; source credit + license link remain mandatory; handle missing new fields (legacy responses) gracefully without crashing.
  - `OfferDetail`: on mount `dispatch(loadOfferDetail({ id: offerId, context: coords ? { lat: coords.lat, lon: coords.lon, radius: radiusMetres } : undefined }))` (context omitted when no coords); renders taxonomy breadcrumb/badges/brand, `<MatchReason match={offer.match} locale={locale} />`, distance, OSM attribution only when detail `match.anchor.source === 'OSM'`; existing sections/source attribution/social proof/timing unchanged.
- Decision recorded: four match phrases map to BRANCH/`nearbyPlace` ("Nearby LuLu"), BRAND/`nearbyBrand` ("Lulu brand match"), PRODUCT*/`nearbyProduct` ("Product match at nearby store"), CITY/`cityOffer` ("Riyadh city offer"); all spec §9.5 required keys exist (`match.nearbyBrand`, `match.nearbyProduct`, `match.cityOffer`, `attribution.osm`).

- [ ] **Step 1: Write failing tests**

`MatchReason.spec.tsx`:

```tsx
it('renders Nearby LuLu for BRANCH, Lulu brand match for BRAND, Product match at nearby store for PRODUCT modes and Riyadh city offer for CITY', () => {
  /* four renders with fixture matches (lulu-coupon.json shapes); assert exact English strings; Arabic locale renders Arabic translations */
});
it('shows lower-confidence label for PRODUCT_CATEGORY and distance formatting', () => {
  /* PRODUCT_CATEGORY 0.60 -> lower confidence testid + "820 m away"/"1.2 km away" */
});
it('renders OSM attribution link only when anchor source is OSM', () => {
  /* anchor.source OSM -> link href https://www.openstreetmap.org/copyright text © OpenStreetMap contributors; INTERNAL/CITY -> absent */
});
```

`ResultCard.spec.tsx` additions: category breadcrumb/path labels from categoryPaths, offer-type badges, brand name, match reason, distance, lower-confidence label, OSM attribution when anchor OSM, source credit/license link still present, legacy offer without new fields renders without error.
`OfferDetail.spec.tsx` additions: detail with taxonomy fields + match context renders breadcrumb/badges/brand/MatchReason/distance/OSM attribution; detail with null match renders no reason/attribution; `loadOfferDetail` called with active browse coords/radius when present, without context when no coords.
`browse-core.spec.ts`: pinned keys include every spec §9.5 `mfgBrowse.*` key and parity deep-equals en/ar-ly.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/MatchReason.spec.tsx src/main/webapp/app/modules/browse/components/ResultCard.spec.tsx src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx`
Expected: FAIL — `MatchReason` missing, card/detail missing fields.

- [ ] **Step 3: Implement MatchReason and card/detail presentation**

Implement per Interfaces; add all en + ar-ly JSON keys; use anchor/city localized names; ensure `mfgBrowse` JSON parity test passes.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/MatchReason.spec.tsx src/main/webapp/app/modules/browse/components/ResultCard.spec.tsx src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx src/main/webapp/app/modules/browse/browse-core.spec.ts`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/MatchReason.tsx mfg/src/main/webapp/app/modules/browse/components/ResultCard.tsx mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/MatchReason.spec.tsx mfg/src/main/webapp/app/modules/browse/components/ResultCard.spec.tsx mfg/src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts
git commit -m "feat(mfg-web): show match reasons, taxonomy paths, offer types and OSM attribution"
```

---

## Slice 7 — Home map and presentation

### Task 25: Home map anchors/clustering/attribution and `UserHome` redesign

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferMap.tsx` (anchor-based pins for every matched offer in `nearby`, incl matched `ONLINE`; never pin offers without anchor/branch coords; clustering of same-business anchors; cluster popup up to 3 offers + browse link; OSM attribution overlay)
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferMapLoader.tsx` (only if props need passing; keep lazy-load pattern and `maplibre-gl` out of federation shared config)
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx` (shared `RadiusSlider` max 50 km; keep map default; request preview `limit: 6`; render `nearby` incl matched online on map; below map matched cards and `More offers` section for `online`/`unmatched`; geolocation denial → Riyadh fallback + `LocationFallbackNotice` + retry; remove `OfferViewToggle`/view persistence; no fabricated pins; empty state with radius explanatory text)
- Create: `mfg/src/main/webapp/i18n/en/mfgHome.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgHome.json` (`mfgHome.matchedOffers` = `"Matched offers"`/`"العروض المطابقة"`, `mfgHome.moreOffers` = `"More offers"`/`"عروض أخرى"`, `mfgHome.offlineHint` = `"Offers without a nearby business anchor are listed below the map."`/`"العروض التي ليس لها موقع قريب مدرج أسفل الخريطة."`, `mfgHome.noMatchedTitle` = `"No nearby business matches yet"`/`"لا توجد مطابقات قريبة بعد"`, `mfgHome.noMatchedHint` = `"Try increasing the radius or broadening your filters."`/`"جرّب زيادة النطاق أو توسيع الفلاتر."`, `mfgHome.clusterPopupMore` = `"View all matching offers"`/`"عرض جميع العروض المطابقة"`, `mfgHome.clusterCount` = `"{{count}} offers"`/`"{{count}} عرض"`)
- Modify: `mfg/src/main/webapp/app/modules/browse/browse.scss`, `mfg/src/main/webapp/app/modules/home/home.scss` (attribution overlay, cluster marker, home layout)
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `ar-ly/mfgBrowse.json` (if any shared home keys needed; ensure parity)
- Test: `mfg/src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx` (Modify)
- Test: `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx` (Modify)
- Test: `mfg/src/main/webapp/app/modules/home/home-a11y.spec.tsx`, `mfg/src/main/webapp/app/modules/browse/browse-a11y.spec.tsx` (Modify)

**Interfaces:**

- Consumes: `OfferSummary.match?.anchor`, `anchorType`, `distanceMetres`, `branchLatitude`/`branchLongitude` (legacy branch anchor), `MatchReason`, `ResultCard`, `RadiusSlider`, `LocationFallbackNotice`, `browse-filters`/slice for filter links, existing `OfferMapProps { offers: OfferSummary[]; centre: Coordinates; locale: string; onOpen: (offer: OfferSummary) => void; radiusMetres?: number }`.
- Produces:
  - `OfferMap` anchor rule: `pinOf(offer)` returns `{ latitude, longitude, anchorKey, source, placeId, nameEn, nameAr }` only when offer has `match?.anchor` with finite lat/lon and `match.anchor.type` in `BRANCH|BUSINESS|CITY` (city centroid allowed), OR (legacy/no match) offer has finite `branchLatitude`/`branchLongitude` and is passed in the matched/nearby list; never derives a pin from `cityKey`, merchant, or centre. `anchorKey = anchor.businessPlaceId != null ? "place:" + id : "anchor:" + anchor.type + ":" + round(lat,5) + ":" + round(lon,5)`. Group pins by `anchorKey`; group size 1 → normal marker; > 1 → cluster marker showing count (`data-testid="offer-map-cluster"`), clicking opens popup listing up to 3 offers (`data-testid="offer-map-popup"`, each with `MatchReason`/title and open action) plus `View all matching offers` link to browse route with filter (`brandKeys` when all clustered offers share a non-blank brandKey, else `merchantIds` when shared merchant slug maps, else plain browse route; use existing mount-aware path pattern) (`data-testid="cluster-browse-link"`). Popup still accessible dialog (`role="dialog"`, Escape closes, focus close button as existing). OSM attribution overlay `<a href="https://www.openstreetmap.org/copyright" ...>{translate('mfgBrowse.attribution.osm')}</a>` shown whenever any rendered pin `source === 'OSM'` (`data-testid="osm-attribution"`).
  - `UserHome`:
    - Map is always shown as the default view; no `OfferViewToggle`.
    - `RadiusSlider valueKm={radiusKm} maxKm={50}` (shared 1–50 bounds, default 10).
    - On mount geolocation success → coords + fetch; denial/unavailable → `setFallbackLocation()` equivalent local state: Riyadh centre (`CITY_CENTRES[DEFAULT_CITY]`) + `LocationFallbackNotice` with retry; fetch preview regardless (no blocking "location needed" state).
    - Fetch `fetchNearby({ lat, lon, radius: radiusKmToMetres(radiusKm), limit: PREVIEW_LIMIT /* 6 */, ...filters })`.
    - `OfferMap offers={nearbyOffers}` (every nearby offer, including matched ONLINE with anchor); matched cards below map (`matchedOffers` heading) using `ResultCard` for `nearbyOffers`; `More offers` section below using `ResultCard` for `[...onlineOffers, ...unmatchedOffers]`; unmatched/online never passed to `OfferMap`.
    - Empty: if no `nearbyOffers`, show map with radius circle and explanatory empty state (`mfgHome.noMatchedTitle` / `noMatchedHint` / existing widen hint), no fabricated pins; if there are online/unmatched offers they appear under `More offers`.
- Decisions recorded: home map pins only `nearby` offers with real anchors (matched `ONLINE` included via their anchor); city-centre anchors only exist for explicit city-restricted offers (never fabricated for the map itself); e2e/API tests own precise restriction outcomes, UI tests pin anchor/no-pin rendering.

- [ ] **Step 1: Write failing tests**

`OfferMap.spec.tsx` (keep existing geolocation/radius/style tests, update pin tests):

```tsx
it('pins matched online offers at their business anchor and never pins unmatched or anchorless offers', () => {
  /* offers: matched ONLINE offer with match.anchor BUSINESS lat/lon -> one marker at anchor; unmatched ONLINE without anchor -> no marker; IN_STORE branchless no anchor -> no marker; legacy branch offer with branchLatitude/Longitude -> marker at branch */
});
it('clusters overlapping business anchors into a count marker with popup up to three offers and browse link', () => {
  /* three offers same anchor.businessPlaceId -> one cluster marker "3"; click -> popup shows 3 cards/titles (max 3 of 4), cluster-browse-link href contains brandKeys=lulu when shared brandKey; four offers -> popup shows exactly 3 */
});
it('shows OSM attribution only when an OSM anchor is rendered and links to the copyright page', () => {
  /* anchor source OSM -> osm-attribution link href https://www.openstreetmap.org/copyright; all INTERNAL -> absent */
});
```

`UserHome.spec.tsx`:

```tsx
it('keeps the map as the only home view with a 1-50 km radius slider, 10 km default and preview limit 6', async () => {
  /* geolocation granted -> fetchNearby call includes radius 10000 and limit 6; slider max 50; no OfferViewToggle/map-card toggle; change slider to 50 -> radius 50000 and limit 6 */
});
it('renders nearby matched offers (including matched online) on the map and cards below, and online/unmatched only under More offers', async () => {
  /* response with nearby including matched ONLINE anchor offer, online unmatched, unmatched non-online -> OfferMap receives only nearby list; matched cards below map; More offers lists online+unmatched; map receives no unmatched/online-only offers */
});
it('falls back to Riyadh with the approximate notice when geolocation is denied and retries on demand', async () => {
  /* geolocation error -> fetchNearby called with Riyadh coords; LocationFallbackNotice visible; click Use my location -> geolocation called again -> success updates coords and clears notice */
});
it('shows an explanatory empty map state without fabricated pins when no business matches exist', async () => {
  /* response nearby [] online [x] -> map rendered with radius circle, no markers, noMatchedTitle text; More offers shows x */
});
it('resolves every mfgHome and mfgBrowse key in both en and ar-ly locales', async () => {
  /* resolve all keys used, including new mfgHome.json keys */
});
```

`browse-a11y.spec.tsx`/`home-a11y.spec.tsx` updates: new controls have labels/roles; live region; drawer dialog; charts table; OSM attribution link accessible; Arabic RTL renders.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx src/main/webapp/app/modules/home/components/UserHome.spec.tsx`
Expected: FAIL — old pin rule/toggle/city expectations and missing anchor/cluster/attribution logic.

- [ ] **Step 3: Implement anchor pins, clustering, attribution, UserHome layout, i18n**

Implement per Interfaces; create `mfgHome.json` in both locales with identical keys; remove old home "location needed" blocking state and view persistence; ensure `ResultCard` handles home offers; `OfferMap` never imports new deps; `maplibre-gl` remains dynamically imported/lazy (no federation shared entry).

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx src/main/webapp/app/modules/home/components/UserHome.spec.tsx src/main/webapp/app/modules/home/home-a11y.spec.tsx src/main/webapp/app/modules/browse/browse-a11y.spec.tsx src/main/webapp/app/modules/browse/browse-core.spec.ts`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/OfferMap.tsx mfg/src/main/webapp/app/modules/browse/components/OfferMapLoader.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.tsx mfg/src/main/webapp/i18n/en/mfgHome.json mfg/src/main/webapp/i18n/ar-ly/mfgHome.json mfg/src/main/webapp/app/modules/browse/browse.scss mfg/src/main/webapp/app/modules/home/home.scss mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx mfg/src/main/webapp/app/modules/home/home-a11y.spec.tsx mfg/src/main/webapp/app/modules/browse/browse-a11y.spec.tsx
git commit -m "feat(mfg-web): anchor home map pins, cluster businesses and show broader offers below"
```

---

## Slice 8 — Backfill, rollout, and verification

### Task 26: Backfill/recompute service, lifecycle hook, dev/prod rollout config, and metrics check

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/BackfillOffer.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferBackfillRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferBackfillService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java` (inject `OfferBackfillService`; call `backfill.recomputeAll()` after reconciliation in `runLocked`, error-logged so a backfill error never blocks the lifecycle pass or lock release)
- Modify: `mfg/src/main/resources/config/application-dev.yml` and `mfg/src/main/resources/config/application-prod.yml` (flags and Overpass kill switch exact below)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferBackfillServiceIT.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/ProfileRolloutConfigTest.java` (Create)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java` (Modify)

**Interfaces:**

- Consumes: `OfferTaxonomyService.recompute/clear`, `OfferMatchTermService.refresh`, `OfferDedupeKeyV2.compute(OfferDedupeKeyV2.Inputs)`, `TaxonomyInput`, `MatchDerivationInput`, `MfgFeatureProperties`, `BrandRepository`/`BrandReferenceImportService`, `OfferLifecycleService` constructor/mocks, `OfferLifecycleScheduler` cron `0 0 * * * *`.
- Produces:
  - `public record BackfillOffer(Long id, Long merchantId, String sourceId, String offerKey, OfferCategory category, OfferChannel channel, String titleEn, String titleAr, String summaryEn, String summaryAr, OfferBenefitType benefitType, BigDecimal benefitValue, String promoCode, EligibilityKind eligibilityKind, String countryCode, String marketScope, String cityKey, LocalDate validFrom, LocalDate validTo, String daysOfWeek, LocalTime startTime, LocalTime endTime, String cardFingerprint, boolean hasCardProduct, boolean hasProgramme, String merchantSlug, String merchantNameEn, String merchantNameAr, String merchantWebsite, Integer taxonomyVersion, String dedupeKeyV2) {}`
  - `OfferBackfillRepository` (`@Repository`): `public Flux<BackfillOffer> findNextBatch(long afterId, int batchSize)` — selects offers ordered by id with `id > :afterId AND (dedupe_key_v2 IS NULL OR taxonomy_version IS NULL OR taxonomy_version < :currentVersion OR EXISTS (SELECT 1 FROM offer_brand ob WHERE ob.offer_id = offer.id) = false)`? Recompute predicate: select rows where `dedupe_key_v2 IS NULL OR taxonomy_version IS NULL OR taxonomy_version < :taxonomyVersion` (when taxonomy flag off still update dedupe_key_v2); load eligibility rules + windows per offer (second query or lateral aggregation) to build `cardFingerprint` (sorted eligible card keys/issuers/networks/types from `eligibility_rule`) and `validFrom`/`validTo`/`daysOfWeek`/`startTime`/`endTime` from `offer_window` min/max; `public Mono<Void> updateDedupeKeyV2(Long offerId, String dedupeKeyV2)`.
  - `OfferBackfillService` (`@Service`): constructor `(OfferBackfillRepository repository, OfferTaxonomyService taxonomy, OfferMatchTermService matchTerms, MfgFeatureProperties features)`; `public static final int BATCH_SIZE = 500`; `public Mono<BackfillReport> recomputeAll(int batchSize)` (loops `findNextBatch(afterId, batchSize)` until empty, advances `afterId` to last id scanned; for each offer: compute `dedupeKeyV2` when null/different via `OfferDedupeKeyV2.compute(inputs)` and update; when `features.taxonomyEnabled()` and stale/null `taxonomyVersion` recompute taxonomy with `TaxonomyInput` + `derivedBy="BACKFILL"` (input `hasCardProduct`/`hasProgramme` from `BackfillOffer`); call `matchTerms.refresh(offerId, merchantId, matchInput)` when `features.nearbyBusinessMatchingEnabled()` or rows missing? Contract: always refresh match derivation during backfill (same data semantics as Task 14); returns counts); `public Mono<BackfillReport> recomputeAll()` delegates to `recomputeAll(BATCH_SIZE)`. `public record BackfillReport(int offersScanned, int dedupeUpdated, int taxonomyUpdated, int matchTermsUpdated) {}`
  - `application-dev.yml`:
    ```yaml
    mfg:
      features:
        taxonomy:
          enabled: true
        nearby-business-matching:
          enabled: true
        insights:
          enabled: true
      nearby:
        overpass:
          enabled: ${MFG_NEARBY_OVERPASS_ENABLED:true}
    ```
    `application-prod.yml`: same three flags `true`; `nearby.overpass.enabled: ${MFG_NEARBY_OVERPASS_ENABLED:false}` (production Overpass remains opt-in until owner ODbL acceptance).
  - Metrics audit (all registered by owning tasks, no new names here — verified in test name list): `mfg_feed_redirects_total{source,status}` (Task 2), `mfg_offers_servable_total`, `mfg_offers_freshness_excluded_total{source}`, `mfg_offer_search_source_distribution{source}`, `mfg_offer_match_total{method}`, `mfg_offer_unmatched_total{channel}` (Task 16), `mfg_overpass_cache_hit_total`, `mfg_overpass_cache_miss_total`, `mfg_overpass_request_duration_seconds`, `mfg_overpass_circuit_state` (Task 13), `mfg_offer_insights_duration_seconds` (Task 18). Decision recorded: Micrometer base names omit `_total`/`_seconds` and Prometheus export renders the spec names.

- [ ] **Step 1: Write failing tests**

`OfferBackfillServiceIT` (`@IntegrationTest @TestPropertySource(properties = {"mfg.features.taxonomy.enabled=true", "mfg.features.nearby-business-matching.enabled=true"})`):

```java
@Test void recomputes_stale_rows_in_batches_of_configured_size_and_is_idempotent() { /* seed 5 offers with taxonomy_version NULL, dedupe_key_v2 NULL, no taxonomy/match rows; run recomputeAll(2) -> batches read 2,2,1; report offersScanned 5, dedupeUpdated 5, taxonomyUpdated 5, matchTermsUpdated 5; second call scans 0 rows (dedupeUpdated 0) */ }
@Test void recomputes_only_stale_taxonomy_versions_and_sets_backfill_derived_by() { /* offer taxonomy_version 1 vs 0/NULL -> version 0 recomputed with derived_by BACKFILL and version set 1; version 1 skipped by taxonomy but dedupe kept if null */ }
@Test void recomputes_dedupe_key_v2_distinguishing_titles_windows_and_promos_from_stored_rules_and_windows() { /* existing rows with different window/rule fingerprint -> different dedupe_key_v2 persisted */ }
```

`ProfileRolloutConfigTest` (reads YAML resources via `YamlPropertySourceLoader` / simple parser):

```java
@Test void base_application_keeps_all_feature_flags_false_and_overpass_disabled_with_spec_defaults() { /* mfg.features.*.enabled false; mfg.nearby.overpass.enabled false; url https://overpass-api.de/api/interpreter; cache-ttl-hours 24; stale-retention-days 7; timeout-millis 4000; min-request-interval-millis 2000; max-requests-per-hour 120; city-fallback-radius-metres 15000 */ }
@Test void dev_and_prod_enable_taxonomy_matching_and_insights_and_wire_overpass_kill_switch() { /* dev/prod flags true; dev overpass enabled default true with env placeholder MFG_NEARBY_OVERPASS_ENABLED; prod overpass enabled default false with env placeholder */ }
```

`OfferLifecycleServiceTest` add:

```java
@Test void backfill_runs_after_reconciliation_and_a_backfill_error_does_not_fail_the_pass() { /* verify invocation order reconcile then backfill; backfill error logged, run completes and releases lock */ }
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.config.ProfileRolloutConfigTest" --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.lifecycle.OfferBackfillServiceIT"`
Expected: FAIL — backfill classes missing, YAML flags missing.

- [ ] **Step 3: Implement backfill repository/service, lifecycle hook, profile config**

Implement per Interfaces; update `OfferLifecycleService` constructor + `OfferLifecycleServiceTest` mocks; add YAML profile blocks; ensure base `application.yml` already has flags false (Task 3). Verify existing `application-dev.yml`/`-prod.yml` `mfg.sources` preserved unchanged.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run backend:unit:test --workspace mfg -- --tests "com.okta.developer.mfg.config.ProfileRolloutConfigTest" --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceTest" --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleMetricsTest"` and `npm run backend:integration:test --workspace mfg -- --tests "com.okta.developer.mfg.service.lifecycle.OfferBackfillServiceIT" --tests "com.okta.developer.mfg.service.lifecycle.OfferLifecycleServiceIT"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/BackfillOffer.java mfg/src/main/java/com/okta/developer/mfg/repository/OfferBackfillRepository.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferBackfillService.java mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java mfg/src/main/resources/config/application-dev.yml mfg/src/main/resources/config/application-prod.yml mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferBackfillServiceIT.java mfg/src/test/java/com/okta/developer/mfg/config/ProfileRolloutConfigTest.java mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java
git commit -m "feat(mfg): backfill stale offer derivations and enable rollout flags"
```

---

### Task 27: Cypress e2e updates, a11y/locale parity, and final verification

**Files:**

- Modify: `mfg/src/test/javascript/cypress/e2e/browse.cy.ts` (cards-only browse: remove map toggle/city picker/view-persistence specs; assert radius slider `Within 10 km`, count `Showing ... of ...`, facets, insights, load more, location fallback; update selectors/testids)
- Modify: `mfg/src/test/javascript/cypress/e2e/browse-arabic.cy.ts` (Arabic RTL layout, new keys, no English-only leaks)
- Create: `mfg/src/test/javascript/cypress/e2e/offer-matching.cy.ts`
- Create fixtures: `mfg/src/test/javascript/cypress/fixtures/nearby-matched.json` (nearby with Lulu match anchor + OSM source, online, unmatched, facets, applied, total/returned/hasMore/nextOffset), `nearby-restricted.json` (explicit-branch/city fixtures), `nearby-page2.json`, `taxonomy.json`, `insights.json`, `offer-detail-matched.json`
- Test: `mfg/src/main/webapp/app/modules/browse/browse-a11y.spec.tsx`, `mfg/src/main/webapp/app/modules/home/home-a11y.spec.tsx` (Modify — final a11y assertions, English + Arabic)
- Test: `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts` (Verify all pinned i18n keys + `mfg-offerTaxonomy`, `mfgHome` parity included)
- Test: `mfg/src/test/javascript/cypress/e2e/offer-matching.cy.ts` (Create)

**Interfaces:**

- Consumes: all prior tasks' UI test ids and API response shapes; existing Cypress support (`cypress.config.ts`, `browsePath` mount-prefix pattern `/mfg/browse` vs standalone `/browse`, `baseUrl`); existing backend server awaited by `pree2e:headless` (`ci:server:await`).
- Produces: Cypress specs never call Overpass or live feeds; every `/services/mfg/api/offers/nearby*`, `/services/mfg/api/public/offers/taxonomy`, `/services/mfg/api/offers/insights`, `/services/mfg/api/public/offers/*` request is either served by intercepted fixture or the seeded backend without any external feed/Overpass request (add `cy.intercept` assertions that no request URL matches `overpass` or `https?://(?!127\\.0\\.0\\.1|localhost)` external feed hosts; map tiles remain stubbed as in `browse.cy.ts`).
- Scenario mapping (spec §12.4):
  1. `lulu_coupon_appears_in_browse_and_home_map_when_lulu_business_is_inside_radius` — intercept nearby with `nearby-matched.json` (Lulu coupon matched BRAND anchor BUSINESS OSM, distance 820) for browse; assert card shows `Nearby LuLu` or `LuLu brand match`/category breadcrumb/offer badge/OSM attribution; on home map stub same response and assert pin + attribution.
  2. `explicit_branch_or_city_offer_disappears_outside_its_restriction` — intercept first nearby request (inside radius) returning `nearby-restricted.json` including explicit-branch offer in `nearby`, then after changing radius (e.g. to 50 km via slider) intercept next request returning a response without that offer; assert offer visible then gone and no unmatched/online duplicate; also assert an explicit-city offer only appears in the inside response.
  3. `browse_is_cards_only_with_radius_count_facets_and_graphs` — no map toggle/city selector, `Within 10 km`, `Showing ... of ... offers`, facet checkboxes (parent selection expands and sends `category=` comma list), load more appends page 2, insights charts visible with numeric labels and accessible table.
  4. `home_map_shows_grocery_dining_card_coupon_and_membership_matches` — nearby fixture contains 5 matched offers (grocery, dining, card, coupon, membership offer types) with anchors; assert 5 markers/cluster counts and matched cards below; online/unmatched only in `More offers`, never pinned.
  5. `location_denial_shows_fallback_notice_and_retries` — geolocation denied; assert `Approximate area` fallback notice visible with retry; click retry (still denied) keeps notice; no city list.
- a11y specs: browse (`browse-a11y.spec.tsx`) asserts ARIA live count, labelled slider (min/max/step), labelled facet checkboxes with disabled zero-count state, accessible mobile drawer dialog with Escape/focus, insights accessible table, OSM attribution link, Arabic RTL (`dir="rtl"`) rendering; home (`home-a11y.spec.tsx`) asserts map fallback notice, slider label, matched/More sections headings, cluster popup dialog.
- Final verification steps (run in this order, all expected PASS):
  1. `npm run backend:unit:test --workspace mfg` — expected PASS (all unit suites).
  2. `npm run backend:integration:test --workspace mfg` — expected PASS (Docker/Testcontainers PostGIS; all `*IT` suites including new matching/facet/insights/backfill ITs).
  3. `npm run webapp:test --workspace mfg` — expected PASS (all Vitest specs; en/ar-ly parity).
  4. `npm run e2e:headless --workspace mfg` — expected PASS (Cypress headless; requires the app/stack awaited by the existing script; no Overpass/live network).
  5. `git diff --check` — expected no output (whitespace clean); confirm `mfg/src/main/resources/seed/` unchanged (SeedDriftGuardTest included in unit run) and `reactive-mf.jdl`/`mfg/mfg.jdl` unchanged.

- [ ] **Step 1: Write failing tests / update specs**

Create the Cypress fixtures and `offer-matching.cy.ts`; update `browse.cy.ts`/`browse-arabic.cy.ts` to the new UI contract; add final a11y assertions to the two a11y specs; add `mfgHome.json`/`mfgBrowse.json` parity checks (extend `browse-core.spec.ts` or add `home-i18n` assertions in `UserHome.spec.tsx` key-resolution test).

- [ ] **Step 2: Run targeted frontend specs to verify they fail before fixes**

Run: `npm run webapp:test --workspace mfg -- src/main/webapp/app/modules/browse/browse-a11y.spec.tsx src/main/webapp/app/modules/home/home-a11y.spec.tsx src/main/webapp/app/modules/browse/browse-core.spec.ts`
Expected: FAIL until remaining keys/selectors/a11y attributes are aligned.

- [ ] **Step 3: Fix UI/i18n/selectors to satisfy the updated tests**

Adjust components/keys/aria labels so all updated specs pass; keep every new string in both `en` and `ar-ly`.

- [ ] **Step 4: Run final verification commands**

Run in order:

```bash
npm run backend:unit:test --workspace mfg
npm run backend:integration:test --workspace mfg
npm run webapp:test --workspace mfg
npm run e2e:headless --workspace mfg
git diff --check
```

Expected: PASS for all four test commands; `git diff --check` silent. If any Cypress spec is environment-bound and cannot start the stack, report the exact command output rather than claiming pass.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/test/javascript/cypress/e2e/browse.cy.ts mfg/src/test/javascript/cypress/e2e/browse-arabic.cy.ts mfg/src/test/javascript/cypress/e2e/offer-matching.cy.ts mfg/src/test/javascript/cypress/fixtures/nearby-matched.json mfg/src/test/javascript/cypress/fixtures/nearby-restricted.json mfg/src/test/javascript/cypress/fixtures/nearby-page2.json mfg/src/test/javascript/cypress/fixtures/taxonomy.json mfg/src/test/javascript/cypress/fixtures/insights.json mfg/src/test/javascript/cypress/fixtures/offer-detail-matched.json mfg/src/main/webapp/app/modules/browse/browse-a11y.spec.tsx mfg/src/main/webapp/app/modules/home/home-a11y.spec.tsx mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx
git commit -m "test(mfg-web): cover matching, browse redesign, home map and a11y with cypress and vitest"
```

---

## Self-Review Notes (post-writing check)

- **Spec coverage:** §6.1–6.7 (Tasks 1–4, 16), §7.1–7.9 (Tasks 9–13, 15–16), §8.1–8.5 (Tasks 1, 5, 9), §9.1–9.5 (Tasks 5–8, 14, 22, 24), §10.1–10.4 (Tasks 4, 7, 8, 16–18), §11.1–11.7 (Tasks 19–25), §12.1–12.5 (tests in every task, e2e Task 27), §13 acceptance mapping covered by named tests, §14 rollout/backfill (Tasks 10, 26), §15 config/metrics (Tasks 2, 3, 13, 16, 18, 26).
- **Known data gaps carried into plan content:** `mfg/src/main/resources/reference/city-boundaries.geojson` bundled loader + fixture + 15 km fallback (Task 10); `reference/brands.csv`/`brand_aliases.csv` starter seed including `lulu`/`لولو` and top KSA/GCC brands (Task 10); real OSM boundary geometry expansion and top-50 brand expansion remain data curation with the documented fallback.
- **Type consistency check:** `OfferSummary`/`OfferDetail`/`NearbySearchResponse`/`NearbyQuery` component names are fixed in Tasks 1, 3, 4 and reused unchanged in Tasks 7, 16, 17; `TaxonomyTerm`/`TaxonomyAssignment`/`OfferTaxonomyView` fixed in Task 5 and reused in Tasks 6–8, 18; `BusinessPlace`/`OfferMatchProfile`/`OfferMatch`/`MatchAnchor` fixed in Tasks 9/15 and reused in Tasks 13–17/24–25; error key `taxonomy_disabled` pinned in Tasks 7 and 22.
- **Review Focus tests present:** redirect SSRF/loop/scheme/size (Task 2 `FeedRedirectPolicyTest`/`WebFeedClientTest`); malformed Overpass records (Task 12 `OverpassResponseParserTest`); Overpass outage/429/504/degradation (Task 13 `OverpassPlaceServiceIT`, Task 15 `OfferMatchServiceTest`); single-flight concurrent lookup (Task 13 `OverpassPlaceServiceIT`); unmatched never pinned (Task 16 `OfferNearbyMatchIT`, Task 25 `OfferMap.spec.tsx`); zero-count taxonomy terms/own-dimension facets/flag error key (Task 7 `OfferTaxonomyFacetIT`/`OfferTaxonomyFlagOffIT`, Task 22 `FacetGroup.spec.tsx`/`FacetFilterPanel.spec.tsx`).
