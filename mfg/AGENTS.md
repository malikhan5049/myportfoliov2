# mfg/AGENTS.md

## Role

Microservice behind the gateway. Owns the finance-companion domain: offers, merchants, branches, card products, commitments and the savings ledger. Port 8085 (webapp dev server 9005); persists to PostgreSQL **with PostGIS** through R2DBC.

## Structure map

- `src/main/java` — Spring WebFlux backend; fifteen entities behind generated REST resources (`/api/**`), admin-only by design (D14).
- `src/main/webapp` — React frontend, a federation remote of the gateway shell (never a gateway itself). Entity screens are the generator's; product screens arrive in Plan 3.
- `src/main/resources/config/` — per-profile configuration.
- `src/main/resources/config/liquibase/` — all schema changes; `master.xml` registry.
- `src/main/docker/postgresql.yml` — the PostGIS container and its `postgis-init.sql`.
- `mfg.jdl` — the generation record. **Never re-apply it over generated code**; entities added later are created with `npx jhipster entity <Name>` inside `mfg/`.
- `build.gradle` — Gradle build; `gradle/` holds the wrapper. `src/test` — backend tests.

## Commands

Run from the repo root; `--workspace mfg` scopes each command to this app.

- `npm run watch --workspace mfg` — webapp dev server plus the backend.
- `npm run backend:unit:test --workspace mfg` — backend unit and integration tests.
- `npm run webapp:test --workspace mfg` — frontend unit tests.
- `npm run e2e:headless --workspace mfg` — Cypress e2e run, headless.
- `npm run docker:db:up --workspace mfg` — start the PostGIS container from `src/main/docker/postgresql.yml`.

## Gotchas

- **PostGIS, not plain PostgreSQL.** `postgis/postgis:18-3.6` is the only Postgres 18 tag that resolves; the dev container, the compose block and `DatabaseTestcontainer` must all use it. Testcontainers refuses a foreign image name unless the container declares `asCompatibleSubstituteFor("postgres")` — without it every integration test fails with "Failed to verify that image is a compatible substitute". `PostgisAvailabilityTest` proves the extension and SRID 4326 are really present; keep it.
- **Host database port is 5435**, the next free port after the gateway, orders and payments datastores. The local JDBC/R2DBC URLs in `application-dev.yml`, `application-prod.yml` and `gradle/liquibase.gradle` use it; container-internal URLs keep `5432`. Host ports are machine-global — a datastore container from another worktree can hold one — so derive it, never count apps: `node scripts/verify-datastore-ports.mjs --next postgresql --app mfg`.
- **Backend integration tests use Testcontainers**, so Docker must be running before `backend:unit:test`.
- **Liquibase:** schema changes live in `src/main/resources/config/liquibase/` and are registered in `master.xml`. Changelogs are date-prefixed (`yyyyMMddHHmmss_description.xml`); no raw SQL outside changelogs.
- **Arabic is `ar-ly`.** JHipster 9.4.0 ships no bare `ar` locale; `ar-ly` is the only Arabic bundle and it carries the RTL flag, so `translation.ts` flips `dir="rtl"` on it. `enableTranslation: true` in `.yo-rc.json` is load-bearing: with it absent (the generator's default when unset) the JDL path silently emits **only the native language** and every `ar-ly` file disappears.
- **`devServerPort` is not a JDL token.** The port lives in `.yo-rc.json` and comes from `npx jhipster app --dev-server-port 9005`. Adding it to `mfg.jdl` is a parse error.
- **JDL relationship syntax:** `A{b required} to B{aList}`. The parenthesised form `b(required)` means "use `required` as the display field", not a validation, and produces a DTO mapper that fails to render.
- **No card secrets, ever.** Card product name, network and tier only; never a card number, expiry or CVV, and no column for them (design D13).
- `ci:server:await` waits on the gateway (port 8080), not this app's own port, because the readiness endpoint is proxied through the gateway. It polls `/services/mfg/management/health/readiness`.
- A browser document request to this app's own port 302-redirects to `<app.gateway.url>/mfg` when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); `/api`, `/management` and `/v3/api-docs` are never redirected, and protected API calls without a bearer token return 401.
- **Swagger assets** are copied by `viteStaticCopy` in `vite.config.ts`; the page scopes itself to `/services/mfg/**` so it lists this service's API rather than every service's (defect #4 in `GENERATED-CODE-DEFECTS.md`).
