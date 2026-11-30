# Gateway App Card Restyle Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle the gateway catalog tile into a theme-adaptive, editorial card with per-service identity while preserving its data, behavior and accessibility.

**Architecture:** Keep the existing `AppCard` composition and engagement slots. Add a sanitized `serviceKey`-derived class for the accent color and a wrapper around the avatar for the offset accent disc, then apply all visual changes in the component's own SCSS using only Bootstrap CSS variables. No entity, API, widget-grid, route or i18n changes.

**Tech Stack:** React + TypeScript, Vitest + Testing Library, SCSS with Bootstrap 5 CSS variables, npm workspaces from repo root.

**Spec:** `docs/superpowers/specs/2026-11-30-gateway-app-card-restyle-design.md`

## Global Constraints

- Colors in `app-card.scss` come exclusively from Bootstrap CSS variables so the card follows `data-bs-theme` (R28); no literal hex/rgb colors.
- Every UI string stays behind an existing i18n key; do not add hardcoded copy or new translation keys.
- Preserve all `data-cy` hooks, href/target/rel behavior, two-line title clamp, optional slots, and the module-federation menu/bookmark/engagement interactions.
- Use the Gradle wrapper only for backend work (none expected); run npm only from the repo root.
- Frontend tests: Vitest, via `npm run webapp:test --workspace gateway`; formatting: `npx prettier --check <files>` from repo root.

## Review Focus

- Missing or hostile `serviceKey` (e.g. `'../evil'`) must not create an unusable class name — Task 1 test asserts only sanitized lowercase alphanumeric keys get an accent class.
- Empty `developerAvatarUrl` / `coverImageUrl` must still use the exported default SVG assets — Task 1 keeps and extends the existing fallback assertions.
- Cards with no tags must still show the `No tags` i18n hint — existing Task 1 test remains unchanged and passing.
- Internal/external links must keep their exact href, target and rel semantics — existing Task 1 tests remain unchanged and passing.
- Light and dark themes must both work — Task 2 checks every color value in the diff resolves to a `var(--bs-…)` token and runs the full gateway webapp tests.

---

### Task 1: Accent identity and stable structure

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx:32-78` (accent class, avatar wrapper)
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx:78-105` (new structural assertions)

**Interfaces:**
- Consumes: `IAppCard.serviceKey` (`string | null`) from `app/shared/model/app-card.model.ts`; existing `DEFAULT_AVATAR_SRC` / `DEFAULT_COVER_SRC`.
- Produces: `.app-card--blog` and `.app-card--store` classes on the root `<article>` for exactly those lowercase keys (no class for any other/missing value); `.app-card-avatar-wrap` element containing `.app-card-avatar`; unchanged `.app-card-cover-wrap > .app-card-cover` structure.

- [ ] **Step 1: Write the failing tests**

Add to `app-card.spec.tsx`:

```tsx
it('adds an accent class only for known service keys', () => {
  const blog = renderCard({ ...baseCard, serviceKey: 'blog' });
  expect(blog.container.querySelector('.app-card')!.classList.contains('app-card--blog')).toBe(true);

  blog.unmount();

  const store = renderCard({ ...baseCard, serviceKey: 'store' });
  expect(store.container.querySelector('.app-card')!.classList.contains('app-card--store')).toBe(true);

  store.unmount();

  const unknown = renderCard({ ...baseCard, serviceKey: '../evil' });
  const cardClasses = Array.from(unknown.container.querySelector('.app-card')!.classList);
  expect(cardClasses.filter(name => name.startsWith('app-card--'))).toEqual([]);
});

it('wraps the avatar for the accent disc and keeps the cover framed', () => {
  const { container } = renderCard(baseCard);
  expect(container.querySelector('.app-card-avatar-wrap .app-card-avatar')).not.toBeNull();
  expect(container.querySelector('.app-card-cover-wrap .app-card-cover')).not.toBeNull();
});
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL — `.app-card--blog`, `.app-card-avatar-wrap` do not exist yet.

- [ ] **Step 3: Implement the minimal JSX change**

In `app-card.tsx`:

```tsx
const ACCENT_KEYS = ['blog', 'store'] as const;
const accentKey = ACCENT_KEYS.find(key => key === card.serviceKey?.toLowerCase());
const accentClass = accentKey ? ` app-card--${accentKey}` : '';
const articleClass = `app-card${accentClass}`;
```

Use `className={articleClass}` on `<article>`. Wrap the existing `<img className="app-card-avatar" …>` in `<span className="app-card-avatar-wrap">…</span>`; do not change its `src` fallback, `alt=""`, or class name. Leave the cover markup untouched.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS (all gateway webapp tests, including existing link/fallback/slot/tag tests).

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx
git commit -m "feat(gateway): add service accent hooks to catalog card"
```

---

### Task 2: Editorial surface styling

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss:3-174` (surface, identity, type scale, tags, cover, footer polish)
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx` (regression suite only; no new tests needed for CSS values)

**Interfaces:**
- Consumes: `.app-card--blog`, `.app-card--store`, `.app-card-avatar-wrap` from Task 1; existing `.app-card-avatar`, `.app-card-title`, `.app-card-tag`, `.app-card-cover`, `.engagement-footer` and `data-cy="appCard-upvoteCount"` / `data-cy="appCard-impressionCount"` hooks.
- Produces: a restyled `.app-card` whose accent is `--app-card-accent`; no new class names required by other tasks.

- [ ] **Step 1: Add the accent tokens and surface polish in `app-card.scss`**

Define `--app-card-accent` on `.app-card` with fallback `var(--bs-info)`, override it in `.app-card--blog` with `var(--bs-primary)` and in `.app-card--store` with `var(--bs-success)`. Set card `border-radius: 1rem`, keep the existing 1px `var(--bs-border-color)` border, keep hover/focus border and add `box-shadow: var(--bs-box-shadow)`, `transform: translateY(-1px)`, and include `transform` in the existing transition.

- [ ] **Step 2: Add the offset accent disc and editorial type scale**

Give `.app-card-avatar-wrap` `position: relative`, `display: inline-flex`, `flex: 0 0 auto`; its `::after` is a 2rem circle at `top: 0.25rem; right: -0.4rem`, `background: var(--app-card-accent)`, `opacity: 0.35`, `border-radius: 50%`. Give `.app-card-avatar` `position: relative; z-index: 1` so it sits above the disc. Change `.app-card-title` to `font-size: 1.25rem`, `font-weight: 700`, `line-height: 1.12`, `letter-spacing: -0.01em`; keep the 2-line clamp. Raise `.app-card-title-band` `min-height` to `3.75rem`.

- [ ] **Step 3: Restyle tags and cover**

Change `.app-card-tag` to outlined pills: `border: 1px solid var(--bs-border-color)`, `border-radius: var(--bs-border-radius-pill)`, transparent background, `padding: 0.125rem 0.625rem`; keep `.75rem` text and the `#` prefix supplied by JSX. Change `.app-card-cover-wrap` to `margin-top: auto; position: relative; padding: 0 0.75rem 0.75rem`; give `.app-card-cover` `border-radius: 0.75rem` and `border: 1px solid var(--bs-border-color)`. Add `.app-card-cover-wrap::after` with `inset: 0 0.75rem 0.75rem`, the same radius, `pointer-events: none`, `background: linear-gradient(to top, var(--bs-body-bg), transparent 40%)`, `opacity: 0.35`.

- [ ] **Step 4: Polish footer counts**

In `.app-card-footer` add `font-variant-numeric: tabular-nums`; style only the count spans `[data-cy='appCard-upvoteCount']` and `[data-cy='appCard-impressionCount']` with `color: var(--bs-emphasis-color)` and `font-weight: 600`, leaving button labels, aria and interactions untouched.

- [ ] **Step 5: Verify formatting, theme-variable rule and regression suite**

Run: `npx prettier --check gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`
Expected: all files pass formatting.

Inspect the diff: every color value added resolves to `var(--bs-…)` or `var(--app-card-accent)`; no literal hex/rgb values.

Run: `npm run webapp:test --workspace gateway`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.scss
git commit -m "feat(gateway): restyle catalog card surface and typography"
```
