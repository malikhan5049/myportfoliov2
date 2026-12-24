# orders/AGENTS.md

## Role

Microservice behind the gateway. Owns `Order`. Port 8083 (webapp dev server 9003); persists to PostgreSQL through R2DBC.

## Structure map

- `src/main/java` — Spring WebFlux backend.
- `src/main/webapp` — React frontend (Vitest unit tests).
- `src/main/resources/config/` — per-profile configuration.
- `src/main/resources/config/liquibase/` — all schema changes; `master.xml` registry.
- `build.gradle` — Gradle build; `gradle/` holds the wrapper. `src/test` — backend tests.

## Commands

Run from the repo root; `--workspace orders` scopes each command to this app.

- `npm run watch --workspace orders` — webapp dev server plus the backend.
- `npm run backend:unit:test --workspace orders` — backend unit tests (no Docker required).
- `npm run backend:integration:test --workspace orders` — optional backend integration tests (Testcontainers; Docker required).
- `npm run webapp:test --workspace orders` — frontend unit tests.
- `npm run e2e:headless --workspace orders` — Cypress e2e run, headless.
- `npm run docker:db:up --workspace orders` — start PostgreSQL from `src/main/docker/postgresql.yml`.

## Gotchas

- Backend integration tests use PostgreSQL Testcontainers, so Docker must be running before `backend:integration:test` (unit tests need no Docker).
- **Liquibase:** schema changes live in `src/main/resources/config/liquibase/` and are registered in `master.xml`. Changelogs are date-prefixed (`yyyyMMddHHmmss_description.xml`); no raw SQL outside changelogs.
- No Neo4j or MongoDB here — persistence is PostgreSQL only, like `gateway`.
- `ci:server:await` waits on the gateway (port 8080), not this app's own port, because the readiness endpoint is proxied through the gateway. It polls `/services/orders/management/health/readiness`.
- A browser document request to this app's own port 302-redirects to `<app.gateway.url>/orders` when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); `/api`, `/management` and `/v3/api-docs` are never redirected, and protected API calls without a bearer token return 401.
