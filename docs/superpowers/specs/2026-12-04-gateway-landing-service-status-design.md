# Gateway landing service status — design

Date: 2026-12-04
Status: proposed (awaiting approval)

## Intent

The gateway landing page ("service catalog") renders an app card for every seeded internal
service, styled identically whether or not the service is reachable. Signed-in users cannot
tell at a glance which service is up, which is registered but unhealthy, and which is not
running. The gateway admin page already shows this from Consul. The landing page should
reflect the same reality, once per page load.

## Goals

- Keep UP cards exactly as they look today.
- Render DOWN cards with a distinct "Down" treatment.
- Render NOT RUNNING cards with a distinct "Not running" treatment, different from DOWN.
- Determine status once on page load — no polling, no refresh button.
- Reuse the gateway admin page's discovery mechanism (RouteLocator + Consul health checks).

## Non-goals

- No changes to the gateway admin page or its endpoint.
- No auto-refresh, polling, or manual refresh on the landing page.
- No status for external app cards (cards without a `serviceKey`).
- No changes to route/discovery configuration, or to the app_card persistence model.

## Constraints

- `GET /api/gateway/routes` is ADMIN-only; the landing page is USER-level. The landing page
  cannot call it directly.
- Frontend is React + Redux Toolkit + axios, tested with Vitest; no react-query.
- Every UI string must come from an i18n key, not hardcoded text.
- Status must be conveyed by text/badge, not colour alone.

## Approaches considered

- **A — lean status endpoint (chosen).** New USER-level `GET /api/gateway/service-status`
  returning only `{ serviceId, status }`, sharing status computation with the admin page.
  Least data exposure, one source of truth, no polling.
- **B — relax `api/gateway/routes` to USER.** No new backend code, but exposes instance
  host/port/metadata to every signed-in user and couples landing to an admin endpoint.
- **C — embed status in the app-card feed.** One fetch, but mixes the generated persistence
  entity with runtime discovery and recomputes on every pagination.

## Chosen design (A)

### Backend

- Extract the existing route → instance status logic from `GatewayResource.toRouteVM` into a
  shared service used by both endpoints, so the admin page and landing page cannot drift.
- Add `GET /api/gateway/service-status`, secured for authenticated users (USER and ADMIN).
  Response: list of `{ serviceId, status }` for the routed services (the gateway's own
  application is excluded, as today). No instance metadata is returned.
- Status rule per serviceId:
  - `UP` — at least one instance and every Consul health check reports `passing`.
  - `DOWN` — service is routed/registered but has failing checks, or has zero instances.
- A service absent from the response is not running. This is the landing-card set minus the
  gateway-page set, exactly as requested.

### Frontend

- Landing performs a single `axios.get('api/gateway/service-status')` on mount (small local
  hook, e.g. `useServiceStatus`), builds a case-insensitive `serviceKey → status` map.
- On fetch error, degrade gracefully: render every card as today (never falsely mark
  everything "not running").
- Thread the looked-up status into `AppCard` as a prop. Only internal cards (those with a
  `serviceKey`) receive a status; external cards are untouched.
- Card states:
  - **UP / unknown** — current markup unchanged.
  - **DOWN** — `app-card--down` modifier: red-tinted border and a red "Down" pill; card
    remains clickable.
  - **NOT RUNNING** — `app-card--not-running` modifier: desaturated/dashed card and a grey
    "Not running" pill; the open link is disabled (no href, `aria-disabled`).
- Add i18n keys (e.g. `landing.card.status.down`, `landing.card.status.notRunning`) to the
  landing i18n files.

## Testing

- Backend: unit tests for the shared status computation (all passing → UP; failing check →
  DOWN; zero instances → DOWN) and for the new endpoint's authority.
- Frontend (Vitest): `AppCard` renders unchanged for UP, shows the Down pill/modifier, shows
  the not-running pill and a disabled link; the hook fetches exactly once on mount (no
  polling); error path leaves cards unchanged.

## Left to the builder

Exact shared-service class/package and DTO names, the thunk-vs-hook placement, CSS token
names, and the full list of locale files touched.
