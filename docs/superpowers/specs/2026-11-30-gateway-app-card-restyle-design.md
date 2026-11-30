# Gateway service-catalog card restyle — short design

## Intent

The catalog tile looks functional but bland: tiny square tag chips, a generic avatar, a flat plain cover and weak type hierarchy make the two demo cards look interchangeable. Restyle it to read like the dail.dev inspiration — editorial title, nested radii, per-service identity, poster-like cover, restrained hairline footer — without changing what the card does.

## Goals

- Noticeably more stylish and visually distinctive while preserving all current behavior, data and accessibility.
- Work in both light and dark `data-bs-theme` modes.

## Non-goals

- No entity/CRUD changes, no JDL edits, no regeneration, no backend or Liquibase changes.
- No new fields on `IAppCard`; no new i18n strings (reuse existing keys and data values).
- No changes to bookmark, module-federation menu, engagement interactions, routing, or the widget grid.

## Anti-goals

- A fixed near-black, hardcoded palette copied literally from the inspiration (breaks theme support).
- Large transforms, glows or shadows that fight the quiet, precise aesthetic.

## Constraints

- `app-card.scss` uses only Bootstrap CSS variables for colors (R28); keep it that way.
- Every UI string stays behind an i18n key; `data-cy` hooks and existing href/target/rel behavior stay intact.
- Vitest (`npm run webapp:test --workspace gateway`) and Prettier must stay clean.

## Approaches

1. **Theme-adaptive editorial restyle (chosen).** Keep Bootstrap variables and both themes; change the card's own markup/SCSS only. Gets the inspiration's structure and rhythm, accepts that the page canvas cannot become near-black.
2. **Fixed dark card (rejected).** Hardcode a near-black surface and accent palette to match dail.dev pixel-for-pixel; higher fidelity but violates R28 and the repo's theme-toggle work.

## Design

Scope: `gateway/src/main/webapp/app/modules/landing/app-card.tsx` and `app-card.scss` only.

- **Surface:** larger card radius, slightly stronger border on hover/focus, `--bs-box-shadow` on hover, and a restrained 1px lift. Keep the existing 1px border and theme variables.
- **Identity:** wrap the avatar so a small offset accent disc peeks out behind it. Derive the accent from a sanitized `serviceKey` class (`blog`, `store`, fallback) mapped to existing Bootstrap semantic color variables; no new data or hardcoded colors.
- **Title:** raise to roughly 1.25rem / 700, line-height ~1.12, slight negative tracking; keep the two-line clamp and aligned title band.
- **Tags:** outlined full-pill chips with `var(--bs-border-color)`, more horizontal padding and a slightly larger gap; keep the `#` prefix and `No tags` fallback.
- **Meta:** keep the dot-separated row and existing i18n keys; refine spacing and text color only.
- **Cover:** inset it inside the card with a smaller nested radius and a thin border; add a subtle theme-variable scrim so it reads as a framed banner rather than a raw image. Keep `coverImageUrl` and the default SVG fallback.
- **Footer:** keep the hairline separator and every interaction; add tabular numerals and clearer emphasis for the primary count using stable `data-cy` hooks, without changing labels or controls.
- **Alignment:** keep the single left rail at the current padding; increase breathing room between blocks where the design needs it.

## Left to the implementer

Plan the concrete CSS values and minimal JSX changes, add or adjust any focused unit assertions that protect the accent class, avatar wrapper and cover framing, then run the gateway webapp tests and Prettier check. No new design decisions outside the constraints above.
