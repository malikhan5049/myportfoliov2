# MFG Real Live Offers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fetch real, live Saudi/Gulf offers from verified keyless public sources, serve them geo-relevantly to anonymous and signed-in users, and display promo code/attribution/vertical details in the MFG browse UI.

**Architecture:** Extend the existing Spring WebFlux offer lifecycle backbone: per-source identity and withdrawal, config-driven `SourceAdapter` implementations fetched by WebClient inside the existing hourly `OfferLifecycleScheduler`, market/city metadata in Postgres, serving-time country/city-scope filters plus dedupe ranking, and React browse/detail updates.

**Tech Stack:** Java 21 / Spring WebFlux / Reactor Netty WebClient / R2DBC + PostgreSQL/PostGIS / Liquibase / Jackson / React + Vite + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md`

## Global Constraints

- Offers enter the database only through `OfferImportService`; no other insert path or Liquibase fixture.
- No new `@Scheduled` method — extend `OfferLifecycleService`/the existing scheduler.
- Never edit `mfg.jdl` or regenerate entities. Liquibase changelogs are date-prefixed and registered in `master.xml`.
- SQL/query contracts stay in `repository/` (`TechnicalStructureTest`).
- Timestamps are naive UTC; SQL predicates use `now() AT TIME ZONE 'UTC'`.
- `source_url` and `last_verified_at` are mandatory for every servable offer; CORE serving keeps the 7-day freshness TTL and expiry filter.
- Keep the 23-row `mfg/src/main/resources/seed/cities.csv` and seed CSV copies byte-identical (`SeedDriftGuardTest`).
- CSV compatibility: existing 43 CSV columns remain required/valid; the six new draft columns are optional when present.
- No secrets in repo; keyless feeds only in this slice; tests never call live internet.
- i18n keys must exist in both `en` and `ar-ly`; no hardcoded UI strings.
- `/api/offers/nearby` and `/api/public/**` remain anonymous; `/api/admin/**` and generated entity endpoints remain admin-only.
- Work only in the worktree `V:\Dev\Projects\myportfoliov2.worktrees\mfg-real-live-offers` on `feat/mfg-real-live-offers`; commit after each task.

## Review Focus

- A source that returns HTTP 500/empty/rejected-only rows must not withdraw its previous offers or block other sources and reconciliation.
- Old seed/file-drop CSV imports (no new columns) must still import with currency `SAR`, market `GLOBAL`, and behave as before for existing tests.
- A user outside GCC bounding boxes must not see country-specific online offers; a Dubai user must see `AE`/`GCC` offers but not `SA`-only online offers.
- City-scoped flyer offers must appear only within radius of the matching city's registry centroid, never as a fake nationwide branch; ambiguous multi-city RSS items must be rejected.
- Cross-source duplicates (same promo code/merchant) must not show twice; a withdrawn winner must reveal the next source.

---

### Task 1: Schema, entity fields, enums and backward-compatible OfferDraft

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261229090000_added_offer_source_market_columns.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/SourceTier.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/OfferCategory.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/OfferBenefitType.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDraft.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`
- Modify: `mfg/src/main/webapp/app/shared/model/enumerations/offer-category.model.ts`
- Modify: `mfg/src/main/webapp/i18n/en/mfg-offerCategory.json`, `mfg/src/main/webapp/i18n/ar-ly/mfg-offerCategory.json`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java` (keep passing + add optional-column test)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferSchemaColumnsIT.java` (new schema assertion)

**Interfaces:**

- `OfferDraft` appends components: `String currency, String countryCode, String marketScope, String promoCode, OfferBenefitType benefitType, BigDecimal benefitValue`; keep a 43-arg overloaded constructor delegating `null` for the new fields.
- `OfferBenefitType` values: `PERCENT, FIXED_AMOUNT, BOGO, FREE_ITEM, FREE_DELIVERY, CASHBACK, POINTS, BUNDLE, UPGRADE, TRIAL, PROMO_PRICE, OTHER`.
- `SourceTier` adds `PUBLIC_FEED`.
- `OfferCategory` becomes `DINING, ENTERTAINMENT, SHOPPING, GROCERY, TRAVEL, AUTOMOTIVE, TELECOM, EDUCATION, FINANCE, HEALTH, BEAUTY, HOME, FAMILY, SERVICES, OTHER`.
- Liquibase columns on `offer`: `source_id varchar(64)`, `source_name varchar(255)`, `source_license varchar(64)`, `source_attribution_url varchar(1024)`, `source_priority integer DEFAULT 100 NOT NULL`, `country_code char(2)`, `market_scope varchar(16) DEFAULT 'GLOBAL' NOT NULL`, `city_key varchar(64)`, `promo_code varchar(128)`, `benefit_type varchar(32)`, `benefit_value numeric(12,2)`, `dedupe_key char(64)`. Backfill `source_id = CASE WHEN source_tier='SEED' THEN 'SEED' ELSE 'LEGACY_'||source_tier END`, then set NOT NULL. Replace unique index `ux_offer__source_tier_offer_key` with `ux_offer__source_id_offer_key(source_id, offer_key)`. Add indexes `idx_offer__market_channel_status(market_scope, country_code, status, channel)`, `idx_offer__city_key_status(city_key, status)`, `idx_offer__dedupe_key(dedupe_key)`.

- [ ] **Step 1:** Write `OfferSchemaColumnsIT` asserting the new columns/indexes exist and old unique index is gone after Liquibase migration.
- [ ] **Step 2:** Run `npm run backend:integration:test --workspace mfg -- --tests "*OfferSchemaColumnsIT"` and verify it fails.
- [ ] **Step 3:** Add changelog + master include, enum values/`OfferBenefitType`, Offer fields, i18n/model category values, and optional OfferDraft columns in `CsvOfferSourceAdapter` (required columns = legacy 43; parse optional if header contains them).
- [ ] **Step 4:** Add `CsvOfferSourceAdapterTest` case that reads an optional-column CSV and asserts `currency`, `countryCode`, `marketScope`, `promoCode`, `benefitType`, `benefitValue` are parsed; rerun adapter test + schema IT.
- [ ] **Step 5:** Commit `feat(mfg): add source/market schema and offer verticals`.

### Task 2: Source identity and source-scoped import/withdrawal

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceDescriptor.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceAdapter.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDedupeKey.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferLifecycleRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferIngestionService.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/WithdrawalScopeIT.java` (update to source scope)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java` (add source identity/dedupe/currency cases)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferDedupeKeyTest.java`

**Interfaces:**

- `record SourceDescriptor(String sourceId, String displayName, String license, URI attributionUrl, int priority)` with helper `SourceDescriptor.seed()`/`fileDropCsv()` as needed.
- `SourceAdapter` adds `SourceDescriptor descriptor();` (default returns `new SourceDescriptor("LEGACY_SOURCE","Legacy source",null,null,100)` so existing test lambdas compile).
- `CsvOfferSourceAdapter` adds constructors accepting `sourceId` (existing constructors default to a sensible id: classpath/seed caller explicit; `FILE_DROP_CSV` for file-drop); existing call sites updated to pass correct id where needed.
- `OfferImportService` uses `adapter.descriptor()`: duplicate identity `sourceId + "|" + offerKey`; upsert lookup `SELECT id FROM offer WHERE source_id=:sourceId AND offer_key=:key`; withdrawal calls `lifecycle.markWithdrawnMissing(sourceId, seenKeys, now)`; persists descriptor metadata/priority, draft currency/country/marketScope/promo/benefit, `city_key` via `CityRegistry` lookup when draft city valid, computed `dedupe_key`.
- `OfferLifecycleRepository.markWithdrawnMissing(String sourceId, Set<String> presentKeys, Instant now)` SQL filters `source_id = :sourceId`.
- `OfferIngestionService.ingest(SourceAdapter adapter)` overload uses `adapter.descriptor().sourceId()`; existing `(adapter, sourceName)` retained.

- [ ] **Step 1:** Add `OfferDedupeKeyTest` (stable hash: same merchant/code/country/benefit equals; different code/title differs; null/insufficient returns null) and source-scope assertions in `WithdrawalScopeIT` (two sources same `PUBLIC_FEED` tier, A missing withdraws only A; B untouched).
- [ ] **Step 2:** Run those tests and verify failure.
- [ ] **Step 3:** Implement `SourceDescriptor`, adapter contract update, `OfferDedupeKey`, importer/repository/service changes and source-id call sites. Update `WithdrawalScopeIT` for per-source semantics.
- [ ] **Step 4:** Run targeted unit + integration tests (`CsvOfferSourceAdapterTest`, `OfferDedupeKeyTest`, `OfferImportServiceIT`, `WithdrawalScopeIT`, `ImportContractIT`, `OfferLifecycleServiceTest`, `OfferIngestionServiceIT`) and fix regressions.
- [ ] **Step 5:** Commit `feat(mfg): scope offer identity and withdrawal per source`.

### Task 3: Config-driven adapter framework, WebClient fetcher and lifecycle multi-source loop

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/config/OfferSourcesProperties.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/FeedHttpClient.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/WebFeedClient.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/SourceAdapterFactory.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleService.java`
- Modify: `mfg/src/main/resources/config/application.yml` (source defaults disabled; add properties docs/comments)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/live/WebFeedClientTest.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleServiceTest.java` (stub factory + isolation test)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/OfferSourcesPropertiesTest.java`

**Interfaces:**

- `@ConfigurationProperties(prefix="mfg")` `OfferSourcesProperties` holds `Map<String, SourceConfig> sources` with keys `couponsradar`, `ksavoucherbank`, `ksavouchercodes`, `sauditawfeer`, `couponkhassm`, `oroodtoday`, `saudioffers`, `saudicaroffers`; `SourceConfig{type, enabled=false, url, timeout=PT10S, maxBytes, minInterval=PT0S, priority, markets, license, attributionUrl}`.
- `FeedHttpClient.getText(String url, Duration timeout, int maxBytes) : Mono<String>`; `WebFeedClient` uses WebClient/Reactor Netty with default User-Agent `mfg-offer-fetcher/1.0 (+https://myportfoliov2.local)`, validates HTTP 2xx, enforces max bytes (default 5 MiB JSON / 2 MiB RSS), timeout.
- `SourceAdapterFactory.enabledAdapters() : List<SourceAdapter>` constructs adapters by `type` from config (unknown type logged + skipped); returns empty when no config/disabled.
- `OfferLifecycleService` constructor gains `SourceAdapterFactory` (or `List<SourceAdapter>` provider) param; `runOnce` keeps advisory lock, runs file-drop CSV first, then each configured adapter sequentially in isolated `onErrorResume`/try-catch, records ingestion metrics per outcome, then reconciliation once. Existing file-drop marker behavior unchanged. `OfferLifecycleServiceTest` updated to pass a stub returning empty list; add test that a failing configured adapter still lets the next adapter run and reconciliation happen.

- [ ] **Step 1:** Write failing tests: `OfferSourcesPropertiesTest` binds YAML sample; `WebFeedClientTest` starts a local JDK `HttpServer` and asserts User-Agent, 2xx body, oversized body rejected, non-2xx error; lifecycle test with stub adapters (one throws, one succeeds) asserts isolation + reconciliation + file-drop still works.
- [ ] **Step 2:** Run unit tests and verify failure.
- [ ] **Step 3:** Implement properties, HTTP client, factory (with placeholder/no adapters yet if needed), lifecycle loop, application.yml defaults.
- [ ] **Step 4:** Run targeted unit tests (`WebFeedClientTest`, `OfferSourcesPropertiesTest`, `OfferLifecycleServiceTest`, existing lifecycle/ingestion tests) and fix.
- [ ] **Step 5:** Commit `feat(mfg): add configured offer source framework and lifecycle loop`.

### Task 4: Structured source adapters (Coupons Radar, KSA Voucher, Saudi Tawfeer, CouponKhassm)

**Files:**

- Create helpers: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/OfferSourceSupport.java` (stable keys, sanitization, category keywords, eligibility text), `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/JsonFeeds.java` (Jackson helper).
- Create adapters in `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/`:
  `CouponsRadarAdapter`, `KsaVoucherBankAdapter`, `KsaVoucherCodesAdapter`, `SaudiTawfeerAdapter`, `CouponKhassmAdapter`.
- Register all five types in `SourceAdapterFactory` + default config entries/descriptors.
- Create fixtures `mfg/src/test/resources/fixtures/offers/<source>.json` (small trimmed real-shape fixtures covering GCC countries, Arabic/English, expired, malformed, missing URL).
- Test: `.../live/CouponsRadarAdapterTest.java`, `KsaVoucherBankAdapterTest.java`, `KsaVoucherCodesAdapterTest.java`, `SaudiTawfeerAdapterTest.java`, `CouponKhassmAdapterTest.java`.

**Interfaces:**

- Each adapter implements `SourceAdapter` with constructor `(SourceConfig config, FeedHttpClient http, ObjectMapper mapper)` (CouponKhassm same); descriptor source ids `COUPONS_RADAR`, `KSA_VOUCHER_BANK`, `KSA_VOUCHER_CODES`, `SAUDI_TAWFEER`, `COUPONKHASSM`; default priorities 40 (Coupons Radar), 20 (KSA Voucher bank/codes), 30 (Saudi Tawfeer), 35 (CouponKhassm).
- All map to `SourceRow.Valid`/`SourceRow.Rejected` with `sourceTier=PUBLIC_FEED`, `datasetTier=CORE` when actionable & specific URL else warnings/BACKGROUND per design; keep only GCC markets (`SA,AE,KW,QA,BH,OM`); reject expired rows (`validTo < today`) as rejected rows or omit (spec says rejected; use `Rejected` with reason `EXPIRED`).
- Field mappings per design §7.5 (Coupons Radar country→`countryCode`/COUNTRY; KSA Voucher bank `eligibilityKind=CARD` text; KSA Voucher codes; Saudi Tawfeer; CouponKhassm per market with dataset URL). Use `SOURCE_URL` policy structural constraints.
- `SourceAdapterFactory` builds these five adapters when enabled.

- [ ] **Step 1:** Write per-adapter tests with fixture HTML/JSON: assert key fields (`sourceId`, `offerKey` stable), `promoCode`, `benefitType`, `benefitValue`, `countryCode`, `marketScope`, `lastVerifiedAt`, `validTo`, category, CORE/BACKGROUND/rejected for expired/malformed/missing URL/unknown market.
- [ ] **Step 2:** Run tests and verify failure.
- [ ] **Step 3:** Implement helpers + all five adapters and register in factory/config.
- [ ] **Step 4:** Run adapter tests and fix; run `OfferImportService` fixture-based unit if applicable.
- [ ] **Step 5:** Commit `feat(mfg): add structured live offer adapters`.

### Task 5: RSS adapters for KSA local/in-store offers

**Files:**

- Create helpers: `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/RssFeedParser.java` (secure DOM parsing; item title/link/pubDate/categories/description), `CityExtractor.java`, `OfferDateParser.java`, `OfferCategoryClassifier.java`.
- Create adapters: `OroodTodayRssAdapter`, `SaudiOffersRssAdapter`, `SaudiCarOffersRssAdapter` (shared `AbstractRssOfferAdapter` if useful).
- Register types in `SourceAdapterFactory` + default config entries (OROOD_TODAY priority 60, SAUDI_OFFERS 65, SAUDI_CAR_OFFERS 70).
- Fixtures `mfg/src/test/resources/fixtures/offers/{oroodtoday,saudioffers,saudicaroffers}.xml`.
- Tests: `RssAdaptersTest.java`, `CityExtractorTest.java`, `OfferCategoryClassifierTest.java`, `OfferDateParserTest.java`.

**Interfaces:**

- Constructor `(SourceConfig config, FeedHttpClient http, CityRegistry cities)`; descriptor ids `OROOD_TODAY`, `SAUDI_OFFERS`, `SAUDI_CAR_OFFERS`.
- Mapping rules per design §7.6: `channel=IN_STORE`, `sourceTier=PUBLIC_FEED`, `countryCode=SA`, `marketScope=COUNTRY`, `sourceUrl=item.link`, `lastVerifiedAt=pubDate UTC date`, `offerKey` from item guid/link hash, Arabic/English title+excerpt, merchant from title/category, city extracted via `CityRegistry` aliases (multiple distinct → `Rejected` `AMBIGUOUS_CITY`; none → city null merchant-wide), category from rules (car adapter defaults `AUTOMOTIVE`), validity parsed from title/description if dates exist, CORE when merchant + link + actionable title; `MISSING_ARABIC` not emitted if title is Arabic (set both en/ar appropriately).
- `CityExtractor` maps Arabic/English city aliases from `CityRegistry` plus short forms (الرياض/جدة/الدمام/مكة/المدينة/الخبر/الطائف/تبوك/أبها/حائل/بريدة/جيزان/نجران/الأحساء/حفر الباطن/الجبيل/ينبع/عرعر/سكاكا...); unknown/no city null.
- Known KSA merchant brand map to canonical seed merchant slugs (`panda`, `othaim`, `lulu`, `danube`, `tamimi`, `carrefour`, `nesto`, `bindawood`, `ramez`, ...) so city-less nationwide flyers reuse existing seed branches; unknown city-less brands use a deterministic source+brand slug and remain unserved until branches exist.

- [ ] **Step 1:** Write tests using real-shaped RSS fixtures: valid KSA flyer item → parsed offer fields; city alias extraction; multi-city item rejected; missing title rejected; car item category AUTOMOTIVE.
- [ ] **Step 2:** Run tests and verify failure.
- [ ] **Step 3:** Implement parser/helpers/adapters + factory/config wiring.
- [ ] **Step 4:** Run new tests + existing unit tests (`npm run backend:unit:test --workspace mfg`) and fix.
- [ ] **Step 5:** Commit `feat(mfg): add KSA RSS in-store offer adapters`.

### Task 6: Geo market resolution, city-scoped serving, dedupe ranking and response contract

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/GeoMarketResolver.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbyQuery.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetail.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java` only if required for constructor/default query
- Test: `.../service/search/GeoMarketResolverTest.java`
- Test: `.../service/search/OfferSearchMarketIT.java` (or extend `OfferSearchBrowseIT`), `.../repository/BranchSpatialRepositoryIT.java` (update), `.../web/rest/OfferNearbyResourceIT.java` / `ApiAccessControlMatrixIT` if signatures change.

**Interfaces:**

- `GeoMarketResolver.resolveCountry(double lat, double lon) : Optional<String>` using ordered GCC boxes (BH, QA, KW, AE, OM, SA; approximate boxes, deterministic precedence), unit-tested for Riyadh/Dubai/Doha/Kuwait/Manama/Muscat/London/unknown.
- `NearbyQuery` appends `String countryCode, Set<String> cityKeys` (old constructor defaults `""`/`Set.of()`); Service computes resolved country + registry cities within radius from `CityRegistry` (haversine; centroid from cities.csv) using `query.latitude/longitude/radiusMetres`.
- `OfferSearchService` filters online empty when country unknown; passes enriched query to repository; merges `spatial.findCityScoped(query, ttl)` results into nearby (sets distance from city centroid and branchCity city name), dedupes/ranks by `(dedupeKey: sourcePriority asc, lastVerifiedAt desc, distance asc, id)` and applies limit; same ranking for online. Existing branch results unchanged otherwise.
- `BranchSpatialRepository`:
  - `findNearby`: no market filter (physical proximity only); existing `channel <> 'ONLINE'` (IN_STORE + BOTH); existing expiry/freshness/optional filters; keep branch query.
  - `findCityScoped`: offers with `branch_id IS NULL`, `city_key = ANY(:cityKeys)`, `channel IN ('IN_STORE','BOTH')`, same status/CORE/expiry/freshness/optional filters; no market filter (proximity only, including border users).
  - `findOnline`: market filter (`GLOBAL` OR (`COUNTRY` AND `country_code = :country`) OR (`GCC` AND `:country` is one of SA/AE/KW/QA/BH/OM)) + `channel = 'ONLINE'`; existing filters; no geo; skip query when country empty.
  - Select new summary columns (`promo_code, benefit_type, benefit_value, country_code, market_scope, city_key, source_name, source_license, source_attribution_url, source_priority, dedupe_key`).
- `OfferSummary`/`OfferDetail` add those fields; detail query returns them.
- Tests: online market gating (SA coords see SA-scoped online, AE coords see AE-scoped online, London sees none), BOTH stays in nearby only (online group stays `ONLINE`-only), city-scoped fallback near vs far city, border case (Bahrain coords within Khobar radius see the SA city-scoped in-store offer because in-store is proximity-gated), branch match preserved, dedupe keeps lower priority and reveals next after winner withdrawn, expiry/freshness still hide stale rows, anonymous nearby still 200.

- [ ] **Step 1:** Write unit/IT tests above (with seeded/created offers using new fields) and verify failures.
- [ ] **Step 2:** Implement resolver, query/service/repository/summary/detail changes.
- [ ] **Step 3:** Run targeted integration tests `GeoMarketResolverTest`, `BranchSpatialRepositoryIT`, `OfferNearbyResourceIT`, `OfferSearchBrowseIT`, `OfferFreshnessIT`, `ApiAccessControlMatrixIT`, `TechnicalStructureTest`; fix until green.
- [ ] **Step 4:** Commit `feat(mfg): serve offers by market and city scope with dedupe`.

### Task 7: Frontend real-offer UI

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/ResultCard.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/ResultCard.spec.tsx` (or existing spec), `OfferDetail.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`
- Modify: `mfg/src/main/webapp/app/shared/model/enumerations/offer-category.model.ts` (Task 1) if any additional labels/map; check `mfg-offerCategory.json` both locales.

**Interfaces:**

- `OfferSummary` TS adds `promoCode?`, `benefitType?`, `benefitValue?`, `countryCode?`, `marketScope?`, `cityKey?`, `sourceName?`, `sourceLicense?`, `sourceAttributionUrl?`.
- `ResultCard`: render category label chip, promo code badge with copy button (`data-cy="offer-code-copy"`, uses `navigator.clipboard.writeText`, transient `copied` state, fallback no crash), source name attribution; preserve existing distance/price/eligibility/validity/English-only behavior; click/copy `stopPropagation` so card open unchanged.
- `OfferDetail`: add promo code section (`data-cy="offer-promo-code"`) with copy, benefit summary if present, source name/license/attribution link in existing source section; country/city context if present; keep sourceUrl/deepLink.
- New i18n keys in both `en` and `ar-ly` (e.g., `mfgBrowse.offer.copyCode`, `copied`, `benefit`, `sourceCredit`, `mfgBrowse.detail.promoCode`, `license`, `region`), values localized; category labels exist for all 15 enum values.

- [ ] **Step 1:** Update/add Vitest specs for ResultCard and OfferDetail asserting promo code render + copy, category label, source attribution, no crash when fields absent; ensure existing tests updated.
- [ ] **Step 2:** Run `npm run webapp:test --workspace mfg` and verify new tests fail.
- [ ] **Step 3:** Implement types, components, i18n keys, category labels; keep `mfgBrowse.city`/cities drift unchanged.
- [ ] **Step 4:** Run `npm run webapp:test --workspace mfg` (lint+vitest) and fix; run `npm run build --workspace mfg` if needed.
- [ ] **Step 5:** Commit `feat(mfg): show promo code, verticals and source attribution in browse`.

### Task 8: Source config profiles, docs, final verification and PR

**Files:**

- Modify: `mfg/src/main/resources/config/application.yml` (source entries disabled by default; confirm base disabled)
- Modify: `mfg/src/main/resources/config/application-dev.yml`, `application-prod.yml` (enable vetted keyless sources; env override friendly)
- Modify: `mfg/AGENTS.md` (document source adapters in existing scheduler, per-source identity/withdrawal, attribution/freshness, keep no-new-schedule rule)
- Optionally `docker-compose` overrides if needed for source env switches.
- Test: any config test ensuring default test profile has sources disabled; full targeted verification.

- [ ] **Step 1:** Add config entries for all eight sources (type/url/priority/license/attribution/markets/timeout/maxBytes) with base disabled; dev/prod enabled; document env kill switches `MFG_SOURCES_<KEY>_ENABLED`.
- [ ] **Step 2:** Update `mfg/AGENTS.md` data-import section and add note about curated source list/attribution.
- [ ] **Step 3:** Run targeted verification:
  - `npm run backend:unit:test --workspace mfg`
  - `npm run backend:integration:test --workspace mfg` (Docker available)
  - `npm run webapp:test --workspace mfg`
  - `npm run build --workspace mfg` / `npm run prettier:check` (changed files)
  - fix all failures; do not claim pass without output.
- [ ] **Step 4:** Commit `chore(mfg): enable gulf offer sources and document live ingestion`.
- [ ] **Step 5:** Push branch `feat/mfg-real-live-offers`; open PR against `main` with body summarizing design/implementation/verification and plain-text `Closes #108`; include no issue-state edits. Record PR URL for owner.

## Self-Review Notes

- Spec coverage: §7.1→Task 2, §7.2→Task 3, §7.3→Tasks 1/2, §7.4→Tasks 2/6, §7.5→Tasks 4/5, §7.6→Task 6, §7.7→Task 7, §7.8→Task 8, §7.9→tasks' tests + Task 8, §8→Task 8.
- Must-do vs deferred matches spec §7.10; no OpenStreetMap runtime resolver, no HTML sources, no new schedule.
- All new types named consistently: `SourceDescriptor`, `OfferBenefitType`, `SourceConfig`, `FeedHttpClient`, `WebFeedClient`, `SourceAdapterFactory`, `GeoMarketResolver`.
