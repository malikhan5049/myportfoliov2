# MFG Real Live Offers — Design

**Date:** 2026-12-29
**Issue:** #108 (references #72 deferred architecture backlog P1)
**Status:** Approved for implementation via autonomous-run owner default (owner asleep; review in PR)
**Scope:** MFG real-offer backbone — live source ingestion, freshness/expiry, geo-aware serving and UI for Saudi Arabia/Gulf.

## 1. Intent and why

MFG is meant to show a Saudi/Gulf person real, live offers around them — especially the weekly family/friends outing: a restaurant, café, park, cinema, kids play area or attraction, but also products, cars, vacations, education, investment, flights, hotels, telecom and everyday services. Today the consumer browse is wired only to the curated Saudi seed CSV: the Plan 3a.5 P0 offer-lifecycle backbone exists (`SourceAdapter` seam, file-drop scheduler, freshness TTL, expiry/withdrawal, PostGIS nearby search), yet no real offer is fetched from outside the shipped seed.

This design adds the real-offer backbone: keyless public source adapters, scheduling through the existing lifecycle job, per-source identity and withdrawal, geo-aware serving (nearby radius + online country gating), anonymous access and UI display of fetched live offers. The existing CSV paths (admin upload, CLI runner, hourly file-drop) stay.

## 2. Goals, non-goals and anti-goals

### Goals

- Fetch real offers automatically from verified keyless public sources that cover Saudi Arabia/Gulf.
- Keep offers live: only not-expired, recently-verified offers are served; removed source offers are withdrawn.
- Show offers relevant to the user's geography: branch/venue offers within the radius from live GPS or registry-city fallback; online-only offers in their own non-distance group gated to the user's Gulf country.
- Support any offer vertical, not only the legacy four categories.
- Let anonymous and logged-in users see nearby offers.
- Support all offer entry paths: keep admin upload, CLI import and file-drop CSV, add scheduled HTTP adapters, and keep the adapter seam ready for future keyed/partner/affiliate sources.
- Display the real fetched offers in the existing browse surfaces with promo code / source / validity context.

### Non-goals (this slice)

- Paid partner accounts, affiliate credentials, or scraping sources whose terms/robots forbid reuse.
- HTML-only/ToS-unclear sources (deferred to later adapters after review).
- Plan 4/5 (calendar, PWA, metering).
- P2 items (retention/purge, caching, quotas/API keys, leader election, worker separation, production-dataset onboarding).
- User-generated listings.
- Remaining P1 items not needed for the backbone: pagination/cursor UI, `pg_trgm` search, weekday/time-window enforcement, admin ops filters, re-verification loop beyond hourly re-fetch.

### Anti-goals

- A fake/curated-only feed masquerading as live offers.
- Showing expired, withdrawn or stale-unverified offers.
- Hardcoding a Saudi-only city check that rejects other Gulf locations for fetched offers.
- Letting one failing source block other sources or the existing CSV imports.
- Hardcoding secrets; adapters must take configuration from env.

## 3. Offer definition and taxonomy

An **offer** is one concrete, actionable benefit a person can get when spending money or doing an activity in Saudi Arabia/Gulf:

- **Benefit:** discount, fixed amount off, buy-one-get-one / 2-for-1, free item, bundle price, extra value, cashback/points, free delivery/entry, upgrade, trial, or promotional price.
- **For whom/what:** a specific merchant, venue, product, service, brand, activity or category.
- **Conditions:** eligibility/redemption rules (card/payment method, membership, code, minimum spend, cap, new customer, branch/city, in-store vs online/app, days/times, quantity).
- **Validity:** known start/end or open-ended but verified recently; expired or stale-unverified offers are not served.
- **Geo:** branch/venue, city, region, country, GCC, or online-only.
- **Proof:** source URL and last-verified date.
- **Granularity:** one offer = one redeemable benefit. A multi-product flyer/article is a source publication; product-level rows become individual offers where parseable, otherwise a clearly labelled flyer/collection offer.
- **Paid offer platforms** (e.g. Entertainer membership or its BOGO deals) count; membership status becomes an eligibility condition.

Not an offer: generic ads/news, job ads, expired or unverifiable claims, "not stated" discounts with no amount/benefit, one-off personal quotes, or loyalty earn rates without a campaign.

### Proposed vertical taxonomy

Legacy enum values `DINING`, `ENTERTAINMENT`, `SHOPPING`, `GROCERY` are kept and extended to cover the region:

`DINING`, `ENTERTAINMENT`, `SHOPPING`, `GROCERY`, `TRAVEL`, `AUTOMOTIVE`, `TELECOM`, `EDUCATION`, `FINANCE`, `HEALTH`, `BEAUTY`, `HOME`, `FAMILY`, `SERVICES`, `OTHER`.

Priority for the audience: the weekly family/friends outing (dining, cinema, attractions/kids play, cafés, beauty/wellness, malls) first; then travel (flights/hotels/vacations), shopping/products, and services/finance/cars/education/telecom.

## 4. Source landscape (Saudi/Gulf only)

Verified keyless sources in scope:

| Source             | Endpoint / feed                                                                       | Coverage                               | Licence / access                 | Slice                                                                                                            |
| ------------------ | ------------------------------------------------------------------------------------- | -------------------------------------- | -------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| Coupons Radar      | `https://couponsradar.com/api/offers.json` (+ `/feed.xml`, `/api/stores.json`)        | GCC six countries + Egypt (filter GCC) | CC BY 4.0, no key, updated daily | Structured                                                                                                       |
| KSA Voucher        | `https://ksa-voucher.com/api/bank-offers.json`, `/api/codes.json`, `/api/stores.json` | KSA                                    | CC BY 4.0, no key, daily         | Structured                                                                                                       |
| Saudi Tawfeer      | `https://sauditawfeer.com/feeds/coupons.json`, `/feeds/stores.json`                   | KSA                                    | CC-BY-4.0, no auth, daily        | Structured                                                                                                       |
| CouponKhassm       | `https://couponkhassm.com/datasets/v1/codes.json`                                     | KSA/UAE + GCC markets                  | CC BY 4.0, no auth               | Structured (noon codes; source link is the dataset URL)                                                          |
| DiscountGCC        | `https://discountgcc.com/api/facts.csv`                                               | Six Gulf countries                     | CC BY 4.0, no key                | Deferred: CSV holds store policy facts, not offer rows; the first-order table has no machine-readable offer feed |
| 3orod.today        | `https://www.3orod.today/feed`                                                        | KSA local flyers/restaurants/cars      | Public RSS, robots allows        | RSS                                                                                                              |
| saudi-offers.net   | `https://saudi-offers.net/feed`                                                       | KSA flyers/local offers                | Public RSS, robots allows        | RSS                                                                                                              |
| saudicaroffers.com | `https://saudicaroffers.com/feed`                                                     | KSA car offers                         | Public RSS, robots allows        | RSS                                                                                                              |
| dalielsaudi.com    | categories RSS (`عروض اليوم`)                                                         | KSA offers/news                        | Public RSS                       | Deferred (mixed news/offers feed)                                                                                |

Supporting non-offer source: OpenStreetMap Overpass for branch coordinates (KSA/Gulf, already used by design D18).

Deferred HTML-only candidates: flyers.ae/sa, snapflyer.io, oroodat.com, clicflyer, Cobone, The Entertainer (app-gated). Excluded: promomagpie AE (terms forbid populating another app), US-only sources, non-Gulf Groupon sites, paid scrapers (Apify/ReefAPI/happyendpoint), EventLive events.

All feeds have Arabic and/or English text; D17 Arabic fallback applies (UI shows English with "English only" marker when Arabic is absent).

## 5. Constraints

- Offers enter the database through `OfferImportService` only; no direct inserts, no Liquibase fixtures.
- Never add another `@Scheduled` job; extend `OfferLifecycleService`/existing scheduler.
- Never edit `mfg.jdl` or regenerate; new entities via `npx jhipster entity`; Liquibase changelogs date-prefixed in `config/liquibase/changelog/` registered in `master.xml`.
- Persistence boundary: SQL/query contracts live in `repository/` (`TechnicalStructureTest` forbids Persistence → Service).
- Timestamps are naive UTC; SQL time predicates must use `now() AT TIME ZONE 'UTC'`.
- Spatial model D16: offer lives at merchant, merchant at branches; branch/venue radius search uses PostGIS `ST_DWithin`.
- Freshness TTL remains 7 days by default (`mfg.lifecycle.freshness-ttl-days`); expiry filter remains the display safety net.
- Single mfg replica with PostgreSQL advisory locks.
- i18n keys in both `en` and `ar-ly`; no hardcoded UI strings; frontend tests use Vitest.
- No secrets/credentials in repo or issue; configuration via properties/env.
- Tests must not hit the live internet (recorded fixtures + mocked HTTP).
- Public/anonymous `GET /api/offers/nearby` and `/api/public/**` stay open in mfg and gateway; admin/import endpoints stay admin-only.

## 6. Current state summary

- `SourceAdapter` is `Flux<SourceRow> fetch()`; only `CsvOfferSourceAdapter` exists.
- `OfferImportService.importOffers(adapter)` takes the advisory import lock, validates `source_url` and `last_verified_at`, resolves card/programme references, upserts merchant/branch, upserts `offer` on `(source_tier, offer_key)` and replaces windows/eligibility in one transaction; withdrawal is scoped to source tiers with accepted rows.
- `OfferLifecycleScheduler` (hourly cron) calls `OfferLifecycleService.runOnce`: scheduler lock, file-drop CSV ingestion if marker present, then reconciliation. `OfferIngestionService` records `import_run` and rejected rows with retries (3 attempts, backoff).
- `Offer` currently has no source identity beyond `source_tier` + `offer_key`, no country/city scope, no promo code; `OfferCategory` has only 4 values; currency hardcoded `SAR`.
- `CityRegistry` only accepts 23 Saudi cities (lat 16–33, lon 34–56); frontend `cities.ts` mirrors them.
- Nearby search: PostGIS branch radius (`ST_DWithin`, radius clamp 1–50 km), requires `status=ACTIVE`, `dataset_tier=CORE`, non-`ONLINE` channel, expiry + freshness filters; online query returns all `ONLINE` offers regardless of country; `OfferSummary` carries source URL, last verified, branch coordinates, etc.
- Frontend browse: `BrowseResults` uses geolocation (5s timeout) or stored city; nearby and online groups; cards/map; `ResultCard` shows merchant/title/distance/price/eligibility/validity but no promo code or source link; `OfferDetail` shows source link and deep link; i18n en/ar-ly with a missing-key test.

## 7. Architecture decisions

### 7.1 Source identity, tier and withdrawal

- Add `SourceTier.PUBLIC_FEED`. Keep `DatasetTier.CORE/BACKGROUND` as the serving quality gate.
- Add `SourceDescriptor(String sourceId, String displayName, String license, URI attributionUrl, int priority)`.
- `SourceAdapter` becomes `SourceDescriptor descriptor()` plus `Flux<SourceRow> fetch()`.
- Offer identity becomes **`(source_id, offer_key)`**:
  - `source_id` is a stable uppercase logical id (`COUPONS_RADAR`, `KSA_VOUCHER_BANK`, `KSA_VOUCHER_CODES`, `SAUDI_TAWFEER`, `COUPONKHASSM`, `OROOD_TODAY`, `SAUDI_OFFERS`, `SAUDI_CAR_OFFERS`, `SEED`, `FILE_DROP_CSV`, `ADMIN_UPLOAD`, legacy `LEGACY_<TIER>`).
  - KSA Voucher bank offers and voucher codes are separate source ids because they are independent collections.
  - `OfferImportService` upserts, duplicate-checks and withdraws by `source_id`; `import_run.source_name` stores the stable `source_id` (no new run column).
- Withdrawal rules stay conservative: only a successful run with at least one accepted row withdraws missing rows of its own `source_id`; rejected rows with a parseable key count as seen; empty, rejected-only or failed runs withdraw nothing. A failed/disabled source's offers remain only until the existing freshness TTL hides them.
- Liquibase migration:
  - Backfill `SEED` rows to `source_id='SEED'`; other existing rows to `source_id='LEGACY_'||source_tier`.
  - Add `source_id` NOT NULL, drop `ux_offer__source_tier_offer_key`, create `ux_offer__source_id_offer_key`.
- Existing CSV adapters keep working: seed/admin/CLI adapter uses `SEED`/`ADMIN_UPLOAD` as configured; file-drop uses `FILE_DROP_CSV`. Existing CSV columns stay valid; new optional columns are parsed only when present.

### 7.2 Adapter framework and lifecycle

- Configuration lives under `mfg.sources.<sourceid>` (simple lowercase keys, e.g. `couponsradar`) with: `type`, `enabled`, `url`, `timeout`, `maxBytes`, `minInterval`, `priority`, `markets`, `license`, `attributionUrl`.
- A registry/factory maps `type` to an adapter; only configured, enabled entries with known types run.
- `OfferLifecycleService.runOnce(now)` remains the single orchestration point under the existing lifecycle advisory lock:
  1. Existing file-drop CSV ingestion (unchanged marker semantics).
  2. Each enabled configured source, sequentially, isolated in its own try/catch via `OfferIngestionService.ingest(adapter)`.
  3. Reconciliation once after all sources; release lock.
- No new `@Scheduled` method. Existing retry/backoff/import_run/rejected-row persistence is reused per adapter. One source failure records a failed run/metric and never blocks other sources or reconciliation.
- HTTP layer (`WebFeedClient` built on WebClient/Reactor Netty):
  - Project User-Agent, default connect timeout 3s, response timeout 10s (configurable per source),
  - hard response-size cap (5 MiB JSON/CSV, 2 MiB RSS) via coded buffer limit and explicit byte check,
  - retries delegated to existing `OfferIngestionService` (3 attempts, backoff); adapters throw on HTTP errors; ordinary 4xx can skip retry only if later needed,
  - `fetch()` is re-subscribable and side-effect free.
- `source_fetch_state`/ETag/conditional GET and cursors are **deferred** with keyed/partner adapters; this slice fetches small full feeds.

### 7.3 Schema and domain changes

New `offer` columns (all additive, one date-prefixed changelog):

| Column                          | Type / default                          | Purpose                                                                                                                                     |
| ------------------------------- | --------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `source_id`                     | `varchar(64) NOT NULL`                  | stable source identity; backfilled as 7.1                                                                                                   |
| `source_name`, `source_license` | `varchar(255)`, `varchar(64)` nullable  | display attribution                                                                                                                         |
| `source_attribution_url`        | `varchar(1024)` nullable                | CC BY attribution link                                                                                                                      |
| `source_priority`               | `integer NOT NULL DEFAULT 100`          | dedupe preference                                                                                                                           |
| `country_code`                  | `char(2)` nullable                      | ISO-2 market country (`SA`, `AE`, `KW`, `QA`, `BH`, `OM`)                                                                                   |
| `market_scope`                  | `varchar(16) NOT NULL DEFAULT 'GLOBAL'` | `COUNTRY`, `GCC`, `GLOBAL`                                                                                                                  |
| `city_key`                      | `varchar(64)` nullable                  | registry city key for city-scoped offers                                                                                                    |
| `promo_code`                    | `varchar(128)` nullable                 | redeemable code shown to users                                                                                                              |
| `benefit_type`                  | `varchar(32)` nullable                  | `PERCENT`, `FIXED_AMOUNT`, `BOGO`, `FREE_ITEM`, `FREE_DELIVERY`, `CASHBACK`, `POINTS`, `BUNDLE`, `UPGRADE`, `TRIAL`, `PROMO_PRICE`, `OTHER` |
| `benefit_value`                 | `numeric(12,2)` nullable                | percent for percent types, amount in offer currency otherwise                                                                               |
| `dedupe_key`                    | `char(64)` nullable                     | SHA-256 fingerprint for serving-time dedupe                                                                                                 |

Indexes: unique `(source_id, offer_key)`; btree on `(market_scope, country_code, status, channel)`; btree on `(city_key, status)`; btree on `dedupe_key`.

Domain/compatibility:

- `Offer` entity gets the corresponding fields (hand-edit generated entity + REST-facing mapper; no regeneration).
- `OfferCategory` expands to `DINING, ENTERTAINMENT, SHOPPING, GROCERY, TRAVEL, AUTOMOTIVE, TELECOM, EDUCATION, FINANCE, HEALTH, BEAUTY, HOME, FAMILY, SERVICES, OTHER` (Java enum, frontend `offer-category.model.ts`, en/ar-ly i18n).
- `OfferDraft` gains optional components: `currency`, `countryCode`, `marketScope`, `promoCode`, `benefitType`, `benefitValue`. `CsvOfferSourceAdapter` keeps the legacy 43 columns required and accepts these six as optional snake_case columns; seed CSVs remain byte-identical.
- `OfferImportService` persists the new draft fields: `currency` defaults `SAR` (stop hardcoding), `marketScope` defaults `GLOBAL`, country uppercased/validated to 2 letters, benefit/promo as supplied, `city_key` derived from `CityRegistry` for a valid draft city, source metadata/priority from the adapter descriptor.
- `dedupe_key` is computed by the importer (never trusted from adapters): SHA-256 over normalized merchant slug, channel, market/country/city, benefit type/value, promo code; for rows without structured benefit/code include normalized title. Null when insufficient data.

### 7.4 Cross-source deduplication

Do not physically merge offers — every source keeps its own row and withdrawal lifecycle. During serving, rows with the same non-null `dedupe_key` are ranked by `source_priority` asc, `last_verified_at` desc, distance asc, id; only the winner is returned. Lower priority number wins (official/bank structured 10–20, established coupon aggregators 30–50, RSS 60, CSV/seed 100). If the winner is withdrawn/expired/stale, the next source appears automatically. Repository queries over-fetch (limit × 3, capped) when dedupe is active and the service applies ranking before the final limit.

### 7.5 Concrete adapters (this slice)

All adapters emit `SourceTier.PUBLIC_FEED`, filter to GCC/KSA markets, use stable source-prefixed offer keys (upstream id/GUID or deterministic natural-key hash — never list index), and produce `SourceRow.Rejected` for malformed/expired rows while keeping the run alive.

| Source ID                     | Behaviour                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| ----------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `COUPONS_RADAR`               | Parse JSON offers; keep `sa,ae,kw,qa,bh,om`; `channel=ONLINE`, `marketScope=COUNTRY`, country from field; `sourceUrl=page`; `lastVerifiedAt=last_checked`; `promoCode=code`; benefit from `type/pct/amount`; title/terms en/ar; evidence → confidence HIGH for verified/own, MEDIUM for official/tested, LOW for unverified; `who=new`/channel restrictions/min/cap in eligibility text; category from store keywords; CORE when source page exists and content actionable.                                                                                                                                                                                                                         |
| `KSA_VOUCHER_BANK`            | Parse bank-offers JSON; KSA `COUNTRY`; `channel=ONLINE`; `eligibilityKind=CARD` with bank/card/wallet/min/cap/once text (card catalogue keys resolved only when known; otherwise CARD eligibility text with a warning, still CORE); `sourceUrl=source`; `promoCode=code`; benefit from percent/amount; dates from starts/ends; `lastVerifiedAt=read_on`; skip expired rows; title from store/bank/benefit; category inferred (travel/fashion/beauty/food).                                                                                                                                                                                                                                          |
| `KSA_VOUCHER_CODES`           | Parse codes JSON; KSA `COUNTRY`; `ONLINE`; `sourceUrl=page`; `promoCode=code`; title en/ar + terms; `lastVerifiedAt=evidence_date` or fetch date; ends → `validTo`; benefit from type/percent/amount_sar; CORE when actionable.                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| `SAUDI_TAWFEER`               | Parse coupons JSON; KSA `COUNTRY`; `ONLINE`; `sourceUrl=page.en`; `promoCode=code`; offer en/ar; benefit from percent/amount/max_discount/min_order; terms merged into eligibility text; `lastVerifiedAt=test.last_tested` (fetch date fallback); ends → `validTo`; test result `temporarily_paused`/`needs_retest` → LOW confidence or skip paused; category from store keywords.                                                                                                                                                                                                                                                                                                                  |
| `COUPONKHASSM`                | Parse codes JSON; emit one row per market in `markets` (GCC); `ONLINE`, `COUNTRY` per market; `promoCode=code`; title from terms (first/existing percent, cap, currency); `sourceUrl=https://couponkhassm.com/datasets/v1/codes.json`; `lastVerifiedAt=listed_on`; CORE when active and actionable.                                                                                                                                                                                                                                                                                                                                                                                                 |
| `OROOD_TODAY` (`3orod.today`) | Parse RSS items. One publication-level offer per item; `channel=IN_STORE`; KSA `COUNTRY`; `sourceUrl=item.link`; `lastVerifiedAt=pubDate` UTC date; title/description (HTML stripped, excerpt) en/ar; merchant extracted from title/category; city resolved from title/category aliases against `CityRegistry`; if multiple distinct cities found → `Rejected` (ambiguous); no city → nationwide merchant-wide offer (city null); category inferred from Arabic/English title/tags (grocery/dining/automotive/entertainment/telecom/other); validity parsed from title/description when a date range exists; promo/benefit parsed where obvious else null; CORE when title + link + merchant exist. |
| `SAUDI_OFFERS`                | Same RSS rules as above; city/store from title/slug; CORE requires merchant + link + actionable/title content.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `SAUDI_CAR_OFFERS`            | Same RSS rules; default category `AUTOMOTIVE`; title/model from item; validity/lastVerified from pubDate.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |

Common normalization rules:

- Expired rows (`validTo` before today) are rejected before import.
- Missing `validFrom` allowed; missing `validTo` allowed and governed by the 7-day freshness TTL (no fabricated expiry for CORE).
- Arabic title is preferred when present; missing Arabic title triggers the existing `MISSING_ARABIC` warning and UI English-only badge.
- Source URL policy: CORE rows need a specific URL accepted by `SourceUrlPolicy`; if a source has no specific page (only dataset URL), it still uses the dataset URL and remains CORE only when actionable — documented attribution shows the source name/license.
- Images/flyer bodies are not copied; only title, short excerpt, source link and metadata.
- RSS date parsing uses UTC; malformed dates are rejected.
- City-less RSS offers are merchant-wide: the extractor maps known KSA merchant brands to the canonical merchant slugs already used by the seed branch registry (e.g. `panda`, `othaim`, `lulu`, `danube`, `tamimi`, `carrefour`, `nesto`, `bindawood`, `ramez`); they are served wherever that merchant has branches. Unknown city-less brands are stored but remain unserved until branches exist — never invented or shown nationwide.
- Payload contracts were verified against the live endpoints on 2026-12-28; trimmed recorded samples are committed under `mfg/src/test/resources/fixtures/offers/`, and tests use only those fixtures (no live calls).

### 7.6 Geography, matching and serving

- `CityRegistry`/seed `cities.csv` **stay at the 23 KSA cities** so the nationwide seed contract stays valid; no GCC seed-city expansion in this slice. All in-store/RSS offers are KSA city/merchant scoped.
- Add `GeoMarketResolver` (service layer, pure Java):
  - ordered GCC bounding boxes for BH, QA, KW, AE, OM, SA → ISO-2 country; nearest matching rule deterministic; unknown outside → `UNKNOWN`.
  - No runtime geocoding, no OSM/Overpass calls (deferred as an ingestion-time resolver).
- `NearbyQuery`/`OfferSearchService`:
  - Resolve user country from lat/lon (never trust client country).
  - **Market gating applies to online offers only.** In-store offers are gated by physical proximity (branch coordinates or matching city centroid), so a user physically within radius of a Saudi branch/city can see it even if their resolved country differs (border case); a Dubai user does not get SA-only online offers.
  - Nearby SQL: `status='ACTIVE'`, `dataset_tier='CORE'`, freshness + expiry filters; `channel IN ('IN_STORE','BOTH')`; no market filter (physical radius only).
  - Branch path unchanged (merchant/branch match, nearest branch distance, bbox/ST_DWithin).
  - **City-scoped fallback:** branch-less offers (`branch_id IS NULL`, `city_key` non-null) where the city key is among registry cities whose centroid is within the requested radius of the user (computed in Java, passed as list). Service merges them with branch results, sets distance to the city-centroid distance, sets branch city label, then dedupes/ranks before final limit.
  - Online SQL: same status/CORE/expiry/freshness + market match (`market_scope='GLOBAL'` OR (`COUNTRY` AND `country_code = resolved`) OR (`GCC` AND resolved is GCC)) + `channel = 'ONLINE'` (preserves the existing online-only group contract; every live online adapter emits `ONLINE`; `BOTH` remains in-store/nearby); no distance; dedupe/rank; if country `UNKNOWN`, return no online offers.
  - Optional category/q/eligibility filters apply to both existing branch/online paths and the city-scoped fallback.
- `OfferSummary` gains `promoCode, benefitType, benefitValue, currency (already), countryCode, marketScope, cityKey, sourceName, sourceLicense, sourceUrl (already)`; existing fields preserved. Online-only rows keep null branch/distance.
- Anonymous `GET /api/offers/nearby` and `/api/public/**` remain permitted in mfg + gateway; admin/import remain admin-only; existing 403 matrix tests stay green.

### 7.7 Frontend

- `browse/api/types.ts` mirrors new `OfferSummary` fields; `OfferDetail` includes attribution fields.
- `ResultCard`: show category chip, promo code badge with copy action, source name credit/link (small), English-only badge (existing), price/currency, validity/distance. No hardcoded strings — new keys in `mfgBrowse.json` (en + ar-ly).
- `OfferDetail`: after source section show promo code section (copy button), benefit summary, source name + license + attribution link, country/city context; keep sourceUrl/deepLink and eligibility/windows.
- Category labels: add all new values to `mfg-offerCategory.json` (en + ar-ly) and `offer-category.model.ts`; expand category filter/i18n chips if present, keeping en/ar-ly parity under the existing missing-key test.
- Keep nearby/online sections separate; map unchanged; no new routes.
- Listing: all new UI text has keys in both locales; copy uses `navigator.clipboard` with graceful fallback and transient "copied" state.

### 7.8 Configuration and operations

- Base `application.yml`: all external sources defined but `enabled: false`; tests never hit network.
- `application-dev.yml` and `application-prod.yml`: enable the vetted keyless sources; per-source env kill switches (`MFG_SOURCES_COUPONS_RADAR_ENABLED=false`, etc.); timeouts/URLs overridable by env.
- Compose overrides if needed; no secrets stored (keyless now; future credentials from env only).
- Attribution: UI shows `sourceName`, link to `sourceUrl`, license label/URL where applicable (CC BY 4.0).
- Logging/metrics: reuse lifecycle metrics plus per-source run logs with bounded source id; never log offer bodies or personal data; failures recorded in `import_run`.

### 7.9 Testing and verification (offline)

- Fixtures under `mfg/src/test/resources/fixtures/offers/<source>/` (real recorded samples trimmed; include Arabic/English, GCC countries, expired/malformed rows, missing URLs, ambiguous cities).
- Adapter unit tests per source: mapping, stable keys, rejected rows, expiry filtering, category/city extraction.
- `SourceAdapter`/importer tests: same key across two sources does not collide; source A run withdraws only A rows; failed/empty/rejected-only runs withdraw nothing; migration backfill + unique index IT.
- `WebFeedClient` test with local JDK HttpServer: UA header, size cap, timeout/error propagation; no live internet.
- Search IT: online country gating (SA sees SA, AE sees AE, unknown sees none), GCC scope, BOTH visibility, city-scoped fallback near/far, dedupe priority, freshness/expiry, anonymous access matrix.
- Frontend Vitest: ResultCard code/copy/category/source, OfferDetail new sections, i18n key parity, existing browse/cities drift (cities unchanged), existing tests updated.
- Commands: `npm run backend:unit:test --workspace mfg`, `npm run backend:integration:test --workspace mfg` (Docker present), `npm run webapp:test --workspace mfg`; CI is the final finish verifier. No live-source test in CI.

### 7.10 Delivery slices

1. **Schema/domain/source identity** — migration, enums, entity/draft fields, source-scoped upsert/withdrawal, dedupe key compute.
2. **Adapter framework** — `SourceDescriptor`, config map/factory, `WebFeedClient`, lifecycle multi-source loop.
3. **Structured adapters** — Coupons Radar, KSA Voucher bank/codes, Saudi Tawfeer, CouponKhassm + fixtures/tests.
4. **RSS adapters + geo** — 3 RSS adapters, category/city/date extraction, city-scoped fallback, `GeoMarketResolver`.
5. **Serving** — market/channel filters, city fallback, dedupe ranking, response contract.
6. **UI** — types, cards/detail code/copy/source/category/i18n.
7. **Config/docs/verification/PR** — profiles/env, AGENTS/docs note, targeted tests, build, commit, push, PR `Closes #108`.

Must-do: slices 1–7. Deferred: Overpass resolver, GCC city-registry expansion, HTML-only sources, DiscountGCC/dalielsaudi adapters, keyed auth/cursors/ETag state, pagination/trigram/time-window/admin ops, P2.

### 7.11 Risks and tradeoffs

- Upstream schema drift → isolated runs, fixtures, per-source failure containment.
- Dedupe ranking can change the visible winner after withdrawal (intended); keys without code/title may not dedupe across feeds.
- City-centroid fallback gives approximate distance for city-wide flyers; no invented branch pins.
- Legacy currency column name `price_sar` is kept to avoid risky renames; `currency` is authoritative.
- Large scope → sequential implementation slices with targeted tests after each.

### 7.12 Builder calls / left to builder

- Exact category keyword tables and city alias tables derived from fixtures.
- Whether to promote known KSA bank card aliases to full CARD eligibility references later (this slice shows CARD eligibility text).
- GCC city-registry expansion remains deferred; online GCC offers gated by country boxes.
- Metric naming within bounded source-id tags.

### Builder-check resolutions (2026-12-29)

1. **Source payloads/fixtures:** live endpoints and licences were verified on 2026-12-28; exact payload shapes are captured as trimmed offline fixtures in `mfg/src/test/resources/fixtures/offers/` (per plan Tasks 4–5). No live calls in tests.
2. **City-less branch-less RSS offers:** merchant-wide using canonical seed merchant slugs; served only where matching branches already exist; otherwise stored and unserved (never invented branch/place).
3. **Cross-border city-scoped offers:** in-store proximity wins — nearby/city-scoped offers are not country-gated; only online offers are gated by resolved country.

## 8. Autonomous issue handling

Owner is asleep. Per `sdlc-intake`, no further issue writes/closes/plan-tasks. Implementation and design live in the worktree branch; the PR body uses `Closes #108` and the owner reviews/merges.
