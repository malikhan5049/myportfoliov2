# Site Footer — Single Row Recast — Design

**Date:** 2026-12-12
**Status:** Draft for approval
**Scope:** `gateway/src/main/webapp/app/shared/layout/footer/` only
**Supersedes (layout only):** `2026-12-11-site-footer-design.md` — its intent,
generated nav, i18n namespace and token decisions still stand.

## Intent

The current footer reads as two strips: the brand + nav row, then a
`border-top`-separated legal band holding `© <year> Muhammad Ali Khan` and
`All rights reserved`. The owner wants one row, and it should look considered
rather than squeezed.

## Goals

- One visual row on desktop: brand block on the left, service nav then the legal
  line on the right, separated from the nav by a vertical hairline.
- No horizontal rule inside the footer; the footer's existing `border-top` stays
  the only separation from the page.
- Vertical rhythm: nothing hangs off a baseline — the nav and legal sit centred
  against the two-line brand block at `lg` and up.
- No new copy and no new i18n keys; all strings keep coming from
  `gatewayApp.footer.*` and `global.*`.
- Nav still generated from `MICROSERVICE_ROUTES`, so adding a service needs no
  footer edit.
- Correct below `lg`: brand, nav and legal stack left-aligned with no rules.
- Existing `footer.spec.tsx` keeps passing; no test architecture change.

## Non-goals

- Child-app (`blog`, `store`, `orders`, `payments`) placeholder footers.
- Copy changes: the name, tagline, `All rights reserved` and the copyright
  template stay exactly as they are.
- Header, menus, or any shared layout outside the footer component.
- Sticky/fixed footer behaviour.

## Anti-goals

- A second bordered band, or a full-width divider inside the footer.
- Fixed pixel widths, `white-space: nowrap` on the link list, or horizontal
  scrolling at any width.
- Absolute positioning to force the legal line into place.
- Hardcoded colours; only `var(--bs-*)` tokens.
- A hardcoded separator character in the component (a `·` would be copy).

## Approaches considered

1. **A — merge the legal line into the nav row behind a vertical hairline.**
   Chosen. Brand block untouched (it reads well today), the horizontal rule and
   the extra band disappear, and the hairline changes axis instead of
   disappearing, which keeps the three content groups legible.
2. **B — true single-line bar**, tagline inline after the name, ~64px tall.
   Rejected: at 1200–1400px the row crowds, so the tagline would have to be
   hidden below `xl` — the brand loses its voice line on most laptops.
3. **C — three equal zones** (brand | nav | legal) with hairlines between each.
   Rejected: busier than the current footer and the most fragile when a sixth
   service is added.

## Decisions

- **Markup.** Keep the Bootstrap `Row`/`Col` (`xs={12} lg={6}`); the second `Col`
  now holds the `<nav>` followed by the legal block, instead of the legal block
  being a sibling of the `Row`. Markup order becomes brand → nav → legal, which
  is also the reading order for screen readers and the stacking order below
  `lg`.
- **Right-hand group.** A flex container, `flex-wrap: wrap`, gap `0.5rem 1rem`
  (exact value is the builder's call), left-aligned below `lg` and
  `justify-content: flex-end` at `lg` and up.
- **Hairline.** At `min-width: 992px` only: `border-left: 1px solid
  var(--bs-border-color)` plus left padding on the legal block, and the
  separator dot below is present; below `lg` the legal block is a plain stacked
  line with no border and no dot.
- **Separator between the two legal spans** (copyright, rights): a `·`
  rendered by CSS, not markup —
  `.site-footer-rights::before { content: "·"; }` inside the same `lg` media
  query, with muted colour and a small margin. When it stacks, no dot.
- **Vertical alignment.** `.site-footer-main` centres its columns at `lg` and up
  (Bootstrap `align-items-lg-center` or the SCSS equivalent) so the nav and
  legal baseline sits against the middle of the brand block; `gy-4` keeps the
  gaps when stacked.
- **Removals.** `.site-footer-legal`'s `border-top`, `margin-top` and
  `padding-top` go, along with the `@media (min-width: 992px) { .site-footer-nav
  { justify-content: flex-end } }` rule if the new right-hand container owns the
  alignment instead.
- **Kept as-is.** Component names, class names (`site-footer-*`), `BrandIcon`,
  `aria-label`s, `lang`/i18n keys, the `year` module constant, `react-bootstrap`
  imports.
- **Tests.** `footer.spec.tsx` keeps asserting the landmark, link count
  (`MICROSERVICE_ROUTES.length + 1`), hrefs, translated labels and the current
  year. One assertion may be added confirming the legal line renders inside the
  same section as the nav; no test restructure.

## Recast after review: a thin bar

The owner reviewed the first rendering and asked for the footer to be thinner, matching a
reference strip rather than a two-line brand block. Ruling taken on their instruction:

- One line of content: the mark shrinks to `1.5rem`, and the name and tagline sit on the same
  baseline, separated by a CSS `·` at `xl` and up.
- `.site-footer` padding becomes `0.75rem 0` with `margin-top: 1.25rem`; the row gutter drops from
  `gy-4` to `gy-3`. Rendered height lands around 48px plus the border.
- Between `lg` and `xl` the tagline is hidden (`display: none`) because the name, five links and the
  legal line do not fit beside it; the name, nav and legal line all remain.
- Below `lg` the identity stacks name over tagline again, nav and legal stack under it, and the
  separator dots are absent.

## Recast after review: the service nav is removed

The owner then asked for the Home/Blog/Store/Orders/Payments links to come out of the footer: the
header rail already carries them, and without them the bar is genuinely one line.

- `<nav>`, its `<ul>` and the generated `MICROSERVICE_ROUTES` list leave `footer.tsx`; the component no
  longer imports `Translate` or `MICROSERVICE_ROUTES`. The brand and legal blocks stay.
- With nothing left to separate, the `lg` vertical hairline on the legal line and its `padding-left`
  go as well. The `·` between the copyright and `All rights reserved` stays.
- `gatewayApp.footer.nav.label` is removed from `i18n/en/global.json`; nothing references it.
- Tests: the three nav assertions are replaced by one that asserts no `<nav>` renders, and the DOM
  test now asserts the legal line sits inside `.site-footer-right`.
- Struck from the original goals: "service navigation generated from `MICROSERVICE_ROUTES`" and the
  anti-goal about link rows breaking as services are added. The header rail remains the generated nav.

## Left to the builder

- Exact spacing/gap values, and whether alignment uses Bootstrap utilities or
  SCSS.
- Whether the right-hand group is a `div` wrapper or the `Col` itself becomes
  the flex container.
- The fine typographic detail of the hairline (colour token, padding) within the
  `lg` breakpoint.
