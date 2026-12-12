# Landing Density Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the service catalog open dense by default — a two-band top area instead of a 230px hero-plus-toolbar stack, and a card whose cover is a short full-width strip — without losing any interactive affordance.

**Architecture:** Everything lands in `gateway/src/main/webapp/app/modules/landing/`. The existing `compact`/`comfortable` density switch is the lever: the base rules stay as they are today (comfortable), and `landing--compact` grows real overrides in `landing.scss` and `app-card.scss`. Two markup changes are unavoidable — a `div.landing-topbar` wrapper in `landing.tsx`, and a card-level hitbox anchor in `app-card.tsx` — because neither the band split nor whole-card click can be done in CSS alone.

**Tech Stack:** React 18, Bootstrap 5.3.8, react-bootstrap 2.10.10, SCSS, Vite, Vitest, react-jhipster for i18n.

**Spec:** `docs/superpowers/specs/2026-12-10-landing-density-redesign-design.md`

## Global Constraints

- **Three cards across at `xl` stays.** `WIDGET_SMALL_SPAN = 'col-12 col-md-6 col-xl-4'` (`widget-rail.ts:47`) is not touched. No four-column layout.
- **Comfortable must look exactly as it does today.** Every new rule is either `&.landing--compact …` in `landing.scss` or `.landing--compact …` in `app-card.scss`, except three deliberate overrides listed in Task 6.
- **The compact gutter rule must stay on one line** in the form `&.landing--compact .landing-grid { … }`. `landing.spec.tsx:484-490` matches `/[^\n{}]*\.landing--compact[^\n{}]*\.landing-grid[^\n{}]*\{/`, so nesting it inside a `&.landing--compact {` block makes the test fail even though the CSS is correct.
- **No new status states.** `UP` and `undefined` still render no pill (`app-card.tsx:116`).
- **i18n:** only `gateway/src/main/webapp/i18n/en/` exists. No new keys are needed; `landing.card.status.down` / `notRunning` are reused.
- **No barrel file** exists in the landing module — import siblings by direct path.
- **Density is hardcoded in four places** and all four must agree: `LandingDensity` (`landing-settings.ts:1`), `isDensity` (`settings-drawer.tsx:20`), `DEFAULT_LANDING_SETTINGS` (`landing-settings.ts:22`), radio list (`settings-drawer.tsx:176-177`).
- **Stage only the files this plan names.** This worktree is on `fix/docker-compose-runtime` with 26 modified and 16 untracked files from unrelated work. `git add -A` would commit them.
- **Test command, from the repo root:** `npm run webapp:test --workspace gateway -- --run <path>`. Formatting: `npm run prettier:check`.

## Review Focus

The five conditions most likely to break in real use, each pinned to a test in the task that owns the code:

1. **A service with exactly three tags.** The third tag hides and the chip must read `+1` — not `+2`, not an empty chip. → Task 6.
2. **A service with fewer than three tags.** No chip at all; a `+0` or a dangling `+` is worse than no chip. → Task 6.
3. **A `NOT_RUNNING` card.** The pill must keep its amber colour while the card's chrome is grayscaled, and the whole card must be non-navigable. → Tasks 4 and 5.
4. **Clicking inside a card.** Kebab, bookmark, upvote, copy-link and the comment form must not navigate to the service. → Task 4.
5. **A non-admin user, or one with no widgets button.** `onCustomizeWidgets` is optional and "Add service" is admin-only; the action group must still render with a single child and no dangling divider. → Task 3.

---

## File Structure

| File | Responsibility | Change |
|---|---|---|
| `landing-settings.ts` | density type + default | default `'compact'` |
| `landing-settings.spec.ts` | pins the default | **new file** |
| `landing.tsx` | page composition | add `div.landing-topbar` wrapper |
| `landing-bar.tsx` | search, chips, actions | wrap the three buttons in `div.landing-bar-actions` |
| `landing.scss` | page + toolbar + grid | compact overrides for topbar, bar, title, gutter |
| `app-card.tsx` | one card | add hitbox anchor, move status pill, add `+N` chip |
| `app-card.scss` | card | compact overrides, hitbox + z-index, grayscale split |
| `app-card.spec.tsx` | card behaviour | rewrite the pill-position test, add hitbox + tag chip tests |
| `app-card.density.spec.ts` | card compact CSS | **new file** |
| `landing.spec.tsx` | page behaviour | topbar assertions, compact gutter assertions, default-density fix |
| `settings-drawer.spec.tsx` | drawer behaviour | pin comfortable explicitly |

---

### Task 1: Flip the default density to compact

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/landing-settings.ts:22`
- Create: `gateway/src/main/webapp/app/modules/landing/landing-settings.spec.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/settings-drawer.spec.tsx:141-156`, `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx:313-327`

**Interfaces:**
- Consumes: nothing.
- Produces: `DEFAULT_LANDING_SETTINGS.density === 'compact'`. Later tasks rely on compact being the state a fresh page renders in.

- [ ] **Step 1: Write the failing test**

Create `landing-settings.spec.ts`:

```ts
import { DEFAULT_LANDING_SETTINGS } from './landing-settings';

describe('landing settings defaults', () => {
  it('opens the catalog in compact density', () => {
    expect(DEFAULT_LANDING_SETTINGS.density).toBe('compact');
  });
});
```

- [ ] **Step 2: Run it and watch it fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing-settings.spec.ts`
Expected: FAIL — `expected 'comfortable' to be 'compact'`.

- [ ] **Step 3: Change the default**

In `landing-settings.ts:22`, `density: 'comfortable'` → `density: 'compact'`. Leave the `LandingDensity` union and `isDensity` alone; both values stay valid.

- [ ] **Step 4: Fix `settings-drawer.spec.tsx` so it no longer depends on the default**

The test at `:141-156` renders `<Harness onCancel={onCancel} />` with no settings, so it now starts on Compact and its assertions at `:153-154` invert. Pass an explicit comfortable setting so the test pins the behaviour it is named for (Cancel restores the previous values), not the default:

```tsx
render(<Harness onCancel={onCancel} settings={{ ...DEFAULT_LANDING_SETTINGS, density: 'comfortable' }} />);
```

Check the `Harness` prop name at `settings-drawer.spec.tsx:40-70` before applying; if it is not `settings`, use the name it declares.

- [ ] **Step 5: Fix `landing.spec.tsx:313-327`**

The test clicks `landingSettingsDensity-compact`, which is now a no-op because compact is already selected. Change that one selector at `:321` to `landingSettingsDensity-comfortable` so the test still exercises a density change while saving.

- [ ] **Step 6: Run the three affected specs**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing-settings.spec.ts src/main/webapp/app/modules/landing/settings-drawer.spec.tsx src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/landing-settings.ts gateway/src/main/webapp/app/modules/landing/landing-settings.spec.ts gateway/src/main/webapp/app/modules/landing/settings-drawer.spec.tsx gateway/src/main/webapp/app/modules/landing/landing.spec.tsx
git commit -m "feat(landing): open the catalog in compact density by default"
```

---

### Task 2: Split the top area into two bands

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.tsx:234-251`
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.scss:1-25, 122-130`
- Test: `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx`

**Interfaces:**
- Consumes: nothing.
- Produces: `div.landing-topbar` wrapping `.landing-header` and `[data-cy="landingBar"]`. Task 3's action wrapper sits inside the bar, so it inherits this.

- [ ] **Step 1: Write the failing tests**

Append inside the existing top-level `describe` in `landing.spec.tsx`:

```tsx
it('wraps the title and the filter bar in one topbar element', () => {
  const { container } = renderLanding();
  const topbar = container.querySelector('.landing-topbar');

  expect(topbar).not.toBeNull();
  expect(topbar!.querySelector('.landing-header')).not.toBeNull();
  expect(topbar!.querySelector('[data-cy="landingBar"]')).not.toBeNull();
});

it('sets the compact gutter to 1rem on both axes and drops the old 0.5rem', () => {
  expect(landingStyles).toMatch(/\.landing--compact[^\n{}]*\.landing-grid[^\n{}]*\{[^}]*--bs-gutter-x:\s*1rem;[^}]*--bs-gutter-y:\s*1rem;/);
  expect(landingStyles).not.toMatch(/--bs-gutter-y:\s*0\.5rem/);
});
```

`landingStyles` already exists at `landing.spec.tsx:472-478`.

- [ ] **Step 2: Run them and watch them fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: FAIL — `.landing-topbar` is null, and the gutter assertion fails against `--bs-gutter-y: 0.5rem`.

- [ ] **Step 3: Add the wrapper in `landing.tsx`**

Wrap lines `235-251` (the `<header className="landing-header">` block and the `<LandingBar … />` element) in `<div className="landing-topbar">`. Indentation only; no prop changes.

- [ ] **Step 4: Add the compact rules to `landing.scss`**

Replace the existing compact gutter block at `:128-130` with the full compact group. Keep the first rule on a single line — the spec test matches that shape.

```scss
  &.landing--compact .landing-grid {
    --bs-gutter-x: 1rem;
    --bs-gutter-y: 1rem;
  }

  &.landing--compact {
    padding-top: 1.25rem;
  }

  &.landing--compact .landing-topbar {
    display: flex;
    flex-direction: column;
    gap: 1rem;
    margin-bottom: 1rem;
    // Reserves the top-right corner for the shell's DEVELOPMENT ribbon, which would otherwise
    // sit on the toolbar once the hero shrinks. Measure the ribbon before trusting 4.5rem.
    padding-right: 4.5rem;
  }

  // The topbar's gap replaces these margins; leaving them compounds the spacing to 2.5rem.
  &.landing--compact .landing-header,
  &.landing--compact .landing-bar {
    margin-bottom: 0;
  }

  &.landing--compact .landing-title {
    font-size: clamp(1.5rem, 1.2rem + 0.9vw, 1.75rem);
  }

  &.landing--compact .landing-subtitle {
    font-size: 0.9375rem;
  }
```

- [ ] **Step 5: Run the spec again**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: PASS, including the pre-existing `scopes the compact gutter rule …` test at `:484`.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/landing.tsx gateway/src/main/webapp/app/modules/landing/landing.scss gateway/src/main/webapp/app/modules/landing/landing.spec.tsx
git commit -m "feat(landing): split the catalog top area into title and toolbar bands"
```

---

### Task 3: Group the toolbar actions behind a divider

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/landing-bar.tsx:69-102`
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.scss:41-54, 75-82, 113-120`
- Test: `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx`

**Interfaces:**
- Consumes: `div.landing-topbar` from Task 2.
- Produces: `div.landing-bar-actions` containing the widgets button (optional), the settings button (always) and the add-service button (admin only).

- [ ] **Step 1: Write the failing tests**

```tsx
it('groups the toolbar actions in their own element', () => {
  const { container } = renderLanding();
  const actions = container.querySelector('.landing-bar-actions');

  expect(actions).not.toBeNull();
  expect(actions!.querySelector('[data-cy="landingSettings"]')).not.toBeNull();
});

it('renders the action group even when the widgets button is absent', () => {
  // renderLanding() drives a non-admin session in the default fixture; assert the group exists
  // with at least the settings button rather than dangling.
  const { container } = renderLanding();
  const actions = container.querySelector('.landing-bar-actions')!;

  expect(actions.children.length).toBeGreaterThan(0);
  expect(container.querySelector('[data-cy="landingAddService"]')).toBeNull();
});
```

Check how `renderLanding()` seeds the admin flag before relying on the second assertion; if the default fixture is admin, render a non-admin variant the same way the existing specs do.

- [ ] **Step 2: Run them and watch them fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: FAIL — `.landing-bar-actions` is null.

- [ ] **Step 3: Wrap the buttons in `landing-bar.tsx`**

Wrap lines `69-102` in `<div className="landing-bar-actions">`. The conditional widgets button and the admin-only add button stay conditional *inside* the wrapper, so the divider never dangles.

- [ ] **Step 4: Add the compact toolbar sizing to `landing.scss`**

```scss
  &.landing--compact .landing-bar {
    padding: 0.625rem;
    border-radius: 1rem;
    box-shadow: none;
  }

  &.landing--compact .landing-bar-search .form-control,
  &.landing--compact .landing-bar-add,
  &.landing--compact .landing-bar-widgets,
  &.landing--compact .landing-bar-settings {
    // The bar aligns on flex-end, so the tallest child sets the band height: the buttons must
    // shrink with the search field or the saving is lost.
    height: 2.5rem;
  }

  &.landing--compact .landing-chip {
    padding: 0.3rem 0.7rem;
  }

  &.landing--compact .landing-bar-actions {
    display: flex;
    align-items: center;
    gap: 0.5rem;
    margin-left: auto;
    padding-left: 0.75rem;
    border-left: 1px solid var(--app-outline);
  }
```

The base `.landing-bar-actions` needs no rule in comfortable — the buttons already sit on the bar's own flex row.

- [ ] **Step 5: Run the spec again**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/landing-bar.tsx gateway/src/main/webapp/app/modules/landing/landing.scss gateway/src/main/webapp/app/modules/landing/landing.spec.tsx
git commit -m "feat(landing): group toolbar actions behind a divider in compact"
```

---

### Task 4: Make the whole card clickable

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx:92-113`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss:78-83, 131-136, 192-200, 280-293`
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`

**Interfaces:**
- Consumes: `linkProps` (`app-card.tsx:90`).
- Produces: `a.app-card-hitbox[data-cy="appCardHitbox"]` as the first child of `<article>`; `.app-card-actions` and `.app-card-footer` raised above it.

**Do not use `.stretched-link`.** `.app-card-title` sets `overflow: hidden` for `-webkit-line-clamp` (`app-card.scss:202-212`), which clips a child's `::after` to the title box.

- [ ] **Step 1: Write the failing tests**

```tsx
it('renders a card-level hitbox that mirrors the title link', () => {
  const { container } = render(<AppCard card={baseCard} />);
  const hitbox = container.querySelector('[data-cy="appCardHitbox"]') as HTMLAnchorElement;
  const titleLink = container.querySelector('.app-card-title-link') as HTMLAnchorElement;

  expect(hitbox).not.toBeNull();
  expect(hitbox.getAttribute('href')).toBe(titleLink.getAttribute('href'));
  expect(hitbox.getAttribute('tabindex')).toBe('-1');
  expect(hitbox.getAttribute('aria-hidden')).toBe('true');
});

it('makes the hitbox inert on a not-running card', () => {
  const { container } = render(<AppCard card={baseCard} serviceStatus="NOT_RUNNING" />);
  const hitbox = container.querySelector('[data-cy="appCardHitbox"]') as HTMLAnchorElement;

  expect(hitbox.hasAttribute('href')).toBe(false);
  expect(hitbox.getAttribute('aria-disabled')).toBe('true');
});

it('keeps the engagement footer above the hitbox', () => {
  const { container } = render(<AppCard card={baseCard} footer={<button type="button">Upvote</button>} />);

  expect(container.querySelector('.app-card-footer')).not.toBeNull();
  expect(cardStyles).toMatch(/\.app-card-footer[^{]*\{[^}]*z-index:\s*2/);
});
```

`cardStyles` is a new read of `app-card.scss` modelled on `landing.spec.tsx:470-478`; add the same `candidates`/`existsSync`/`readFileSync` block at the top of `app-card.spec.tsx`, outside the `describe`.

- [ ] **Step 2: Run them and watch them fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx`
Expected: FAIL — no `[data-cy="appCardHitbox"]`, and no `z-index` on `.app-card-footer`.

- [ ] **Step 3: Add the hitbox and raise the controls**

In `app-card.tsx`, as the first child of `<article>` at `:93`, before `<header>`:

```tsx
<a className="app-card-hitbox" {...linkProps} tabIndex={-1} aria-hidden="true" data-cy="appCardHitbox" />
```

In `app-card.scss`, append:

```scss
// The card's click target. It sits at card level rather than on the title link because
// `.app-card-title` clips overflow for its line clamp, which would clip a stretched-link overlay.
.app-card-hitbox {
  position: absolute;
  inset: 0;
  z-index: 1;
  border-radius: inherit;
}

// The hitbox makes the card a link, so the card has to look like one.
.app-card {
  cursor: pointer;
}

// Anything interactive must sit above the hitbox, or a click lands on the card instead.
.app-card-actions,
.app-card-footer {
  position: relative;
  z-index: 2;
}

.app-card-title {
  // Raise the title link so its own hit area still navigates directly.
  position: relative;
  z-index: 2;
}
```

The cover stays below the hitbox deliberately, so clicking the thumbnail opens the card.

- [ ] **Step 4: Run the spec again**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx`
Expected: PASS, and the pre-existing `:265` / `:275-278` assertions still pass because the hitbox carries the same `linkProps`.

- [ ] **Step 5: Check customize mode is not hijacked**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/landing.spec.tsx`
Expected: PASS. `CardSlot.pick` already calls `preventDefault()` and `stopPropagation()` on `onClickCapture` (`app-card-grid.tsx:125-129`), which runs before any anchor.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx
git commit -m "feat(landing): make the whole card a click target"
```

---

### Task 5: Move the status pill into the header

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx:94-131`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss:518-529`
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx:281-295`

**Interfaces:**
- Consumes: nothing.
- Produces: the pill stays `[data-cy="appCard-status"]` with `.app-card-status--down` / `--not-running`, now inside `.app-card-header` directly after `[data-cy="appCard-sourceBadge"]`.

- [ ] **Step 1: Rewrite the failing test**

Replace `app-card.spec.tsx:281-295` entirely:

```tsx
it('renders the not-running pill in the header, directly after the source badge', () => {
  const { container } = render(<AppCard card={baseCard} serviceStatus="NOT_RUNNING" />);
  const header = container.querySelector('.app-card-header')!;
  const pill = header.querySelector('[data-cy="appCard-status"]')!;
  const badge = header.querySelector('[data-cy="appCard-sourceBadge"]')!;

  expect(pill).not.toBeNull();
  expect(badge.nextElementSibling).toBe(pill);
  expect(container.querySelector('.app-card-title-band')!.contains(pill)).toBe(false);
});
```

- [ ] **Step 2: Run it and watch it fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx`
Expected: FAIL — the pill is inside the title band, not the header.

- [ ] **Step 3: Move the pill**

Cut the block at `app-card.tsx:116-125` out of `.app-card-title-band` and paste it into `<header className="app-card-header">` at `:104`, between the closing `</span>` of the source badge and `<div className="app-card-actions">`. The `<h3>` stays alone in the title band.

- [ ] **Step 4: Split the grayscale rule so the pill keeps its colour**

`.app-card--not-running` currently grayscales `.app-card-header` wholesale (`app-card.scss:524-529`), and a child cannot escape a parent's `filter`. Replace that selector list:

```scss
// Status is carried by the pill's text, so it must stay fully opaque (WCAG AA). Grayscale applies
// to the chrome *inside* the header rather than the header itself, because the pill now lives there
// and a child cannot undo a parent's filter.
.app-card--not-running .app-card-avatar-wrap,
.app-card--not-running .app-card-source-badge,
.app-card--not-running .app-card-actions,
.app-card--not-running .app-card-tags-block,
.app-card--not-running .app-card-meta,
.app-card--not-running .app-card-cover-wrap {
  filter: grayscale(1);
}
```

- [ ] **Step 5: Run the card spec**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx`
Expected: PASS, including the unchanged colour and text assertions at `:258-279`.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx
git commit -m "feat(landing): show service status in the card header"
```

---

### Task 6: Compact card density and the tag overflow chip

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx:133-145`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss` (append)
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`, `gateway/src/main/webapp/app/modules/landing/app-card.density.spec.ts` (**new**)

**Interfaces:**
- Consumes: `.landing--compact` is an ancestor of every card, stamped by `landing.tsx:234`.
- Produces: `li.app-card-tag--more[data-cy="appCardTagOverflow"]`, invisible in comfortable.

- [ ] **Step 1: Write the failing tests**

In `app-card.spec.tsx`:

```tsx
it('renders a +N overflow chip only when there are more than two tags', () => {
  const two = render(<AppCard card={{ ...baseCard, tags: 'alpha, beta' }} />);
  expect(two.container.querySelector('[data-cy="appCardTagOverflow"]')).toBeNull();

  const four = render(<AppCard card={{ ...baseCard, tags: 'alpha, beta, gamma, delta' }} />);
  expect(four.container.querySelector('[data-cy="appCardTagOverflow"]')?.textContent).toBe('+2');
});
```

In the new `app-card.density.spec.ts`, reading `app-card.scss` the same way `landing.spec.tsx:470-478` reads `landing.scss`:

```ts
it('hides the meta line and fixes the cover height in compact', () => {
  expect(scss).toMatch(/\.landing--compact \.app-card-meta\s*\{[^}]*display:\s*none/);
  expect(scss).toMatch(/\.landing--compact \.app-card-cover\s*\{[^}]*height:\s*4\.75rem/);
});

it('collapses the third tag onward and reveals the overflow chip in compact', () => {
  expect(scss).toMatch(/\.landing--compact \.app-card-tags \.app-card-tag:nth-child\(n \+ 3\)\s*\{[^}]*display:\s*none/);
  expect(scss).toMatch(/\.landing--compact \.app-card-tag--more\s*\{[^}]*display:\s*inline-flex/);
});
```

- [ ] **Step 2: Run them and watch them fail**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx src/main/webapp/app/modules/landing/app-card.density.spec.ts`
Expected: FAIL — no overflow chip, no compact card rules.

- [ ] **Step 3: Render the chip**

In `app-card.tsx`, inside `<ul className="app-card-tags">` after the `tags.map(…)` block (`:136-140`):

```tsx
{tags.length > 2 ? (
  <li className="app-card-tag app-card-tag--more" data-cy="appCardTagOverflow">
    +{tags.length - 2}
  </li>
) : null}
```

- [ ] **Step 4: Add the compact card rules**

Append to `app-card.scss`:

```scss
// The overflow chip is a compact-only affordance; comfortable already shows every tag.
.app-card-tag--more {
  display: none;
}

.landing--compact .app-card-header {
  padding: 0.875rem 0.875rem 0.375rem;
}

.landing--compact .app-card-avatar {
  width: 2rem;
  height: 2rem;
}

.landing--compact .app-card-title-band {
  min-height: 2.75rem;
  padding: 0.25rem 0.875rem 0.5rem;
}

.landing--compact .app-card-title {
  font-size: 1.25rem;
}

.landing--compact .app-card-tags-block {
  padding: 0 0.875rem 0.5rem;
}

.landing--compact .app-card-tags .app-card-tag:nth-child(n + 3) {
  display: none;
}

.landing--compact .app-card-tag--more {
  display: inline-flex;
}

.landing--compact .app-card-meta {
  // Leisure information: the added date and setup time do not drive a daily decision.
  display: none;
}

.landing--compact .app-card-open {
  // The card itself is the affordance once the hitbox exists; bookmark and kebab remain.
  display: none;
}

.landing--compact .app-card-cover-wrap {
  padding: 0 0.625rem 0.625rem;
}

.landing--compact .app-card-cover {
  // A fixed strip, not an aspect ratio: at three-across a 3:1 cover is ~195px tall, which is the
  // thing this redesign exists to remove.
  height: 4.75rem;
  aspect-ratio: auto;
}

.landing--compact .app-card-footer {
  padding: 0.5rem 0.625rem 0.625rem;
}
```

Verify the existing `.app-card-cover` rule actually declares `aspect-ratio: 16 / 9` before adding the `aspect-ratio: auto` override; if it does not, drop that one line.

- [ ] **Step 5: Run both specs**

Run: `npm run webapp:test --workspace gateway -- --run src/main/webapp/app/modules/landing/app-card.spec.tsx src/main/webapp/app/modules/landing/app-card.density.spec.ts`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx gateway/src/main/webapp/app/modules/landing/app-card.density.spec.ts
git commit -m "feat(landing): size cards for the compact density"
```

---

### Task 7: Whole-branch verification

**Files:** none modified.

- [ ] **Step 1: Run the whole gateway frontend suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS. If a spec fails that this plan did not name, read it before changing it — a generated-entity test failure is fixed by correcting the test data, never the test architecture.

- [ ] **Step 2: Check formatting**

Run: `npm run prettier:check`
Expected: no files reported. Fix with `npm run prettier:format` if the SCSS/TSX blocks above trip the formatter, then re-run.

- [ ] **Step 3: Run the gateway build**

Run: `npm run build --workspace gateway`
Expected: SUCCESS. This is the only check that compiles the new SCSS through Vite.

- [ ] **Step 4: Manual pass in the running app**

Run: `npm run watch` from the repo root, open the catalog at 1920 and at 1280.

Confirm, in both densities:
- Compact opens by default in a fresh browser profile; Display settings → Comfortable restores today's layout exactly.
- Three bands do not crowd: title, toolbar, grid.
- The DEVELOPMENT ribbon does not overlap "+ Add service". Adjust the `4.5rem` gutter in `landing.scss` to the measured value if it does.
- The kebab opens without navigating; bookmark, upvote, copy-link and the comment form all work without navigating; clicking the cover or empty card space navigates.
- Customize mode still picks a slot on click instead of navigating.
- A `not running` card shows a coloured pill in the header while its avatar, badge, actions, tags and cover are grey.
- A service with 3+ tags shows two tags and `+N`; a service with 2 tags shows no chip.

- [ ] **Step 5: Report the manual results**

State what was actually observed for each bullet, including any value that had to be adjusted.
