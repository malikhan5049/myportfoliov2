# MFG Consumer Core — Public Browse (Plan 3a) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver the anonymous consumer browse surface for `mfg` end to end — generated entity endpoints locked to `ROLE_ADMIN` (D14), an enumerated public GET allowlist with per-IP token-bucket rate limiting (D6), a functional PostGIS `ST_DWithin`/GiST proof, the `dataset_tier` and D22 scoped-card schema + importer delta, a curated Riyadh/Khobar CORE seed with a derived contract test, a CORE-only browse/detail/catalogue API, and the gateway-wired microfrontend browse and offer-detail screens with D17 Arabic fallback, Vitest coverage and Cypress e2e.

**Architecture:** `mfg` stays a reactive WebFlux microservice and a federation remote of the gateway. Security is path-based in `SecurityConfiguration`: the public GET allowlist is defined once and runs before the generated `/api/<entity>/**` admin matchers, which run before `/api/**` `authenticated()`. Public reads use purpose-built controllers under `/api/public/**` (plus the existing Plan 2 `GET /api/offers/nearby`) backed by SQL in `repository/` (ArchUnit forbids repository → service). `Offer` gains `datasetTier` (CORE/BACKGROUND) and `EligibilityRule` gains pipe-list scope columns (`cardIssuer`, `cardNetwork`, `cardType`); only CORE, ACTIVE, non-expired offers are servable. The frontend adds a new unguarded `./browse` federation expose mounted at `/mfg/browse/*` before the authenticated `/mfg/*` splat; the remote renders its own results and detail routes with i18n in `en` and `ar-ly`.

**Tech Stack:** Java 21 / Spring Boot 4.1.1 WebFlux, Spring Data R2DBC + `DatabaseClient`, PostgreSQL 18 + PostGIS 3.6 (`postgis/postgis:18-3.6`), Liquibase, `org.apache.commons:commons-csv`, Caffeine (already a dependency), JUnit 5 + Testcontainers + Spring Security Test WebTestClient, Gradle wrapper. Frontend: React 19, react-router 8.3.1, redux-toolkit, axios, react-bootstrap 2.10.10 + Bootstrap 5.3.8, Vitest, Cypress, module federation via `mfg/module-federation.config.ts` and gateway wiring.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` (D5, D6, D7, D14, D17/D18/D19, D21, D22, G1, G7, Delivery sequence lines 404–417, Serving/perf lines 419–424, Testing lines 426–436); `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` (dataset tier, D22 columns, validation, demo core quotas, known data issues); Plan 2 as-built style: `docs/superpowers/plans/2026-12-14-mfg-offer-pipeline.md`.

## Task dependency and order note

Order: Task 1 (D14 admin lockdown + matrix contract test) → Task 2 (public allowlist) → Task 3 (rate limiting) → Task 4 (functional PostGIS test) → Task 5 (dataset_tier + D22 schema/importer delta) → Task 6 (seed curation + derived `CoreSeedContractTest`) → Task 7 (CORE-only search + browse filters + detail/catalogue API) → Task 8 (frontend public route + gateway wiring) → Task 9 (API client/slice/i18n) → Task 10 (browse results screen + Vitest) → Task 11 (offer detail + D17 fallback + Vitest) → Task 12 (Cypress e2e).

Seed curation (Task 6) is placed before CORE-only search (Task 7) rather than after it: once `BranchSpatialRepository` filters `dataset_tier = 'CORE'`, every existing search IT that imports the shipped seed returns zero rows until the curated CORE rows are in `mfg/src/main/resources/seed/`. Task 5 does not add the CORE predicate; Task 7 does. Each task leaves the suite green on its own.

## Settled decisions for Plan 3a

These are decisions the specs leave open; tasks implement them verbatim.

1. **Public allowlist (one place).** `SecurityConfiguration.PUBLIC_GET_PATTERNS` is the single ordered list, all `HttpMethod.GET` only:
   - `/api/offers/nearby` (existing Plan 2 custom controller, kept working)
   - `/api/public/offers/{id}` (purpose-built detail, includes eligibility + windows inline)
   - `/api/public/card-products`, `/api/public/card-products/{id}`
   - `/api/public/sale-seasons`, `/api/public/sale-seasons/{id}`
   Nothing under `commitments`, `commitment-items`, `savings-events`, `budget-envelopes`, `user-cards`, `preference-signals`, `usage-events`, `merchants`, `branches`, `eligibility-rules`, `offer-windows` is public. Generated entity base paths stay `ROLE_ADMIN`.
2. **Allowlist ordering.** Public GET matchers → `/api/admin/**` `ROLE_ADMIN` → generated `/api/<entity>/**` `ROLE_ADMIN` → `/api/**` `authenticated()`. Because `GET /api/offers/nearby` is public and non-GET `/api/offers/**` is admin, the public matcher must come first.
3. **D22 storage.** `eligibility_rule.card_issuer`, `card_network`, `card_type` are nullable `varchar(1024)` pipe-list strings (trimmed tokens joined by `|`). Matching is AND across non-empty fields, OR within a pipe list, case-insensitive against `card_product.issuer` / `network` / `type`; exact `card_product_id` matches directly; a CARD rule with neither product nor scope matches no my-cards filter (D2-5/D22).
4. **dataset_tier.** `dataset_tier` is `CORE | BACKGROUND`; empty CSV cell means `BACKGROUND`; column default and backfill `BACKGROUND`. Only `CORE`, `status='ACTIVE'`, non-expired offers are returned by search/detail; admin CRUD and importer see all rows.
5. **Browse filters.** API search query params keep Plan 2's `lat`, `lon`, `radius`, `eligibilityKind`, `cardProductId`, `limit`, and add repeatable/comma-capable `categories` (`OfferCategory` values), `q` (case-insensitive substring across title/summary/merchant names en/ar), `cardProductIds` (my-cards filter). Frontend chips map `Eat → {DINING, GROCERY}`, `Fun → {ENTERTAINMENT}`, `Shop → {SHOPPING}` and send `categories=DINING,GROCERY` etc. Deterministic ordering stays as existing SQL (`last_verified_at DESC, o.id` for online; nearest-branch distance ordering for nearby); no fit score is invented in 3a; D5 discount-zero input holds because missing prices contribute zero.
6. **Rate limiting defaults (configurable).** In-memory hard per-IP token bucket on allowlisted anonymous/public GET paths only: `mfg.rate-limit.enabled=true`, `mfg.rate-limit.capacity=60`, `mfg.rate-limit.refill-per-second=1.0`, `mfg.rate-limit.trusted-proxies` default empty (`List<String>` of CIDRs/IPs; only when remote address matches is the first hop of `X-Forwarded-For` used, otherwise remote address), `mfg.rate-limit.max-buckets=10000`, `mfg.rate-limit.idle-expiry=PT10M`. Rejection: HTTP `429`, `Retry-After` whole seconds (ceil), body `application/problem+json` (`status: 429`, `title: "Too Many Requests"`, `detail`), headers `RateLimit-Limit`, `RateLimit-Remaining`, `RateLimit-Reset` (seconds to full bucket). Soft per-key anonymous quotas are explicitly out of 3a — they belong to 3b / Plan 5 once anon keys exist.
7. **Seed curation is real research.** Curated CORE rows must be verified against published offer pages with real `source_url`, real prices, published Arabic only where Arabic is published, and real Khobar/Riyadh branch coordinates; never invent a value. Existing BACKGROUND rows remain calibration data. `last_verified_at` is the transcription date.
8. **Frontend public wiring.** New expose `./browse` → `./app/modules/browse/browse`; gateway route `/mfg/browse/*` mounted before `/mfg/*` and outside `PrivateRoute`. Admin entity screens under `/mfg/offer` etc. keep existing auth behaviour.

## Global Constraints

- **No card secrets, ever.** Card catalogue exposes product name, issuer, network, type, tier, image URL only — never a number, expiry or CVV.
- **No offer is servable without `source_url` and `last_verified_at`**, and on the consumer surface only `dataset_tier='CORE'`, `status='ACTIVE'`, non-expired offers are servable. BACKGROUND is importable for calibration/admin CRUD only.
- **Nothing is deleted.** A row missing from a run becomes `WITHDRAWN` scoped to the tiers in that run; `EXPIRED` is computed at read time. Re-import atomically replaces `offer_window` and `eligibility_rule` children.
- **Never hand-edit generated `*Resource.java`, generated repositories or generated `*ResourceIT.java` files.** The only generated-layer edits this plan allows are the entity field additions Task 5 requires by D3/D22 (`Offer.datasetTier`, `EligibilityRule.cardIssuer/cardNetwork/cardType`) plus the new `DatasetTier` enum; no other generated file changes. Never re-apply `mfg/mfg.jdl`; never regenerate the app. Fix generated-test failures in our own fixtures/assertions, never the test architecture.
- **Schema changes only in `src/main/resources/config/liquibase/changelog/`**, date-prefixed `yyyyMMddHHmmss_description.xml`, registered in `master.xml` before `<!-- jhipster-needle-liquibase-add-incremental-changelog -->`. No raw SQL in Java outside `repository/` classes.
- **Query contracts live in `repository`.** ArchUnit (`TechnicalStructureTest`) forbids Persistence → Service; all spatial, CORE, filter and detail SQL lives in `BranchSpatialRepository` / `OfferDetailRepository` (or another `repository/` class). `ReferenceDataRepository` remains select-only lookups.
- **Naive UTC timestamps.** `last_verified_at` and `valid_to` are `timestamp without time zone` holding UTC; every SQL predicate against now must use `now() AT TIME ZONE 'UTC'`, never plain `now()`.
- **Upsert key `(source_tier, offer_key)`**; imports are never scheduled; only admin endpoint and `--mfg.import.dir` runner. `SourceTier` stays provenance (`SEED | AFFILIATE | PARTNER | CARD_NETWORK`) and is not the dataset tier.
- **Gradle wrapper only** from `mfg/`: `.\gradlew.bat test --tests '<FQCN>'` (unit, excludes `*IT`), `.\gradlew.bat integrationTest --tests '<FQCN>'` (IT, Docker required). Before finishing the branch: `npm run backend:unit:test --workspace mfg` (whole integration suite). Frontend: `npm run webapp:test --workspace mfg`, gateway wiring: `npm run webapp:test --workspace gateway`, e2e: `npm run e2e:headless --workspace mfg`. PostGIS image stays `postgis/postgis:18-3.6` with `asCompatibleSubstituteFor("postgres")`. Keep `PostgisAvailabilityTest`.
- **Seed files:** curate in `docs/superpowers/specs/2026-12-13-mfg-seed/`, then copy byte-for-byte with `Copy-Item ... mfg/src/main/resources/seed/`; `SeedDriftGuardTest` must pass. Derived contract tests select rows by `dataset_tier='CORE'`; never maintain a frozen `offer_key` list. Do not weaken post-curation assertions to `>=`; pin the measured values and comment that they track the registry.
- **i18n / Arabic:** every UI string goes through i18n keys present in both `mfg/src/main/webapp/i18n/en/*.json` and `mfg/src/main/webapp/i18n/ar-ly/*.json`; never hardcode copy. `ar-ly` is the only Arabic locale; RTL comes from `translation.ts`. In `ar-ly`, never render an empty offer title: show English title plus the explicit D17 English-only badge when `title_ar` is null/blank; no screen may claim to be fully bilingual (D2-6 gate). No hardcoded strings, no Tailwind/query libraries; match existing react-bootstrap patterns.
- **Scope boundaries:** no anonymous writes, no anon key issuance, no merge endpoint in 3a (3b); no fit score beyond existing ordering; no map-first UI; no PWA work (Plan 5); no generated entity screen repurposing; admin entity UI/API behaviour preserved.
- **Branch/worktree:** commit on `feat/mfg-consumer-core`; one conventional commit per task; paths repo-relative. Run only targeted tests/linters during tasks and the full backend suite before branch hand-off.

## Review Focus

Five input classes this plan implies; each line is pinned to a test in the owning task.

1. **A signed-in non-admin still reaching a generated entity CRUD endpoint.** `/api/**` `authenticated()` must not shadow the per-entity `ROLE_ADMIN` pins, and the pinned path list must equal the generated resource classes. Pinned by `ApiAccessControlMatrixIT.generated_entity_endpoints_require_admin_and_anonymous_gets_401` (Task 1).
2. **The public surface wider than the allowlist, or the allowlist duplicated in two places and drifting.** Every anonymous non-allowlisted endpoint (including commitments/savings/envelopes and non-GET on an allowlisted path) must 401, while allowlisted GETs answer non-401; the rate-limit filter must consume the same pattern list. Pinned by `ApiAccessControlMatrixIT.public_allowlist_is_exact_and_custom_endpoints_walked` (Task 2) and `PublicRateLimitFilterIT` (Task 3).
3. **Client-IP spoofing bypassing the hard per-IP bucket or a 429 without `Retry-After`.** `X-Forwarded-For` from an untrusted peer must be ignored (remote address key), only trusted proxies may supply it, and burst exhaustion must return 429 with problem-detail body and a valid `Retry-After`. Pinned by `ClientIpResolverTest` and `PublicRateLimitFilterIT` (Task 3).
4. **A BACKGROUND, WITHDRAWN, expired, or wrong-scope card offer leaking into public search/detail, or a BACKGROUND strict violation rejected instead of warned (or a CORE violation imported).** Pinned by `OfferImportServiceIT` (Task 5), `CoreSeedContractTest` (Task 6), and `OfferSearchBrowseIT` + `OfferDetailResourceIT` (Task 7).
5. **An empty offer title in Arabic mode (or a missing D17 English-only badge), or a seeded `?`/invented Arabic/price/URL silently reaching the UI.** Pinned by `OfferTitle.spec.tsx` / `OfferDetail.spec.tsx` (Task 11) and `browse-arabic.cy.ts` (Task 12); seed-side strictness by `CoreSeedContractTest` (Task 6).

---

## Task 1: Lock down every generated entity endpoint to `ROLE_ADMIN` + derived access-control matrix test [tier:heavy]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java`

**Interfaces:**

- Consumes: existing WebFlux security chain, `AuthoritiesConstants.ADMIN`, `AuthoritiesConstants.USER`, generated `*Resource` classes under `com.okta.developer.mfg.web.rest`.
- Produces: `public static final List<String> GENERATED_ENTITY_PATTERNS` in `SecurityConfiguration` (15 entries: `/api/branches/**`, `/api/budget-envelopes/**`, `/api/card-products/**`, `/api/commitments/**`, `/api/commitment-items/**`, `/api/eligibility-rules/**`, `/api/membership-programmes/**`, `/api/merchants/**`, `/api/offers/**`, `/api/offer-windows/**`, `/api/preference-signals/**`, `/api/sale-seasons/**`, `/api/savings-events/**`, `/api/usage-events/**`, `/api/user-cards/**`); matrix IT helper `derivedGeneratedBasePaths()` returning `Set<String>`.

- [ ] **Step 1: Write the failing matrix IT**

In `ApiAccessControlMatrixIT` (`@IntegrationTest`, `WebTestClient`), scan `com.okta.developer.mfg.web.rest` for `@RestController` classes, read class-level `@RequestMapping` and method-level mapping annotations, and build probe paths (`{var}` → `1`). Generated resources are all `*Resource` classes except the explicit custom set (`OfferNearbyResource`, `AdminOfferImportResource`; later tasks extend that set). Tests:

- `generated_entity_endpoints_require_admin_and_anonymous_gets_401`: for every generated base path and mapping method, an anonymous request returns 401; the same request authenticated as `ROLE_USER` (`SecurityMockServerConfigurers.mockJwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))`) returns 403. Do not use a real DB fixture; security must reject before the controller.
- `security_configuration_pins_every_generated_base_path`: `SecurityConfiguration.GENERATED_ENTITY_PATTERNS` equals the derived set as `/api/<entity>/**` strings; fails if a generated resource is added without a pin.
- `admin_import_requires_admin`: anonymous `POST /api/admin/offers/import` → 401, `ROLE_USER` → 403, `ROLE_ADMIN` reaches the controller (non-401/403, multipart may return 400).

- [ ] **Step 2: Run it and watch it fail**

Run from `mfg/`: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'`
Expected: FAIL — `GENERATED_ENTITY_PATTERNS` does not exist and a `ROLE_USER` request to a generated `/api/<entity>/**` path returns non-403 (many return 200 from `/api/** authenticated()`).

- [ ] **Step 3: Implement the pins in `SecurityConfiguration`**

Add `GENERATED_ENTITY_PATTERNS` and register it in the `SecurityWebFilterChain` chain **after** the existing permitAll rules (`/`, `/*.*`, `/assets/**`, `/swagger-ui/**`, `/api/authenticate`, `/api/auth-info`) and **before** `/api/**` `.authenticated()`, with `.pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()` untouched (CORS preflight), using:

```java
.pathMatchers("/api/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
.pathMatchers(GENERATED_ENTITY_PATTERNS.toArray(String[]::new)).hasAuthority(AuthoritiesConstants.ADMIN)
```

Keep `/api/offers/nearby` protected for now (Task 2 exposes it). Leave management rules and `SecurityUtils.extractAuthorityFromClaims` JWT converter unchanged. Do not add a second copy of the paths anywhere.

- [ ] **Step 4: Run the matrix IT and existing security/architecture tests**

Run:
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'` → PASS.
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.TechnicalStructureTest'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.AdminOfferImportResourceIT'` → PASS (admin path still works).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java
git commit -m "feat(mfg): lock generated entity endpoints to ROLE_ADMIN with derived matrix test"
```

---

## Task 2: Enumerated public GET allowlist in `SecurityConfiguration` [tier:heavy]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java`

**Interfaces:**

- Consumes: Task 1 chain and `GENERATED_ENTITY_PATTERNS`.
- Produces: `public static final String[] PUBLIC_GET_PATTERNS` = `{ "/api/offers/nearby", "/api/public/offers/{id}", "/api/public/card-products", "/api/public/card-products/{id}", "/api/public/sale-seasons", "/api/public/sale-seasons/{id}" }`; `public static boolean isPublicGet(ServerWebExchange exchange)` used by the rate-limit filter (Task 3) so the allowlist is defined in exactly one place.

- [ ] **Step 1: Extend the matrix IT first**

Add to `ApiAccessControlMatrixIT`:

- `public_allowlist_is_exact_and_custom_endpoints_walked`: assert `PUBLIC_GET_PATTERNS` has exactly the six strings above. For each anonymous `GET` path (concrete `{id}` → `1`), expect status is neither 401 nor 403 (404/200/400 acceptable at this task; later controllers make them 200/404). For anonymous non-GET on each allowlisted path (e.g. `POST /api/public/offers/1`, `DELETE /api/offers/nearby`) expect 401. For anonymous GET on `/api/commitments`, `/api/commitments/1`, `/api/commitment-items/1`, `/api/savings-events`, `/api/savings-events/1`, `/api/budget-envelopes/1`, `/api/user-cards`, `/api/merchants`, `/api/branches`, `/api/eligibility-rules`, `/api/offer-windows` expect 401. For `ROLE_USER` GET `/api/public/offers/1` expect non-401/403; for `ROLE_USER` GET `/api/savings-events` expect 403 (generated admin pin). Also walk every custom controller method (excluding the allowlisted GETs) anonymously and assert 401.
- `non_get_on_offer_nearby_is_not_public`: anonymous `POST /api/offers/nearby` → 401 (falls through public GET matcher to admin `/api/offers/**`).

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'`
Expected: FAIL — `PUBLIC_GET_PATTERNS` missing and anonymous `GET /api/offers/nearby` currently 401.

- [ ] **Step 3: Add the allowlist in one place**

In `SecurityConfiguration`, add `PUBLIC_GET_PATTERNS` and wire it as the **first** `/api` rule:

```java
.pathMatchers(HttpMethod.GET, PUBLIC_GET_PATTERNS).permitAll()
.pathMatchers("/api/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
.pathMatchers(GENERATED_ENTITY_PATTERNS.toArray(String[]::new)).hasAuthority(AuthoritiesConstants.ADMIN)
.pathMatchers("/api/**").authenticated()
```

Implement `isPublicGet(ServerWebExchange)` by matching `HttpMethod.GET` plus the same `PUBLIC_GET_PATTERNS` via `PathPatternParser`/`ServerWebExchangeMatchers` — do not re-list paths. Confirm `/api/offers/nearby` GET is permitted before `/api/offers/**` admin pin. No change to CSRF/session policy, logout, management or static permitAll rules.

- [ ] **Step 4: Run tests**

Run:
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.OfferNearbyResourceIT'` → PASS (now without a bearer token too; update the test in Task 7 to assert anonymous GET 200 if it currently sets auth).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java
git commit -m "feat(mfg): expose enumerated public GET allowlist in SecurityConfiguration"
```

---

## Task 3: Hard per-IP token-bucket rate limiting on the public surface [tier:heavy]

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/config/PublicRateLimitProperties.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/filter/ClientIpResolver.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/filter/TokenBucket.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/filter/PublicRateLimitFilter.java`
- Modify: `mfg/src/main/resources/config/application.yml` (add `mfg.rate-limit` defaults; no new dependency — Caffeine already present)
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/filter/TokenBucketTest.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/filter/ClientIpResolverTest.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/filter/PublicRateLimitFilterIT.java`

**Interfaces:**

- Consumes: `SecurityConfiguration.isPublicGet(ServerWebExchange)` (Task 2), Caffeine dependency.
- Produces:
  - `@ConfigurationProperties(prefix = "mfg.rate-limit") public record PublicRateLimitProperties(boolean enabled, int capacity, double refillPerSecond, List<String> trustedProxies, int maxBuckets, Duration idleExpiry)` with defaults `true, 60, 1.0, List.of(), 10000, Duration.ofMinutes(10)`.
  - `ClientIpResolver(List<String> trustedProxies)` with `public String resolve(ServerHttpRequest request)`.
  - `TokenBucket` with `public boolean tryConsume(Instant now)`, `public long retryAfterSeconds(Instant now)`, `public double remainingTokens(Instant now)` (or `consume` returning a result record `Decision(boolean allowed, long retryAfterSeconds, long limit, long remaining, long resetSeconds)`).
  - `PublicRateLimitFilter` implementing `WebFilter` (ordered before controller dispatch), `public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain)`; rejects with 429 problem-detail (`application/problem+json`, keys `type`, `title`, `status`, `detail`, `instance`), `Retry-After`, `RateLimit-Limit`, `RateLimit-Remaining`, `RateLimit-Reset`.
  - Inject `java.time.Clock` (default `Clock.systemUTC()` bean or constructor default) so refill is testable.

- [ ] **Step 1: Write the failing unit and IT tests**

- `TokenBucketTest`: capacity 2, refill 1.0/s, fixed clock: two consumptions allowed; third denied with `retryAfterSeconds == 1`; advance `Clock` by 1 s → one allowed, next denied; advance 10 s → capped at capacity, no extra tokens; assert `remainingTokens` never negative/over capacity.
- `ClientIpResolverTest`: remote `10.0.0.5`, `trustedProxies=[]`, header `X-Forwarded-For: 203.0.113.7` → `10.0.0.5`; with `trustedProxies=["10.0.0.0/24"]` and same header → `203.0.113.7`; header `203.0.113.7, 10.0.0.5` → first hop `203.0.113.7`; malformed/blank header → remote; IPv6 remote matching `2001:db8::/32`; untrusted peer supplying header is ignored.
- `PublicRateLimitFilterIT` (`@IntegrationTest` plus `@TestPropertySource(properties = {"mfg.rate-limit.enabled=true", "mfg.rate-limit.capacity=2", "mfg.rate-limit.refill-per-second=0.001"})`): two anonymous `GET /api/offers/nearby?lat=24.7136&lon=46.6753` succeed; third returns 429, `Content-Type` contains `problem+json`, `Retry-After` is a positive integer, body has `status: 429` and a `title`; a trusted-proxy setting in a second context/test (`mfg.rate-limit.trusted-proxies=10.0.0.0/8` or unit-level filter test with mock exchange) makes two distinct `X-Forwarded-For` values consume separate buckets; a spoofed `X-Forwarded-For` from an untrusted peer does not create a new bucket (still 429 on third request); non-public endpoint `/api/offers/1` is not rate limited (returns auth/404, not 429).

- [ ] **Step 2: Run and watch them fail**

Run:
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.web.filter.TokenBucketTest' --tests 'com.okta.developer.mfg.web.filter.ClientIpResolverTest'`
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.filter.PublicRateLimitFilterIT'`
Expected: FAIL — classes do not exist.

- [ ] **Step 3: Implement properties, resolver, bucket, filter**

`PublicRateLimitFilter` starts by checking `properties.enabled()` and `SecurityConfiguration.isPublicGet(exchange)`; non-public requests pass through untouched (no bucket allocation). Key buckets by resolved client IP in a Caffeine cache (`maximumSize(properties.maxBuckets())`, `expireAfterAccess(properties.idleExpiry())`). Apply the filter **only** to the allowlisted public GETs; do not limit admin/authenticated/entity endpoints. Do not add soft anonymous quotas or anon-key logic — explicitly 3b/Plan 5. `ClientIpResolver` parses trusted-proxy entries as exact addresses or CIDR (`InetAddress` comparison / Spring `IpAddressMatcher` if already available; no new dependency needed) and takes the **first** comma-separated hop only from a trusted remote address; otherwise ignores the header. Defaults in `application.yml`:

```yaml
mfg:
  rate-limit:
    enabled: true
    capacity: 60
    refill-per-second: 1.0
    trusted-proxies: []
    max-buckets: 10000
    idle-expiry: PT10M
```

Make the filter a `@Component`/`@Bean` in the `web.filter` package (`@Order` before controller handling, after security so security 401/403 still wins for non-public requests); verify `TechnicalStructureTest` allows `web → config`.

- [ ] **Step 4: Run tests**

Run:
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.web.filter.TokenBucketTest' --tests 'com.okta.developer.mfg.web.filter.ClientIpResolverTest'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.filter.PublicRateLimitFilterIT'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'` → PASS (ensure rate limit does not make allowlisted GETs 429 with high default in this context; override or use distinct client IPs if needed, never weaken assertions).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/config/PublicRateLimitProperties.java mfg/src/main/java/com/okta/developer/mfg/web/filter mfg/src/main/resources/config/application.yml mfg/src/test/java/com/okta/developer/mfg/web/filter
git commit -m "feat(mfg): rate limit public browse endpoints with trusted-proxy aware token bucket"
```

---

## Task 4: Functional PostGIS `ST_DWithin` + GiST index test [tier:medium]

**Files:**

- Create: `mfg/src/test/java/com/okta/developer/mfg/config/PostgisSpatialFunctionalIT.java`
- Keep: `mfg/src/test/java/com/okta/developer/mfg/config/PostgisAvailabilityTest.java` (do not delete/weaken)

**Interfaces:**

- Consumes: `@IntegrationTest`, `DatabaseTestcontainer` (`postgis/postgis:18-3.6`), existing `branch` table and index `idx_branch__location_gist` from `20261214090100_added_branch_location_gist.xml` (expression `ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)`).
- Produces: executable proof that PostGIS computes known distances and the planner uses `idx_branch__location_gist`; no production code change.

- [ ] **Step 1: Write the failing functional IT**

In `PostgisSpatialFunctionalIT` (`@IntegrationTest`), insert a unique test merchant (slug `postgis-it-merchant`) and four branches with unique `branch_key`s and all NOT NULL columns populated (inspect `branch` schema; include `merchant_id`, `city`, `address_en`, `latitude`, `longitude`): centre fixture `24.7136, 46.6753`; near-north `24.7170, 46.6753` (~378 m); near-east `24.7136, 46.6850` (~985 m); far `24.8000, 46.6753` (~9.6 km); very-far `25.0000, 46.6753` (~31.8 km). Clean up by `branch_key`/slug in `@AfterEach` (or rely on unique keys and delete in finally). Tests:

- `stdwithin_returns_exact_known_distance_set`: raw SQL `SELECT branch_key FROM branch WHERE ST_DWithin(ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography, ST_SetSRID(ST_MakePoint(46.6753, 24.7136), 4326)::geography, 5000)` returns exactly the two near fixtures (not far/very-far); with radius 10000 returns the three near/far fixtures and not very-far; `ST_Distance` for near-north is between 360 and 400 m.
- `gist_index_is_used_for_the_bounding_box_prefilter`: run `SET enable_seqscan = off` + `EXPLAIN (COSTS OFF) SELECT branch_key FROM branch WHERE ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) && ST_MakeEnvelope(46.5, 24.6, 46.8, 24.8, 4326)` and assert the plan contains `idx_branch__location_gist` (same session technique as `SchemaIndexIT`; restore `enable_seqscan = on`).

- [ ] **Step 2: Run and watch it fail on the functional assertions or compile**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.config.PostgisSpatialFunctionalIT'`
Expected: FAIL initially if schema columns/fixture are wrong or query shape differs; if PostGIS returns rows immediately, verify the plan assertion fails if you remove `enable_seqscan=off`/expression — the test must be observed red against a deliberately wrong predicate before passing.

- [ ] **Step 3: Implement the fixture/queries as pinned**

Use the exact index expression and SRID 4326 from the existing changelog; do not change the changelog, image or `PostgisAvailabilityTest`. Keep fixture insertion in this test class (no production fixture path). Ensure `TechnicalStructureTest` is unaffected (test class only).

- [ ] **Step 4: Run both PostGIS tests**

Run:
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.config.PostgisSpatialFunctionalIT'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.config.PostgisAvailabilityTest'` → PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/test/java/com/okta/developer/mfg/config/PostgisSpatialFunctionalIT.java
git commit -m "test(mfg): prove ST_DWithin distance results and branch GiST index use"
```

---

## Task 5: `dataset_tier` + D22 card-scope schema, domain and importer delta [tier:heavy]

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/DatasetTier.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java` (add `datasetTier` field/column mapping + getter/setter; keep existing `flyerUrl`/`flyerPages`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/EligibilityRule.java` (add `cardIssuer`, `cardNetwork`, `cardType` String fields + getters/setters)
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261218090000_added_offer_dataset_tier.xml`
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261218090100_added_eligibility_rule_card_scope.xml`
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261218090200_added_offer_core_index.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (three `<include>` lines before `jhipster-needle-liquibase-add-incremental-changelog`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDraft.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceRow.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/WarningCode.java` (add codes)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceUrlPolicy.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SourceUrlPolicyTest.java`

**Interfaces:**

- Consumes: Plan 2 importer pipeline (`OfferImportService`, `CsvOfferSourceAdapter`, `ReferenceDataRepository`, `OfferDraft`, `SourceRow`, `ImportReport`, `WarningCode`).
- Produces:
  - `public enum DatasetTier { CORE, BACKGROUND }`
  - `Offer.datasetTier` (`DatasetTier`, mapped to `dataset_tier`), `EligibilityRule.cardIssuer/cardNetwork/cardType` (`String`).
  - `OfferDraft` adds: `DatasetTier datasetTier` (after `sourceTier`), `String flyerUrl`, `Integer flyerPages` (after `originalPriceSar`), `List<String> cardIssuers`, `List<String> cardNetworks`, `List<String> cardTypes` (after `cardKeys`).
  - `SourceRow.Valid(int rowNumber, OfferDraft draft, List<WarningCode> warnings)` (or `List<String>`; use `WarningCode` enum consistent with existing). `SourceRow.Rejected` unchanged.
  - `WarningCode` additions: `NON_SPECIFIC_SOURCE_URL`, `NO_OFFER_CONTENT`, `UNKNOWN_CARD_KEY`, `UNKNOWN_PROGRAMME_KEY` (keep existing `MISSING_ARABIC`, `CARD_WITHOUT_CARD_KEYS`).
  - `SourceUrlPolicy.isSpecificOfferPage(URI url)` → `boolean`.
  - Rejection reasons exact: `MISSING_CITY: city required when latitude/longitude are present`, `NON_SPECIFIC_SOURCE_URL: source_url must be a specific offer page`, `NO_OFFER_CONTENT: CORE row needs a stated discount, price or flyer`, `unknown dataset_tier '<value>'`, `'<value>' is not a valid integer`, plus existing messages. Reference rejections for CORE: `card key '<key>' is not in card-products.csv`, `programme key '<key>' is not in membership-programmes.csv`.

- [ ] **Step 1: Write the failing unit/IT tests**

- `CsvOfferSourceAdapterTest`: update `HEADER` to the 44-column contract order (insert `dataset_tier` after `source_tier`, `flyer_url`, `flyer_pages` after `original_price_sar`, `card_issuers`, `card_networks`, `card_types` after `card_keys`). Tests: empty `dataset_tier` → `DatasetTier.BACKGROUND`; `CORE` parses; unknown `dataset_tier` rejects with `unknown dataset_tier '<value>'`; pipe lists split on `|` for all three scope columns with trim; `flyer_pages` parses integer and invalid integer rejects; CORE row with home/index `source_url` rejects `NON_SPECIFIC_SOURCE_URL: ...`; BACKGROUND row with same URL is `Valid` with warning `NON_SPECIFIC_SOURCE_URL`; CORE row with empty title/price/flyer rejects `NO_OFFER_CONTENT: ...`; BACKGROUND same row is `Valid` with warning `NO_OFFER_CONTENT`; coordinate row without city rejects with `MISSING_CITY: city required when latitude/longitude are present`; existing 56-row seed file (columns absent → empty cells) still parses 56 rows, 55 valid, 1 rejected `entertainer-ksa-princes-coffee-1` with new `MISSING_CITY: ...` reason (warnings added for BACKGROUND non-specific URLs/no content as computed by the adapter).
- `SourceUrlPolicyTest`: `https://example.com/` → false; `https://bank.example/offers/` → false; `https://bank.example/en/personal-banking/credit-cards/offers` → false; `https://bank.example/en/offers/merchant/coffee-20-off` → true; non-http scheme → false; blank path → false. Pin `INDEX_PATH_SUFFIXES` list in `SourceUrlPolicy`: `/offers`, `/all-offers`, `/special-offers`, `/credit-cards/offers`, `/card-offers1`, `/offers.html`, `/deals` (case-insensitive, trailing slash stripped).
- `OfferImportServiceIT`: new/updated tests with temp CSVs: CORE row with unknown card key / unknown programme key is rejected (not written, counted in report rejections); BACKGROUND row with unknown card key/programme key is written with `UNKNOWN_CARD_KEY`/`UNKNOWN_PROGRAMME_KEY` warning and no dangling link (CARD becomes text-only D2-5 rule; PROGRAMME rule has null programme); CORE row persists `dataset_tier=CORE`, flyer URL/pages, scope columns as `|`-joined strings; BACKGROUND default persists; BACKGROUND CORE-style URL/content violations persist with warnings; update existing expected counts for the seed run after the adapter now emits background warnings (measure the actual `ImportReport` from the run and pin the exact warning count, do not weaken to `>=`). Existing D2-5 `CARD_WITHOUT_CARD_KEYS` and `MISSING_ARABIC` warnings remain.

- [ ] **Step 2: Run tests and watch them fail**

Run:
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapterTest' --tests 'com.okta.developer.mfg.service.importer.SourceUrlPolicyTest'`
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.OfferImportServiceIT'`
Expected: FAIL — new enum/fields/columns/reasons missing.

- [ ] **Step 3: Add the Liquibase changelogs and schema**

`20261218090000_added_offer_dataset_tier.xml`: add `offer.dataset_tier` `varchar(20)` with `defaultValue="BACKGROUND"` and `nullable="false"`, and update existing rows to `BACKGROUND` if any null (Liquibase `addColumn` with default handles it; include explicit `UPDATE offer SET dataset_tier = 'BACKGROUND' WHERE dataset_tier IS NULL` defensively). `20261218090100_added_eligibility_rule_card_scope.xml`: add nullable `varchar(1024)` columns `card_issuer`, `card_network`, `card_type` to `eligibility_rule`. `20261218090200_added_offer_core_index.xml`: create index `idx_offer__dataset_tier_status_channel` on `offer(dataset_tier, status, channel)`. Register all three in `master.xml` at the incremental needle. Add rollback blocks dropping columns/index. Note the two entity-domain files edited here are the only generated-layer edits allowed (Global Constraints); do not touch generated resources/repositories.

- [ ] **Step 4: Implement domain, draft, adapter, policy and importer changes**

- `Offer`: add `private DatasetTier datasetTier;` with R2DBC column mapping to `dataset_tier` (match generated field pattern), getter/setter; ensure existing `flyerUrl`, `flyerPages` remain.
- `EligibilityRule`: add `cardIssuer`, `cardNetwork`, `cardType` String fields/getters/setters (column names match snake_case generated pattern).
- `CsvOfferSourceAdapter`: parse new columns; trim each pipe-list token, drop empties, preserve order; empty `dataset_tier` → `BACKGROUND`; evaluate CORE strict URL/content rules in adapter (CORE → rejection; BACKGROUND → add warning code to `SourceRow.Valid`); evaluate `MISSING_CITY` for all rows with coordinates and empty city; do not check reference existence here (still service job).
- `SourceUrlPolicy`: structural rule pinned in tests; scheme must be http/https; path non-blank, not `/`, trailing slash stripped, not matching `INDEX_PATH_SUFFIXES`; never call network.
- `OfferImportService`: after resolving reference data, reject a CORE row whose `cardKeys` contains unknown product or whose `programmeKey` is unknown; for BACKGROUND add `UNKNOWN_CARD_KEY`/`UNKNOWN_PROGRAMME_KEY` warnings and persist without that link (unknown card key skipped; unknown programme → rule kind PROGRAMME with programme null and text). Persist `offer.datasetTier = draft.datasetTier()` (never null; default BACKGROUND), `flyerUrl`, `flyerPages`; persist eligibility rule scope fields as `String.join("|", tokens)` (null when empty). Include adapter warnings + service warnings in `ImportReport`; count CORE reference rejections in `rejections`. Keep tier-scoped withdrawal and child replacement unchanged.
- Do **not** add the CORE-only search predicate in this task (Task 7 does); do not modify seed CSVs yet (Task 6).

- [ ] **Step 5: Run tests**

Run:
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapterTest' --tests 'com.okta.developer.mfg.service.importer.SourceUrlPolicyTest' --tests 'com.okta.developer.mfg.TechnicalStructureTest'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.OfferImportServiceIT' --tests 'com.okta.developer.mfg.config.SchemaIndexIT'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.BranchRegistryImportServiceIT'` → PASS (counts unchanged until Task 6).

- [ ] **Step 6: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/domain/enumeration/DatasetTier.java mfg/src/main/java/com/okta/developer/mfg/domain/Offer.java mfg/src/main/java/com/okta/developer/mfg/domain/EligibilityRule.java mfg/src/main/resources/config/liquibase/changelog/20261218090000_added_offer_dataset_tier.xml mfg/src/main/resources/config/liquibase/changelog/20261218090100_added_eligibility_rule_card_scope.xml mfg/src/main/resources/config/liquibase/changelog/20261218090200_added_offer_core_index.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/main/java/com/okta/developer/mfg/service/importer mfg/src/test/java/com/okta/developer/mfg/service/importer
git commit -m "feat(mfg): add dataset tier and scoped card eligibility schema and importer rules"
```

---

## Task 6: Curate CORE demo seed (Riyadh + Khobar) + derived `CoreSeedContractTest` [tier:heavy]

**Files:**

- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv`
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv`
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/card-products.csv`
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/membership-programmes.csv`
- Modify: `mfg/src/main/resources/seed/` (byte-for-byte `Copy-Item` copy of those CSVs)
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/ImportContractIT.java` (only if its seed-derived assertions change)

**Interfaces:**

- Consumes: 44-column `offers.csv` contract from `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, `CsvTable` (Plan 2), importer references (`card-products.csv`, `membership-programmes.csv`, `branches.csv`).
- Produces: a curated shipped seed with 12–15 `dataset_tier=CORE` rows meeting every seed-contract quota, 2–5 Khobar branches per curated merchant as available, and `CoreSeedContractTest` deriving expectations from `dataset_tier` and CSV content.

- [ ] **Step 1: Write the failing derived contract test**

`CoreSeedContractTest` (unit test, no Docker, reads `SeedPaths.DIR`) parses `offers.csv` via `CsvTable` and `branches.csv`/`card-products.csv`/`membership-programmes.csv`, selects rows by `dataset_tier` = `CORE` (never a hardcoded `offer_key` list), and asserts:

- CORE count is between 12 and 15 inclusive.
- Every CORE row passes the CORE strict rules by reusing `SourceUrlPolicy`, `OfferDraft`/adapter parsing, non-empty `last_verified_at`, `source_url`, known `card_keys` (all keys in `card-products.csv`), known `programme_key` (in `membership-programmes.csv`), no `MISSING_CITY`, and every pipe-list token in `card_issuers`/`card_networks`/`card_types` appears (case-insensitive) in the matching `card-products.csv` column (`issuer`/`network`/`type`).
- ≥5 CORE rows with category `DINING` or `ENTERTAINMENT`, a stated discount in `title_en` (contains `%` or `off`/`discount`, case-insensitive), and a `source_url` accepted by `SourceUrlPolicy`.
- ≥5 CORE rows with non-empty `price_sar`; at least one of those also has non-empty `original_price_sar`.
- ≥3 CORE `GROCERY` rows with non-empty `flyer_url` and `flyer_pages`.
- ≥2 CORE rows with `channel=ONLINE`; ≥5 CORE rows with `channel=IN_STORE` that are placeable within 10 km of Riyadh centre `(24.7136, 46.6753)` or Khobar centre `(26.2172, 50.1971)` using branch-specific coordinates when present or a matching merchant branch in `branches.csv` (haversine, ≤10 000 m).
- Eligibility mix: at least one CORE row each for `NONE`, `PROGRAMME`, `CARD`; at least two CARD rows are product-linked (`card_keys` non-empty) or scoped (`card_issuers`/`card_networks`/`card_types` non-empty); at least one CORE CARD row is scoped.
- Arabic coverage: at least one CORE row has non-empty `title_ar` or `summary_ar`; at least one CORE row has empty `title_ar` (deliberately exercises the D17 badge path). No CORE row contains a literal `?` as an Arabic value; no Arabic cell is a copy of an English cell (Arabic strings must contain at least one Arabic character U+0600–U+06FF).
- Every CORE row's merchant (branch-specific or merchant-wide) has at least one branch row with coordinates and valid city `Riyadh` or `Khobar` for placeability (merchant-wide requires a branch within 10 km of the relevant centre; branch-specific requires a branch at the offer's coordinates or the offer row itself within radius).

Also update `SeedDriftGuardTest`: remove the brittle `hasSize(57)` line; assert `offers.csv` has at least 56 data rows and that row count equals `CsvTable.read(...).rows().size()`, keeping the byte-identical check.

- [ ] **Step 2: Run and watch it fail**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.CoreSeedContractTest'`
Expected: FAIL — current `offers.csv` has no `dataset_tier` column (0 CORE rows), empty prices/flyers, no Khobar branches, no scoped card fields.

- [ ] **Step 3: Curate the source CSVs in `docs/superpowers/specs/2026-12-13-mfg-seed/`**

Real-world verification required; never invent values:

1. Rewrite `offers.csv` header to the 44-column contract order (`offer_key,source_tier,dataset_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar,category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar,flyer_url,flyer_pages,city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind,card_keys,card_issuers,card_networks,card_types,programme_key,eligibility_text_en,eligibility_text_ar,valid_from,valid_to,days_of_week,start_time,end_time,timezone,confidence,notes`). Preserve existing BACKGROUND rows' values (rows without `dataset_tier` become `BACKGROUND`); fix the known data issues in the contract: set real `price_sar`/`original_price_sar` where a source publishes them, add `flyer_url`/`flyer_pages` for flyer offers, fill `card_issuers`/`card_networks`/`card_types` or resolvable `card_keys` for bank CARD rows where the page states the eligible cards, replace directory/aggregate `source_url` with the specific offer page where curated as CORE (BACKGROUND rows may keep historical URLs and now import with warnings), correct `entertainer-ksa-abla-roastery-alsalman`'s wrong source page URL, fix the empty-city coordinate row or leave it rejected as calibration only (do not fabricate a city).
2. Add / curate 12–15 CORE rows focused on Riyadh and Khobar, verified against live published offer pages on the transcription date, satisfying every quota in Step 1: dining/entertainment stated-discount offers, fixed-price offers with real SAR prices (and original price where published), grocery flyer offers with real flyer URL/page count, ≥2 ONLINE offers (e.g. real online-only merchant offers), ≥5 IN_STORE placeable within 10 km of Riyadh or Khobar centre; mix NONE/PROGRAMME/CARD with scoped/product-resolvable CARD rows; Arabic only where the source publishes Arabic, English-only rows left with empty Arabic to exercise D17; record real `last_verified_at` and curator `notes` (source evidence), `currency` remains derived "SAR" in the importer (no CSV currency column).
3. Curate `branches.csv`: add verified Khobar branches (real coordinates, city `Khobar`, real addresses; keep 2–5 per merchant per city where available), fix branch_key naming inconsistencies listed in the contract (`bob-s-famous-jeddah-jeddah-7`, `tim-hortons-riyadh-jeddah-22`, `tim-hortons-riyadh-riyadh-15`), replace literal `?` Arabic placeholders with verified Arabic or empty (never `?`), and add branches needed for CORE IN_STORE placeability.
4. Fix `card-products.csv`: repair `snb-wessam-gold-world` misaligned URL/prose columns, populate missing networks/types where verifiable, keep 20–25 target (do not invent cards; at minimum make existing products match the CORE scope tokens and include Mada/debit representation per D3 if verifiable), leave unverifiable `name_ar` empty rather than inventing. Fix the `membership-programmes.csv` price/notes conflict by using the verified published price and consistent note.
5. If any CORE fact cannot be verified, omit that CORE row and choose another verified offer; never invent to reach a quota. Note that expected counts in existing ITs will change.

- [ ] **Step 4: Copy to the shipped seed and update count assertions**

From repo root:

```powershell
Copy-Item docs/superpowers/specs/2026-12-13-mfg-seed/*.csv mfg/src/main/resources/seed/ -Force
Get-ChildItem mfg/src/main/resources/seed | Select-Object Name, Length
```

Then run the importer ITs and update exact expected counts in `CsvOfferSourceAdapterTest`, `OfferImportServiceIT`, `BranchRegistryImportServiceIT`, `ImportContractIT` (and any other seed-count assertion surfaced) to the observed measured values, with a comment that they track the curated registry. Never weaken to `>=`; do not edit generated `*ResourceIT` files.

- [ ] **Step 5: Run the tests**

Run:
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.CoreSeedContractTest' --tests 'com.okta.developer.mfg.service.importer.SeedDriftGuardTest' --tests 'com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapterTest'` → PASS.
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.OfferImportServiceIT' --tests 'com.okta.developer.mfg.service.importer.BranchRegistryImportServiceIT' --tests 'com.okta.developer.mfg.service.importer.ImportContractIT'` → PASS with the measured counts.

- [ ] **Step 6: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed mfg/src/main/resources/seed mfg/src/test/java/com/okta/developer/mfg/service/importer
git commit -m "data(mfg): curate Riyadh and Khobar CORE demo seed with derived contract test"
```

---

## Task 7: CORE-only browse filters, public offer detail and catalogue APIs [tier:heavy]

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbyQuery.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSummary.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbySearchResponse.java` (keep fields `nearby`, `online`, `centreLatitude`, `centreLongitude`, `radiusMetres`; only touch if needed)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java` (signature unchanged: `Mono<NearbySearchResponse> search(NearbyQuery query)`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java` (NEARBY_SQL/ONLINE_SQL: add `o.dataset_tier = 'CORE'`, category/q/cardProductIds predicates and new select columns)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferDetail.java` (record)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/EligibilityRuleView.java` (record)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferWindowView.java` (record)
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferDetailRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/browse/CardProductView.java`, `SaleSeasonView.java` (records)
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferDetailResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/CardProductCatalogueResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/SaleSeasonPublicResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java` (add new custom controllers to the custom set; generated set unchanged)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferSearchBrowseIT.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferDetailResourceIT.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/PublicCatalogueResourceIT.java`

**Interfaces:**

- Consumes: `SecurityConfiguration` public allowlist (Task 2), `dataset_tier`/scope schema (Task 5), curated CORE seed (Task 6), generated `CardProductRepository`/`SaleSeasonRepository` (existing generated repositories are read-only from service).
- Produces exact signatures:

```java
public record NearbyQuery(
    double latitude,
    double longitude,
    int radiusMetres,
    EligibilityKind eligibilityKind,
    Long cardProductId,
    int limit,
    Set<OfferCategory> categories,
    String q,
    List<Long> cardProductIds
) {}

public record OfferSummary(
    Long id, String offerKey, String titleEn, String titleAr,
    String summaryEn, String summaryAr, OfferCategory category, OfferChannel channel,
    OfferCondition condition, BigDecimal price, BigDecimal originalPrice, String currency,
    String flyerUrl, Integer flyerPages,
    String merchantSlug, String merchantNameEn, String merchantNameAr,
    Long branchId, String branchAddressEn, String branchCity, Double distanceMetres,
    String sourceUrl, Instant lastVerifiedAt, OfferConfidence confidence, String deepLink,
    EligibilityKind eligibilityKind, String eligibilityTextEn, String eligibilityTextAr,
    LocalDate validFrom, LocalDate validTo
) {}

public record EligibilityRuleView(
    Long id, EligibilityKind kind, Long cardProductId, String cardProductNameEn,
    String cardIssuer, String cardNetwork, String cardType, Long programmeId,
    String programmeName, String textEn, String textAr
) {}

public record OfferWindowView(
    Long id, LocalDate validFrom, LocalDate validTo, String daysOfWeek,
    LocalTime startTime, LocalTime endTime, String timezone
) {}

public record OfferDetail(
    Long id, String offerKey, String titleEn, String titleAr, String summaryEn, String summaryAr,
    OfferCategory category, OfferChannel channel, OfferCondition condition,
    BigDecimal price, BigDecimal originalPrice, String currency,
    String flyerUrl, Integer flyerPages, String sourceUrl, Instant lastVerifiedAt,
    String deepLink, OfferConfidence confidence,
    Long merchantId, String merchantSlug, String merchantNameEn, String merchantNameAr,
    String merchantWebsite, String merchantPhone, String merchantAppUrl, String merchantLogoUrl,
    Long branchId, String branchCity, String branchAddressEn, String branchAddressAr,
    String branchHours, Double branchLatitude, Double branchLongitude,
    List<EligibilityRuleView> eligibility, List<OfferWindowView> windows
) {}

// repository/OfferDetailRepository
public class OfferDetailRepository {
    public OfferDetailRepository(DatabaseClient db) {}
    public Mono<OfferDetail> findServableById(Long id) {} // CORE + ACTIVE + not expired, else Mono.empty
}

// service/browse/PublicCatalogueService
public class PublicCatalogueService {
    public Flux<CardProductView> cardProducts() {}
    public Mono<CardProductView> cardProduct(Long id) {}
    public Flux<SaleSeasonView> saleSeasons() {}
    public Mono<SaleSeasonView> saleSeason(Long id) {}
    public Mono<OfferDetail> offerDetail(Long offerId) {}
}

// controllers
GET /api/offers/nearby?lat&lon&radius&eligibilityKind&cardProductId&categories&q&cardProductIds&limit -> NearbySearchResponse
GET /api/public/offers/{id} -> Mono<OfferDetail> (404 if absent)
GET /api/public/card-products -> Flux<CardProductView>; GET /api/public/card-products/{id} -> Mono<CardProductView> (404)
GET /api/public/sale-seasons -> Flux<SaleSeasonView>; GET /api/public/sale-seasons/{id} -> Mono<SaleSeasonView> (404)
```

- [ ] **Step 1: Write failing ITs first**

- `OfferSearchBrowseIT` (`@IntegrationTest`, `SeedFixture.ensureImported`): `GET /api/offers/nearby` anonymous (no Authorization header): only CORE offers appear, never any BACKGROUND offer id; `categories=DINING,GROCERY` returns only those categories; `q` matches case-insensitively in title/summary/merchant English and Arabic and excludes rows without match; `cardProductIds` (comma list and repeated param) returns only offers with CARD rules matching selected card products (exact or D22 scope) and excludes NONE/PROGRAMME; `cardProductIds` with a card product that matches no scope returns empty; legacy `cardProductId` still filters; invalid category/enum/bad `cardProductIds` → 400; existing radius/limit clamps and 400s preserved.
- D22 matching fixtures in `BranchSpatialRepositoryIT` or `OfferSearchBrowseIT` (use unique `offer_key`s and cleanup): a CARD rule with `card_issuer='Riyad Bank'` and `card_type='credit'` matches a CardProduct with issuer Riyad Bank + type credit, does NOT match one with issuer Riyad Bank + type debit (AND across fields); a rule with `card_network='Mastercard|Visa'` matches either network (OR within pipe list); an unscoped CARD rule (no product, no scope) matches no my-cards filter; a CARD exact `card_product_id` matches that product only; case-insensitive scope comparison. Keep the Plan 2 branch-resolution trap assertions (branch-specific vs merchant-wide; nearest branch distance) updated to refer only to CORE offers.
- `BranchSpatialRepositoryIT`: update expectations to the curated CORE seed (only CORE rows are returned by `findNearby`/`findOnline`; assert exact CORE counts/order measured from the seed; online never has distance; `distanceMetres` ordering ascending). Also insert a BACKGROUND fixture next to existing rows and assert it is excluded; insert an expired-window CORE offer and assert exclusion; WITHDRAWN CORE excluded. Keep `EXPIRY_FILTER` predicate using `now() AT TIME ZONE 'UTC'`.
- `OfferDetailResourceIT`: anonymous `GET /api/public/offers/{id}` returns 200 for a CORE seeded/inserted offer with inline `eligibility` (including scope fields and text) and `windows`, merchant website/phone/appUrl, branch address/city/hours/lat/lon, flyer fields, sourceUrl, lastVerifiedAt; 404 for a BACKGROUND offer, WITHDRAWN offer, expired CORE offer, unknown id; non-numeric id → 400.
- `PublicCatalogueResourceIT`: anonymous `GET /api/public/card-products` returns all card products with fields issuer/nameEn/nameAr/network/type/tier/imageUrl (assert JSON has no forbidden secret-like keys, e.g. contain only the view fields), `/{id}` 200/404; `GET /api/public/sale-seasons` returns seeded seasons, `/{id}` 200/404.
- `ApiAccessControlMatrixIT`: custom set now includes `OfferDetailResource`, `CardProductCatalogueResource`, `SaleSeasonPublicResource`; allowlisted GETs return 200/404 (not 401/403) anonymously after security; non-GET still 401.
- `OfferNearbyResourceIT`: anonymous GET succeeds; all new params work through the controller including defaults (`radius` 10000 clamped 1000–50000, `limit` 50 clamped 1–200).

- [ ] **Step 2: Run and watch them fail**

Run:
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.OfferSearchBrowseIT' --tests 'com.okta.developer.mfg.web.rest.OfferDetailResourceIT' --tests 'com.okta.developer.mfg.web.rest.PublicCatalogueResourceIT'`
Expected: FAIL — filters/endpoints/details not implemented; CORE-only predicate missing.

- [ ] **Step 3: Implement query objects and repository SQL**

- `NearbyQuery`: add compact constructor normalizing `categories` null → empty set, `cardProductIds` null → empty list, `q` trim to null when blank, and if legacy `cardProductId` non-null include it in effective card list (without mutating record accessor semantics — compute effective list in repository or a method `effectiveCardProductIds()`). Keep `radiusMetres`/`limit` validation in controller.
- `BranchSpatialRepository`: in both `NEARBY_SQL` and `ONLINE_SQL` add `AND o.dataset_tier = 'CORE'` alongside existing status/channel/expiry predicates. Apply category predicate only when categories non-empty using `o.category = ANY(string_to_array(:categories, ','))` (bind comma-joined enum names); `q` predicate using `lower(...) LIKE :q_pattern ESCAPE '\'` over `o.title_en`, `o.title_ar`, `o.summary_en`, `o.summary_ar`, `m.name_en`, `m.name_ar` with escaped `%`/`_`/`\` pattern `%lower(q)%`; `cardProductIds` predicate via `EXISTS` against `eligibility_rule er` and `card_product cp` implementing exact product OR scoped AND/OR semantics (use `lower(cp.issuer) = ANY(string_to_array(lower(er.card_issuer), '|'))` etc. and require at least one scope field non-null; exact match requires `er.card_product_id = cp.id`; `cp.id = ANY(string_to_array(:card_ids, ',')::bigint[])`). Extend select list with new `OfferSummary` columns: condition, flyer fields, primary eligibility (`LEFT JOIN LATERAL` selecting `er` ordered by `CASE kind WHEN 'CARD' THEN 0 WHEN 'PROGRAMME' THEN 1 ELSE 2 END, er.id LIMIT 1`), window range (`LEFT JOIN LATERAL` `MIN(valid_from), MAX(valid_to)` from `offer_window`). Preserve `DISTINCT ON (o.id)` and deterministic `ORDER BY` (`nearest branch distance` for nearby, `o.last_verified_at DESC, o.id` for online); do not invent a fit score.
- `OfferDetailRepository`: one query (or sequential queries) for offer joined merchant/branch filtered `o.id = :id AND o.dataset_tier = 'CORE' AND o.status = 'ACTIVE'` plus the same expiry predicate as search (no window with `valid_to < now() AT TIME ZONE 'UTC'`? Match existing EXPIRY_FILTER semantics exactly — copy the predicate so detail and search agree), then eligibility rules (with card product name and programme name via left joins) and windows; return `OfferDetail` or empty. Mapping of nullable joined branch fields: online/no-branch offers have null branch fields. Keep SQL in repository layer.

- [ ] **Step 4: Implement controllers and service**

`OfferNearbyResource`: accept `@RequestParam(required=false) List<OfferCategory> categories` (Spring binds repeated and comma-separated), `@RequestParam(required=false) String q`, `@RequestParam(required=false) List<Long> cardProductIds`; validate/clamp existing `radius`/`limit`/coords; build `NearbyQuery`; return 400 on invalid enum/negative radius (existing). `OfferDetailResource`: `@GetMapping("/{id}")` switchIfEmpty to 404 via `ResponseStatusException(HttpStatus.NOT_FOUND)` (or `ResponseEntity` 404). `CardProductCatalogueResource` / `SaleSeasonPublicResource`: anonymous list/get via `PublicCatalogueService`, 404 when empty; `CardProductView` fields only `id, issuer, nameEn, nameAr, network, type, tier, imageUrl`; `SaleSeasonView` fields `id, key, nameEn, nameAr, startDate, endDate, region`. Update `OfferSearchService` to pass new query through (return shape unchanged: online list never in nearby list).

- [ ] **Step 5: Run the tests and ArchUnit**

Run:
- `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.OfferSearchBrowseIT' --tests 'com.okta.developer.mfg.web.rest.OfferDetailResourceIT' --tests 'com.okta.developer.mfg.web.rest.PublicCatalogueResourceIT' --tests 'com.okta.developer.mfg.repository.BranchSpatialRepositoryIT' --tests 'com.okta.developer.mfg.web.rest.OfferNearbyResourceIT' --tests 'com.okta.developer.mfg.web.rest.ApiAccessControlMatrixIT'` → PASS.
- `.\gradlew.bat test --tests 'com.okta.developer.mfg.TechnicalStructureTest'` → PASS (SQL stays in `repository/`).

- [ ] **Step 6: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search mfg/src/main/java/com/okta/developer/mfg/service/browse mfg/src/main/java/com/okta/developer/mfg/repository mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferDetailResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/CardProductCatalogueResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/SaleSeasonPublicResource.java mfg/src/test/java/com/okta/developer/mfg
git commit -m "feat(mfg): add CORE-only browse filters and public offer detail and catalogue APIs"
```

---

## Task 8: Public browse federation expose and gateway route wiring [tier:heavy]

**Files:**

- Modify: `mfg/module-federation.config.ts` (add `'./browse': './app/modules/browse/browse'` at the expose block/needle)
- Create: `mfg/src/main/webapp/app/modules/browse/browse.tsx` (default export `BrowsePage` rendering nested browse routes; minimal placeholder before Task 10 implements content, but route shell is real)
- Modify: `mfg/src/main/webapp/app/routes.tsx` (add unguarded `/browse/*` route before existing authenticated/generated routes; keep admin/home/logout/sign-in/mfg/* generated routes behaving as before)
- Modify: `gateway/src/main/webapp/app/routes.tsx` (lazy import `mfg/browse`; add `path="/mfg/browse/*"` route **before** the `/mfg/*` `MfgRoutes` route and **outside** the `PrivateRoute` wrapper)
- Modify: `gateway/src/main/webapp/app/typings.d.ts` (module declaration for `mfg/browse`)
- Modify: `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts` (extend assertions for the new expose/route ordering and unguarded placement)
- Test: `mfg/src/test/javascript/app` or existing mfg Vitest location (add route smoke spec following existing convention)

**Interfaces:**

- Consumes: existing federation remote registration for `mfg` in gateway `index.tsx`; existing `mfg/entities-routes` etc. exposes.
- Produces: `mfg` exposes `./browse`; default export component `BrowsePage` with nested React Router routes (`index` = results, `offers/:id` = detail) usable both at gateway `/mfg/browse/*` and remote-local `/browse/*`.

- [ ] **Step 1: Write/extend the failing wiring spec**

In `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`, add assertions that the mfg manifest exposes `./browse`, gateway `routes.tsx` references `mfg/browse`, has a `/mfg/browse/*` route in the source before the `/mfg/*` route, and that the browse route is not wrapped in `PrivateRoute` (follow the spec's existing source-inspection style; assert against parsed/imported source text as existing spec does). Add a mfg Vitest smoke test that `<BrowsePage />` renders its shell at `/browse` without auth.

- [ ] **Step 2: Run and watch them fail**

Run:
- `npm run webapp:test --workspace gateway` (or the targeted spec command the workspace supports) → FAIL on `./browse` missing.
- `npm run webapp:test --workspace mfg` → FAIL on missing module.

- [ ] **Step 3: Implement the expose and wiring**

`mfg/module-federation.config.ts` adds the `./browse` expose entry (use relative path from Vite root `src/main/webapp` as existing entries do; do not prefix `./src/main/webapp/`). `browse.tsx` default-exports `BrowsePage` that sets up nested `<Routes>`: index route renders `BrowseResults` (Task 10; until then a minimal i18n-keyed shell that Task 10 replaces) and `offers/:id` renders `OfferDetailPage` (Task 11; until then shell). `mfg/src/main/webapp/app/routes.tsx`: add `<Route path="/browse/*" element={<BrowsePage />} />` **before** the existing auth-guarded routes, not under `PrivateRoute`. Gateway `routes.tsx`: lazy-load `const MfgBrowse = lazy(() => import('mfg/browse'));`, add `<Route path="/mfg/browse/*" element={<MfgBrowse />} />` strictly before the `/mfg/*` route; keep `/mfg` landing and `/mfg/*` inside `PrivateRoute hasAnyAuthorities={[Authority.USER]}` unchanged. Gateway typings adds module declaration. Do not change admin entity routes, menus or `/mfg/offer` behaviour. Keep the remote a remote, never a gateway.

- [ ] **Step 4: Run wiring tests**

Run:
- `npm run webapp:test --workspace gateway` → PASS.
- `npm run webapp:test --workspace mfg` → PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/module-federation.config.ts mfg/src/main/webapp/app/modules/browse/browse.tsx mfg/src/main/webapp/app/routes.tsx gateway/src/main/webapp/app/routes.tsx gateway/src/main/webapp/app/typings.d.ts gateway/src/test/javascript/app/microfrontend-wiring.spec.ts
git commit -m "feat(mfg): expose public browse remote and mount unguarded gateway route"
```

---

## Task 9: Browse API client, redux slice, location/intent helpers and i18n keys [tier:medium]

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/location.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/intent.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/store/browse-slice.ts`
- Modify: `mfg/src/main/webapp/app/config/store.ts` (register `browse` reducer following existing generated slice registration pattern)
- Create: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`
- Create: `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`
- Create: `mfg/src/main/webapp/app/modules/browse/api/browse-api.spec.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/i18n-keys.spec.ts`

**Interfaces:**

- Consumes: Task 7 API contract; existing axios/redux-toolkit conventions; i18n setup.
- Produces:
  - `browse-api.ts`: `export const API_BASE = '/services/mfg/api'`; `fetchNearby(params: NearbyQueryParams): Promise<NearbySearchResponse>`; `fetchOfferDetail(id: number): Promise<OfferDetail>`; `fetchCardProducts(): Promise<CardProductView[]>`; `serializeNearbyParams(params): Record<string, string | number>` (lat/lon/radius/limit, `categories` comma-joined enum values, `q` trimmed and omitted when blank, `cardProductIds` comma-joined numeric ids omitted when empty; no envelope/amount/key fields ever in query string).
  - `location.ts`: `CITY_CENTRES` (`RIYADH` 24.7136/46.6753, `KHOBAR` 26.2172/50.1971), `DEFAULT_CITY = 'RIYADH'`, `DEFAULT_RADIUS_M = 10000`, `MAX_RADIUS_M = 50000`, `readLastCity(storage: Storage): CityKey`, `writeLastCity(storage: Storage, city: CityKey): void`, `locationLabelKey(city, source)`; localStorage key `mfg.browse.city`.
  - `intent.ts`: `INTENT_CHIPS = { EAT: ['DINING','GROCERY'], FUN: ['ENTERTAINMENT'], SHOP: ['SHOPPING'] }`, `categoriesForChips(chips: IntentChip[]): OfferCategory[]`.
  - `browse-slice.ts`: state `{ city, locationSource: 'default'|'manual'|'geolocation', coords, radiusMetres, selectedChips, queryText, nearby, online, loading, error, detail }`; thunks `loadNearby(overrides?)`, `loadOfferDetail(id)`; actions `setCity`, `setGeolocationCoords`, `toggleChip`, `setQueryText`, `clearIntent`; selectors `selectNearby`, `selectOnline`, `selectShowSetLocationLabel`.
  - i18n JSON key sets identical in en and ar-ly: `mfgBrowse.title`, `mfgBrowse.nearCitySetLocation` (`Near {{city}} — set your location`), `mfgBrowse.whatDoYouWant`, `mfgBrowse.intent.eat|fun|shop`, `mfgBrowse.intent.freeTextLabel|placeholder|apply|clear`, `mfgBrowse.location.setLocation|useMyLocation`, `mfgBrowse.city.riyadh|khobar`, `mfgBrowse.results.nearby|online|loading|empty|error`, `mfgBrowse.offer.distanceMetres|distanceKm`, `mfgBrowse.offer.price`, `mfgBrowse.offer.was`, `mfgBrowse.offer.unlock.card|programme|none`, `mfgBrowse.offer.validWindow`, `mfgBrowse.offer.validFrom|validTo|unbounded`, `mfgBrowse.englishOnly`, `mfgBrowse.detail.address|hours|map|website|phone|app|deepLink|eligibility|windows|verifiedToday|verifiedDaysAgo|source|flyer|pages|back|notFound|loadError`.

- [ ] **Step 1: Write failing tests**

- `browse-api.spec.ts`: `serializeNearbyParams({ lat, lon })` gives `lat`, `lon`, `radius: 10000` and omits `categories`/`q`/`cardProductIds`; chips send `categories: 'DINING,GROCERY'`; `cardProductIds: [1,2]` sends `'1,2'`; blank q omitted; whitespace q trimmed; axios mock asserts URL `/services/mfg/api/offers/nearby` and `/services/mfg/api/public/offers/7`, `/services/mfg/api/public/card-products`.
- `i18n-keys.spec.ts`: flatten `en/mfgBrowse.json` and `ar-ly/mfgBrowse.json` key sets are deep-equal and non-empty; no value in en is blank; Arabic values not empty (can be translated; never invent offer data). Also assertion that source files under `app/modules/browse/**/*.tsx` contain no literal fallback copy where a translation key is expected (or a focused render test in Tasks 10–11). At minimum key parity.

- [ ] **Step 2: Run and watch fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL — modules/tests missing.

- [ ] **Step 3: Implement types, API, helpers, slice, i18n**

Write the files as pinned. Normative rules: API base uses gateway-relative `/services/mfg/api/...`; no `envelope`/`amount`/location-history persistence in 3a; city stored in localStorage only; default city Riyadh; `fetchNearby` always sends coordinates for chosen city when no geolocation; online results never mapped with distance; slice stores `nearby` and `online` separately and clears/preserves list while refetching per D5 (chips narrow existing list, not create one). Register slice in the store following existing generated slice pattern. i18n files use the repo's i18next JSON namespaces structure (ensure both locales are loaded by existing i18n config; follow existing file naming convention in `i18n/en` and `i18n/ar-ly`).

- [ ] **Step 4: Run tests**

Run: `npm run webapp:test --workspace mfg` → PASS for new specs; typecheck/lint changed files per project script (e.g. `npm run lint --workspace mfg` if present; otherwise `npx tsc --noEmit -p mfg/tsconfig.json` equivalent used by repo).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/api/types.ts mfg/src/main/webapp/app/modules/browse/api/browse-api.ts mfg/src/main/webapp/app/modules/browse/api/browse-api.spec.ts mfg/src/main/webapp/app/modules/browse/location.ts mfg/src/main/webapp/app/modules/browse/intent.ts mfg/src/main/webapp/app/modules/browse/store/browse-slice.ts mfg/src/main/webapp/app/config/store.ts mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/i18n-keys.spec.ts
git commit -m "feat(mfg): add browse API client, slice, location and intent helpers and i18n bundles"
```

---

## Task 10: Browse results screen — default city, location picker, intent chips, Nearby/Online groups [tier:medium]

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/browse.tsx` (real nested routes: index `BrowseResults`, `offers/:id` `OfferDetailPage`)
- Create: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/ResultCard.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/IntentPanel.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/LocationPicker.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/browse.scss` (or module-scoped styles matching existing app styling)
- Create: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`

**Interfaces:**

- Consumes: `browse-slice.ts`, `browse-api.ts`, `location.ts`, `intent.ts`, i18n `mfgBrowse.*`, react-bootstrap.
- Produces: `BrowseResults` component (accessible, responsive, no gate: mounts and loads results immediately); `ResultCard` props `{ offer: OfferSummary; locale: string; onOpen: (id: number) => void }`; `IntentPanel` props `{ open, selectedChips, queryText, onToggleChip, onApplyText, onClear, onClose }`; `LocationPicker` props `{ city, onSelectCity, onUseMyLocation }`; data-cy hooks for e2e: `browse-results`, `location-label`, `intent-button`, `intent-panel`, `intent-chip-eat|fun|shop`, `intent-text-apply`, `results-nearby`, `results-online`, `result-card`, `result-card-distance`.

- [ ] **Step 1: Write failing component tests**

`BrowseResults.spec.tsx` (Vitest + Testing Library; mock `browse-api`/store as existing specs do):

- `paints_results_without_a_gate_and_shows_default_city_label`: with no geolocation and empty localStorage, renders results immediately (API called with Riyadh centre 24.7136/46.6753 and radius 10000), shows label matching `Near Riyadh — set your location` (assert via i18n key resolution), shows location picker on the same screen.
- `uses_last_chosen_city_and_labels_it`: localStorage `mfg.browse.city=KHOBAR` → API called with Khobar centre and label names Khobar.
- `geolocation_refines_and_removes_default_label`: mock `navigator.geolocation.getCurrentPosition` success with coords → refetch with fresh coords and default label disappears; denied/error keeps default city label without blocking results.
- `manual_city_picker_updates_centre_and_persists`: choosing Riyadh/Khobar calls `writeLastCity` and refetches.
- `what_do_you_want_opens_intent_panel_above_results`: clicking the button reveals chips and free-text; no request/overlay blocks existing results.
- `chips_narrow_via_categories_mapping`: toggle Eat sends `categories=DINING,GROCERY`; Fun sends `ENTERTAINMENT`; Shop sends `SHOPPING`; clearing restores unfiltered.
- `online_offers_render_in_online_group_without_distance`: online list renders in separate Online section; no distance element for online cards, nearby cards show distance.
- `card_shows_price_original_condition_unlock_valid_window`: renders price/original where published, condition, unlocking kind labels, valid window; missing price not rendered as zero.
- `loading_empty_and_error_states`: loading indicator; empty state keyed; API failure renders error state with retry calling API again.

- [ ] **Step 2: Run and watch fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL — components missing.

- [ ] **Step 3: Implement the results screen**

Opening flow: on mount, read last city (default Riyadh), dispatch `loadNearby` using city centre; if `navigator.geolocation` exists request position (timeout ~5000 ms, maximumAge 300000) asynchronously; on success dispatch `setGeolocationCoords` and reload; on failure/denial leave default/manual city and keep results. Label: only when `locationSource !== 'geolocation'` show `t('mfgBrowse.nearCitySetLocation', { city: t(cityKey) })`; the location picker (`RIYADH`, `KHOBAR`, "use my location") sits on the same screen (e.g. header/filter bar). "What do you want?" button above results toggles `IntentPanel` in place; chips map via `categoriesForChips` and refetch/narrow existing list (preserve results visible while loading if possible); free-text applies `q` on submit/Enter; clear resets. Render two distinct sections: Nearby (D19 never mixed with online) and Online (no distance, no map/distance requirement). `ResultCard`: brand name (English/Arabic fallback handled in Task 11 helper; for now use `titleEn`/`titleAr` display helper imported from Task 11's `display-text.ts` — create that helper file in this task if Task 11 isn't done yet, with unit tests in Task 11), distance formatted m/km, price/original where published, condition, unlocking label from `eligibilityKind`+text, valid window (`validFrom`/`validTo` or "unbounded"), clickable to route to `/mfg/browse/offers/:id` (relative link via router), accessible button/link semantics. States: loading, empty, error with retry. Responsive Bootstrap layout, no Tailwind, all strings via `t('mfgBrowse.*')`. No hardcoded copy, no map-first UI.

- [ ] **Step 4: Run tests**

Run: `npm run webapp:test --workspace mfg` → PASS (new specs + existing unit suite); run lint/typecheck for changed frontend files.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse
git commit -m "feat(mfg): build public browse results screen with default city, intent chips and online grouping"
```

---

## Task 11: Offer detail screen and D17 Arabic fallback [tier:medium]

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/display-text.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/EligibilityRuleLine.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/browse.tsx` (route `offers/:id` renders `OfferDetail`)
- Create: `mfg/src/main/webapp/app/modules/browse/display-text.spec.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx`

**Interfaces:**

- Consumes: `fetchOfferDetail`, `OfferDetail`/`EligibilityRuleView`/`OfferWindowView` types (Task 7/9), i18n `mfgBrowse.detail.*`, `mfgBrowse.englishOnly`.
- Produces:
  - `display-text.ts`: `displayLocalized(en: string | null, ar: string | null, locale: string): { text: string; englishOnlyBadge: boolean }` — in `ar-ly`, non-blank `ar` → `{ text: ar, englishOnlyBadge: false }`; blank/null `ar` → `{ text: en ?? '', englishOnlyBadge: true }`; never returns blank text (if both blank, badge true with safe fallback like `en` required; never renders empty in UI). In `en` → `{ text: en ?? ar ?? '', englishOnlyBadge: false }`. Also `formatVerifiedAge(lastVerifiedAt: string, now: Date, t): string` using `verifiedToday` / `verifiedDaysAgo` keys; `formatWindow(win, t)` for days/time.
  - `OfferDetail.tsx`: props `{ offerId: number }`; loads detail via slice/thunk; renders title with D17 badge (`data-cy="offer-title"`, `data-cy="english-only-badge"`), summary, merchant/brand, condition, price/original/flyer link+pages, source URL, last verified, branch address/city/hours + OSM map link (`https://www.openstreetmap.org/?mlat={lat}&mlon={lon}#map=16/{lat}/{lon}`) when coordinates exist, website (`target=_blank rel=noopener`), phone (`tel:`), app deep link/external, eligibility rules spelled out including D22 scope (issuer/network/type AND joined, pipe-list OR rendered by `EligibilityRuleLine`, exact product name, programme name, text en/ar with locale fallback + English-only badge in ar-ly), windows list; online/no-branch renders without empty branch block; loading, 404 (not found), error states; back link to browse. No full-bilingual claim string. `data-cy="offer-detail"`.

- [ ] **Step 1: Write failing tests**

- `display-text.spec.ts`: `ar-ly` with `titleAr=null` returns `titleEn` and `englishOnlyBadge: true`; `titleAr=''`/whitespace same; `titleAr='خصم 25%'` returns Arabic no badge; `en` returns English no badge; never empty; `formatVerifiedAge` handles today/2 days ago; window formatting unbounded open end.
- `OfferDetail.spec.tsx`: renders branch address, map link href, website, phone `tel:` href, app/deep link, eligibility rule text including scope fields (`cardIssuers`/`cardNetworks`/`cardTypes`) spelled out, windows, verified date, source link, flyer link+pages; 404 shows not-found state; loading/error states; online offer without branch renders cleanly; in `ar-ly` a detail with missing Arabic title shows English title + D17 badge and never an empty `[data-cy="offer-title"]`; a detail with Arabic title shows Arabic and no badge; assert no claim of full bilingual (no such key/string rendered); all visible chrome strings come from i18n keys (no raw English literals in source check or render).

- [ ] **Step 2: Run and watch fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL — detail component/helper missing.

- [ ] **Step 3: Implement detail + helper**

Use the exact fallback matrix from `display-text.ts` everywhere an offer/merchant/eligibility text is displayed (cards and detail). Arabic locale is only `ar-ly` (`useSelector(state => state.locale.currentLocale)` or existing locale hook; follow repo hook). RTL direction is already handled by `translation.ts`; do not hardcode `dir` overrides. `EligibilityRuleLine` composes D22 rule in human-readable structured form when structured fields exist (e.g. "Needs any <issuer> card, <network>, type <type>" from i18n tokens) and uses stored `textEn`/`textAr` where present; for `NONE`/`PROGRAMME` render translated labels/programme name. Map link uses OSM URL; do not load Google Maps or a map iframe. Accessibility: headings, links with discernible text, focus on route change, `aria-live` for loading/error.

- [ ] **Step 4: Run tests**

Run: `npm run webapp:test --workspace mfg` → PASS; typecheck/lint changed files.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/display-text.ts mfg/src/main/webapp/app/modules/browse/display-text.spec.ts mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx mfg/src/main/webapp/app/modules/browse/components/EligibilityRuleLine.tsx mfg/src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx mfg/src/main/webapp/app/modules/browse/browse.tsx
git commit -m "feat(mfg): add offer detail screen with D17 English-only fallback badge"
```

---

## Task 12: Cypress e2e for the public browse path and Arabic locale [tier:medium]

**Files:**

- Create: `mfg/src/test/javascript/cypress/e2e/browse.cy.ts`
- Create: `mfg/src/test/javascript/cypress/e2e/browse-arabic.cy.ts`
- Modify: existing Cypress support/selectors file only if the repo's convention requires shared `data-cy` selectors (follow existing mfg Cypress structure; adjust the exact file path only to match the existing mfg Cypress folder layout).

**Interfaces:**

- Consumes: Task 8 gateway route `/mfg/browse/*`, Task 10–11 `data-cy` hooks (`browse-results`, `result-card`, `intent-button`, `intent-chip-eat`, `results-nearby`, `results-online`, `offer-detail`, `offer-title`, `english-only-badge`), curated CORE seed (Task 6), running stack (gateway 8080 + mfg backend 8085 + PostGIS DB + imported seed).
- Produces: executable e2e assertions for anonymous browse → intent → detail and Arabic-locale title integrity.

- [ ] **Step 1: Write the failing e2e specs**

`browse.cy.ts`: visit `/mfg/browse` with no login (assert no redirect to `/sign-in`); assert `[data-cy="browse-results"]` visible without interacting and `[data-cy="result-card"]` count > 0; assert location label shows "Near Riyadh — set your location" (or Khobar if storage preset); click `[data-cy="intent-button"]`, click `[data-cy="intent-chip-eat"]`, assert results update and every nearby card's offer category is in Eat mapping (via API request interception or card assertions); assert Nearby and Online groups are separate and online cards never have `[data-cy="result-card-distance"]`; click first result card, assert `[data-cy="offer-detail"]` shows address (or online fallback), eligibility text, verified text, source link; assert deterministic ordering matches two consecutive reloads (D5 fixture order). Type a free-text query (e.g. a seeded merchant token) and assert narrowing works.

`browse-arabic.cy.ts`: set locale to `ar-ly` using the app's existing locale switcher/storage mechanism (do not invent a new one); visit `/mfg/browse` anonymously; assert `html[dir="rtl"]`; iterate every `[data-cy="result-card"] [data-cy="offer-title"]`: text is non-empty after trim; for every offer whose `title_ar` is missing in the API response (or whose card shows `english-only-badge`) assert `[data-cy="english-only-badge"]` is visible; explicitly assert at least one card shows the English-only badge (the curated English-only CORE fixtures exercise D17) and at least one offer with Arabic title renders Arabic without the badge if present in CORE; visit detail and assert the same title/badge invariant; assert the page contains no full-bilingual claim string (assert no i18n key for that claim exists/rendered).

- [ ] **Step 2: Run and watch fail (or record prerequisite failure)**

Run: `npm run e2e:headless --workspace mfg`
Expected: FAIL while the browse route/screens or seed CORE rows are absent; prerequisites: Docker running, PostGIS container up, backend seeded with the curated CORE seed (via `--mfg.import.dir` or admin import), gateway + mfg webapp/backend running. Follow the repo's existing Cypress baseUrl/launch convention for mfg e2e; if the e2e stack routes through the gateway, ensure `/mfg/browse` is reachable without auth.

- [ ] **Step 3: Implement any selector/test-support adjustments**

Add `data-cy` attributes to components if any hook is missing in Tasks 10–11; use request stubbing only for geolocation in tests (deterministic no-location path) and never stub the API results in a way that hides the real CORE seed contract; keep Arabic test reading real API data to identify missing `titleAr`. Do not hardcode offer titles; derive from rendered cards/API. Keep tests resilient to curated seed additions by asserting the badge invariant per card rather than a fixed card count/length.

- [ ] **Step 4: Run the e2e suite**

Run: `npm run e2e:headless --workspace mfg` → PASS (or document exactly which prerequisite stack component prevented execution in the task result; never report e2e as passed if it was not run).
Also run the full frontend unit suite: `npm run webapp:test --workspace mfg` → PASS, and gateway wiring spec `npm run webapp:test --workspace gateway` → PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/test/javascript/cypress/e2e/browse.cy.ts mfg/src/test/javascript/cypress/e2e/browse-arabic.cy.ts mfg/src/main/webapp/app/modules/browse
git commit -m "test(mfg): add Cypress e2e for anonymous browse and Arabic fallback"
```

---

## Final branch verification (before hand-off)

- [ ] `npm run backend:unit:test --workspace mfg` — run the **whole** backend integration suite, not only touched classes (retro lesson: shared reused Testcontainer leaked reference data into generated suites). Fix failures in our fixtures/own tests; never edit generated `*ResourceIT` to pass; reset shared test data via `TestDataCleaner`/unique keys where needed.
- [ ] `npm run webapp:test --workspace mfg` and `npm run webapp:test --workspace gateway`.
- [ ] `npm run prettier:check` (or `npm run prettier:format` then check) for changed frontend/JSON/YAML files.
- [ ] `npm run e2e:headless --workspace mfg` with stack prerequisites documented in the PR; if not runnable in the environment, state that explicitly with the failure output.
- [ ] Verify no generated entity screens/routes/menu changed except Task 8's new public route; admin `/mfg/offer` routes remain served as before.
- [ ] Verify no application code/specs changed outside the files listed per task; specs unchanged by this plan.

## Open questions / owner dependencies

- **Verified seed facts need live research/sign-off:** exact CORE offer URLs, prices, Arabic copy, Khobar branch coordinates and `card-products` network/type values must come from live published pages and be transcribed with real `last_verified_at`. If fewer than 12 verifiable CORE offers or fewer than 5 Khobar/Riyadh placeable IN_STORE offers are available, the owner must decide whether to relax a quota or accept more curation time; values must not be invented. `SourceUrlPolicy.INDEX_PATH_SUFFIXES` and any aggregator/directory host exclusions also need owner sign-off against the real curated URLs.
- **Trusted-proxy configuration value for the deployment/compose stack:** `mfg.rate-limit.trusted-proxies` defaults to empty (safest). If the gateway proxies `/services/mfg/**` server-side, the mfg remote peer address will be the gateway's address for every user until the trusted-proxy list is set and the gateway forwards `X-Forwarded-For`; owner/infra must confirm the gateway proxy behaviour and the CIDR value (and whether compose should set `MFG_RATE_LIMIT_TRUSTED_PROXIES`). Numeric token-bucket defaults (60 capacity, 1/s) are chosen here, not specified in the design; owner may tune them.
- **Category chip mapping:** pinned `Eat = DINING + GROCERY`, `Fun = ENTERTAINMENT`, `Shop = SHOPPING`; owner to confirm whether grocery flyers belong under Eat or Shop (API accepts explicit categories so changing the frontend mapping does not change the API).
- **Gateway public-route ownership:** Task 8 edits gateway `routes.tsx`, `typings.d.ts` and `microfrontend-wiring.spec.ts`; confirm no other workstream owns those files concurrently, and confirm `/mfg/browse/*` is the intended public URL (the remote itself never acts as a gateway).
- **Auth-aware public UI:** `/mfg/browse` is public; if a signed-in user wants the browse shell to reuse authenticated chrome, that integration is deferred to Plan 3b/Plan 5 rather than added here.
- **Detail expiry semantics:** `OfferDetailRepository` mirrors the existing search EXPIRY_FILTER (an offer with an expired window is not servable); if the owner wants an offer with a future window to still show while an old window expired, confirm and change both search and detail together.
- **CardProduct field names/casing:** Task 5/7 assume generated `CardProduct` has `issuer`, `network`, `type` fields (per seed contract/design D3); verify the actual generated field/column names when implementing and align the scope SQL/value comparisons rather than adding new columns.
- **Cypress infrastructure:** running `npm run e2e:headless --workspace mfg` needs Docker/PostGIS + gateway + mfg app and a seeded CORE dataset; if the environment cannot run the full stack, the e2e task must record the exact blocker rather than claim pass. Existing mfg Cypress/Vitest folder conventions and locale storage mechanism should be matched when editing; only paths pinned here that differ from existing conventions may be adjusted in place (do not create a second test layout).

## Plan self-review

- **Spec coverage:** D14 admin lockdown first (Task 1); D6 anonymous allowlist + contract matrix (Tasks 1–2) + rate limiting/trusted proxy (Task 3); PostGIS functional ST_DWithin/GiST proof (Task 4); D22 scope + dataset_tier schema/importer (Task 5); seed contract quotas/Khobar/Arabic/strict-background split + derived `CoreSeedContractTest` (Task 6); G1 browse filters/online grouping/detail/catalogue/CORE-only serving/D5 default-first screen (Tasks 7, 10, 11); D17 Arabic fallback badge + i18n both locales + e2e (Tasks 9–12); gateway public route before guarded splat and wiring test (Task 8). Serving/perf cold-open default city and location picker covered in Tasks 9–10; Testing section covered across backend ITs, Vitest and Cypress.
- **Step scan:** every task has Files, Interfaces, failing-test/run-red, implement with pinned signatures/values, run-green, commit; no task relies on unlisted files; tests are expected red before implementation; task order note explains seed-before-search and all tasks leave green tests.
- **Type consistency:** `NearbyQuery`/`OfferSummary`/`OfferDetail` records match across repository, service, controllers and frontend types; `SourceRow.Valid` warnings align with `WarningCode`; allowlist patterns match matrix test and rate-limit filter sharing `SecurityConfiguration.isPublicGet`; `displayLocalized` badge used in both `ResultCard` and `OfferDetail`.
- **Review Focus:** five failure modes each mapped to a named test in an owning task (matrix IT Task 1/2, rate-limit tests Task 3, importer/search/detail ITs Tasks 5/6/7, Arabic tests Task 11/12).
- **Proportion:** 12 right-sized tasks; heavy tier on security/schema/seed/search/gateway-contract tasks, medium on functional test, frontend API/screens/e2e.
