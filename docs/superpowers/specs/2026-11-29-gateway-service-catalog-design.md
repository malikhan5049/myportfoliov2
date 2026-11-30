# Design: Gateway service catalog landing page

Date: 2026-11-29
Branch: TBD — feature branch only, never `main`
Status: Draft for approval

## Intent and why

The gateway home page is currently a hero image plus two alerts. The user wants it to become a daily.dev-style catalog that makes every service and app in the system discoverable from one place: an infinitely scrolling grid of cards above a filter bar, with admin-managed entries for apps that live outside the monorepo (e.g. a GitHub repo the user contributed to, or a mobile app on the App Store). The visual language comes from the seven reference images; the data and behavior are adapted to a JHipster OAuth2 microfrontend gateway.

This is a catalog-first phase: the app entries are real persisted data and admin-managed, while engagement affordances (votes, comments, bookmarks, impressions) are local/optimistic UI with counters stored on the card. Per-user social persistence is explicitly deferred.

## Goals

- Replace the gateway's home route with a card grid for internal services (blog, store) and admin-added external apps.
- Show an initial screenful of cards and load more pages through infinite scroll.
- Give every card: developer avatar with default fallback, a link that opens the app in a new tab, bookmark toggle, a kebab menu, a short description, hashtag classification chips, a meta line, a cover image, and a footer with upvote/comment/downvote/copy-link/impressions.
- Kebab menu contents: internal services contribute links through module federation; external apps use admin-defined links stored on the card.
- Top bar: classification filters, admin add-app action, landing settings, widget-customize mode.
- Admin-only creation of app cards; blog/store cards are seeded on first run. The whole catalog is behind sign-in; anonymous visitors see the existing sign-in flow. Editing and deletion stay on the generated entity CRUD screen.
- All UI strings use i18n keys; both light and dark themes work.

## Non-goals / anti-goals

- No changes to `reactive-mf.jdl`; no regeneration of any app from the JDL. The JDL is scaffolding history only.
- No persisted per-user votes, bookmarks, comments or impression histories in this phase.
- No automatic metadata scraping from GitHub or the App Store — the admin enters URLs and text.
- No new UI framework or design-token system; reuse Bootstrap, existing SCSS patterns and the theme provider.
- Anti-goals that would make this a failure: hardcoded UI strings, a light-theme-invisible card grid, leaking catalog data or widget controls to signed-out users, or generated backend layers hand-written instead of produced by the entity sub-generator.

## Constraints

- New entities must be created with the JHipster **entity sub-generator** (`jhipster entity <Name>` from `gateway/`, generator-jhipster 9.4.0, verified installed and runnable via `npx --no-install jhipster --version` in that directory). `jhipster-add-entity` skill applies with the repo override in `AGENTS.md`: its JDL-import default is not used here.
- `gateway` is the only app with PostgreSQL/Liquibase; blog (Neo4j) and store (MongoDB) have none.
- Generated REST resources have **no** `jhipster-needle-*` comments. One small, deliberate manual edit is required and must be called out in code review: `@PreAuthorize("hasAuthority('ROLE_ADMIN')")` on create/update/delete methods of the generated `AppCardResource`. `SecurityConfiguration.java` is left unchanged — `/api/**` stays authenticated and the catalog route stays behind `PrivateRoute USER`. No generated layer is written by hand as a substitute for generation, and no app is regenerated, so this edit is durable.
- `app.tsx` wraps every route in `<Card className="jh-card">` unconditionally; the landing route needs an opt-out inside `BrowserRouter`.
- `react-infinite-scroll-component@7.2.1` is a gateway devDependency; leave it there (Vite bundles it; no MF shared-map change needed). Copy the blog `InfiniteScroll` + `links.next` pattern from `blog/.../post/post.tsx`.
- Module federation: shared `import` paths must stay relative to `src/main/webapp` (`./${map}`). New remote exposures go at the `jhipster-needle-expose` needle in blog/store configs. No new shared mapping is planned; the menu-link shape is duplicated structurally in each app rather than shared.
- Icons must be registered in both the import list and `library.add(...)` in `app/config/icon-loader.ts`.
- i18n keys are auto-globbed from `gateway/src/main/webapp/i18n/en/*.json`; a new `landing.json` is picked up automatically.
- Backend tests may need Docker (PostgreSQL/Testcontainers); frontend tests use Vitest, e2e uses Cypress. Never push to `main`; use the OpenCode worktree directory.

## Approaches considered

1. **Generated `AppCard` with server + client, adapted into a custom landing module (chosen).** The sub-generator produces the R2DBC entity, Liquibase changelog, repository, paged `/api/app-cards` resource, model/reducer, generated CRUD screens, tests and i18n namespace. The landing module reuses the generated model/reducer/REST contract but renders a custom grid, bar, admin form and menus. Trade-off: generated CRUD screens remain in the tree unused, but they are a useful admin fallback and cost nothing to keep.
2. **Generated server only (`--skip-client`) plus a hand-written frontend slice.** Avoids unused generated React files, but discards the generated reducer, specs, model and i18n keys that the landing module can adapt. More custom code for no functional gain.
3. **Normalized entities** (`AppCard` plus `AppMenuLink`, widget configuration and user preferences as entities). Cleaner relational model, but multiplies generation, Liquibase, admin UI and test work. Deferred until catalog-first proves the data shape.

A static-config prototype was rejected by the user in favor of real persisted catalog data.

## Decisions made with the user

- Card data: generated with the entity sub-generator; **never** by editing the JDL or regenerating.
- Kebab menu: internal app links come from blog/store via module federation; external app links are defined by the admin on the card.
- Engagement scope: catalog first — local/optimistic interactions with aggregate counts on the card.
- External app cards (GitHub repo, App Store link) carry an absolute external `targetUrl` and open it in a new tab; they are never routed through the gateway. Internal cards use the gateway routes `/blog` and `/store`.
- Retrospective record is kept in the single existing `docs/superpowers/retrospectives.md`; one entry is appended after verification.

## The design

### Data model (generated in `gateway/`)

Run `npx --no-install jhipster entity AppCard` from `gateway/` with standard reactive/R2DBC + PostgreSQL defaults and these fields. No JDL edit, no `--regenerate`.

| Field | Type | Purpose |
| --- | --- | --- |
| `title` | String, required | App/service name shown on the card |
| `description` | String, required, maxlength 280 | Short description |
| `classification` | String, required | Filter chip value (e.g. `Platform`, `Data`, `DevOps`, `Learning`) |
| `tags` | String, optional | Comma-separated hashtags shown as `#tag` chips |
| `internal` | Boolean, required | Internal service vs external app |
| `serviceKey` | String, optional | Federation remote key for internal cards (`blog`, `store`); selects which remote's `landing-menu-links` to load |
| `developerName` | String, optional | Author/owner label for the avatar tooltip |
| `developerAvatarUrl` | String, optional | Falls back to a bundled default avatar when blank |
| `coverImageUrl` | String, optional | Falls back to a bundled default cover when blank |
| `targetUrl` | String, required | Opens in a new tab |
| `repoUrl` | String, optional | GitHub/GitLab repository link for external apps |
| `appStoreUrl` | String, optional | Mobile download link |
| `menuLinks` | TextBlob, optional | JSON array of `{ "label": "...", "url": "..." }`; admin-defined kebab entries for external apps |
| `addedDate` | Instant, required | Meta line date |
| `setupMinutes` | Integer, optional | Meta line companion to date ("5 min setup"); falls back to classification |
| `upvotes`, `downvotes`, `commentCount`, `impressions` | Integer, required, default 0 | Aggregate counters |

The generator's own `id`, Liquibase changeset, repository, resource, DTO-free service-free layers, tests and `gatewayApp.appCard.*` i18n keys are accepted as generated. Do not add `dto`/`service` options to a JDL — there is no JDL change; accept the generator defaults interactively.

A separate, hand-written Liquibase data changelog (date-prefixed and registered in `master.xml` per `gateway/AGENTS.md`) seeds the two internal cards with fixed IDs so `blog` and `store` are visible on first run and localStorage widget placements survive rebuilds. It must be idempotent and insert only when the table has no rows for those service keys. Admin-created external apps are not seeded.

### Backend customization after generation

- `SecurityConfiguration.java`: no change. `/api/**` remains authenticated and `/` renders the catalog only for authorized sessions.
- Generated `AppCardResource.java`: annotate create/update/patch/delete methods with `@PreAuthorize("hasAuthority('ROLE_ADMIN')")`; `@EnableReactiveMethodSecurity` is already active.
- No public shadow controller and no public read route. Pagination/sort come from the generated resource; requests still require a valid session.

### Frontend structure

New module `gateway/src/main/webapp/app/modules/landing/`:

- `landing.tsx` — page shell, owns filter state, page state and widget-mode state; renders `LandingBar`, `AppCardGrid`, settings and widget overlays.
- `landing-bar.tsx` — horizontally scrollable classification chips, active filter (outlined chip + underline, per Image 4), admin `+`/add-app action, settings, widget toggle, add-app button.
- `app-card.tsx` / `app-card.scss` — the card skeleton in a fixed-height title band so tags/meta/footer align across a row: header (avatar + source badge, "Open app" pill with external-link icon, bookmark, kebab), title, tag chips, meta, cover image, footer actions.
- `card-menu.tsx` — kebab dropdown. Merges remote-provided internal links and `menuLinks` from external cards; remote failures degrade to an empty list, matching `EntitiesMenu`'s `.catch(...)` behavior.
- `landing.reducer.ts` — adapt the generated `app-card.reducer.ts` (`apiUrl = 'api/app-cards'`) with `links.next` pagination and `loadMoreDataWhenScrolled`, following `blog/.../post.reducer.ts`. Generated reducer/spec are kept.
- `settings-drawer.tsx` — draft/save/cancel modal (Image 5): default classification, card density, hidden classifications, show/hide engagement footer. Persisted to `localStorage` under `portfolio-landing-settings`.
- `widget-rail.ts` — versioned placement state shaped like daily.dev's rail: `{ version, widgets: [{ id, kind, size, config?, v?, slot? }], hidden?, fromDefault? }`. `slot` is the index of the service card whose place the widget takes; inserting shifts later slots by +1, removing by −1. Keep the stored list as the write base and derive a filtered `visible` list for rendering, so unknown/failed widget kinds never leave an empty grid cell. Only kinds available in this build are seatable. Persistence is `localStorage` in phase 1 (catalog-first call); a server-side preference endpoint is deferred.
- `widget-mode.tsx` — customize mode from Image 6: a gear on each placed widget, bodies made `inert` while editing, a − remove badge, a menu (Move to start/left/right/end, size, configure, Remove), and a floating toolbar with "Pick a card to put a widget in its place", "Hide widgets" and "Done". `Escape` exits, adding auto-exits and flashes the new widget, removal shows a 6-second Undo toast, cap of 12 widgets.
- `widget-gallery.tsx` — modal with categories (`You`, `Tools`, `Gateway`), icon tiles, descriptions, a Small/Tall/Wide size picker and Add widget / Add another buttons. All text uses `landing.*` i18n keys.
- `widgets/` — lazily loaded built-in bodies adapted to this environment: `Recently added` (cards sorted by `addedDate` desc), `Bookmarks` (the bookmark set), `Quick links` (user-entered URLs), `Getting started` (localized links to blog/store/admin). No new entity or remote contract; MFE-contributed widgets are a future extension.
- `admin-app-form.tsx` — admin-only modal form posting through the generated entity API; not the generated CRUD screen. It exposes the four aggregate counters as editable starting values so a new card is not doomed to display all zeroes. Edit/delete remain on the generated `/app-card` CRUD screen, which is reachable from the generated Entities menu for authenticated users.
- `engagement.ts` — local state helpers: mutually exclusive vote toggles, bookmark set in `localStorage`, a session-only comments drawer, copy-link via `navigator.clipboard` + existing toast middleware, impressions counted once per card per session with the explainer modal from Image 3. User deltas are stored as a versioned `localStorage` overlay keyed by card id so they survive reloads; seeded/admin-set server values remain the baseline and no deltas are sent to the server.
- `landing.spec.tsx`, `app-card.spec.tsx`, `landing-bar.spec.tsx` — Vitest coverage with `loadRemote` mocked as in `header.spec.tsx` and i18n registered via `TranslatorContext.registerTranslations`.

Routing and shell:

- `app/routes.tsx`: `index` renders `<Landing/>` inside `PrivateRoute hasAnyAuthorities={[Authority.USER]}`; signed-out users follow the existing sign-in redirect. Leave the generated `home.tsx` and generated `app-card` entity routes untouched but unused. Internal card links point at the existing `/blog` and `/store` gateway routes; their current login guards stay as they are.
- `app.tsx`: inside `BrowserRouter`, use a small layout child with `useLocation()` so `/` renders outside `<Card className="jh-card">` while all other routes keep the current wrapper. Footer stays outside.
- `app/config/icon-loader.ts`: register `faBookmark`, `faThumbsUp`, `faThumbsDown`, `faComment`, `faLink`, `faChartColumn`, `faSliders`, `faEllipsisV`, `faTableCells` in both the import block and `library.add(...)` (alphabetical order).
- `i18n/en/landing.json`: all bar/card/settings/widget strings under a `landing.*` namespace; default avatar/cover are bundled assets under `content/images/`.
- Styling: `landing.scss` uses existing Bootstrap variables and `data-bs-theme` CSS variables; dark surfaces match the existing rail (`#17181c`/`#1f2126`) and light theme uses Bootstrap body/background tokens. No hardcoded daily.dev palette.

### Module federation contract

- In both `blog/module-federation.config.ts` and `store/module-federation.config.ts`, add at `jhipster-needle-expose`: `'./landing-menu-links': './app/landing/menu-links'`.
- New hand-written `blog/src/main/webapp/app/landing/menu-links.tsx` and store equivalent default-export an async function returning `{ id, labelKey, to, icon }[]`; they register their own translations using the same `registerTranslations()` / `addTranslationSourcePrefix` pattern as `app/entities/menu.tsx`. Keys live in each remote's `i18n/en/landing.json`.
- Gateway `landing.tsx` (or a small `load-menu-links.ts` helper) calls `loadRemote(\`${card.serviceKey}/landing-menu-links\`)` only for internal cards with a `serviceKey`, wraps it in `Suspense`/`ErrorBoundary`, and merges the result with the external card's own `menuLinks` array. Remote links never leak onto unrelated cards. Internal items use React Router `<Link>`; external items use `<a target="_blank" rel="noopener noreferrer">`.
- No new shared mapping: the link shape is a structural type in each consumer. Existing `shareMappings` stay untouched.

### Interaction summary

- Infinite scroll: `ITEMS_PER_PAGE`-sized first page (12 cards), `next` from the generated `Link` header, loader text from i18n, end-of-list message when `hasMore` is false.
- Filters: chips computed from the loaded cards' `classification` values plus `All`; filtering is client-side over loaded pages in phase 1. Server-side query parameters are a follow-up, not part of this design.
- Bookmarks/votes/comments/impressions are session/local only; counts displayed on the card change optimistically and are not sent to the server.

## Widget model — adapted from daily.dev

Research into `dailydotdev/apps` (AGPL-3.0 monorepo, `packages/shared/src/features/feedWidgets/`) resolved the open question: daily.dev widgets do **not** live in a separate sidebar. They occupy a `slot` among feed items and render in the same grid as cards, which is exactly the "cards and widgets side by side" layout the user described. Relevant verified details and our adaptation:

| daily.dev (verified) | Gateway adaptation (this design) |
| --- | --- |
| `slot?: number` = index of the feed card replaced; insert/remove shifts later slots ±1 | Same slot arithmetic over the paged service-card list |
| Sizes `small` (1×1), `tall` (1×2, default), `large` (2×2); wide narrows in the last column | Bootstrap `col-12 col-md-6 col-xl-4` for small/tall, `col-12 col-md-12 col-xl-8` for wide, collapsing to one column at row end |
| Customize mode: `inert` widget bodies, remove badge, Move start/left/right/end, size/configure menu, floating toolbar "Pick a card to put a widget in its place" / "Hide widgets" / "Done", Escape, 6 s Undo, max 12 | Same mechanics with local components and i18n keys |
| Gallery modal with categories, size picker, availability reasons, auto-exit on add | Same, with `You` / `Tools` / `Gateway` categories and our four local kinds |
| Rail in `Settings.flags.feedWidgets` (jsonb), shape `{version, widgets, hidden, fromDefault}`, stored list kept separate from visible list; per-widget data via revisioned API | Shape and separation copied; stored in `localStorage` for this phase (catalog-first), server-side preferences deferred |
| Widget bodies are lazy chunks; only seat kinds this build can render | `React.lazy` bodies; unavailable kinds filtered out before rendering |

Sources: https://github.com/dailydotdev/apps/tree/main/packages/shared/src/features/feedWidgets (see `types.ts`, `slots.ts`, `sizing.ts`, `storedRail.ts`, `useFeedWidgets.ts`, `InFeedWidgets.tsx`, `FeedWidgetGallery.tsx`). The dashed outline visible in older screenshots was not verifiable in current source; the modal screenshot supplied by the user shows the gallery, size selector and the footer line "Takes the place of the card you picked," which supports the slot model.

## Verification plan

- `npm run webapp:test --workspace gateway` (Vitest, including new landing specs).
- `npm run backend:unit:test --workspace gateway` (generated entity IT + security; Docker if Testcontainers applies).
- `npm run webapp:build:dev --workspace gateway`, `... --workspace blog`, `... --workspace store` (federation exposes and shared paths).
- `npm run prettier:check` for TS/JSON/MD; `npm run backend:nohttp:test --workspace gateway` for Java style/checkstyle.
- Manual browser check in dark and light themes: signed-out redirect to sign-in, signed-in browsing, admin add-app, filter chips, infinite scroll, kebab links from both remotes and an external card, settings save/cancel, widget gallery/slot placement/move/remove/undo/done/hide.
- Cypress e2e for the admin add-app path if time permits in the plan; otherwise listed as a follow-up.

## What is left to the builder

The implementation plan will break this into atomic tasks: generate the entity; apply the two documented backend customizations; add federation exposures in blog/store; build the landing module and shell/i18n/icon changes; wire engagement local state; add tests; verify. Any decision not made above (e.g. exact widget artwork, chip ordering, precise SCSS values) is a normal builder call that must stay consistent with the existing theme and i18n rules.
