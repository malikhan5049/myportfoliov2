# ADR-0007: Gateway-owned app entitlements with Keycloak coarse roles

Status: Proposed
Date: 2027-01-02
Decision owner: Repository owner (solo developer); acceptance is owner-only
Related: Refs #103; [user-management design](../superpowers/specs/2027-01-02-user-management-role-app-access-design.md)

## Context

The repository authenticates through Keycloak and authorizes coarse `ROLE_ADMIN`/`ROLE_USER` access at the gateway and each service. `AppCard` is a catalog record, not an ownership or entitlement model. There is no admin user-management API, no platform-owner role, and no app-scoped authorization claim.

Issue #103 requires per-app access for administrators and end users, per-app user management, and app registration. Keycloak-only app roles would create role explosion and privileged Admin API coupling. Gateway-only enforcement would leave directly reachable services unable to distinguish app entitlements.

## Decision

Adopt a hybrid authorization model:

1. Keycloak is authoritative for identity and coarse realm roles: `ROLE_SUPER_USER`, `ROLE_ADMIN`, and `ROLE_USER`.
2. Gateway PostgreSQL is authoritative for app grants, app administrators/owners, registration requests, lifecycle state, and audit.
3. The gateway evaluates app policy on every protected internal request and denies revocation immediately.
4. A reliable one-way synchronization publishes a compact `app_access` claim for service-side defense in depth. The claim is derivative and contains no PII.
5. Services continue validating JWTs and coarse roles and additionally require app scopes for app-specific endpoints.
6. Routine app administration does not use Keycloak user CRUD. Coarse role assignment and claim synchronization use only an owner-approved, narrowly scoped Admin API integration.
7. `ROLE_SUPER_USER` is additive to `ROLE_ADMIN`, owner-assigned, audited, and intended for platform operation rather than shared use.

## Consequences

### Positive

- Clear ownership and least-privilege boundaries.
- Immediate gateway revocation and auditable app policy.
- No per-app realm-role explosion.
- Service defense in depth without trusting gateway headers.
- Reuses existing PostgreSQL, Keycloak, Liquibase, and JHipster conventions.

### Trade-offs and risks

- Eventual consistency between gateway DB and token claims.
- Keycloak Admin credentials and realm configuration become security-sensitive.
- Direct service exposure can permit stale claims until token expiry.
- Additional sync/outbox operational complexity.
- Token size must be bounded and monitored.

### Mitigations

- Transactional outbox, idempotent worker, sync-lag metrics, and retries.
- Owner-gated secret storage and least-privilege service account.
- Gateway-only production exposure or an explicitly accepted bounded stale-token window.
- Feature flags for enforcement and synchronization.
- Additive migrations, audit retention policy, and tested rollback.

## Alternatives considered

- **Keycloak-native roles/groups:** rejected for role explosion, token bloat, and administrative coupling.
- **Gateway-only entitlement store:** viable fallback, but insufficient if services remain directly reachable.
- **Trust gateway headers:** rejected because services currently validate JWTs independently and headers would weaken the trust boundary.

## Follow-ups

- Owner answers Q1–Q11 in the design spec.
- Verify Keycloak protocol-mapper and Admin API feasibility with a read-only spike before implementation approval.
- Confirm production gateway-only exposure and the authoritative session-timeout configuration.
- Record owner approval before changing the ADR status to Accepted or applying realm/database changes.
