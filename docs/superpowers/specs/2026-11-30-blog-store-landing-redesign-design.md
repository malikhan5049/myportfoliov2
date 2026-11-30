# Blog and Store Landing Page Redesign

Date: 2026-11-30
Branch: TBD — feature branch only, never `main`
Status: Draft for approval

## Intent and why

`blog` and `store` currently show the gateway's scaffold hero: "Welcome to My App Store", "Your applications in one place", and "Use the navigation above to explore your applications, the blog and your account." That copy is wrong for both microservices: it names the gateway's sibling app, describes an app store these services are not, and sends visitors elsewhere instead of showing their own data.

The user wants each service's landing page to become a small catalog of its own entities: a relevant title and description, plus cards in the spirit of the gateway's app cards but deliberately simpler, with infinite scroll. Cards are read-only previews that link to the existing generated detail routes.

## Goals

- Replace the copied hero copy in both apps with accurate, per-service title and description strings, all translated.
- Render each app's own entities as cards: blog → Blog, Post, Tag; store → Product.
- Load additional pages on scroll using the pagination idiom already proven in `post.tsx`/`tag.tsx`.
- Keep each microfrontend working standalone (no gateway dependency, no module-federation changes).
- Add Vitest coverage for the new landing composition and pagination behaviour.

## Non-goals / anti-goals

- No CRUD actions, editing, bookmarking, engagement counts, or widget slots on the cards.
- No changes to gateway's `home.tsx`, `app-card.tsx`, `app-card-grid.tsx`, or `module-federation.config.ts`.
- No new shared workspace/package, no JDL changes, no entity regeneration, no backend changes.
- No attempt to recreate the gateway's rich cover/avatar/badge/menu card; "like the gateway card, but simpler" means the visual vocabulary (rounded surface, accent, title, meta, pills, hover lift), not the feature set.
- Do not touch unrelated pre-existing uncommitted changes in the session worktree.

## Constraints

1. Every UI string must be an i18n key in each app's `src/main/webapp/i18n/<locale>/home.json`; no hardcoded English in components.
2. Frontend tests are Vitest with `happy-dom`; the repo pattern uses `configureStore`, `<Provider>`, `<MemoryRouter>`, and `TranslatorContext.registerTranslations` in `beforeAll`.
3. `react-infinite-scroll-component@7.2.1` is already a dependency in all three apps and shared via `shareDependencies()`; no MF config change is needed.
4. Module-federation shared `import` paths, if touched at all, must stay relative to the Vite root (`./${map}`), never `./src/main/webapp/...`.
5. Generated entity layers are not hand-rewritten. The product reducer is left untouched; pagination state for products is accumulated in the landing component.
6. API URLs are gateway-relative: `services/blog/api/{blogs,posts,tags}` and `services/store/api/products`.
7. Entity fields available to cards (verified):
   - `IBlog`: `id?`, `name?`, `handle?`, `user?`.
   - `IPost`: `id?`, `title?`, `content?`, `date?`, `blog?`, `tags?`.
   - `ITag`: `id?`, `name?`, `posts?`.
   - `IProduct`: `id?`, `title?`, `price?`, `image?`, `imageContentType?`.
8. Detail routes already exist: `/blog/blog/:id`, `/blog/post/:id`, `/blog/tag/:id`, `/store/product/:id`.
9. Pagination reality: Post and Tag reducers parse the `Link` header into `links.next` and append pages via `loadMoreDataWhenScrolled`. Product's reducer replaces `entities` with each page and exposes `totalItems` from `x-total-count` but no `links`. Blog's reducer is unpaged (only `sort`).
10. Run npm commands from the repo root and use per-app workspaces.

## Approaches considered

| Approach | Summary | Trade-off | Decision |
| --- | --- | --- | --- |
| 1. Local simpler cards in each app | Self-contained `entity-card`, `entity-feed`, and section components in blog/store, reusing generated reducers and the proven `InfiniteScroll` idiom. | Some duplicated card code (small, bounded), but zero gateway/MF changes and standalone dev keeps working. | **Chosen** |
| 2. Expose gateway `AppCard`/`AppCardGrid` via module federation | Consume the host's rich card in the remotes. | Inverts host/remote dependency, breaks standalone dev on 9001/9002, couples releases, and drags in covers, menus, widgets, and engagement hooks the landing page does not want. | Rejected |
| 3. New shared catalog UI workspace | One card/feed package consumed by blog and store. | Correct long-term single source, but new package infrastructure with MF peer-dep pinning and Vite resolution risk for only two consumers with different content. | Deferred |

The user chose approach 1. The local card is written with a narrow props surface so extraction to approach 3 later is a copy-paste, not a rewrite.

## Decisions made with the user

- Approach 1 (local components, no gateway or MF changes).
- Cards are read-only previews linking to existing detail routes; no CRUD affordances.
- Signed-out visitors see a translated sign-in prompt instead of card data.
- Blog uses tabs (Blogs / Posts / Tags, default Posts) so only one infinite-scroll feed is mounted at a time.
- Accepted builder calls stated in the proposal and not corrected: product paging via local accumulation with `x-total-count`; Blog's one unpaged panel; new keys mirrored in every locale each app ships.

## The design

### Blog landing (`blog/src/main/webapp/app/modules/home/`)

Replace `home.tsx` with a compact hero (no generic illustration tile), then a tab control (Blogs / Posts / Tags) that renders only the selected entity group. Default tab: Posts. This keeps exactly one window-level `InfiniteScroll` mounted at a time so one feed cannot starve another.

- **Hero**: `<h1>{translate('home.title')}</h1>`, `<p class="lead">{translate('home.subtitle')}</p>`, a short `<p>{translate('home.intro')}</p>`, and the existing logged-in message as a small inline badge rather than a full-width green alert. Values: title "Reactive Blog", subtitle "Posts, tags and blogs from the blog service", intro "Browse the latest posts and tags — more loads as you scroll."
- **Signed-out state**: both landing pages are public routes, but the gateway enforces `/services/**` auth and both microservices require auth on `/api/**`. When `state.authentication.isAuthenticated` is false, render the hero plus a translated sign-in prompt (`home.login.prompt`) and dispatch no entity requests. Signed-in visitors see the tabbed feed.
- **Tabs**: a `role="tablist"` control whose labels reuse `home.sections.blogs`, `home.sections.posts`, and `home.sections.tags`; the active panel has a visually hidden `<h2>` with the same label. Switching tabs unmounts the previous panel and its page state; remounting starts from page 1 and resets that entity slice, so no stale pages leak across tabs.
- **Blogs panel**: one-shot `getEntities({ sort: 'id,desc' })` from `blog.reducer`; plain grid, no loader (endpoint has no paging). Cards show `name`, `handle`, and `user.login` when present; link to `/blog/blog/:id`.
- **Posts panel**: copy the `post.tsx` idiom — `getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id')`, 1-based `activePage`, `getEntities({ page: activePage - 1, size, sort })`, `links.next`, `loadMoreDataWhenScrolled`, `handleLoadMore` guarded by `globalThis.scrollY > 0`, and `hasMore = activePage - 1 < links.next`. Cards show `title`, a meta line with formatted `date` and `blog.name`, and up to three `tags[].name` pills; link to `/blog/post/:id`.
- **Tags panel**: same idiom with `tag.reducer`. Cards show `name` only and link to `/blog/tag/:id`. The list endpoint returns raw `Tag` entities from a derived Neo4j query, so `posts` is empty in practice; no post count is rendered.

### Store landing (`store/src/main/webapp/app/modules/home/`)

- **Hero**: same structure, title "Reactive Store", subtitle "Products from the store service", intro "Browse the product catalog — more loads as you scroll."
- **Signed-out state**: identical to blog — hero plus `home.login.prompt`, no product requests.
- **Products section**: dispatch `getEntities({ page, size, sort: 'id,asc' })` from the unmodified `product.reducer`; accumulate pages in component state, deduplicating by `id`, using `totalItems` from the reducer for `hasMore = loaded < totalItems`. Guard against double-append with a `requestedPageRef` and an effect keyed on the `entities` array reference, and treat a missing/invalid `x-total-count` as "no further pages" rather than looping. Follow the same scroll guard and loader semantics as posts. Cards show `title`, a translated price label with `price.toFixed(2)` when `price` is present (omit the line entirely when absent), and an optional small thumbnail from the `image` data URI with a gradient placeholder when absent; link to `/store/product/:id`. Price formatting is deliberately fixed to two decimals because no currency is recorded on the entity.

### Shared local component shape (one copy in each app)

- `entity-card.tsx` + `entity-card.scss`: props `{ title, href, meta?, pills?, imageSrc?, accent }`. The whole card is a single `<Link>` so it has one accessible focus target; pills are plain spans inside it. Visual tokens mirror gateway's card without its extras: `border-radius: 1rem`, `1px solid var(--bs-border-color)`, `var(--bs-body-bg)` surface, hover border/shadow and `translateY(-1px)`, `title` clamped to two lines at `1.25rem/700`, pills using `var(--bs-border-color)`, meta using `var(--bs-secondary-color)`. Accent is `var(--bs-primary)` for blog and `var(--bs-success)` for store, matching gateway's `--blog`/`--store` modifiers. Colors come exclusively from Bootstrap CSS variables so both `data-bs-theme` values work.
- `entity-feed.tsx` + `entity-feed.scss`: props `{ cards: ReactNode[], hasMore, loadMore, loadedAllLabel }`; renders `<InfiniteScroll>` with `dataLength={cards.length}`, `next={loadMore}`, `hasMore`, a translatable loader with `role="status"`, and a Bootstrap `row g-3` grid of `col-12 col-md-6 col-xl-4` wrappers. When `hasMore` is false it shows a translatable end-of-list line. The unpaged Blog section uses a plain grid branch of the same component.
- Each app keeps its own `entity-card`/`entity-feed` copies with identical token values; no shared package yet.

### i18n

Existing keys in both apps get new values: `home.title`, `home.subtitle`, `home.intro`, `home.logged.message`.

New blog keys: `home.sections.blogs`, `home.sections.posts`, `home.sections.tags` (also used as tab labels), `home.card.by`, `home.feed.loading`, `home.feed.empty`, `home.feed.end`, `home.login.prompt`.

New store keys: `home.sections.products`, `home.card.price`, `home.feed.loading`, `home.feed.empty`, `home.feed.end`, `home.login.prompt`.

All keys are added to every `src/main/webapp/i18n/<locale>/home.json` in the owning app. Translated strings and preformatted values are passed into the card as props; the card component itself does not import `Translate`.

### Accessibility

- One `<h1>` per page; one `<h2>` per section; card title acts as the link's accessible name.
- Loader uses `role="status"`; empty and end-of-list messages are translatable text.
- Thumbnails are decorative (`alt=""`) because the card title names the product.
- Keyboard focus stays on the card link; no nested interactive elements.

### Tests

New `blog/src/main/webapp/app/modules/home/home.spec.tsx` and `store/src/main/webapp/app/modules/home/home.spec.tsx`:

- Register translations in `beforeAll`; render with `configureStore`, `<Provider>`, and `<MemoryRouter>`.
- Stub entity state with seeded fixtures (fix test data, not test architecture) and mock `react-infinite-scroll-component` following `gateway/.../landing.spec.tsx`.
- Assert per app: hero strings, section headings/tab labels, card count and titles, empty state, signed-out prompt with no dispatches, and that invoking the mocked `next` dispatches the next page (Post/Tag/Product) and appends results without duplicates. Blog additionally asserts tab switching unmounts the previous feed and that the Blogs panel fetches once with no loader.

## Verification plan

- `npm run webapp:test --workspace blog`
- `npm run webapp:test --workspace store`
- `npm run prettier:check`
- Optional build sanity: `npm run webapp:build --workspace blog` and `npm run webapp:build --workspace store` if those scripts exist in the root workspaces.
- No backend tests or Docker are required; no backend files change.

## What is left to the builder

- Locale inventory: enumerate `src/main/webapp/i18n/*/home.json` in each app and mirror keys everywhere.
- Exact wording of the new copy can be tuned while keeping the same keys.
- Whether to cap tag pills at three is a presentational detail; choose a consistent rule and apply it to all post cards.
- The landing components dispatch `reset()` for their entity slices on unmount so generated list pages start clean; a fresh fetch on remount is the default.

## Decisions resolved after builder check

- **Anonymous access**: signed-out visitors see a translated sign-in prompt; APIs and route visibility stay unchanged.
- **Multiple feeds**: blog uses tabs so only one window-level `InfiniteScroll` is mounted at a time.
- **Tag cards**: no post count, because the list endpoint does not populate `posts`.
- **Product feed**: `requestedPageRef` plus an effect keyed on the `entities` array reference prevents double-append; a missing/invalid `x-total-count` ends paging instead of looping.
- **Null product price**: omit the price line; two-decimal formatting is fixed because no currency is stored.
- **Shared reducer state**: landing panels dispatch `reset()` on unmount so generated entity list pages start clean.
