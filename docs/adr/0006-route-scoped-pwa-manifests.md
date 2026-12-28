# ADR-0006: Route-scoped PWA manifests on the single gateway origin with a production-only service worker

Status: Proposed
Date: 2026-12-27
Decision owner: repository owner (design packet approved in session on 2026-12-27; ADR acceptance is owner-only)
Related: Issue #98, `docs/superpowers/specs/2026-12-27-route-scoped-pwa-manifests-design.md`, `docs/superpowers/plans/2026-12-27-route-scoped-pwa-manifests.md`, `docs/superpowers/specs/2026-12-26-mfg-plan-5-design.md`

## Context

The product model is a single path-based domain (`mak.com/<service>`, locally `localhost:9000/<service>`): the gateway shell is an admin-only management app used mostly on desktop web and occasionally on mobile, while services are mobile-first end-user apps (`mfg` first). Plan 5 made the gateway shell a production-only PWA (`vite-plugin-pwa`, `injectManifest`, `devOptions.enabled: false`), so dev on `localhost:9000` has no manifest and no install icon. Services only have a static `manifest.webapp` on their own dev ports (no service worker; not emitted in production builds). There is no existing ADR covering PWA or module-federation deployment; ADR-0001 only gates deploy/release actions.

## Decision

Stay on the single path-based gateway origin and make the gateway document installable per route:

- Select the web app manifest at document boot with an inline script in `gateway/src/main/webapp/index.html`: first path segment `mfg` links `/mfg/manifest.webmanifest`, everything else links `/manifest.webmanifest`.
- Serve the gateway manifest (`id`/`start_url`/`scope` `/`) through VitePWA's `manifest` config, and the mfg manifest (`id`/`start_url`/`scope` `/mfg`, name/icons mirroring `mfg/src/main/webapp/manifest.webapp`) through a small gateway Vite plugin that serves it in dev and emits it in production builds.
- Keep the service worker production-only (`devOptions.enabled: false`) and precache both manifests with the existing app-shell precache; cache policy, update prompt and logout cache clearing stay unchanged.
- Keep `mfg/src/main/webapp/manifest.webapp` for mfg's own dev port and guard the gateway-side copy with a drift test.

## Consequences

### Positive

- `/` and `/mfg` are installable (icons, standalone windows) in dev and in production without new origins or auth work.
- No dev service worker caching Vite/HMR assets; Plan 5 cache policy continues to forbid authenticated/private response caching.
- Other services can adopt the same pattern later without changing the origin model.

### Trade-offs and risks

- Single origin means shared cookies/session, storage and one service worker; installed service routes boot the same gateway shell document/bundle and share its update lifecycle.
- With `scope: '/mfg'`, the Keycloak redirect through `/login` and `/oauth2` is outside the installed app scope and may open a browser/Custom Tab mid-login on Android/iOS.
- mfg manifest metadata is duplicated between `mfg/src/main/webapp/manifest.webapp` and the gateway-side definition.
- Admin shell installable on personal mobile increases the importance of never caching authenticated admin responses.

### Mitigations

- Explicit `id` and `scope` on both manifests; existing cache-policy tests and the SW policy keep authenticated/private responses out of caches.
- Drift-guard Vitest spec compares gateway mfg manifest fields and normalized icon paths/sizes with `mfg/src/main/webapp/manifest.webapp`.
- Manual installed-PWA login check on device (Task 4); if OAuth return escapes `/mfg` scope, document the limitation and open a follow-up rather than widening scope to `/`.
- Post-mount manifest swapping is avoided; inline boot script is tested by extracting it from `index.html` and executing it in happy-dom.

## Alternatives considered

- **Separate origin/subdomain per service** (`mfg.mak.com`): clean PWA isolation per app, but requires per-service auth/OIDC clients, DNS/TLS and deployment changes; deferred until a service becomes a major mobile product.
- **Route-aware server-side HTML/manifest injection** (`transformIndexHtml` or Spring): breaks the production SW precached `index.html`, which is identical for every navigation.
- **Enable `devOptions.enabled: true`**: serves a dev service worker that would cache Vite/HMR assets, rejected by Plan 5 design (`2026-12-26-mfg-plan-5-design.md` L31).
- **Reuse `mfg/src/main/webapp/manifest.webapp` verbatim on the gateway origin**: relative `./content/...` icons resolve under `/mfg/content/...` (404) and `start_url: "."` is wrong.
- **Put manifests in `publicDir`**: `gateway/build/generated/webapp/public` is generated and wiped by `clean-www`.

## Follow-ups

- Push notifications slice (VAPID, subscriptions, offer/reminder triggers).
- Per-service end-user access control (admin-managed sets).
- Evaluate standalone origins per service if stronger isolation or native-store distribution is needed.
- Other services' manifests when they become consumer products.
