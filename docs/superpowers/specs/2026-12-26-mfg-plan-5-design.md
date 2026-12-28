# mfg Plan 5 — PWA, metering and polish design

- Issue: [#70](https://github.com/malikhan5049/myportfoliov2/issues/70)
- Date: 2026-12-26
- Status: Approved — owner settled intake questions and delegated implementation decisions ("go ahead with implementation … take the necessary decisions and finish as much as you can")
- Sources: `docs/superpowers/specs/2026-12-12-mfg-design.md` D10, D12, D13, D20, `## Delivery sequence` Plan 5, `## Owner TODOs`

## Intent and why

MFG ships browse, offer detail, plan/ledger, identity, lifecycle, map view and calendar, but the remaining delivery slice is "PWA, metering and polish". Today:

- The gateway shell is not an installable PWA: no service worker, no offline cache policy, and the existing `manifest.webapp` is a plain static file that is not copied into the production build. Logout leaves any future caches untouched.
- `usage_event` exists (with `user_key` added by `20261222090000_identity_ledger_hardening.xml`) and confirmed-redemption credits are already derived on read by `service/ledger/CreditPolicy`, but nothing records metered feature use, nothing resolves entitlements, and the `map_session` view is never metered or degraded.
- The plan page has no share card, and no automated accessibility checks exist for the mfg consumer pages.

Plan 5 closes those gaps without billing code, fake feature endpoints, new database migrations or external Keycloak hosting.

## Goals

- Installable gateway-shell PWA with a controlled service worker: precached app shell, anonymous public offer-search responses and map tiles only; explicit update prompt; logout clears service-worker caches; login verified in installed standalone mode on `http://localhost`.
- Metering foundation in `mfg`: configuration-driven quotas, `UsageEvent` recording for the authenticated subject or server-issued anonymous key, entitlement resolution (`limit + earned credits − period usage`), and a consumer endpoint. Enforce `map_session` on map activation and degrade gracefully to the list view.
- Client-rendered bilingual PNG share card on `/plan` via Web Share API with download fallback, using only D13-compliant savings wording.
- Accessibility pass on mfg consumer pages (browse, offer detail, plan, calendar, landing/home): automated axe checks plus keyboard/focus/RTL review to a WCAG 2.1 AA target.

## Non-goals / anti-goals

- No billing, checkout, subscription or paywall (D10).
- No `place_search`, `route_search` or `concierge_answer` feature implementation; their policy keys are configured so future features consume them without code changes, and `concierge_answer` stays unconfigured.
- No public HTTPS Keycloak hosting: remains an owner rollout TODO with a documented checklist; no hardcoded Keycloak host in the PWA shell.
- No new Liquibase migrations, entity generation/regeneration, JDL edits, seed curation, social network, watchlist, push notifications, corridor search, default-view changes, or new admin screens.
- No service worker in dev/test mode that caches Vite dev assets.

## Constraints and assumptions

- Spring Boot 4.1 WebFlux + R2DBC; `SecurityConfiguration` already has `/api/me/**` and `POST /api/identity/anonymous` `permitAll` in `mfg` and `security` `/services/mfg/api/me/**` + public GETs `permitAll` in `gateway`. New endpoints under `/api/me/**` therefore require no security-rule change, only tests.
- `IdentityService.resolveUserKey(exchange)` returns the JWT `sub` for authenticated users, otherwise `anon:<token>` from an ACTIVE `mfg_anon` cookie (401 if missing/invalid). Anonymous pages that call metering must first call `POST /api/identity/anonymous` (or reuse the existing cookie).
- Reuse `usage_event` (`id`, `feature`, `cost_units`, `occurred_at`, `user_key`) and `CreditPolicy.summarize`/`ConfirmService.ledger` — credits stay derived on read, no credit table or migration.
- Period is the UTC calendar month, matching `CreditPolicy`; credits are earned per confirmed redemption and capped at `2 × limit` for the feature (`map_session` and `route_search` credit kinds; other features earn 0).
- Existing UI contracts (`data-cy` selectors, `mfgPlan.*`/`mfgBrowse.*` keys, browse default view `'map'`, toggle persistence, route paths) must remain intact.
- i18n: every new visible string exists in both `en` and `ar-ly` bundles with identical key sets and real Arabic copy; logical CSS properties for RTL.
- Frontend tests: Vitest + Testing Library with happy-dom; no `user-event`; happy-dom has no canvas, so share-card DOM rendering is tested through pure model/SVG plus injected dependencies. `axe-core` runs with `color-contrast` disabled (happy-dom cannot compute contrast).
- `vite-plugin-pwa` uses `injectManifest` with a hand-written `sw.ts` so we control what goes stale; production build must emit `manifest.webmanifest`, `sw.js` and register without `virtual:pwa-register`.

## Design

### 1. Gateway PWA shell (`gateway`)

**Plugin/build** — add `vite-plugin-pwa` to `gateway` devDependencies and configure it in `gateway/vite.config.ts`:

- `strategies: 'injectManifest'`, `srcDir: 'src/main/webapp'`, `filename: 'sw.ts'`, `injectRegister: null` (we register manually), `registerType: 'prompt'`, `devOptions: { enabled: false }`.
- `manifest`: name/short_name `My Portfolio`, `start_url: '/'`, `display: 'standalone'`, `orientation: 'portrait'`, `theme_color: '#000000'`, `background_color: '#e0e0e0'`, and the four existing `content/images/my-app-store-icon-{192,256,384,512}.png` icons (192 and 512 satisfy installability).
- `injectManifest.globPatterns`: `['**/*.{js,css,html,ico,png,svg,woff2}']`, `globIgnores` excludes the generated `sw.js`; the precache manifest is supplied by `self.__WB_MANIFEST` inside `sw.ts`.
- Replace the static `gateway/src/main/webapp/manifest.webapp` link in `index.html` with `/manifest.webmanifest` and remove the stale root file so only the plugin-generated manifest exists.

**Cache policy** — pure module `gateway/src/main/webapp/app/pwa/cache-policy.ts` (shared by `sw.ts` and unit tests):

- `isPublicOfferSearchUrl(url)`: same-origin GET path exactly `/services/mfg/api/offers/nearby` or starting `/services/mfg/api/public/`.
- `isCacheableOfferSearch(url, method, hasAuthorization)`: method `GET`, no `Authorization` header, and `isPublicOfferSearchUrl(url)`. Authenticated requests are never cached.
- `isTileUrl(url)`: hostname `tile.openstreetmap.org` (or `*.tile.openstreetmap.org`) or `api.maptiler.com`.
- `isNavigationFallbackBlocked(pathname)`: true for `/services`, `/api`, `/management`, `/v3/api-docs`, `/oauth2`, `/login` prefixes so API/auth navigations never receive the precached shell.
- Explicitly private paths (`/services/mfg/api/me/`, `/services/mfg/api/identity/`, `/services/mfg/api/admin/`, `/services/mfg/api/usage-events`, `/api/`, `/oauth2`, `/login`) are never cacheable.

**Service worker** — `gateway/src/main/webapp/sw.ts` (`/// <reference lib="webworker" />`):

- `precacheAndRoute(self.__WB_MANIFEST)` + `cleanupOutdatedCaches()`.
- `NavigationRoute(createHandlerBoundToURL('index.html'), { denylist: [/^\/(services|api|management|v3\/api-docs|oauth2|login)(\/|$)/] })`.
- `NetworkFirst` (cache `mfg-public-offers-v1`, `networkTimeoutSeconds: 3`, `CacheableResponsePlugin({ statuses: [0, 200] })`, `ExpirationPlugin({ maxEntries: 50, maxAgeSeconds: 86400, purgeOnQuotaError: true })`) for `isCacheableOfferSearch(url, method, request.headers.has('Authorization'))`.
- `CacheFirst` (cache `map-tiles-v1`, `CacheableResponsePlugin({ statuses: [0, 200] })`, `ExpirationPlugin({ maxEntries: 400, maxAgeSeconds: 2592000, purgeOnQuotaError: true })`) for `isTileUrl(url)`.
- Message handler: `{ type: 'SKIP_WAITING' }` → `self.skipWaiting()`; `activate` → `clients.claim()`.
- No route for authenticated/private responses; they fall through to the network and are not cached.

**Registration, update prompt and logout**:

- `app/pwa/register-sw.ts`: `registerPwa({ onNeedRefresh, onOfflineReady })` registers `/sw.js` via `navigator.serviceWorker.register`, reports `waiting` worker / new `installed` worker with an existing controller via `onNeedRefresh`, reports first install activation via `onOfflineReady`; returns an unsubscribe. `applyServiceWorkerUpdate()` posts `{ type: 'SKIP_WAITING' }` to the waiting worker and reloads on `controllerchange`. When `serviceWorker` is unavailable everything is a no-op.
- `app/pwa/PwaUpdatePrompt.tsx` rendered once in the gateway app root (`app/app.tsx` or equivalent shell root): on `onNeedRefresh` renders a `role="status"` banner with translated message and Update / Later buttons (`global.pwa.*` keys in both gateway `en`/`ar-ly` `global.json`); Update calls `applyServiceWorkerUpdate()`. On `onOfflineReady` shows the ready message then dismisses.
- `app/pwa/clear-pwa-caches.ts`: `clearPwaCaches()` deletes every key returned by `caches.keys()` best-effort (no-op if `caches` is unavailable, never throws).
- `app/modules/login/logout.tsx`: clears PWA caches and awaits that promise before navigating to `logoutUrl` (or `/` fallback); the existing logout API call and selectors stay unchanged.
- Add `vite-plugin-pwa/client` types only if needed for config typing; do not import `virtual:pwa-register`.

**Installed-PWA login verification (manual, documented)** — on `http://localhost:9000` (gateway dev, `npm run watch`) or `http://localhost:8080` (compose), with `127.0.0.1 keycloak` in hosts: build/preview, install app (Chrome/Edge), open standalone window, sign in through Keycloak redirect, confirm authenticated mfg pages work and logout clears caches; offline reload shows shell with cached public browse data. External public HTTPS Keycloak remains an owner TODO; OIDC/manifest/service-worker URLs are relative or configurable.

### 2. Metering and entitlements (`mfg` backend)

**Configuration** — `config/MeteringProperties.java`, `@ConfigurationProperties(prefix = "mfg.metering")`, record `(Map<String, FeatureQuota> features)` with nested `record FeatureQuota(long limit, int costUnits)`. Validate non-blank feature names, `limit >= 0`, `costUnits >= 1`; copy map defensively. Registered explicitly in `MfgApp` alongside `IdentityProperties`/`OfferLifecycleProperties`. Defaults in `mfg/src/main/resources/config/application.yml`:

```yaml
mfg:
  metering:
    features:
      map_session:
        limit: 120
        cost-units: 1
      place_search:
        limit: 60
        cost-units: 1
      route_search:
        limit: 20
        cost-units: 1
```

`concierge_answer` is intentionally absent. An unconfigured feature is rejected.

**Policy** — pure `service/metering/QuotaPolicy.java`:

- `Period periodFor(Instant now)` → UTC calendar month `[start, end)`; start = first day 00:00 UTC, end = start + 1 month.
- `long earnedCredits(String feature, CreditSummary credits, long limit)` → `min(raw, 2 * limit)` where raw is `mapSessionCredits` for `map_session`, `routeSearchCredits` for `route_search`, otherwise 0; if `limit <= 0` then 0.
- `Entitlement evaluate(String feature, long limit, int costUnits, long used, CreditSummary credits)` → `used` (sum of `cost_units` this period), `earnedCredits`, `allowance = limit + earnedCredits`, `remaining = max(0, allowance - used)`, `allowed = remaining >= costUnits`.

**Persistence** — `repository/MeteringRepository.java` using `DatabaseClient` (same style as `LedgerRepository`):

- `Mono<Long> sumUsage(String userKey, String feature, Instant fromInclusive, Instant toExclusive)` → `SELECT COALESCE(SUM(cost_units), 0) FROM usage_event WHERE user_key = :userKey AND feature = :feature AND occurred_at >= :from AND occurred_at < :to`.
- `Mono<Void> insertUsage(String userKey, String feature, int costUnits, Instant occurredAt)` → `INSERT INTO usage_event (user_key, feature, cost_units, occurred_at) VALUES (...)`.

No schema change: the table already has `user_key` and `ix_usage_event__user_key`; merge re-keys `usage_event` rows automatically via `MergeRepository`. Quota consumption is soft accounting (concurrent requests may overshoot by one event; hard per-IP limits remain for public verbs).

**Service** — `service/metering/MeteringService.java` (injects `MeteringRepository`, `ConfirmService`, `MeteringProperties`, `Clock`):

- `Mono<MeteringViews.EntitlementsResponse> entitlements(String userKey)` — loads credits via `confirmService.ledger(userKey).map(LedgerResponse::credits)` and sums usage per configured feature for the current UTC month, returning features sorted by name plus `periodStart`/`periodEnd`.
- `Mono<MeteringViews.UsageResponse> record(String userKey, String feature)` — unknown feature → `ResponseStatusException(BAD_REQUEST, "Unknown metered feature")`; evaluate; if not allowed return `allowed=false` without inserting; otherwise insert one event with `costUnits` from config at `now`, then return `allowed=true` and the updated entitlement (`used + costUnits`).

**API** — `web/rest/MeUsageResource.java`, `@RequestMapping("/api/me")`:

- `GET /api/me/entitlements` → `identityService.resolveUserKey(exchange).flatMap(meteringService::entitlements)`.
- `POST /api/me/usage` body `{ "feature": "map_session" }` (`required = false`; missing/blank → 400 `Feature is required`) → resolve user key and record; 200 with `UsageResponse` whether allowed or not (graceful degradation; never a hard wall).

Response JSON shapes:

```json
GET /api/me/entitlements
{
  "features": [
    { "feature": "map_session", "limit": 120, "costUnits": 1, "used": 0,
      "earnedCredits": 0, "allowance": 120, "remaining": 120, "allowed": true }
  ],
  "periodStart": "2026-12-01T00:00:00Z",
  "periodEnd": "2027-01-01T00:00:00Z"
}

POST /api/me/usage  { "feature": "map_session" }
{ "allowed": true, "feature": "map_session", "costUnits": 1, "used": 1,
  "limit": 120, "earnedCredits": 0, "remaining": 119,
  "periodStart": "2026-12-01T00:00:00Z", "periodEnd": "2027-01-01T00:00:00Z" }
```

Generated `/api/usage-events/**` stays admin-only (D14) — no change to `SecurityConfiguration` patterns.

### 3. Map-session metering UI (`mfg` frontend)

- `app/modules/browse/api/metering-api.ts`: `ensureAnonymousIdentity()` → `POST /services/mfg/api/identity/anonymous` `{}`; `recordUsage(feature)` → `POST /services/mfg/api/me/usage` `{ feature }` returning `UsageResponse`.
- `BrowseResults.tsx` gates the map view: when `view === 'map'` and `nearbyOffers.length > 0` and the gate is idle, it enters `checking`, ensures an anonymous identity when not authenticated, then calls `recordUsage('map_session')`:
  - `allowed: true` → render the existing map section (`data-cy="results-map"`, `LazyOfferMap`) plus a small remaining-sessions line (`data-cy="map-sessions-remaining"`).
  - `allowed: false` → do **not** mount the map; render a `role="status"` notice (`data-cy="map-session-notice"`, `mfgBrowse.map.quotaExhausted`) and the nearby cards grid (`data-cy="results-nearby"`), i.e. the cheaper list surface (D10).
  - request error/unauthenticated failure → same degradation with `mfgBrowse.map.unavailable` notice.
  - Switching cards → map starts a new activation check; switching map → cards cancels/ignores stale results via a generation ref; changing city/query does not re-charge while the current map remains active.
  - While checking, show `mfgBrowse.map.loading` with `role="status"` (`data-cy="map-session-checking"`).
- Existing map toggle, localStorage persistence, default view `'map'` and all existing `data-cy` selectors remain unchanged.
- New `mfgBrowse` i18n keys (both locales): `map.quotaExhausted`, `map.sessionsRemaining` (with `{{remaining}}`), keeping existing keys/placeholders intact.

### 4. Share card (`mfg` frontend, `/plan`)

- `app/modules/plan/share-card.ts` (pure + injectable browser effects):
  - `buildShareCardModel({ totalSaved, locale, copy: { headline, subline, brand } })` → `{ locale, dir: locale === 'ar-ly' ? 'rtl' : 'ltr', brand, headline, subline, amount: formatAmount(totalSaved, locale), width: 1080, height: 1080 }`.
  - `buildShareCardSvg(model)` → self-contained SVG string (1080×1080) with brand gradient, decorative shapes, brand label, headline, large amount and subline; XML-escapes interpolated text; sets `direction` and `text-anchor="middle"` for `ar-ly` and LTR otherwise; uses a system font stack with Arabic fallback.
  - `renderShareCardPng(model, deps?)` → loads the SVG into an `Image`, draws it on a 1080×1080 canvas and resolves a `image/png` `Blob` (resolves `null` when canvas/Image/URL APIs are unavailable or fail).
  - `shareSavingsCard(model, deps?)` → creates the PNG `File` named `mfg-savings-${locale}.png`; if `navigator.canShare({ files })` and `navigator.share` exist, calls `navigator.share({ files: [file], title: model.headline })` and returns `'shared'`; on `AbortError` returns `'cancelled'`; otherwise triggers an `<a download>` object-URL download and returns `'downloaded'`; if PNG creation fails returns `'error'`.
  - D13: the card only renders the ledger `totalSaved`, which is the sum of graded `SavingsEvent` rows created by confirmed `USED` items; copy keys are fixed and tested, never free-form claims.
- `PlanPage.tsx`: when `isAuthenticated && plan.ledger` exists, render a share action in the ledger section: button `data-cy="share-card"` with `mfgPlan.share.button` (disabled + `mfgPlan.share.preparing` while rendering), and a `role="status"` output `data-cy="share-status"` for success/error/cancelled feedback. Clicking builds the model from `plan.ledger.totalSaved`, current `locale`, and translated copy (`mfgPlan.share.headline`, `mfgPlan.share.subline`, `mfgPlan.share.brand`), then awaits `shareSavingsCard`; errors/unavailable map to `mfgPlan.share.error`.
- New `mfgPlan` i18n keys in both locales: `share.button`, `share.preparing`, `share.headline` (contains `{{amount}}`), `share.subline`, `share.brand`, `share.shared`, `share.downloaded`, `share.error`. Headline example: en `"I saved {{amount}} with MFG"`, ar-ly `"وفّرت {{amount}} مع MFG"`; subline en `"Tracked in my MFG savings ledger"`, ar-ly `"مُسجّلة في سجل مدخراتي مع MFG"`. Existing plan keys and placeholders unchanged.

### 5. Accessibility pass (`mfg` frontend)

- Add `axe-core` devDependency to `mfg`; test helper `app/test-utils/axe.ts` exporting `runAxe(container)` that calls `axe.run(container, { rules: { 'color-contrast': { enabled: false } } })` and returns violations.
- Add automated specs rendering the consumer surfaces (with the same mocks/stores as the existing specs) and asserting zero axe violations: browse results + map/list toggle + intent/location controls, offer detail, plan page (authenticated + sign-in states), calendar page, and home/landing.
- Fix the violations surfaced (labels, roles, landmarks/heading order, accessible names on icon-only/controls, list semantics, focusable controls, `aria-*` state on toggles) without changing `data-cy` selectors or visual contracts.
- Manual review checklist documented in the plan: keyboard-only traversal, visible focus, screen-reader labels, RTL (`ar-ly`) layout, reduced-motion; color contrast deferred to manual check because happy-dom cannot evaluate it.

## File map

- Gateway new: `gateway/src/main/webapp/sw.ts`, `gateway/src/main/webapp/app/pwa/{cache-policy.ts,register-sw.ts,clear-pwa-caches.ts,PwaUpdatePrompt.tsx}` (+ specs)
- Gateway modified: `gateway/vite.config.ts`, `gateway/package.json` (+ root `package-lock.json`), `gateway/src/main/webapp/index.html`, `gateway/src/main/webapp/manifest.webapp` (removed), gateway app root component, `gateway/src/main/webapp/app/modules/login/logout.tsx` (+ spec), gateway `i18n/{en,ar-ly}/global.json`
- mfg backend new: `config/MeteringProperties.java`, `service/metering/{QuotaPolicy.java,MeteringService.java,MeteringViews.java}`, `repository/MeteringRepository.java`, `web/rest/MeUsageResource.java` (+ unit tests)
- mfg backend modified: `MfgApp.java`, `src/main/resources/config/application.yml`
- mfg frontend new: `modules/browse/api/metering-api.ts`, `modules/plan/share-card.ts`, `app/test-utils/axe.ts`, a11y specs
- mfg frontend modified: `modules/browse/components/BrowseResults.tsx` (+ spec), `i18n/{en,ar-ly}/mfgBrowse.json`, `modules/plan/components/PlanPage.tsx` (+ spec), `i18n/{en,ar-ly}/mfgPlan.json`, `mfg/package.json` (+ root lock)
- This design and the implementation plan in `docs/superpowers/plans/2026-12-26-mfg-plan-5-pwa-metering-polish.md`

## Testable acceptance criteria

- [ ] Gateway production build emits `manifest.webmanifest` and `sw.js`; manifest has name, 192/512 icons, `start_url`, standalone display; index links the manifest.
- [ ] Cache policy unit tests prove only anonymous public offer-search GETs and known map-tile hosts are cacheable; authenticated requests and `/me/`, `/identity/`, `/api/`, admin, auth paths are never cacheable; navigation fallback excludes service/API/auth paths.
- [ ] SW registration/update prompt tests prove `onNeedRefresh` appears on a waiting worker and Update posts `SKIP_WAITING`; unavailable service workers are a no-op.
- [ ] Logout tests prove `clearPwaCaches()` runs and completes before navigating to `logoutUrl`/fallback; cache deletion is best-effort.
- [ ] Backend unit tests prove UTC-month periods, credit caps at `2 × limit`, earned credits applied to `map_session`/`route_search` only, allowed/denied evaluations, cost-unit accounting, unknown feature 400, and no insert when exhausted.
- [ ] `POST /api/me/usage` records one `UsageEvent` with server-side `cost_units` and resolves anonymous keys via the existing identity flow; `/api/me/entitlements` returns configured features with period bounds.
- [ ] Browse UI tests prove map activation posts `map_session` (issuing an anonymous identity first when needed), renders the map on allowed, degrades to cards with a notice on denied/error, and re-checks on card→map toggle.
- [ ] Share card unit tests prove model/SVG formatting (en + ar-ly, escaping, RTL direction), share/download/error orchestration, file naming, and i18n copy compliance; PlanPage test proves the button calls sharing with `ledger.totalSaved`, shows status, and hides when not authenticated.
- [ ] Axe specs pass with zero violations for browse, detail, plan, calendar and home/landing; both locales have identical key sets.
- [ ] Targeted backend/frontend tests and gateway/mfg builds pass; changed files are prettier-formatted.

## Review focus

1. Service worker never caches authenticated or private responses; update waits for explicit user action; logout clears all caches before leaving.
2. Metering uses server-configured `costUnits`/limits (never client-supplied), UTC month boundaries, existing credits, and does not create rows on denial; anonymous and merged identities behave correctly.
3. Map degradation is graceful and accessible (status notice, cards still shown), and metering failures don't trap the UI.
4. Share card output is D13-compliant, escapes interpolated text, handles Arabic direction/RTL, and doesn't crash without canvas/Web Share (falls back to download/error).
5. Accessibility fixes preserve existing `data-cy` selectors and behavior; axe tests are real (not mocked away).
6. No billing code, no new schema migrations, no invented place/route/concierge endpoints, no hardcoded Keycloak host.

## Deferred / owner TODOs

- Public HTTPS Keycloak hostname + realm redirect URIs for external installed-PWA login (owner rollout; verify on localhost in Plan 5).
- Real `place_search`/`route_search`/`concierge_answer` features and their metering enforcement when those verbs exist.
- `map_session` definition refinements (e.g. server-side session ids/TTL) if scale requires; current unit is one metered POST per map activation.
- Hard quota enforcement/transactions for concurrent multi-device spending; current design is soft accounting per D10.
- `color-contrast` automated checks and full screen-reader matrix (manual only in this slice).
