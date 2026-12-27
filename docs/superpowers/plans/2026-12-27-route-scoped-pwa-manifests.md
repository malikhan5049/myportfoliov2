# Route-Scoped PWA Manifests Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make `http://localhost:9000/` install the gateway shell PWA and `http://localhost:9000/mfg` install an mfg-scoped PWA in dev and production, keeping the single path-based origin and the production-only service worker.

**Architecture:** A pure manifest-definitions module plus a small gateway Vite plugin serve `/manifest.webmanifest` and `/mfg/manifest.webmanifest` in dev and emit the mfg manifest in builds; an inline boot script in `gateway/src/main/webapp/index.html` selects the manifest link per route for dev SPA fallback and the SW-precached offline document.

**Tech Stack:** Vite 8.3, vite-plugin-pwa 2.0 (`injectManifest`), Vitest 5 + happy-dom, Spring Boot static resources via Gradle `webapp` task.

**Spec:** `docs/superpowers/specs/2026-12-27-route-scoped-pwa-manifests-design.md` · **Issue:** `#98` · **ADR:** `docs/adr/0006-route-scoped-pwa-manifests.md`

## Global Constraints

- `devOptions: { enabled: false }` stays in `gateway/vite.config.ts` — no service worker in dev.
- Do not change `gateway/src/main/webapp/sw.ts` cache policy, `PwaUpdatePrompt.tsx` behaviour, or logout cache clearing; authenticated/private responses must never be cached.
- No auth/OIDC, entity/JDL, Liquibase, generator, or module-federation remote wiring changes (`app/index.tsx`, `app/routes.tsx` untouched).
- Module federation shared imports stay relative to the Vite root (`src/main/webapp`).
- Manifest metadata only — no new UI strings; if any UI copy were added it would need keys in `en` and `ar-ly`.
- No card secrets/PAN/CVV anywhere.
- Targeted verification during implementation (`npm run vitest-run --workspace gateway -- <paths>`, `npm run build --workspace gateway`); PR-bound CI is the finish verifier.
- Work in the isolated worktree `feat/mfg-plan-5` (already bootstrapped); never edit `main`.

## Review Focus

- Nested and lookalike paths: `/mfg/plan` and `/mfg/browse` pick the mfg manifest; `/mfg-extra` keeps the gateway manifest.
- Other routes (`/`, `/blog`, `/settings`) keep the gateway manifest and the manifest link always has a valid href.
- Trailing slash, query or hash does not change the first path segment result.
- Dev manifest responses are JSON with `application/manifest+json` content type, never the SPA HTML fallback; build emits each manifest once and `sw.js` precache lists both manifests.
- Installed `/mfg` login through Keycloak must be verified on device/preview; if the OAuth return escapes `/mfg` scope, document the limitation rather than widening scope.

---

### Task 1: Manifest definitions and drift guard

**Files:**
- Create: `gateway/src/main/webapp/app/pwa/manifests.ts`
- Test: `gateway/src/main/webapp/app/pwa/manifests.spec.ts`

**Interfaces:**
- Consumes: nothing.
- Produces: `GATEWAY_MANIFEST_HREF = '/manifest.webmanifest'`, `MFG_MANIFEST_HREF = '/mfg/manifest.webmanifest'`, `type WebAppManifestIcon = { src: string; sizes: string; type: string }`, `type WebAppManifest = { id: string; name: string; short_name: string; description?: string; start_url: string; scope: string; display: 'standalone'; orientation: 'portrait'; theme_color: string; background_color: string; icons: WebAppManifestIcon[] }`, `GATEWAY_MANIFEST: WebAppManifest`, `MFG_MANIFEST: WebAppManifest`.

- [ ] **Step 1: Write the failing test**

Create `gateway/src/main/webapp/app/pwa/manifests.spec.ts`:

```ts
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { GATEWAY_MANIFEST, GATEWAY_MANIFEST_HREF, MFG_MANIFEST, MFG_MANIFEST_HREF } from './manifests';

const ICONS = [
  { size: '192x192', src: '/content/images/my-app-store-icon-192.png' },
  { size: '256x256', src: '/content/images/my-app-store-icon-256.png' },
  { size: '384x384', src: '/content/images/my-app-store-icon-384.png' },
  { size: '512x512', src: '/content/images/my-app-store-icon-512.png' },
];

describe('route manifest definitions', () => {
  it('exposes the manifest hrefs', () => {
    expect(GATEWAY_MANIFEST_HREF).toBe('/manifest.webmanifest');
    expect(MFG_MANIFEST_HREF).toBe('/mfg/manifest.webmanifest');
  });

  it('defines the gateway manifest scoped to /', () => {
    expect(GATEWAY_MANIFEST).toMatchObject({
      id: '/',
      name: 'My Portfolio',
      short_name: 'My Portfolio',
      start_url: '/',
      scope: '/',
      display: 'standalone',
      theme_color: '#000000',
      background_color: '#e0e0e0',
    });
    expect(GATEWAY_MANIFEST.icons).toEqual(
      ICONS.map(icon => ({ src: icon.src, sizes: icon.size, type: 'image/png' })),
    );
  });

  it('defines the mfg manifest scoped to /mfg', () => {
    expect(MFG_MANIFEST).toMatchObject({
      id: '/mfg',
      name: 'Mfg',
      short_name: 'Mfg',
      start_url: '/mfg',
      scope: '/mfg',
      display: 'standalone',
      orientation: 'portrait',
      theme_color: '#000000',
      background_color: '#e0e0e0',
    });
    expect(MFG_MANIFEST.icons).toEqual(
      ICONS.map(icon => ({ src: icon.src, sizes: icon.size, type: 'image/png' })),
    );
  });

  it('mirrors mfg/src/main/webapp/manifest.webapp metadata', () => {
    const source = JSON.parse(
      readFileSync(resolve(process.cwd(), '../mfg/src/main/webapp/manifest.webapp'), 'utf8'),
    ) as {
      name: string;
      short_name: string;
      theme_color: string;
      background_color: string;
      display: string;
      orientation: string;
      icons: { src: string; sizes: string; type: string }[];
    };
    expect(MFG_MANIFEST.name).toBe(source.name);
    expect(MFG_MANIFEST.short_name).toBe(source.short_name);
    expect(MFG_MANIFEST.theme_color).toBe(source.theme_color);
    expect(MFG_MANIFEST.background_color).toBe(source.background_color);
    expect(MFG_MANIFEST.display).toBe(source.display);
    expect(MFG_MANIFEST.orientation).toBe(source.orientation);
    expect(MFG_MANIFEST.icons).toEqual(
      source.icons.map(icon => ({
        src: icon.src.replace(/^\.\/(?=content\/)/, '/'),
        sizes: icon.sizes,
        type: icon.type,
      })),
    );
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa/manifests.spec.ts`
Expected: FAIL — cannot resolve `./manifests`.

- [ ] **Step 3: Implement `gateway/src/main/webapp/app/pwa/manifests.ts`**

Export `GATEWAY_MANIFEST_HREF`, `MFG_MANIFEST_HREF`, the `WebAppManifest`/`WebAppManifestIcon` types, and the two plain manifest objects with the exact fields asserted above (four icons each, `type: 'image/png'`, absolute `/content/images/my-app-store-icon-*.png`). Keep the module pure (no browser/Vite/app-alias imports) so `vite.config.ts` can import it.

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run vitest-run --workspace gateway -- src/main/webapp/app/pwa/manifests.spec.ts`
Expected: PASS (4 tests).

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/pwa/manifests.ts gateway/src/main/webapp/app/pwa/manifests.spec.ts
git commit -m "feat(gateway): define route-scoped PWA manifests"
```

---

### Task 2: Vite plugin to serve and emit manifests

**Files:**
- Create: `gateway/pwa/route-manifests-plugin.ts`
- Test: `gateway/src/test/javascript/app/route-manifests-plugin.spec.ts`
- Modify: `gateway/vite.config.ts` (VitePWA `manifest` + `injectManifest.globPatterns`, plugins array, imports)

**Interfaces:**
- Consumes: `GATEWAY_MANIFEST`, `GATEWAY_MANIFEST_HREF`, `MFG_MANIFEST`, `MFG_MANIFEST_HREF`, `WebAppManifest` from `../src/main/webapp/app/pwa/manifests` (plugin file), `./src/main/webapp/app/pwa/manifests` (vite config).
- Produces: `type RouteManifestAsset = { href: string; fileName: string; manifest: WebAppManifest }`, `resolveRouteManifest(pathname: string): RouteManifestAsset | null`, `routeManifestsPlugin(): Plugin`.

- [ ] **Step 1: Write the failing test**

Create `gateway/src/test/javascript/app/route-manifests-plugin.spec.ts`:

```ts
import { describe, expect, it } from 'vitest';
import { resolveRouteManifest } from '../../../../pwa/route-manifests-plugin';
import { GATEWAY_MANIFEST, MFG_MANIFEST } from '../../../main/webapp/app/pwa/manifests';

describe('resolveRouteManifest', () => {
  it('maps the gateway manifest path', () => {
    expect(resolveRouteManifest('/manifest.webmanifest')).toEqual({
      href: '/manifest.webmanifest',
      fileName: 'manifest.webmanifest',
      manifest: GATEWAY_MANIFEST,
    });
  });

  it('maps the mfg manifest path', () => {
    expect(resolveRouteManifest('/mfg/manifest.webmanifest')).toEqual({
      href: '/mfg/manifest.webmanifest',
      fileName: 'mfg/manifest.webmanifest',
      manifest: MFG_MANIFEST,
    });
  });

  it('ignores document routes and unknown paths', () => {
    expect(resolveRouteManifest('/mfg')).toBeNull();
    expect(resolveRouteManifest('/')).toBeNull();
    expect(resolveRouteManifest('/other')).toBeNull();
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run vitest-run --workspace gateway -- src/test/javascript/app/route-manifests-plugin.spec.ts`
Expected: FAIL — cannot resolve `../../../../pwa/route-manifests-plugin`.

- [ ] **Step 3: Implement `gateway/pwa/route-manifests-plugin.ts`**

Export `resolveRouteManifest` (exact `/manifest.webmanifest` and `/mfg/manifest.webmanifest` pathname matches; returns `{ href, fileName, manifest }`, otherwise `null`) and `routeManifestsPlugin(): Plugin` with `name: 'route-manifests'`:

- `configureServer(server)`: add a middleware that parses `req.url` pathname, calls `resolveRouteManifest(pathname)`, and on a match responds `200` with `Content-Type: application/manifest+json` and `JSON.stringify(asset.manifest)`; otherwise `next()`. Register with `server.middlewares.use(...)` inside `configureServer` so it runs before Vite's HTML fallback.
- `generateBundle()`: if `resolveRouteManifest(MFG_MANIFEST_HREF)` matches, `this.emitFile({ type: 'asset', fileName: 'mfg/manifest.webmanifest', source: `${JSON.stringify(MFG_MANIFEST, null, 2)}\n` })`. Do not emit `manifest.webmanifest` here — VitePWA emits it.

- [ ] **Step 4: Wire `gateway/vite.config.ts`**

- Import `{ GATEWAY_MANIFEST } from './src/main/webapp/app/pwa/manifests'` and `routeManifestsPlugin from './pwa/route-manifests-plugin'`.
- Replace the VitePWA `manifest: { ... }` object with `manifest: GATEWAY_MANIFEST`.
- Change `injectManifest.globPatterns` to `['**/*.{js,css,html,ico,png,svg,webmanifest,woff2}']`.
- Add `routeManifestsPlugin()` to the `plugins` array (alongside `federation(federationConfig)` and `VitePWA(...)`).
- Leave `devOptions: { enabled: false }` untouched.

- [ ] **Step 5: Run tests and build verification**

Run: `npm run vitest-run --workspace gateway -- src/test/javascript/app/route-manifests-plugin.spec.ts src/main/webapp/app/pwa`
Expected: PASS (plugin tests + existing PWA tests).

Run: `npm run build --workspace gateway`
Expected: exit 0. Then verify:
- `gateway/build/generated/webapp/manifest.webmanifest` exists and contains `"id": "/"` and `"scope": "/"`.
- `gateway/build/generated/webapp/mfg/manifest.webmanifest` exists and contains `"id": "/mfg"`, `"start_url": "/mfg"`, `"scope": "/mfg"`.
- `gateway/build/generated/webapp/sw.js` exists and its precache list includes `manifest.webmanifest` and `mfg/manifest.webmanifest`.

- [ ] **Step 6: Commit**

```bash
git add gateway/pwa/route-manifests-plugin.ts gateway/src/test/javascript/app/route-manifests-plugin.spec.ts gateway/vite.config.ts
git commit -m "feat(gateway): serve and emit route-scoped PWA manifests"
```

---

### Task 3: Inline manifest boot script

**Files:**
- Test: `gateway/src/test/javascript/app/manifest-boot.spec.ts`
- Modify: `gateway/src/main/webapp/index.html` (add `<script id="manifest-boot">` after `<link rel="manifest" href="/manifest.webmanifest" />`)

**Interfaces:**
- Consumes: href literals `/mfg/manifest.webmanifest` and `/manifest.webmanifest` matching `GATEWAY_MANIFEST_HREF`/`MFG_MANIFEST_HREF`.
- Produces: inline boot script behavior: after boot, `link[rel="manifest"]` href is `/mfg/manifest.webmanifest` when the first non-empty path segment is `mfg`, otherwise `/manifest.webmanifest`.

- [ ] **Step 1: Write the failing test**

Create `gateway/src/test/javascript/app/manifest-boot.spec.ts`:

```ts
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { Window } from 'happy-dom';
import { describe, expect, it } from 'vitest';

const html = readFileSync(resolve(process.cwd(), 'src/main/webapp/index.html'), 'utf8');
const scriptMatch = html.match(/<script id="manifest-boot">([\s\S]*?)<\/script>/);
const script = scriptMatch?.[1] ?? '';

function manifestHrefAfterBoot(pathname: string): string | null {
  const window = new Window({ url: `http://localhost:9000${pathname}` });
  window.document.head.innerHTML =
    '<link rel="manifest" href="/manifest.webmanifest" /><script id="manifest-boot">' +
    script +
    '</script>';
  window.eval(script);
  return window.document.head
    .querySelector('link[rel="manifest"]')
    ?.getAttribute('href') ?? null;
}

describe('manifest boot script', () => {
  it('is present in index.html with the default link', () => {
    expect(script).not.toBe('');
    expect(html).toContain('<link rel="manifest" href="/manifest.webmanifest" />');
  });

  it.each([
    ['/', '/manifest.webmanifest'],
    ['/mfg', '/mfg/manifest.webmanifest'],
    ['/mfg/', '/mfg/manifest.webmanifest'],
    ['/mfg/plan', '/mfg/manifest.webmanifest'],
    ['/mfg/browse', '/mfg/manifest.webmanifest'],
    ['/mfg/calendar?tab=1', '/mfg/manifest.webmanifest'],
    ['/mfg-extra', '/manifest.webmanifest'],
    ['/blog', '/manifest.webmanifest'],
    ['/settings#theme', '/manifest.webmanifest'],
  ])('selects the manifest for %s', (pathname, expected) => {
    expect(manifestHrefAfterBoot(pathname)).toBe(expected);
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run vitest-run --workspace gateway -- src/test/javascript/app/manifest-boot.spec.ts`
Expected: FAIL — `script` is empty / href stays `/manifest.webmanifest` for `/mfg`.

- [ ] **Step 3: Add the inline boot script to `gateway/src/main/webapp/index.html`**

Keep `<link rel="manifest" href="/manifest.webmanifest" />` as the default and add immediately after it:

```html
<script id="manifest-boot">
  (function () {
    var segment = window.location.pathname.split('/').filter(Boolean)[0];
    var href = segment === 'mfg' ? '/mfg/manifest.webmanifest' : '/manifest.webmanifest';
    var link = document.querySelector('link[rel="manifest"]');
    if (link && link.getAttribute('href') !== href) {
      link.setAttribute('href', href);
    }
  })();
</script>
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run vitest-run --workspace gateway -- src/test/javascript/app/manifest-boot.spec.ts src/test/javascript/app/document-title-boot.spec.ts`
Expected: PASS (manifest boot cases + existing title boot tests).

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/index.html gateway/src/test/javascript/app/manifest-boot.spec.ts
git commit -m "feat(gateway): select PWA manifest per route at document boot"
```

---

### Task 4: Dev/preview verification and Issue trace update

**Files:**
- Modify: Issue #98 via `node scripts/sdlc/issue.mjs update --issue 98 --comment ...` (no source files)

**Interfaces:**
- Consumes: everything from Tasks 1–3.
- Produces: recorded verification evidence in Issue #98.

- [ ] **Step 1: Dev verification (`localhost:9000`)**

Start backend (8080) and gateway Vite dev server (`npm run watch --workspace gateway` or `npm run backend:start --workspace gateway` + `npm run webapp:dev --workspace gateway`). In Chrome/Edge:
- `http://localhost:9000/` → DevTools Application → Manifest shows gateway manifest with `id`/`start_url`/`scope` `/`, icons load (200), install icon offered.
- `http://localhost:9000/mfg` → Manifest shows mfg manifest with `id`/`start_url`/`scope` `/mfg`, icons load (200), install icon offered.
- Application → Service Workers: none registered in dev.
- Network: `/manifest.webmanifest` and `/mfg/manifest.webmanifest` return JSON with `application/manifest+json`.

- [ ] **Step 2: Production preview verification**

Run `npm run build --workspace gateway`, start backend on 8080, then `npx --prefix gateway vite preview --port 9000`. Verify:
- Both manifests and `/sw.js` are served; SW registers and precache lists both manifests.
- Install from `/mfg` opens standalone at `/mfg`; install from `/` opens standalone at `/`.
- Sign in through Keycloak in the installed `/mfg` app; record whether the OAuth redirect returns to the standalone window or escapes scope.
- Logout clears SW caches (existing behaviour).

- [ ] **Step 3: Targeted formatting and diff checks**

Run on changed files only: `npx prettier --check gateway/vite.config.ts gateway/pwa/route-manifests-plugin.ts gateway/src/main/webapp/app/pwa/manifests.ts gateway/src/main/webapp/app/pwa/manifests.spec.ts gateway/src/test/javascript/app/route-manifests-plugin.spec.ts gateway/src/test/javascript/app/manifest-boot.spec.ts gateway/src/main/webapp/index.html docs/superpowers/specs/2026-12-27-route-scoped-pwa-manifests-design.md docs/adr/0006-route-scoped-pwa-manifests.md docs/superpowers/plans/2026-12-27-route-scoped-pwa-manifests.md` (write first if formatting differs) and `git diff --check`. Expected: clean.

- [ ] **Step 4: Record spec/ADR/plan links and verification evidence in Issue #98**

Run `node scripts/sdlc/issue.mjs update --issue 98 --status "In review" --comment "<verification summary + spec/ADR/plan links>"` when the PR opens (PR body includes `Closes #98`).

## Task dependency order

`1 → 2 → 3 → 4` (Task 3 only depends on the manifest href literals chosen in Task 1; Tasks 2 and 3 touch disjoint files, Task 4 verifies the combined result).
