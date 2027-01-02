# ADR-0007: MFG personal financial data lives in a consent-gated encrypted vault

Status: Proposed
Date: 2027-01-02
Decision owner: Repository owner (solo developer)
Related: [Issue #104](https://github.com/malikhan5049/myportfoliov2/issues/104), [MFG Personalization — Sensitive Financial Data Design](../superpowers/specs/2027-01-02-mfg-personalization-sensitive-financial-data-design.md), [mfg/AGENTS.md](../../mfg/AGENTS.md), [ADR-0004](0004-mfg-calendar-first-timing-engine.md), [ADR-0005](0005-mfg-calendar-planned-occasions.md)

## Context

Issue #104 asks MFG to personalize around sensitive financial and life data: income/salary, cards, bank accounts, memberships, subscriptions, investments, assets, school/university, family members and future plans. MFG today has only lightweight personalization tables keyed by `user_key` (`UserCard`, `Commitment`, `CommitmentItem`, `SavingsEvent`, `BudgetEnvelope`, `PreferenceSignal`, `UsageEvent`) and a strict rule that card secrets (number, expiry, CVV) are never stored (`mfg/AGENTS.md` D13). Storing income, balances, assets, family details and plans introduces high-impact personal data that must not appear in plaintext tables, generated admin CRUD screens, logs, metrics or search parameters. The repository has no existing privacy/encryption spec or ADR, and no KMS/HSM or external account provisioning is available.

## Decision

MFG accepts only manual, user-entered personalization data in a **consent-gated, application-encrypted vault** inside the existing `mfg` service:

- Store sensitive facts in encrypted payloads (`PersonalVaultItem`) using AES-256-GCM with a per-user DEK wrapped by an operator KEK, AAD-bound to `userKey`, item id and group; only minimal opaque ownership/group metadata remains plaintext.
- Require an authenticated non-anonymous subject and explicit per-group consent (`PersonalConsent`); revoking consent or deleting the profile hard-deletes affected items and keys.
- Default to coarse amount bands and allowlisted fields; never store PAN/expiry/CVV, bank account/IBAN/routing numbers, credentials, government IDs or family contact details; no external bank/card aggregation or credential linking.
- Expose only custom `/api/me/**` resources/DTOs to the owner; generated admin REST resources stay `ROLE_ADMIN`-only and never return decrypted payloads.
- Let personalization consume only allowlisted coarse derived signals (e.g. category affinity) with consent, never raw values in search, logs or metrics.
- Build new entities only through the JHipster entity sub-generator with forward-only Liquibase changesets registered in `master.xml`; keep `reactive-mf.jdl` untouched; ship UI in the `mfg` microfrontend with `en` and `ar-ly` i18n.
- Keep the feature behind a default-off flag and treat key provisioning, consent copy and retention as owner-gated operational decisions.

## Consequences

### Positive

- Sensitive financial/life data remains useful for personalization while avoiding a plaintext high-impact PII store.
- One bounded, testable security boundary: ownership, encryption, validation, consent, export and deletion live in one service with deterministic unit/integration tests.
- No new microservice, paid provider or spend; fits repo-native `mfg` generator/Liquibase/React patterns.
- Derived coarse signals limit blast radius of ranking/analytics code and keep raw values out of search and logs.

### Trade-offs and risks

- Key management is operator-owned (KEK in environment/Kubernetes secret; no KMS initially); lost or leaked KEK affects availability/confidentiality and requires a rotation/deletion runbook.
- Encrypted fields cannot be queried or aggregated in SQL; personalization must use derived coarse signals and application-side processing.
- Extra schema and encryption service code increases maintenance vs a plaintext table.
- Hard delete cannot instantly erase existing database backups; backup retention is an owner policy decision.
- Owner approval gates (legal/consent text, key provisioning, blocking questions) delay implementation until resolved.

### Mitigations

- AAD binding and unique nonces prevent ciphertext swap; tamper tests fail closed; versioned keys enable rotation.
- Fixed field allowlists, length caps, forbidden-pattern rejection and "never enter card/account numbers" UI copy reduce accidental secret capture.
- Strict subject normalization plus repository queries by `userKey` and `404` for non-owned items mitigate IDOR; no admin decrypt endpoint; no request-body logging.
- Feature flag off by default, additive forward-only Liquibase changesets and slice-by-slice delivery with targeted tests reduce rollout risk.

## Alternatives considered

- **Extend existing entities (`PreferenceSignal`, `UserCard`, `Commitment`)**: rejected — mixes sensitive PII into generated CRUD screens/DTOs without a consent or encryption boundary.
- **Plaintext server-side profile tables**: rejected — unacceptable breach/log/admin exposure and fails data minimization.
- **Client-only encrypted local vault**: deferred — strongest server privacy but device-bound, loses cross-device personalization and raises client crypto/backup complexity.
- **Separate vault microservice or external provider/KMS**: deferred — new platform/service, operational cost and spend beyond repo-native constraints; revisit with a new ADR if a real deployment target exists.

## Follow-ups

- Owner to resolve blocking questions 1–5 in the spec (precision policy, KEK provisioning, legal/consent copy, retention/backups, anonymous access) and approve this ADR before implementation.
- Define KEK rotation and backup/restore runbook before enabling the feature flag in a deployed environment.
- Draft the TDD implementation plan per slice S1–S5 after owner answers; each slice remains behind the default-off flag until owner sign-off.
- Revisit retention auto-purge, local-only exact values, external bank aggregation, family sharing and KMS integration only through a new spec/ADR.
