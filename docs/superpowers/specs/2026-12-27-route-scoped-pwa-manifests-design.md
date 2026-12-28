# Route-scoped PWA manifests on the gateway origin — design

- Issue: [#98](https://github.com/malikhan5049/myportfoliov2/issues/98)
- Date: 2026-12-27
- Status: Approved — owner approved the design packet in session (2026-12-27)
- ADR: `docs/adr/0006-route-scoped-pwa-manifests.md` (Proposed)
- Plan: `docs/superpowers/plans/2026-12-27-route-scoped-pwa-manifests.md`
- Sources: `docs/superpowers/specs/2026-12-26-mfg-plan-5-design.md` (gateway PWA baseline), Issue #98 intake answers

## Intent and why

The product model is a single path-based domain: `mak.com/<service>` in production and `localhost:9000/<service>` locally. The gateway shell is an admin-only management app (services and users), used mostly on desktop web and occasionally on mobile. Services are end-user apps, mobile-first; `mfg` is the first consumer service.

Plan 5 made the gateway shell a production-only PWA (`gateway/vite.config.ts` `VitePWA`, `devOptions.enabled: false`): in dev, `http://localhost:9000/` has no manifest and shows no install icon. Services only carry a static `manifest.webapp` on their own dev ports (no service worker, not emitted in production builds). This change keeps the single path-based origin and makes the gateway document installable per route:

- `/` installs the admin shell (gateway manifest, opens at `/`).
- `/mfg` installs an mfg-scoped app (mfg manifest, opens at `/mfg`).
- Install works in dev via the manifest alone; the service worker/offline behaviour stays production-only per the Plan 5 rule.

## Goals

- G1: `http://localhost:9000/` links a valid gateway manifest (`id`, `start_url`, `scope` `/`) and offers install.
- G2: `http://localhost:9000/mfg` links a valid mfg manifest (`id`, `start_url`, `scope` `/mfg`) and offers install; an installed window opens at `/mfg`.
- G3: The production build emits both manifests and `sw.js`; both manifests are precached; Plan 5 cache policy, update prompt and logout cache clearing are unchanged.
- G4: No service worker in dev (`devOptions: { enabled: false }` stays).
- G5: Automated tests cover per-route manifest selection and manifest metadata drift against `mfg/src/main/webapp/manifest.webapp`.

## Non-goals

- Push notifications (deferred to a later slice).
- Service worker or offline caching in dev.
- Other services (`blog`, `store`, `orders`, `payments`) manifests; their routes keep the gateway manifest as an interim fallback.
- Separate origins/subdomains per service; TWA/app stores; native apps.
- Auth/OIDC changes; per-service user access control.
- Caching authenticated or private responses.

## Constraints and assumptions

- Path-based single origin; all installable routes share the same origin, cookies, storage, service worker, and boot the same gateway shell document/bundle. Accepted limitation.
- `src/main/webapp/index.html` is the single document for every route in dev (SPA fallback) and in production (the SW `NavigationRoute` fallback serves the precached `index.html`).
- `gateway/src/main/webapp/content/images/my-app-store-icon-{192,256,384,512}.png` exist and are served in dev from the Vite root and in production via the build-only `viteStaticCopy`.
- `VitePWA` browser manifest belongs to the gateway root manifest (`manifest.webmanifest`). The mfg manifest is served/emitted by a small gateway Vite plugin because `publicDir` is generated (`build/generated/webapp/public`) and wiped by `clean-www`.
- Non-blocking assumption: with `scope: '/mfg'`, the Keycloak redirect through `/login`, `/oauth2` is outside the installed app scope and may open a browser/Custom Tab mid-login. Manual device verification is part of the plan; if it escapes standalone mode, document the limitation and open a follow-up (do not widen scope to `/`).
- Hosting target: local dev `localhost:9000`; local Compose "production" serves the built webapp from Spring static resources (`gateway/gradle/profile_prod.gradle`).

## Design

### 1. Route-scoped manifest selection at document boot

`gateway/src/main/webapp/index.html` already has an inline title boot script that derives `document.title` from the first path segment. Add a sibling inline `<script id="manifest-boot">` right after `<link rel="manifest" href="/manifest.webmanifest" />`:

- first non-empty path segment `mfg` → href `/mfg/manifest.webmanifest`;
- everything else → href `/manifest.webmanifest` (the static fallback already in the link).

The script runs before the app module boots, and it runs from the precached `index.html` when the production SW serves the offline fallback, so no server-side per-route HTML is needed.

Because the React shell handles SPA navigation without reloading the document, a `RouteManifest` component in the React shell re-applies the same first-segment mapping to the `link[rel="manifest"]` href whenever the router pathname changes, so the linked manifest is not stale after client-side navigation; the inline `manifest-boot` script stays for first paint and the offline precached document.

Rejected alternatives:

- Server-side `transformIndexHtml`/per-route HTML injection: the precached `index.html` is identical for every route offline, so route-aware server HTML would break offline or need a separate SW strategy.
- React post-mount swap: too late/racy for manifest read and install heuristics.

### 2. Manifests

New pure module `gateway/src/main/webapp/app/pwa/manifests.ts` exports the manifest objects and hrefs, imported by `gateway/vite.config.ts`, the plugin, and tests:

- `GATEWAY_MANIFEST_HREF = '/manifest.webmanifest'`, `MFG_MANIFEST_HREF = '/mfg/manifest.webmanifest'`.
- `GATEWAY_MANIFEST`: existing VitePWA manifest fields (`name`/`short_name` `My Portfolio`, description, `display: 'standalone'`, `orientation: 'portrait'`, `theme_color: '#000000'`, `background_color: '#e0e0e0'`, icons `/content/images/my-app-store-icon-{192,256,384,512}.png`) plus explicit `id: '/'`, `start_url: '/'`, `scope: '/'`.
- `MFG_MANIFEST`: `id: '/mfg'`, `name: 'Mfg'`, `short_name: 'Mfg'`, `start_url: '/mfg'`, `scope: '/mfg'`, `display: 'standalone'`, `orientation: 'portrait'`, `theme_color: '#000000'`, `background_color: '#e0e0e0'`, icons absolute `/content/images/my-app-store-icon-{192,256,384,512}.png`.

`mfg/src/main/webapp/manifest.webapp` stays for mfg's own dev port 9005. Gateway's copy is guarded by a drift test that reads the mfg file and asserts name/short_name/theme/background/display/orientation and normalized icon paths/sizes match.

Rejected alternatives: serving `mfg/src/main/webapp/manifest.webapp` verbatim under the gateway origin (relative `./content/...` icons resolve to `/mfg/content/...` → 404; `start_url: "."` is wrong); placing manifests in `publicDir` (generated, wiped).

### 3. Dev serving and build emission

New `gateway/pwa/route-manifests-plugin.ts` exports:

- `resolveRouteManifest(pathname: string)` returning `{ href, fileName, manifest }` for `/manifest.webmanifest` and `/mfg/manifest.webmanifest`, otherwise `null` (unit-tested).
- `routeManifestsPlugin(): Plugin`:
  - `configureServer`: middleware serving both manifest paths as `application/manifest+json` JSON before Vite's HTML fallback (VitePWA is disabled in dev).
  - `generateBundle`: emits `mfg/manifest.webmanifest` in the production build. VitePWA continues emitting the gateway `manifest.webmanifest` and `sw.js`.

`gateway/vite.config.ts` imports `GATEWAY_MANIFEST` for the `VitePWA` `manifest` option, adds `webmanifest` to `injectManifest.globPatterns` (`['**/*.{js,css,html,ico,png,svg,webmanifest,woff2}']`), and registers `routeManifestsPlugin()`.

### 4. Service worker

No change to `gateway/src/main/webapp/sw.ts`, `cache-policy.ts`, `PwaUpdatePrompt.tsx`, or logout cache clearing. Only the manifest precache entry is added through `globPatterns`; `devOptions: { enabled: false }` stays.

### 5. File map

- Create: `gateway/src/main/webapp/app/pwa/manifests.ts`
- Create: `gateway/src/main/webapp/app/pwa/manifests.spec.ts`
- Create: `gateway/pwa/route-manifests-plugin.ts`
- Create: `gateway/src/test/javascript/app/route-manifests-plugin.spec.ts`
- Create: `gateway/src/test/javascript/app/manifest-boot.spec.ts`
- Modify: `gateway/vite.config.ts`
- Modify: `gateway/src/main/webapp/index.html`

## Testable acceptance criteria

- AC1: Given the gateway dev server (`npm run watch`), when opening `http://localhost:9000/mfg` in Chrome/Edge, the document links a valid manifest with mfg name/icons, `id: /mfg`, `start_url: /mfg`, `scope: /mfg`, and the install icon is offered.
- AC2: Given the same dev server, when opening `http://localhost:9000/`, the document links a valid gateway manifest with `id`, `start_url`, `scope` `/`, and the install icon is offered.
- AC3: Installing from `/mfg` opens a standalone window at `/mfg`; installing from `/` opens a standalone window at `/`.
- AC4: No service worker is registered in dev (`devOptions.enabled` stays false); offline/caching exists only in the production build.
- AC5: `npm run build --workspace gateway` emits both manifests and `sw.js`, both manifests are precached, and each route loads the correct manifest link.
- AC6: Existing gateway PWA tests pass; new automated tests cover per-route manifest selection and manifest drift.

## Review focus

- Nested and lookalike paths: `/mfg/plan` picks the mfg manifest; `/mfg-extra` does not.
- Other routes (`/`, `/blog`, `/settings`) keep the gateway manifest and the link always has a valid href.
- Trailing slash/query/hash does not change the first path segment result.
- Dev manifest responses are JSON with `application/manifest+json` content type, never the SPA HTML fallback.
- Production build emits each manifest once (no duplicate/overwrite) and `sw.js` precache lists both manifests.

## Deferred / follow-ups

- Push notifications slice (VAPID, subscriptions, offer/reminder triggers).
- Standalone `/mfg` installed login verification on a real Android/iOS device (see Review focus/plan Task 4).
- Other services' route manifests when they become consumer products.
- Per-service end-user access control (admin-managed sets).
- Separating admin shell and end-user services onto distinct origins if stronger isolation is needed later.
