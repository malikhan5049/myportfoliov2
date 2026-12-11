# Site Footer — Single Row Recast Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Recast the gateway footer from two strips (brand + nav row, then a bordered legal band) into one row: brand on the left, service nav then legal on the right behind a vertical hairline, stacking cleanly below `lg`.

**Architecture:** The legal block moves out of its sibling-of-`Row` position into the second `Col`, inside a `.site-footer-right` flex group that holds `<nav>` then the legal block. Markup order becomes brand → nav → legal, which is also the stacking and screen-reader order. A single `@media (min-width: 992px)` block adds the hairline, the left padding and the CSS-only `·` separator; the old horizontal-band rules and the nav's own `justify-content: flex-end` media rule are deleted.

**Tech Stack:** React 19, react-bootstrap (`Row`/`Col`), react-router, react-jhipster (`Translate`/`translate`), SCSS imported by the component, Vitest + Testing Library (happy-dom).

**Spec:** `docs/superpowers/specs/2026-12-12-site-footer-single-row-design.md`

## Global Constraints

- Scope is `gateway/src/main/webapp/app/shared/layout/footer/` only (component, SCSS, spec). Do not touch `blog/`, `store/`, `orders/`, `payments/`, the header, or `i18n/en/global.json`.
- No copy changes and no new i18n keys: the name, tagline, `All rights reserved` and the `© {{ year }} Muhammad Ali Khan` template stay exactly as rendered today.
- Breakpoint is exactly `992px` (Bootstrap `lg`). Only there: `border-left: 1px solid var(--bs-border-color)` plus left padding on the legal block, and the `·` separator.
- Separator is CSS only: `.site-footer-rights::before { content: "·"; }` inside the `lg` query, with a small margin. No literal `·` in the component.
- Group gap `0.5rem 1rem`; `flex-wrap: wrap`; left-aligned below `lg`, `justify-content: flex-end` at `lg` and up.
- Colours only through `var(--bs-*)` tokens — no hex, no `rgb()`, no named colours. No `white-space: nowrap`, no absolute positioning, no fixed pixel widths.
- Keep class names (`site-footer-*`), `BrandIcon`, the `aria-label`s, the module-level `year` constant and the nav generated from `MICROSERVICE_ROUTES`.
- `footer.spec.tsx` keeps its seven existing tests unchanged; exactly one assertion test is added (legal line renders in the same column as the nav).

## Review Focus

- **At the 992px boundary** the vertical hairline must appear once, on the legal block only, and never stack with the row gutter into a double line. Pinned to Task 2 Steps 1 and 4 (checkpoints 991px and 992px); enforced by putting every new rule inside the one `min-width: 992px` block.
- **When stacked below `lg`** the `·` must vanish and no vertical border may render, or the legal line reads as a bulleted stub. Pinned to Task 2 Step 4 (767px and 991px checkpoints) and by keeping `content`/`border-left` inside the media query.
- **When a sixth service is added** `MICROSERVICE_ROUTES` grows and the nav must wrap inside the right-hand group without pushing the legal line off the row. Pinned to Task 1 Step 1 (href list derived from the constant) and the `.site-footer-links` `flex-wrap: wrap` retained in Task 2.
- **For a screen reader or keyboard user** the order must read brand → nav → legal, and the `·` must be decoration, not copy. Pinned to Task 1 Step 1's new assertion (legal inside the nav's column, not a `footer` child) and to the CSS-only separator rule in Task 2.
- **In dark mode** the hairline and the dot must stay legible against the surface, and no rule may freeze a light-theme grey. Pinned to Task 2 Step 4's dark-theme checkpoint and Task 3 Step 4.

---

### Task 1: Move the legal block into the nav column

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/footer/footer.tsx:29-55`
- Test: `gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx` (one test added)

**Interfaces:**
- Consumes: `Row`/`Col` from `react-bootstrap`, `translate`/`Translate`, `MICROSERVICE_ROUTES`, `BrandIcon` — all already imported; nothing new is imported.
- Produces: DOM contract used by Task 2's selectors — `footer.site-footer > .row.site-footer-main` with two `Col`s; the second `Col` contains `div.site-footer-right`, which contains `nav.site-footer-nav` and then `div.site-footer-legal` (holding `span.site-footer-copyright` and `span.site-footer-rights`). `.site-footer-legal` is no longer a direct child of `footer`.

- [ ] **Step 1: Add the failing test**

Before editing anything, record this work's baseline commit (the branch also carries unrelated commits, so a diff against `main` would not prove scope):

`git rev-parse HEAD` — keep the value as `BASE`.

In `gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx`, after the `labels the navigation landmark` test, add:

```tsx
  it('renders the legal line in the same column as the nav', () => {
    const { container } = renderFooter();
    const nav = container.querySelector('nav.site-footer-nav');
    const legal = container.querySelector('.site-footer-legal');
    expect(legal).not.toBeNull();
    expect(nav?.parentElement?.contains(legal)).toBe(true);
    expect(container.querySelector('footer > .site-footer-legal')).toBeNull();
  });
```

- [ ] **Step 2: Run the spec and confirm the new test fails**

Run from the repo root:
`npm run webapp:test --workspace gateway -- app/shared/layout/footer/footer.spec.tsx`

Expected: FAIL on the new test — `expected false to be true`, because `.site-footer-legal` is still a sibling of the `Row`. The other seven tests still pass.

- [ ] **Step 3: Restructure the second column**

In `footer.tsx`: add `align-items-lg-center` to the `Row`'s className (`"site-footer-main gy-4 align-items-lg-center"`), wrap the existing `<nav>` and the legal block in a `div.site-footer-right` inside the second `Col`, and delete the legal block that currently sits after `</Row>`. The brand block and the `<ul>` stay byte-identical.

```tsx
        <Col xs={12} lg={6}>
          <div className="site-footer-right">
            <nav className="site-footer-nav" aria-label={translate('gatewayApp.footer.nav.label')}>
              {/* existing <ul className="site-footer-links"> unchanged */}
            </nav>
            <div className="site-footer-legal">
              <span className="site-footer-copyright">{translate('gatewayApp.footer.legal.copyright', { year })}</span>
              <span className="site-footer-rights">{translate('gatewayApp.footer.legal.rights')}</span>
            </div>
          </div>
        </Col>
```

- [ ] **Step 4: Run the spec and confirm it passes**

Run: `npm run webapp:test --workspace gateway -- app/shared/layout/footer/footer.spec.tsx`
Expected: PASS, 8 tests.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/shared/layout/footer/footer.tsx gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx
git commit -m "refactor(gateway): move footer legal line into the nav column"
```

---

### Task 2: Single-row styles — flex group, hairline and dot

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/footer/footer.scss` (whole file)

**Interfaces:**
- Consumes: the `.site-footer-right` / `.site-footer-legal` / `.site-footer-rights` DOM contract from Task 1, and `.site-footer`'s existing `color: var(--bs-secondary-color)` (the dot inherits its muted colour from there).
- Produces: no JS surface. Layout contract for Task 3: one visual row at `lg`+ (nav, hairline, legal, right-aligned), stacked left-aligned below `lg` with no border and no dot.

- [ ] **Step 1: Record the current rendering (red)**

Start the dev server: `npm run start --workspace gateway`, open the landing page, and check 1200px, 992px, 991px, 767px and 320px.
Expected (fails the spec's intent): a full-width horizontal rule above the legal line at every width, no vertical hairline, no `·`, and the legal line in its own band.

- [ ] **Step 2: Rewrite the styles**

In `footer.scss`:

1. Insert after `.site-footer-tagline`:

```scss
  .site-footer-right {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: flex-start;
    gap: 0.5rem 1rem;
  }
```

2. Add `flex: 1 1 100%;` inside the existing `.site-footer-nav` rule (it already has `display: flex; justify-content: flex-start;`) so nav and legal stack as separate lines below `lg`.

3. Replace `.site-footer-legal` with — removing `justify-content: space-between`, `margin-top`, `padding-top` and `border-top`:

```scss
  .site-footer-legal {
    display: flex;
    flex-wrap: wrap;
    gap: 0.25rem 1rem;
  }
```

4. Replace the existing `@media (min-width: 992px)` block wholesale (it currently only right-aligns the nav) with:

```scss
  @media (min-width: 992px) {
    .site-footer-right {
      justify-content: flex-end;
    }

    .site-footer-nav {
      flex: 0 1 auto;
    }

    .site-footer-legal {
      padding-left: 1rem;
      border-left: 1px solid var(--bs-border-color);
    }

    .site-footer-rights::before {
      content: "·";
      margin-right: 0.35rem;
    }
  }
```

- [ ] **Step 3: Run the spec to prove the stylesheet still parses**

Run: `npm run webapp:test --workspace gateway -- app/shared/layout/footer/footer.spec.tsx`
Expected: PASS, 8 tests. A syntax error in the nested SCSS fails the import.

- [ ] **Step 4: Re-check the same checkpoints (green)**

With the dev server still running at 1200px, 992px, 991px, 767px and 320px:
- `1200px`/`992px`: brand left; nav, vertical hairline, then `© <year> Muhammad Ali Khan · All rights reserved` on the right, vertically centred against the two-line brand block.
- `991px`/`767px`/`320px`: brand, then nav, then the legal line, all left-aligned; no horizontal rule inside the footer; no hairline; no `·`; no horizontal scrollbar.
- Toggle dark mode: hairline, dot and muted text remain visible; nothing turns invisible or pure black.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/shared/layout/footer/footer.scss
git commit -m "feat(gateway): render the site footer as a single row"
```

---

### Task 3: Branch verification

**Files:**
- Verify only; no source edits expected.

**Interfaces:**
- Consumes: the component from Task 1 and the stylesheet from Task 2.
- Produces: a verified branch state ready for review.

- [ ] **Step 1: Run the gateway frontend suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS. The `test` script's `pretest` also runs `eslint .`, so lint failures surface here.

- [ ] **Step 2: Run the linter explicitly**

Run: `npm run lint --workspace gateway`
Expected: PASS, no errors or warnings.

- [ ] **Step 3: Check formatting on the changed files**

Run from the repo root:
`npx prettier --check gateway/src/main/webapp/app/shared/layout/footer/footer.tsx gateway/src/main/webapp/app/shared/layout/footer/footer.scss`

Expected: `All matched files use Prettier code style!`. If either file is listed, run `npx prettier --write` on it and repeat.

Note: the root `prettier:check` script's glob only matches repo-root and `.blueprint/` files, so it does not cover `gateway/**/*.tsx` or `.scss`; the direct invocation above is the check for this change.

- [ ] **Step 4: Confirm no i18n, copy or scope drift**

Run: `git diff --stat <BASE>...HEAD` (the baseline recorded in Task 1 Step 1 — not `main`, because this branch already carries unrelated commits)
Expected: only `footer.tsx`, `footer.scss`, `footer.spec.tsx`, this plan and the design doc changed. No `i18n/`, no other app, no new translation keys.

- [ ] **Step 5: Commit only if Step 3 rewrote files**

```bash
git add gateway/src/main/webapp/app/shared/layout/footer
git commit -m "chore(gateway): format footer styles"
```

Otherwise skip this step.
