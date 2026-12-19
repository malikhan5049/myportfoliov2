# MFG Role-Aware Landing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the `/mfg` redirect-to-browse landing with a role-aware home: a consumer finance-companion landing for `ROLE_USER`, an admin operations landing for `ROLE_ADMIN`, and role-filtered mfg links on the gateway app card.

**Architecture:** `mfg/app/modules/home/home.tsx` keeps `REDIRECT_URL` restoration, waits for session fetch, then renders `UserHome` (offers preview via existing public `fetchNearby`, intent panel, finance spine empty states) or `AdminHome` (grouped generated-entity shortcuts derived from generated menu + static ops reference), or redirects anonymous visitors to `browse`. The gateway `CardMenu` filters remote landing links by optional `authorities` metadata; mfg marks its 15 generated-entity links `ROLE_ADMIN` and exposes a public "Browse offers" link.

**Tech Stack:** React, TypeScript, React Router, Redux Toolkit (`useAppSelector`), react-bootstrap/Bootstrap 5, `react-jhipster` i18n (`en` + `ar-ly`), Vite + Vitest + Testing Library, Module Federation.

**Spec:** `docs/superpowers/specs/2026-12-19-mfg-role-landing-design.md`
**Visual references:** `docs/superpowers/specs/2026-12-19-mfg-role-landing-user.png`, `docs/superpowers/specs/2026-12-19-mfg-role-landing-admin.png`, HTML/CSS mockups in `docs/superpowers/specs/mockups/`.

## Global Constraints

- No backend changes; no new network APIs except existing public `GET /services/mfg/api/offers/nearby` via `fetchNearby`.
- Do not modify generated entity screens/routes/menu (`entities/**` is read-only, including `entities/menu.tsx`).
- `/mfg/browse` stays unauthenticated and unchanged; `/mfg` and `/mfg/*` route guards stay unchanged.
- Every visible UI string uses an i18n key mirrored in both `mfg/src/main/webapp/i18n/en/*.json` and `mfg/src/main/webapp/i18n/ar-ly/*.json`; no hardcoded strings.
- Admin shortcut tests must derive expected entities from generated `entities/menu.tsx`, never a frozen hand copy.
- Use existing design tokens/CSS variables from `mfg/src/main/webapp/app/app.scss`; support light/dark and RTL (`ar-ly`).
- Run npm commands from repo root with `--workspace`; targeted Vitest can be run from the app folder with `npx vitest run <path>`.

## Review Focus

1. **Offers never gated by intent** — `UserHome` fetches offers on mount before any "What do you want?" interaction; a user opening the page sees results/loading immediately. Pinned by `UserHome.spec.tsx` initial-fetch test.
2. **Stored `REDIRECT_URL` still wins** — a pending redirect after login must not be replaced by role landing; pinned by existing redirect assertions in `home.spec.tsx`.
3. **Session-fetch race** — before `sessionHasBeenFetched` is true, `Home` shows loading and never redirects a signed-in admin to browse; pinned by `home.spec.tsx` loading test.
4. **Admin links never leak to `ROLE_USER`** — gateway card menu shows links without `authorities` immediately, hides `ROLE_ADMIN` links for users and while authorities are empty; pinned by `card-menu.spec.tsx`.
5. **Arabic/RTL completeness** — every new `home.*` key and all `mfgLanding.menu.*` labels exist in `ar-ly` as well as `en`; pinned by key resolution tests in `menu-links.spec.tsx` and `AdminHome.spec.tsx`.

---

### Task 1: mfg landing menu links — role metadata + landing i18n

**Files:**
- Modify: `mfg/src/main/webapp/app/landing/menu-links.tsx`
- Modify: `mfg/src/main/webapp/app/landing/menu-links.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/landing.json`
- Create: `mfg/src/main/webapp/i18n/ar-ly/landing.json`

**Interfaces:**
- Produces:
  ```ts
  export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string; authorities?: string[] };
  export const parseEntityMenuLinks: (source: string) => LandingMenuLink[];
  export const landingMenuLinks: LandingMenuLink[];
  // default export unchanged: () => Promise<LandingMenuLink[]>
  ```
- `landingMenuLinks` order: `{ id: 'browse', labelKey: 'mfgLanding.menu.browse', to: '/mfg/browse' }` first, then the 15 generated entity links in `entities/menu.tsx` order, each with `authorities: ['ROLE_ADMIN']`.

- [ ] **Step 1: Update the failing contract test**

In `menu-links.spec.tsx` (keep fs-derived `entityPaths` from `../entities/menu.tsx`), assert:
- `links[0]` equals the browse link with `to: '/mfg/browse'`, `labelKey: 'mfgLanding.menu.browse'`, and no `authorities`.
- `links.slice(1).map(l => l.to)` equals `entityPaths` (order + completeness).
- Every entity link has `authorities` equal to `['ROLE_ADMIN']`.
- Every `labelKey` resolves in BOTH `../../i18n/en/landing.json` and `../../i18n/ar-ly/landing.json` (load both JSON files).
- ids remain unique.

Run: `npx vitest run src/main/webapp/app/landing/menu-links.spec.tsx` (workdir `mfg`)
Expected: FAIL (missing browse link / authorities / `ar-ly/landing.json`).

- [ ] **Step 2: Implement raw-derived links + metadata**

In `menu-links.tsx` follow `payments/src/main/webapp/app/landing/menu-links.tsx`: import `entityMenuSource from '../entities/menu.tsx?raw'` (relative import, not `app/` alias). Export `parseEntityMenuLinks(source)` using the same regex `/<MenuItem\b[^>]*\bto="([^"]+)"[^>]*>\s*<Translate\s+contentKey="([^"]+)"/g`, filtered to `/mfg/`, mapping `id` from last path segment and keeping `to`/`labelKey`. Export `PUBLIC_BROWSE_LINK` or inline the browse link. Build `landingMenuLinks = [browseLink, ...parseEntityMenuLinks(entityMenuSource).map(l => ({ ...l, authorities: ['ROLE_ADMIN'] }))]`. Keep top-level `await registerTranslations()`. Keep default export thunk returning `Promise.resolve(landingMenuLinks)`.

- [ ] **Step 3: Add translations**

Add `"browse": "Browse offers"` under `mfgLanding.menu` in `en/landing.json`, and create `ar-ly/landing.json` with the same `mfgLanding.menu` keys (browse = `"تصفح العروض"`; Arabic labels for all 15 entities, e.g. `cardProduct`: `"منتجات البطاقات"`, `userCard`: `"بطاقاتك"`, `merchant`: `"التجار"`, `branch`: `"الفروع"`, `offer`: `"العروض"`, `offerWindow`: `"فترات العروض"`, `eligibilityRule`: `"قواعد الأهلية"`, `membershipProgramme`: `"برامج العضوية"`, `commitment`: `"الالتزامات"`, `commitmentItem`: `"عناصر الالتزام"`, `savingsEvent`: `"أحداث التوفير"`, `budgetEnvelope`: `"مظاريف الميزانية"`, `saleSeason`: `"مواسم التخفيضات"`, `preferenceSignal`: `"إشارات التفضيل"`, `usageEvent`: `"أحداث الاستخدام"`).

- [ ] **Step 4: Run test and commit**

Run: `npx vitest run src/main/webapp/app/landing/menu-links.spec.tsx` (workdir `mfg`)
Expected: PASS.

```bash
git add mfg/src/main/webapp/app/landing/menu-links.tsx mfg/src/main/webapp/app/landing/menu-links.spec.tsx mfg/src/main/webapp/i18n/en/landing.json mfg/src/main/webapp/i18n/ar-ly/landing.json
git commit -m "feat(mfg): add role metadata and browse link to landing menu links"
```

---

### Task 2: Gateway card menu — filter links by authority

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/load-landing-menu-links.ts`
- Modify: `gateway/src/main/webapp/app/modules/landing/card-menu.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/widget-mode.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/card-menu.spec.tsx`

**Interfaces:**
- Consumes: `LandingMenuLink.authorities?: string[]` from the remote (Task 1).
- Produces:
  ```ts
  // load-landing-menu-links.ts
  export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string; authorities?: string[] };
  // card-menu.tsx
  export const filterLinksForAuthorities: <T extends { authorities?: string[] }>(links: T[], authorities?: string[]) => T[];
  export interface CardMenuProps { card: IAppCard; authorities?: string[]; }
  // app-card-grid.tsx: AppCardGridProps gains `authorities?: string[]`
  // widget-mode.tsx: WidgetBoardProps gains `authorities?: string[]`
  ```

- [ ] **Step 1: Add failing authority tests to `card-menu.spec.tsx`**

Extend the mocked loader links with an admin-gated link (e.g. `{ id: 'offer', labelKey: 'mfgLanding.menu.offer', to: '/mfg/offer', authorities: ['ROLE_ADMIN'] }`) plus an ungated link. Add tests:
- User with `authorities={['ROLE_USER']}`: sees the ungated link, does not see `/mfg/offer`; menu has 1 item.
- Admin with `authorities={['ROLE_USER', 'ROLE_ADMIN']}`: sees both links.
- No/empty authorities: sees only ungated link; when loader returns only an admin-gated link, renders empty state `No menu links` and `role="status"` (no `role="menu"`).
- External `menuLinks` are unaffected by authorities.
Keep existing tests: pass no `authorities` prop where links have no metadata so they keep passing.

Run: `npx vitest run src/main/webapp/app/modules/landing/card-menu.spec.tsx` (workdir `gateway`)
Expected: FAIL (prop/helper not implemented).

- [ ] **Step 2: Implement filtering and thread authorities**

Add optional `authorities?: string[]` to gateway `LandingMenuLink`. In `card-menu.tsx` export `filterLinksForAuthorities`: link visible when `!link.authorities?.length || link.authorities.some(a => (authorities ?? []).includes(a))`. Add optional `authorities` prop to `CardMenu`; compute `visibleInternalLinks = useMemo(() => filterLinksForAuthorities(internalLinks, authorities), [internalLinks, authorities])`; use it for `linkCount`, menu `role`, empty state and rendered internal items.

Thread `authorities` optionally: `landing.tsx` passes `authorities={account?.authorities}` to `<WidgetBoard>` (near line 277; `account` is already in scope); `WidgetBoard`/`WidgetBoardProps` passes it to `<AppCardGrid>`; `AppCardGrid`/`AppCardGridItem`/`CardSlot` pass to `<CardMenu card={card} authorities={authorities} />`. Defaults stay optional so existing tests rendering `WidgetBoard`/`CardMenu` without the prop compile.

- [ ] **Step 3: Run tests and commit**

Run: `npx vitest run src/main/webapp/app/modules/landing/card-menu.spec.tsx` (workdir `gateway`)
Expected: PASS. Also run `npx vitest run src/main/webapp/app/modules/landing/landing.spec.tsx src/main/webapp/app/modules/landing/widget-mode.spec.tsx` (workdir `gateway`) Expected: PASS.

```bash
git add gateway/src/main/webapp/app/modules/landing/load-landing-menu-links.ts gateway/src/main/webapp/app/modules/landing/card-menu.tsx gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx gateway/src/main/webapp/app/modules/landing/widget-mode.tsx gateway/src/main/webapp/app/modules/landing/landing.tsx gateway/src/main/webapp/app/modules/landing/card-menu.spec.tsx
git commit -m "feat(gateway): filter app card menu links by authority"
```

---

### Task 3: Admin landing — catalog, component, i18n, styles, tests

**Files:**
- Create: `mfg/src/main/webapp/app/modules/home/admin-catalog.ts`
- Create: `mfg/src/main/webapp/app/modules/home/components/AdminHome.tsx`
- Create: `mfg/src/main/webapp/app/modules/home/components/AdminHome.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/home.json`
- Modify: `mfg/src/main/webapp/i18n/ar-ly/home.json`
- Create: `mfg/src/main/webapp/app/modules/home/home.scss` (imported by `AdminHome.tsx`)

**Interfaces:**
- Consumes: `landingMenuLinks` from `app/landing/menu-links` (Task 1).
- Produces:
  ```ts
  // admin-catalog.ts
  export interface AdminEntityGroup { id: string; titleKey: string; links: LandingMenuLink[]; }
  export const ADMIN_GROUP_DEFINITIONS: { id: string; titleKey: string; entityIds: string[] }[];
  export const entityDescriptionKey: (id: string) => string;
  export const buildAdminGroups: (links?: LandingMenuLink[]) => AdminEntityGroup[];
  // components/AdminHome.tsx
  export const AdminHome = () => JSX.Element;
  ```

- [ ] **Step 1: Write the failing AdminHome tests**

`AdminHome.spec.tsx`:
- Register translations for `en` and `ar-ly` using `i18n/en/home.json`, `i18n/en/landing.json`, `i18n/ar-ly/home.json`, `i18n/ar-ly/landing.json` via `TranslatorContext.registerTranslations`.
- Render `<MemoryRouter><AdminHome /></MemoryRouter>`.
- Assert heading `Operations overview`, admin badge/eyebrow, `View public browse` link to `browse`, four group headings (`Catalogue`, `Offers & rules`, `User finance`, `Signals`), and the two reference titles (`Offer import`, `Dataset tiers`) plus endpoint text `/api/admin/offers/import`, `CORE`, `BACKGROUND`.
- Contract guard: read generated `app/entities/menu.tsx` from disk with `fs.readFileSync` (like `menu-links.spec.tsx`), extract `/mfg/...` paths via `/to="(\/mfg\/[^"]+)"/g`; flatten `buildAdminGroups()` links; assert every generated path appears exactly once and flattened paths set equals generated set; assert exactly 15 links.
- i18n guard: collect every `home.admin.*` key used (group titles, 15 descriptions, headings, labels) and assert all resolve in both en and ar-ly `home.json` (dot-path helper, same as menu-links spec). Assert every shortcut's `labelKey` resolves in both locales' `landing.json`.

Run: `npx vitest run src/main/webapp/app/modules/home/components/AdminHome.spec.tsx` (workdir `mfg`)
Expected: FAIL (files/keys missing).

- [ ] **Step 2: Implement catalog + component + i18n + styles**

`admin-catalog.ts`: group definitions in this order:
- `catalogue` (`home.admin.groups.catalogue`): `card-product`, `merchant`, `branch`, `sale-season`, `membership-programme`
- `offers` (`home.admin.groups.offers`): `offer`, `offer-window`, `eligibility-rule`
- `finance` (`home.admin.groups.finance`): `user-card`, `budget-envelope`, `commitment`, `commitment-item`, `savings-event`
- `signals` (`home.admin.groups.signals`): `preference-signal`, `usage-event`

`entityDescriptionKey` maps ids to camelCase home keys `home.admin.entities.cardProduct` etc. (15 keys). `buildAdminGroups(links = landingMenuLinks)` filters out `id === 'browse'`, indexes by id, returns groups with mapped links in definition order.

`AdminHome.tsx`: top-level `await registerTranslations()`. Render structure/classes matching the admin mockup: `.mfg-home.mfg-admin-home` root (`data-testid="admin-home"`), hero `.mfg-home__hero` with admin badge, `<h1>` `home.admin.title`, subtitle, `<Link to="browse" className="mfg-home__ghost-btn" data-cy="admin-view-browse">`; groups `<section className="mfg-home__group">` each with `<h2>` title and count, grid `.mfg-home__entity-grid` of `<Link to={link.to} className="mfg-home-tile" data-cy={`admin-entity-${link.id}`}>` containing an icon tile (import icons from `@fortawesome/free-solid-svg-icons` + `FontAwesomeIcon`), entity label via `translate(link.labelKey)`, short description via `translate(entityDescriptionKey(link.id))`, chevron. Info row `.mfg-home__info-row` with two cards: Offer import (title, `<code>POST /api/admin/offers/import</code>`, body) and Dataset tiers (CORE/BACKGROUND pills + descriptions).

Add `home.admin.*` keys to BOTH `en/home.json` and `ar-ly/home.json`: badge, title, subtitle, viewPublicBrowse, groups.*, entities.* (15 descriptions matching mockup: Card Products "Card networks, tiers and issuers", etc.), import.title/body, tiers.title/core/background. Use real Arabic translations.

`home.scss`: scoped `.mfg-home` styles using app CSS variables/tokens; hero, pill badge, ghost button, grid layout (`repeat(5, minmax(0,1fr))` on desktop, responsive collapse), tiles, icon tiles, info row; light/dark via variables; logical properties/auto margins for RTL. Import `./home.scss` from `AdminHome.tsx` (or create file and import in both; also imported in Task 5 home). Use mockup HTML/CSS in `docs/superpowers/specs/mockups/2026-12-19-mfg-role-landing-admin.html` as the visual reference.

- [ ] **Step 3: Run tests and commit**

Run: `npx vitest run src/main/webapp/app/modules/home/components/AdminHome.spec.tsx` (workdir `mfg`)
Expected: PASS.

```bash
git add mfg/src/main/webapp/app/modules/home mfg/src/main/webapp/i18n/en/home.json mfg/src/main/webapp/i18n/ar-ly/home.json
git commit -m "feat(mfg): add admin operations landing"
```

---

### Task 4: User landing — offers preview, intent, finance spine, tests

**Files:**
- Create: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx`
- Create: `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/home.scss`
- Modify: `mfg/src/main/webapp/i18n/en/home.json` and `ar-ly/home.json`

**Interfaces:**
- Consumes: `fetchNearby` (`app/modules/browse/api/browse-api`), `CITY_CENTRES, DEFAULT_CITY, DEFAULT_RADIUS_M, readLastCity, writeLastCity` (`browse/location`), `INTENT_CHIPS, categoriesForChips, IntentChip` (`browse/intent`), `ResultCard` (`browse/components/ResultCard`), `IntentPanel` (`browse/components/IntentPanel`), `LocationPicker` (`browse/components/LocationPicker`), `OfferSummary` (`browse/api/types`).
- Produces: `export const UserHome = () => JSX.Element`.

- [ ] **Step 1: Write failing UserHome tests**

`UserHome.spec.tsx` setup: spy `axios.get` with `vi.spyOn(axios, 'get')`; clear `localStorage`; register `en` + `ar-ly` `home.json`, `mfgBrowse.json`, `landing.json` as needed; render within a store `configureStore({ reducer: { authentication: authenticationReducer, locale: localeReducer } })` with preloaded account `{ login: 'sara', authorities: ['ROLE_USER'] }`, and `MemoryRouter initialEntries={['/mfg']}` with routes `/mfg` and `/mfg/browse/offers/:id` plus `/mfg/browse` stub. Tests:
1. **Immediate fetch**: on mount `axios.get` called with `/services/mfg/api/offers/nearby` and params `expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000, limit: 6 })` — before any intent interaction.
2. **Renders offers + spine**: resolved `{ data: { nearby: [offer1], online: [], ... } }` renders offer title via `ResultCard` (`offer-title`), heading `Nearby offers`, `Browse all offers` link href `/mfg/browse`, and finance spine tiles with `No cards linked yet`, `No budget plan yet`, `No savings recorded yet`, each with `Coming soon`.
3. **Saved city**: set `localStorage.setItem('mfg.browse.city', 'KHOBAR')` before render; first call uses Khobar coords `lat: 26.2172, lon: 50.1971`; clicking `[data-cy="city-riyadh"]` refetches with Riyadh coords and writes `RIYADH` to localStorage.
4. **Intent narrows**: click `[data-cy="landing-intent-button"]`, panel visible (`intent-panel`); click `[data-cy="intent-chip-eat"]` triggers refetch whose params include `categories: 'DINING,GROCERY'`; applying free text `coffee` triggers `q: 'coffee'`; clear restores params without categories/q; offers were visible before opening intent.
5. **Card navigation**: clicking a result card navigates to `/mfg/browse/offers/<id>` (renders detail stub).
6. **Error + retry**: rejected axios shows error alert; clicking retry (`[data-cy="landing-offers-retry"]`) issues another GET and renders results when resolved.
7. **i18n keys**: all new `home.user.*` keys resolve in both `en/home.json` and `ar-ly/home.json`.

Run: `npx vitest run src/main/webapp/app/modules/home/components/UserHome.spec.tsx` (workdir `mfg`)
Expected: FAIL.

- [ ] **Step 2: Implement UserHome**

Top-level `await registerTranslations()`. Root `.mfg-home.mfg-user-home` (`data-testid="user-home"`). Hero: eyebrow `home.user.eyebrow`, `<h1>` greeting using `account?.firstName || account?.login` with `home.user.greeting` / plain fallback if no name, subtitle `home.user.subtitle`; right side renders `<LocationPicker city={city} onSelectCity={handleCity} onUseMyLocation={() => navigate('browse')} />`.

State: `city` lazy from `readLastCity(localStorage)`; `intentOpen`; `selectedChips`; `queryText`; `offers: OfferSummary[]`; `loading`; `error`; `reloadKey`. `useEffect([city, selectedChips, queryText, reloadKey])` fetches immediately with active-request guard:
```ts
const centre = CITY_CENTRES[city];
fetchNearby({
  lat: centre.lat, lon: centre.lon, radius: DEFAULT_RADIUS_M, limit: 6,
  categories: categoriesForChips(selectedChips),
  q: queryText.trim() || undefined,
}).then(res => setOffers(res.nearby)).catch(...)
```
City handler calls `setCity`, `writeLastCity(localStorage, next)`. Prominent button `home.user.whatDoYouWant` (`data-cy="landing-intent-button"`, `aria-expanded`, `aria-controls="browse-intent-panel"`), hint `home.user.intentHint`, then `<IntentPanel ...>` reusing existing component with parent state (toggle chip, apply text, clear both, close). Section "Nearby offers" (`home.user.nearbyOffers`) with `<Link to="browse">` (`home.user.browseAll`); loading/error(alert + retry button)/empty states reuse `mfgBrowse.results.loading|error|retry|empty`; offers grid uses `ResultCard` with `locale` from `state.locale?.currentLocale || 'en'`, `onOpen={id => navigate(`browse/offers/${id}`)}`. Finance spine section `home.user.financeTitle` with 3 static cards (no links/buttons): Your cards / Monthly plan / Savings ledger using keys above + `Coming soon` pill. City note `home.user.cityNote` with translated city label (`mfgBrowse.city.riyadh|khobar`).

Add `home.user.*` keys to both `en/home.json` and `ar-ly/home.json` (eyebrow, greeting, greetingPlain, subtitle, whatDoYouWant, intentHint, nearbyOffers, browseAll, financeTitle, comingSoon, cards.title/empty/why, plan.title/empty/why, savings.title/empty/why, cityNote). Extend `home.scss` with user hero, intent panel spacing, offers grid, spine cards (match `docs/superpowers/specs/mockups/2026-12-19-mfg-role-landing-user.html` tokens).

- [ ] **Step 3: Run tests and commit**

Run: `npx vitest run src/main/webapp/app/modules/home/components/UserHome.spec.tsx` (workdir `mfg`)
Expected: PASS.

```bash
git add mfg/src/main/webapp/app/modules/home mfg/src/main/webapp/i18n/en/home.json mfg/src/main/webapp/i18n/ar-ly/home.json
git commit -m "feat(mfg): add user finance-companion landing"
```

---

### Task 5: Role-aware Home wiring, loading state, regression tests

**Files:**
- Modify: `mfg/src/main/webapp/app/modules/home/home.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/home.spec.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/home.json` and `ar-ly/home.json` (add `home.loading`)

**Interfaces:**
- Consumes: `UserHome` (Task 4), `AdminHome` (Task 3), `hasAnyAuthority` from `app/shared/auth/private-route`, `Authority` from `app/shared/jhipster/constants`.
- Behavior: preserve `REDIRECT_URL` effect; while `!sessionHasBeenFetched && !isAuthenticated` show loading status; `ROLE_ADMIN` → `<AdminHome />`; else `ROLE_USER` or authenticated → `<UserHome />`; else `<Navigate to="browse" replace />`.

- [ ] **Step 1: Update `home.spec.tsx` to be failing**

Wrap renders in a Redux `Provider` with `configureStore({ reducer: { authentication, locale: localeReducer } })` and preloaded auth state; mock `./components/UserHome` and `./components/AdminHome` with simple sentinel components so the spec tests wiring only. Tests:
- Existing stored `REDIRECT_URL` behavior still works (update old tests to provide store; keep URLs `/` and `/mfg`).
- Anonymous with `sessionHasBeenFetched: true, isAuthenticated: false, authorities: []` in `/mfg` redirects to `/mfg/browse` sentinel.
- `sessionHasBeenFetched: false` with no auth renders loading status (`[data-cy="home-loading"]`), does not redirect.
- `ROLE_USER` (`isAuthenticated: true`, authorities `['ROLE_USER']`) renders user-home sentinel.
- `ROLE_ADMIN` + `ROLE_USER` (admin) renders admin-home sentinel.
- `ROLE_ADMIN` only renders admin-home sentinel.

Run: `npx vitest run src/main/webapp/app/modules/home/home.spec.tsx` (workdir `mfg`)
Expected: FAIL.

- [ ] **Step 2: Implement role branching**

Update `home.tsx`: top-level `await registerTranslations()` (import from `app/shared/reducers/locale`, `translate` from `react-jhipster`); keep current `REDIRECT_URL` effect intact (`useLocation`, `REDIRECT_URL`); select `authentication = useAppSelector(state => state.authentication)`; derive `authorities = authentication?.account?.authorities ?? []`, `isAuthenticated = authentication?.isAuthenticated ?? false`, `fetched = authentication?.sessionHasBeenFetched ?? false`. If `!fetched && !isAuthenticated` return `<p className="text-body-secondary" role="status" data-cy="home-loading">{translate('home.loading')}</p>`. If `hasAnyAuthority(authorities, [Authority.ADMIN])` return `<AdminHome />`. If `hasAnyAuthority(authorities, [Authority.USER]) || isAuthenticated` return `<UserHome />`. Otherwise return `<Navigate to="browse" replace />`. Add `home.loading` to both locales.

- [ ] **Step 3: Run tests and commit**

Run: `npx vitest run src/main/webapp/app/modules/home/home.spec.tsx` (workdir `mfg`)
Expected: PASS.

```bash
git add mfg/src/main/webapp/app/modules/home/home.tsx mfg/src/main/webapp/app/modules/home/home.spec.tsx mfg/src/main/webapp/i18n/en/home.json mfg/src/main/webapp/i18n/ar-ly/home.json
git commit -m "feat(mfg): route /mfg landing by role"
```

---

### Task 6: Full verification and formatting

**Files:** all changed files.

- [ ] **Step 1: Run mfg and gateway frontend tests**

Run from repo root:
```bash
npm run webapp:test --workspace mfg
npm run webapp:test --workspace gateway
```
Expected: all suites PASS (no regressions in browse tests, microfrontend wiring tests, landing specs).

- [ ] **Step 2: Check formatting**

Run: `npm run prettier:check`
Expected: PASS; if it reports the changed files, run `npm run prettier:format` on them and commit the formatting fix.

- [ ] **Step 3: Build check**

Run: `npm run build --workspace mfg` and `npm run build --workspace gateway` (or repo-root `npm run build` if fast enough).
Expected: both builds succeed; if a build script issues a production compile, fix any TypeScript/Vite errors and re-run.

```bash
git status --short
```
Expected: only intended files modified; design/plan/mockup artifacts present; commit any remaining formatting/fix changes.
