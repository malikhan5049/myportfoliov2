# User management: role and app-access design

Date: 2027-01-02
Status: Draft
Scope: Gateway authorization and user administration, Keycloak coarse roles, per-app entitlements, internal-service defense in depth, external-app registration policy, microfrontend navigation, and deployment exposure.
Related: Refs #103; [mfg role-landing design](2026-12-19-mfg-role-landing-design.md), [ADR convention](../../adr/README.md), [approval matrix](../../agentic-sdlc/approval-matrix.md), [design-review checklist](../../agentic-sdlc/design-review-checklist.md), [root guidance](../../../AGENTS.md), [gateway guidance](../../../gateway/AGENTS.md), [mfg guidance](../../../mfg/AGENTS.md).
Approval: Owner approval is required before implementation, realm changes, secret configuration, migration apply, or deployment changes. No approval is recorded.

## 1. Intent, problem, and current state

Issue #103 asks for a platform owner role, an admin-only shell, per-app access control for administrators and end users, per-app user management, and a workflow for external or internal app registration.

The repository currently has coarse authentication and authorization but no app-entitlement model:

| Area                | Verified finding                                                                                                                                                        | Consequence                                                                                 |
| ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| Identity            | `docker-compose/realm-config/jhipster-realm.json` defines only `ROLE_ADMIN` and `ROLE_USER`.                                                                            | No platform-owner or app-scoped role exists.                                                |
| Authorization       | Gateway and every service independently validate JWTs and derive `ROLE_*` authorities through `SecurityUtils.extractAuthorityFromClaims`.                               | Services do not know whether a user may use a particular app.                               |
| User administration | Gateway `UserService` has managed-user methods, but no admin `UserResource` exposes them. `AuthorityResource` edits authority rows, not Keycloak user-role assignments. | User administration API and UI are missing.                                                 |
| App registry        | `AppCard` (`app_card`) has catalog metadata, `internal`, and `serviceKey`, but no owner, membership, grant, or approval model.                                          | The catalog can be extended, but it is not an authorization store.                          |
| Shell/UI            | Administration navigation is coarse-role based; card/menu code supports optional `authorities?: string[]`. Generated entity links commonly use `ROLE_ADMIN`.            | UI filtering exists but is not a security boundary and cannot express DB-backed app grants. |
| Exposure            | Compose publishes every service port. Services reject unauthenticated direct API calls, but a valid bearer token can reach them directly.                               | Production must assume gateway-only exposure or add service-side entitlement checks.        |

The design must add least-privilege app authorization without turning Keycloak into a per-app role database or trusting client-side menu filtering.

## 2. Goals and non-goals

### Goals

- **G1 — Explicit role model:** define platform ownership, shell administration, and end-user access without role explosions.
- **G2 — Shell restriction:** restrict the administrative shell while preserving a usable path for `ROLE_USER` and anonymous browsing.
- **G3 — Per-app entitlements:** allow grants and revocations for `ROLE_USER` and scoped app administrators.
- **G4 — Per-app administration:** let an app administrator manage and monitor only assigned apps.
- **G5 — Registration workflow:** let administrators request external apps or internal-service registration; require platform-owner approval where appropriate.
- **G6 — Defense in depth:** enforce policy at the gateway and, where feasible, at services; do not trust navigation or headers.
- **G7 — Safe delivery:** provide additive migrations, auditability, feature flags, tests, and rollback.

### Non-goals

- Replacing Keycloak as the identity provider.
- Provisioning external accounts, collecting sensitive personal data, or adding paid services.
- Automatic source-code, infrastructure, or microfrontend generation for a new internal service.
- Distributed transactions, a new event broker, or a service mesh.
- Regenerating applications from `reactive-mf.jdl` or hand-writing generated entity layers.
- A full catalog redesign or behavioral analytics platform.

## 3. Requirements and recommended interpretation

| Use case                              | Actor               | Recommended mapping                                                                                                                            |
| ------------------------------------- | ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| U1 Bootstrap and recover the platform | Owner               | `ROLE_SUPER_USER`, additive to `ROLE_ADMIN`, assigned through an owner-approved break-glass procedure.                                         |
| U2 Access the administrative shell    | Admin / super user  | Shell restricted to `ROLE_ADMIN` and `ROLE_SUPER_USER`.                                                                                        |
| U3 Manage allowed apps                | App admin           | DB-backed `APP_ADMIN` membership for one or more `AppCard` entries.                                                                            |
| U4 Grant or revoke app access         | App admin           | May grant/revoke `APP_USER` only for assigned apps.                                                                                            |
| U5 Monitor app users                  | App admin           | View members, grant state, last successful access, and app health; no password or profile administration.                                      |
| U6 Register an external app           | Admin               | Submit a registration request; publication requires approval and an acceptable external OIDC policy.                                           |
| U7 Register an internal app/service   | Admin or super user | Submit a request; super user approves the registry entry and `serviceKey`. Actual deployment and remote-module wiring remain engineering work. |
| U8 Use an app                         | End user            | `ROLE_USER` plus an active `APP_USER` grant; anonymous users retain public browse only.                                                        |
| U9 Assign platform roles              | Super user          | Owner-only operation, audited, using a narrowly scoped Keycloak Admin API integration if approved.                                             |

### Unattended assumptions (owner to confirm)

- **A1 — Shell semantics:** "only ROLE_ADMIN users access shell" is interpreted as "only administrative roles access the shell." `ROLE_SUPER_USER` is an explicit exception; `ROLE_USER` receives an allowed-app launcher, and anonymous users receive public browse.
- **A2 — SUPER_USER scope:** `ROLE_SUPER_USER` is a platform operator, not a shared account and not an implicit grant to every app's end-user data. It bypasses app-admin scoping for administration and is always audited.
- **A3 — Per-app user management:** app admins manage existing Keycloak users' entitlements; they do not create users, reset passwords, edit profiles, or assign realm roles.
- **A4 — App ownership:** each internal app has at least one `OWNER`; owners may appoint other app admins only if the owner approves that policy. Super users retain override authority.
- **A5 — ROLE_USER identity:** `ROLE_USER` means an authenticated Keycloak account. Anonymous identity remains limited to public catalog/browse patterns.
- **A6 — External apps:** an external app is metadata plus an approved HTTPS target until it proves OIDC token validation. No entitlement is granted to an external app that cannot enforce authorization.

## 4. Options analysis

### Option A — Keycloak-native roles/groups and Admin API

Keycloak stores realm roles, per-app groups, memberships, and registration metadata; tokens carry all privileges.

**Pros:** Central identity/role administration; native token propagation; no entitlement database.
**Cons:** Role/group explosion; large tokens; frequent Keycloak Admin API calls; realm-admin blast radius; app registration workflow becomes coupled to IdP administration; every service must interpret many roles.
**Security:** Strong centralization but a privileged Admin Client becomes a high-value target. Revocation still depends on token expiry.
**Cost/operations:** No new datastore, but high operational coupling and expensive realm changes. **Rejected:** poor fit for a small per-app policy model.

### Option B — Gateway-owned entitlement store with coarse realm roles

Keycloak stores identity and `ROLE_ADMIN`/`ROLE_USER`; gateway PostgreSQL stores grants. The gateway authorizes every internal request; services retain coarse JWT checks.

**Pros:** Simple source of truth; policy close to `AppCard`; easy audit and UI; no routine Keycloak Admin API.
**Cons:** Direct service access cannot enforce fine-grained app policy; gateway becomes a mandatory policy point; token claims cannot support service-side checks.
**Security:** Safe only with gateway-only production exposure or additional service controls.
**Cost/operations:** Lowest IdP coupling, but deployment constraints are significant. **Viable fallback** if Keycloak claim synchronization is not approved.

### Option C — Hybrid: realm coarse roles + gateway DB + synced app claims

Keycloak remains authoritative for identity and coarse roles. Gateway PostgreSQL is authoritative for app grants, app administrators, registration requests, and audit. A one-way, reliable synchronization publishes a compact `app_access` claim for service-side checks.

**Pros:** Clear ownership; immediate gateway revocation; service defense in depth; no per-app realm roles; bounded token growth; supports app-admin UX and audit.
**Cons:** Requires a narrowly scoped Keycloak Admin integration, eventual-consistency handling, token-size monitoring, and owner-approved realm configuration.
**Security:** Gateway denies immediately from DB; services may accept a stale claim only until access-token expiry unless traffic is gateway-only.
**Cost/operations:** Uses existing PostgreSQL and Keycloak; adds a sync worker/outbox and secret management. **Recommended.**

## 5. Recommended design

### 5.1 Role and source-of-truth model

| Concept                                      | Source of truth                            | Notes                                                                  |
| -------------------------------------------- | ------------------------------------------ | ---------------------------------------------------------------------- |
| Identity, `sub`, profile                     | Keycloak                                   | No duplicate identity store.                                           |
| `ROLE_SUPER_USER`, `ROLE_ADMIN`, `ROLE_USER` | Keycloak                                   | Coarse realm roles only.                                               |
| `APP_USER`, `APP_ADMIN`, `OWNER`             | Gateway PostgreSQL                         | Stored as DB enum/relationship values, not `ROLE_*` token authorities. |
| App metadata and lifecycle                   | Gateway `AppCard` plus registration tables | `serviceKey` remains the internal routing key.                         |
| Audit events                                 | Gateway PostgreSQL                         | Append-only, minimal PII.                                              |
| `app_access` token claim                     | Derived from gateway DB                    | Cache/derivative, never authoritative.                                 |

`SecurityUtils` currently keeps only strings beginning with `ROLE_`; therefore app scopes must not be encoded as `ROLE_APP_*`. The existing `roles` claim and optional `groups` claim should not be overloaded.

`ROLE_SUPER_USER` should be additive. Bootstrap assigns both `ROLE_ADMIN` and `ROLE_SUPER_USER` so existing `hasAuthority('ROLE_ADMIN')` matchers continue to work without relying on unverified composite-role token behavior.

### 5.2 App registry and data model

Reuse `AppCard`. Proposed extensions:

- `lifecycle_status`: `DRAFT | PENDING | ACTIVE | SUSPENDED | RETIRED`
- `visibility`: `PUBLIC | AUTHENTICATED | RESTRICTED`
- `registration_source`: `SEED | ADMIN_REQUEST | SUPER_USER`
- Optional `external_policy_status`: `NOT_APPLICABLE | PENDING | APPROVED | REJECTED`

New gateway tables/entities:

| Table/entity               | Key fields and constraints                                                                                                                                                                                        |
| -------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `app_access_grant`         | `id`, `app_card_id`, `subject_id` (Keycloak `sub`), `access_role` (`APP_USER`), `granted_by`, `valid_from`, `valid_until`, `revoked_at`; unique active `(app_card_id, subject_id)`; indexes on both lookup paths. |
| `app_administrator`        | `id`, `app_card_id`, `subject_id`, `relationship` (`OWNER \| ADMIN`), `granted_by`, timestamps; unique `(app_card_id, subject_id)`.                                                                               |
| `app_registration_request` | `id`, `requested_by`, `kind` (`EXTERNAL \| INTERNAL`), proposed metadata, `service_key`, `target_url`, `status`, `reviewed_by`, `review_reason`, timestamps.                                                      |
| `app_access_audit`         | Append-only actor, subject, app, action, before/after role, reason, correlation ID, timestamp.                                                                                                                    |
| `access_sync_outbox`       | Technical outbox for idempotent DB-to-Keycloak claim synchronization.                                                                                                                                             |

Use the JHipster entity sub-generator for user-facing gateway entities; never modify the root JDL. Add PostgreSQL/Liquibase changesets and register them in `gateway/src/main/resources/config/liquibase/master.xml`. New seed data requires a new dated changeset and matching `AppCard*ChangelogIT` coverage per `gateway/AGENTS.md`.

### 5.3 API sketch

| Endpoint                                                                 | Authorization                            | Purpose                                                                                                   |
| ------------------------------------------------------------------------ | ---------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| `GET /api/me/access`                                                     | Authenticated                            | Return coarse roles, allowed apps, admin scopes, and registration permissions. `Cache-Control: no-store`. |
| `GET /api/admin/apps/{appKey}/users`                                     | `ROLE_ADMIN` + `APP_ADMIN/OWNER` for app | List members and last-access summary.                                                                     |
| `POST /api/admin/apps/{appKey}/grants`                                   | Same                                     | Grant `APP_USER` to an existing Keycloak subject.                                                         |
| `DELETE /api/admin/apps/{appKey}/grants/{subjectId}`                     | Same                                     | Revoke access; effective immediately at gateway.                                                          |
| `PUT /api/admin/apps/{appKey}/administrators`                            | Owner or super user                      | Appoint/remove app admins.                                                                                |
| `POST /api/admin/app-registration-requests`                              | `ROLE_ADMIN`                             | Request external or internal registration.                                                                |
| `GET /api/admin/super/registration-requests`                             | `ROLE_SUPER_USER`                        | Review queue.                                                                                             |
| `POST /api/admin/super/registration-requests/{id}/approve` and `/reject` | `ROLE_SUPER_USER`                        | Approve publication or reject with reason.                                                                |
| `PUT /api/admin/super/users/{subjectId}/roles`                           | `ROLE_SUPER_USER`                        | Assign coarse realm roles through approved Keycloak integration.                                          |

The existing `/api/admin/**` `ROLE_ADMIN` gate remains the first check; handler-level policy must then enforce app scope. Do not expose broad user search or Keycloak credentials.

### 5.4 Token strategy and enforcement

- Gateway PostgreSQL is authoritative. The gateway checks grants on every protected internal request and denies revoked users immediately.
- A sync worker publishes a compact `app_access` claim such as `{ "orders": ["APP_USER"], "mfg": ["APP_ADMIN"] }`. It contains stable app keys and role codes only—no names, emails, or profile data.
- Do not use per-app Keycloak roles. Bound and monitor claim size; paginate admin lists and avoid embedding whole user objects.
- Services continue validating JWT signature, issuer, audience, expiry, and coarse roles. App-specific endpoints additionally require the relevant `app_access` scope.
- Public patterns, including mfg public GET patterns, remain public. Generated mfg entity endpoints retain their current admin-only stance until an explicit app-scope migration is approved.
- Revocation is immediate at the gateway. A directly accessed service may accept the synced claim until the 300-second access-token expiry; production must therefore expose services only through the gateway, or the owner must explicitly accept this bounded window.
- External apps must use OIDC and validate token audience. Arbitrary `targetUrl` values require HTTPS/domain approval, `noopener` handling, and no embedded secrets. If an external app cannot enforce policy, it remains metadata-only and receives no `APP_USER` grants.
- Keycloak Admin API calls never sit on the request path. The sync worker uses short connect/read timeouts, bounded exponential backoff, idempotent retries, circuit-breaking/backpressure via outbox age alerts, and graceful degradation (gateway enforcement continues while claim sync is paused).

### 5.5 Audit, monitoring, privacy, security, and cost

Audit grant/revoke, administrator changes, role assignments, registration decisions, and app suspension. Record actor, subject ID, app key, action, reason, timestamp, and correlation ID; never log tokens or sensitive profile data.

Metrics: authorization denials by app/reason, sync lag and failures, outbox age, registration queue age, token-claim size, 401/403 rates, and service health. "Last seen" means last successful gateway/service access, not behavioral profiling.

Keycloak Admin API use is owner-gated. Use a narrowly scoped service account and approved secret storage; never commit credentials. No spending, external account provisioning, or sensitive data collection is required. The main operational costs are the sync worker, audit retention, and realm-change coordination.

Flag for release verification: the realm file specifies 4-hour idle timeout while root guidance says compose prod uses 30 minutes. Measure the active profile and align all login-expiry clocks before release.

### 5.6 UX direction

**Unattended assumption (owner to confirm):** reuse existing gateway theme tokens and typography; add only semantic access colors—granted `#0F766E`, pending `#B45309`, denied `#B91C1C`, surface `#F8FAFC`, border `#CBD5E1`.

- Admin shell: persistent app switcher plus a two-pane "App access" console: app list on the left, members and requests on the right; stack on mobile and mirror for `ar-ly`.
- Super-user area: separate platform console for role assignment, registration approvals, and audit.
- Use existing sans-serif UI family, tabular numerals for counts, sentence case, visible focus, status text as well as color, reduced-motion support, and responsive tables.
- Every string requires keys in all affected gateway i18n bundles, including `en` and `ar-ly`.
- Route and remote changes must update `gateway/src/main/webapp/app/routes.tsx`, `gateway/src/main/webapp/app/index.tsx`, and `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts` where applicable.

## 6. Delivery slices

### SMALL — Policy read model and shell bootstrap

**Scope:** Add grant/admin/request schema, `GET /api/me/access`, role constants/helpers, feature flags, and coarse shell gating. No Keycloak Admin API, no sync worker, no grant-writing UI.

**Files/areas:** Gateway domain/repository/resource layers, Liquibase master plus new changelog, `AuthorityConstants`/`SecurityUtils` tests, gateway webapp access reducer and shell navigation, Vitest.

**Risks/gates:** Owner approval for additive PostgreSQL migration; confirm super-user bootstrap semantics.

**Acceptance criteria:**

1. Migration creates tables, foreign keys, uniqueness, and indexes; integration test proves rollback-safe additive behavior.
2. Unauthenticated `/api/me/access` returns 401; authenticated users receive only their own roles and grants.
3. Existing `ROLE_ADMIN`/`ROLE_USER` tests still pass; no app scope is emitted as a `ROLE_*` authority.
4. Shell navigation hides administration from `ROLE_USER` without affecting public browse.
5. No Keycloak secret is required for this slice.

### MEDIUM — App-admin grant management and gateway enforcement

**Scope:** Implement grant/revoke and app-admin APIs, app-scoped handler authorization, gateway route filter before TokenRelay, audit events, and admin UI.

**Files/areas:** Gateway security/filter/resource/service packages, `AppCard`-related repositories, audit tables, account/access frontend modules, i18n, backend unit/integration tests, Vitest, targeted Cypress.

**Risks/gates:** Cross-app authorization bugs; UI accessibility; migration/data backfill policy.

**Acceptance criteria:**

1. An admin of app A receives 403 when reading or changing app B.
2. Revocation denies the next gateway request, even with an unexpired JWT.
3. Grant/revoke writes an audit event with actor, subject, app, and correlation ID.
4. UI lists only assigned apps; all controls are keyboard accessible and translated.
5. Cypress covers login, grant, revoke, cross-app denial, and logout.

### LARGE — Super-user workflow, claim sync, and service defense in depth

**Scope:** Implement owner-only coarse-role assignment, registration approval, `AppCard` lifecycle transitions, outbox/sync worker, `app_access` protocol mapper, service-side entitlement checks, external-app policy checks, and operational dashboards.

**Files/areas:** Keycloak realm config/export, gateway sync worker and super-user resources, each service `SecurityConfiguration`, mfg/public-route tests, module-federation wiring if new shell routes are added, observability config, integration/e2e tests.

**Risks/gates:** Owner-approved realm change and secret management; direct-port exposure; token size; sync consistency; external-app OIDC capability.

**Acceptance criteria:**

1. Only `ROLE_SUPER_USER` can approve internal registration or assign coarse roles; every action is audited.
2. Approval creates an `AppCard` with a unique approved `serviceKey` and `ACTIVE` lifecycle; it does not auto-provision infrastructure or code.
3. Sync is idempotent, retries safely, and meets an agreed lag target; failure metrics and alerts exist.
4. Services reject app-specific requests without the required `app_access` scope; public GET patterns remain public.
5. Direct-service tests prove the chosen exposure policy, including the bounded stale-token window if applicable.
6. Feature flags disable sync and fine-grained enforcement without removing audit data or breaking coarse authentication.

## 7. Verification, rollback, and observability

**Verification strategy:**

- Backend unit: role helpers, policy service, API validation, token-claim mapping, sync idempotency.
- Gateway integration: PostgreSQL/Liquibase with Testcontainers; cross-app denial; revocation; audit; registration transitions.
- Service integration: JWT validation with/without `app_access`; public-route regressions.
- Frontend: Vitest for reducers/guards/i18n; accessibility checks; Cypress for end-to-end flows.
- Docs-only PR: Prettier check on the spec and ADR; plain-text `Refs #103`.

Example later commands:

```text
npm run backend:unit:test --workspace gateway
npm run backend:integration:test --workspace gateway
npm run webapp:test --workspace gateway
npm run backend:unit:test --workspace mfg
npx prettier --check docs/superpowers/specs/2027-01-02-user-management-role-app-access-design.md docs/adr/0007-gateway-owned-app-entitlements.md
```

**Rollback:** Keep schema additive. Use feature flags for shell gating, gateway entitlement enforcement, Keycloak sync, and service claim checks. Disable fine-grained features first; retain audit/outbox data for reconciliation. Realm changes must be exported/versioned and reversed only through an owner-approved procedure. Liquibase rollback is not assumed; use forward fixes or tested restore procedures.

**Observability:** Correlate gateway and service logs, emit denial/sync/registration metrics, alert on sync lag and outbox growth, and dashboard 401/403 spikes after rollout.

## 8. Open questions for owner

1. **Do we need `ROLE_SUPER_USER`, who owns it, and how is it bootstrapped?** Default: yes; one named human owner; additive `ROLE_ADMIN`; audited break-glass assignment. Why: prevents shared accounts and lockout.
2. **Does "admin-only shell" exclude `ROLE_USER` entirely, or only from administration?** Default: administrative shell is admin/super-user only; users get an allowed-app launcher. Why: preserves U7 while honoring the shell restriction.
3. **Is `ROLE_USER` always a Keycloak account?** Default: yes; anonymous remains public browse only. Why: avoids a second identity model.
4. **Who may own apps and appoint app admins?** Default: super user assigns initial owners; owners appoint admins; app admins grant only `APP_USER`. Why: least privilege and clear accountability.
5. **What does "create an internal app/service" mean?** Default: approve registry metadata, `serviceKey`, and routing intent; code/deployment/remote wiring remain separate engineering work. Why: avoids unsafe runtime provisioning.
6. **What is the external-app policy?** Default: HTTPS/domain approval plus OIDC validation; otherwise metadata-only with no user grants. Why: the gateway cannot enforce authorization inside arbitrary external sites.
7. **What per-app user management is allowed?** Default: list, grant, revoke, suspend, and view last access for existing users; no create/reset/profile/realm-role operations. Why: limits IdP privilege and PII exposure.
8. **Keycloak versus DB source of truth?** Default: Keycloak for identity/coarse roles; gateway DB for app policy; one-way claim sync. Why: avoids dual authority and role explosion.
9. **How are deletion and audit retention handled?** Default: soft revoke, append-only audit, 1-year retention, no profile payloads. Why: supports recovery and minimizes PII.
10. **What production exposure is acceptable?** Default: gateway-only service exposure. If direct ports remain, accept stale `app_access` claims only until the 300-second token expiry or block direct app APIs. Why: closes the main defense-in-depth gap.
11. **Which session timeout is authoritative?** Default: measure the active compose/profile configuration and align gateway and Keycloak before release. Why: the supplied realm file and root guidance disagree.

## 9. Design-review self-assessment and evidence

| Checklist area                    | Result | Evidence / gap                                                             |
| --------------------------------- | ------ | -------------------------------------------------------------------------- |
| Issue, scope, goals, non-goals    | pass   | `Refs #103`; G1–G7 and explicit non-goals.                                 |
| Role/use-case matrix              | pass   | U1–U9 and A1–A6.                                                           |
| Options and trade-offs            | pass   | Keycloak-native, gateway-only, hybrid.                                     |
| Data ownership and API boundaries | pass   | Source-of-truth table, table sketch, API sketch.                           |
| Generator/Liquibase compliance    | pass   | Sub-generator, master.xml, dated changesets, changelog tests.              |
| Security/privacy/cost             | pass   | Least privilege, secret gate, token limits, direct-port risk, no spending. |
| UI/i18n/accessibility             | pass   | Semantic palette, responsive/RTL layout, keys, keyboard/focus.             |
| Testable slices and rollback      | pass   | SMALL/MEDIUM/LARGE criteria and feature flags.                             |
| Owner decisions                   | gap    | Q1–Q11 unresolved; implementation blocked.                                 |
| Keycloak claim mapper feasibility | gap    | Requires owner-approved spike against the deployed Keycloak version.       |
| Deployment exposure               | gap    | Must confirm gateway-only production topology.                             |
| Session timeout                   | gap    | Realm file and root guidance conflict.                                     |

**Evidence citations:**

- `docker-compose/realm-config/jhipster-realm.json` — realm roles, client scopes, token/session settings.
- Gateway `SecurityConfiguration`, `SecurityUtils`, `AuthoritiesConstants`, `AccountResource`, `AuthorityResource`, `AppCardResource`, and `UserService` — verified baseline symbols.
- Each service's `SecurityConfiguration.java` — independent JWT validation and coarse-role enforcement.
- `AppCard` entity / `@Table("app_card")` — current registry fields.
- `gateway/src/main/resources/config/liquibase/master.xml` — changeset registration.
- `gateway/src/main/webapp/app/routes.tsx`, `gateway/src/main/webapp/app/index.tsx`, `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts` — shell/module-federation wiring.
- `gateway/src/main/webapp/app/shared/reducers/user-management.ts`, `gateway/src/main/webapp/app/shared/jhipster/constants.ts`, `gateway/src/main/webapp/app/entities/authority/` — current frontend administration surface.
- `docs/superpowers/specs/2026-12-19-mfg-role-landing-design.md` — existing role-aware landing behavior.
- `AGENTS.md`, `gateway/AGENTS.md`, `mfg/AGENTS.md`, `docs/agentic-sdlc/approval-matrix.md`, `docs/agentic-sdlc/design-review-checklist.md`, `docs/adr/README.md` — repository rules and gates.
