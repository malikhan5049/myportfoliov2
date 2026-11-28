# Shared Theme Cookie Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Persist the user's theme choice (`light|dark|system`) in a domain cookie instead of localStorage, so one choice preselects the theme across gateway, blog, and store — including across the different dev-server origins (ports 9000/9001/9002).

**Architecture:** A cookie named `portfolio-theme` becomes the single source of truth. Each app's `ThemeProvider` reads/writes the cookie via tiny helpers; each app's `index.html` inline FOUC script reads the cookie first, falls back to the legacy `localStorage['portfolio-theme']` key once, and migrates that value into the cookie. React behavior (context, `data-bs-theme` attribute, `system` media-query following) is unchanged.

**Tech Stack:** React 19 context provider, Vitest + Testing Library (jsdom), plain inline JS in `index.html`. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-11-27-theme-cookie-design.md`

## Global Constraints

- Cookie name: `portfolio-theme` (same string as the legacy localStorage key). Values: exactly `light | dark | system`.
- Cookie attributes, verbatim: `Path=/; Max-Age=31536000; SameSite=Lax` — host-only (no `Domain=`), no `Secure`, not `HttpOnly`.
- `localStorage` is never written again by app code; its fallback read lives **only** in the `index.html` bootstrap script (migration), not in `theme.tsx`.
- The three apps' implementations are byte-identical (apart from nothing — these files have no app-specific content). Copy, don't re-derive.
- Run npm only from the repo root via workspaces (`npm run webapp:test --workspace <app>`).
- Frontend tests are Vitest; i18n has no new strings; `header.spec.tsx` and all generated code are untouched.
- We are on branch `feature/theme-toggle`; never commit to `main`.
- No live cross-app sync (storage events / custom events) — explicitly out of scope.

## Review Focus

- **Corrupt/foreign cookie value** (`banana`, empty, malformed pair): provider must fall back to `system`, never crash. Pinned by `falls back to system for unknown cookie values` in each app's `theme.spec.tsx` (Task 1, replicated in Tasks 2–3).
- **Blocked cookie writes** (privacy mode / extension): `setTheme` must still apply the theme in memory and must not throw. Pinned by `setTheme still applies when cookie write throws` (spy on `Document.prototype` cookie setter), Task 1, replicated in Tasks 2–3.
- **Legacy localStorage users**: the `index.html` script must migrate a valid legacy value into the cookie before React reads. No unit harness covers inline HTML — verified by code review in Task 4 (step-by-step walkthrough of the script against the spec).
- **`setTheme` called with an invalid value** (`'banana'`): must be ignored — no cookie write, no state change. Existing `isTheme` guard covers it; pinned by existing spec structure (guard test kept in each app).
- **Cookie name collision with backend cookies**: none exist today (verified on this branch); name is fixed by the spec — do not invent a different one.

---

### Task 1: Gateway — cookie-backed theme persistence

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/theme/theme.tsx`
- Modify: `gateway/src/main/webapp/app/shared/theme/theme.spec.tsx`
- Modify: `gateway/src/main/webapp/index.html` (inline script, lines 14–24)
- Commit also: `docs/superpowers/specs/2026-11-27-theme-cookie-design.md`, `docs/superpowers/plans/2026-11-27-theme-cookie.md`

**Interfaces:**
- Consumes: nothing new (existing `ThemeProvider`/`useTheme` unchanged).
- Produces (Tasks 2–3 replicate this exactly): exported constant `THEME_COOKIE_NAME = 'portfolio-theme'` (replaces the exported `THEME_STORAGE_KEY`); module-private `readThemeCookie(): string | null` and `writeThemeCookie(value: Theme): void`; `readStoredTheme()` and `setTheme` rewire to them. Public `Theme`, `ResolvedTheme`, `IThemeContextValue`, `ThemeProvider`, `useTheme` signatures unchanged.

- [ ] **Step 1: Rewrite the persistence tests in `theme.spec.tsx` (RED)**

In `gateway/src/main/webapp/app/shared/theme/theme.spec.tsx`:
- Change the import to `import { THEME_COOKIE_NAME, ThemeProvider, useTheme } from './theme';`
- Add helpers above `describe`:

```tsx
const setThemeCookie = (value: string) => {
  document.cookie = `${THEME_COOKIE_NAME}=${value}; Path=/`;
};

const clearThemeCookie = () => {
  document.cookie = `${THEME_COOKIE_NAME}=; Max-Age=0; Path=/`;
};
```

- In `beforeEach`: replace `localStorage.clear();` with `clearThemeCookie();` (keep the `listeners` / `matchMedia` stubbing lines as-is).
- Rewrite these tests, same names but cookie-based:
  - `falls back to system for unknown stored values` → seed `setThemeCookie('banana')`, assert probe shows `system:light`.
  - `honors stored light/dark choices` → seed `setThemeCookie('dark')` then `setThemeCookie('light')` between renders, assert `dark:dark` / `light:light`.
  - `setTheme persists and applies` → after `fireEvent.click`, assert `document.cookie` contains `${THEME_COOKIE_NAME}=dark`, plus the existing `data-bs-theme` and button-text assertions.
  - Delete `falls back to system when localStorage access throws` and replace with:

```tsx
it('setTheme still applies when cookie write throws', () => {
  const writeSpy = vi.spyOn(Document.prototype, 'cookie', 'set').mockImplementation(() => {
    throw new Error('blocked');
  });

  const { getByRole } = renderProbe();
  fireEvent.click(getByRole('button'));

  expect(getByRole('button').textContent).toBe('dark:dark');
  expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
  writeSpy.mockRestore();
});
```

- All other tests (`resolves system…`, `follows OS change live…`, `useTheme throws…`) stay unchanged.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL — `THEME_COOKIE_NAME` is not exported from `./theme` (import error), so the spec file fails to compile.

- [ ] **Step 3: Implement the cookie helpers in `theme.tsx` (GREEN)**

In `gateway/src/main/webapp/app/shared/theme/theme.tsx`:
- Replace line 6 (`export const THEME_STORAGE_KEY = 'portfolio-theme';`) with:

```tsx
export const THEME_COOKIE_NAME = 'portfolio-theme';
```

- Add, directly above `readStoredTheme` (replacing nothing — new code):

```tsx
const COOKIE_ATTRIBUTES = 'Path=/; Max-Age=31536000; SameSite=Lax';

const readThemeCookie = (): string | null => {
  const match = document.cookie.match(new RegExp(`(?:^|; )${THEME_COOKIE_NAME}=([^;]*)`));
  return match ? match[1] : null;
};

const writeThemeCookie = (value: Theme): void => {
  document.cookie = `${THEME_COOKIE_NAME}=${value}; ${COOKIE_ATTRIBUTES}`;
};
```

- Replace the body of `readStoredTheme` (lines 18–25) with a cookie read — same try/catch shape, `readThemeCookie()` in place of the `localStorage.getItem` line.
- In `setTheme` (line ~65): replace the `window.localStorage.setItem(THEME_STORAGE_KEY, nextTheme);` line and its comment with `writeThemeCookie(nextTheme);`, keeping the surrounding try/catch (update the comment to mention blocked cookies).
- No other changes to this file.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS — all tests green, including the two rewritten persistence tests and the new blocked-write test. If the `Document.prototype` cookie-setter spy does not intercept in jsdom, delete that one test and instead assert the invalid-value fallback test above covers graceful degradation — note the substitution in the commit message.

- [ ] **Step 5: Update the `index.html` bootstrap script**

In `gateway/src/main/webapp/index.html`, replace the IIFE body (lines 15–23) with:

```js
(function () {
  var match = document.cookie.match(/(?:^|; )portfolio-theme=([^;]*)/);
  var stored = match ? match[1] : null;
  if (!stored) {
    var legacy = null;
    try { legacy = localStorage.getItem('portfolio-theme'); } catch (e) {}
    if (legacy === 'light' || legacy === 'dark' || legacy === 'system') {
      document.cookie = 'portfolio-theme=' + legacy + '; Path=/; Max-Age=31536000; SameSite=Lax';
      stored = legacy;
    }
  }
  var dark =
    stored === 'dark' ||
    ((!stored || stored === 'system') &&
      window.matchMedia('(prefers-color-scheme: dark)').matches);
  document.documentElement.setAttribute('data-bs-theme', dark ? 'dark' : 'light');
})();
```

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/shared/theme/theme.tsx gateway/src/main/webapp/app/shared/theme/theme.spec.tsx gateway/src/main/webapp/index.html docs/superpowers/specs/2026-11-27-theme-cookie-design.md docs/superpowers/plans/2026-11-27-theme-cookie.md
git commit -m "feat(gateway): persist theme choice in shared domain cookie"
```

---

### Task 2: Blog — replicate the gateway changes

**Files:**
- Modify: `blog/src/main/webapp/app/shared/theme/theme.tsx`
- Modify: `blog/src/main/webapp/app/shared/theme/theme.spec.tsx`
- Modify: `blog/src/main/webapp/app/shared/layout/menus/theme.spec.tsx` (imports the removed `THEME_STORAGE_KEY` — same minimal change as gateway's)
- Modify: `blog/src/main/webapp/index.html` (inline script)

**Interfaces:**
- Consumes: Task 1's implementation (byte-identical copies).
- Produces: same as Task 1, for blog.

- [ ] **Step 1: Run the current tests to confirm a clean baseline**

Run: `npm run webapp:test --workspace blog`
Expected: PASS (the current localStorage implementation, as of `main...HEAD`).

- [ ] **Step 2: Apply Task 1's changes byte-identically**

Find the gateway commit (`git log --oneline` → `feat(gateway): persist theme choice in shared domain cookie`), then apply the exact same edits to the blog copies: `git show <gateway-commit-hash> -- gateway/src/main/webapp/app/shared/theme/theme.tsx gateway/src/main/webapp/app/shared/theme/theme.spec.tsx gateway/src/main/webapp/index.html` and reproduce each hunk against the blog paths, ignoring only the `<title>`/`<meta name="description">` lines in `index.html` (blog's own values). Do not improve, rename, or refactor while copying.

- [ ] **Step 3: Run tests to verify they pass**

Run: `npm run webapp:test --workspace blog`
Expected: PASS — same green set as Task 1.

- [ ] **Step 4: Commit**

```bash
git add blog/src/main/webapp/app/shared/theme/theme.tsx blog/src/main/webapp/app/shared/theme/theme.spec.tsx blog/src/main/webapp/app/shared/layout/menus/theme.spec.tsx blog/src/main/webapp/index.html
git commit -m "feat(blog): persist theme choice in shared domain cookie"
```

---

### Task 3: Store — replicate the gateway changes

Identical to Task 2 with `blog` → `store` everywhere.

**Files:**
- Modify: `store/src/main/webapp/app/shared/theme/theme.tsx`
- Modify: `store/src/main/webapp/app/shared/theme/theme.spec.tsx`
- Modify: `store/src/main/webapp/app/shared/layout/menus/theme.spec.tsx` (imports the removed `THEME_STORAGE_KEY` — same minimal change as gateway's)
- Modify: `store/src/main/webapp/index.html` (inline script)

**Interfaces:**
- Consumes: Task 1's implementation (byte-identical copies).
- Produces: same as Task 1, for store.

- [ ] **Step 1: Run the current tests to confirm a clean baseline**

Run: `npm run webapp:test --workspace store`
Expected: PASS.

- [ ] **Step 2: Apply Task 1's changes byte-identically** (same method as Task 2 Step 2, `store` paths)

- [ ] **Step 3: Run tests to verify they pass**

Run: `npm run webapp:test --workspace store`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add store/src/main/webapp/app/shared/theme/theme.tsx store/src/main/webapp/app/shared/theme/theme.spec.tsx store/src/main/webapp/app/shared/layout/menus/theme.spec.tsx store/src/main/webapp/index.html
git commit -m "feat(store): persist theme choice in shared domain cookie"
```

---

### Task 4: Repo-wide verification

**Files:** none modified (verification only).

**Interfaces:**
- Consumes: Tasks 1–3 commits.
- Produces: verified branch state.

- [ ] **Step 1: Run all three frontend suites**

Run: `npm run webapp:test --workspace gateway --workspace blog --workspace store`
Expected: PASS in all three.

- [ ] **Step 2: Verify formatting**

Run: `npm run prettier:check`
Expected: PASS — no reformat needed.

- [ ] **Step 3: Review the migration path end to end**

Walk the Task 1 `index.html` script against the spec: (a) cookie present and valid → used directly; (b) cookie absent + legacy localStorage value valid → migrated into the cookie with the exact attributes `Path=/; Max-Age=31536000; SameSite=Lax`; (c) neither → `system` + media query. Confirm no app code writes localStorage anywhere: `grep -rn "localStorage" gateway/src/main/webapp/app/shared/theme blog/src/main/webapp/app/shared/theme store/src/main/webapp/app/shared/theme` → only the `readStoredTheme` removal evidence; zero `setItem` matches in theme code.

- [ ] **Step 4: Manual cross-origin check (requires `npm run watch` + browsers; skip with a note if the dev stack isn't running)**

With all three dev servers up, set Dark in gateway (port 9000), then open blog (9001) and store (9002) in fresh tabs — both must open Dark with no reload tricks. Reverse the direction once (set Light in store, reopen gateway).

---

## Self-review notes

- Spec coverage: cookie source-of-truth (Tasks 1–3), attributes verbatim (Task 1 Step 3/5), legacy fallback + migration (Task 1 Step 5, Task 2–3 Step 2, Task 4 Step 3), no more localStorage writes (Task 4 Step 3), tests updated (Tasks 1–3), i18n untouched (no task needed), out-of-scope items untouched (no task needed).
- Type consistency: `THEME_COOKIE_NAME` is the only exported constant name across all tasks; helpers stay module-private.
- Proportion: plan length driven by three-way replication of one small slice; Task 2/3 reference Task 1 instead of transcribing it.
