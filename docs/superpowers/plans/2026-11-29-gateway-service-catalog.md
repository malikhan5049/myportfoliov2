# Gateway Service Catalog Landing Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the gateway home with a signed-in, infinitely scrollable catalog of service/app cards and daily.dev-style widgets, with admin-managed entries and federation-provided internal menus.

**Architecture:** Generate an `AppCard` entity in the gateway with the JHipster entity sub-generator (no JDL changes), adapt its paged REST reducer for the feed, and build a custom React landing module alongside it. blog/store expose a small landing-menu-links module through module federation; external cards carry admin-defined links and absolute external URLs. Widgets occupy numbered card slots in the same grid, with placement state in `localStorage`.

**Tech Stack:** JHipster 9.4.0 entity sub-generator, Spring WebFlux + R2DBC + Liquibase, React 19 + react-bootstrap + Bootstrap SCSS, Redux Toolkit, Vitest/happy-dom, Cypress, Vite module federation, FontAwesome 7.3.1, `react-infinite-scroll-component` 7.2.1.

**Spec:** `docs/superpowers/specs/2026-11-29-gateway-service-catalog-design.md`

## Global Constraints

- Never edit `reactive-mf.jdl` and never regenerate an app from it; the JDL is scaffolding history only (`AGENTS.md`).
- Add entities only with `npx --no-install jhipster entity <Name>` run from `gateway/` (generator-jhipster 9.4.0 is installed at the workspace root and resolves from `gateway/`).
- Do not hand-write generated layers as a substitute for generation; use generator needles where they exist. The only intentional generated-file edits in this plan are `@PreAuthorize` on `AppCardResource` mutations and the `master.xml` changelog registration.
- The catalog is behind `PrivateRoute hasAnyAuthorities={[Authority.USER]}`. `/api/**` stays authenticated; `SecurityConfiguration.java` is unchanged.
- Internal cards link to gateway routes (`/blog`, `/store`). External cards link to absolute external URLs (GitHub repo, App Store) with `target="_blank" rel="noopener noreferrer"` and are never routed through the gateway.
- Every UI string needs an i18n key. Gateway strings go in `gateway/src/main/webapp/i18n/en/landing.json` (auto-globbed); remote strings go in each remote's `i18n/en/landing.json`.
- Module-federation shared `import` paths stay relative to the Vite root: `` `./${map}` `` (`AGENTS.md`).
- Register every new FontAwesome icon in **both** the import list and `library.add(...)` in `app/config/icon-loader.ts`.
- Keep `react-infinite-scroll-component@7.2.1` in gateway `devDependencies`; do not add a new MF shared mapping.
- Vitest for unit tests, Cypress for e2e. Run npm from the repo root with `--workspace`; run the Gradle wrapper (`gradlew`) for backend tests; Docker must be running if Testcontainers is used.
- Never push to `main`. Use a feature branch created under the OpenCode worktree directory.
- One retrospective file for the monorepo: `docs/superpowers/retrospectives.md`. Append one terse entry only after all verification passes.

## Review Focus

1. **Signed-out visitor hits `/`.** Expect the sign-in redirect, no card markup, no card API call — the route/shell wiring is pinned in Task 3 (`landing-shell.spec.tsx` + `routes.tsx`) and the runtime behavior is pinned in Task 11 (Cypress).
2. **External app card link.** Expect `href` to be the exact absolute URL supplied by the admin, with `target="_blank"`, never a gateway route — pinned in Task 4 (`app-card.spec.tsx`).
3. **A remote fails to load its landing menu.** Expect the card kebab to show only the remaining links, no crash and no links from the other remote — pinned in Task 6 (`card-menu.spec.tsx`).
4. **A widget kind cannot be resolved or a wide widget lands last in a row.** Expect the unrenderable widget to be filtered out and the wide widget to collapse to one column, with no empty grid hole — pinned in Task 10 (`widget-rail.spec.tsx`).
5. **Non-admin attempts a card mutation.** Expect HTTP 403 and no admin action in the UI — pinned in Task 1 (`AppCardAdminAuthorizationIT`) and Task 8 (`admin-app-form.spec.tsx`).

---

## File Structure

**Generated in Task 1 (expected paths; record actual paths if the generator differs):**
- `gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java`
- `gateway/src/main/java/com/okta/developer/gateway/repository/AppCardRepository.java`
- `gateway/src/main/java/com/okta/developer/gateway/web/rest/AppCardResource.java`
- `gateway/src/main/resources/config/liquibase/changelog/<timestamp>_add_entity_app_card.xml`
- `gateway/src/main/webapp/app/entities/app-card/*` (reducer, model, generated CRUD screens)
- `gateway/src/main/webapp/app/shared/model/app-card.model.ts`
- `gateway/src/main/webapp/i18n/en/appCard.json`

**Hand-written gateway files:**
- `app/modules/landing/landing.tsx` — page shell, pagination, filter state, widget state
- `app/modules/landing/landing-shell.tsx` — route-aware `jh-card` wrapper
- `app/modules/landing/landing-bar.tsx` — classification chips and actions
- `app/modules/landing/app-card-grid.tsx` — flattened card/widget grid with infinite scroll
- `app/modules/landing/app-card.tsx` + `app-card.scss` — card skeleton
- `app/modules/landing/card-menu.tsx` — kebab menu
- `app/modules/landing/card-footer.tsx` — engagement footer
- `app/modules/landing/engagement.ts` — local vote/bookmark/comment/impression state
- `app/modules/landing/admin-app-form.tsx` — admin add-app modal
- `app/modules/landing/settings-drawer.tsx` — preference modal
- `app/modules/landing/widget-rail.ts` — versioned placement arithmetic
- `app/modules/landing/widget-mode.tsx` — customize-mode chrome
- `app/modules/landing/widget-gallery.tsx` — widget picker modal
- `app/modules/landing/widgets/*` — lazy widget bodies
- `app/modules/landing/load-landing-menu-links.ts` — federation loader
- `content/images/landing-default-avatar.svg`, `content/images/landing-default-cover.svg`

**Modified gateway files:** `app/app.tsx`, `app/routes.tsx`, `app/config/icon-loader.ts`, `i18n/en/landing.json` (new), `config/liquibase/master.xml`.

**Modified remote files:** `blog/module-federation.config.ts`, `store/module-federation.config.ts`, new `blog|store/src/main/webapp/app/landing/menu-links.tsx`, new `blog|store/src/main/webapp/i18n/en/landing.json`.

---

### Task 1: Generate `AppCard` entity, secure mutations, seed internal cards

**Files:**
- Create: generated entity files listed in File Structure
- Modify: `gateway/src/main/java/com/okta/developer/gateway/web/rest/AppCardResource.java`
- Create: `gateway/src/main/resources/config/liquibase/changelog/<timestamp>_seed_internal_app_cards.xml`
- Modify: `gateway/src/main/resources/config/liquibase/master.xml`
- Test: `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardAdminAuthorizationIT.java`, `AppCardSeedIT.java`

**Interfaces:**
- Consumes: nothing
- Produces: `IAppCard` (fields per spec, including `serviceKey`, `menuLinks`, counters), generated `getEntities({ page, size, sort })`, generated reducer, `GET/PUT/POST/PATCH/DELETE /api/app-cards`; exact generated paths recorded for later tasks.

- [ ] **Step 1: Generate the entity from `gateway/`**

Run: from `gateway/`, `npx --no-install jhipster entity AppCard`
Choose fields exactly as in the spec's data-model table; accept generator defaults for service/DTO (none); do not use `--regenerate` or touch the JDL. Record the created paths and the exact generated `getEntities`/reducer export names.

- [ ] **Step 2: Write the failing admin-authorization test**

Create `AppCardAdminAuthorizationIT.java` with two tests: POST `/api/app-cards` with `ROLE_USER` expects 403; with `ROLE_ADMIN` expects 2xx. Use the repository's generated IT test setup from `AppCardResourceIT.java`.

- [ ] **Step 3: Run it to verify it fails**

Run: `npm run backend:unit:test --workspace gateway`
Expected: FAIL on the `ROLE_USER` test (currently 2xx).

- [ ] **Step 4: Add `@PreAuthorize("hasAuthority('ROLE_ADMIN')")` to create/update/patch/delete methods in the generated `AppCardResource.java`**

`@EnableReactiveMethodSecurity` is already active. Do not change `SecurityConfiguration.java`.

- [ ] **Step 5: Run the authorization test to verify it passes**

Run: `npm run backend:unit:test --workspace gateway`
Expected: PASS for both tests; generated `AppCardResourceIT` still passes.

- [ ] **Step 6: Write the failing seed test**

Create `AppCardSeedIT.java`: after migrations, `AppCardRepository` contains exactly one card with `serviceKey = "blog"` and one with `serviceKey = "store"`, both `internal = true`, with `targetUrl` `/blog` and `/store`, stable seeded counter values, and `menuLinks` empty.

- [ ] **Step 7: Run it to verify it fails**

Run: `npm run backend:unit:test --workspace gateway`
Expected: FAIL with zero rows.

- [ ] **Step 8: Add the idempotent seed changelog and register it**

Create a date-prefixed Liquibase data changelog inserting the two rows with fixed UUIDs `11111111-1111-1111-1111-111111111111` and `22222222-2222-2222-2222-222222222222`, guarded by a precondition on `serviceKey`. Register it at the `jhipster-needle-liquibase-add-changelog` needle in `master.xml` (`gateway/AGENTS.md`).

- [ ] **Step 9: Run backend tests and style checks**

Run: `npm run backend:unit:test --workspace gateway`
Expected: PASS.
Run: `npm run backend:nohttp:test --workspace gateway`
Expected: PASS (checkstyle/spotless).

- [ ] **Step 10: Commit**

```bash
git add gateway/src/main gateway/src/test gateway/.yo-rc.json
git commit -m "feat(gateway): generate AppCard entity, secure mutations and seed services"
```

### Task 2: Federation landing-menu-links contract

**Files:**
- Create: `blog/src/main/webapp/app/landing/menu-links.tsx`, `store/src/main/webapp/app/landing/menu-links.tsx`
- Create: `blog/src/main/webapp/i18n/en/landing.json`, `store/src/main/webapp/i18n/en/landing.json`
- Modify: `blog/module-federation.config.ts`, `store/module-federation.config.ts`
- Create: `gateway/src/main/webapp/app/modules/landing/load-landing-menu-links.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/load-landing-menu-links.spec.tsx`

**Interfaces:**
- Consumes: `loadRemote` from `@module-federation/runtime` (already registered by `app/index.tsx`)
- Produces: `export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string }`; `export async function loadLandingMenuLinks(serviceKey: string): Promise<LandingMenuLink[]>` returning `[]` on remote failure.

- [ ] **Step 1: Write the failing gateway loader test**

Mock `loadRemote` so `blog/landing-menu-links` resolves `[{ id: 'posts', labelKey: 'landing.menu.blogPosts', to: '/blog/post' }]`, `store/landing-menu-links` resolves `[{ id: 'products', labelKey: 'landing.menu.storeProducts', to: '/store/product' }]`, and an unknown key rejects. Assert `loadLandingMenuLinks('blog')` returns only the blog link, `loadLandingMenuLinks('missing')` returns `[]`.

- [ ] **Step 2: Run it to verify it fails**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/load-landing-menu-links.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the loader**

Use `loadRemote(\`${serviceKey}/landing-menu-links\`)`, return the resolved default export's array, catch all errors and return `[]`.

- [ ] **Step 4: Add the remote modules and exposures**

In each remote create a default-export async function returning its `LandingMenuLink[]`, call `registerTranslations()` at module scope, and add i18n keys. Add `'./landing-menu-links': './app/landing/menu-links'` at the `jhipster-needle-expose` needle in both module-federation configs. Keep all shared mappings unchanged.

- [ ] **Step 5: Run the loader test and federation builds**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/load-landing-menu-links.spec.tsx`
Expected: PASS.
Run: `npm run webapp:build:dev --workspace gateway`, `npm run webapp:build:dev --workspace blog`, `npm run webapp:build:dev --workspace store`
Expected: all build.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing blog/src/main/webapp store/src/main/webapp blog/module-federation.config.ts store/module-federation.config.ts
git commit -m "feat(mfe): expose landing menu links from blog and store"
```

### Task 3: Landing shell, routing, icons and i18n

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/landing-shell.tsx`, `app/modules/landing/landing.ts`
- Modify: `gateway/src/main/webapp/app/app.tsx`, `app/routes.tsx`, `app/config/icon-loader.ts`
- Create: `gateway/src/main/webapp/i18n/en/landing.json`, `content/images/landing-default-avatar.svg`, `content/images/landing-default-cover.svg`
- Test: `gateway/src/main/webapp/app/modules/landing/landing-shell.spec.tsx`

**Interfaces:**
- Consumes: `Authority.USER` from `app/shared/jhipster/constants`, `PrivateRoute`, theme CSS variables
- Produces: `export function AppShell()` — reads `useLocation()`, renders children inside `<Card className="jh-card">` except at `/`, where it renders a `.landing-root` container; `export type LandingSettings = { defaultClassification: string; density: 'comfortable' | 'compact'; hiddenClassifications: string[]; showEngagement: boolean }` and `DEFAULT_LANDING_SETTINGS` exported from `landing.ts` (label strings live in `landing.json`); `landing.*` i18n keys; registered icons `faBookmark`, `faThumbsUp`, `faThumbsDown`, `faComment`, `faLink`, `faChartColumn`, `faSliders`, `faEllipsisV`, `faTableCells`.

- [ ] **Step 1: Write the failing shell test**

Render `AppShell` inside `MemoryRouter` at `/` and assert `.landing-root` exists and `.jh-card` does not. Render at `/admin` and assert `.jh-card` exists.

- [ ] **Step 2: Run it to verify it fails**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/landing-shell.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement `AppShell` and wire it into `app.tsx`**

Keep `BrowserRouter` in `App`; move the conditional `Card` wrapper into `AppShell` so `useLocation()` is available. Keep `Footer` outside the wrapper.

- [ ] **Step 4: Wire the route and sign-in gate**

In `app/routes.tsx`, set `index` to `<PrivateRoute hasAnyAuthorities={[Authority.USER]}><Landing /></PrivateRoute>`. Leave generated `home.tsx` and `app-card` entity routes in place but unused for the landing page.

- [ ] **Step 5: Add icons, i18n and fallback assets**

Define `LandingSettings` and `DEFAULT_LANDING_SETTINGS` in `app/modules/landing/landing.ts`. Add the nine icons to both lists in `icon-loader.ts` (alphabetical). Add `landing.json` with all bar/card/settings/widget strings. Add the two fallback SVGs under `content/images/`.

- [ ] **Step 6: Run the shell test and existing header/private-route tests**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/landing-shell.spec.tsx app/shared/auth/private-route.spec.tsx app/shared/layout/header/header.spec.tsx`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp
git commit -m "feat(gateway): add landing shell, sign-in gate, icons and i18n"
```

### Task 4: App card component

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/app-card.tsx`, `app-card.scss`
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`

**Interfaces:**
- Consumes: `IAppCard` from Task 1, `landing.*` i18n keys, default avatar/cover assets from Task 3
- Produces: `export function AppCard({ card, bookmark, menu, footer }: { card: IAppCard; bookmark: ReactNode; menu: ReactNode; footer: ReactNode })`

- [ ] **Step 1: Write the failing card test with three cases**

(a) `internal = true`, `targetUrl = '/blog'`: link `href` is `/blog` and `target="_blank"`. (b) `internal = false`, `targetUrl = 'https://github.com/example/repo'`: `href` is exactly that absolute URL, `target="_blank"`, `rel` contains `noopener`, and no gateway route prefix appears. (c) blank `developerAvatarUrl`/`coverImageUrl`: fallback image sources are used. Also assert title, `#tag` chips, meta line, and title band classes exist.

- [ ] **Step 2: Run it to verify it fails**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/app-card.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the card skeleton**

Header (avatar + source badge, "Open app" pill with external-link icon, bookmark slot, menu slot), fixed-height title band, tag chips, meta line (`addedDate` plus `setupMinutes` or classification), cover image, footer slot. Style with Bootstrap CSS variables so dark and light themes both work.

- [ ] **Step 4: Run the test to verify it passes**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/app-card.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add service catalog card component"
```

### Task 5: Landing feed, filters and infinite scroll

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/landing.tsx`, `landing-bar.tsx`, `app-card-grid.tsx`, `landing.scss`
- Test: `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx`

**Interfaces:**
- Consumes: `AppCard`, generated `getEntities`/reducer from Task 1, `LandingSettings` from Task 3 (hidden classifications, default classification, density and engagement visibility), widget placement from Task 10 (inject a no-op placeholder until then)
- Produces: `export function Landing()`, `export function LandingBar({ classifications, active, onSelect, isAdmin })`, `export function AppCardGrid({ items, hasMore, loadMore })`

- [ ] **Step 1: Write the failing landing tests**

Mock `getEntities` to return two pages (12 cards each) with `links.next` present on page 1 and absent on page 2. Assert: initial render shows 12 cards; clicking the "External" chip shows only external cards from the loaded set; scrolling triggers `loadMore` and shows page-2 cards; no loader is shown when `hasMore` is false. Assert the admin add-app button is absent for `ROLE_USER`.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/landing.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the data layer and grid**

Inject the generated `appCard` reducer, dispatch `getEntities({ page, size: 12, sort: 'addedDate,desc' })`, track `hasMore` from the generated `links.next`, and use `react-infinite-scroll-component` as blog does. Keep classification filtering client-side over loaded pages.

- [ ] **Step 4: Run the tests to verify they pass**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/landing.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add catalog feed with filters and infinite scroll"
```

### Task 6: Card kebab menu

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/card-menu.tsx`
- Test: `gateway/src/main/webapp/app/modules/landing/card-menu.spec.tsx`

**Interfaces:**
- Consumes: `loadLandingMenuLinks` (Task 2), `IAppCard.menuLinks` JSON string (Task 1)
- Produces: `export function CardMenu({ card }: { card: IAppCard })`

- [ ] **Step 1: Write the failing menu tests**

Mock `loadLandingMenuLinks` to resolve one blog link for `'blog'` and reject for `'store'`. For an internal card with `serviceKey = 'blog'`, assert only the blog link renders. For an internal card with `serviceKey = 'store'` (loader rejected), assert the kebab button still renders, no links appear and there is no crash. For an external card with `menuLinks = '[{"label":"Repo","url":"https://github.com/x/y"}]'`, assert an `<a>` with that exact href and `target="_blank"`.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/card-menu.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the menu**

Use `NavDropdown`/`Dropdown` from Task 3's icon set; parse `menuLinks` defensively (invalid JSON → empty list); internal links use React Router `<Link>`, external links use `<a target="_blank" rel="noopener noreferrer">`.

- [ ] **Step 4: Run the test to verify it passes**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/card-menu.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add card kebab menu with federation and admin links"
```

### Task 7: Engagement footer and local state

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/engagement.ts`, `card-footer.tsx`
- Test: `gateway/src/main/webapp/app/modules/landing/engagement.spec.ts`, `card-footer.spec.tsx`

**Interfaces:**
- Consumes: generated counter fields on `IAppCard`, existing toast middleware
- Produces: `export type EngagementCounts = { upvotes: number; downvotes: number; commentCount: number; impressions: number }`; `export type EngagementState = EngagementCounts & { vote: 'up' | 'down' | null; bookmarked: boolean; comments: string[]; toggleUp(): void; toggleDown(): void; toggleBookmark(): void; addComment(text: string): void; copyLink(): Promise<void>; explainImpressions(): void }`; `export function useEngagement(cardId: string, initial: EngagementCounts): EngagementState`; `export function CardFooter({ engagement }: { engagement: EngagementState })`

- [ ] **Step 1: Write the failing tests**

Assert upvote and downvote are mutually exclusive and counts adjust by exactly one; bookmark toggles and survives a remount via `localStorage`; impressions increment once per card per session; copy-link calls `navigator.clipboard.writeText` with the canonical card URL; the explainer modal opens on impressions click; comments drawer adds a local comment and increments `commentCount` in both hook state and rendered output with no API call.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/engagement.spec.ts app/modules/landing/card-footer.spec.tsx`
Expected: FAIL — modules not found.

- [ ] **Step 3: Implement local engagement**

Use a versioned `localStorage` delta overlay keyed by card id, `sessionStorage` for the once-per-session impression, and no API calls. Seed UI values from the card's stored counters.

- [ ] **Step 4: Run the tests to verify they pass**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/engagement.spec.ts app/modules/landing/card-footer.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add optimistic engagement actions"
```

### Task 8: Admin add-app form

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx`
- Test: `gateway/src/main/webapp/app/modules/landing/admin-app-form.spec.tsx`

**Interfaces:**
- Consumes: generated `createEntity` thunk from Task 1, `Authority.ADMIN`, `LandingBar` admin action from Task 5
- Produces: `export function AdminAppForm({ onClose, onCreated }: { onClose: () => void; onCreated: () => void })`

- [ ] **Step 1: Write the failing form tests**

Assert `AdminAppForm` renders nothing when the store account authorities omit `ROLE_ADMIN`; with `ROLE_ADMIN`, submitting a minimal valid card calls `createEntity` with `internal: false`, an absolute `targetUrl`, and the entered `menuLinks` JSON. The `LandingBar` admin button's authority gating is pinned in Task 5's `landing.spec.tsx`.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/admin-app-form.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the modal form**

Use `ValidatedForm`/`ValidatedField` from the generated entity UI pattern. Include the four counter fields with editable starting values. All labels/errors use `landing.*` keys.

- [ ] **Step 4: Run the test to verify it passes**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/admin-app-form.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add admin app creation form"
```

### Task 9: Landing settings drawer

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/settings-drawer.tsx`
- Test: `gateway/src/main/webapp/app/modules/landing/settings-drawer.spec.tsx`

**Interfaces:**
- Consumes: `LandingSettings` from Task 3, `landing.*` i18n keys, theme pattern from `app/shared/theme/theme.tsx`
- Produces: `export function SettingsDrawer({ open, onCancel, onSave }: { open: boolean; onCancel: () => void; onSave: (settings: LandingSettings) => void })`

- [ ] **Step 1: Write the failing drawer tests**

Assert draft edits do not affect `localStorage` until Save; Cancel restores the previous values; hidden classifications are excluded by `LandingBar` after save; all labels come from i18n keys.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/settings-drawer.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement draft/save/cancel with `portfolio-landing-settings` in `localStorage`**

Mirror the settings-modal layout from Image 5 (header with Cancel/Save, sections, toggles) using Bootstrap components and CSS variables.

- [ ] **Step 4: Run the test to verify it passes**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/settings-drawer.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add landing settings drawer"
```

### Task 10: Widget rail, gallery and customize mode

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/widget-rail.ts`, `widget-mode.tsx`, `widget-gallery.tsx`, `widgets/{recently-added,bookmarks,quick-links,getting-started}.tsx`
- Modify: `app-card-grid.tsx`, `landing.tsx` (created in Task 5)
- Test: `gateway/src/main/webapp/app/modules/landing/widget-rail.spec.ts`, `widget-mode.spec.tsx`

**Interfaces:**
- Consumes: `LandingSettings`, `useEngagement`, generated card list
- Produces: `export type WidgetKind = 'recentlyAdded' | 'bookmarks' | 'quickLinks' | 'gettingStarted'`; `export type WidgetSize = 'small' | 'tall' | 'wide'`; `export type WidgetPlacement = { id: string; kind: WidgetKind; size: WidgetSize; config?: Record<string, unknown>; v?: number; slot?: number }`; `export type WidgetRailState = { version: number; widgets: WidgetPlacement[]; hidden?: boolean; fromDefault?: string }`; `export function placeWidget(rail: WidgetRailState, widget: WidgetPlacement, slot: number): WidgetRailState`; `export function removeWidget(rail: WidgetRailState, id: string): WidgetRailState`; `export function visibleWidgets(rail: WidgetRailState, availableKinds: WidgetKind[]): WidgetPlacement[]`

- [ ] **Step 1: Write the failing rail tests**

Assert inserting at slot 1 shifts an existing widget at slot 3 to slot 4; removing it shifts back; `visibleWidgets` drops unknown kinds without leaving a hole; `hidden` hides all widgets but preserves the stored list.

- [ ] **Step 2: Run them to verify they fail**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/widget-rail.spec.ts`
Expected: FAIL — module not found.

- [ ] **Step 3: Implement the rail helpers**

Pure functions over the versioned `localStorage` state; keep the stored list as the write base and derive the visible list separately. Cap at 12 widgets.

- [ ] **Step 4: Write the failing customize-mode test**

Render one card and one widget with `isEditing = true`; assert the widget content has `inert`, the toolbar shows the i18n prompt with Hide widgets/Done, clicking a card opens the gallery, adding a widget auto-exits edit mode, and Remove shows an Undo toast.

- [ ] **Step 5: Run it to verify it fails**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/widget-mode.spec.tsx`
Expected: FAIL — module not found.

- [ ] **Step 6: Implement widget mode, gallery and lazy widget bodies**

Map sizes to `col-12 col-md-6 col-xl-4` / `col-12 col-md-12 col-xl-8` with a last-column collapse; add the Move start/left/right/end, size and Remove menu; `Escape` exits; bodies load with `React.lazy`.

- [ ] **Step 7: Run widget and landing tests**

Run (from `gateway/`): `npx --no-install vitest run app/modules/landing/widget-rail.spec.ts app/modules/landing/widget-mode.spec.tsx app/modules/landing/landing.spec.tsx`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing
git commit -m "feat(gateway): add side-by-side widgets with slot-based customization"
```

### Task 11: Cypress e2e for sign-in gate and admin add-app

**Files:**
- Create: `gateway/src/test/javascript/cypress/e2e/catalog/catalog.cy.ts`
- Modify: `gateway/src/test/javascript/cypress/support/navbar.ts` (catalog link helper only if needed)

**Interfaces:**
- Consumes: `/` catalog route, admin add-app form, seeded blog/store cards
- Produces: e2e coverage of the signed-out redirect, admin add-app, filter chips and widget placement

- [ ] **Step 1: Write the e2e spec**

Test 1: visit `/` signed out, assert redirect to sign-in and no `.landing-root`. Test 2: sign in as admin, visit `/`, assert seeded blog/store cards, add an external app with an absolute GitHub URL, filter to External and assert the new card appears, place a `Recently added` widget in a card slot, then Done.

- [ ] **Step 2: Run it to verify it fails**

Run: `npm run ci:e2e:prepare`, then `npm run e2e:headless --workspace gateway`
Expected: FAIL at the missing catalog assertions.

- [ ] **Step 3: Fix test selectors or test data only (not generated architecture)**

If a generated-entity validation fails, correct the test data per `AGENTS.md`.

- [ ] **Step 4: Run e2e to verify it passes**

Run: `npm run e2e:headless --workspace gateway`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/test/javascript/cypress
git commit -m "test(gateway): add catalog e2e coverage"
```

### Task 12: Full verification and retrospective entry

**Files:**
- Modify: `docs/superpowers/retrospectives.md` (append one entry at the top of the main list, newest first, per `plan-retrospectives`)

**Interfaces:**
- Consumes: all previous tasks
- Produces: verified branch and one terse retrospective entry

- [ ] **Step 1: Run the full verification set**

Run: `npm run webapp:test --workspace gateway`, `npm run webapp:test --workspace blog`, `npm run webapp:test --workspace store`
Expected: PASS with coverage thresholds.
Run: `npm run backend:unit:test --workspace gateway`
Expected: PASS.
Run: `npm run webapp:build:prod --workspace gateway`, `npm run webapp:build:prod --workspace blog`, `npm run webapp:build:prod --workspace store`
Expected: PASS.
Run: `npm run prettier:check`
Expected: PASS.

- [ ] **Step 2: Confirm no JDL or generated-regeneration changes**

Check `git diff -- reactive-mf.jdl` is empty and no app was regenerated beyond Task 1's entity generation.

- [ ] **Step 3: Append one retrospective entry**

Add `## 2026-11-29 · Plan <n> · gateway-service-catalog` where `<n>` is the highest existing plan number in the file plus one, with a one-sentence headline, Went well / Continue / Stop bullets, and rotate older entries under `## Archive` so only three remain in the main list. Do not create a second retro file.

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/retrospectives.md
git commit -m "docs: record catalog plan retrospective"
```
