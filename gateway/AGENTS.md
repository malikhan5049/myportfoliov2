# gateway/AGENTS.md

## Role

Gateway app and microfrontend shell for `blog`, `store`, `orders`, `payments` and `mfg`. Port 8080 (webapp dev server 9000); backed by PostgreSQL, like `orders` and `payments`.

## Structure map

- `src/main/java` — Spring WebFlux / Spring Cloud Gateway backend.
- `src/main/webapp` — React microfrontend shell (Vitest unit tests).
- `src/main/resources/config/application-*.yml` — per-profile configuration.
- `src/main/resources/config/liquibase/` — all schema changes; `master.xml` registry.
- `build.gradle` — Gradle build; `gradle/` holds the wrapper. `src/test` — backend tests.

## Commands

Run from the repo root; `--workspace gateway` scopes each command to this app.

- `npm run watch --workspace gateway` — webapp dev server plus the backend.
- `npm run backend:unit:test --workspace gateway` — backend unit tests (no Docker required).
- `npm run backend:integration:test --workspace gateway` — optional backend integration tests (Testcontainers; Docker required).
- `npm run webapp:test --workspace gateway` — frontend unit tests.
- `npm run e2e:headless --workspace gateway` — Cypress e2e run, headless.
- `npm run docker:db:up --workspace gateway` — start PostgreSQL from `src/main/docker/postgresql.yml`.

## Gotchas

- **Liquibase:** add a new date-prefixed changelog named `yyyyMMddHHmmss_description.xml` and register it in `master.xml`. No raw SQL outside changelogs. Seeded data (for example the landing `AppCard` rows) is changed with a **new** changeset, never by editing an applied one, and each data changeset gets a matching `AppCard*ChangelogIT`-style integration test.
- **Routing:** Spring Cloud Gateway routes to `blog`, `store`, `orders`, `payments` and `mfg` through Consul. Readiness of the microservices is checked through the gateway at `/services/blog/management/health/readiness`, `/services/store/management/health/readiness`, `/services/orders/management/health/readiness`, `/services/payments/management/health/readiness` and `/services/mfg/management/health/readiness`. The `ci:server:await` script in each microservice polls those gateway paths on port 8080 — which is why their `package.json` names port 8080 even though their own backends use 8081, 8082, 8083, 8084 and 8085.
- **Microfrontends:** every remote registered in `src/main/webapp/app/index.tsx` must also be routed in `app/routes.tsx` (before the catch-all) and loaded in `app/shared/layout/menus/entities.tsx`; `src/test/javascript/app/microfrontend-wiring.spec.ts` fails when one is missing. Each remote exposes `./landing` (landing page), `./landing-menu-links`, `entities-routes` and `entities-menu`; the exact `/<service>` landing route must come before its `/<service>/*` splat and is public (never wrapped in `PrivateRoute`); only the `/<service>/*` splat stays guarded. Gateway `/` (`GatewayIndexRoute`) restores a stored post-login target before the root guard runs, so signing out from `/<service>` returns to that service landing instead of bouncing to Keycloak.
- **Service scope:** `ServiceScopeProvider` (`shared/layout/service-scope.tsx`) latches a tab to gateway scope while the user browses a remote entity and releases it on any gateway route; the menus resolve through `useServiceScope` and `getActiveService` (`active-service.ts`). Post-login restore uses SPA navigation when the stored scope differs from the scope the target URL implies, and a full-document navigation otherwise — collapsing these into one path brings back collapsed Entities/Administration menus and lost scope after sign-out and sign-in.
- **OIDC refresh:** Spring Security 7.1's default `RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler` reloads the user with a no-op authorities mapper and rotates the session; `SecurityConfiguration` overrides `ReactiveOAuth2AuthorizedClientManager` so refreshes load the user through the app's `oidcUserService`. Keep that override and the Spring Boot 4.1.3 pin in `gradle/libs.versions.toml`, or `ROLE_*` authorities are lost after a refresh and users are signed out every few minutes.
- **Static content:** seeded cover images live in `src/main/webapp/content/images`; Vite's `publicDir` does not include them, so `vite.config.ts` copies them to `content/images` at build time. `/content/**` is `permitAll`.
- **Frontend test layout:** specs run from two globs in `vitest.config.ts` — colocated `app/**/*.spec.{ts,tsx}` and `src/test/javascript/**/*.spec.ts` (shell wiring, Swagger scope, document-title boot).
