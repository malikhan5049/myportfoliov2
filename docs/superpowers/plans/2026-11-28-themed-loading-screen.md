# Themed Startup Loading Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the unthemed JHipster pac-man startup loader with a theme-aware, on-brand loading screen in `gateway`, `blog`, and `store`.

**Architecture:** The theme is already resolved before first paint by an inline script in `index.html` that sets `data-bs-theme="light|dark"` on `<html>`. The loader is therefore pure HTML + CSS: a fixed-position container that paints its own background (so it is immune to Bootstrap's later `body` rule) and a conic-gradient ring masked into a 3px band, spinning around an inline SVG brand mark.

**Tech Stack:** Plain HTML + CSS (no build step), inline SVG, Bootstrap 5.3 `data-bs-theme` attribute, React/Vite dev server for manual verification.

**Spec:** `docs/superpowers/specs/2026-11-28-themed-loading-screen-design.md`

## Global Constraints

- `index.html` and `content/css/loading.css` must stay **byte-identical across all three apps** — they are independent copies, not a shared import.
- Page backgrounds must match the app: light `#fafafa` (`app.scss:5-8`), dark `#212529` (Bootstrap `--bs-body-bg`, used at `app.scss:10-11`).
- Brand palette: `#312e81` (indigo-900), `#4338ca` (indigo-700), `#7c3aed` (violet-600), `#8b5cf6` (violet-500), `#a78bfa` (violet-400), `#f8fafc` (slate-50).
- Do **not** add `!important` to beat Bootstrap; fixed positioning on the loader container is the mechanism.
- Do **not** modify `app/shared/theme/theme.tsx`, `app/app.scss`, or any Bootstrap variable file.
- Do **not** delete `content/images/my-app-store-logo.png` — the header still imports it.
- No new i18n keys and no visible text in the loader; it renders before any i18n runtime exists. The single `aria-label="Loading"` is a documented, deliberate exception (matches the existing hardcoded `#app-error` strings).
- No new files, no new dependencies.

## Review Focus

1. **Hard reload in dark mode** — first paint must never be white. Verify with a hard reload (cache bypass), not just a navigation.
2. **`system` theme with no cookie** — must follow the OS setting, both directions. This is the default for a new user, so it is the most common first impression.
3. **Mark clipping** — the ring uses a CSS mask; if the mark ends up inside the masked element it will be cut to the ring band. Verify the mark renders whole.
4. **Bootstrap override** — Bootstrap CSS loads *after* `loading.css`; verify the loader background survives with the computed-style inspector.
5. **Reduced motion** — with `prefers-reduced-motion: reduce`, the loader must still look like a loader (static arc), not a blank square.

---

### Task 1: Gateway loader (reference implementation)

**Files:**
- Modify: `gateway/src/main/webapp/content/css/loading.css` (full rewrite, currently 152 lines)
- Modify: `gateway/src/main/webapp/index.html:41-55` (loader markup), `index.html:14-35` (theme-color sync)

**Interfaces:**
- Consumes: `data-bs-theme` attribute on `<html>`, set by the inline script at `index.html:14-35`.
- Produces: CSS classes `.app-loading-screen`, `.app-loading-screen__spinner`, `.app-loading-screen__ring`, `.app-loading-screen__mark`; keyframes `app-loading-spin`, `app-loading-pulse`; CSS custom property `--mas-tile-start`; and the `showError()` change in `index.html`. The pre-existing `.app-loading` class stays untouched — it is also the wrapper for the `#app-error` block. Task 2 copies these verbatim.

- [ ] **Step 1: Rewrite `gateway/src/main/webapp/content/css/loading.css`**

Replace the entire file (all pac-man rules and keyframes are deleted):

```css
@keyframes app-loading-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes app-loading-pulse {
  0%,
  100% {
    transform: scale(1);
  }
  50% {
    transform: scale(1.04);
  }
}

.app-loading-screen {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fafafa;
  font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif;
}

.app-loading-screen__spinner {
  position: relative;
  display: grid;
  place-items: center;
  width: 88px;
  height: 88px;
}

.app-loading-screen__ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  background: conic-gradient(from 0deg, rgba(124, 58, 237, 0) 0deg, #7c3aed 360deg);
  -webkit-mask: radial-gradient(farthest-side, transparent calc(100% - 3px), #000 calc(100% - 3px));
  mask: radial-gradient(farthest-side, transparent calc(100% - 3px), #000 calc(100% - 3px));
  animation: app-loading-spin 0.9s linear infinite;
}

.app-loading-screen__mark {
  position: relative;
  width: 52px;
  height: 52px;
  animation: app-loading-pulse 2.4s ease-in-out infinite;
}

html[data-bs-theme='dark'] .app-loading {
  background: #212529;
}

html[data-bs-theme='dark'] .app-loading-screen__ring {
  background: conic-gradient(from 0deg, rgba(167, 139, 250, 0) 0deg, #a78bfa 360deg);
}

html[data-bs-theme='dark'] .app-loading-screen__mark {
  --mas-tile-start: #4338ca;
}

@media (prefers-reduced-motion: reduce) {
  .app-loading-screen__ring,
  .app-loading-screen__mark {
    animation: none;
  }

  .app-loading-screen__ring {
    opacity: 0.6;
    background: conic-gradient(from 0deg, rgba(124, 58, 237, 0) 0deg, #7c3aed 180deg, rgba(124, 58, 237, 0) 360deg);
  }

  html[data-bs-theme='dark'] .app-loading-screen__ring {
    background: conic-gradient(from 0deg, rgba(167, 139, 250, 0) 0deg, #a78bfa 180deg, rgba(167, 139, 250, 0) 360deg);
  }
}

/* Startup error report — unchanged. `.app-loading` is also the wrapper class of the
   #app-error troubleshooting block in index.html, so it must NOT become a fixed
   overlay; only the pac-man rules are deleted. */
.app-loading {
  font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif;
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  top: 10em;
}

.app-loading p {
  display: block;
  font-size: 1.17em;
  margin-inline-start: 0;
  margin-inline-end: 0;
  font-weight: normal;
}
```

The ring is a **separate absolutely-positioned sibling** of the mark, not a wrapper — the mask must never apply to the mark.

- [ ] **Step 2: Replace the loader markup in `gateway/src/main/webapp/index.html`**

Replace lines 41-55 (the `#root` … `.lds-pacman` … `</div>` block) with:

```html
<div id="root">
  <div class="app-loading-screen" role="status" aria-label="Loading">
    <div class="app-loading-screen__spinner">
      <span class="app-loading-screen__ring"></span>
      <svg class="app-loading-screen__mark" viewBox="0 0 48 48" aria-hidden="true" focusable="false">
        <defs>
          <linearGradient id="mas-loader-tile" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stop-color="var(--mas-tile-start, #312e81)" />
            <stop offset="1" stop-color="#7c3aed" />
          </linearGradient>
        </defs>
        <rect x="2" y="2" width="44" height="44" rx="11" fill="url(#mas-loader-tile)" />
        <rect x="18" y="16" width="19" height="21" rx="3" fill="#a78bfa" opacity="0.55" />
        <rect x="13" y="10" width="19" height="23" rx="3" fill="#f8fafc" />
        <circle cx="18" cy="16.5" r="3.2" fill="#7c3aed" />
        <rect x="16" y="23" width="13" height="1.6" rx="0.8" fill="#8b5cf6" />
        <rect x="16" y="27" width="11" height="1.6" rx="0.8" fill="#8b5cf6" />
        <rect x="16" y="30.5" width="9" height="1.6" rx="0.8" fill="#8b5cf6" />
      </svg>
    </div>
  </div>
```

The mark is a vector redraw of `my-app-store-logo.png`: purple tile, lavender card behind, white card with avatar dot and three text lines. Keep the existing `</div>` that closes `#root` and the untouched `#app-error` / `<noscript>` blocks below it.

- [ ] **Step 3: Sync `theme-color` to the resolved theme in `gateway/src/main/webapp/index.html`**

Inside the inline theme script (`index.html:14-35`), after `document.documentElement.setAttribute('data-bs-theme', ...)`, add:

```js
var themeColorMeta = document.querySelector('meta[name="theme-color"]');
if (themeColorMeta) {
  themeColorMeta.setAttribute('content', dark ? '#212529' : '#fafafa');
}
```

This replaces the static `<meta name="theme-color" content="#000000">` value at line 9 at runtime; leave the literal tag as-is.

- [ ] **Step 4: Make `showError()` hide the loader**

In the error script near the bottom of `gateway/src/main/webapp/index.html`, the fixed loader overlay would otherwise cover the `#app-error` block. Add before the existing `errorElm` lines:

```js
const loaderElm = document.querySelector('.app-loading-screen');
if (loaderElm?.style) {
  loaderElm.style.display = 'none';
}
```

- [ ] **Step 5: Verify the old loader is gone and the new one is present**

Run: `rg -c "lds-pacman|bbcedd" gateway/src/main/webapp/`
Expected: no matches (exit code 1).

Run: `rg -c "app-loading-screen__ring|app-loading-screen__mark" gateway/src/main/webapp/`
Expected: matches in both `index.html` and `content/css/loading.css`.

- [ ] **Step 6: Verify formatting**

Run: `npm run prettier:check`
Expected: PASS. If it flags the edited files, run `npm run prettier:format` and re-check.

- [ ] **Step 7: Manual visual verification of both themes**

Start the gateway dev server (`npm run watch --workspace gateway`), open `http://localhost:9000`.

For each check, throttle the network or add a temporary delay so the loader is visible:

- [ ] Light theme: white-ish `#fafafa` page, violet ring spinning, brand mark whole and unpulsed-cut.
- [ ] Dark theme (toggle to Dark): `#212529` page — **no white flash on hard reload** (Ctrl+Shift+R).
- [ ] `system` theme with the OS set to dark and the `portfolio-theme` cookie deleted: loads dark.
- [ ] DevTools computed style on `.app-loading-screen`: `background-color` is the expected value and not overridden by Bootstrap.
- [ ] With `prefers-reduced-motion: reduce` emulated in DevTools: no rotation, a static violet arc is still visible.
- [ ] Resize to a narrow/mobile viewport: loader stays centered, no scrollbars appear.
- [ ] Stop the backend so React fails to boot: the `#app-error` troubleshooting block still becomes visible after ~4s and is readable over the loader.

- [ ] **Step 8: Commit**

```bash
git add gateway/src/main/webapp/content/css/loading.css gateway/src/main/webapp/index.html
git commit -m "feat(gateway): theme-aware branded startup loader"
```

---

### Task 2: Replicate to blog and store

**Files:**
- Modify: `blog/src/main/webapp/content/css/loading.css`
- Modify: `blog/src/main/webapp/index.html`
- Modify: `store/src/main/webapp/content/css/loading.css`
- Modify: `store/src/main/webapp/index.html`

**Interfaces:**
- Consumes: the exact class names, keyframes, `--mas-tile-start` property, and markup from Task 1.
- Produces: three apps with byte-identical loader files.

- [ ] **Step 1: Copy the two gateway files over blog and store**

```bash
cp gateway/src/main/webapp/content/css/loading.css blog/src/main/webapp/content/css/loading.css
cp gateway/src/main/webapp/content/css/loading.css store/src/main/webapp/content/css/loading.css
cp gateway/src/main/webapp/index.html blog/src/main/webapp/index.html
cp gateway/src/main/webapp/index.html store/src/main/webapp/index.html
```

Copying whole files is correct here: the three copies were byte-identical before this change, so the only difference introduced is this feature.

- [ ] **Step 2: Verify all three copies are identical**

Run: `git diff --no-index --stat gateway/src/main/webapp/index.html blog/src/main/webapp/index.html`
Expected: no output (identical). Repeat for `store`, and for `loading.css` across both apps.

- [ ] **Step 3: Verify no pac-man remnants anywhere**

Run: `rg -c "lds-pacman|bbcedd" gateway/src/main/webapp blog/src/main/webapp store/src/main/webapp`
Expected: no matches.

- [ ] **Step 4: Verify formatting and that nothing else broke**

Run: `npm run prettier:check`
Expected: PASS.

Run: `npm run webapp:test --workspace gateway`
Expected: PASS (the loader has no unit tests; this confirms the header/app still builds and runs).

- [ ] **Step 5: Spot-check blog and store in the browser**

Open `http://localhost:9001` and `http://localhost:9002`, hard reload once in dark and once in light.
Expected: identical loader to the gateway, correct background in both themes, no white flash.

- [ ] **Step 6: Commit**

```bash
git add blog/src/main/webapp/index.html blog/src/main/webapp/content/css/loading.css store/src/main/webapp/index.html store/src/main/webapp/content/css/loading.css
git commit -m "feat(blog,store): theme-aware branded startup loader"
```

---

## Done when

- All three apps show the violet ring + brand mark on first paint.
- Dark mode never flashes white, including on hard reload and in `system` mode.
- No pac-man or `#bbcedd` references remain.
- `prettier:check` and `webapp:test` pass.
- A PR is opened against `main` (never pushed directly).
