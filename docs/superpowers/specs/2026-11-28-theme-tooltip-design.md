# Theme option tooltips — short design (2026-11-28)

## Intent & why
The three theme buttons (dark / light / system) in the Settings flyout have no
visible tooltip — only invisible `aria-label`s. Discord's reference shows the
option name on hover. Add that, in gateway, blog, and store.

## Approach (picked)
Native `title` attribute on each segmented button, reusing the existing i18n
keys `global.menu.theme.dark|light|system` that already feed the `aria-label`s.

## Alternatives considered
- **Bootstrap Tooltip component** — needs JS init and fights the flyout's
  positioning/overflow; not worth it for three short words. Rejected.
- **CSS-only custom tooltip** — themeable, but new styling to maintain across
  three apps for no functional gain. Rejected.

## Goals / non-goals
- Goal: hovering a theme segment shows its name (Dark / Light / System).
- Non-goal: custom-styled tooltips anywhere else in the rail; no new deps.

## Constraints
- i18n keys only (no hardcoded strings); FA5 icon set untouched.
- Gateway `settings-menu.tsx` is canonical; blog/store are exact copies.
- Tests: assert each theme button exposes a `title` so it can't regress.

## Left to the builder
- Test wording/placement (one assertion in the existing "renders three theme
  options" test is enough).
- Single commit on `feature/theme-toggle`; user's uncommitted WIP (themed
  loading screen files) must not be staged.
