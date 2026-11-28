# Theme Option Tooltips Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show the option name on hover for the three theme buttons in the Settings flyout, in gateway, blog, and store.

**Architecture:** Add a native `title` attribute to each segmented button in `settings-menu.tsx`, reusing the existing `global.menu.theme.*` i18n keys that already feed the `aria-label`s. Gateway is canonical; blog/store are exact copies.

**Tech Stack:** React + react-bootstrap + Vitest (JHipster npm workspaces).

**Spec:** `docs/superpowers/specs/2026-11-28-theme-tooltip-design.md`

## Global Constraints

- Run npm only from the repo root: tests via `npm run webapp:test --workspace <app>`.
- i18n keys only — reuse existing `global.menu.theme.dark|light|system`; add no new keys.
- No new dependencies (native `title`, not Bootstrap Tooltip).
- Do not stage the user's uncommitted WIP: `*/app.scss` (blog, store), `gateway/.../loading.css`, `gateway/index.html`, `.gitignore`, `AGENTS.md`, `docs/superpowers/**/2026-11-28-themed-loading-screen*`. Commit only the files named below.
- Work stays on `feature/theme-toggle`; never push to `main`.

## Review Focus

- Hover target is the `<button>` itself (not the icon svg) — the test pins the `title` attribute on the `[data-cy="theme-*"]` element.
- Tooltips must show the localized name, not the key — the `title` value comes from the same `translate(option.key)` call as the `aria-label`.
- All three apps must stay byte-identical in `settings-menu.tsx` — mirror, don't re-implement.

---

### Task 1: Title tooltips on the theme buttons (gateway, then mirror to blog/store)

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx`
- Modify (mirror, identical): `blog/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`, `blog/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx`, `store/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`, `store/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx`
- Commit also: `docs/superpowers/specs/2026-11-28-theme-tooltip-design.md`, `docs/superpowers/plans/2026-11-28-theme-tooltip.md`

**Interfaces:**
- Consumes: existing `SettingsMenu` segmented control (`data-cy="theme-dark|light|system"`), `themeOptions` array with `key: 'global.menu.theme.*'`, `translate` from `react-jhipster`.
- Produces: each theme button renders `title={translate(option.key)}` alongside the existing `aria-label`.

- [ ] **Step 1: Write the failing test** — in the gateway spec's "renders three theme options with the active one marked" test, add after the existing assertions:

```tsx
    for (const option of [dark, light, system]) {
      expect(option.getAttribute('title')).toBe(option.getAttribute('aria-label'));
    }
```

(The `title` and `aria-label` must both come from `translate(option.key)`, so they're equal; `getAttribute` on the existing queries keeps the test from asserting nothing.)

- [ ] **Step 2: Run the test to verify it fails**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL — `title` is `null` vs the `aria-label` value.

- [ ] **Step 3: Implement** — in `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`, add one prop to the segmented `<button>` (same expression as `aria-label`):

```tsx
title={translate(option.key)}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS — full gateway suite green.

- [ ] **Step 5: Mirror to blog and store** — copy the two modified files byte-for-byte over `blog/.../menus/settings-menu.tsx`, `blog/.../menus/settings-menu.spec.tsx`, `store/.../menus/settings-menu.tsx`, `store/.../menus/settings-menu.spec.tsx`. Run both suites:

Run: `npm run webapp:test --workspace blog` and `npm run webapp:test --workspace store`
Expected: PASS.

- [ ] **Step 6: Format and commit** — `npm run prettier:format` if needed on touched files, then commit **only these paths**:

```bash
git add docs/superpowers/specs/2026-11-28-theme-tooltip-design.md docs/superpowers/plans/2026-11-28-theme-tooltip.md gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx blog/src/main/webapp/app/shared/layout/menus/settings-menu.tsx blog/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx store/src/main/webapp/app/shared/layout/menus/settings-menu.tsx store/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx
git commit -m "feat(theme): show tooltip labels on the theme option buttons"
```
