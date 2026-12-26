# MFG role-aware landing redesign

Date: 2026-12-19
Status: proposed
App: `mfg` (Finance Guy), with one small gateway card-menu change

## Intent

Clicking the Finance Guy app from the gateway opens `/mfg`, whose remote landing (`mfg/src/main/webapp/app/modules/home/home.tsx`) currently redirects everyone to `/mfg/browse` — the anonymous offers list. That screen explains nothing about the product and ignores the signed-in role.

The product spec (`docs/superpowers/specs/2026-12-12-mfg-design.md`) describes a finance companion for KSA households, not a deals app:

- **D5** — home opens on offers near the user immediately; "What do you want?" sits above the list and narrows it, never gates it.
- **G3/G4** — cards, monthly plan/budget envelope and savings ledger stay visible even though browse is the only consumer surface built so far.
- **D14** — generated entity screens are admin-only; consumer surfaces are bespoke. No user-facing surface may be a generated entity screen.
- **D6** — `/mfg/browse` is anonymous-first and stays public.

The redesign gives each role its own `/mfg` landing:

- **`ROLE_USER`** → consumer finance-companion home (offers + intent + honest finance-spine empty states).
- **`ROLE_ADMIN`** → admin operations home (grouped entity shortcuts + dataset/import reference).
- **Anonymous / no role** → existing `/mfg/browse` (unchanged).

## Goals

1. `/mfg` renders a role-appropriate landing instead of redirecting everyone to browse.
2. A regular user immediately sees useful offers near their saved/default city, a prominent "What do you want?" control, and the finance spine (cards, plan, savings) with honest empty states.
3. An admin immediately sees the 15 generated entity screens organised into meaningful groups, plus a concise reference for offer import and CORE vs BACKGROUND datasets.
4. Regular users no longer see admin entity links on the Finance Guy card in the gateway landing (they are admin-only routes and 403 for `ROLE_USER`).
5. Existing behaviour stays intact: stored `REDIRECT_URL` handling, public anonymous `/mfg/browse`, admin generated routes, and no backend changes.

## Non-goals / anti-goals

- Not building auth-on-first-commitment, card linking, budget envelope editing, savings ledger, calendar, or social proof — those belong to later plans. The user landing must not fake them or link to admin-only screens.
- Not creating stats/count APIs or inventing backend endpoints. Everything the landing shows comes from existing public GETs (`/api/offers/nearby`) or static navigation/i18n.
- Not changing `/mfg/browse` or its public contract.
- Not changing generated entity screens/routes/menu (`D14`, plan 3a final verification).
- Not using hardcoded UI strings; no map-first hero; no English-only Arabic fallback.

## Constraints and facts

- Gateway routes (`gateway/src/main/webapp/app/routes.tsx`): `/mfg/browse/*` public → `MfgBrowse`; `/mfg` → `MfgLanding` inside `PrivateRoute hasAnyAuthorities=[USER]`; `/mfg/*` → `MfgRoutes` inside `PrivateRoute [USER]`. `mfg/module-federation.config.ts` exposes `./landing` → `./app/modules/home/home`. Update 2026-12-26 (issue #81): the exact gateway landing routes for all services (`/blog`, `/store`, `/orders`, `/payments`, `/mfg`) are public; the `/<service>/*` splat routes, admin/catch-all and gateway `/` (unless a stored post-login target needs restoring) remain guarded.
- Keycloak dev realm (`docker-compose/realm-config/jhipster-realm.json`): user `admin` is in groups `/Admins` and `/Users` (holds both `ROLE_ADMIN` and `ROLE_USER`); user `user` has `ROLE_USER`. Branch on `ROLE_ADMIN` first, then `ROLE_USER`. Admin-only principals without `ROLE_USER` are out of scope: `/<service>/*` route guards stay as they are (`/mfg/*` remains `[USER]`), and the admin landing is reached by admins who also hold `ROLE_USER`.
- mfg standalone routes mirror this: index → `Home`; `browse/*` public; `admin/*` ADMIN; `mfg/*` USER entities. Standalone `App` dispatches `getSession()` and `getProfile()` on mount, so `sessionHasBeenFetched` becomes true there too; `Home` must wait for it before branching.
- `mfg/src/main/webapp/app/shared/reducers/authentication.ts`: `state.authentication.{isAuthenticated, sessionHasBeenFetched, account.authorities}`; account may be `{}` before fetch.
- Existing browse building blocks in `mfg/src/main/webapp/app/modules/browse/`: `api/browse-api.ts` (`fetchNearby`), `location.ts` (`RIYADH`/`KHOBAR` centres, `mfg.browse.city` storage, default radius 10 km), `intent.ts` (`EAT`→DINING+GROCERY, `FUN`→ENTERTAINMENT, `SHOP`→SHOPPING), `components/ResultCard.tsx`, `components/IntentPanel.tsx`, `components/LocationPicker.tsx`, `display-text.ts`.
- Public API available today: `GET /api/offers/nearby` (requires `lat`/`lon`; `radius` default 10000 clamped 1–50 km; `limit` default 50 clamped 1–200; optional `categories`, `q`, `cardProductId(s)`, `eligibilityKind`), `GET /api/public/offers/{id}`, `GET /api/public/card-products`, `GET /api/public/sale-seasons`. No admin stats endpoint; generated admin CRUD is ROLE_ADMIN only.
- Gateway card menu (`gateway/src/main/webapp/app/modules/landing/card-menu.tsx`, `load-landing-menu-links.ts`) renders every link from the remote `mfg/landing-menu-links` to every signed-in role; it has no authority filter today.
- i18n: feature JSON files under `i18n/en/` and `i18n/ar-ly/` (RTL). `ar-ly/landing.json` is currently missing even though `en/landing.json` exists. `home.json` exists in both locales. Browse keys use root `mfgBrowse`; landing menu keys use root `mfgLanding`. Register translations with `registerTranslations()` at module scope like `browse.tsx`.
- Design tokens live in `mfg/src/main/webapp/app/app.scss` CSS variables (`--app-surface`, `--app-surface-raised`, `--app-outline`, `--app-card-shadow`, `--app-accent-gradient`, `--app-page-glow`, etc.) with light/dark themes. Bootstrap 5 + react-bootstrap.
- Tests: Vitest + Testing Library (`happy-dom`), colocated `*.spec.ts(x)`; store pattern `configureStore` + `Provider` + `MemoryRouter` + `TranslatorContext.registerTranslations` + mocked `axios` (see `browse.spec.tsx`, `BrowseResults.spec.tsx`). Gateway has `microfrontend-wiring.spec.ts` and `card-menu.spec.tsx`.
- Contract rule: lists mirroring generator output (entity shortcut links) must derive expected values from generated source (`entities/menu.tsx`), not a frozen hand copy.

## How it works

### 1. Role-aware `Home` (`app/modules/home/home.tsx`)

- Keep the existing `REDIRECT_URL` restoration effect first.
- Read auth state from the Redux store with safe defaults for standalone/unit tests.
- While `sessionHasBeenFetched` is false and auth is not yet known, render a small loading status (do not redirect).
- Branch:
  - `ROLE_ADMIN` in `account.authorities` → render `AdminHome`.
  - else `ROLE_USER` in authorities (or `isAuthenticated`) → render `UserHome`.
  - else (anonymous) → `<Navigate to="browse" replace />`, preserving today's public browse entry.
- No redirect for signed-in users; both role homes render at `/mfg` (and standalone `/`).

### 2. `UserHome` (consumer finance companion)

Single `<h1>`, sections with `<h2>`, responsive Bootstrap grid, own scoped SCSS (`home.scss`) using token variables only.

- **Hero**: eyebrow/brand line, greeting using account login/first name (`home.user.greeting` with interpolation and a safe fallback), short one-line positioning copy, primary link "Browse all offers" → `browse`.
- **Location + offers preview**:
  - City toggle Riyadh / Khobar using the same `mfg.browse.city` localStorage key and city centres as browse (reuse `location.ts`; reuse the existing toggle pattern). No new location API.
  - Mounts and fetches immediately: `fetchNearby({ lat, lon, radius: DEFAULT_RADIUS_M, limit: 6 })` for the selected city. Never gated behind intent.
  - Renders preview cards with the existing `ResultCard` (or a thin landing wrapper around it) in `row g-3` `col-12 col-md-6 col-xl-4`; clicking opens `browse/offers/{id}` relative to the mount (works under `/mfg` and standalone). Loading, error-with-retry and empty states are translated; errors do not block the rest of the landing.
  - When intent is active, refetch with the selected `categories` and/or `q` and show a clear-filters control.
- **"What do you want?"**: prominent button placed above the offer preview (spec D5), toggling an inline intent panel with the three chips Eat / Fun / Shop and a free-text search form, reusing `intent.ts` mapping and the existing `IntentPanel` interaction (adapt props if needed). Selecting a chip/search narrows the preview; clearing restores the full nearby preview. It never hides offers before interaction.
- **Finance spine** ("Your money"): three compact always-visible cards, honest empty states with a subtle "Coming soon" badge, no dead links and no admin API calls:
  - Your cards — "No cards linked yet".
  - Monthly plan — "No budget plan yet".
  - Savings ledger — "No savings recorded yet".
  - Each tile includes one short line explaining why it matters (e.g. unlock card offers, plan the month, see confirmed savings).

### 3. `AdminHome` (admin operations home)

- **Hero**: admin eyebrow/badge, `<h1>` "Operations overview" (translated), short line stating this is the admin surface; secondary link "View public browse" → `browse`.
- **Entity shortcuts, grouped**: every one of the 15 generated entities appears exactly once as a shortcut card with icon, translated label (from `mfgLanding` / entity labels) and a short translated description; links use the existing `/mfg/<entity>` landing-link targets. Groups:
  - Catalogue: Card Products, Merchants, Branches, Sale Seasons, Membership Programmes.
  - Offers & rules: Offers, Offer Windows, Eligibility Rules.
  - User finance: User Cards, Budget Envelopes, Commitments, Commitment Items, Savings Events.
  - Signals: Preference Signals, Usage Events.
- **Source of truth**: derive the entity routes/order from generated `entities/menu.tsx` (prefer `?raw` parsing like `payments/landing/menu-links.tsx`; otherwise keep `landing/menu-links.tsx` guarded). Group assignment is presentation metadata keyed by entity id. A test derives expected entities from `entities/menu.tsx` and asserts all are present exactly once with matching routes.
- **Operations reference cards** (static, translated, no fake buttons):
  - Offer import: notes the admin CSV import endpoint `POST /api/admin/offers/import` (`multipart/form-data`, part `file`) and that it upserts by `(source_tier, offer_key)` and withdraws missing rows.
  - Dataset tiers: CORE = strict demo data served on public browse; BACKGROUND = admin-only calibration rows; public browse serves CORE ACTIVE offers in their validity window.

### 4. Gateway card menu role filtering (small companion change)

- Extend the landing-menu-link contract with optional `authorities?: string[]` on each link (`mfg/landing/menu-links.tsx`, gateway `card-menu.tsx` type).
- `mfg/landing/menu-links.tsx`:
  - Public link "Browse offers" → `/mfg/browse` visible to all signed-in roles.
  - The 15 generated entity links carry `authorities: ['ROLE_ADMIN']`.
- Gateway `card-menu.tsx` filters links against the signed-in account's authorities; admins still see everything, `ROLE_USER` sees only "Browse offers". While `account.authorities` is missing/empty, links without `authorities` (such as "Browse offers") still render and authority-gated links stay hidden (they appear once the account is available; the gateway landing route is authenticated so this is a short first-render state). Admin-defined external `card.menuLinks` have no authority metadata and stay unfiltered. Existing card-menu behaviours (cap, keyboard, empty state) remain.
- Update mfg `menu-links.spec.tsx` (contract with `entities/menu.tsx`, labels in both locales, authorities present) and gateway `card-menu.spec.tsx` (role filtering).

### 5. i18n, styling, accessibility

- New keys under `home.user.*`, `home.admin.*` (and shared `home.*` statuses) added to both `i18n/en/home.json` and `i18n/ar-ly/home.json`; add `i18n/ar-ly/landing.json` with Arabic translations of the 15 entity labels so Arabic admin landing/card menu does not fall back to English.
- No hardcoded visible strings; interpolation via `translate('key', { ... })`; `registerTranslations()` at module scope in `home.tsx`.
- Scoped `home.scss` using app CSS variables only; works in light/dark and RTL (`dir="rtl"`), visible focus styles, keyboard-operable controls, semantic headings and sections. Icons are decorative (`aria-hidden`) while links/buttons have text labels.
- Card hover/lift visual language matches existing mfg/browse cards (rounded surface, outline, shadow tokens).

### 6. Verification

- Unit/component tests (Vitest):
  - `home.spec.tsx`: stored redirect still works; anonymous redirects to `browse`; `ROLE_USER` renders UserHome; `ROLE_ADMIN` and admin+user render AdminHome; auth-not-fetched loading state.
  - `UserHome.spec.tsx`: mounts and calls `fetchNearby` immediately for default/saved city (centre coords, radius, limit 6); city toggle refetches and persists; intent chip/search narrows request and clearing restores; cards link to offer detail; finance spine tiles render empty states; error/empty states.
  - `AdminHome.spec.tsx`: all 15 generated entities present exactly once with `/mfg/...` links (contract derived from `components`/`entities/menu.tsx`); groups render; operations cards render; translated in en + ar-ly (keys resolve).
  - `mfg/landing/menu-links.spec.tsx`: entity links derived from `entities/menu.tsx`, admin-only authorities, public browse link, label keys resolve in both locales.
  - Gateway `card-menu.spec.tsx`: authority filtering for admin vs user.
- Commands: `npm run webapp:test --workspace mfg`, `npm run webapp:test --workspace gateway`, `npm run build` (or targeted builds) clean.
- Manual sanity: `/mfg` as `user` shows UserHome; as `admin` shows AdminHome; `/mfg/browse` anonymous still shows public browse; gateway card menu for mfg shows only "Browse offers" for `user` and all links for `admin`.

## What's left to the builder

- Exact component split (`home.tsx`, `components/UserHome.tsx`, `components/AdminHome.tsx`, small shared helpers) and SCSS layout details.
- Whether to reuse `LocationPicker`/`IntentPanel` as-is via props or extract small shared hooks/components without changing browse behaviour.
- Wording/i18n key names within the `home.*` namespace (Arabic translations must be real Arabic, RTL-safe).
- How to derive admin shortcuts from `entities/menu.tsx` cleanly with Vite `?raw` (or keep guarded list).
- Implementation ordering and test file layout.
