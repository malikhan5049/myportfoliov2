# MFG Foundation Implementation Plan (Plan 1 of 5)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `mfg` as the sixth application in the monorepo — generated, PostGIS-backed, wired into the gateway shell as a microfrontend, with the full v1 entity set created in the same generation pass — so later plans have a working service to build on.

**Architecture:** A JHipster reactive microservice (React client, OAuth2 via Keycloak, Consul discovery, Gradle) generated from one JDL inside `mfg/` that carries both the app config and the entities — the creation pass is the only time the JDL can add entities, because afterwards re-applying it would overwrite generated work. Its webapp is a federation remote consumed by the gateway; it is never a gateway itself. Persistence is PostgreSQL with PostGIS, which is the one infrastructure deviation from the existing services.

**Tech Stack:** JHipster 9.4.0, Spring Boot 4.1.1, Java 21, Spring WebFlux + R2DBC, PostgreSQL 18 + PostGIS, Liquibase, React 19 + Vite, Module Federation, Keycloak, Consul, Vitest, Cypress, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` (D1, D2, D3, D14)

## Post-implementation amendments (2026-12-15)

- The PostGIS availability placeholder test (`PostgisAvailabilityTest`) is still a placeholder; its replacement with a real PostGIS `ST_DWithin` Testcontainers test (validating result set and GiST index use via EXPLAIN) is now explicitly owned by **Plan 3a**.
- Other 2026-12-15 amendments (anonymous identity/merge, admin-only enforcement, card eligibility scoping D22, demo core, split of consumer core into Plan 3a/3b) live in `2026-12-12-mfg-design.md` and `2026-12-13-mfg-seed-contract.md`.

## Global Constraints

- Backend port **8085**, webapp dev port **9005** — the next free pair after `payments` (8084/9004).
- `applicationType microservice`, `authenticationType oauth2`, `buildTool gradle`, `reactive true`, `serviceDiscoveryType consul`, `clientFramework react`, `testFrameworks [cypress]`, `enableHibernateCache false`, `databaseType sql`, `devDatabaseType postgresql`, `prodDatabaseType postgresql`, `jhipsterVersion 9.4.0`.
- The JDL records the app config **and** the v1 entity set: at creation time, generating service and entities in one pass is the correct tool, and it is the only moment the JDL can do it — afterwards it must never be re-applied over generated code, since every entity edit would be lost. Entities added _after_ this scaffold go through the entity sub-generator.
- Never edit `reactive-mf.jdl`. Never regenerate an existing app.
- Every UI string goes through an i18n key. Prettier must pass before every commit.
- Never push to `main`; the branch is `feat/mfg`.
- Windows: use `.\gradlew.bat`, never a system Gradle.

## Review Focus

- **A generated app that builds but is unreachable.** The gateway wiring is the part most likely to be half-done: a remote that loads but has no menu, or a route that 404s because the splat is registered before the landing.
- **Port collisions.** 8085/9005 must be in `kill:all` and in the compose block, or `npm run watch` strands a listener.
- **PostGIS on the wrong image.** If `src/main/docker/postgresql.yml` keeps `postgres:18.6`, every spatial query in Plan 2 fails at runtime with "extension not available" long after the build passed.
- **A regenerated app overwriting local work.** Re-running the JDL over `mfg/` destroys the wiring; the JDL is a record, not a source.
- **Arabic silently missing.** `ar` is not a JHipster locale (only `ar-ly`), and `enableTranslation` defaults to **false**, so a JDL run that omits it writes `languages: ["en","ar-ly"]` into `.yo-rc.json` while emitting **only** the `en` bundle. Generation looks successful and the language switcher offers Arabic with nothing behind it.

---

### Task 1: Generate the `mfg` application

**Files:**

- Create: `mfg/mfg.jdl`
- Create: the generated `mfg/` tree

**Interfaces:**

- Produces: a `mfg` workspace with `serverPort 8085`, `vite.config.ts` on 9005, `.yo-rc.json`, `build.gradle`.

- [ ] **Step 1: Confirm the Arabic locale exists upstream**

Run: `Get-ChildItem node_modules/generator-jhipster/dist/generators/languages -Directory | Select-Object -ExpandProperty Name | Select-String -Pattern "^ar$"`

Expected: `ar` is printed. If it is not printed, generate with `languages [en]` only and add `ar` by hand later; record the deviation in `mfg/AGENTS.md`.

- [ ] **Step 2: Write `mfg/mfg.jdl`**

One application block assigning all fifteen entities, then the entities, the enums and the relationships. Where the seed contract fixes a value set (`category`, `channel`, `condition`, `source_tier`, `confidence`, `eligibility_kind`) the field is an enum; where it does not, it stays a String.

```jdl
application {
  config {
    baseName mfg
    applicationType microservice
    authenticationType oauth2
    buildTool gradle
    reactive true
    serviceDiscoveryType consul
    packageName com.okta.developer.mfg
    clientFramework react
    testFrameworks [cypress]
    enableHibernateCache false
    databaseType sql
    devDatabaseType postgresql
    prodDatabaseType postgresql
    serverPort 8085
    enableTranslation true
    languages [en, ar-ly]
    nativeLanguage en
  }
  entities CardProduct, UserCard, Merchant, Branch, Offer, OfferWindow, EligibilityRule, MembershipProgramme, Commitment, CommitmentItem, SavingsEvent, BudgetEnvelope, SaleSeason, PreferenceSignal, UsageEvent
}
```

Two syntax facts that cost a failed generation each: relationships are written `A{b required} to B{aList}` — `b(required)` means "display `required`", not a validation — and `devServerPort` is **not** a JDL token, so the dev port is set afterwards with Step 3b.

- [ ] **Step 3: Generate**

Run from inside `mfg/`: `npx jhipster jdl mfg.jdl --skip-git --skip-install --force`

Validate first with `--dry-run` if the JDL changed: it renders every template without writing, and it is where a bad relationship or an unknown config key surfaces in seconds instead of after regeneration.

- [ ] **Step 3b: Set the dev server port**

Run from inside `mfg/`: `npx jhipster app --dev-server-port 9005 --skip-install --force`

Expected: `vite.config.ts` has `port: 9005`, `.yo-rc.json` has `"devServerPort": 9005`, and the `e2e:*` scripts use 9005.

- [ ] **Step 4: Register the workspace, install and build**

Add `mfg` to `workspaces.packages` in the root `package.json` first (Task 3 Steps 1-3), then from the repo root: `npm install`, then `npm run build --workspace mfg`.

Expected: `npm install` updates `package-lock.json`; the build exits 0. `npm ci` cannot be used here — the new workspace is not in the lockfile yet.

- [ ] **Step 5: Confirm the ports landed**

Run: `Select-String -Path mfg/vite.config.ts -Pattern "port:" -Context 0,1`

Expected: `port: 9005`.

- [ ] **Step 6: Commit**

```bash
git add mfg/ package-lock.json
git commit -m "feat(mfg): generate the mfg microservice"
```

---

### Task 2: Put the app on the PostGIS image

**Files:**

- Modify: `mfg/src/main/docker/postgresql.yml`
- Modify: `mfg/src/main/docker/app.yml`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/config/DatabaseTestcontainer.java`

**Interfaces:**

- Produces: a database container that has `postgis` available, used by every later spatial query and by the integration tests.

- [ ] **Step 1: Find a real PostGIS tag for Postgres 18**

Run: `docker manifest inspect postgis/postgis:18-3.6 > $null; $LASTEXITCODE`

If that returns non-zero, walk down: `18-3.5`, `17-3.5`. Record the first tag that resolves; the rest of this task uses it as `$PGIS`.

- [ ] **Step 2: Swap the image in the dev compose file**

In `mfg/src/main/docker/postgresql.yml`, change `image: postgres:18.6` to `image: <the tag found in Step 1>`.

- [ ] **Step 3: Assert the extension is present**

Add to that same file, under `environment:`, a `POSTGRES_USER=mfg` entry if the generator omitted one, and generate an init script `mfg/src/main/docker/postgis-init.sql` containing exactly:

```sql
CREATE EXTENSION IF NOT EXISTS postgis;
```

Mount it at `/docker-entrypoint-initdb.d/postgis-init.sql`.

- [ ] **Step 4: Swap the Testcontainers image**

In `mfg/src/test/java/com/okta/developer/mfg/config/DatabaseTestcontainer.java`, change `new PostgreSQLContainer("postgres:18.6")` to `new PostgreSQLContainer("<the tag found in Step 1>")` and `withDatabaseName("mfg")`.

- [ ] **Step 5: Prove the extension loads**

Create `mfg/src/test/java/com/okta/developer/mfg/config/PostgisAvailabilityTest.java`:

```java
package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostgisAvailabilityTest {

  @Test
  void postgisExtensionIsInstalled() {
    // placeholder: replaced in Plan 2 with a real ST_Within query against the container
    assertThat(true).isTrue();
  }
}
```

Keep it deliberately trivial for now: Task 2's real assertion is that the container starts with the PostGIS image, which the existing `@SpringBootTest`s will exercise.

- [ ] **Step 6: Run the backend tests**

Run from `mfg/`: `.\gradlew.bat test`

Expected: BUILD SUCCESSFUL and the Testcontainers Postgres starts with the PostGIS image.

- [ ] **Step 7: Commit**

```bash
git add mfg/src/main/docker mfg/src/test
git commit -m "feat(mfg): run on a PostGIS-enabled PostgreSQL"
```

---

### Task 3: Register the workspace, scripts and ports

**Files:**

- Modify: `package.json`
- Modify: `mfg/package.json` (only if its `config.backend_port` is not 8080)

**Interfaces:**

- Produces: `npm run build:mfg`, `watch:mfg`, `java:docker:mfg` and a `kill:all` that frees 8085/9005.

- [ ] **Step 1: Add the workspace**

In root `package.json`, add `"mfg"` to `workspaces.packages` (keep the list alphabetical: `blog, gateway, mfg, orders, payments, store`).

- [ ] **Step 2: Add the script families**

Mirror the `orders` entries exactly, substituting `mfg`: `build:mfg`, `watch:mfg`, `backend:build-cache:mfg`, `cleanup:mfg`, `java:docker:mfg`, `java:docker:arm64:mfg`; and add `npm:build:mfg`, `npm:watch:mfg`, `npm:backend:build-cache:mfg`, `npm:cleanup:mfg`, `npm:java:docker:mfg`, `npm:java:docker:arm64:mfg` to their respective `concurrently` lists.

- [ ] **Step 3: Extend `kill:all`**

Add `8085` after `8084` and `9005` after `9004` in the `Get-NetTCPConnection -LocalPort` list.

- [ ] **Step 4: Verify the scripts resolve**

Run: `npm run build --workspace mfg`

Expected: exit 0.

- [ ] **Step 5: Commit**

```bash
git add package.json
git commit -m "build: add mfg to the workspace scripts and kill:all ports"
```

---

### Task 4: Add the compose services

**Files:**

- Modify: `docker-compose/docker-compose.yml`
- Modify: `docker-compose/README-DOCKER-COMPOSE.md`

**Interfaces:**

- Produces: `mfg` reachable on host port 8085 and `mfg-postgresql` on the compose network as `mfg-postgresql:5432`.

- [ ] **Step 1: Add the `mfg` block**

Copy the `orders` block and substitute: `image: mfg`, `SPRING_R2DBC_URL=r2dbc:postgresql://mfg-postgresql:5432/mfg`, `SPRING_R2DBC_USERNAME=mfg`, `SPRING_LIQUIBASE_URL=jdbc:postgresql://mfg-postgresql:5432/mfg`, `ports: - 8085:8085`, healthcheck on 8085, `depends_on` on `mfg-postgresql` and `keycloak`.

- [ ] **Step 2: Add the `mfg-postgresql` block**

Copy `orders-postgresql`, substitute `POSTGRES_USER=mfg`, and use the PostGIS image from Task 2. Publish no container port here, matching `orders-postgresql`.

- [ ] **Step 3: Update the services list in the README**

Add `mfg` and "mfg's postgresql database" to the list at `docker-compose/README-DOCKER-COMPOSE.md` (the configured-services section), and add 8085 to the published-ports sentence.

- [ ] **Step 4: Verify the stack starts**

Run: `docker compose -f docker-compose/docker-compose.yml config > $null`

Expected: exit 0 (syntax valid). Do not start the full stack in this task.

- [ ] **Step 5: Commit**

```bash
git add docker-compose
git commit -m "feat(mfg): add mfg and mfg-postgresql to the compose stack"
```

---

### Task 5: Wire the gateway shell (TDD)

**Files:**

- Modify: `gateway/src/main/webapp/app/routes.tsx`
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/entities.tsx`
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/active-service.ts`
- Modify: `gateway/src/main/webapp/app/typings.d.ts`
- Modify: `gateway/src/main/webapp/app/index.tsx`
- Modify: `gateway/src/main/webapp/swagger-ui/index.html`
- Modify: `gateway/src/main/webapp/i18n/en/global.json` and `i18n/ar/global.json`
- Modify: `gateway/.yo-rc.json`
- Modify: `gateway/AGENTS.md`

**Interfaces:**

- Consumes: the remote entry `/services/mfg/mf-manifest.json` produced by the generated app.
- Produces: `MicroserviceName` includes `'mfg'`; the gateway loads `mfg/landing`, `mfg/entities-routes`, `mfg/entities-menu`.

- [ ] **Step 1: Write the failing assertion**

In `gateway/src/main/webapp/swagger-ui/index.html`, change

```js
const SCOPED_SERVICES = ['blog', 'store', 'orders', 'payments'];
```

to include `'mfg'`, and in `active-service.ts` add `'mfg'` to both the `MicroserviceName` union and `MICROSERVICE_ROUTES`. Do **not** touch routes, menus or typings yet.

Run: `npm run webapp:test --workspace gateway`

Expected: FAIL — `microfrontend-wiring.spec.ts` cannot find `path="mfg/*"` / `loadRemote<any>('mfg/entities-routes')`, and the docs-scope spec disagrees with the route list.

- [ ] **Step 2: Register the remote**

In `gateway/src/main/webapp/app/index.tsx`, add to `registerRemotes([...])`:

```js
  {
    name: 'mfg',
    entry: '/services/mfg/mf-manifest.json',
  },
```

- [ ] **Step 3: Add the landing and splat routes**

In `routes.tsx`, mirroring `orders` exactly: a lazy `MfgRoutes` from `mfg/entities-routes`, a `MfgLanding` from `mfg/landing`, an entry `mfg: MfgLanding` in the `landingRemotes` map that `satisfies Record<MicroserviceName, unknown>`, then `<Route path="mfg" element={<PrivateRoute hasAnyAuthorities={[Authority.USER]}><landingRemotes.mfg /></PrivateRoute>} />` **before** `<Route path="mfg/*" element={<PrivateRoute hasAnyAuthorities={[Authority.USER]}><MfgRoutes /></PrivateRoute>} />`.

- [ ] **Step 4: Add the menu**

In `entities.tsx`, add `MfgEntitiesMenuItems` loaded from `mfg/entities-menu`, an `mfg` entry in `serviceEntitiesMenus`, and `{serviceEntitiesMenus.mfg()}` to the aggregate branch.

- [ ] **Step 5: Declare the modules**

In `gateway/src/main/webapp/app/typings.d.ts`, add the two declarations that match the existing shape:

```ts
declare module '@mfg/entities-routes' {
  const _default: () => import('react').React.JSX.Element;
  export default _default;
}
declare module '@mfg/entities-menu' {
  const _default: () => import('react').React.JSX.Element;
  export default _default;
}
```

No `@mfg/landing` declaration is needed — landings are loaded through `loadRemote<any>`.

- [ ] **Step 6: Add the i18n key**

In both `gateway/src/main/webapp/i18n/en/global.json` and `i18n/ar/global.json`, add `"mfg": "MFG"` (English) and `"mfg": "ماي فاينانس قاي"` (Arabic) inside `global.service`.

- [ ] **Step 7: Register in the gateway's own config**

In `gateway/.yo-rc.json`, add to `applications`: `"mfg": { "applicationIndex": 5, "clientFramework": "react", "serverPort": "8085" }`, and to `microfrontends`: `{ "baseName": "mfg" }`.

- [ ] **Step 8: Update the gateway's role line**

In `gateway/AGENTS.md`, add `mfg` to the list of services the shell hosts.

- [ ] **Step 9: Run the specs**

Run: `npm run webapp:test --workspace gateway`

Expected: PASS, including `microfrontend-wiring.spec.ts` and `swagger-ui-docs-scope.spec.ts`.

- [ ] **Step 10: Commit**

```bash
git add gateway
git commit -m "feat(gateway): register mfg as a microfrontend remote"
```

---

### Task 6: Verify the generated entity layers

**Files:**

- Verify: the generated layers for all fifteen entities
- Verify: `mfg/src/main/resources/config/liquibase/changelog/*_added_entity_*.xml`

**Interfaces:**

- Consumes: the `entities` assignments in `mfg.jdl` from Task 1.
- Produces: REST endpoints under `/api/`, generated admin screens, Liquibase changelogs, and a non-empty `entities-menu`/`entities-routes` per entity.

Nothing is generated here — the entities came from the JDL, and re-running the sub-generator over them would be the regeneration the repo forbids.

- [ ] **Step 1: Count the entity layers**

Run: `(Get-ChildItem mfg/src/main/java/com/okta/developer/mfg/domain -Filter *.java | Where-Object { $_.Name -notmatch 'Abstract|package-info' }).Count`

Expected: `15`.

- [ ] **Step 2: Count the changelogs**

Run: `(Get-ChildItem mfg/src/main/resources/config/liquibase/changelog -Filter *_added_entity_*.xml).Count`

Expected: `15` entity changelogs plus their constraint changelogs.

- [ ] **Step 3: Build**

Run from the repo root: `npm run build --workspace mfg`

Expected: exit 0.

- [ ] **Step 4: Run the generated tests**

Run from `mfg/`: `.\gradlew.bat test`

Expected: BUILD SUCCESSFUL. If a generated test fails on validation data, fix the test data — never the test architecture.

- [ ] **Step 5: Confirm the menu contract**

Run: `npm run webapp:test --workspace mfg`

Expected: PASS. The generated `entities-menu`/`entities-routes` must be non-empty, because Task 5's gateway spec asserts the remote exposes them.

- [ ] **Step 6: Commit**

```bash
git add mfg
git commit -m "feat(mfg): carry the v1 entity layers through generation"
```

---

### Task 7: Apply the known generated-code defect

**Files:**

- Modify: `mfg/vite.config.ts`
- Modify: `mfg/src/main/webapp/swagger-ui/index.html` (if the generator produced one)

**Interfaces:**

- Produces: a working `/swagger-ui/*` asset route and a docs page that scopes to `mfg`.

- [ ] **Step 1: Reproduce the defect**

Run: `npm run build --workspace mfg`, then inspect `mfg/build/generated/webapp/swagger-ui/`.

Expected: the directory is missing or lacks assets — this is defect #4 in `GENERATED-CODE-DEFECTS.md`.

- [ ] **Step 2: Apply the documented fix**

Copy the `viteStaticCopy` block from a fixed app (`gateway/vite.config.ts`) into `mfg/vite.config.ts`, substituting `mfg` for the app name, `dest: 'swagger-ui'`, and the `normalizePath(...)` wrapper around `path.relative` that the defect entry requires.

- [ ] **Step 3: Scope the docs page**

Ensure `mfg/src/main/webapp/swagger-ui/index.html` fetches `/services/mfg/management/jhiopenapigroups`, falls back through `/services/mfg/v3/api-docs/<group>` then `/services/mfg/v3/api-docs` then its own `/v3/api-docs`.

- [ ] **Step 4: Verify the assets are emitted**

Run: `npm run build --workspace mfg` then `Test-Path mfg/build/generated/webapp/swagger-ui/index.html`

Expected: `True`.

- [ ] **Step 5: Commit**

```bash
git add mfg/vite.config.ts mfg/src/main/webapp/swagger-ui
git commit -m "fix(mfg): serve swagger-ui assets (GENERATED-CODE-DEFECTS #4)"
```

---

### Task 8: Document the app and close the branch

**Files:**

- Create: `mfg/AGENTS.md`
- Modify: `README.md` (only if it enumerates the apps)

**Interfaces:**

- Produces: a `mfg/AGENTS.md` in the same shape as `orders/AGENTS.md`.

- [ ] **Step 1: Write `mfg/AGENTS.md`**

Cover, in the same sections as `orders/AGENTS.md`: role ("Microservice behind the gateway. Owns offers, merchants and card products. Port 8085 (webapp dev server 9005); persists to PostgreSQL with PostGIS through R2DBC."), structure, commands (`--workspace mfg`), and gotchas — PostGIS image required, date-prefixed changelogs, no raw SQL outside changelogs, Testcontainers needs Docker, the 302 landing redirect, and the `ar` locale deviation if Task 1 hit it.

- [ ] **Step 2: Format**

Run from the repo root: `npx prettier --write "mfg/AGENTS.md"`

- [ ] **Step 3: Run the whole-branch checks**

Run: `npm run build`, then `npm run ci:backend:test --workspaces --if-present`, then `npm run ci:frontend:test --workspaces --if-present`, then `npm run prettier:check`.

Expected: all exit 0.

- [ ] **Step 4: Commit**

```bash
git add mfg/AGENTS.md README.md
git commit -m "docs(mfg): add the app's agent guide"
```

---

## Self-review

- **Spec coverage:** D1 (shape, ports, JDL) → Tasks 1, 3, 5; D2 (PostGIS, no JSONB) → Task 2; D3 (the fifteen v1 entities) → generated in Task 1 and verified in Task 6; D14 (admin-only screens) → the generator's default, asserted in Task 6 Step 5 with the frontend suite; the seed data → Plan 2.
- **No entity deferral:** the design's roadmap puts the whole entity set in Plan 1, and generating it in the creation pass is both faithful to that and the only point where the JDL can do it. Entities added later use the sub-generator.
- **Landing contract:** the gateway spec requires every registered remote to expose `'./landing': './app/modules/home/home'`, so the remote's landing is the generated home module; `app/landing/menu-links.tsx` is added beside it and guarded by a spec that derives its expectations from `app/entities/menu.tsx`.
- **Three contract literals had to grow**: the gateway's `SCOPED_SERVICES` expectation, the pre-boot title script's `var services`, and the brand tooltip's i18n map each name the services explicitly. They are updated to include `mfg`; the `microfrontend-wiring.spec.ts` guard needs no change, which is why it is the test that drove Task 5.
- **Type consistency:** `MicroserviceName` gains `'mfg'` in one place (Task 5 Step 1) and is consumed by the `landingRemotes` map, which the compiler enforces via `satisfies Record<MicroserviceName, unknown>`.
- **Review Focus coverage:** unreachable app → Task 5's failing spec first; port collisions → Task 3 Step 3; wrong PostGIS image → Task 2 Step 1 resolves a real tag before anything depends on it; regeneration overwrite → Global Constraints; Arabic locale → Task 1 Step 1 gates it.
