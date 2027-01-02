# MFG Personalization — Sensitive Financial Data Design

**Date:** 2027-01-02
**Status:** Draft (spec-only, no implementation)
**Scope:** MFG personalization data for sensitive financial, asset, family and future-plan information: data minimization, consent, encrypted storage, `/api/me/**` API contract, MFG UI direction, phased slices and owner questions.
**Related:** [Issue #104](https://github.com/malikhan5049/myportfoliov2/issues/104), [ADR-0007](../../adr/0007-mfg-encrypted-personal-finance-vault.md), [MFG Design](2026-12-12-mfg-design.md), [MFG Offer Serving Phase 1 Design](2027-01-01-mfg-offer-serving-phase1-design.md), [Design Review Checklist](../../agentic-sdlc/design-review-checklist.md), [Approval Matrix](../../agentic-sdlc/approval-matrix.md), [AGENTS.md](../../../AGENTS.md), [mfg/AGENTS.md](../../../mfg/AGENTS.md)

## 1. Intent and why

Issue #104 asks MFG to personalize around a user's real financial life: salary/income, cards, bank accounts, memberships, subscriptions, investments, assets (car, mobile, laptop), school/university, family members, and future plans (trips, investments, career goals). Today MFG only holds lightweight personalization records keyed by `user_key` (`user_card`, `commitment`, `commitment_item`, `savings_event`, `budget_envelope`, `preference_signal`, `usage_event`); there is no general personal/financial profile.

Collecting this data creates a high-value privacy and security target: a database dump, a log line, an over-broad admin screen or an accidental card number would be far more damaging than a typical offer record. This design defines what MFG may collect, how it is protected and consented, how it is exposed only to its owner, and how personalization consumes derived coarse signals without leaking raw facts. It is a specification only: implementation slices below are future work behind owner gates.

## 2. Goals, non-goals and anti-goals

### Goals

- `G1` Let an authenticated MFG user optionally enter a curated personal profile covering income/benefits, non-secret account references, investments, assets, memberships/subscriptions, family members, education and future plans.
- `G2` Minimize data: capture coarse categories, labels and amount bands by default; optional exact amounts only when explicitly enabled and never credentials, card numbers, bank account numbers, security answers or government IDs.
- `G3` Protect sensitive fields at rest with application-level authenticated encryption (per-user data key wrapped by an operator key), binding ciphertext to the owning user and item through AAD.
- `G4` Enforce strict per-user ownership on `/api/me/**`: only the authenticated subject can read/write/export/delete their data; anonymous identities and other users get 401/404; generated admin REST never returns decrypted payloads.
- `G5` Require explicit, versioned, per-group consent; support export and hard delete; keep audit metadata free of sensitive values.
- `G6` Feed personalization only through allowlisted, coarse derived signals (e.g. category affinity), never raw salary, balances, family details or plan notes.
- `G7` Deliver MFG-owned UI inside the existing microfrontend with `en` and `ar-ly` (RTL) i18n, accessibility, responsive layout and light/dark themes.

### Non-goals

- No implementation in this spec-only PR; no application code, generated layers, Liquibase changeset, entity generation or UI is applied here.
- No third-party bank/card aggregation, open-banking, credential entry, statement upload or transaction scraping.
- No storage of PAN, expiry, CVV, bank account/routing numbers, IBANs, card PINs, passwords, OTPs, government IDs, or contact details for family members.
- No new microservice, external KMS/HSM, paid provider or infrastructure spend. Key material stays in operator-managed secret configuration (owner-gated, unspecified target until deployment target exists).
- No social/sharing features between family members or users in the first phase.
- No automatic retention purge in the first phase beyond explicit user deletion; retention policy is an owner question.
- No changes to gateway, blog, store, orders, payments or to `reactive-mf.jdl`.

### Anti-goals

- A plaintext "financial profile" table, admin detail screen or CSV export that exposes raw financial data.
- Reusing `UserCard`, `Commitment` or `SavingsEvent` to smuggle sensitive profile fields into existing generated CRUD screens.
- Using raw personal facts in search ranking, logs, metrics tags or offer-query parameters.
- Collecting data "just in case" without a named personalization use and consent group.

## 3. Verified baseline facts

| Area                | Verified baseline                                                                                                                                                                                                                                                                                                                                                                                                                  | Source                                                                                                                        |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Runtime             | `mfg` is a Spring WebFlux reactive microservice on port 8085 (dev 9005), PostgreSQL 18 + PostGIS via R2DBC, Liquibase, JHipster-generated with React/Vite microfrontend.                                                                                                                                                                                                                                                           | `mfg/AGENTS.md`, `AGENTS.md`                                                                                                  |
| Personalization     | `service.me`, `service.calendar`, `service.timing` own personalization; `MeProfileService` exists; ledger views live under `service.ledger` and identity under `service.identity`. Existing `/api/me/**` resources include `/api/me/ledger`, `/cards`, `/envelopes`, `/preferences`, `/` (usage), `/occasions`, `/commitments`, `/commitment-items`, `/calendar`.                                                                  | `mfg/src/main/java/com/okta/developer/mfg/service/`, `web/rest/Me*Resource.java`, `mfg/AGENTS.md`                             |
| Existing entities   | 15 generated entities: `CardProduct`, `UserCard`, `Merchant`, `Branch`, `Offer`, `OfferWindow`, `EligibilityRule`, `MembershipProgramme`, `Commitment`, `CommitmentItem`, `SavingsEvent`, `BudgetEnvelope`, `SaleSeason`, `PreferenceSignal`, `UsageEvent`. No family, asset, salary, bank-account, investment, trip, school/university or personal-subscription entity exists.                                                    | `mfg/mfg.jdl`, `mfg/src/main/resources/config/liquibase/changelog/`                                                           |
| Ownership           | User-scoped rows carry `user_key` (opaque `varchar(255)`) with indexes; anonymous keys are stored hashed in `anonymous_key`. `MeLedgerResource` resolves the subject via `IdentityService.requireAuthenticatedSubject()`. Anonymous identities exist via `POST /api/identity/anonymous`.                                                                                                                                           | `20261222090000_identity_ledger_hardening.xml`, `MeLedgerResource.java`, `IdentityService.java`, `SecurityConfiguration.java` |
| Security            | `SecurityConfiguration` permits `/api/me/**` at the HTTP layer and delegates identity checks to resources; generated `/api/<entity>/**` patterns require `ROLE_ADMIN`; other `/api/**` require authentication. `SecurityUtils` extracts `subject` from JWT/OIDC, `preferred_username` as login, and `ROLE_*` claims. Authorities include `ROLE_ADMIN`, `ROLE_USER`, `ROLE_ANONYMOUS`. No `@PreAuthorize` usage was found in `mfg`. | `SecurityConfiguration.java`, `SecurityUtils.java`, `AuthoritiesConstants.java`                                               |
| Card data rule      | "No card secrets, ever": MFG models card product name/network/tier only; no card number, expiry or CVV column.                                                                                                                                                                                                                                                                                                                     | `mfg/AGENTS.md` (D13), `CardProduct`/`UserCard` in `mfg.jdl`                                                                  |
| Persistence rules   | New entities must use the JHipster entity sub-generator in `mfg` (`npx jhipster entity <Name>`); `reactive-mf.jdl` is a scaffold record and is never modified/reapplied. Liquibase changesets are forward-only, date-prefixed (`yyyyMMddHHmmss_description.xml`), registered in `master.xml`; no raw SQL outside changelogs. Timestamps are naive UTC.                                                                             | `AGENTS.md`, `mfg/AGENTS.md`, `mfg/src/main/resources/config/liquibase/master.xml`                                            |
| Frontend            | `mfg/module-federation.config.ts` exposes `./entities-menu`, `./entities-routes`, `./landing-menu-links`, `./landing`, `./browse`, `./plan`, `./calendar`, with shared imports relative to the Vite root. Locales are `en` and `ar-ly` (RTL). Custom product modules exist for home, browse, plan and calendar.                                                                                                                    | `mfg/module-federation.config.ts`, `mfg/mfg.jdl`, `mfg/src/main/webapp/i18n/`                                                 |
| Existing docs       | No dedicated privacy, encryption, PII or retention spec/ADR exists. Existing offer specs defer retention/purge and mention coarse-grid location privacy. Latest ADR is `0006-route-scoped-pwa-manifests.md`.                                                                                                                                                                                                                       | `docs/adr/`, `docs/superpowers/specs/`                                                                                        |
| Deployment baseline | Compose runs `mfg-postgresql` with `postgis/postgis:18-3.6` and trust auth; `application-prod.yml` has standard Liquibase/R2DBC localhost defaults and no application-level encryption configuration. Kubernetes stays validate-only until a real target exists.                                                                                                                                                                   | `docker-compose/docker-compose.yml`, `mfg/src/main/resources/config/application-prod.yml`, `AGENTS.md`                        |

## 4. Problem statement and design constraints

The user benefit is real: knowing a user's budget bands, family stage and upcoming plans lets MFG rank offers and timing advice responsibly (e.g. school-season costs, car maintenance, subscription renewal, trip saving). The risk is equally real:

1. **Sensitivity:** income, balances, assets, family structure and future plans are high-impact personal data. Exact values are rarely needed for offer ranking; coarse bands, categories and dates are usually enough.
2. **Irreversible mistakes:** storing card/bank credentials or numbers creates a breach liability that no personalization gain justifies. Existing card rule already forbids card secrets; this design extends the prohibition to bank account identifiers, IBANs, credentials and identity documents.
3. **Isolation:** `/api/me/**` is HTTP-permitAll and authenticates inside resources, so a new resource must explicitly require a non-anonymous authenticated subject and scope every query by that subject. Cross-user IDOR is the primary application vulnerability to design out.
4. **Generated CRUD surface:** JHipster generates admin-only REST resources and React entity screens. Sensitive entities must not become normal entity screens or admin-readable plaintext payloads.
5. **Encryption without a KMS:** the repo has no KMS/HSM or secrets management beyond environment/Compose/Kubernetes configuration. Field-level encryption is still required, but key provisioning, rotation and backup are owner-gated operational decisions.
6. **Repo-native delivery:** new entities must go through the entity generator and forward-only Liquibase; UI lives in `mfg` with all strings in both locale bundles; no new service or paid spend is justified.

## 5. Options considered

| Option                                              | Summary                                                                                                                     | Pros                                                                                                                      | Cons / risks                                                                                                                                                   | Verdict      |
| --------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------ |
| A. Extend existing entities only                    | Add a few columns/rows to `PreferenceSignal`, `UserCard`, `Commitment`, `BudgetEnvelope`.                                   | Smallest schema change; reuses `/api/me/**` and UI patterns.                                                              | Mixes sensitive PII into generated CRUD surfaces and existing DTOs; no coherent consent/retention boundary; hard to encrypt/delete safely.                     | Rejected     |
| B. Server-side plaintext relational tables          | New typed tables for income, assets, family, plans with plaintext columns and standard admin CRUD.                          | Simple queries and reporting; fastest.                                                                                    | Unacceptable privacy/security exposure on DB dump, logs, admin screens and backups; fails least-privilege and data-minimization goals.                         | Rejected     |
| C. Server-side encrypted vault (recommended)        | Small encrypted item store in `mfg`, per-user DEK wrapped by operator KEK, coarse columns only, consent-gated `/api/me/**`. | Data stays server-side for cross-device personalization; minimizes plaintext and schema surface; no new service or spend. | Requires key management/rotation design; encrypted fields cannot be queried directly (acceptable with coarse signals); extra service code.                     | **Selected** |
| D. Client-only encrypted local vault                | Browser stores encrypted JSON in IndexedDB/local storage; server only receives coarse preferences.                          | Strongest server-side privacy; no server breach exposure.                                                                 | Device-bound, lost on browser clear/device change; client crypto and backup complexity; poor multi-device personalization; server still needs derived signals. | Deferred     |
| E. Separate vault microservice or external provider | New service holds encrypted PII, or third-party provider handles profiles.                                                  | Strong network isolation; possible managed key management.                                                                | New platform/service beyond repo-native tooling; operational cost, deployment and spend; violates no-provisioning constraint.                                  | Deferred     |

Option D remains a possible future complement (local-only exact values) and Option E can be revisited only via a new owner-approved ADR if a real deployment target exists.

## 6. Recommended approach (Option C)

### 6.1 Data minimization and classification

MFG accepts only **manual, user-entered** data. Allowed item groups and minimum payloads:

| Group          | Allowed item types                                         | Stored payload (encrypted)                                                                                                   | Explicitly forbidden                                                             |
| -------------- | ---------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
| `INCOME`       | Salary/income, freelance/other income                      | Amount band (default) or exact amount (opt-in), currency, pay cadence, optional label, effective date                        | Employer identity documents, payslip files, payroll credentials, account numbers |
| `ACCOUNT_REF`  | Bank account reference, card reference, investment account | Label, institution nickname, account kind (`CHECKING`/`SAVINGS`/`CARD`/`BROKERAGE`), optional balance band, currency         | PAN, expiry, CVV, IBAN, account/routing number, PIN, password, OTP, statements   |
| `ASSET`        | Vehicle, mobile, laptop, other durable                     | Label, asset kind, acquisition year (optional), value band (default) or exact value (opt-in), `SELF`/`FAMILY` ownership      | VIN, IMEI, serial/registration numbers, device credentials, photos/documents     |
| `SUBSCRIPTION` | Membership, subscription                                   | Service label, category, billing cadence, renewal date (optional), amount band (default) or exact amount (opt-in), currency  | Payment card details, account credentials                                        |
| `FAMILY`       | Family member                                              | Display name (optional), relationship, age band or birth year (not full DOB), optional school/university name, `SELF` scope  | National IDs, contact details, medical data, photos, exact address               |
| `PLAN`         | Trip, investment, career, education, other future plan     | Plan kind, title/label, optional target date, target amount band (default) or exact amount (opt-in), currency, optional note | Passport numbers, booking credentials, employer secrets, salary letters          |

Rules:

- **Bands by default.** Provide fixed band enums (e.g. currency-aware monthly income/amount bands) for the common path; exact amounts are an explicit per-item opt-in and still encrypted. This reduces precision of stored data and UI burden.
- **No free-form secret fields.** The request schema has a fixed allowlist of fields per item type. Unknown JSON properties are rejected (`422`). Server-side validation rejects values that look like card/account numbers or long digit runs where not permitted and caps text lengths (e.g. label/title/note ≤ 120 characters, no multiline notes in phase 1).
- **No files/attachments.** No receipt, statement or document upload in phase 1.
- **Consent groups.** Consent is per group (`INCOME`, `ACCOUNT_REF`, `ASSET`, `SUBSCRIPTION`, `FAMILY`, `PLAN`) with a `policyVersion`. Writing or deriving from a group requires active consent; revoking consent deletes that group's items immediately.
- **Authenticated only for sensitive data.** Anonymous identities (`anonymous_key`) may continue to use non-sensitive personalization (existing preferences/calendar) but cannot create vault items or consents. Sensitive data requires an authenticated subject (`ROLE_USER`; `ROLE_ADMIN` is not a superpower here).

### 6.2 Entities and schema sketch

Generate new entities in `mfg` with the JHipster entity sub-generator; never edit `reactive-mf.jdl` or hand-write generated layers. Proposed entities (names/shape confirmed before generation):

1. `PersonalConsent` — plaintext metadata, ownership-scoped:
   - `userKey` (required, opaque subject key from `IdentityService`, indexed)
   - `group` enum `PersonalDataGroup` (`INCOME`, `ACCOUNT_REF`, `ASSET`, `SUBSCRIPTION`, `FAMILY`, `PLAN`)
   - `status` enum (`GRANTED`, `REVOKED`)
   - `policyVersion` (required, e.g. `2027-01-01`)
   - `grantedAt`, `revokedAt`, `updatedAt`
   - Unique `(userKey, group)`; no payload data.
2. `PersonalVaultItem` — encrypted payload, minimal plaintext columns:
   - `userKey` (required, indexed; owner from server-side subject only)
   - `group` enum (lets deletion/consent revocation scope by group without decrypting)
   - `payloadCiphertext` (`bytea`/`varbinary`, AES-256-GCM ciphertext+tag)
   - `payloadNonce` (96-bit random nonce, unique per encryption)
   - `keyVersion` (integer/string identifying wrapped DEK version)
   - `status` enum (`ACTIVE`, `DELETED` only if soft-delete audit needed; default hard delete)
   - `createdAt`, `updatedAt`
   - No plaintext label, amount, institution, family name or item type; the encrypted payload holds `itemType`, label/value band/amount, currency and optional dates/notes.
3. `PersonalVaultKey` — per-user envelope key:
   - `userKey` (unique), `wrappedDek`, `dekNonce`, `kekVersion`, `createdAt`, `rotatedAt`
   - Plaintext metadata contains no user facts; the DEK is generated lazily on first item and destroyed on full profile deletion.

All schema changes are forward-only Liquibase changelogs generated for the new entities and registered in `mfg/src/main/resources/config/liquibase/master.xml`. Generated entity REST resources remain `ROLE_ADMIN`-only per existing `SecurityConfiguration` rules and return only opaque ciphertext/metadata; they are not the product API and must not expose decrypted fields. The product surface is custom `/api/me/**` resources/DTOs in `web/rest`.

### 6.3 Encryption design

- **Algorithm:** AES-256-GCM with a fresh random 96-bit nonce per encryption and a 128-bit authentication tag. Use JDK crypto (`javax.crypto`), no new dependency.
- **Envelope:** one random 256-bit DEK per user, wrapped with the operator KEK (AES-256-GCM or AES-KW) and stored in `PersonalVaultKey`. KEK comes from operator secret configuration, never from repo files, Compose defaults, logs or prompts.
- **AAD binding:** include `userKey`, `PersonalVaultItem` id, `group` and schema version in AES-GCM AAD so ciphertext cannot be swapped across users/items/groups.
- **Rotation:** `keyVersion`/`kekVersion` allow re-encryption or DEK re-wrap in a background maintenance task; version 1 can simply support versioned keys without automated rotation.
- **Deletion:** deleting an item removes the ciphertext row; deleting the profile removes all items, keys and consents (except minimal audit metadata) so ciphertext becomes unrecoverable. Backups follow the existing database backup lifecycle and are an owner question.
- **Logging/observability:** never log request bodies, decrypted payloads, tokens or key material; error messages are generic; metrics carry only aggregate counters without user/item labels. Do not enable HTTP request-body logging for `/api/me/personal-profile/**`.

### 6.4 API sketch (`/api/me/**`)

All endpoints resolve the owner from the authenticated JWT/OIDC subject via `IdentityService.requireAuthenticatedSubject()` (or equivalent subject helper), reject anonymous identities with `401`, and never accept a client-supplied `userKey`. Another user's item id returns `404` to avoid existence leaks.

| Method & path                                        | Purpose                                                                                                                                                      |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `GET /api/me/personal-profile`                       | Return decrypted profile grouped by consent group for the current subject (sections without consent omitted).                                                |
| `GET /api/me/personal-profile/consents`              | List consent state + policy version per group.                                                                                                               |
| `PUT /api/me/personal-profile/consents/{group}`      | Grant/revoke consent (`{ status, policyVersion }`). Revoke deletes that group's items and keys if empty; returns updated consent.                            |
| `POST /api/me/personal-profile/items`                | Create item (`{ group, itemType, fields }`). Requires granted consent for group; validates allowlisted fields; encrypts payload; returns decrypted item DTO. |
| `PUT /api/me/personal-profile/items/{id}`            | Update own item (ownership checked in repository query); same validation/encryption rules.                                                                   |
| `DELETE /api/me/personal-profile/items/{id}`         | Hard-delete own item; `204`; `404` for missing/other-user ids.                                                                                               |
| `GET /api/me/personal-profile/export`                | Export own decrypted profile as JSON (`Content-Disposition: attachment`), no caching; auditable without logging values.                                      |
| `DELETE /api/me/personal-profile`                    | Delete all items, keys and consents for the subject; returns `204`; audit entry stores action/timestamp only.                                                |
| `GET /api/me/personal-profile/summary` (slice S3/S5) | Return only derived coarse signals allowed for personalization (no raw values), for UI preview and consent transparency.                                     |

Validation/error semantics: `400` malformed JSON; `401` unauthenticated/anonymous; `403` consent missing or policy version mismatch; `404` not owned; `409`/`422` schema/allowlist violation; `413` oversized payload (cap request body, e.g. 8 KB). Feature flag (e.g. `mfg.personalization.vault.enabled=false` by default) gates endpoints/UI until owner enables.

### 6.5 Personalization signal boundary

Raw vault data never enters `service.search`, offer candidates, URL/query parameters, logs or existing preference tables. Slice S3/S5 may derive a small allowlist of coarse signals into the existing `PreferenceSignal` model (e.g. category affinity weights such as `EDUCATION`, `AUTOMOTIVE`, `TRAVEL`, `SUBSCRIPTIONS`) only with active consent for the contributing group and only after explicit recomputation; no raw amounts, labels, names or dates. A user can opt out per group and revocation clears derived signals attributable to that group. Mapping from raw items to signals is deterministic and unit-tested; no free-text notes are ever used as signals.

### 6.6 UI direction (advisory, unattended owner to confirm)

Grounded in the subject — a private household money-and-plans ledger inside MFG, not a generic admin CRUD table:

- **Palette tokens (5):** `--mfg-vault-paper #F1F5F1` (cool sage paper), `--mfg-vault-ink #142019` (deep green-black), `--mfg-vault-forest #22604A` (primary actions/consent), `--mfg-vault-moss #7CA98C` (supporting lines/tags), `--mfg-vault-amber #B7791F` (privacy/consent cautions). Dark theme derives `paper`→deep slate green and `ink`→soft paper with the same semantic roles; contrast checked to WCAG AA.
- **Typography:** one bilingual humanist family supporting Latin and Arabic (`IBM Plex Sans Arabic` or existing MFG stack as fallback) with semibold section headings and tabular numerals (`font-variant-numeric: tabular-nums`) for money/bands; no decorative display face, no all-caps labels. Arabic bundle `ar-ly` uses logical properties and mirrored layout.
- **Layout concept:** a single left-aligned ledger sheet inside a calm page, with a narrow sticky group rail (Income, Accounts, Assets, Subscriptions, Family, Plans) and ruled section dividers that encode grouping rather than decorate. A consent gate appears before entry: each group shows what MFG uses it for, status, and a clear revoke action. Empty state invites adding a first item with a short value explanation. No identical rounded card grid, no numbered badges except actual consent→add→review steps.
- **Wireframe sketch:**

```text
+----------------------+---------------------------------------------+
| Privacy & use        |  Income                          [Add item] |
|  [x] Income          |  -----------------------------------------  |
|  [ ] Accounts        |  Monthly range   8k-12k SAR   [Edit][Del]   |
|  [ ] Assets          |  -----------------------------------------  |
|  [ ] Subscriptions   |  + Add another income source                |
|  [ ] Family          |                                             |
|  [ ] Plans           |  Consent: granted 2027-01-02  [Revoke]      |
|  [Export] [Delete]   |                                             |
+----------------------+---------------------------------------------+
```

- **Visual principles / interaction:** spend boldness only on the consent gate and clear data-ownership actions; everything else is quiet, readable and tabular. Every string uses i18n keys in `mfg/src/main/webapp/i18n/en` and `ar-ly`; no hardcoded text. Icon buttons have accessible labels, focus states are visible, motion is limited to state feedback and respects `prefers-reduced-motion`. Route is MFG-owned (e.g. `./personal-profile` exposed from `mfg` module federation or an MFG route consistent with existing plan/calendar exposes; shared imports stay relative to Vite root).

### 6.7 Privacy, security, cost and operational considerations

- **Legal/regulatory:** owner must confirm the applicable privacy regime (e.g. Saudi PDPL/CCPA/GDPR as relevant) and consent copy; this design assumes explicit opt-in consent, purpose limitation, access/export/delete rights and data minimization.
- **Threat model:** DB read exposure, backup exposure, SQL injection (R2DBC parameterized queries), IDOR via item id, admin generated endpoints, log leakage, XSS in UI, malicious input with embedded secrets. Mitigations: token-only ownership, AAD-bound encryption, allowlisted validation, no payload logging, no admin decrypt path, strict CSP/normal React escaping, dependency-free crypto.
- **Cost:** no paid services, no external calls, no provisioned infrastructure; storage is small (few KB per user), encryption CPU negligible; operational cost is KEK provisioning/rotation and DB backup handling, both owner-gated.
- **Observability:** counters for created/updated/deleted/exported items and consent changes with no user/item dimensions; errors are generic; no audit of raw values. Health unaffected; existing metrics endpoint untouched.
- **Rollback:** keep feature flag off by default; schema additions are additive and forward-only; a disabled feature hides UI/API while preserving stored rows only if explicitly intended; deletion is irreversible by design. Dropping tables is an owner-approved destructive action, not automatic.
- **Dependencies:** no new libraries expected (JDK AES-GCM, existing Spring/React/Vite stack); entity generation is via the existing JHipster generator.

## 7. Risks and mitigations

| Risk                                                   | Mitigation                                                                                                                                                  |
| ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Users enter card/bank numbers or sensitive free text   | Fixed allowlist schema, field validators, helper copy "never enter card or account numbers", server rejects unknown fields/long digit patterns.             |
| Cross-user data access or admin reading decrypted data | Owner always from subject; repository queries by `userKey`; 404 for non-owned ids; generated admin REST returns only ciphertext; no admin decrypt endpoint. |
| Key loss makes data unreadable                         | Documented operator backup of KEK/secret config; versioned keys; clear error state and option to reset profile.                                             |
| Key rotation/compromise                                | Versioned `kekVersion`/`keyVersion`, DEK re-wrap path, revocation/deletion; owner runbook for KEK rotation.                                                 |
| Sensitive data leaks through logs/metrics/search       | No request-body logging, no PII labels/tags, coarse derived signals only, tests assert logs/signals contain no raw values.                                  |
| Over-collection beyond a named use                     | Per-group consent and summary of allowed uses; exact values opt-in; deferred features require new spec/ADR.                                                 |
| Retention/backups retain deleted data unexpectedly     | State backup/retention policy in owner questions and document restore caveat; hard delete in primary DB, retention policy owner-gated.                      |

## 8. Phased implementation slices

Slices are intentionally ordered so the security core and ownership rules land before any UI. Each slice is independently testable and stays behind the vault feature flag until owner enables it. "Small/medium/large" are relative effort labels.

### Slice S1 — Small: consent, ownership helper and crypto core

- **Deliverables:** `PersonalConsent` entity via generator + Liquibase changeset registered in `master.xml`; `VaultCrypto` service (AES-256-GCM, AAD binding, key version, unit-testable); `/api/me/personal-profile/consents` GET/PUT endpoints with authenticated-subject resolution, anonymous rejection, ownership scoping; feature flag; i18n keys for consent labels in `en`/`ar-ly` if UI strings are added later; unit tests for crypto and consent service.
- **Acceptance criteria:**
  - `AC-S1.1` Round-trip encrypt/decrypt succeeds; tampering ciphertext/AAD fails closed; each encryption uses a unique nonce.
  - `AC-S1.2` Anonymous identity gets `401` on consent endpoints; authenticated user can grant/revoke and only sees own consent; generated consent REST is `ROLE_ADMIN` without decrypted data.
  - `AC-S1.3` Revoking consent deletes that group's items (schema/service path stubbed safely if no items yet) and records no sensitive value in logs.
  - `AC-S1.4` New Liquibase changeset is forward-only, registered, and existing tests pass; prettier check passes.

### Slice S2 — Medium: encrypted vault items and profile API

- **Deliverables:** `PersonalVaultItem` and `PersonalVaultKey` entities via generator + Liquibase changeset; `PersonalVaultService` with create/update/delete/get/export, allowlisted payload schemas per group/type, exact-amount opt-in, validation rejecting forbidden fields/patterns and oversized bodies; `/api/me/personal-profile` and `/api/me/personal-profile/items/**` + `/export` + full `DELETE`; hard delete of key when last item removed; unit + integration tests.
- **Acceptance criteria:**
  - `AC-S2.1` Invalid/unknown properties and card/bank-like values are rejected with `422` and never persisted; labels/notes length caps enforced.
  - `AC-S2.2` Integration test proves persisted row stores ciphertext differing from plaintext, decrypts only for owning subject, and returns `404` for another user's item.
  - `AC-S2.3` Export returns only own decrypted JSON with `Content-Disposition` and no-store cache headers; full delete removes items, keys and consents, leaving only non-sensitive audit metadata.
  - `AC-S2.4` Generated entity REST remains admin-only and never returns decrypted payload; no sensitive value appears in logs.
  - `AC-S2.5` Targeted unit + integration tests pass; formatting passes.

### Slice S3 — Medium: family, future plans and derived coarse signals

- **Deliverables:** extend item schemas to `FAMILY` and `PLAN` (all fields encrypted, minimal shape); deterministic derivation service writing allowlisted coarse `PreferenceSignal` values (e.g. category affinity) only with active consent; opt-out/revocation clears derived signals attributable to a group; `/api/me/personal-profile/summary`; tests.
- **Acceptance criteria:**
  - `AC-S3.1` Family/plan items accept only allowlisted fields and reject IDs/contacts/long notes; encrypted at rest.
  - `AC-S3.2` Derived signal tests confirm only allowlisted coarse keys are written and no raw amount/label/name/date leaks into `preference_signal` or query parameters.
  - `AC-S3.3` Revoking a group removes both its items and its derived signals; other groups' data remains intact.
  - `AC-S3.4` Targeted unit/integration tests and formatting pass.

### Slice S4 — Large: MFG personal profile UI and i18n

- **Deliverables:** custom MFG microfrontend product page (not a generated entity screen), route/expose wiring consistent with existing `browse`/`plan`/`calendar` conventions, consent gate, grouped ledger UI per Section 6.6, item create/edit/delete, export/delete confirmation, empty/error/loading states; i18n in both `en` and `ar-ly`; Vitest component tests and Cypress e2e for consent→add→edit→revoke/delete; accessibility/responsive/light-dark checks.
- **Acceptance criteria:**
  - `AC-S4.1` All visible strings resolve through i18n keys present in both `en` and `ar-ly`; RTL layout mirrors correctly via logical properties; no hardcoded UI strings.
  - `AC-S4.2` A user cannot reach item entry for a group until consent is granted; revoking consent removes that group's items from the view after confirmation.
  - `AC-S4.3` Keyboard-only navigation, visible focus, labelled icon buttons and WCAG AA contrast hold in light and dark themes; reduced-motion respected.
  - `AC-S4.4` Route/expose and shared-import paths follow module-federation rules (relative to Vite root); webapp tests, build and formatting pass.
  - `AC-S4.5` Generated entity screens are not linked in the personalization menu; no admin screen exposes sensitive payloads.

### Slice S5 — Large: personalization consumption behind flag

- **Deliverables:** opt-in consumption of allowlisted coarse signals in MFG offer ranking/planning (fallback to existing behavior when absent or flag off), transparent "used for personalization" summary in UI, operational metrics (aggregate counts only), feature flag rollout, tests and update to mfg docs.
- **Acceptance criteria:**
  - `AC-S5.1` With no consent or no signals, offer results are byte-for-byte identical to baseline behavior; with signals, only coarse category affinity affects ranking, verified by unit tests with fixture offers.
  - `AC-S5.2` No raw vault field appears in offer-search request/response logs, metrics tags, cache keys or URLs; tests assert redaction boundary.
  - `AC-S5.3` Revoking consent removes derived signals and subsequent results revert to baseline; flag off disables consumption without deleting user data.
  - `AC-S5.4` Targeted backend/webapp tests, build and formatting pass; owner reviews flag enablement and rollout.

### Deferred (require new spec/ADR and owner approval)

- Bank/card aggregation or credential linking (design explicitly forbids credentials).
- Exact-value local-only/client vault sync (Option D).
- Separate vault service or external KMS/HSM (Option E).
- Family sharing/delegated access, document uploads, OCR, statement import, retention auto-purge, production backup encryption/restore validation.

## 9. Testing and delivery plan

- **Unit tests:** `VaultCrypto` (roundtrip, AAD mismatch, tamper, unique nonce), validation/allowlist, consent service, derived signal mapping, ownership scoping; run with `npm run backend:unit:test --workspace mfg` (no Docker).
- **Integration tests:** Testcontainers PostgreSQL for Liquibase changesets, encrypted persistence, cross-user 404, export/delete, generated REST access; run with `npm run backend:integration:test --workspace mfg` when touching repository/DB/migrations/auth wiring (Docker required).
- **Frontend tests:** Vitest component tests for consent gate/forms/error states; Cypress e2e for the end-to-end profile flow and RTL check; run with `npm run webapp:test --workspace mfg` and the existing e2e flow.
- **Build/format checks:** `npm run build --workspace mfg` (or root build as CI dictates) and targeted Prettier check on changed docs/code files; CI is the single finish verifier for PRs per root `AGENTS.md`.
- **Implementation plan artifact:** a detailed TDD plan can be drafted at `docs/superpowers/plans/2027-01-02-mfg-personalization-sensitive-financial-data.md` after owner answers the blocking questions below; this spec intentionally does not write an implementation plan until those decisions are confirmed.

## 10. Open questions for owner

Recommendations are defaults for owner confirmation; blocking questions are marked **[blocking]** and should be answered before implementation generation.

1. **[blocking] Precision policy:** Should exact amounts be allowed at all in phase 1, or only coarse bands? **Recommended default:** bands only in slice S2; add optional exact amounts (encrypted) only after owner review. Rationale: minimizes harm and UI complexity.
2. **[blocking] KEK provisioning target:** Where will the operator KEK come from for Compose/local and eventual deployment? **Recommended default:** environment/Kubernetes secret (`MFG_VAULT_KEK` as base64 32-byte key) injected outside repo; no KMS integration until a real deployment target exists. Owner must provision the secret; no key in repo, Compose file or logs.
3. **[blocking] Legal basis, consent copy and policy version:** Which privacy regime applies and who approves bilingual consent text? **Recommended default:** explicit opt-in per group with a versioned notice drafted in `en`/`ar-ly`, owner-approved before enabling UI/flag; treat as PDPL-oriented minimization unless owner says otherwise.
4. **[blocking] Retention and backups:** How long should deleted data persist in backups, and is automatic inactivity purge wanted? **Recommended default:** hard delete in primary DB immediately; no automatic inactivity purge in phase 1; document backup retention/restore caveat for owner later.
5. **[blocking] Anonymous access:** Should anonymous users be able to store this data under an `anonymous_key`? **Recommended default:** no — sensitive vault requires an authenticated account; anonymous users keep existing non-sensitive personalization only.
6. **[non-blocking] Bank/card linking scope:** Confirm that no external bank/card aggregation, account numbers, IBANs, PAN/CVV or credential entry will be in scope. **Recommended default:** forbidden permanently for vault; manual labels/bands only; any future aggregation needs a new ADR and security review.
7. **[non-blocking] Family member fields:** Minimal family member shape? **Recommended default:** optional display name, relationship, age band (not exact DOB), optional school/university name, `SELF`/family ownership; no IDs/contacts.
8. **[non-blocking] Personalization uses:** Which groups may feed offer ranking and what coarse signals are allowed? **Recommended default:** category affinity only from `INCOME`/`ASSET`/`SUBSCRIPTION`/`PLAN` (coarse categories); `FAMILY` only after explicit family-related consent; no raw values in search.
9. **[non-blocking] UI placement/route:** Where should the profile live? **Recommended default:** MFG-owned protected route exposed from `mfg` (e.g. `./personal-profile`) linked from MFG menu/landing, not gateway settings or generated entity screens; confirm the exact label and navigation placement later.
10. **[non-blocking] Admin support access:** Should any support/admin role be able to view decrypted data? **Recommended default:** no; admins cannot decrypt user vaults, only aggregate operational metrics; any future break-glass access needs a new approved design.
11. **[non-blocking] Exact deletion semantics for consent revoke:** Delete group items immediately or after confirmation? **Recommended default:** require explicit confirmation in UI, then hard delete immediately; deletion is irreversible.
12. **[non-blocking] Size classification:** Issue #104 is treated as **extra-large** for planning. **Recommended default:** split implementation into S1–S5 PRs/task issues as above; do not implement as one PR.

## 11. Design review checklist result (advisory)

- Issue is linked and scope/acceptance criteria are drafted; open questions listed above: `pass` (Issue #104 body read; no DoR sign-off/label present — optional, no block).
- Affected app(s), routes, services and data owners named (`mfg` backend `service.me`/vault + `web/rest/Me*`, `mfg` microfrontend, `/api/me/**`): `pass`.
- Goals, non-goals, constraints, assumptions, alternatives recorded: `pass` (Sections 2, 5, 10).
- Existing accepted ADRs/guidance cited; no duplicate platform service: `pass` (ADR-0004/0005/0006 reviewed as context; ADR-0007 proposed for the vault decision; no new service).
- Service boundary, route ownership and federation exposes explicit: `pass` (mfg single-service, `module-federation.config.ts` exposes cited).
- New dependencies/generators justified against AGENTS: `pass` (JHipster entity generator only, JDK crypto no new dependency; no `reactive-mf.jdl` edit).
- Repo-native model preserved: `pass`.
- New entities via generator only; `reactive-mf.jdl` untouched: `pass` (design constraint Section 6.2).
- PostgreSQL forward-only Liquibase changelog registered in `master.xml`; rollback implications stated: `pass` (Sections 6.2, 6.7).
- Card-data rule respected (no PAN/CVV/secrets): `pass` (Sections 2, 6.1; `mfg/AGENTS.md` D13).
- Auth roles/protected vs public endpoints/ownership explicit: `pass` (Section 6.4; `/api/me/**` permitAll + resource identity auth noted).
- Untrusted input validated; no secrets in repo/fixtures/logs/prompts: `pass` (Sections 6.1, 6.3, 6.7).
- Risk/security flags selected: `pass` (`auth/identity`, `secrets/config/infra`, `database migration`, `module federation/UI`).
- Security-sensitive owner decision noted: `gap` — owner approval required for ADR-0007, KEK provisioning, consent/legal text.
- Module federation shared-import rule and i18n keys in `en`/`ar-ly`: `pass` (Sections 6.6, 8).
- Accessibility/responsive/light-dark and Vitest/Cypress named: `pass` (Slices S4, Section 9).
- Acceptance criteria mapped to deterministic tests/commands: `pass` (Section 8 ACs + Section 9 commands).
- Evals/thresholds changed? `N/A` — none changed.
- Independent review optional/advisory; recommended for this risk-flagged spec: `gap` — owner/independent review pending.
- Environment target stated (Compose local "production"; Kubernetes validate-only): `pass`.
- Boot 4.1 property names/checkout config assumptions: `pass` (feature flag uses existing Spring config; no Boot property renamed in this spec).
- Observability/smoke/rollback listed: `pass` (Sections 6.7, 8).
- **Change-type mini-checklists:** new entity/DB — pass (generator, forward changelog, integration tests named; migration apply owner-gated); auth/security — gap (owner approval/secret provisioning/negative controls planned); UI route/module federation/i18n — pass (route/expose, bilingual keys, RTL/accessibility planned); docs/process — pass (docs-only spec/ADR, owner review pending); API/cross-app contract — pass (single-owner `mfg` `/api/me/**` contract, no cross-app consumers in phase 1).
- **Owner gates / approval record needed:** ADR-0007 acceptance, blocking questions 1–5, KEK/secret provisioning, legal/consent copy, feature-flag enablement, and any later Liquibase apply to a running database (Approve-then-act per approval matrix).

## 12. Rollback and next steps

- **Rollback:** keep `mfg.personalization.vault.enabled=false`; additive schema only; no destructive migration in this spec; deleting user data is user-initiated and irreversible by design. A bad rollout is disabled by flag, not by dropping tables without owner approval.
- **Next owner action:** review this spec and ADR-0007, resolve blocking questions 1–5 with recommended defaults (or corrections), approve/decline ADR-0007, then create task sub-issues for slices S1–S5 with owner-approved scope. No implementation, entity generation, migration apply, key provisioning or feature enablement happens before that approval.
