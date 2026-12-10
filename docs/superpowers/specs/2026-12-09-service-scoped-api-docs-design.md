# Service-scoped API docs in the gateway shell

- **Date:** 2026-12-09
- **Status:** proposed
- **Scope:** gateway webapp only — `shared/layout/menus/admin.tsx`,
  `modules/administration/docs/docs.tsx`, `swagger-ui/index.html`, plus tests

## Intent

On a microservice route (`/store`, `/blog`, `/orders`, `/payments`) the sidebar's
**Administration → API** item must open Swagger UI scoped to that service: the "Select a
definition" dropdown should list only that service's groups (for store, its `default` and
`management` definitions), the same list the service's own docs page shows. On gateway routes
the item keeps today's behaviour and lists every registered service's definitions.

## Why it is wrong today

`/admin/docs` is a React route (`app/modules/administration/index.tsx`) rendering
`docs.tsx`, which iframes `../swagger-ui/index.html`. The gateway's copy of that page asks
`/management/health/discoveryComposite` for every registered Consul service and builds one
definition per service from `/services/<service>/management/jhiopenapigroups`, so the
dropdown is platform-wide no matter which page the user came from. Each microservice ships a
pinned copy (`const servicePath = '/services/store';`) and therefore only ever shows its own
groups.

The gateway backend already proxies `/services/<name>/**` to the owning service (Consul
discovery locator, `StripPrefix=2`), and `/admin/docs` is already admin-only via
`PrivateRoute`. No backend or security change is needed.

## Goals

- `/store` → API opens docs whose dropdown lists only store's definitions.
- Same for `blog`, `orders`, `payments`.
- `/admin/docs` without a scope keeps the current platform-wide list.
- A hand-edited URL cannot push an arbitrary value into the iframe or the docs page.

## Non-goals

- No change to the four microservices' own `swagger-ui/index.html` or their admin menus.
- No new backend route, controller or security matcher.
- No new React route.

## Constraints

- `swagger-ui/index.html` is a plain static file copied by Vite; no TypeScript, no bundler
  imports, no test harness of its own.
- The docs page is only reachable by admins, so the proxied `/services/<name>/...` calls are
  authenticated as today.
- The gateway image bakes the webapp into the jar, so the change only appears after
  `npm run java:docker:gateway` + `docker compose ... up -d gateway`.

## Approaches

- **A (chosen): optional `?service=<name>` on the existing route.** Service pages link to
  `/admin/docs?service=store`; the docs component forwards the param to the iframe, and the
  Swagger page pins itself to `/services/<name>` when it sees a known value. One page, one
  code path, gateway behaviour unchanged.
- **B: dedicated path route `/admin/docs/<name>`.** Same page change, cleaner URL, but adds a
  second route entry and a param source to keep in sync.
- **C: one pinned Swagger page per service in the gateway.** Rejected: four near-identical
  copies that drift, and a build step to keep them aligned.

## Design

1. **`gateway/src/main/webapp/swagger-ui/index.html`**
   - Read `service` from `new URLSearchParams(window.location.search)`.
   - If it is one of `blog`, `store`, `orders`, `payments`, set
     `servicePath = '/services/' + service` and use the service-scoped discovery already
     proven in `store/src/main/webapp/swagger-ui/index.html`: groups from
     `${servicePath}/management/jhiopenapigroups`, then `${servicePath}/v3/api-docs` as a
     single default entry, then the page's existing failure message.
   - If the param is absent or not a known service, keep the current
     `discoveryComposite` enumeration unchanged.
2. **`gateway/src/main/webapp/app/modules/administration/docs/docs.tsx`**
   - Read the `service` search param with the router's search-param hook.
   - Pass a validated value to the iframe as `../swagger-ui/index.html?service=<name>`.
   - With no valid param, the iframe src stays exactly as it is today.
3. **`gateway/src/main/webapp/app/shared/layout/menus/admin.tsx` and `header/header.tsx`**
   - The entities and administration menus share one in-memory scope from `useEntitiesScope`: a
     click inside `#entity-menu` inherits gateway context onto the service route it opens, and
     visiting a gateway route releases it. Administration item visibility (full gateway list vs.
     API-only) and the API docs link follow that shared scope, not the raw route — gateway
     context keeps `/admin/docs`, service context links to
     `/admin/docs?service=<activeService>`.
   - `?service=` docs validation and the swagger-ui scoping stay URL/param based and are
     unaffected by the in-memory menu scope.
4. **Validation** reuses the existing `getActiveService` helper from
   `shared/layout/menus/active-service.ts`, so only the four known keys are ever honoured.

## Risks

- The static page has no unit tests. Mitigated by testing the two React seams (menu href per
  scope, docs iframe src per param) and checking the page manually after an image rebuild.
- Swagger group names come from each service's `jhiopenapigroups`; the dropdown labels are
  therefore service-owned text, not hardcoded in the gateway.
- A crafted `?service=` value is rejected by the known-service validation.

## Verification

- `npm run webapp:test --workspace gateway` (includes `microfrontend-wiring.spec.ts`)
- `npx prettier --check` and `npx eslint` on the changed webapp directories
- `npm run webapp:build --workspace gateway`
- Manual, after `npm run java:docker:gateway` and recreating the gateway container: open
  `/store`, click Administration → API, confirm the dropdown lists only store definitions;
  then open `/admin/docs` and confirm the platform-wide list is unchanged.
