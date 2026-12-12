# Service-scoped API docs Implementation Plan

## Superseded constraints

The branch also carries backend, security and route changes that this plan predates: the
microservice `SpaWebFilter` gateway redirect, the `SecurityConfiguration` constructor arguments and
the `routes.tsx` landing remotes. It also edits
`gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`. The plan's "No backend, security,
Liquibase or route changes." and "Do not edit
`gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`." constraints under *Global
Constraints* therefore no longer describe this branch. The tasks below are unchanged.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On a microservice route, Administration → API opens Swagger UI scoped to that service, so "Select a definition" lists only that service's groups; gateway routes keep the platform-wide list.

**Architecture:** The docs route keeps its single page and iframe. A validated `?service=<name>` query parameter travels menu link → docs page → static Swagger page, where it pins definition discovery to `/services/<name>/...`. No new route, no backend change.

**Tech Stack:** React 19 + `react-router` 8.3.1 (Vitest, Testing Library), Vite static copy of `src/main/webapp/swagger-ui/index.html`, Spring Cloud Gateway proxy.

**Spec:** `docs/superpowers/specs/2026-12-09-service-scoped-api-docs-design.md`

## Global Constraints

- Work only in `V:\Dev\Projects\myportfoliov2.worktrees\fix\docker-compose-runtime` (already-isolated worktree on `fix/docker-compose-runtime`). Never touch the main checkout.
- Only the four microservice names `blog`, `store`, `orders`, `payments` may scope docs. `gateway`, unknown values and absent values must keep today's behaviour exactly.
- All router imports come from `'react-router'` (not `react-router-dom`).
- No new dependencies. No backend, security, Liquibase or route changes.
- Do not edit `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`.
- Every new UI string would need an i18n key — this change adds no UI strings (existing labels reused).
- Only stage the files named by a task. The worktree also holds unrelated uncommitted docker-compose work; never `git add -A` and never commit without the user's confirmation (see Task 5).

## Review Focus

- `?service=` absent, empty or unknown must render the platform-wide list, byte-for-byte as before.
- A hand-typed `?service=<anything>` must not be interpolated into the iframe `src` or the docs URLs unless it is one of the four known names.
- Scoped page opened by a non-admin: the proxied `/services/<name>/management/jhiopenapigroups` call 401s and the page must show the failure message, not the gateway's own definitions.
- A service that publishes no `jhiopenapigroups`: the scoped page falls back to that service's default `/services/<name>/v3/api-docs`, never the gateway's `/v3/api-docs`.
- Direct visit to `/admin/docs` (bookmark, docs link elsewhere) keeps the all-services dropdown.

---

### Task 1: Microservice-name guard

**Files:**

- Modify: `gateway/src/main/webapp/app/shared/layout/menus/active-service.ts`
- Test: `gateway/src/main/webapp/app/shared/layout/menus/active-service.spec.ts`

**Interfaces:**

- Consumes: existing `ActiveService`, `MICROSERVICE_ROUTES`, `getActiveService`.
- Produces: `export type MicroserviceName = 'blog' | 'store' | 'orders' | 'payments';` and
  `export const isMicroserviceName = (value: string | null | undefined): value is MicroserviceName`.

- [ ] **Step 1: Write the failing tests**

Append to `active-service.spec.ts` (match its existing `describe`/import style; add `isMicroserviceName` to the import from `./active-service`):

```ts
describe('isMicroserviceName', () => {
  it.each(['blog', 'store', 'orders', 'payments'])('accepts %s', name => {
    expect(isMicroserviceName(name)).toBe(true);
  });

  it.each(['gateway', '', 'consul', '/store', 'store ', null, undefined])('rejects %s', value => {
    expect(isMicroserviceName(value)).toBe(false);
  });
});
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npx vitest run src/main/webapp/app/shared/layout/menus/active-service.spec.ts --coverage=false` from `gateway/`
Expected: FAIL — `isMicroserviceName` is not exported.

- [ ] **Step 3: Implement the guard**

In `active-service.ts`, replace the union declaration with:

```ts
export type MicroserviceName = 'blog' | 'store' | 'orders' | 'payments';
export type ActiveService = 'gateway' | MicroserviceName;
```

Type `MICROSERVICE_ROUTES` as `readonly MicroserviceName[]` and add, below `getActiveService`:

```ts
/** True only for the four remote-owned route prefixes, for values that can also be absent or user-supplied. */
export const isMicroserviceName = (value: string | null | undefined): value is MicroserviceName =>
  typeof value === 'string' && (MICROSERVICE_ROUTES as readonly string[]).includes(value);
```

`getActiveService` keeps its current implementation and default `'gateway'`.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npx vitest run src/main/webapp/app/shared/layout/menus/active-service.spec.ts --coverage=false` from `gateway/`
Expected: PASS, including the 12 existing route-matching tests.

- [ ] **Step 5: Leave the change in the working tree**

Do not stage or commit — the worktree still holds the user's unrelated docker-compose work.

---

### Task 2: Scoped link in the admin menu

**Files:**

- Modify: `gateway/src/main/webapp/app/shared/layout/menus/admin.tsx:32-53`
- Modify: `gateway/src/main/webapp/app/shared/layout/header/header.tsx:74-77`
- Test: `gateway/src/main/webapp/app/shared/layout/menus/admin.spec.tsx`

**Interfaces:**

- Consumes: `MicroserviceName`, `isMicroserviceName` from Task 1.
- Produces: `IAdminMenuProps` gains `service?: MicroserviceName`; service scope renders `to={/admin/docs?service=<service>}`. `header.tsx` passes the shared menu scope from `useEntitiesScope` (the same in-memory scope the entities menu uses), not the raw route, so administration keeps gateway context after an entities-menu click and only falls back to a service scope on a direct visit.

- [ ] **Step 1: Write the failing tests**

In `admin.spec.tsx`, add `import { MicroserviceName } from './active-service';`, change the helper to accept the service and add the assertions:

```tsx
const renderMenu = (scope?: AdminMenuScope, showOpenAPI = true, service?: MicroserviceName) =>
  render(
    <MemoryRouter>
      <AdminMenu showOpenAPI={showOpenAPI} scope={scope} service={service} />
    </MemoryRouter>,
  );
```

Add to the `AdminMenu` describe:

```tsx
it('links service scope to the scoped docs page', () => {
  const { container } = renderMenu('service', true, 'store');

  expect(container.querySelector('a[href="/admin/docs?service=store"]')).not.toBeNull();
  expect(container.querySelector('a[href="/admin/docs"]')).toBeNull();
});

it('keeps the gateway docs link when service scope has no service name', () => {
  const { container } = renderMenu('service');

  expect(container.querySelector('a[href="/admin/docs"]')).not.toBeNull();
});
```

Leave the existing three tests intact; the `service` argument defaults to `undefined`, so they keep passing.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npx vitest run src/main/webapp/app/shared/layout/menus/admin.spec.tsx --coverage=false` from `gateway/`
Expected: FAIL — `service` is not a known prop and the scoped href is missing.

- [ ] **Step 3: Implement the scoped href**

In `admin.tsx`:

```tsx
import { MicroserviceName } from './active-service';

const openAPIItem = (service?: MicroserviceName) => (
  <MenuItem icon="book" to={service ? `/admin/docs?service=${service}` : '/admin/docs'}>
    <Translate contentKey="global.menu.admin.apidocs">API</Translate>
  </MenuItem>
);
```

Add `service?: MicroserviceName;` to `IAdminMenuProps` (with a one-line doc comment saying it is the remote owning the route) and change the component body:

```tsx
export const AdminMenu = ({ showOpenAPI, scope = 'gateway', service }: IAdminMenuProps) => (
  <NavDropdown icon="users-cog" name={translate('global.menu.admin.main')} id="admin-menu" data-cy="adminMenu">
    {scope === 'gateway' && adminMenuItems()}
    {showOpenAPI && openAPIItem(scope === 'service' ? service : undefined)}
  </NavDropdown>
);
```

In `header.tsx`, derive the administration scope from the shared `useEntitiesScope` scope (the
entities menu already uses it), so an entities-menu click keeps gateway context:

```tsx
const { scope: menuScope, onMenuNavigation } = useEntitiesScope(pathname);
const isServiceScope = menuScope !== 'gateway';

<AdminMenu
  showOpenAPI={props.isOpenAPIEnabled}
  scope={isServiceScope ? 'service' : 'gateway'}
  service={isServiceScope && isMicroserviceName(menuScope) ? menuScope : undefined}
/>;
```

(extend the existing `import { getActiveService } from '../menus/active-service';` to include `isMicroserviceName`; `getActiveService` is no longer needed in `header.tsx` once the scope comes from the hook.)

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npx vitest run src/main/webapp/app/shared/layout/menus src/main/webapp/app/shared/layout/header --coverage=false` from `gateway/`
Expected: PASS — admin.spec.tsx (5 tests), entities.spec.tsx (3), active-service.spec.ts (14), header.spec.tsx (5).

- [ ] **Step 5: Leave the change in the working tree**

Do not stage or commit.

---

### Task 3: Docs page forwards the scope

**Files:**

- Modify: `gateway/src/main/webapp/app/modules/administration/docs/docs.tsx`
- Test: `gateway/src/main/webapp/app/modules/administration/docs/docs.spec.tsx` (new)

**Interfaces:**

- Consumes: `isMicroserviceName` from Task 1; router hook `useSearchParams` from `'react-router'`.
- Produces: iframe `src` = `../swagger-ui/index.html?service=<name>` for a valid `service` param; unchanged `../swagger-ui/index.html` otherwise.

- [ ] **Step 1: Write the failing test**

Create `docs.spec.tsx`:

```tsx
import { describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';

import DocsPage from './docs';

const iframeSrc = (entry: string) => {
  const { container } = render(
    <MemoryRouter initialEntries={[entry]}>
      <DocsPage />
    </MemoryRouter>,
  );
  return container.querySelector('iframe')?.getAttribute('src');
};

describe('DocsPage', () => {
  it('keeps the shared Swagger page without a service parameter', () => {
    expect(iframeSrc('/admin/docs')).toBe('../swagger-ui/index.html');
  });

  it('forwards a known service to the Swagger page', () => {
    expect(iframeSrc('/admin/docs?service=store')).toBe('../swagger-ui/index.html?service=store');
  });

  it('ignores an unknown service value', () => {
    expect(iframeSrc('/admin/docs?service=consul')).toBe('../swagger-ui/index.html');
    expect(iframeSrc('/admin/docs?service=gateway')).toBe('../swagger-ui/index.html');
  });
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx vitest run src/main/webapp/app/modules/administration/docs/docs.spec.tsx --coverage=false` from `gateway/`
Expected: FAIL — the iframe src never contains `?service=`.

- [ ] **Step 3: Implement the forwarding**

Rewrite `docs.tsx`:

```tsx
import './docs.scss';

import React from 'react';
import { useSearchParams } from 'react-router';

import { isMicroserviceName } from 'app/shared/layout/menus/active-service';

const DocsPage = () => {
  const [searchParams] = useSearchParams();
  const service = searchParams.get('service');
  const src = isMicroserviceName(service) ? `../swagger-ui/index.html?service=${service}` : '../swagger-ui/index.html';

  return (
    <div>
      <iframe src={src} width="100%" height="800" title="Swagger UI" seamless style={{ border: 'none' }} data-cy="swagger-frame" />
    </div>
  );
};

export default DocsPage;
```

Keep every existing iframe attribute (`width`, `height`, `title`, `seamless`, `style`, `data-cy`) exactly as they are.

- [ ] **Step 4: Run the test to verify it passes**

Run: `npx vitest run src/main/webapp/app/modules/administration/docs/docs.spec.tsx --coverage=false` from `gateway/`
Expected: PASS — 3 tests.

- [ ] **Step 5: Leave the change in the working tree**

Do not stage or commit.

---

### Task 4: Pin the Swagger page to the requested service

**Files:**

- Modify: `gateway/src/main/webapp/swagger-ui/index.html:46-99,143-151`
- Test: `gateway/src/test/javascript/app/swagger-ui-docs-scope.spec.ts` (new)

**Interfaces:**

- Consumes: the `?service=` parameter written by Task 3.
- Produces: `getScopedService(): string | null` and `fetchServiceUrls(service, axiosConfig, baseUrl): Promise<{name: string, url: string}[]>` inside the page's inline script; the unscoped path (`fetchUrls`) is untouched.

- [ ] **Step 1: Write the failing contract test**

Create `gateway/src/test/javascript/app/swagger-ui-docs-scope.spec.ts`:

```ts
import fs from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

const html = fs.readFileSync(path.resolve(process.cwd(), 'src/main/webapp/swagger-ui/index.html'), 'utf8');

describe('gateway swagger-ui docs scoping', () => {
  it('reads the service scope from the query string', () => {
    expect(html).toContain(`new URLSearchParams(window.location.search).get('service')`);
  });

  it('only accepts the four remote names', () => {
    expect(html).toContain(`const SCOPED_SERVICES = ['blog', 'store', 'orders', 'payments'];`);
    expect(html).toContain('SCOPED_SERVICES.includes(value) ? value : null');
  });

  it('builds scoped definition URLs under the service proxy', () => {
    expect(html).toContain('const servicePath = `/services/${service}`;');
    expect(html).toContain('`${servicePath}/management/jhiopenapigroups`');
    expect(html).toContain('`${servicePath}/${baseUrl}/${group}`');
    expect(html).toContain('`${servicePath}/${baseUrl}`');
  });

  it('keeps the platform-wide discovery path for unscoped visits', () => {
    expect(html).toContain(`axios.get('/management/health/discoveryComposite', axiosConfig)`);
    expect(html).toContain('fetchUrls(serverBaseUri, axiosConfig, baseUrl)');
  });
});
```

(These assertions are the contract; do not weaken them. If the script shape has to differ, change the assertion and the script together in the same step.)

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx vitest run src/test/javascript/app/swagger-ui-docs-scope.spec.ts --coverage=false` from `gateway/`
Expected: FAIL on all four assertions (nothing in the page reads `service`).

- [ ] **Step 3: Implement the scoped branch**

In `swagger-ui/index.html`, keep `fetchUrls`, `sortUrls`, `compareUrls`, `initializeSwaggerUI` unchanged, and add before `fetchUrls`:

```js
const SCOPED_SERVICES = ['blog', 'store', 'orders', 'payments'];

function getScopedService() {
  const value = new URLSearchParams(window.location.search).get('service');
  return SCOPED_SERVICES.includes(value) ? value : null;
}

// Mirrors the microservice docs pages: only this service's groups, then its default document.
// The gateway's own /v3/api-docs is deliberately not a fallback here.
async function fetchServiceUrls(service, axiosConfig, baseUrl) {
  const servicePath = `/services/${service}`;

  try {
    const response = await axios.get(`${servicePath}/management/jhiopenapigroups`, axiosConfig);
    if (Array.isArray(response.data) && response.data.length > 0) {
      return response.data.map(({ group, description }) => ({
        name: description,
        url: `${servicePath}/${baseUrl}/${group}`,
      }));
    }
  } catch (error) {
    console.error(`Failed to fetch API docs groups from ${servicePath}/management/jhiopenapigroups`, error);
  }

  try {
    const response = await axios.get(`${servicePath}/${baseUrl}`, axiosConfig);
    if (response.data && response.data.openapi) {
      return [{ name: `${service} (default)`, url: `${servicePath}/${baseUrl}` }];
    }
    console.error(`Ignoring non-OpenAPI response from ${servicePath}/${baseUrl}`);
  } catch (error) {
    console.error(`Failed to fetch API docs from ${servicePath}/${baseUrl}`, error);
  }

  return [];
}
```

Replace `globalThis.onload` with:

```js
globalThis.onload = async function () {
  const baseUrl = 'v3/api-docs';
  const serverBaseUri = document.baseURI.replace('swagger-ui/', '');
  const axiosConfig = createAxiosConfig(serverBaseUri);
  const scopedService = getScopedService();

  if (scopedService) {
    const urls = await fetchServiceUrls(scopedService, axiosConfig, baseUrl);
    if (urls.length === 0) {
      document.getElementById('swagger-ui').textContent =
        'Failed to load the OpenAPI specification. Sign in as an administrator and reload.';
      return;
    }
    const sortedUrls = sortUrls(urls);
    initializeSwaggerUI(sortedUrls, sortedUrls[0].url);
    return;
  }

  const urls = await fetchUrls(serverBaseUri, axiosConfig, baseUrl);
  const sortedUrls = sortUrls(urls);

  initializeSwaggerUI(sortedUrls, baseUrl);
};
```

- [ ] **Step 4: Run the contract test and the build**

Run: `npx vitest run src/test/javascript/app/swagger-ui-docs-scope.spec.ts --coverage=false` from `gateway/`
Expected: PASS — 4 tests.

Run: `npm run webapp:build --workspace gateway` from the repo root
Expected: build succeeds and Vite still reports the `swagger-ui` static-copy items.

- [ ] **Step 5: Leave the change in the working tree**

Do not stage or commit.

---

### Task 5: Whole-branch verification

**Files:** none created or modified.

**Interfaces:**

- Consumes: all four tasks.

- [ ] **Step 1: Formatting and lint on the changed areas**

Run from `gateway/`:
`npx prettier --check src/main/webapp/app/shared/layout src/main/webapp/app/modules/administration`
If it reports files, run `npx prettier --write` on exactly those files and re-check.
Then run: `npx eslint src/main/webapp/app/shared/layout src/main/webapp/app/modules/administration`
Expected: no errors (pre-existing warnings in `app/entities/menu.tsx` / `app/entities/routes.tsx` are allowed).

- [ ] **Step 2: Full gateway webapp suite**

Run from the repo root: `npm run webapp:test --workspace gateway`
Expected: exit 0; every existing suite still passes plus `docs.spec.tsx` (3 tests) and `swagger-ui-docs-scope.spec.ts` (4 tests). `microfrontend-wiring.spec.ts` still 17/17. Report the actual file and test counts.

- [ ] **Step 3: Build**

Run from the repo root: `npm run webapp:build --workspace gateway`
Expected: Vite build succeeds.

- [ ] **Step 4: Report, do not commit**

Summarise the commands and their real output. Do **not** commit or push: the worktree already carries the sidebar-scoping change and unrelated docker-compose work, and the user has not chosen a commit boundary. Ask which files belong in the commit / PR.

- [ ] **Step 5: Manual check after the image rebuild (user-facing)**

Run from the repo root: `npm run java:docker:gateway`, then `docker compose -f docker-compose/docker-compose.yml up -d gateway`.
Then open `http://localhost:8080/store` → Administration → API: the dropdown lists only store definitions. Open `http://localhost:8080/blog` and confirm the blog list, then `http://localhost:8080/admin/docs` and confirm the platform-wide list is unchanged.
