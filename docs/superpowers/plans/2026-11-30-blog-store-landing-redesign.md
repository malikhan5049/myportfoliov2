# Blog and Store Landing Page Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the scaffolded blog/store home pages with per-service hero copy and read-only entity card feeds (tabbed infinite scroll on blog, infinite scroll on store) that match the approved design.

**Architecture:** Each microfrontend gets local `entity-card` and `entity-feed` presentational components under `modules/home/`, plus a rewritten `home.tsx` that composes hero, signed-out prompt, and entity panels from existing Redux entity slices. No gateway or module-federation changes; product paging accumulates in component state because the generated product reducer has no `links`.

**Tech Stack:** React 19, TypeScript, Redux Toolkit/react-redux, react-jhipster `Translate`/`translate`/`getPaginationState`, react-infinite-scroll-component 7.2.1, Bootstrap/SCSS, Vitest + happy-dom + @testing-library/react.

**Spec:** `docs/superpowers/specs/2026-11-30-blog-store-landing-redesign-design.md`

## Global Constraints

- Every UI string is an i18n key in the owning app's `src/main/webapp/i18n/<locale>/home.json`; no hardcoded English in components. Current locale inventory is only `en` in both apps.
- Frontend tests are Vitest + happy-dom; use `configureStore`, `<Provider>`, `<MemoryRouter>`, and `TranslatorContext.registerTranslations` in `beforeAll`. Mock `react-infinite-scroll-component` with the gateway landing test pattern exposing `data-testid="infinite-scroll"`, `data-has-more`, and a `load-more` button calling `next()`.
- No gateway, module-federation, backend, JDL, or generated-entity-layer changes. Do not hand-edit generated reducers/services; product paging state lives in the landing component.
- Cards are read-only previews linking to existing detail routes. Signed-out users see `home.login.prompt` and no entity requests are dispatched.
- Blog uses tabs (Blogs / Posts / Tags, default Posts) so only one window-level `InfiniteScroll` is mounted. Panels dispatch `reset()` on unmount.
- Colors use Bootstrap CSS variables only; card tokens mirror gateway vocabulary (1rem radius, border, hover lift, 2-line title clamp) but simpler (no cover/avatar/badge/menu/engagement footer).
- Run npm from repo root. Do not touch unrelated pre-existing worktree changes.

## Review Focus

- **Signed-out dispatch leak** — when `isAuthenticated` is false, opening the page or switching tabs must dispatch zero entity requests; a regression here hits auth-protected APIs and produces noisy 401s.
- **Product double-append / missing totalItems** — the product reducer replaces `entities` and may yield `totalItems` as `NaN`; `hasMore` must become false and accumulated cards must not duplicate on re-render.
- **Tab/feed lifecycle** — switching blog tabs or leaving the page must reset the relevant entity slice so generated list pages do not inherit stale paged state; only one `InfiniteScroll` should be mounted.
- **Locale key completeness** — every new `home.*` key used by components must exist in every `i18n/*/home.json` in that app, or `Translate` will render missing-key markers.
- **Accessible card/link structure** — each card is one focus target (the whole card is a `<Link>`); thumbnails are decorative `alt=""`; loader has `role="status"`; tablist has correct roles/labels.

## File Structure

| File | Responsibility |
| --- | --- |
| `blog/src/main/webapp/app/modules/home/entity-card.tsx` | Presentational blog card: title link, meta, optional pills, accent class. No data fetching. |
| `blog/src/main/webapp/app/modules/home/entity-card.scss` | Blog card tokens (Bootstrap vars, primary accent). |
| `blog/src/main/webapp/app/modules/home/entity-feed.tsx` | Grid + optional `InfiniteScroll` wrapper; loader/end/empty states. |
| `blog/src/main/webapp/app/modules/home/entity-feed.scss` | Feed/grid spacing and loader styling. |
| `blog/src/main/webapp/app/modules/home/home.tsx` | Blog hero, sign-in prompt, tabs, Blogs/Posts/Tags panels, Redux wiring. |
| `blog/src/main/webapp/app/modules/home/home.spec.tsx` | Vitest coverage for blog home behavior. |
| `blog/src/main/webapp/i18n/en/home.json` | Blog home strings. |
| `store/src/main/webapp/app/modules/home/entity-card.tsx` | Presentational store card: title link, meta/price, optional thumbnail. |
| `store/src/main/webapp/app/modules/home/entity-card.scss` | Store card tokens (success accent). |
| `store/src/main/webapp/app/modules/home/entity-feed.tsx` | Same feed contract as blog (local copy, same tokens). |
| `store/src/main/webapp/app/modules/home/entity-feed.scss` | Same feed styling. |
| `store/src/main/webapp/app/modules/home/home.tsx` | Store hero, sign-in prompt, accumulated product infinite scroll. |
| `store/src/main/webapp/app/modules/home/home.spec.tsx` | Vitest coverage for store home behavior. |
| `store/src/main/webapp/i18n/en/home.json` | Store home strings. |

---

### Task 1: Blog presentational card and feed

**Files:**
- Create: `blog/src/main/webapp/app/modules/home/entity-card.tsx`
- Create: `blog/src/main/webapp/app/modules/home/entity-card.scss`
- Create: `blog/src/main/webapp/app/modules/home/entity-feed.tsx`
- Create: `blog/src/main/webapp/app/modules/home/entity-feed.scss`
- Test: `blog/src/main/webapp/app/modules/home/home.spec.tsx`

**Interfaces:**
- Produces: `EntityCard` props `{ title: string; href: string; meta?: ReactNode; pills?: string[]; accent?: 'primary' | 'success' }`.
- Produces: `EntityFeed` props `{ items: ReactNode[]; hasMore: boolean; onLoadMore?: () => void; emptyMessageKey: string; endMessageKey: string; loaderMessageKey: string; scrollable?: boolean }`. `scrollable` defaults to `false`; when `true`, render `InfiniteScroll` with `onLoadMore` and show the end message when `!hasMore`. When `false`, render the plain grid and no loader.

- [ ] **Step 1: Write the failing test**

Create `blog/src/main/webapp/app/modules/home/home.spec.tsx` with a minimal render that imports `./home` and asserts the new hero title key renders after this task's later home rewrite is not required; instead start with a component-level smoke test by rendering `EntityCard` and `EntityFeed` directly through a temporary harness in the same spec file:

```tsx
import { beforeAll, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

vi.mock('react-infinite-scroll-component', () => ({
  default: ({ children, next, hasMore, loader }: any) => (
    <div data-testid="infinite-scroll" data-has-more={hasMore ? 'true' : 'false'}>
      {children}
      {hasMore ? <button type="button" data-testid="load-more" onClick={() => next()}>{loader}</button> : null}
    </div>
  ),
}));

describe('blog entity card/feed', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', {
      'home.feed.loading': 'Loading more...',
      'home.feed.empty': 'Nothing here yet.',
      'home.feed.end': 'You have seen it all.',
    });
  });

  it('renders a card as a single link with pills', () => {
    render(
      <MemoryRouter>
        <EntityCard title="My Post" href="/blog/post/1" meta="2026-01-01" pills={['react']} />
      </MemoryRouter>,
    );
    expect(screen.getByRole('link', { name: /My Post/i })).toHaveAttribute('href', '/blog/post/1');
    expect(screen.getByText('#react')).toBeInTheDocument();
  });

  it('renders empty feed message', () => {
    render(<EntityFeed items={[]} hasMore={false} emptyMessageKey="home.feed.empty" endMessageKey="home.feed.end" loaderMessageKey="home.feed.loading" />);
    expect(screen.getByText('Nothing here yet.')).toBeInTheDocument();
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace blog -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: FAIL because `./entity-card` or `./entity-feed` does not exist.

- [ ] **Step 3: Implement minimal card/feed**

Create `entity-card.tsx` exporting a default function `EntityCard({ title, href, meta, pills = [], accent = 'primary' }: EntityCardProps)`. Render `<article className={\`entity-card entity-card--${accent}\`}>` containing one `<Link className="entity-card-link" to={href}>` with `<h3 className="entity-card-title">{title}</h3>`, optional meta `<p className="entity-card-meta">`, and optional pills `<ul className="entity-card-pills"><li>#tag</li>...</ul>`. No nested interactive controls.

Create `entity-card.scss` with Bootstrap CSS vars only: 1rem radius, 1px `var(--bs-border-color)`, `var(--bs-body-bg)`, hover shadow/translateY(-1px), title 1.25rem/700 with 2-line clamp, pills bordered pills, meta `var(--bs-secondary-color)`, accent `--primary` uses `var(--bs-primary)` and `--success` uses `var(--bs-success)`.

Create `entity-feed.tsx` exporting default `EntityFeed`. If `items.length === 0` render `<p className="entity-feed-empty"><Translate contentKey={emptyMessageKey} /></p>`. If `scrollable` and `onLoadMore`, wrap grid in `InfiniteScroll` with `dataLength={items.length}`, `next={onLoadMore}`, `hasMore`, `loader={<div className="loader" role="status"><Translate contentKey={loaderMessageKey} /></div>}`; when not `hasMore` render end message below grid. Grid is `<div className="row g-3">{items.map((item, i) => <div key={i} className="col-12 col-md-6 col-xl-4">{item}</div>)}</div>`; callers should pass stable keys inside items where possible.

Create `entity-feed.scss` for loader/empty/end spacing.

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run webapp:test --workspace blog -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add blog/src/main/webapp/app/modules/home/entity-card.tsx blog/src/main/webapp/app/modules/home/entity-card.scss blog/src/main/webapp/app/modules/home/entity-feed.tsx blog/src/main/webapp/app/modules/home/entity-feed.scss blog/src/main/webapp/app/modules/home/home.spec.tsx
git commit -m "feat(blog): add landing entity card and feed components"
```

### Task 2: Blog i18n and home rewrite

**Files:**
- Modify: `blog/src/main/webapp/i18n/en/home.json`
- Modify: `blog/src/main/webapp/app/modules/home/home.tsx`
- Modify: `blog/src/main/webapp/app/modules/home/home.spec.tsx`

**Interfaces:**
- Consumes: `EntityCard`, `EntityFeed` from Task 1.
- Consumes: `state.authentication.isAuthenticated`, `state.authentication.account.login`.
- Consumes: `state.blog.blog|post|tag` slices with `entities`, `loading`, `links`, `totalItems`; actions `getEntities as getBlogs/reset as resetBlogs` etc. from generated reducers.
- Produces: Public blog landing at `/` with hero, sign-in prompt when signed out, tabs (default `posts`) and one mounted feed/panel.

- [ ] **Step 1: Write the failing tests**

Extend `home.spec.tsx` to cover real home behavior. Add translation keys including: `home.title` = `Reactive Blog`, `home.subtitle`, `home.intro`, `home.logged.message`, `home.login.prompt`, `home.sections.blogs/posts/tags`, `home.feed.loading/empty/end`, `home.card.by`.

Add tests:
- `renders hero and sign-in prompt when signed out and dispatches nothing` — render with `authentication.isAuthenticated=false` and a store whose reducers are the real blog/post/tag reducers; after render, assert `store.getState().blog.post.loading === false`, `store.getState().blog.post.entities.length === 0`, and screen shows `Reactive Blog` and `Sign in to browse blogs, posts, and tags.`. No `load-more` button.
- `renders posts tab by default and loads next page` — seed `blog.post` with `entities`, `links: { next: 1 }`, `totalItems`; click `load-more`; assert dispatched action type contains `post/fetch_entity_list` with page 1 (0-based).
- `switches tabs and resets previous slice` — click Tags tab; assert post reset action or tag panel mounted and post infinite scroll absent.
- `blogs panel renders plain grid without loader` — seed blog entities; Blogs tab shows cards and no load-more.

Use production-like reducers where cheap: `configureStore({ reducer: { authentication: () => authState, blog: combineReducers({ blog: blogReducer, post: postReducer, tag: tagReducer }) } })`. Mock `react-infinite-scroll-component` as before.

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace blog -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: FAIL because current home renders scaffold copy / lacks tabs and prompt.

- [ ] **Step 3: Update blog i18n**

Replace `blog/src/main/webapp/i18n/en/home.json` with:

```json
{
  "home": {
    "title": "Reactive Blog",
    "subtitle": "Posts, tags and blogs from the blog service",
    "logged": {
      "message": "You are signed in as {{username}}."
    },
    "intro": "Browse the latest posts and tags — more loads as you scroll.",
    "login": {
      "prompt": "Sign in to browse blogs, posts, and tags."
    },
    "sections": {
      "blogs": "Blogs",
      "posts": "Posts",
      "tags": "Tags"
    },
    "card": {
      "by": "By {{name}}"
    },
    "feed": {
      "loading": "Loading more...",
      "empty": "Nothing here yet.",
      "end": "You've reached the end."
    }
  }
}
```

- [ ] **Step 4: Implement blog home**

Rewrite `home.tsx`. Keep it a Redux-connected function component. Structure:
- Read `account`, `isAuthenticated` from `state.authentication`.
- Local state: `activeTab: 'blogs' | 'posts' | 'tags'` default `'posts'`.
- Render hero always. If not authenticated, render prompt and return before mounting panels.
- Render tablist (`role="tablist"`, buttons/links with `role="tab"`, `aria-selected`, `aria-controls`) for the three sections; labels from `home.sections.*`.
- Render only active panel. Each panel is a small subcomponent in the same file or inline block with its own effect lifecycle:
  - `BlogsPanel`: dispatch `getBlogs({ sort: 'id,desc' })` on mount, `resetBlogs()` on unmount; render plain `EntityFeed` with `scrollable={false}` / no onLoadMore.
  - `PostsPanel`: copy `post.tsx` idiom (`getPaginationState`, 1-based activePage, `getEntities({ page: activePage-1, size, sort: 'id,asc' })`, `hasMore = paginationState.activePage - 1 < links.next`, `handleLoadMore` guarded by `globalThis.scrollY > 0`); dispatch `resetPosts()` on unmount. Map to `EntityCard` with `href={/blog/post/${post.id}}`, meta combining formatted date via `dayjs(post.date).format('LL')` when present and `post.blog?.name`, pills `post.tags?.slice(0, 3).map(t => t.name).filter(Boolean)`.
  - `TagsPanel`: same pagination idiom against `state.blog.tag`; card `href={/blog/tag/${tag.id}}`, no pills/meta count.
- Use `Translate`/`translate` from `react-jhipster`; do not hardcode strings.

- [ ] **Step 5: Run tests to verify they pass**

Run: `npm run webapp:test --workspace blog -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add blog/src/main/webapp/app/modules/home/home.tsx blog/src/main/webapp/app/modules/home/home.spec.tsx blog/src/main/webapp/i18n/en/home.json
git commit -m "feat(blog): redesign landing page with tabbed entity feeds"
```

### Task 3: Store presentational card and feed

**Files:**
- Create: `store/src/main/webapp/app/modules/home/entity-card.tsx`
- Create: `store/src/main/webapp/app/modules/home/entity-card.scss`
- Create: `store/src/main/webapp/app/modules/home/entity-feed.tsx`
- Create: `store/src/main/webapp/app/modules/home/entity-feed.scss`
- Test: `store/src/main/webapp/app/modules/home/home.spec.tsx`

**Interfaces:**
- Produces: `EntityCard` props `{ title: string; href: string; meta?: ReactNode; imageSrc?: string; imageAlt?: string; accent?: 'primary' | 'success' }`.
- Produces: `EntityFeed` same contract as blog Task 1.

- [ ] **Step 1: Write the failing test**

Create `store/src/main/webapp/app/modules/home/home.spec.tsx` with smoke tests mirroring Task 1 but including image/placeholder behavior:

```tsx
it('renders product card with price meta and placeholder when no image', () => {
  render(<MemoryRouter><EntityCard title="Widget" href="/store/product/1" meta="$12.00" accent="success" /></MemoryRouter>);
  expect(screen.getByRole('link', { name: /Widget/i })).toHaveAttribute('href', '/store/product/1');
  expect(screen.getByText('$12.00')).toBeInTheDocument();
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace store -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: FAIL (missing files).

- [ ] **Step 3: Implement minimal store card/feed**

Implement store-local copies. `EntityCard` supports optional `imageSrc`; render `<img alt="" ...>` when present, else a small gradient placeholder `<div className="entity-card-image-placeholder" aria-hidden="true" />`. Accent default `success`. Reuse same SCSS token values, with `--success` mapped to `var(--bs-success)`. `EntityFeed` same behavior as blog.

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run webapp:test --workspace store -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add store/src/main/webapp/app/modules/home/entity-card.tsx store/src/main/webapp/app/modules/home/entity-card.scss store/src/main/webapp/app/modules/home/entity-feed.tsx store/src/main/webapp/app/modules/home/entity-feed.scss store/src/main/webapp/app/modules/home/home.spec.tsx
git commit -m "feat(store): add landing entity card and feed components"
```

### Task 4: Store i18n and home rewrite

**Files:**
- Modify: `store/src/main/webapp/i18n/en/home.json`
- Modify: `store/src/main/webapp/app/modules/home/home.tsx`
- Modify: `store/src/main/webapp/app/modules/home/home.spec.tsx`

**Interfaces:**
- Consumes: `EntityCard`, `EntityFeed` from Task 3.
- Consumes: `state.authentication.isAuthenticated/account.login`; `state.store.product.entities`, `loading`, `totalItems`; `getEntities`, `reset` from `entities/store/product/product.reducer`.
- Produces: Public store landing with hero, sign-in prompt, and paged product feed.

- [ ] **Step 1: Write the failing tests**

Extend store `home.spec.tsx` with:
- signed-out renders hero + `home.login.prompt`, no `getEntities` dispatch.
- signed-in renders product cards; mock InfiniteScroll `load-more` triggers next dispatch; accumulated entities include page 1 and page 2 without duplicates.
- missing/invalid `totalItems` (e.g. `NaN` or 0 with items present) results in `hasMore=false` (no load-more button).
- null price omits price meta line.

Use `configureStore` with `authentication` stub and real or stubbed `store` slice. For accumulation tests, simulate reducer behavior by updating provided store state across rerenders or by using a small custom reducer that mimics `entities` replacement + `totalItems`.

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace store -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: FAIL on missing hero/prompt/feed behavior.

- [ ] **Step 3: Update store i18n**

Replace `store/src/main/webapp/i18n/en/home.json` with:

```json
{
  "home": {
    "title": "Reactive Store",
    "subtitle": "Products from the store service",
    "logged": {
      "message": "You are signed in as {{username}}."
    },
    "intro": "Browse the product catalog — more loads as you scroll.",
    "login": {
      "prompt": "Sign in to browse products."
    },
    "sections": {
      "products": "Products"
    },
    "card": {
      "price": "Price: {{price}}"
    },
    "feed": {
      "loading": "Loading more...",
      "empty": "No products yet.",
      "end": "You've reached the end."
    }
  }
}
```

- [ ] **Step 4: Implement store home**

Rewrite `store/src/main/webapp/app/modules/home/home.tsx`. Key behavior:
- If signed out: hero + prompt, no dispatch.
- Signed in: on mount dispatch `reset()` then first page `getEntities({ page: 0, size: ITEMS_PER_PAGE, sort: 'id,asc' })`; on unmount dispatch `reset()`.
- Local state: `paginationState.activePage` (1-based), `accumulated: IProduct[]`, `requestedPageRef` tracking last requested 0-based page.
- Effect keyed on `entities` reference: when a response arrives for the requested page, append deduped by `id` (`new Map(existing.map(p => [p.id, p])).set(...)` pattern).
- `hasMore = Number.isFinite(totalItems) && accumulated.length < totalItems`; if `totalItems` is missing/invalid/NaN treat as no more pages once a response has been received.
- `handleLoadMore` guarded by `globalThis.scrollY > 0`; increments activePage and dispatches next page.
- Card: `href={/store/product/${product.id}}`, `meta` only when `product.price != null` using `translate('home.card.price', { price: product.price.toFixed(2) })`, `imageSrc` from `product.image ? \`data:${product.imageContentType};base64,${product.image}\` : undefined`.

- [ ] **Step 5: Run tests to verify they pass**

Run: `npm run webapp:test --workspace store -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add store/src/main/webapp/app/modules/home/home.tsx store/src/main/webapp/app/modules/home/home.spec.tsx store/src/main/webapp/i18n/en/home.json
git commit -m "feat(store): redesign landing page with product feed"
```

### Task 5: Verification and formatting

**Files:**
- Modify only if formatting/checks require it.

**Interfaces:**
- Consumes: all files from Tasks 1-4.

- [ ] **Step 1: Run focused home tests**

Run: `npm run webapp:test --workspace blog -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 2: Run focused store tests**

Run: `npm run webapp:test --workspace store -- --run src/main/webapp/app/modules/home/home.spec.tsx`
Expected: PASS.

- [ ] **Step 3: Run Prettier check**

Run: `npm run prettier:check`
Expected: PASS. If it fails only on files touched by this work, run `npm run prettier:format` and re-check.

- [ ] **Step 4: Run broader frontend tests for touched apps if time/budget allows**

Run: `npm run webapp:test --workspace blog` and `npm run webapp:test --workspace store`
Expected: PASS, or pre-existing failures documented with evidence.

- [ ] **Step 5: Commit any formatting fixes**

```bash
git add -A
git commit -m "chore: format landing page redesign"
```

Only create this commit if formatting or verification required file changes; otherwise skip.
