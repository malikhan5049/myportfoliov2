---
name: jhipster-create-microservice
description: Use when adding a new application to the reactive-mf JHipster monorepo (root AGENTS.md listing gateway, blog, store and orders; reactive-mf.jdl at the repo root). Covers a new microservice that must match the repo's existing Keycloak, Consul and microfrontend infrastructure.
---

# Creating a JHipster microservice

**Applicability gate.** Stop unless root `AGENTS.md` describes `gateway`, `blog`, `store` and `orders` and a root `reactive-mf.jdl` exists.

## FIRST — read the project's conventions

Read root `AGENTS.md`, `docker-compose/README-DOCKER-COMPOSE.md`, `reactive-mf.jdl`, each app's `.yo-rc.json` and `.jhipster/`, `GENERATED-CODE-DEFECTS.md`, and one comparable app end to end (`blog/` for Neo4j, `store/` for MongoDB). Repo rules win over this skill and jhipster.tech.

## Infer, never ask

| Setting                | Value                                  |
| ---------------------- | -------------------------------------- |
| `applicationType`      | `microservice`                         |
| `authenticationType`   | `oauth2` — Keycloak, never jwt/session |
| `buildTool`            | `gradle`                               |
| `reactive`             | `true`                                 |
| `serviceDiscoveryType` | `consul`                               |
| `packageName`          | `com.okta.developer.<baseName>`        |
| `clientFramework`      | `react` with front-end, else `none`    |
| `testFrameworks`       | `[cypress]` with front-end             |
| `enableHibernateCache` | `false` — R2DBC, not JPA               |
| `jhipsterVersion`      | copy from an existing `.yo-rc.json`    |

## Ask only these

- **`baseName`** — directory, image and Consul app id.
- **Backend-only vs with front-end** — a UI is a federation remote, never a new Gateway.
- **`databaseType` + datastore** — offer every option the generator supports (`node_modules/generator-jhipster/dist/generators/server/command.js`): `sql`, `mongodb`, `couchbase`, `cassandra`, `neo4j`, `no`. For `sql`, `prodDatabaseType` is `postgresql`, `mysql`, `mariadb`, `oracle` or `mssql`; `devDatabaseType` adds `h2Disk` and `h2Memory`, dev-only and never prod. Precedent: gateway sql/postgresql, blog neo4j, store mongodb, orders sql/postgresql; couchbase, cassandra and no have none. SQL services include Liquibase; other stores use their own migration story.
- **`packageName`** — confirm the pattern above.
- **Entities** — now vs later; later ones go through the entity sub-generator (`jhipster-add-entity` skill; if that skill is not installed, run `jhipster entity <Name>` inside `<baseName>/`).

## Derive, don't ask

Ports: scan `reactive-mf.jdl`, each `.yo-rc.json` and `AGENTS.md`, `docker-compose/docker-compose.yml` and root `kill:all` for the next free backend/dev pair; add it to `kill:all`, and publish the derived backend port in the new service's compose block as `ports:` / `- <port>:<port>` (convergence checklist item 5 is its full form).

Datastore host port — derive it, never count it:

1. Run `node scripts/verify-datastore-ports.mjs --next <family>` (`postgresql`, `mysql`, `mongodb`, `neo4j-bolt`, `neo4j-http`) and take the number it prints. Never pick it by hand and never extrapolate from gateway 5432, orders 5433, payments 5434 — that ordering is a coincidence, not a formula. The script scans every `<app>/src/main/docker/*.yml` plus `docker-compose/docker-compose.yml` and bind-probes `127.0.0.1`, because host ports are machine-global: a datastore running from another worktree holds one and no file in this checkout records it.
2. Write that literal into all of: `src/main/docker/<store>.yml` `ports:` (host side only — `127.0.0.1:<host>:<container-default>`), `application-dev.yml`, `application-prod.yml`, and `gradle/liquibase.gradle` (SQL), plus the app's own `AGENTS.md`.
3. Leave container-internal URLs alone — `docker-compose/docker-compose.yml`, `src/main/docker/app.yml` and Kubernetes manifests keep the store default.
4. Guard: `node scripts/verify-datastore-ports.mjs` must print `OK` before the PR opens.

With front-end: the service-catalog card is gateway-owned data, not generated — create or seed it with a gateway-relative target (`/<app>`, never a dev origin such as `:9001`), plus the cover asset and `./landing-menu-links` (see the checklist's Service catalog item); backend-only: none.

## JDL-first workflow

1. Isolate per root `AGENTS.md` (Worktree policy); this generated-service workflow needs installed dependencies/build, so bootstrap with `npm ci` and `npm run build` before the first write. Never work on `main`.
2. Write `<baseName>.jdl` inside `<baseName>/` with exactly one application config block and no deployment blocks.
3. From inside `<baseName>/` run `jhipster jdl <baseName>.jdl --skip-git --skip-install`. Keep it there as the generation record (`orders/orders.jdl` is the existing example); never leave a second copy at the repo root.
4. Work the convergence checklist.
5. Open a PR; never merge into `main` locally.

## Gateway shell wiring (front-end services)

Registering a remote is not integration. A front-end service is usable only once all of these hold: `routes.tsx` has a **public** exact `/<app>` landing route (the remote's `./landing`, never wrapped in `PrivateRoute`) plus a `PrivateRoute`-guarded `<app>/*` splat before the catch-all; `menus/entities.tsx` loads `<app>/entities-menu`; `typings.d.ts` declares both `@<app>/*` modules; the app's name is in the `MicroserviceName` union (`shared/layout/menus/active-service.ts`), in `serviceEntitiesMenus`, in `SCOPED_SERVICES` (`gateway/src/main/webapp/swagger-ui/index.html`), and in `i18n/en/global.json` as `global.service.<app>`; and `microfrontend-wiring.spec.ts` passes. See the "Gateway and root" convergence item. The remote must also build: its `module-federation.config.ts` imports shared mappings from the Vite root (`` `./${map}` ``, never `./src/main/webapp/...`) and `npm run build --workspace <app>` produces `<app>/build/generated/webapp/remoteEntry.js` and `mf-manifest.json` (the shell fetches `/services/<app>/mf-manifest.json`, and Gradle writes that webapp output under `build/generated/webapp`, never `dist`) — a prefixed path leaves the shell with nothing to load, so `/<app>` shows `PageNotFound` and the menu links come back empty with no console error. For live shell updates via `build-watch`, also add the dev-only `spring.web.resources.static-locations: file:build/generated/webapp/,classpath:/static/` override to `<app>/src/main/resources/config/application-dev.yml` (checklist item 7): the generator's `build-watch` only rebuilds `build/generated/webapp/`, while the backend otherwise serves its one-time Gradle copy under `build/resources/main/static/`.

## Convergence

Work every item in `references/convergence-checklist.md`; skip `[UI]` items when there is no webapp.

## Pitfalls

See `references/gotchas.md`.

## Before changing this skill

Run an "add a payments microservice" scenario without the skill; the failure modes recorded in `references/gotchas.md` are the baseline to reproduce after editing.
