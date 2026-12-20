# Offer Map View (Plan 3a.6) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a cards/map view toggle to the MFG landing and browse surfaces, a lazily loaded MapLibre map (MapTiler style with plain-OSM raster fallback) showing nearby offer pins with ResultCard popups, and nullable branch coordinates in the nearby API.

**Architecture:** The backend appends nullable `branchLatitude`/`branchLongitude` fields to `OfferSummary` (present for nearby offers, typed `NULL` for online-only offers) without changing the endpoint contract. On the frontend, view preference (`cards` default) is stored in localStorage via shared helpers; both surfaces render an accessible toggle and lazy-load `OfferMap` only when map view is active. `OfferMap` initializes MapLibre with an optional build-time `MAPTILER_KEY` or an inline OSM raster style, renders nearby branch pins (never online-only offers), watches geolocation for a vehicle marker, and overlays a ResultCard popup linked to offer detail.

**Tech Stack:** Spring WebFlux/R2DBC/PostgreSQL (`mfg` backend), React 19 + TypeScript + Vite + Vitest/happy-dom, MapLibre GL JS `6.23.0`, MapTiler `streets-v2` style URL or plain-OSM raster style JSON, Cypress.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` — `## Plan 3a.6 — Offer map view (pinned)` (lines 479-506) and delivery-sequence row 3a.6.

## Global Constraints

- No metering: `map_session` stays Plan 5 (D10).
- No route/corridor search, navigation, background tracking, map-first default, admin maps, Places, or Google Maps.
- Cards stay the default on first visit; last chosen view persists per device alongside the city key; toggle is accessible.
- MapLibre GL JS + MapTiler tiles when `MAPTILER_KEY` is non-empty; plain-OSM raster fallback when empty/whitespace; no test asserts on live map tiles or network map data.
- `ONLINE`-only offers are never pinned; nearby pins require non-null branch coordinates.
- Every UI string gets `en` and `ar-ly` translation keys; no hardcoded visible copy.
- Keep the existing nearby endpoint URL/params and anonymous GET behavior unchanged; only add nullable response fields.
- Do not change `docs/superpowers/mfg-timeline.md` (archived).

## Review Focus

- Geolocation denied, unavailable, or missing `watchPosition`: map still centres on the active location, no blocking dialog, and no unhandled error.
- Watch cleanup: clearing the watch on unmount and on switching back to cards; a late watch callback must not resurrect a marker after unmount.
- Pins: online-only offers and offers with missing/null branch coordinates never produce a pin; R2DBC queries still map online rows without missing-column errors.
- Lazy map loading: initial cards view must not import/load MapLibre; the map chunk loads only when switching to map.
- View persistence: `localStorage` read/write failures fall back to cards without crashing; invalid stored values normalize to cards; map/card toggles persist across landing and browse.
- Popup accessibility/tap-through: ResultCard inside the map popup opens the same offer detail as the card grid, and popup close is keyboard accessible.

---

### Task 1: Backend nearby branch coordinates

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/OfferSummary.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java`

**Interfaces:**

- Produces: `OfferSummary` record gains trailing components `Double branchLatitude, Double branchLongitude` (JSON names `branchLatitude`, `branchLongitude`); nullable and `null` on online rows.

- [ ] **Step 1: Write the failing assertions**

In `BranchSpatialRepositoryIT`, extend/add a test that maps `OfferSummary` from `findNearby` and `findOnline`: nearby rows have non-null `branchLatitude` and `branchLongitude` (matching the fixture branch coordinates), and online rows (`webook`) have both as `null`.

- [ ] **Step 2: Run the targeted test to verify it fails**

Run: `cd mfg && .\gradlew.bat test --tests "com.okta.developer.mfg.repository.BranchSpatialRepositoryIT"` (use Docker/Testcontainers; if targeting via npm, equivalent `npm run backend:unit:test --workspace mfg -- --tests ...`).
Expected: compile/test failure for missing record components/coordinates.

- [ ] **Step 3: Implement the SQL and record mapping**

- Append `Double branchLatitude, Double branchLongitude` to `OfferSummary` and update its Javadoc nullable list.
- `NEARBY_SQL`: select `b.latitude, b.longitude` in `near_branch` and `nb.latitude AS branch_latitude, nb.longitude AS branch_longitude` in `nearest`.
- `ONLINE_SQL`: add `NULL::double precision AS branch_latitude, NULL::double precision AS branch_longitude` next to existing null branch columns.
- `summary(Row)`: read `row.get("branch_latitude", Double.class)` / `row.get("branch_longitude", Double.class)` and pass them as the trailing `OfferSummary` arguments.

- [ ] **Step 4: Run the targeted test to verify it passes**

Run the same targeted test command; expected PASS.

- [ ] **Step 5: Commit**

`git add` the three files and commit `feat(mfg): expose branch coordinates on nearby offer summaries`.

---

### Task 2: Frontend types and view preference helpers

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/location.ts`
- Test: create `mfg/src/main/webapp/app/modules/browse/location.spec.ts`

**Interfaces:**

- Produces in `types.ts`: `OfferSummary` gains optional `branchLatitude?: number | null` and `branchLongitude?: number | null`.
- Produces in `location.ts`: `export type OfferView = 'cards' | 'map'`; `export const LAST_VIEW_STORAGE_KEY = 'mfg.browse.view'`; `export const readLastView = (storage: Storage): OfferView`; `export const writeLastView = (storage: Storage, view: OfferView): void`. `readLastView` returns `'map'` only for stored `'map'`, otherwise `'cards'`, and catches storage errors; `writeLastView` catches storage errors.

- [ ] **Step 1: Write failing unit tests**

In new `location.spec.ts` (Vitest, follow existing `browse-core.spec.ts` style): default with empty storage is `'cards'`; invalid value `'grid'` is `'cards'`; writing `'map'` then reading returns `'map'`; a throwing `getItem`/`setItem` storage does not throw and reads `'cards'`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg -- --run src/main/webapp/app/modules/browse/location.spec.ts`.
Expected: FAIL for missing exports.

- [ ] **Step 3: Implement**

Add the two optional fields to `OfferSummary` in `types.ts`. Add `OfferView`, `LAST_VIEW_STORAGE_KEY`, `readLastView`, `writeLastView` to `location.ts` using the same try/catch defensive style as `readLastCity`/`writeLastCity`.

- [ ] **Step 4: Run tests to verify they pass**

Same Vitest command; expected PASS.

- [ ] **Step 5: Commit**

Commit `feat(mfg): add offer view preference helpers and branch coordinate types`.

---

### Task 3: Accessible view toggle and i18n keys

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferViewToggle.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferViewToggle.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`
- Modify: `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`

**Interfaces:**

- Produces: `OfferViewToggle({ view, onChange }: { view: OfferView; onChange: (view: OfferView) => void })` rendering a `role="group"` with `aria-label={translate('mfgBrowse.view.label')}`, `data-cy="offer-view-toggle"`, and two buttons: Cards (`data-cy="offer-view-cards"`, `aria-pressed={view === 'cards'}`) and Map (`data-cy="offer-view-map"`, `aria-pressed={view === 'map'}`), calling `onChange` with the chosen view.
- Produces i18n keys under `mfgBrowse`:
  - en: `view.label` "Offer view", `view.cards` "Cards", `view.map` "Map"; `map.loading` "Loading map…", `map.unavailable` "Map unavailable", `map.recenter` "Recentre map", `map.vehicle` "Your location", `map.offerPin` "Offer: {{title}}", `map.close` "Close".
  - ar-ly: `view.label` "طريقة العرض", `view.cards` "بطاقات", `view.map` "خريطة"; `map.loading` "جارٍ تحميل الخريطة…", `map.unavailable` "الخريطة غير متاحة", `map.recenter` "إعادة تمركز الخريطة", `map.vehicle` "موقعك", `map.offerPin` "عرض: {{title}}", `map.close` "إغلاق".
- Place `view` and `map` blocks after `results` and before `offer` in both locale files, preserving key parity.

- [ ] **Step 1: Write failing component/i18n tests**

Test renders in `en` and `ar-ly` via `TranslatorContext`, asserts translate-derived labels, group label, `aria-pressed` states, and `onChange('map'/'cards')` callbacks. Assert both locale JSON key sets include the new keys (parity).

- [ ] **Step 2: Run tests to verify they fail**

`npm run webapp:test --workspace mfg -- --run src/main/webapp/app/modules/browse/components/OfferViewToggle.spec.tsx` — expected FAIL for missing component/keys.

- [ ] **Step 3: Implement the component and JSON keys**

Use existing translation style (`translate(...) as string`, react-bootstrap `Button` or native buttons with Bootstrap classes) and `data-cy` attributes above. Use `data-cy` and `aria-pressed`.

- [ ] **Step 4: Run tests to verify they pass**

Same Vitest command; expected PASS.

- [ ] **Step 5: Commit**

Commit `feat(mfg): add accessible offer view toggle and map translations`.

---

### Task 4: OfferMap component, MapLibre dependency and map config

**Files:**

- Modify: `mfg/package.json` + `package-lock.json` (add `maplibre-gl@6.23.0` via root workspace install)
- Modify: `mfg/vite.config.ts` (define `MAPTILER_KEY` from `process.env.MAPTILER_KEY || ''`)
- Modify: `mfg/src/main/webapp/app/typings.d.ts` (declare `const MAPTILER_KEY: string;`)
- Modify: `mfg/src/main/webapp/app/setup-tests.ts` (stub `MAPTILER_KEY: ''`)
- Modify: `mfg/module-federation.config.ts` (skip sharing `maplibre-gl`: `shareDependencies({ skipList: ['maplibre-gl'] })`)
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferMap.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/offer-map.scss` (map canvas/controls/pin/vehicle/popup + toggle styles)

**Interfaces:**

- Produces default-export `OfferMap` with props `{ offers: OfferSummary[]; centre: Coordinates; locale: string; onOpen: (id: number) => void }`.
- Produces named helper `resolveMapStyle(key: string): string | StyleSpecification` (MapTiler `https://api.maptiler.com/maps/streets-v2/style.json?key=<encoded>` when non-empty trimmed key; inline OSM raster style `https://tile.openstreetmap.org/{z}/{x}/{y}.png` with attribution "© OpenStreetMap contributors" otherwise).
- Root DOM: `data-cy="offer-map"`; canvas container; recenter button `data-cy="offer-map-recenter"` with `aria-label={translate('mfgBrowse.map.recenter')}`; popup sheet `data-cy="offer-map-popup"` containing `<ResultCard offer={selectedOffer} locale={locale} onOpen={onOpen} />` and close button `data-cy="offer-map-popup-close"`; pin buttons `data-cy="offer-map-pin"` `data-offer-id`; vehicle marker `data-cy="offer-map-vehicle"`; unavailable fallback `data-cy="offer-map-unavailable"`.
- Behavior: filter pins to `channel !== 'ONLINE' && branchLatitude != null && branchLongitude != null`; click pin selects offer popup; clicking ResultCard calls `onOpen(id)`; `navigator.geolocation.watchPosition` on mount (guard unavailable API), success updates vehicle marker, error/denial leaves no marker without dialog; `clearWatch` on unmount; recenter eases/pans to vehicle position when present else `centre`; prop centre updates map view; MapLibre init failure shows unavailable fallback; cleanup removes map/markers.

- [ ] **Step 1: Install the dependency**

Run from repo root: `npm install maplibre-gl@6.23.0 --workspace mfg`. Confirm `mfg/package.json` dependency and lockfile update.

- [ ] **Step 2: Write failing OfferMap tests with MapLibre mocked**

Mock `maplibre-gl` in `OfferMap.spec.tsx` (fake Map with `addControl`/`remove`/`easeTo`/`on` as needed; fake Marker with `setLngLat`/`addTo`/`remove` that appends/removes its element in container; stub `MAPTILER_KEY`). Test:

1. Map initializes with centre `[lon, lat]`, zoom, and OSM raster style when key empty; helper returns MapTiler URL with encoded key when key set.
2. Pins created only for non-online offers with both branch coordinates; online-only and missing-coordinate offers produce no pin.
3. Pin click opens popup with `ResultCard` content; clicking result card calls `onOpen(id)`; close button closes popup.
4. `watchPosition` starts on mount, successful callback creates vehicle marker, failure/denial creates none, `clearWatch` called on unmount.
5. Recenter calls map centering to vehicle when available, otherwise to prop centre; init throw renders unavailable fallback.

- [ ] **Step 3: Run tests to verify they fail**

`npm run webapp:test --workspace mfg -- --run src/main/webapp/app/modules/browse/components/OfferMap.spec.tsx` — expected FAIL for missing component/helper.

- [ ] **Step 4: Implement the component/config/styles**

Add Vite define/typings/test stub, federation skipList, new component (default import `maplibre-gl`, `import 'maplibre-gl/dist/maplibre-gl.css'`, `./offer-map.scss`), inline style helper, markers/popup/watch/recenter/cleanup. Follow existing SCSS/CSS variable conventions; include RTL-safe logical insets where practical.

- [ ] **Step 5: Run tests to verify they pass**

Same Vitest command; expected PASS. Also run `npm run prettier:format` / check only touched files if needed.

- [ ] **Step 6: Commit**

Commit `feat(mfg): add lazy-loadable MapLibre offer map component`.

---

### Task 5: Wire cards/map toggle and lazy map into landing and browse

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/home.scss` and/or `mfg/src/main/webapp/app/modules/browse/browse.scss` if local wrapper styling is needed.

**Interfaces:**

- Consumes: `OfferViewToggle`, `readLastView`/`writeLastView`, lazy `OfferMap`, `OfferSummary` coordinate fields, `CITY_CENTRES`.
- `UserHome` and `BrowseResults` each hold `view` local state initialized from `readLastView(localStorage)` (default cards), update localStorage with `writeLastView` on toggle, and render `OfferMap` only when `view === 'map'` inside `Suspense` with `translate('mfgBrowse.map.loading')` fallback.
- Landing: toggle in `mfg-user-home__section-head`; map replaces nearby cards grid using `nearbyOffers` and `centre={CITY_CENTRES[city]}`; online group remains accessible and never becomes pins.
- Browse: toggle in `browse-results__toolbar`; map replaces nearby section (data-cy map section) using `nearby` and `centre={coords ?? CITY_CENTRES[city]}`; online section remains. Existing loading/error/empty behavior preserved.

- [ ] **Step 1: Write failing surface tests**

Mock lazy `OfferMap` module in both specs with a lightweight component exposing received `offers` count/centre. Add tests:

- Landing defaults to cards (`landing-offers`), clicking `offer-view-map` sets localStorage `mfg.browse.view=map`, renders mock map with nearby offers and city centre, and online offers still render; clicking cards returns to cards and persists `cards`. Remembered `map` in localStorage renders map initially.
- Browse defaults to cards, toggling map persists and renders map with store nearby/centre (city centre or geolocation coords), online stays; returning cards unmounts map; remembered map renders map on initial mount; existing tests stay green.

- [ ] **Step 2: Run tests to verify they fail**

`npm run webapp:test --workspace mfg -- --run src/main/webapp/app/modules/home/components/UserHome.spec.tsx src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx` — expected FAIL.

- [ ] **Step 3: Implement wiring**

Add lazy imports (`React.lazy(() => import(...))`), Suspense fallback, `view` state/handler, toggle placement, conditional map vs nearby grid, keeping online blocks. Use existing `locale`, `handleOpenOffer`/`handleOpen` callbacks. Keep geolocation generation-ref discipline in `BrowseResults` untouched.

- [ ] **Step 4: Run tests to verify they pass**

Same Vitest command; expected PASS. Run all mfg frontend unit tests: `npm run webapp:test --workspace mfg`.

- [ ] **Step 5: Commit**

Commit `feat(mfg): wire cards and map views into landing and browse`.

---

### Task 6: E2E test, map key docs and branch verification

**Files:**

- Modify: `mfg/src/test/javascript/cypress/e2e/browse.cy.ts` (and interface fields in `browse-arabic.cy.ts` if needed)
- Modify: `mfg/AGENTS.md` (add short note under Commands/Gotchas: optional `MAPTILER_KEY` build env; empty uses plain-OSM raster fallback)
- Test: `mfg/src/test/javascript/cypress/e2e/browse.cy.ts`

**Interfaces:**

- Consumes existing nearby intercept fixture; add branch lat/lon to at least two nearby offers and ensure one online fixture has none.

- [ ] **Step 1: Add Cypress coverage**

In `browse.cy.ts`, add a test that visits browse with intercepted nearby response, sees cards by default, clicks `[data-cy="offer-view-map"]`, asserts `[data-cy="offer-map"]` and at least one `[data-cy="offer-map-pin"]` for a nearby offer with coordinates (ignore tile requests; do not assert live tile/network content), asserts no pin for the online-only offer id/title, clicks a pin, sees popup ResultCard, clicks it and reaches offer detail, then toggles back to cards. If headless WebGL/map init makes markers unreliable, stub the map canvas/init or restrict the DOM assertion to controls + unavailable fallback, but keep the toggle/persistence/pin popup contract tested where possible. Update any local `OfferSummary` Cypress interface with optional branch fields.

- [ ] **Step 2: Document optional MapTiler key**

Add a concise `mfg/AGENTS.md` note that `MAPTILER_KEY` is optional at build time; when unset the map uses plain OSM raster tiles.

- [ ] **Step 3: Run verification**

- `npm run webapp:test --workspace mfg`
- `npm run backend:nohttp:test --workspace mfg` (if backend touched)
- Targeted backend IT `BranchSpatialRepositoryIT`; full `npm run backend:unit:test --workspace mfg` if feasible (Docker required, ~10+ min)
- Frontend typecheck/build/lint/format commands from root `package.json`/mfg scripts (e.g. `npm run webapp:build --workspace mfg`, Prettier check on touched docs/files)
- Run mfg Cypress spec if the environment is available; otherwise report it as not run with the exact reason.

- [ ] **Step 4: Commit**

Commit `test(mfg): cover offer map view and document map tile key`.

---

## Self-Review Notes

- Spec coverage: toggle/persistence (Tasks 3, 5), MapLibre + MapTiler/OSM fallback (Task 4), vehicle `watchPosition` + recentre/fallback (Task 4), offer pins/popup with ResultCard and online exclusion (Tasks 4, 5), nearby API coordinates + DTO mapping test (Task 1, Task 2 types), no metering/non-goals (unchanged), i18n en/ar-ly (Task 3), verification/build/e2e (Task 6).
- Uncovered failure modes are captured in Review Focus and mapped to Task 4/5 tests.
- Type names consistent: `OfferView`, `OfferMapProps`, `branchLatitude`/`branchLongitude`, `LAST_VIEW_STORAGE_KEY`, data-cy names as listed.
