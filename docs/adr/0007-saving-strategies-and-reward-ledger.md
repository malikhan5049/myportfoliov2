# ADR-0007: Saving strategies live in gateway with a server-side upvote and non-monetary milestone ledger

Status: Proposed
Date: 2027-01-02
Decision owner: Repository owner (solo developer)
Related: [#107](https://github.com/malikhan5049/myportfoliov2/issues/107), [user saving strategies design](../superpowers/specs/2027-01-02-user-saving-strategies-rewards-design.md)

## Context

Issue #107 proposes letting users share money-saving strategies and rewarding them upon upvotes, "later when app is making money". The repo currently has only local/optimistic vote UI over aggregate `AppCard` integers in `gateway` (`docs/superpowers/specs/2026-11-29-gateway-service-catalog-design.md:11,25-26,55`); there is no persisted per-user vote, user-authored strategy domain, moderation workflow, or reward ledger. New user-generated content and rewards cross three risk areas: `auth/identity`, `database migration`, and `module federation/UI`. The decision needs to choose an owning app, vote integrity model, and reward form that does not require money movement now, while allowing a later owner-gated payout phase.

## Decision

1. **Own the feature in `gateway/`** as an isolated `strategy` domain package over new PostgreSQL entities (`SavingStrategy`, `StrategyUpvote`, `RewardLedgerEntry`) generated strictly with the JHipster entity sub-generator. Generated CRUD resources stay admin-only; user-facing endpoints are hand-written over those entities and remain behind `app.strategies.enabled` (default `false`).
2. **Enforce server-side one-vote-per-user upvotes** with a unique `(strategy_id, voter_login)` constraint, server-derived identity, no self-votes, idempotent toggle endpoints, and atomic denormalized `upvoteCount` updates in the same transaction as vote and reward writes. No downvotes or comments in v1.
3. **Rewards accrue as non-monetary, append-only milestone points** in `RewardLedgerEntry` with unique `idempotency_key` and default thresholds `1/5/10/25/50 -> 10/25/50/100/250` points (max 435 per strategy). No cash value, redemption, payment, bank, tax, or KYC data exists in this phase; any payout is a separate owner-approved spec/ADR using `payments` later.
4. **UI stays in the gateway shell** under explicit `/strategies` routes before the catch-all, with i18n in `en` and `ar-ly` and no module-federation remote or shared-map change. Admin moderation provides hide/restore with audit notes.

## Consequences

### Positive

- Uses existing gateway PostgreSQL/Liquibase, OIDC session, entity generator workflow, and shell UI; no new service, infrastructure, or spend.
- Server-side uniqueness, transactions, and idempotency keys make upvotes and milestone grants correct under retries and concurrency.
- Append-only ledger is auditable, bounded (5 rows per strategy by default), and ready to feed a future payout design without schema rewrites.
- Feature flag allows dark launch and rollback without destructive migrations.

### Trade-offs and risks

- Adds domain code to the gateway shell rather than a dedicated service; extraction later would require moving tables and APIs.
- In-memory baseline rate limits are per-instance and need a shared store if the gateway scales horizontally.
- Vote/reward abuse (sockpuppets, vote rings) cannot be eliminated by constraints alone; admin review and caps are required.
- Milestone points may accrue before a payout program is funded, creating an accounting/expectation risk if users assume cash value.
- Localization and RTL add UI surface for every new screen.

### Mitigations

- Keep the `strategy` package isolated with explicit service boundaries and no dependency on landing code, so extraction is mechanical if needed.
- Validate reward state is non-monetary in UI copy and API (no currency/payout fields); document payout deferral clearly and cap per-strategy grants.
- Add admin hide/restore and append-only `ADMIN_REVOKE` ledger entries for fraud corrections; add rate limits and audit fields.
- Test concurrency, idempotency, negative ownership cases, migrations, and both locales; require owner review before enabling flag or any payout work.

## Alternatives considered

- **Extend `blog` (Neo4j) or add a `strategies` microservice.** Rejected for v1: blog lacks Liquibase and is an editorial domain; a new service adds deployment, identity-client, federation, and CI cost far above current value. Revisit if strategies become a separate product boundary.
- **Reuse `AppCard` / localStorage votes.** Rejected: not per-user, trivially gamed, no reward audit trail.
- **Per-upvote points with automatic clawback.** Rejected: flapping votes create ledger churn and race complexity.
- **Cash/credit rewards now.** Rejected: requires spend, payment/KYC/legal handling, and owner approval; explicitly deferred.

## Follow-ups

- Owner answers the open questions in the spec (owning app, visibility, reward schedule, moderation, retention, flag default).
- After slice 1–3, evaluate a separate owner-approved spec for any payout/redemption via `payments` (funding, legal/tax, KYC, fraud review).
- Review rate-limiter storage if gateway runs multiple replicas; consider user reporting and public badges as later separate slices.
