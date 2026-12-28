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
- `npm run backend:unit:test --workspace mfg` — backend unit tests (no Docker required).
- `npm run backend:integration:test --workspace mfg` — optional backend integration tests (Testcontainers; Docker required).
- `npm run webapp:test --workspace mfg` — frontend unit tests.
- `npm run e2e:headless --workspace mfg` — Cypress e2e run, headless.
- `npm run docker:db:up --workspace mfg` — start the PostGIS container from `src/main/docker/postgresql.yml`.

## Data import

- Offers enter the database through `OfferImportService` only. Three allowed triggers exist and all call it: `POST /api/admin/offers/import` (multipart, admin), `.\gradlew.bat bootRun --args='--mfg.import.dir=<dir>'` (`OfferImportRunner`, a bean that exists only while that property is set), and the DB-locked hourly `OfferLifecycleScheduler` (file-drop CSV; see `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`). Never add any other schedule, a Liquibase fixture or a direct insert path. The runner exits 0 when it imported or withdrew at least one offer and 1 only when it changed nothing or threw — a rejected row is a data-quality signal in the report, not a failed run, because the shipped seed rejects one row on purpose. Imports are serialized by a PostgreSQL advisory lock, and each offer's upsert + child replacement is one transaction. The file-drop handoff is atomic: the scheduler ingests `<mfg.lifecycle.drop-directory>/offers.csv` only while the ready marker `offers.csv.ready` also exists as a regular file; a `SUCCEEDED` ingestion deletes only the marker (keeping `offers.csv`), while a `FAILED` outcome or error keeps the marker for the next retry. Reconciliation takes the same import advisory lock, so it never races an admin, CLI or scheduled import. Configured live source adapters (`mfg.sources.<sourceId>`, bound by `OfferSourcesProperties`) run inside that same hourly `OfferLifecycleScheduler`/`OfferLifecycleService` pass after the file-drop CSV and before reconciliation — no new schedule — and call `OfferImportService` like the other triggers.
- **Live sources are configured in `application.yml` and enabled per profile.** The eight entries are `couponsradar`, `ksavoucherbank`, `ksavouchercodes`, `sauditawfeer`, `couponkhassm`, `oroodtoday`, `saudioffers` and `saudicaroffers` (each `mfg.sources.<key>` has `type`, `url`, `timeout`, `priority`, `license`, `attribution-url`, optional `markets` and `max-bytes`). The base profile keeps every source `enabled: false`, so tests and other profiles never reach the network; `application-dev.yml` and `application-prod.yml` enable each one with an env kill switch `${MFG_SOURCES_<KEY>_ENABLED:true}` (`COUPONSRADAR`, `KSAVOUCHERBANK`, `KSAVOUCHERCODES`, `SAUDITAWFEER`, `COUPONKHASSM`, `OROODTODAY`, `SAUDIOFFERS`, `SAUDICAROFFERS`). URLs and attribution URLs likewise accept `MFG_SOURCES_<KEY>_URL` / `MFG_SOURCES_<KEY>_ATTRIBUTION_URL` overrides. Tests stay offline against classpath fixtures under `src/test/resources/fixtures/offers/`, never live feeds.
- The upsert key is `(source_id, offer_key)`, enforced by `ux_offer__source_id_offer_key`. Each adapter declares a `SourceDescriptor` whose `sourceId` (uppercase) names its source; re-running an import updates rows and never creates a second copy.
- **No offer is servable without `source_url` and `last_verified_at`.** Both are `NOT NULL`, both are rejected by `CsvOfferSourceAdapter` before the database sees them, and both are selected and returned in every search result. `source_url` remains a write-time guarantee only; CORE serving queries also require `last_verified_at >= now UTC - freshness-ttl-days` (7 days default, `mfg.lifecycle.freshness-ttl-days`), so a no-window or open-ended offer does not stay servable forever.
- No `offer` row is deleted. A row missing from a run becomes `status = WITHDRAWN` and stamps `withdrawn_at`, scoped to the source ids present in that run, so a SEED import never withdraws an AFFILIATE source's rows and a withdrawn row keeps its verification data. Reconciliation writes `EXPIRED`/`expired_at` for offers whose windows are all in the past; read-time `EXPIRY_FILTER` remains the display safety net; `offer_status_history` is append-only. The offer's children are not preserved, though: every re-import of an offer deletes and recreates that offer's `offer_window` and `eligibility_rule` rows (`OfferImportService` deletes them before re-inserting), so a window or rule edit outside the CSV does not survive the next import of the same file.
- **Live source rows carry market and attribution metadata.** Offers persist `source_id`, `source_license` and `source_attribution_url` alongside `country_code`, `market_scope`, `city_key`, `promo_code`, `benefit_type` and `benefit_value`, so live adapters can scope offers to GCC markets/cities and surface promo and benefit details. CC BY feeds (`couponsradar`, `ksavoucherbank`, `ksavouchercodes`, `sauditawfeer`, `couponkhassm`) must keep their configured `license` and `attribution-url` so the required attribution is stored on and displayed with each imported offer; RSS feeds carry `Public RSS`.
- **A CSV `card_key` is not a database key.** `card_product` has no key column, so the importer translates the in-file key through `card-products.csv` to `(issuer, name_en)`; a rule naming a key that file does not define is rejected rather than guessed. A `card_keys` pipe list becomes one eligibility rule per resolved card product.
- The shipped dataset is a byte-identical copy of `docs/superpowers/specs/2026-12-13-mfg-seed/` in `src/main/resources/seed/`; `SeedDriftGuardTest` fails if they diverge. Curate in `docs/`, then copy.

## Gotchas

- **PostGIS, not plain PostgreSQL.** `postgis/postgis:18-3.6` is the only Postgres 18 tag that resolves; the dev container, the compose block and `DatabaseTestcontainer` must all use it. Testcontainers refuses a foreign image name unless the container declares `asCompatibleSubstituteFor("postgres")` — without it every integration test fails with "Failed to verify that image is a compatible substitute". `PostgisAvailabilityTest` proves the extension and SRID 4326 are really present; keep it.
- **Host database port is 5435**, the next free port after the gateway, orders and payments datastores. The local JDBC/R2DBC URLs in `application-dev.yml`, `application-prod.yml` and `gradle/liquibase.gradle` use it; container-internal URLs keep `5432`. Host ports are machine-global — a datastore container from another worktree can hold one — so derive it, never count apps: `node scripts/verify-datastore-ports.mjs --next postgresql --app mfg`.
- **Backend integration tests use Testcontainers**, so Docker must be running before `backend:integration:test` (unit tests need no Docker).
- **Liquibase:** schema changes live in `src/main/resources/config/liquibase/` and are registered in `master.xml`. Changelogs are date-prefixed (`yyyyMMddHHmmss_description.xml`); no raw SQL outside changelogs.
- **Timestamps are naive UTC wall clocks.** `last_verified_at` and `valid_to` are `timestamp without time zone` holding UTC, so any SQL predicate against the current time must use `now() AT TIME ZONE 'UTC'` — plain `now()` yields a `timestamptz` and the comparison silently shifts with the session zone.
- **Query contracts live in `repository`.** `TechnicalStructureTest` forbids Persistence → Service, so the spatial and expiry SQL sits in `BranchSpatialRepository` and the importer's natural-key lookups in `ReferenceDataRepository`; a service calls them, never the reverse.
- **Arabic is `ar-ly`.** JHipster 9.4.0 ships no bare `ar` locale; `ar-ly` is the only Arabic bundle and it carries the RTL flag, so `translation.ts` flips `dir="rtl"` on it. `enableTranslation: true` in `.yo-rc.json` is load-bearing: with it absent (the generator's default when unset) the JDL path silently emits **only the native language** and every `ar-ly` file disappears.
- **`devServerPort` is not a JDL token.** The port lives in `.yo-rc.json` and comes from `npx jhipster app --dev-server-port 9005`. Adding it to `mfg.jdl` is a parse error.
- **JDL relationship syntax:** `A{b required} to B{aList}`. The parenthesised form `b(required)` means "use `required` as the display field", not a validation, and produces a DTO mapper that fails to render.
- **No card secrets, ever.** Card product name, network and tier only; never a card number, expiry or CVV, and no column for them (design D13).
- `ci:server:await` waits on the gateway (port 8080), not this app's own port, because the readiness endpoint is proxied through the gateway. It polls `/services/mfg/management/health/readiness`.
- A browser document request to this app's own port 302-redirects to `<app.gateway.url>/mfg` when `app.gateway.url` is set (Compose sets `APP_GATEWAY_URL`); `/api`, `/management` and `/v3/api-docs` are never redirected, and protected API calls without a bearer token return 401.
- **Swagger assets** are copied by `viteStaticCopy` in `vite.config.ts`; the page scopes itself to `/services/mfg/**` so it lists this service's API rather than every service's (defect #4 in `GENERATED-CODE-DEFECTS.md`).
- **Offer map tiles are build-time configured.** `MAPTILER_KEY` is an optional Vite build env; when non-empty the offer map uses MapTiler `streets-v2`, and when unset or blank it falls back to plain OpenStreetMap raster tiles (`tile.openstreetmap.org`), so local dev and tests need no key.
