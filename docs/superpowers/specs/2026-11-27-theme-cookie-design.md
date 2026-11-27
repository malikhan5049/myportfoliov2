# Shared theme cookie — short design

Date: 2026-11-27 · Branch: `feature/theme-toggle` · Status: awaiting approval

## Intent & why

Today each app (gateway, blog, store) stores its theme choice in
`localStorage['portfolio-theme']` and preselects it via an inline script in
`index.html`. Because localStorage is origin-scoped, the three dev servers
(ports 9000/9001/9002) each keep a **separate** theme choice. The user wants:
pick a theme in one service, and every other service reflects the same choice.

## Approach (chosen)

**A domain cookie becomes the single source of truth.** Cookies are
domain-scoped, not origin-scoped, so ports don't matter: one cookie covers all
three dev servers on `localhost` and all services on one host in production.

Alternatives considered and rejected:

- *localStorage + live sync (storage/custom events)* — propagates changes live
  but does **not** fix the dev-mode origin split; the core complaint stands.
- *Hybrid (write cookie + localStorage, read cookie first)* — more code for a
  benefit the cookie-first + fallback migration already covers.

## Design

- **Cookie:** name `portfolio-theme` (same name as the old key), values
  `light | dark | system`, host-only (no `Domain=` attribute — covers
  `localhost:*` in dev and the current single-host prod topology),
  `Path=/; Max-Age=31536000; SameSite=Lax`. Not `HttpOnly` (JS must read/write
  it); no `Secure` so plain-http `localhost` dev works.
- **All three apps' `shared/theme/theme.tsx`:** replace the localStorage
  read/write with cookie read/write via a tiny helper
  (`document.cookie` parse/serialize). Public behavior of `ThemeProvider` and
  the menu is unchanged; only persistence moves.
- **All three apps' `index.html` bootstrap script:** read the cookie first;
  if absent, fall back to `localStorage['portfolio-theme']` and, when found
  there, **migrate** it into the cookie. Then set `data-bs-theme` as today
  (FOUC protection unchanged).
- **localStorage is never written again**; its fallback read is kept so an
  existing user's saved choice survives the upgrade.
- **Tests:** update `theme.spec.tsx` in each app (jsdom `document.cookie`)
  to cover cookie persistence; keep the existing menu/FOUC-behavior specs
  passing; `header.spec.tsx` (no hardcoded `data-bs-theme`) is untouched.
- **i18n:** no new strings.
- **Out of scope (noted for later):** live cross-app sync within the shell
  document (custom-event or module-federation-shared provider); subdomain
  sharing (`Domain=.example.com`) if services are ever split across
  subdomains.

## Non-goals / anti-goals

- No server involvement, no user-profile persistence — the cookie is
  device/browser-level, like today's localStorage.
- No new dependency; no change to the `data-bs-theme` strategy.
- Three duplicated copies stay three duplicated copies for now — de-duplicating
  via module federation is a separate idea, not this change.

## Success looks like

- On `npm run watch`, toggling Dark in gateway makes blog (9001) and store
  (9002) open with Dark preselected, and vice versa — no reload tricks.
- An existing user with `localStorage['portfolio-theme'] = 'dark'` keeps Dark
  after upgrading, once, via the migration.
- All frontend unit tests pass in all three apps.
