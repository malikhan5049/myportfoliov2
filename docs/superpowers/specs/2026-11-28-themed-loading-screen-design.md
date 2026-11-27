# Themed startup loading screen — design

Date: 2026-11-28
Status: awaiting approval

## Intent and why

The startup loading screen is a white page with a pale-blue pac-man arc and three
squashed copies of the app logo used as "dots". It is unthemed, so a dark-mode user
sees a full-screen white flash before the app boots, and the spinner itself is the
generic JHipster placeholder rather than our brand.

Goal: a loading screen that (a) paints the correct background for the active theme
with no white flash, and (b) replaces the pac-man with a sleek, on-brand mark.

## Goals

- Correct background and loader colors in light **and** dark, from first paint.
- No flash of wrong theme (theme is already resolved pre-boot).
- A loader that reads as "loading" instantly and matches the brand palette.
- Identical behaviour in `gateway`, `blog`, `store`.

## Non-goals

- No changes to the theme system (`theme.tsx`, cookie, `data-bs-theme`).
- No changes to `app.scss` or Bootstrap variables.
- Not deleting `my-app-store-logo.png` — the header still uses it.
- No new i18n keys: the loader renders before any i18n runtime exists.

## Constraints found in the code

- Theme is resolved by an inline script in `<head>` (`index.html:14-35`) which sets
  `data-bs-theme="light|dark"` on `<html>` from the `portfolio-theme` cookie
  (`light|dark|system`, default `system`, falls back to `prefers-color-scheme`).
  This runs before first paint, so a CSS-only fix has zero flash.
- `loading.css` is linked at `index.html:13`, **before** Bootstrap CSS (which ships
  inside the JS bundle via `app.scss`). Anything we set on `body` can be overridden
  by Bootstrap later. Painting the loader container instead avoids the conflict
  entirely — no `!important`.
- Current page backgrounds to match: light `#fafafa` (`app.scss:5-8`),
  dark `#212529` (Bootstrap default `--bs-body-bg`, used at `app.scss:10-11`).
- `loading.css` is byte-identical in all three apps and is an independent copy,
  not a shared import — all three must be edited.
- `index.html` is byte-identical in all three apps.

## Approaches considered

1. **Rotating gradient ring around the brand mark** (chosen). A conic-gradient arc
   masked into a thin ring, spinning around a vector brand mark. Recolors from CSS,
   crisp at any DPI, no image variants needed, instantly reads as loading.
2. **Pulsing logo tile with a progress bar.** Calmer, but a determinate-looking bar
   on an indeterminate wait is misleading, and a bare pulse reads as "idle".
3. **SVG stroke-draw of the document glyph.** Elegant, but it looks like an
   illustration animating, not a loader; less obvious that the app is starting.

Chosen: 1, for clarity of intent plus zero-cost theming.

## The design

### Markup (`index.html`, replacing the `.lds-pacman` block)

```html
<div class="app-loading" role="status" aria-label="Loading">
  <div class="app-loading__ring">
    <svg class="app-loading__mark" viewBox="0 0 48 48" aria-hidden="true" focusable="false">
      <!-- rounded-square tile, gradient #312e81 -> #7c3aed -->
      <!-- lavender back card (#a78bfa @ 55%) -->
      <!-- white front card (#f8fafc) + avatar dot + 3 text lines -->
    </svg>
  </div>
</div>
```

- The mark is **inline SVG**, not a file: no extra request, no risk of a missing
  image, and it stays crisp. It is a vector redraw of `my-app-store-logo.png`
  (purple rounded square, lavender card behind, white card with avatar dot and
  three text lines) so the loader and the header logo are visibly the same brand.
- `role="status"` + `aria-label` gives assistive tech a live region without adding
  visible text that would need i18n. The label is hardcoded, matching the existing
  hardcoded `#app-error` strings in `index.html` — a deliberate, documented
  deviation from the "no hardcoded UI strings" rule, because no i18n runtime
  exists before React boots.

### Styling (`loading.css`, full rewrite)

- `.app-loading`: `position: fixed; inset: 0;` flex-centered, with
  `background: #fafafa` (light) / `#212529` (dark). Fixed-positioning on the loader
  container is what beats Bootstrap's later `body` rule.
- `.app-loading__ring`: 88px, `border-radius: 50%`, `conic-gradient(from 0deg,
  transparent, #7c3aed)` masked to a 3px ring with
  `mask: radial-gradient(farthest-side, transparent calc(100% - 3px), #000 0)`.
  `animation: app-loading-spin .9s linear infinite`.
- `.app-loading__mark`: 52px, centered inside the ring, gentle
  `app-loading-pulse 2.4s ease-in-out infinite` (scale 1 → 1.04).
- Dark theme (`html[data-bs-theme='dark']`): background `#212529`, ring gradient
  ends at `#a78bfa` (violet-400) so it stays legible on dark; the mark's gradient
  lightens its start to `#4338ca`.
- `@media (prefers-reduced-motion: reduce)`: no rotation, no pulse; the ring renders
  as a static 3px violet arc at 60% opacity.
- All pac-man rules and keyframes are removed.

### `theme-color` meta sync (`index.html` inline script)

`<meta name="theme-color" content="#000000">` is currently static. After the theme
is resolved, set it to `#212529` or `#fafafa` so browser chrome matches the loader.

## Files touched

| File | Change |
| --- | --- |
| `{gateway,blog,store}/src/main/webapp/index.html` | replace loader markup; sync `theme-color` |
| `{gateway,blog,store}/src/main/webapp/content/css/loading.css` | full rewrite |

No new files, no deleted assets.

## How it gets verified

- `npm run prettier:check` at repo root.
- `npm run webapp:test --workspace gateway` (loader is not unit-tested; this
  confirms nothing else broke).
- Manual: `localhost:9000` in dark and in light, hard-reload each time, confirm no
  white flash and that the ring/mark read correctly; confirm `system` mode follows
  the OS setting.

## Left to the builder

Exact SVG path coordinates for the mark (match the proportions of
`my-app-store-logo.png`), and the precise easing curve of the pulse.
