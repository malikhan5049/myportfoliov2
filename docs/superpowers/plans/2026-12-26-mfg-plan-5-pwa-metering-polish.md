# mfg Plan 5 — PWA, Metering and Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver Plan 5 (issue #70): installable gateway PWA with a controlled offline cache and logout clearing, mfg usage metering/entitlements with graceful `map_session` degradation, a bilingual client-rendered share card on `/plan`, and an accessibility pass with axe checks on mfg consumer pages.

**Architecture:** Gateway shell hosts a `vite-plugin-pwa` `injectManifest` service worker with a pure cache-policy module, manual SW registration, update prompt and cache clear on logout. `mfg` backend adds configuration-driven metering (`MeteringProperties` → `QuotaPolicy` → `MeteringRepository` → `MeteringService` → `/api/me/entitlements` + `/api/me/usage`) on the existing `usage_event` table and read-time `CreditPolicy` credits, with no migration. `mfg` frontend gates the browse map on a metered `map_session` and degrades to the cards list, renders a share card from the ledger total, and runs axe-core checks over consumer pages.

**Tech Stack:** React 19, Redux Toolkit, react-jhipster, Bootstrap 5.3, Vite 8 + `vite-plugin-pwa` 2.0.0 (Workbox 7), Vitest 5 + Testing Library + happy-dom, `axe-core` 4.14.1, Spring WebFlux/R2DBC (Spring Boot 4.1.1), JUnit 5 + Mockito + Reactor Test, Gradle wrapper.

**Spec:** `docs/superpowers/specs/2026-12-26-mfg-plan-5-design.md` · **Issue:** `#70`

## Global Constraints

- Work only in this worktree (`feat/mfg-plan-5`); never edit `main`. Dependencies are already installed: `gateway/package.json` has `vite-plugin-pwa@2.0.0`, `mfg/package.json` has `axe-core@4.14.1`, root `package-lock.json` updated. Do not run another install unless a command fails because a workbox package is missing.
- Run npm/gradle from the repo root with `--workspace <app>` or in the app directory; never chain compilation with unrelated format scripts. Use `.\gradlew.bat` on Windows.
- Do **not** use `git add -A` / `git add .`; stage only the files named in each task. Commit messages use conventional prefixes (`feat(mfg):`, `feat(gateway):`, `docs(mfg):`, `test(mfg):`).
- No backend schema/Liquibase change, no entity generation/JDL edit, no `SecurityConfiguration` pattern change (existing `/api/me/**` + `/services/mfg/api/me/**` permitAll already cover the new endpoints), no hardcoded Keycloak host.
- Every new visible UI string has a key in both `en` and `ar-ly` bundles with identical key sets and genuine Arabic copy; never hardcode English text in JSX. Keep existing `data-cy` / `data-testid` selectors and existing behaviors (browse default `'map'` view and localStorage persistence, plan layout, calendar, home).
- i18n bundle parity tests exist (`plan-core.spec.ts`, browse i18n/core specs); update pinned expectations only if the test asserts an exact key set, never delete existing keys or placeholders.
- Format changed files with `npx prettier --write <files>` before committing. Changed-file formatting check: `npx prettier --check <files>`; whitespace: `git diff --check`.

## Review Focus

1. Cache policy denies authenticated/private responses; SW only caches public offer-search GETs without `Authorization`, tiles and app shell; update prompt waits for the user; logout clears caches before navigating.
2. Metering costs/limits come from server config only; UTC month boundaries; credits capped at `2 × limit`; no usage row inserted on denial; anonymous identity resolution works via existing cookie; unknown feature is 400.
3. Map degradation is graceful/accessible (status notice + cards still visible), re-checks on card→map toggles, ignores stale async results.
4. Share card renders only ledger total (D13-compliant copy), escapes XML text, handles Arabic RTL, falls back from Web Share to download and to an error status without throwing.
5. Accessibility fixes keep existing selectors/behavior; axe tests are real (color-contrast disabled only because happy-dom cannot compute it).
6. Language/RTL: both locales updated; no hardcoded English; logical CSS.

---

### Task 1: Gateway PWA build, cache policy and service worker

**Files:**

- Modify: `gateway/vite.config.ts`
- Modify: `gateway/src/main/webapp/index.html`
- Delete: `gateway/src/main/webapp/manifest.webapp`
- Create: `gateway/src/main/webapp/app/pwa/cache-policy.ts`
- Create: `gateway/src/main/webapp/app/pwa/cache-policy.spec.ts`
- Create: `gateway/src/main/webapp/sw.ts`

**Interfaces:**

- `cache-policy.ts` exports:
  - `isPublicOfferSearchUrl(url: URL): boolean`
  - `isCacheableOfferSearch(url: URL, method: string, hasAuthorization: boolean): boolean`
  - `isTileUrl(url: URL): boolean`
  - `isNavigationFallbackBlocked(pathname: string): boolean`
- `sw.ts` uses `self.__WB_MANIFEST` (Workbox injectManifest) and the policy module.

- [ ] **Step 1: Write `cache-policy.spec.ts` first (RED).** Cover:
  - `https://host/services/mfg/api/offers/nearby?...` GET without Authorization → cacheable; same with Authorization → false; POST → false.
  - `/services/mfg/api/public/offers/12`, `/public/offers/12/timing`, `/public/card-products`, `/public/sale-seasons` GET no auth → true.
  - `/services/mfg/api/me/ledger`, `/me/usage`, `/me/entitlements`, `/identity/anonymous`, `/identity/merge`, `/admin/offers/import`, `/api/offers`, `/oauth2/authorization/oidc`, `/login`, `/services/blog/api/**` → never cacheable (include an explicit table test).
  - tile hosts: `https://tile.openstreetmap.org/12/1/2.png`, `https://a.tile.openstreetmap.org/...`, `https://api.maptiler.com/tiles/streets-v2/...` → true; other hosts (`https://assets.example.com/tile.png`) → false.
  - navigation fallback blocked for `/services/...`, `/api/...`, `/management/...`, `/v3/api-docs`, `/oauth2/...`, `/login`; allowed for `/`, `/mfg`, `/mfg/plan`, `/mfg/browse`, `/settings`.
- [ ] **Step 2: Run test to confirm failure** — `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa/cache-policy.spec.ts`.
- [ ] **Step 3: Implement `cache-policy.ts`** (same-origin check by pathname only for public URLs; case-sensitive paths; no external offer URLs; tile checks lowercase hostname).
- [ ] **Step 4: Write `sw.ts`** with `/// <reference lib="webworker" />`, imports from `workbox-precaching`, `workbox-routing`, `workbox-strategies`, `workbox-expiration`, `workbox-cacheable-response`, and `./app/pwa/cache-policy`:
  - `precacheAndRoute(self.__WB_MANIFEST)`, `cleanupOutdatedCaches()`.
  - `NavigationRoute(createHandlerBoundToURL('index.html'), { denylist: [/^\/(services|api|management|v3\/api-docs|oauth2|login)(\/|$)/] })`.
  - Public offer search route via `NetworkFirst({ cacheName: 'mfg-public-offers-v1', networkTimeoutSeconds: 3, plugins: [CacheableResponsePlugin({ statuses: [0, 200] }), ExpirationPlugin({ maxEntries: 50, maxAgeSeconds: 86400, purgeOnQuotaError: true })] })` with match `({ url, request }) => isCacheableOfferSearch(url, request.method, request.headers.has('Authorization'))`.
  - Tile route via `CacheFirst({ cacheName: 'map-tiles-v1', plugins: [CacheableResponsePlugin({ statuses: [0, 200] }), ExpirationPlugin({ maxEntries: 400, maxAgeSeconds: 2592000, purgeOnQuotaError: true })] })` with match `({ url, request }) => request.method === 'GET' && isTileUrl(url)`.
  - `message` listener for `{ type: 'SKIP_WAITING' }` → `self.skipWaiting()`; `activate` → `self.clients.claim()`.
- [ ] **Step 5: Configure `vite-plugin-pwa` in `gateway/vite.config.ts`** (before/after existing plugins; keep static-copy plugins unchanged):
  - `VitePWA({ strategies: 'injectManifest', srcDir: 'src/main/webapp', filename: 'sw.ts', injectRegister: null, registerType: 'prompt', devOptions: { enabled: false }, manifest: { name: 'My Portfolio', short_name: 'My Portfolio', description: '...', start_url: '/', display: 'standalone', orientation: 'portrait', theme_color: '#000000', background_color: '#e0e0e0', icons: [192, 256, 384, 512 existing `/content/images/my-app-store-icon-*.png` entries with sizes/type] }, injectManifest: { globPatterns: ['**/*.{js,css,html,ico,png,svg,woff2}'], globIgnores: ['sw.js', 'workbox-*.js'] } })`.
  - If `srcDir` resolution fails at build, adjust relative to the Vite `root` (`./src/main/webapp`) per plugin error and re-run build; document the exact working value.
- [ ] **Step 6: Update `index.html` manifest link** to `/manifest.webmanifest`; delete `gateway/src/main/webapp/manifest.webapp`.
- [ ] **Step 7: Run build + policy test** — `npm run build --workspace gateway` (must exit 0); confirm `gateway/build/generated/webapp/manifest.webmanifest` and `sw.js` exist and manifest contains the icons/display/start_url; `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa/cache-policy.spec.ts`.
- [ ] **Step 8: Commit** only the listed files (plus `gateway/package.json`, root `package-lock.json` if not already committed in an earlier deps commit — commit dependency changes first as `chore(deps): add vite-plugin-pwa and axe-core` if not yet committed).

---

### Task 2: Gateway PWA registration, update prompt and logout cache clearing

**Files:**

- Create: `gateway/src/main/webapp/app/pwa/register-sw.ts`
- Create: `gateway/src/main/webapp/app/pwa/register-sw.spec.ts`
- Create: `gateway/src/main/webapp/app/pwa/clear-pwa-caches.ts`
- Create: `gateway/src/main/webapp/app/pwa/clear-pwa-caches.spec.ts`
- Create: `gateway/src/main/webapp/app/pwa/PwaUpdatePrompt.tsx`
- Create: `gateway/src/main/webapp/app/pwa/PwaUpdatePrompt.spec.tsx`
- Modify: gateway app root component (find where `AppComponent` renders the shell; likely `gateway/src/main/webapp/app/app.tsx`) to render `<PwaUpdatePrompt />`
- Modify: `gateway/src/main/webapp/app/modules/login/logout.tsx` + `logout.spec.tsx`
- Modify: `gateway/src/main/webapp/i18n/en/global.json` + `gateway/src/main/webapp/i18n/ar-ly/global.json`

**Interfaces:**

- `register-sw.ts` exports `registerPwa(options: { onNeedRefresh?: () => void; onOfflineReady?: () => void }): () => void` and `applyServiceWorkerUpdate(): Promise<void>`.
  - No-op when `navigator.serviceWorker` is unavailable.
  - Registers `/sw.js`; if `registration.waiting` exists → `onNeedRefresh()`; `updatefound` → track `installing` `statechange`: `installed` with existing `navigator.serviceWorker.controller` → `onNeedRefresh()`; `activated` without controller → `onOfflineReady()`.
  - `applyServiceWorkerUpdate()` posts `{ type: 'SKIP_WAITING' }` to `registration.waiting` and reloads once on `controllerchange`; if no waiting worker, reloads.
- `clear-pwa-caches.ts` exports `clearPwaCaches(): Promise<void>` deleting every `caches.keys()` entry; catch/ignore all errors and return resolved promise.
- `PwaUpdatePrompt.tsx` component:
  - Mount effect calls `registerPwa({ onNeedRefresh: () => setNeedRefresh(true), onOfflineReady: () => setOfflineReady(true) })` and unsubscribes on unmount.
  - When `needRefresh`: render a `role="status"` container with `translate('global.pwa.updateAvailable')`, an Update button (`data-cy="pwa-update"`, calls `applyServiceWorkerUpdate()`) and Later button (`data-cy="pwa-dismiss"`, hides).
  - When `offlineReady` (and not needRefresh): render `role="status"` message `global.pwa.offlineReady` with dismiss (`data-cy="pwa-dismiss"`).
  - New keys in both gateway `i18n/*/global.json` under `global.pwa`: `updateAvailable` ("A new version is available."), `updateNow` ("Update"), `later` ("Later"), `offlineReady` ("Ready to work offline.") — Arabic translations required, identical key sets.
- `logout.tsx`: start `clearPwaCaches()` on mount (store promise in ref) and await it (`.finally`) before assigning `globalThis.location.href = authentication.logoutUrl` or fallback `/`; keep `dispatch(logout())` behavior and avoid duplicate navigation calls.

- [ ] **Step 1: Write failing tests** (`register-sw.spec.ts` with a fake `navigator.serviceWorker` / registration / worker event targets; `clear-pwa-caches.spec.ts` with fake `globalThis.caches`; `PwaUpdatePrompt.spec.tsx` mocking `registerPwa` or driving callbacks from a stub service worker; update/extend `logout.spec.tsx` to mock `clearPwaCaches` and assert it is awaited before navigation, including fallback case and rejection-safety).
- [ ] **Step 2: Implement** the modules, component, gateway app-root wiring, logout change and i18n keys.
- [ ] **Step 3: Run tests** — `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa src/main/webapp/app/modules/login/logout.spec.tsx` and `npm run build --workspace gateway` (ensure `PwaUpdatePrompt`/root wiring compiles and includes no `virtual:pwa-register` import).
- [ ] **Step 4: Commit** only Task 2 files.

---

### Task 3: mfg backend metering configuration and policy

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/config/MeteringProperties.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/metering/QuotaPolicy.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/metering/MeteringViews.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/metering/QuotaPolicyTest.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/config/MeteringPropertiesTest.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/MfgApp.java` (add `MeteringProperties.class` to `@EnableConfigurationProperties`)
- Modify: `mfg/src/main/resources/config/application.yml` (add `mfg.metering.features` defaults)

**Interfaces:**

- `MeteringProperties`: `@ConfigurationProperties(prefix = "mfg.metering")`, record `(Map<String, FeatureQuota> features)` with `record FeatureQuota(long limit, int costUnits)`; compact constructor copies map, rejects null map/entries, blank keys, `limit < 0`, `costUnits < 1` with `IllegalArgumentException`; expose `Optional<FeatureQuota> quota(String feature)`.
- `QuotaPolicy`: static pure methods `Period periodFor(Instant now)` (`record Period(Instant start, Instant end)`), `long earnedCredits(String feature, CreditSummary credits, long limit)`, `Entitlement evaluate(String feature, long limit, int costUnits, long used, CreditSummary credits)` where `record Entitlement(String feature, long limit, int costUnits, long used, long earnedCredits, long allowance, long remaining, boolean allowed)`.
- `MeteringViews`: `FeatureEntitlement`, `EntitlementsResponse(List<FeatureEntitlement> features, Instant periodStart, Instant periodEnd)`, `UsageRequest(String feature)`, `UsageResponse(boolean allowed, String feature, int costUnits, long used, long limit, long earnedCredits, long remaining, Instant periodStart, Instant periodEnd)`.

- [ ] **Step 1: Write failing policy/properties unit tests** covering UTC month boundaries (e.g. `2026-12-31T23:59:59Z` → `2026-12-01T00:00:00Z`..`2027-01-01T00:00:00Z`; January 31 leap/non-leap), credit caps (`map_session` 5/confirmation capped at `2 × limit`; `route_search` 2/confirmation; other features 0; zero limit → 0), evaluation (`remaining`, `allowed` requires `remaining >= costUnits`), validation failures.
- [ ] **Step 2: Run tests to confirm RED** — `.\gradlew.bat test --tests "com.okta.developer.mfg.service.metering.QuotaPolicyTest" --tests "com.okta.developer.mfg.config.MeteringPropertiesTest" -x webapp -x webapp_test` from `mfg/` (or use `--project-dir` style from root; Gradle wrapper is in `mfg/gradlew.bat` in this repo — if absent, use `.\gradlew.bat -p mfg ...` from root since root has the wrapper).
- [ ] **Step 3: Implement** properties, policy, views, registration and `application.yml` defaults exactly as the spec (`map_session` 120/1, `place_search` 60/1, `route_search` 20/1; no `concierge_answer`).
- [ ] **Step 4: Run tests GREEN + nohttp check** — targeted gradle test + `.\gradlew.bat checkstyleNohttp checkstyleMain spotlessCheck -x webapp -x webapp_test` in `mfg/`.
- [ ] **Step 5: Commit** only Task 3 files plus `mfg/package.json`/lock dependency changes if not committed earlier.

---

### Task 4: mfg backend metering repository, service and consumer API

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/MeteringRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/metering/MeteringService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeUsageResource.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/metering/MeteringServiceTest.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeUsageResourceTest.java`
- Optional (Docker only): `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeUsageResourceIT.java` with Testcontainers asserting real insert + sum + merge-safe `user_key`; run only if Docker is available.

**Interfaces:**

- `MeteringRepository` (`@Repository`, constructor `DatabaseClient`):
  - `Mono<Long> sumUsage(String userKey, String feature, Instant fromInclusive, Instant toExclusive)`
  - `Mono<Void> insertUsage(String userKey, String feature, int costUnits, Instant occurredAt)`
  - Match `LedgerRepository`'s SQL/binding conventions for `Instant` columns and register-only mapping (no entity mapping needed). Inspect `LedgerRepository.java` first for column SQL types (`occurred_at`).
- `MeteringService` (injects `MeteringRepository`, `ConfirmService`, `MeteringProperties`, `Clock`):
  - `Mono<EntitlementsResponse> entitlements(String userKey)`: credits from `confirmService.ledger(userKey).map(LedgerResponse::credits)`; for each configured feature (sorted by name) sum usage in the UTC month via `QuotaPolicy.evaluate`; return `periodStart`/`periodEnd`.
  - `Mono<UsageResponse> record(String userKey, String feature)`: unknown feature → `ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown metered feature")`; evaluate; if `!allowed` return `UsageResponse(false, ...)` without inserting; else `insertUsage(... quota.costUnits(), now)` then recompute `evaluate` with `used + costUnits` and return `allowed=true` response.
- `MeUsageResource` (`@RestController @RequestMapping("/api/me")`):
  - `@GetMapping("/entitlements")` → `identityService.resolveUserKey(exchange).flatMap(meteringService::entitlements)`.
  - `@PostMapping("/usage")` with `@RequestBody(required = false) UsageRequest body`; null/blank feature → `ResponseStatusException(HttpStatus.BAD_REQUEST, "Feature is required")`; otherwise `identityService.resolveUserKey(exchange).flatMap(key -> meteringService.record(key, body.feature().trim()))`.

- [ ] **Step 1: Read existing conventions** — `ConfirmService.java`, `LedgerRepository.java`, `MeOccasionResource.java`, one `*ResourceTest`/unit test and reactor/Mockito deps in `mfg/build.gradle` to match test style.
- [ ] **Step 2: Write failing unit tests**:
  - `MeteringServiceTest` (Mockito mocks for `MeteringRepository`, `ConfirmService`, real `MeteringProperties`, fixed `Clock`): entitlements sort/periods/credits; record inserts when allowed with configured `costUnits` and returns decremented remaining; record denied at limit returns `allowed=false` and `verifyNoInteractions`/no insert; unknown feature produces `ResponseStatusException` 400; credits extend allowance and are capped at `2 × limit`.
  - `MeUsageResourceTest` (thin controller unit test with mocked `IdentityService`/`MeteringService` and `MockServerWebExchange` or direct method invocation): GET `/api/me/entitlements` delegates resolved user key; POST missing body/blank feature → 400 without touching identity; POST valid calls record; resolve errors propagate (401).
- [ ] **Step 3: Run tests to confirm RED** — `.\gradlew.bat test --tests "com.okta.developer.mfg.service.metering.*" --tests "com.okta.developer.mfg.web.rest.MeUsageResourceTest" -x webapp -x webapp_test`.
- [ ] **Step 4: Implement** repository, service and resource; run targeted tests GREEN; run nohttp/checkstyle/spotless.
- [ ] **Step 5: Optional Docker IT** — only if `docker info` succeeds, add/run `MeUsageResourceIT` seeding a user key with a `usage_event` row via SQL and verifying insert/sum/entitlement JSON; skip cleanly if Docker is not running and note it in the final report.
- [ ] **Step 6: Commit** only Task 4 files.

---

### Task 5: mfg browse map-session metering gate

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/api/metering-api.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/api/metering-api.spec.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.metering.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json` + `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`

**Interfaces:**

- `metering-api.ts`:
  - `ensureAnonymousIdentity(): Promise<string>` → `POST /services/mfg/api/identity/anonymous` `{}` returns `data.userKey`.
  - `recordUsage(feature: string): Promise<UsageResponse>` → `POST /services/mfg/api/me/usage` `{ feature }`; export `UsageResponse` type matching backend JSON.
- `BrowseResults.tsx`:
  - Read `isAuthenticated = useAppSelector(state => Boolean(state.authentication?.isAuthenticated))` (verify reducer presence like `PlanPage`).
  - When map view is active and `nearbyOffers.length > 0`, gate mounting `LazyOfferMap` behind a metering state machine (`idle | checking | allowed | denied | error`) with a generation ref:
    - On entering map activation (`gate` idle & view === 'map' & nearbyOffers.length > 0): set `checking`; async: if `!isAuthenticated`, `await ensureAnonymousIdentity()`; `const res = await recordUsage('map_session')`; if current generation is stale ignore; `res.allowed` → `allowed` + store remaining; else `denied`.
    - Catch error: if stale ignore; set `error`.
    - `allowed` → render existing map section (`data-cy="results-map"`, `LazyOfferMap`) plus `<p data-cy="map-sessions-remaining" className="small text-body-secondary">{translate('mfgBrowse.map.sessionsRemaining', { remaining })}</p>`.
    - `checking` → render `<p role="status" data-cy="map-session-checking">{translate('mfgBrowse.map.loading')}</p>` (inside/with the map section heading is fine, but do not mount `LazyOfferMap`).
    - `denied` → render `<div role="status" data-cy="map-session-notice" ...>{translate('mfgBrowse.map.quotaExhausted')}</div>` followed by the nearby cards grid (same grid markup as cards view, keeping `data-cy="results-nearby"` and `ResultCard`s).
    - `error` → same as denied with `translate('mfgBrowse.map.unavailable')`.
    - `handleViewChange` resets gate to `idle` (and clears remaining) when switching view so each map activation re-checks; changing city/query while map is `allowed` does not re-charge.
  - Add new i18n keys to both locales: `mfgBrowse.map.quotaExhausted` (en: "Your map sessions for this month are used up — showing the list instead."; ar: "انتهت جلسات الخريطة لهذا الشهر — نعرض القائمة بدلاً منها."), `mfgBrowse.map.sessionsRemaining` (en: "Map sessions remaining this month: {{remaining}}"; ar: "جلسات الخريطة المتبقية هذا الشهر: {{remaining}}").
- Tests: `metering-api.spec.ts` mocks axios POST and asserts URLs/payloads; `BrowseResults.metering.spec.tsx` follows the existing `browse.spec.tsx` store/mocking pattern (reuse store setup, `vi.mocked(axios.post/get)`) and asserts allowed/denied/error/toggle/authenticated-skip-anonymous paths and that `LazyOfferMap` is not rendered on denial/error.

- [ ] **Step 1: Read `browse.spec.tsx` + `store.ts`** to copy the store/i18n setup and existing `nearby` API mock so only `axios.post` responses for identity/usage are added.
- [ ] **Step 2: Write failing tests** (api + gate) and run to confirm RED: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/browse/api/metering-api.spec.ts src/main/webapp/app/modules/browse/components/BrowseResults.metering.spec.tsx`.
- [ ] **Step 3: Implement** `metering-api.ts`, BrowseResults gate, and i18n keys (update `mfgBrowse.json` both locales; check existing browse core/i18n specs still pass).
- [ ] **Step 4: Run module tests + i18n specs** — `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/browse`.
- [ ] **Step 5: Commit** only Task 5 files.

---

### Task 6: mfg share-card library

**Files:**

- Create: `mfg/src/main/webapp/app/modules/plan/share-card.ts`
- Create: `mfg/src/main/webapp/app/modules/plan/share-card.spec.ts`

**Interfaces:**

- `ShareCardCopy = { headline: string; subline: string; brand: string }` (headline may contain `{{amount}}`; interpolation happens when building copy in the component or `buildShareCardModel` — pick one: `buildShareCardModel({ totalSaved, locale, copy })` interpolates `{{amount}}` in `headline` with `formatAmount(totalSaved, locale)` and resolves `headlineText`).
- `ShareCardModel = { locale: string; dir: 'ltr' | 'rtl'; brand: string; headline: string; subline: string; amount: string; width: 1080; height: 1080 }`.
- `buildShareCardModel(input: { totalSaved: number; locale: string; copy: ShareCardCopy }): ShareCardModel` — `amount = formatAmount(totalSaved, locale)`, `headline = copy.headline.replace('{{amount}}', amount)`, `dir = locale === 'ar-ly' ? 'rtl' : 'ltr'`, clamps/uses finite `totalSaved` (`Number.isFinite` else 0).
- `buildShareCardSvg(model: ShareCardModel): string` — valid standalone SVG with width/height 1080, `viewBox="0 0 1080 1080"`, gradient background, decorative circles, brand label, headline, amount (large, tabular), subline; XML-escapes `<`, `>`, `&`, `"`, `'` in every interpolated string; sets `direction` (`rtl` for ar-ly) and `text-anchor="middle"` on text; system font stack incl. Arabic fallback.
- `shareCardFileName(locale: string): string` → `mfg-savings-${locale}.png`.
- `ShareCardDeps = { renderBlob?: (model) => Promise<Blob | null>; download?: (blob: Blob, filename: string) => void; share?: (data: ShareData & { files: File[] }) => Promise<void>; canShare?: (data: ShareData & { files: File[] }) => boolean }` with browser defaults; export `shareSavingsCard(model: ShareCardModel, deps?: ShareCardDeps): Promise<'shared' | 'downloaded' | 'cancelled' | 'error'>`:
  - Render PNG blob (default: SVG → `Image` → 1080×1080 canvas → `canvas.toBlob('image/png')`, resolving null if APIs unavailable/error; revoke object URLs).
  - Blob null → `'error'`.
  - Build `File([blob], shareCardFileName(model.locale), { type: 'image/png' })`; if `canShare?.({ files: [file] })` and `share` present → try share; resolve `'shared'`; if rejection name `AbortError` → `'cancelled'`; other share failure falls back to download `'downloaded'`.
  - Otherwise call download (default creates object URL + `<a download>` click + revoke) → `'downloaded'`.
  - Never throw; unexpected failures → `'error'`.

- [ ] **Step 1: Write failing unit tests** `share-card.spec.ts`:
  - Model: en/ar-ly amount formatting (`ر.س` present for ar-ly), `dir`, headline interpolation, non-finite total falls back to formatted 0.
  - SVG: contains escaped text (pass `<script>&"'` in copy and assert `&lt;script&gt;&amp;&quot;&#39;`), contains `direction="rtl"` for ar-ly and not for en, contains amount and brand, starts with `<svg` and has width/height 1080.
  - Filename per locale.
  - `shareSavingsCard` with injected deps: success share → `'shared'`; `AbortError` → `'cancelled'`; no `canShare` → download called with blob + filename → `'downloaded'`; share rejects non-abort → download fallback; render returns null → `'error'`; render throws → `'error'`.
- [ ] **Step 2: Confirm RED**, then implement `share-card.ts` (no React/i18n imports; may import `formatAmount` from `../plan/plan-format`).
- [ ] **Step 3: Run tests GREEN** — `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan/share-card.spec.ts`.
- [ ] **Step 4: Commit** only Task 6 files.

---

### Task 7: Plan page share action and i18n

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/plan/components/PlanPage.tsx`
- Modify: `mfg/src/main/webapp/app/modules/plan/components/PlanPage.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/mfgPlan.json` + `mfg/src/main/webapp/i18n/ar-ly/mfgPlan.json`

**Interfaces:**

- `PlanPage` adds a share action when `isAuthenticated && plan.ledger` is present, inside the ledger section header/summary (keep existing test ids/selectors):
  - `<button type="button" className="btn btn-sm btn-outline-primary plan-share" data-cy="share-card" disabled={shareBusy} onClick={handleShare}>` label `translate(shareBusy ? 'mfgPlan.share.preparing' : 'mfgPlan.share.button')`.
  - `handleShare`: set busy/status; build copy from `translate('mfgPlan.share.headline')`, `translate('mfgPlan.share.subline')`, `translate('mfgPlan.share.brand')` (strings via `translate(...) as string`), model = `buildShareCardModel({ totalSaved: plan.ledger.totalSaved, locale, copy })`; `const outcome = await shareSavingsCard(model)`; state mapping: `shared` → `share.shared`, `downloaded` → `share.downloaded`, `cancelled` → clear status, `error` → `share.error`; clear busy in finally. Catch exceptions → `share.error`.
  - Render `<p role="status" data-cy="share-status" className="plan-share__status small text-body-secondary">{statusKey ? translate(statusKey) : ''}</p>` only when a status exists (or always with empty text; existing snapshots/selectors unaffected).
- New `mfgPlan` keys (both locales, identical sets; keep every existing key/placeholder):
  - `share.button`: en "Share my savings", ar "شارك مدخراتي"
  - `share.preparing`: en "Preparing card…", ar "جارٍ إعداد البطاقة…"
  - `share.headline`: en "I saved {{amount}} with MFG", ar "وفّرت {{amount}} مع MFG"
  - `share.subline`: en "Tracked in my MFG savings ledger", ar "مُسجّلة في سجل مدخراتي مع MFG"
  - `share.brand`: en "MFG", ar "MFG"
  - `share.shared`: en "Share card opened.", ar "تم فتح بطاقة المشاركة."
  - `share.downloaded`: en "Share card downloaded.", ar "تم تنزيل بطاقة المشاركة."
  - `share.error`: en "Couldn't create the share card. Try again.", ar "تعذّر إنشاء بطاقة المشاركة. حاول مرة أخرى."
- Tests: in `PlanPage.spec.tsx` mock `shareSavingsCard` (`vi.mock('../share-card', async importOriginal => ({ ...(await importOriginal()), shareSavingsCard: vi.fn() }))`) and add tests: button appears with ledger; clicking calls `shareSavingsCard` with model amount equal to `formatAmount(ledger.totalSaved, 'en')` and translated headline containing the formatted amount; `'downloaded'` shows `share.downloaded` in `share-status`; `'error'` shows `share.error`; button hidden for unauthenticated state. Ensure `plan-core.spec.ts` key parity passes (update pinned expectations only if it asserts exact key sets).

- [ ] **Step 1: Write failing tests in `PlanPage.spec.tsx`** (read existing spec first for store/render helpers and axios mocks).
- [ ] **Step 2: Add i18n keys to both locales**; implement PlanPage share state/button/status.
- [ ] **Step 3: Run plan tests + core i18n tests** — `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan`.
- [ ] **Step 4: Commit** only Task 7 files.

---

### Task 8: Accessibility tooling, axe specs and fixes

**Files:**

- Create: `mfg/src/main/webapp/app/test-utils/axe.ts`
- Create: a11y specs (follow existing per-module test harnesses):
  - `mfg/src/main/webapp/app/modules/browse/browse-a11y.spec.tsx` (BrowseResults with map/list toggle, LocationPicker, IntentPanel; OfferDetail)
  - `mfg/src/main/webapp/app/modules/plan/components/PlanPage.a11y.spec.tsx`
  - `mfg/src/main/webapp/app/modules/calendar/components/CalendarPage.a11y.spec.tsx`
  - `mfg/src/main/webapp/app/modules/home/home-a11y.spec.tsx` (UserHome and AdminHome/landing)
- Modify: components flagged by axe (only as needed; preserve selectors/behavior/styles)

**Interfaces:**

- `app/test-utils/axe.ts`: `import axe from 'axe-core'; export const runAxe = async (container: Element) => { const results = await axe.run(container, { rules: { 'color-contrast': { enabled: false } } }); return results.violations; };` (if happy-dom makes `axe.run` throw on missing APIs, configure `axe.configure`/disable only the unsupported rules and document why; do not skip the assertions).
- Each a11y spec renders the surface with realistic state (mocked API as existing specs do), awaits content, calls `runAxe(container)`, and asserts `expect(violations).toEqual([])` (include rule ids in failure output by mapping `violations.map(v => ({ id: v.id, nodes: v.nodes.map(n => n.target) }))`).
- Fix real issues found (common candidates: unlabeled inputs/selects in `LocationPicker`/`IntentPanel`, icon-only buttons without accessible names, clickable non-button elements, duplicate/empty headings, missing `aria-pressed`/`aria-expanded`, list markup around list items, decorative SVGs missing `aria-hidden`). Do not alter `data-cy` selectors; keep translations in both locales for any new label.
- Add a short manual review note to the spec/plan final report: axe checks pass; keyboard/focus, screen-reader names, RTL and reduced-motion inspected; color-contrast remains manual.

- [ ] **Step 1: Verify `axe-core` works under happy-dom** with a tiny smoke test on a simple rendered button; if `axe.run` needs configuration, settle the helper before writing all specs.
- [ ] **Step 2: Write a11y specs for each surface and run them**, recording initial violations.
- [ ] **Step 3: Fix violations in components/i18n**, re-running targeted specs until all axe specs pass and existing module specs remain green.
- [ ] **Step 4: Run affected module suites** — `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/browse src/main/webapp/app/modules/plan src/main/webapp/app/modules/calendar src/main/webapp/app/modules/home`.
- [ ] **Step 5: Commit** only Task 8 files.

---

### Task 9: Integrated verification and handoff

**Files:** none new (may add `docs/superpowers/specs/2026-12-26-mfg-plan-5-manual-verification.md` only if a written manual checklist/result is useful; do not edit archived timeline).

- [ ] **Step 1: Run targeted backend tests** — `cd mfg; .\gradlew.bat test --tests "com.okta.developer.mfg.service.metering.*" --tests "com.okta.developer.mfg.web.rest.MeUsageResourceTest" --tests "com.okta.developer.mfg.config.MeteringPropertiesTest" -x webapp -x webapp_test`; run `.\gradlew.bat checkstyleNohttp checkstyleMain spotlessCheck -x webapp -x webapp_test`.
- [ ] **Step 2: Run targeted frontend tests** — gateway `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa src/main/webapp/app/modules/login/logout.spec.tsx`; mfg `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/browse src/main/webapp/app/modules/plan src/main/webapp/app/modules/calendar src/main/webapp/app/modules/home`.
- [ ] **Step 3: Build both changed apps** — `npm run build:gateway` and `npm run build:mfg` from root (or `npm run build --workspace gateway` / `--workspace mfg`). Verify `gateway/build/generated/webapp/manifest.webmanifest`, `sw.js` and precache entries exist (inspect emitted `sw.js` for `__WB_MANIFEST` injection/precache manifest); verify mfg build emits updated chunks.
- [ ] **Step 4: Format + diff check** — `npx prettier --write` on every changed ts/tsx/json/yml/java file, then `npx prettier --check <changed files>` and `git diff --check`.
- [ ] **Step 5: Self-review** `git diff main...HEAD --stat` and the full diff for scope creep, accidental files, secrets, untranslated strings; confirm no schema/JDL/security-pattern changes and existing `data-cy` selectors intact.
- [ ] **Step 6: Commit any remaining verification notes** and update the issue/PR: comment on #70 with spec/plan links and test/build evidence; open the PR with `Closes #70` only if the owner setup allows; otherwise leave branch commits and report exact commands/results.
- [ ] **Step 7: Manual PWA checklist** (document results; requires a browser): on `http://localhost`, install gateway shell, verify standalone window + Keycloak login redirect, update prompt on a new build, logout clears caches, offline browse shows cached public offers/shell (no private data in cache).

---

## Task dependency order

1 (gateway PWA build/SW) → 2 (gateway registration/logout) · 3 (mfg backend config/policy) → 4 (mfg backend service/API) · 5 (browse metering UI) · 6 (share-card library) → 7 (plan page share) · 8 (a11y) · 9 (verification).

Tasks 1–2 (gateway), 3–4 (mfg backend) and 5–7 (mfg frontend) touch disjoint files and may run in parallel; Task 8 depends on Tasks 5 and 7 for the final component markup.
