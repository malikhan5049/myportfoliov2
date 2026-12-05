# gateway/AGENTS.md

## Role

Gateway app and microfrontend shell for `blog`, `store`, `orders` and `payments`. Port 8080 (webapp dev server 9000); backed by PostgreSQL — the only SQL database in the repo.

## Structure map

- `src/main/java` — Spring WebFlux / Spring Cloud Gateway backend.
- `src/main/webapp` — React microfrontend shell (Vitest unit tests).
- `src/main/resources/config/application-*.yml` — per-profile configuration.
- `src/main/resources/config/liquibase/` — all schema changes; `master.xml` registry.
- `build.gradle` — Gradle build; `gradle/` holds the wrapper. `src/test` — backend tests.

## Commands

Run from the repo root; `--workspace gateway` scopes each command to this app.

- `npm run watch --workspace gateway` — webapp dev server plus the backend.
- `npm run backend:unit:test --workspace gateway` — backend unit and integration tests.
- `npm run webapp:test --workspace gateway` — frontend unit tests.
- `npm run e2e:headless --workspace gateway` — Cypress e2e run, headless.
- `npm run docker:db:up --workspace gateway` — start PostgreSQL from `src/main/docker/postgresql.yml`.

## Gotchas

- **Liquibase:** add a new date-prefixed changelog named `yyyyMMddHHmmss_description.xml` and register it in `master.xml`. No raw SQL outside changelogs.
- **Routing:** Spring Cloud Gateway routes to `blog`, `store`, `orders` and `payments` through Consul. Readiness of the microservices is checked through the gateway at `/services/blog/management/health/readiness`, `/services/store/management/health/readiness`, `/services/orders/management/health/readiness` and `/services/payments/management/health/readiness`. The `ci:server:await` script in each microservice polls those gateway paths on port 8080 — which is why their `package.json` names port 8080 even though their own backends use 8081, 8082, 8083 and 8084.
- **Microfrontends:** every remote registered in `src/main/webapp/app/index.tsx` must also be routed in `app/routes.tsx` (before the catch-all) and loaded in `app/shared/layout/menus/entities.tsx`; `src/test/javascript/app/microfrontend-wiring.spec.ts` fails when one is missing.
