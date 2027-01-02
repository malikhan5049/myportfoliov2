# MFG Offer Matching, Taxonomy, and Browse UX Design

- **Date:** 2026-12-29
- **Status:** Draft — for owner review
- **Issue:** [#115 — Live offers: relax serving constraints, nearby-business matching, category taxonomy and browse page redesign](https://github.com/malikhan5049/myportfoliov2/issues/115)
- **Scope:** `mfg` only
- **Related design:** `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md`
- **Related plan:** `docs/superpowers/plans/2026-12-29-mfg-real-live-offers.md`
- **Risk flags:** database migration, module federation/UI

## 1. Intent

The product promise is **"show me useful offers nearby"**, not "show offers that happen to have branch coordinates."

Today, verified offers are hidden by coordinate-dependent map logic, online-market filtering, date-truncated freshness ordering, duplicate collapsing, and small result limits. Browse also exposes implementation concepts—cities and map/card modes—instead of helping people answer: _What can I use near me, what kind of offer is it, and why am I seeing it?_

This design makes freshness and verification the serving contract, adds nearby-business matching for branchless offers, introduces a shared domain/offer-type taxonomy, and turns browse-all into a cards-first discovery page with radius, facets, counts, and aggregate insights.

## 2. Goals

- **G1 — Eligibility:** Every active, non-expired, freshly observed offer is eligible regardless of channel, category, card requirement, membership requirement, or dataset tier.
- **G2 — Honest restrictions:** Explicit branch, city, and market restrictions are honoured; implicit system constraints are not used to hide offers.
- **G3 — Nearby matching:** Branchless offers appear when a nearby business matches by brand, merchant, product, website, or compatible business category.
- **G4 — Source fairness:** Small result sets include multiple eligible sources without sacrificing deterministic ordering or explicit user relevance.
- **G5 — Taxonomy:** One multi-valued taxonomy covers offer domains and offer types, with stable codes, Arabic/English labels, API filters, and UI facets.
- **G6 — Browse UX:** Cards-only browse, 10 km default/50 km maximum radius, no city list, visible result counts, useful filters, and aggregate graphs.
- **G7 — Map UX:** All matched offer kinds can be pinned at a real nearby business anchor; unmatched offers are never given fabricated coordinates.
- **G8 — Operability:** External POI lookup is cached, rate-limited, attributable, kill-switchable, and safely degrades to internal branches.

## 3. Non-goals and anti-goals

### Non-goals

- No changes to `gateway`, `blog`, `store`, `orders`, or `payments`.
- No new authenticated, paid, or credential-requiring offer feeds.
- No new offer schedules; live ingestion remains inside the existing hourly lifecycle pass.
- No JDL changes or application regeneration.
- No card numbers, CVV, expiry data, or new authentication flows.
- No replacement of MapLibre or introduction of a charting library.
- No full merchant inventory or real-time stock feed.

### Anti-goals

- Do not pin an unmatched online offer at the user's location, a city centre, or a random branch.
- Do not use generic words such as "weekend", "family", or "sale" as standalone map-match evidence.
- Do not restore source priority as the primary ranking key.
- Do not expand the category enum into a new fixed list for every future domain.
- Do not make graph counts depend on the current page or current result limit.
- Do not call Overpass synchronously without cache, timeout, rate limiting, and fallback.

## 4. Constraints and verified baseline

- Spring Boot 4.1, WebFlux, R2DBC, PostgreSQL/PostGIS, Java 25.
- Schema changes only through Liquibase changelogs registered in `master.xml`.
- SQL query contracts remain in repository classes; services call repositories, never the reverse.
- Timestamps are naive UTC wall clocks; SQL uses `now() AT TIME ZONE 'UTC'`.
- Offer ingestion continues through `OfferImportService` only.
- Frontend is a React/Vite federation remote; tests use Vitest; e2e uses Cypress.
- Every new UI string requires `en` and `ar-ly` translation keys.
- Issue #115 confirms the three ingestion/ranking defects and the owner decisions on explicit branch/city, 10 km/50 km radius, cards-only browse, and aggregate graphs.
- Runtime snapshot supplied for this design: 2,187 active offers; 2,162 have neither branch nor `city_key`; only 40 branches exist; fresh servable SA online offers are approximately 307.
- `mfg/AGENTS.md` confirms source configuration, attribution requirements, import reconciliation, UTC semantics, repository layering, and Testcontainers/PostGIS requirements.

## 5. Architecture overview

```text
Existing hourly lifecycle
        |
        v
OfferImportService -----> OfferObservationService
        |                         |
        |                         +-- last_observed_at = successful observation time
        |                         +-- preserve source-stated last_verified_at
        v
OfferTaxonomyService ----> taxonomy_term / offer_taxonomy_term
        |
        +--> OfferMatchTermService -> offer_match_term / offer_brand
        |
        v
GET /api/offers/nearby
        |
        +--> location + explicit restriction resolution
        +--> eligible-offer query (fresh, active, unexpired, explicit market only)
        +--> NearbyBusinessService
        |       +--> internal branches
        |       +--> cached Overpass places
        |       +--> stale cache / internal-only fallback
        +--> OfferMatchService
        |       +--> branch/city restriction gates
        |       +--> brand/product/website/category matching
        |       +--> confidence + anchor selection
        +--> deterministic relevance ranking
        +--> source-diverse interleaving
        +--> shared response limit across nearby/online/unmatched groups

GET /api/offers/insights
        +--> same eligibility gates
        +--> aggregate all eligible active offers, independent of pagination
```

New backend packages remain within existing layers:

- `service.search` — orchestration and ranking.
- `service.matching` — nearby-business and offer-match logic.
- `service.taxonomy` — classification and facet derivation.
- `service.importer.live` — feed redirect and observation semantics.
- `repository` — SQL, spatial queries, aggregates, and cache persistence.
- `web` — REST resources and DTO mapping.
- `config` — typed properties and provider configuration.

## 6. Serving and ranking decisions

### 6.1 Eligibility contract

An offer is servable when all of the following hold:

1. `status = ACTIVE`.
2. Its effective validity window includes now.
3. It has a `source_url`.
4. `last_observed_at` is within `mfg.lifecycle.freshness-ttl-days`, default 7 days.
5. Explicit branch restriction, if present, is satisfied.
6. Explicit city restriction, if present, is satisfied.
7. Explicit market restriction, if present, is satisfied.

The following are **not** implicit serving gates:

- `channel`
- `category`
- `dataset_tier`
- `eligibility_kind`
- `card_product_id`
- `programme_id`
- `source_priority`
- absence of coordinates

`dataset_tier` remains ingestion/provenance metadata. `CORE` and `BACKGROUND` are both eligible if they satisfy the serving contract.

Card, programme, category, offer-type, merchant, issuer, and text filters apply only when the user explicitly supplies them.

### 6.2 Freshness semantics

Add `offer.last_observed_at timestamp`:

- Live feed: the transaction time at which the offer was successfully observed in a successful source response.
- CSV/admin import: the successful import transaction time.
- `last_verified_at`: retained as the source-stated publication/verification date for provenance.
- Freshness SQL uses `last_observed_at`.
- Legacy rows temporarily fall back to `last_verified_at` until backfilled.

Serving predicate:

```sql
o.status = 'ACTIVE'
AND o.source_url IS NOT NULL
AND COALESCE(o.last_observed_at, o.last_verified_at)
    >= now() AT TIME ZONE 'UTC' - interval '7 days'
```

This fixes `KSA_VOUCHER_BANK` without special-casing its source: an old `pubDate` does not make a currently returned feed item unobserved. If the source fails, `last_observed_at` is not advanced, so its offers age out normally.

Tests must prove both directions:

- Old source date plus successful current fetch is servable.
- Failed fetch does not refresh freshness.

### 6.3 Redirect handling

`FeedHttpClient`/`WebFeedClient` will follow safe HTTP redirects explicitly:

- Maximum 3 hops.
- Only `http`/`https` schemes.
- Validate every target through `SourceUrlPolicy`.
- Reject credentials in redirect URLs.
- In production, reject loopback, link-local, and private-address targets unless explicitly allowlisted for tests.
- Reapply timeout and maximum-byte limits after every hop.
- Log original URL, final URL, status chain, and source ID; never log tokens.
- Emit `mfg_feed_redirects_total{source,status}`.

`SAUDI_CAR_OFFERS` gets a recorded fixture test for `301 -> 200`, redirect loop, invalid scheme, and oversized redirected response. The configured canonical URL should also be updated if the provider documents a permanent destination.

### 6.4 Duplicate policy

The existing dedupe key can collapse distinct offers when title is omitted. Add `offer.dedupe_key_v2`:

- SHA-256 over normalized merchant/brand, channel, market, country, city, title, benefit type/value, promo code, validity window, and eligibility fingerprint.
- Exact canonical duplicates only.
- Different titles, windows, promo codes, or eligibility rules remain distinct.
- `dedupe_key_v2` is the serving dedupe key; old `dedupe_key` remains for compatibility.

`source_priority` chooses the canonical provenance winner for an exact duplicate and acts as a late deterministic tie-breaker. It is not an eligibility filter or primary ranking input.

### 6.5 Ranking

Repository queries must not apply the response `LIMIT` before ranking and source diversification.

Comparator order:

1. Explicit branch match.
2. Explicit city match.
3. Exact brand/merchant match.
4. Exact product/business-name match.
5. Product/category-compatible match.
6. Unanchored online offer.
7. Unmatched non-online offer (no nearby business match).
8. Text relevance: exact merchant/brand > title token > summary token.
9. Freshness bucket: `0–24h`, `1–3d`, `3–7d`.
10. Distance to anchor ascending.
11. Confidence descending.
12. `source_priority` ascending.
13. `source_id` ascending, then `offer.id` ascending.

Freshness buckets prevent date-only ties and avoid allowing a few hours of recency to overwhelm strong local relevance.

### 6.6 Source diversity

After filtering and sorting, apply a per-source quota:

```text
perSourceQuota = max(1, ceil(limit / 3))
```

- A source may contribute at most `perSourceQuota` rows during the diversified pass.
- Fill remaining slots from the highest-ranked unused candidates.
- If fewer sources or fewer candidates exist, fill normally.
- Diversity applies when at least two eligible sources remain after user filters.
- A restrictive merchant/brand/text query may legitimately match only one source; do not add irrelevant offers merely to satisfy diversity.

Examples:

- `limit=6`: at most 2 rows per source, therefore at least 3 sources when available.
- `limit=50`: at most 17 rows per source.
- `limit=120`: at most 40 rows per source.

The response limit is shared across `nearby`, `online`, and `unmatched`; it is not applied independently to each group.

### 6.6.1 Pagination and stream semantics

- The service builds **one global ranked candidate stream** of all eligible, deduped offers, applies the source-quota diversity pass **once to that full stream** (quota computed from the requested `limit`: `max(1, ceil(limit/3))`), then slices `[offset, offset + limit)`.
- The sliced page is partitioned into the response groups: `nearby` (matched), `online` (unanchored online), `unmatched` (unmatched non-online). A later page may therefore add rows to any of the three arrays; clients append each array in order.
- `offset` is a global stream offset, not a per-group offset. Filter or sort changes reset `offset` to 0. `limit` clamps to `1..200`, `offset` clamps to `0..2000`.
- `total` is the count of offers in the filtered stream after dedupe, independent of `limit`/`offset`; `hasMore = offset + returned < total`; `nextOffset = offset + returned`.
- Because the quota is derived from `limit`, paging stability is guaranteed for a fixed page size; changing page size starts a fresh ordering.
- The repository must not apply `LIMIT` to eligibility/rank inputs; it returns candidates up to a safe cap (e.g. 2 000 rows with the indexed eligibility predicate, or a candidate table for large sets), and the service performs ranking, diversity, slicing and grouping.

### 6.7 Market semantics

Market is an explicit offer restriction, not an implicit KSA filter.

- `GLOBAL` or null: visible in every market.
- `GCC`: visible when the resolved country is BH, QA, KW, AE, OM, or SA.
- `COUNTRY`: visible only when `offer.country_code` equals the resolved country.
- `country_code` on a `GLOBAL` offer is provenance, not a restriction.
- Request `countryCode` may override coordinate-derived country after validation.
- If country cannot be resolved, only global/default offers are shown and the response reports `marketResolved: false`.

Normal UI geolocation denial falls back to the existing Riyadh default with a visible approximation notice, so country resolution remains deterministic.

## 7. Nearby-business matching

### 7.1 Provider decision

**Selected:** a pluggable `NearbyBusinessProvider` with:

1. Internal `branch` registry, always enabled.
2. Optional OpenStreetMap Overpass POI lookup, cached in PostGIS.
3. Stale-cache and internal-only degradation.

**Rejected:**

- Internal branches only: cannot satisfy the Lulu thesis with the current 40-branch dataset.
- Paid Places API: adds credentials, billing, and a new external dependency.
- Uncached Overpass calls: violates provider usage expectations and creates poor latency.

### 7.2 Business sources

`NearbyBusinessService` returns normalized `BusinessPlace` records from:

- Internal branches, preferred when equivalent OSM places exist.
- OSM nodes, ways, and relations with names and relevant tags:
  - `shop`
  - `amenity` such as restaurant, cafe, fast_food, school, college, cinema
  - `office`
  - `leisure`
  - `craft`
- OSM `brand`, `name`, `website`, `contact:website`, address, and category tags.

Overpass query shape:

```overpass
[out:json][timeout:4];
nwr["name"]["shop"](bbox);
nwr["name"]["amenity"~"restaurant|cafe|fast_food|school|college|cinema|..."](bbox);
nwr["name"]["office"](bbox);
out center tags;
```

Only the bounding box intersecting the user's radius is queried. Tests use recorded JSON fixtures; no test reaches the network.

### 7.3 Normalization and aliases

Add `BrandNormalizer`:

- Lowercase English.
- Remove punctuation, legal suffixes, and repeated whitespace.
- Normalize Arabic diacritics, alef variants, ya variants, and ta marbuta.
- Preserve meaningful digits and model tokens.
- Apply locale-aware aliases such as `Lulu`, `LuLu`, `لولو`, and `Lulu Hypermarket`.
- Match website hosts after stripping `www`, protocol, path, and tracking parameters.

Aliases are data, not scattered Java conditionals.

### 7.4 Match signals and confidence

| Priority | Signal                                                       | Tier               | Confidence | Pin allowed                 |
| -------- | ------------------------------------------------------------ | ------------------ | ---------: | --------------------------- |
| 1        | `offer.branch_id` matches branch and branch is within radius | `BRANCH`           |       1.00 | Yes                         |
| 2        | Explicit `city_key` resolved for user point                  | `CITY`             |       0.95 | Yes, city anchor            |
| 3        | Exact normalized merchant/brand/alias match                  | `BRAND`            |       0.90 | Yes                         |
| 4        | Product term equals business name/brand token                | `PRODUCT_EXACT`    |       0.85 | Yes                         |
| 5        | Merchant/OSM website host match                              | `WEBSITE`          |       0.80 | Yes                         |
| 6        | Product term compatible with business category               | `PRODUCT_CATEGORY` |       0.60 | Yes, lower-confidence label |
| 7        | Generic keyword only                                         | `KEYWORD`          |       0.20 | No                          |
| 8        | No match                                                     | `NONE`             |       0.00 | No                          |

Examples of compatible product/category rules (all using taxonomy v1 codes):

- Milk, rice, coffee, groceries → `food_drink.grocery` / `shopping.marketplace`.
- iPhone, laptop, headphones → `shopping.electronics`.
- Burger, pizza, coffee → `food_drink.dining` / `food_drink.cafe`.
- School supplies → `education_family.schools` / `shopping.kids_products`.
- Car tyres, oil, accessories → `automotive.maintenance`.

`brand_registry.category_code`, `business_place.category_code`, and the compatibility rules all use **taxonomy v1 codes**. OSM tags are translated through a static mapping table in code (e.g. `shop=supermarket → food_drink.grocery`, `amenity=restaurant → food_drink.dining`, `amenity=cafe → food_drink.cafe`, `shop=electronics → shopping.electronics`, `amenity=school → education_family.schools`, `amenity=pharmacy → health_beauty.pharmacy`, `shop=car_repair → automotive.maintenance`, `shop=clothes → shopping.fashion`); unmapped tags map to the closest mapped parent or `other.general`.

Generic keywords affect text ranking only. They never create a map anchor.

### 7.5 Explicit branch and city semantics

- `branch_id` present: only that branch may satisfy the offer. Other branches of the same brand do not count.
- `city_key` present: the user point must resolve to that city. The query radius does not broaden the restriction.
- Both present: both must pass.
- Branch restriction outside radius: exclude the offer.
- City restriction outside city: exclude the offer.
- City restriction inside city: include; anchor at a matching nearby business if one exists, otherwise at the city centroid with `anchorType=CITY`.
- No explicit branch/city: use brand/product/website/category matching.

City resolution uses `city_boundary` point-in-polygon when available. For registry cities without a boundary, use the nearest CityRegistry centre within a configurable 15 km fallback and report `restrictionMatch=CITY_CENTRE_PROXIMITY`. The user point is tested; the search radius is never used as city membership.

Country resolution for market gating continues to use the existing `GeoMarketResolver` approximate GCC bounding boxes — no country polygons are introduced. `city_boundary` is seeded from a bundled simplified GeoJSON of the 23 CityRegistry cities derived from OpenStreetMap administrative boundaries (ODbL, attributed) and loaded by a Liquibase seed/loader; missing boundaries fall back to the 15 km centre rule. No runtime external call is needed for boundaries.

### 7.6 No-match behaviour

- Matched offers enter `nearby`, including matched `ONLINE` offers.
- Unmatched `ONLINE` offers enter `online`.
- Unmatched non-online offers enter `unmatched`.
- Browse cards display all three groups.
- Home map pins only `nearby`.
- Unmatched offers retain normal cards and detail pages; they never receive synthetic coordinates.

### 7.7 Anchor selection

One offer gets one primary pin to avoid clutter:

1. Explicit branch.
2. Nearest exact brand business.
3. Nearest product/website match.
4. City centroid for city-only offers.

`OfferSummary.match` includes:

```json
{
  "method": "BRAND",
  "reasonCode": "NEARBY_BRAND",
  "confidence": 0.9,
  "restriction": "NONE",
  "anchor": {
    "type": "BUSINESS",
    "businessPlaceId": 4812,
    "nameEn": "LuLu",
    "nameAr": "لولو",
    "latitude": 24.7121,
    "longitude": 46.6732,
    "source": "OSM"
  },
  "distanceMetres": 820
}
```

Map pins at the same business are clustered. The popup shows up to three offers and a link to the filtered browse list.

### 7.8 Cache, rate limits, and failure degradation

Grid:

- Cell size: `0.05°`.
- Key: integer `grid_x`, `grid_y`.
- Fresh TTL: 24 hours.
- Stale retention: 7 days.
- One Overpass request may cover the full radius bounding box; all intersected cells are stamped with the result.
- Single-flight per bounding-box key prevents duplicate concurrent requests.

Limits:

- 1 concurrent Overpass request per instance.
- Minimum 2 seconds between request starts.
- Maximum 120 requests/hour/instance.
- Connect timeout 1 second; total timeout 4 seconds.
- Respect `429` and `504` plus `Retry-After`.
- Circuit opens after 5 failures in 5 minutes; half-open probe after 60 seconds.

Degradation order:

1. Fresh cached places.
2. Internal branches plus stale cached places.
3. Internal branches only.
4. Unmatched online cards with no map pins.

A provider failure never fails the offer search.

### 7.9 OSM license and attribution

- Display `© OpenStreetMap contributors` on the map whenever an OSM anchor is used.
- Link to `https://www.openstreetmap.org/copyright`.
- Preserve `osm_type` and `osm_id` for traceability.
- Display OSM attribution on offer detail when the anchor came from OSM.
- Do not store raw user queries; store coarse grid cells only.
- Delete stale POI rows after 7 days unless refreshed.
- Production enablement remains optional pending owner acceptance of ODbL obligations.

## 8. Persistence design

All changes are additive Liquibase migrations.

### 8.1 Offer and merchant columns

| Column                   | Type          | Notes                                |
| ------------------------ | ------------- | ------------------------------------ |
| `offer.last_observed_at` | `timestamp`   | Successful observation time; indexed |
| `offer.taxonomy_version` | `integer`     | Classifier version                   |
| `offer.dedupe_key_v2`    | `varchar(64)` | Exact-duplicate key                  |
| `merchant.brand_key`     | `varchar(64)` | Nullable canonical brand link        |

Indexes:

- `ix_offer__serving(status, last_observed_at, market_scope, country_code)`
- `ix_offer__dedupe_v2(dedupe_key_v2)`
- `ix_offer__merchant(merchant_id)`
- `ix_offer__source_freshness(source_id, last_observed_at DESC)`

### 8.2 Taxonomy tables

```text
taxonomy_term
  code varchar(64) PK
  dimension varchar(16)          -- DOMAIN | OFFER_TYPE
  parent_code varchar(64) FK -> taxonomy_term.code
  label_en varchar(128)
  label_ar varchar(128)
  sort_order integer
  active boolean
  unique(dimension, parent_code, code)

offer_taxonomy_term
  offer_id bigint FK -> offer.id
  term_code varchar(64) FK -> taxonomy_term.code
  confidence numeric(4,3)
  derived_by varchar(24)         -- SOURCE | RULES | BACKFILL
  taxonomy_version integer
  is_primary boolean
  PK(offer_id, term_code)
```

Indexes:

- `ix_offer_taxonomy_term__term(term_code, offer_id)`
- `ix_offer_taxonomy_term__offer(offer_id)`

Semantics:

- `offer_taxonomy_term` stores the terms assigned to an offer (normally leaf terms). Ancestor terms are **derived** from `taxonomy_term.parent_code` (recursive CTE / closure expansion in the repository); they are not duplicated as rows.
- Exactly one `DOMAIN` row per offer has `is_primary = true` (the offer's primary category); all `OFFER_TYPE` rows have `is_primary = false`.
- Facet counts count **distinct offers**: an offer with multiple terms in a dimension counts once under each matching term/ancestor; an offer with several terms under one parent counts once under that parent.
- Facet counts include **all active terms**, including zero-count entries, so the UI can render disabled options; percentages/zero options come from `GET /api/public/offers/taxonomy` (section 10.3).

### 8.3 Brand and match tables

```text
brand_registry
  brand_key varchar(64) PK
  canonical_name_en varchar(160)
  canonical_name_ar varchar(160)
  category_code varchar(64)
  active boolean

brand_alias
  brand_key varchar(64) FK -> brand_registry.brand_key
  alias_norm varchar(160)
  locale varchar(8)              -- en | ar | any
  match_type varchar(16)         -- EXACT | TOKEN
  priority integer
  PK(brand_key, alias_norm, locale)

offer_brand
  offer_id bigint FK -> offer.id
  brand_key varchar(64) FK -> brand_registry.brand_key
  evidence varchar(24)           -- MERCHANT | TITLE | ALIAS | SOURCE
  confidence numeric(4,3)
  PK(offer_id, brand_key)

offer_match_term
  offer_id bigint FK -> offer.id
  term_norm varchar(120)
  term_type varchar(16)          -- PRODUCT | BRAND | KEYWORD
  weight integer
  source_field varchar(32)
  PK(offer_id, term_norm, term_type)
```

Indexes:

- `ix_brand_alias__norm(alias_norm, locale)`
- `ix_offer_brand__brand(brand_key, offer_id)`
- `ix_offer_match_term__term(term_norm, term_type)`

### 8.4 Nearby-business tables

```text
business_place
  id bigserial PK
  branch_id bigint FK -> branch.id, unique
  osm_type char(1)
  osm_id bigint
  name_en varchar(255)
  name_ar varchar(255)
  normalized_name varchar(255)
  brand_key varchar(64) FK -> brand_registry.brand_key
  category_code varchar(64)
  website_host varchar(255)
  address_text varchar(512)
  city_key varchar(64)
  latitude double precision
  longitude double precision
  geom geography(Point, 4326)
  source varchar(16)             -- INTERNAL | OSM
  first_seen_at timestamp
  last_seen_at timestamp
  expires_at timestamp
  unique(source, osm_type, osm_id)

nearby_grid_cell
  grid_x integer
  grid_y integer
  provider varchar(16)
  status varchar(16)             -- FRESH | STALE | ERROR
  fetched_at timestamp
  expires_at timestamp
  result_count integer
  last_error_code varchar(64)
  PK(grid_x, grid_y, provider)

city_boundary
  city_key varchar(64) PK
  boundary geography(MultiPolygon, 4326)
  source varchar(32)
  fetched_at timestamp
```

Indexes:

- `ix_business_place__geom` GIST
- `ix_business_place__brand(brand_key)`
- `ix_business_place__city(city_key)`
- `ix_business_place__expiry(expires_at)`
- `ix_nearby_grid_cell__expiry(expires_at)`
- `ix_city_boundary__boundary` GIST

### 8.5 Liquibase files

Proposed changelogs:

- `20261229120000_offer_observation_and_dedupe.xml`
- `20261229121000_offer_taxonomy.xml`
- `20261229122000_nearby_business_matching.xml`

Register all three in `src/main/resources/config/liquibase/master.xml`.

## 9. Taxonomy v1

### 9.1 Domain terms

Domains are multi-valued. Parent selection includes descendants.

| Code                               | Parent             | English               | Arabic              |
| ---------------------------------- | ------------------ | --------------------- | ------------------- |
| `food_drink`                       | —                  | Food & drink          | الطعام والشراب      |
| `food_drink.dining`                | `food_drink`       | Dining                | المطاعم             |
| `food_drink.cafe`                  | `food_drink`       | Cafes                 | المقاهي             |
| `food_drink.bakery`                | `food_drink`       | Bakeries              | المخابز             |
| `food_drink.grocery`               | `food_drink`       | Groceries             | البقالة             |
| `shopping`                         | —                  | Shopping              | التسوق              |
| `shopping.fashion`                 | `shopping`         | Fashion               | الأزياء             |
| `shopping.electronics`             | `shopping`         | Electronics           | الإلكترونيات        |
| `shopping.marketplace`             | `shopping`         | Marketplaces          | المتاجر الإلكترونية |
| `shopping.home_goods`              | `shopping`         | Home goods            | مستلزمات المنزل     |
| `shopping.kids_products`           | `shopping`         | Kids products         | منتجات الأطفال      |
| `shopping.general`                 | `shopping`         | General shopping      | تسوق عام            |
| `education_family`                 | —                  | Education & family    | التعليم والأسرة     |
| `education_family.schools`         | `education_family` | Schools               | المدارس             |
| `education_family.classes`         | `education_family` | Classes               | الدورات             |
| `education_family.kids_activities` | `education_family` | Kids activities       | أنشطة الأطفال       |
| `education_family.family_services` | `education_family` | Family services       | خدمات الأسرة        |
| `automotive`                       | —                  | Automotive            | السيارات            |
| `automotive.car_deals`             | `automotive`       | Car offers            | عروض السيارات       |
| `automotive.maintenance`           | `automotive`       | Maintenance           | الصيانة             |
| `automotive.fuel`                  | `automotive`       | Fuel                  | الوقود              |
| `automotive.general`               | `automotive`       | General automotive    | سيارات عام          |
| `travel`                           | —                  | Travel                | السفر               |
| `travel.flights`                   | `travel`           | Flights               | الطيران             |
| `travel.hotels`                    | `travel`           | Hotels                | الفنادق             |
| `travel.experiences`               | `travel`           | Experiences           | التجارب             |
| `travel.general`                   | `travel`           | General travel        | سفر عام             |
| `health_beauty`                    | —                  | Health & beauty       | الصحة والجمال       |
| `health_beauty.pharmacy`           | `health_beauty`    | Pharmacy              | الصيدليات           |
| `health_beauty.fitness`            | `health_beauty`    | Fitness               | اللياقة             |
| `health_beauty.personal_care`      | `health_beauty`    | Personal care         | العناية الشخصية     |
| `health_beauty.general`            | `health_beauty`    | General health        | صحة عامة            |
| `entertainment`                    | —                  | Entertainment         | الترفيه             |
| `entertainment.cinema`             | `entertainment`    | Cinema                | السينما             |
| `entertainment.events`             | `entertainment`    | Events                | الفعاليات           |
| `entertainment.attractions`        | `entertainment`    | Attractions           | المعالم             |
| `entertainment.general`            | `entertainment`    | General entertainment | ترفيه عام           |
| `telecom`                          | —                  | Telecom               | الاتصالات           |
| `telecom.mobile`                   | `telecom`          | Mobile                | الجوال              |
| `telecom.internet`                 | `telecom`          | Internet              | الإنترنت            |
| `telecom.bundles`                  | `telecom`          | Bundles               | الباقات             |
| `telecom.general`                  | `telecom`          | General telecom       | اتصالات عامة        |
| `finance`                          | —                  | Finance               | المالية             |
| `finance.banking`                  | `finance`          | Banking               | الخدمات المصرفية    |
| `finance.cards`                    | `finance`          | Cards                 | البطاقات            |
| `finance.payments`                 | `finance`          | Payments              | المدفوعات           |
| `finance.general`                  | `finance`          | General finance       | ماليه عامة          |
| `home_services`                    | —                  | Home services         | خدمات المنزل        |
| `home_services.home`               | `home_services`    | Home                  | المنزل              |
| `home_services.maintenance`        | `home_services`    | Maintenance           | الصيانة             |
| `home_services.cleaning`           | `home_services`    | Cleaning              | التنظيف             |
| `home_services.utilities`          | `home_services`    | Utilities             | الخدمات             |
| `home_services.general`            | `home_services`    | General services      | خدمات عامة          |
| `other`                            | —                  | Other                 | أخرى                |
| `other.general`                    | `other`            | General               | عام                 |

### 9.2 Legacy enum mapping

| Existing `OfferCategory` | Default v1 term                                                           |
| ------------------------ | ------------------------------------------------------------------------- |
| `DINING`                 | `food_drink.dining`                                                       |
| `GROCERY`                | `food_drink.grocery`                                                      |
| `SHOPPING`               | `shopping.general` only with shopping evidence; otherwise `other.general` |
| `ENTERTAINMENT`          | `entertainment.general`                                                   |
| `TRAVEL`                 | `travel.general`                                                          |
| `AUTOMOTIVE`             | `automotive.general`                                                      |
| `TELECOM`                | `telecom.general`                                                         |
| `EDUCATION`              | `education_family.schools` or `.classes` by keywords                      |
| `FINANCE`                | `finance.general`                                                         |
| `HEALTH`                 | `health_beauty.general`                                                   |
| `BEAUTY`                 | `health_beauty.personal_care`                                             |
| `HOME`                   | `home_services.home`                                                      |
| `FAMILY`                 | `education_family.family_services`                                        |
| `SERVICES`               | `home_services.general`                                                   |
| `OTHER`                  | `other.general`                                                           |

### 9.3 Offer-type terms

| Code            | Derivation                                                            |
| --------------- | --------------------------------------------------------------------- |
| `card_offer`    | CARD eligibility or linked card product                               |
| `membership`    | PROGRAMME eligibility, programme link, or explicit membership wording |
| `coupon_code`   | Non-blank promo code                                                  |
| `discount`      | PERCENT, FIXED_AMOUNT, or PROMO_PRICE benefit                         |
| `cashback`      | CASHBACK benefit                                                      |
| `free_delivery` | FREE_DELIVERY benefit                                                 |
| `bogo`          | BOGO benefit                                                          |
| `free_item`     | FREE_ITEM benefit                                                     |
| `bundle`        | BUNDLE benefit                                                        |
| `upgrade`       | UPGRADE benefit                                                       |
| `trial`         | TRIAL benefit                                                         |
| `points`        | POINTS benefit                                                        |
| `other`         | OTHER or no stronger type evidence                                    |

Offer types are multi-valued: a coupon code may also be `discount`, `cashback`, or `card_offer`.

### 9.4 Classification pipeline

Replace first-match `SHOPPING` fallback with weighted classification:

1. Explicit source category, when valid.
2. Structured fields: benefit type, promo code, eligibility, merchant category.
3. English/Arabic title and summary lexicon.
4. Merchant/brand category.
5. `other.general` with low confidence.

Rules:

- Maximum 3 domain terms per offer.
- Maximum 4 offer-type terms per offer.
- Keep terms scoring at least 0.55; always keep one primary term.
- Store classifier version on each derived row.
- Recompute inside `OfferImportService` after upsert.
- Recompute stale versions during the existing lifecycle pass.
- Never overwrite a future manual override; manual override UI is out of scope.

### 9.5 i18n

Add `mfg-offerTaxonomy.json` in both locales:

```text
mfgApp.OfferTaxonomy.food_drink
mfgApp.OfferTaxonomy.food_drink.grocery
mfgApp.OfferTaxonomy.card_offer
mfgApp.OfferTaxonomy.coupon_code
```

Browse/home strings live in `mfgBrowse.json` and `mfgHome.json`, including:

```text
mfgBrowse.filters.title
mfgBrowse.filters.domain
mfgBrowse.filters.offerType
mfgBrowse.filters.clearAll
mfgBrowse.radius.label
mfgBrowse.results.showing
mfgBrowse.location.fallback
mfgBrowse.insights.title
mfgBrowse.insights.banks
mfgBrowse.insights.stores
mfgBrowse.insights.categories
mfgBrowse.insights.offerTypes
mfgBrowse.match.nearbyBrand
mfgBrowse.match.nearbyProduct
mfgBrowse.match.cityOffer
mfgBrowse.attribution.osm
```

## 10. API contract

### 10.1 Nearby search

`GET /api/offers/nearby`

| Parameter         |  Default | Rules                                                       |
| ----------------- | -------: | ----------------------------------------------------------- |
| `lat`, `lon`      | required | Valid WGS84 coordinates                                     |
| `radius`          |  `10000` | Metres; clamp `1000..50000`                                 |
| `limit`           |     `50` | Clamp `1..200`                                              |
| `offset`          |      `0` | Non-negative; used by browse load-more                      |
| `category`        |        — | Comma-separated taxonomy codes; parents include descendants |
| `categories`      |        — | Deprecated enum alias; mapped to v1 terms                   |
| `offerTypes`      |        — | Comma-separated offer-type codes                            |
| `q`               |        — | Existing text search                                        |
| `cardProductIds`  |        — | Explicit user filter only                                   |
| `eligibilityKind` |        — | Explicit user filter only                                   |
| `merchantIds`     |        — | Comma-separated merchant IDs                                |
| `brandKeys`       |        — | Comma-separated canonical brand keys                        |
| `issuers`         |        — | Comma-separated issuer codes                                |
| `countryCode`     |        — | Optional validated override                                 |

Response additions:

```json
{
  "nearby": [],
  "online": [],
  "unmatched": [],
  "centreLatitude": 24.7121,
  "centreLongitude": 46.6732,
  "radiusMetres": 10000,
  "total": 342,
  "returned": 50,
  "hasMore": true,
  "nextOffset": 50,
  "marketResolved": true,
  "resolvedCountry": "SA",
  "taxonomyVersion": 1,
  "applied": {
    "category": ["food_drink"],
    "offerTypes": ["coupon_code"],
    "merchantIds": [],
    "issuers": []
  },
  "facets": {
    "domain": [{ "code": "food_drink.grocery", "count": 84 }],
    "offerType": [{ "code": "coupon_code", "count": 126 }]
  }
}
```

`OfferSummary` additions:

- `lastObservedAt`
- `categoryPaths`: array of root-to-leaf code arrays
- `categoryTerms`: array of `{code, dimension, confidence, isPrimary}`
- `offerTypes`: array of codes
- `brandKey`
- `match`: object described in section 7.7
- `anchorType`: `BRANCH | BUSINESS | CITY | NONE`
- `distanceMetres`: distance to anchor, null when unmatched

The existing `nearby` and `online` fields remain compatible. `unmatched` is additive. Page slicing follows section 6.6.1: one global ranked stream sliced by `offset`/`limit`, then partitioned into `nearby`, `online`, `unmatched`.

Feature-flag behaviour:

- Serving-contract fixes (§6.2 `last_observed_at`, §6.3 redirects, §6.4 `dedupe_key_v2`, §6.5/6.6 ranking + diversity, §6.7 market semantics) are **unconditional bug fixes** — no feature flag — and ship first.
- `mfg.features.taxonomy`: when false, the new taxonomy columns/tables remain present but every offer's taxonomy fields are empty; `category`/`offerTypes` filters return HTTP 400 (`errorKey: taxonomy_disabled`); `/api/public/offers/taxonomy` returns 404.
- `mfg.features.nearby-business-matching`: when false, serving uses the old two-group behaviour — `nearby` = branch-nearby + city-scoped non-online offers, `online` = online offers, `unmatched` = empty array; each offer's `match` is null and `anchorType` is `NONE`.
- `mfg.features.insights`: when false, `/api/offers/insights` returns 404; the browse page hides the insights section.
- Base `application.yml` keeps flags `false`; `application-dev.yml`/`application-prod.yml` turn on taxonomy, matching (internal branch + brand matching) and insights after migration/backfill; Overpass remains its own opt-in kill switch (`MFG_NEARBY_OVERPASS_ENABLED`).

### 10.2 Insights

`GET /api/offers/insights` (optional `countryCode` query parameter only; no `lat`/`lon`/`radius`)

Insights are **global aggregates over all servable-active offers across all markets** — the owner's "all aggregate" decision. They ignore location, radius, user filters, pagination, and market gating; an optional `countryCode` narrows the aggregate to offers whose effective country matches (provenance or explicit restriction) for callers that want a single-market view.

```json
{
  "scope": "ALL_ACTIVE",
  "asOf": "2026-12-29T18:40:00Z",
  "totalOffers": 307,
  "totalStores": 143,
  "totalIssuers": 9,
  "banks": [{ "issuer": "SAIB", "offerCount": 18, "cardCount": 4 }],
  "stores": [
    {
      "merchantId": 42,
      "merchantSlug": "lulu",
      "brandKey": "lulu",
      "nameEn": "LuLu",
      "nameAr": "لولو",
      "offerCount": 7
    }
  ],
  "categories": [{ "code": "food_drink.grocery", "offerCount": 58 }],
  "offerTypes": [{ "code": "coupon_code", "offerCount": 121 }]
}
```

Rules:

- "Active" means servable-active: `status = ACTIVE`, unexpired, freshly observed (per §6.2). No location, channel, dataset-tier, eligibility, or market gate applies.
- Count distinct canonical offers (after dedupe).
- **Banks/issuers:** an offer is attached to an issuer via its `eligibility_rule` card-product join (`card_product.issuer`) or `eligibility_rule.card_issuer`; offers without card linkage do not count toward any bank. Multi-issuer offers count once under each issuer; `cardCount` is the number of distinct card products linked to that issuer's counted offers; bank counts do not sum to `totalOffers`.
- **Stores:** grouped by canonical `brand_key` when present, otherwise by `merchant_id`. A brand spanning multiple merchant rows is one store row represented by its canonical brand key and primary merchant (lowest merchant id) for id/slug. `totalStores` is the number of store groups. Store names use the canonical brand's English/Arabic name when available.
- **Categories/offer types:** counts by taxonomy v1 term code (rolled up to term, counting distinct offers) — `categories` lists leaf and parent terms active in the aggregate, top entries sorted descending by count.
- Graphs remain global when a user changes result filters or radius.
- Cache the aggregate for 60 seconds (single key, or keyed by optional `countryCode`).
- Insights failure does not block search results (frontend hides the section).
- Click-through filters: bank bar applies `issuers=<issuer>`; store bar applies `brandKeys=<brandKey>` when present, otherwise `merchantIds=<merchantId>`; category bar applies `category=<code>`; offer-type bar applies `offerTypes=<code>`.

### 10.3 Taxonomy metadata

`GET /api/public/offers/taxonomy`
Returns the active taxonomy terms for both dimensions (order by dimension, `sort_order`, code): `code`, `dimension`, `parentCode`, `labelEn`, `labelAr`, `sortOrder`. Labels are also present client-side under `mfgApp.OfferTaxonomy.<code>`; this endpoint supplies the term tree for zero-count disabled options and stable ordering. Cached 60 seconds; 404 when taxonomy flag is off.

### 10.4 Offer detail and new fields

`GET /api/public/offers/{id}` (`OfferDetail`) is extended with taxonomy fields (`categoryTerms`, `categoryPaths`, `offerTypes`), `brandKey`, `lastObservedAt`, and optional match/anchor context. Because matching depends on user location, the detail endpoint accepts optional `lat`, `lon`, `radius` query parameters: when present it returns the same `match`/`anchorType`/`distanceMetres` object as the search result; when absent these fields are `null`/`NONE` and no synthetic anchor is produced. OSM attribution is shown on detail only when the supplied context yields an OSM anchor. The browse page passes the active search context to the detail request.

## 11. Frontend UX

### 11.1 Shared location and radius

Update `browse/location.ts`:

- `DEFAULT_RADIUS_M = 10000`.
- `MIN_RADIUS_M = 1000`.
- `MAX_RADIUS_M = 50000`.
- One shared `RadiusSlider` for home and browse.
- Visible label: `Within 10 km`.
- Slider: 1–50 km, step 1 km.
- API clamps remain the authority.

### 11.2 Browse-all layout

Desktop:

```text
Header: Nearby offers + location status + result total
Radius control: full width above results
Left rail: Domain facets / Offer-type facets / active filters
Main: Active chips -> insights strip -> results count -> card grid -> Load more
```

Mobile:

- Radius remains above results.
- Filters open in a accessible drawer.
- Active chips wrap horizontally.
- Insights stack vertically or scroll horizontally.
- Cards remain single-column.

Remove:

- `OfferViewToggle`.
- Map mode from browse.
- `LocationPicker` city dropdown.
- Persisted browse map/card preference.

Location denial fallback:

1. Last approved location in local storage, if present.
2. Riyadh default centre with a visible `Approximate area` notice.
3. "Use my location" retry action.
4. No city list.

### 11.3 Facet behaviour

New components:

- `FacetFilterPanel.tsx`
- `FacetGroup.tsx`
- `ActiveFilterChips.tsx`
- `RadiusSlider.tsx`
- `LocationFallbackNotice.tsx`

Rules:

- Multi-select checkboxes.
- OR within a dimension.
- AND across dimensions.
- Selecting a parent selects all descendants.
- Counts for a dimension apply the other dimension's active filters but not its own selections.
- Zero-count terms remain visible but disabled.
- Active chips remove individual filters.
- `Clear all` resets category, offer type, merchant, issuer, and text filters.
- Filter changes reset pagination.
- URL query string mirrors filters for shareable result pages.

### 11.4 Results and pagination

- Initial page size: 50.
- `Load more` appends 50 using `offset`.
- Display `Showing 50 of 342 offers`.
- Announce count changes through an ARIA live region.
- Use CSS `content-visibility: auto` on long card lists; no new virtualization dependency.
- Show skeleton cards while loading.
- Error state retains previous results and offers retry.
- Empty state suggests clearing filters or increasing radius.

### 11.5 Insights graphs

Graph set:

1. Banks/issuers by offer count.
2. Stores/merchants by offer count.
3. Domain categories by offer count.
4. Offer types by offer count.

Placement:

- Collapsible `Offer insights` section above results.
- Desktop: 2×2 responsive grid.
- Mobile: stacked compact bars.
- Each chart shows top 8 entries plus `Other`.
- Pure CSS/SVG horizontal bars; no chart library.
- Numeric labels are always visible.
- Accessible table or list alternative for screen readers.
- Clicking a bank, store, category, or type applies the corresponding filter and scrolls to results.
- Graph values do not change when paginating or applying result filters.

New components:

- `OfferInsights.tsx`
- `InsightBarChart.tsx`

### 11.6 Home map

`home/UserHome.tsx` and `OfferMap.tsx`:

- Keep map as the default home view.
- Request the shared 6-offer preview budget.
- Render every offer in `nearby`, including matched `ONLINE` brand/product offers.
- Never render `online` or `unmatched` as pins.
- Use the 50 km maximum slider.
- Cluster overlapping business anchors.
- Popup uses `ResultCard` plus match reason, distance, source credit, and OSM attribution when relevant.
- Below the map, show matched cards and a `More offers` section for unanchored online/unmatched offers.
- If no business matches exist, show the map with radius and an explanatory empty state; do not fabricate pins.

### 11.7 Offer card and detail

Add:

- Category breadcrumb/path.
- Offer-type badges.
- Brand name when available.
- Match reason:
  - `Nearby LuLu`
  - `Lulu brand match`
  - `Product match at nearby store`
  - `Riyadh city offer`
- Distance to matched business.
- Lower-confidence label for product/category matches.
- Existing source credit and license link remain mandatory.
- OSM attribution appears when the anchor came from OSM.

New component: `MatchReason.tsx`.

## 12. Testing and verification

### 12.1 Backend unit tests

- Freshness uses `last_observed_at`; source-stated date is provenance only.
- Failed source fetch does not refresh freshness.
- Expired, withdrawn, and stale offers are excluded.
- Global/default offers are visible; explicit GCC/country restrictions are honoured.
- Dataset tier, channel, and eligibility do not implicitly filter.
- Exact duplicates collapse; distinct titles/windows/promos remain.
- Source quota guarantees mixed sources at limits 6/50/120 when eligible.
- Ordering is deterministic under equal timestamps.
- Explicit branch/city restrictions override brand matches.
- Lulu alias matches English and Arabic.
- Product/category match is allowed; generic keyword alone is not.
- Overpass parser handles nodes, ways, relations, missing tags, and malformed records.
- Redirect tests cover 301, loops, invalid schemes, private targets, and size limits.
- Taxonomy tests cover all 15 legacy enums, Arabic text, multi-label output, and no blanket `SHOPPING` fallback.
- Insights count distinct offers and handle multi-issuer offers.

Suggested tests:

- `OfferEligibilityServiceTest`
- `OfferRankingServiceTest`
- `OfferMatchServiceTest`
- `BrandNormalizerTest`
- `OverpassResponseParserTest`
- `FeedRedirectPolicyTest`
- `OfferTaxonomyClassifierTest`
- `OfferInsightsServiceTest`

### 12.2 Backend integration tests

Use Testcontainers PostGIS; no live network.

- Liquibase migrations apply cleanly.
- Spatial radius and branch queries use SRID 4326.
- City point-in-polygon and centre fallback.
- Brand/product matching through real SQL.
- Facet counts and parent-category expansion.
- Insights aggregates over the full eligible set.
- Pagination returns stable `total`, `nextOffset`, and shared limit.
- Source-diverse results under same-day imports.
- Cache fresh/stale/error transitions.
- Concurrent identical lookups trigger one provider call.

Fixtures:

- `src/test/resources/fixtures/offers/lulu-coupon.json`
- `src/test/resources/fixtures/offers/explicit-branch.json`
- `src/test/resources/fixtures/offers/explicit-city.json`
- `src/test/resources/fixtures/offers/overpass-riyadh.json`
- `src/test/resources/fixtures/offers/saudicar-redirect.rss`

### 12.3 Frontend Vitest

- Browse has no map toggle or city list.
- Radius defaults to 10 km and cannot exceed 50 km.
- Location-denied fallback is labelled and retryable.
- OR-within/AND-across filters produce correct API params.
- Parent category selection expands descendants.
- Active chips and clear-all work.
- Result count and load-more state are correct.
- Graphs render accessible bars and apply filters.
- Home map includes matched online offers and excludes unmatched offers.
- No offer without an anchor becomes a pin.
- Card/detail show taxonomy, offer types, match reason, and attribution.
- English and Arabic snapshots/a11y checks pass.

### 12.4 Cypress

Extend existing `mfg` Cypress coverage with seeded data:

1. Lulu coupon appears when a Lulu business is inside the radius.
2. Explicit branch/city offer disappears outside its restriction.
3. Browse is cards-only and shows radius, count, facets, and graphs.
4. Home map shows grocery, dining, card, coupon, and membership offers when matched.
5. Location denial shows the fallback notice.

No e2e test may call Overpass or live feeds.

### 12.5 Commands

```powershell
npm run backend:unit:test --workspace mfg
npm run backend:integration:test --workspace mfg
npm run webapp:test --workspace mfg
npm run e2e:headless --workspace mfg
```

Integration tests require Docker/Testcontainers and are required for migration and spatial-query slices. CI remains the finish verifier for PR-bound unit/frontend tests and build.

## 13. Acceptance-criteria mapping

| Issue #115 criterion                           | Primary verification                                     |
| ---------------------------------------------- | -------------------------------------------------------- |
| Fresh returned, stale excluded                 | `OfferEligibilityServiceTest` + nearby IT                |
| Same-day small limit includes multiple sources | `OfferRankingServiceTest` + import IT at limits 6/50/120 |
| Lulu coupon without branch appears nearby      | `OfferMatchServiceTest` + Overpass fixture IT            |
| Explicit branch/city honoured                  | Match unit tests + PostGIS city/branch IT                |
| All offer kinds eligible and filterable        | Taxonomy unit tests + map/browse Vitest                  |
| Browse cards-only, radius, count, graphs       | Browse Vitest + Cypress                                  |
| SAUDI_CAR_OFFERS 301 fixed                     | `FeedRedirectPolicyTest` + local redirect fixture        |
| KSA_VOUCHER_BANK freshness addressed           | Observation/freshness unit and IT                        |
| Backend/frontend suites pass                   | Commands in section 12.5                                 |

## 14. Rollout and backfill

### Phase 1 — Additive backend

1. Apply Liquibase migrations.
2. Backfill `last_observed_at` from `last_verified_at`.
3. Backfill `dedupe_key_v2`.
4. Deploy with matching, taxonomy, insights, and Overpass flags off.
5. Existing APIs remain compatible.

### Phase 2 — Recompute and ingest

1. Import brand aliases through a versioned reference-data importer invoked by the existing lifecycle pass.
2. Run taxonomy recomputation in batches of 500.
3. Run the normal hourly offer import so live rows receive current `last_observed_at`.
4. Verify source counts and freshness exclusions.
5. Enable taxonomy and insights.

### Phase 3 — Nearby matching

1. Enable internal-branch matching.
2. Load city boundaries for supported cities.
3. Enable Overpass in dev with fixtures and cache metrics.
4. Enable in production only after rate, attribution, and ODbL review.
5. Keep Overpass kill switch immediately available.

### Phase 4 — Frontend

1. Deploy browse/home changes behind normal remote release.
2. Backend remains backward compatible during rollout.
3. Monitor errors and disable new UI paths if necessary.

### Rollback

- Disable `mfg.features.nearby-business-matching`.
- Disable `mfg.nearby.overpass`.
- Disable insights.
- Revert frontend remote to previous version.
- Keep additive schema and derived data; no destructive rollback migration.

## 15. Configuration and observability

Proposed properties:

```yaml
mfg:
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

Environment kill switch:

```text
MFG_NEARBY_OVERPASS_ENABLED=false
```

Metrics:

- `mfg_offers_servable_total`
- `mfg_offers_freshness_excluded_total{source}`
- `mfg_offer_search_source_distribution{source}`
- `mfg_offer_match_total{method}`
- `mfg_offer_unmatched_total{channel}`
- `mfg_overpass_cache_hit_total`
- `mfg_overpass_cache_miss_total`
- `mfg_overpass_request_duration_seconds`
- `mfg_overpass_circuit_state`
- `mfg_feed_redirects_total{source,status}`
- `mfg_offer_insights_duration_seconds`

Do not log raw latitude/longitude. Log coarse grid keys and country only.

## 16. Risks and mitigations

| Risk                             | Mitigation                                                                     |
| -------------------------------- | ------------------------------------------------------------------------------ |
| OSM coverage is uneven           | Internal branches plus aliases; visible match method; safe fallback            |
| ODbL obligations                 | Attribution, source IDs, retention limits, owner review before production      |
| Overpass rate limits             | Cache, single-flight, request budget, circuit breaker, stale fallback          |
| False-positive product matches   | Category compatibility rules, confidence threshold, lower-confidence label     |
| Generic keyword matches          | Never pin on generic keywords                                                  |
| Source diversity hurts relevance | Diversity only after explicit filters; comparator remains relevance-first      |
| Taxonomy misclassification       | Structured fields first, weighted rules, versioned lexicons, fixture eval set  |
| Aggregate queries are expensive  | Indexed eligibility columns, 60-second insights cache, no per-page aggregation |
| Location privacy                 | Coarse grid cache, no raw query logging, short stale retention                 |
| City boundaries incomplete       | Point-in-polygon first; labelled 15 km centre fallback                         |
| Migration/backfill load          | Additive schema, batched recompute, normal lifecycle import                    |

## 17. Open questions and builder-check calls

Builder-check clarifications settled in this document (no owner input needed):

- **Pagination/diversity stream:** one global ranked stream, diversity applied once over the stream, sliced by global `offset`/`limit`, then bucketed into `nearby`/`online`/`unmatched` (§6.6.1, §10.1).
- **Feature flags and Phase 1:** serving-contract fixes are unconditional; taxonomy/matching/insights are flagged with explicit disabled behaviour (§10.1).
- **Insights scope:** global over all servable-active offers, no location/radius params; optional `countryCode` narrows (§10.2).
- **Country/city resolution data:** country via existing `GeoMarketResolver` boxes; city boundaries seeded from bundled OSM-derived GeoJSON with 15 km centre fallback (§7.5).
- **Taxonomy storage/facets/metadata:** leaf term rows with derived ancestors, one primary domain, all active terms incl. zero counts, `GET /api/public/offers/taxonomy` (§8.2, §10.3).
- **Store/issuer grouping and click-through:** store groups by `brand_key` else `merchant_id`; banks only card-linked offers; click filters mapped in §10.2.
- **Matching vocabulary:** taxonomy v1 codes everywhere; OSM tags via static mapping table (§7.4).
- **Offer detail:** optional `lat`/`lon`/`radius` query params supply match/anchor context (§10.4).

Remaining owner-visible calls:

- **Overpass production enablement (owner acceptance needed):** keyless public OpenStreetMap Overpass API with ODbL attribution and cached/rate-limited usage. Internal-branch matching and brand matching ship first; Overpass is behind `MFG_NEARBY_OVERPASS_ENABLED` (dev enabled for verification, production opt-in after owner accepts ODbL attribution and public-instance usage).
- **Initial alias coverage:** start with the top 50 KSA/GCC brands from existing merchants and offers; expand from observed no-match data.
- **Arabic lexicon review:** ship a focused v1 lexicon and evaluate against imported Arabic titles before expanding.
- **City boundary coverage:** prioritize Riyadh, Jeddah, Dammam, Mecca, Medina, and existing CityRegistry entries; fallback remains explicit.

## 18. Work decomposition hint

1. **Observation, redirect, dedupe, and ranking fixes** — freshness semantics, 301 handling, v2 dedupe, source diversity.
2. **Taxonomy foundation** — schema, classifier, legacy mapping, facets, i18n.
3. **Nearby-business provider** — internal places, Overpass client, cache, rate limits, attribution.
4. **Matching engine and nearby API** — restrictions, aliases, product/category matching, anchors, response additions.
5. **Insights API** — banks, stores, categories, offer types, caching.
6. **Browse redesign** — cards-only layout, radius, facets, counts, pagination, graphs.
7. **Home map and offer presentation** — matched online pins, clustering, match reasons, card/detail additions.
8. **Backfill and rollout** — recompute, boundary loading, flags, metrics, verification.

The detailed TDD implementation plan should follow owner approval using `writing-plans`.
