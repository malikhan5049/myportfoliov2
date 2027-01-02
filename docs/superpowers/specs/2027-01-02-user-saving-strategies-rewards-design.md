# User saving strategies with upvote-based rewards (design)

- Issue: [#107](https://github.com/malikhan5049/myportfoliov2/issues/107) — "user strategies"
- Date: 2027-01-02
- Status: Draft — spec-only, no implementation
- Scope: design for sharing money-saving strategies and recognizing authors when upvoted, with rewards explicitly deferred to non-monetary points until the app earns money
- Related: [ADR-0007](../../adr/0007-saving-strategies-and-reward-ledger.md) (Proposed), [gateway service catalog design](2026-11-29-gateway-service-catalog-design.md), [gateway app-card restyle design](2026-11-30-gateway-app-card-restyle-design.md)
- Size classification: large

## Intent and why

Issue #107 asks that users be able to share a money-saving strategy and, when it receives upvotes, earn a reward — "later when app is making money". This document turns that idea into a phased, buildable design without implementing features, collecting payment data, or spending money.

The repo already has an app catalog landing page with vote-like affordances, but those are **display-only**: `AppCard` stores aggregate integer counters (`upvotes`, `downvotes`, `commentCount`, `impressions`) that admins edit, while the landing UI keeps per-user deltas in `localStorage` and explicitly sends nothing to the server (`docs/superpowers/specs/2026-11-29-gateway-service-catalog-design.md:11,25-26,55`; `gateway/src/main/webapp/app/modules/landing/engagement.ts`). There is no server-side per-user vote, user-authored strategy entity, moderation queue, or reward ledger anywhere in the repo. This feature therefore needs new persisted state and a deliberate boundary, not an extension of `AppCard`.

## Goals

- G1: Let an authenticated user author, save as draft, publish, and later remove/archive a structured money-saving strategy (title, summary, steps, category, tags, optional estimated monthly savings).
- G2: Let authenticated users browse published strategies, view details, and upvote/un-upvote them with one-vote-per-user integrity enforced server-side.
- G3: Define a deterministic, abuse-resistant reward model that accrues non-monetary points on upvote milestones now, and leaves the door open for a later owner-gated monetary reward/payout phase without collecting payment data in this phase.
- G4: Provide admin moderation (hide/restore) and basic abuse limits, plus privacy-safe read models that never expose voter lists, emails, or internal login identifiers.
- G5: Ship behind a configurable feature flag with light/dark, responsive, RTL (`ar-ly`), and i18n-complete UI, and deterministic tests per slice.

## Non-goals

- No implementation in this design-PR; this is a docs-only deliverable.
- No cash payouts, redemption, gift cards, credits, invoicing, tax reporting, KYC, bank/tax/payment data collection, or external account provisioning now or in slices 1–3. Any payout work needs a separate owner-approved spec/ADR and uses the `payments` service later.
- No downvotes, comments, threaded discussion, follows, direct messaging, or public author profiles in v1.
- No changes to `reactive-mf.jdl`, no app regeneration, and no hand-written substitutes for generated entity layers (`AGENTS.md`).
- No new microservice, Kafka topic, service mesh, external search index, or cloud spend.
- No public anonymous read/write surface in slices 1–3 unless the owner answers open question Q2 differently.

## Verified baseline facts

- `gateway` is the microfrontend shell with PostgreSQL + Liquibase, reactive Spring WebFlux, and OAuth2/OIDC via Keycloak (`AGENTS.md` architecture table; `gateway/AGENTS.md`). It owns the landing catalog and `AppCard`.
- `blog` owns user-authored `Blog`, `Post`, `Tag` in Neo4j with the only existing ownership precedent, `Blog{user(login)} to User with builtInEntity` (`reactive-mf.jdl:75`), but has no Liquibase and uses Neo4j migrations (`blog/AGENTS.md`).
- `store` is MongoDB/`Product`; `orders`/`payments` own PostgreSQL `Order`/`Payment`; `mfg` owns the anonymous identity/`/api/me/**` surface (permitAll proxy entry in `gateway/.../config/SecurityConfiguration.java:143-146`) and its own PostgreSQL/PostGIS domain. None of these has a strategy, vote, moderation-report, or reward entity.
- `AppCard.upvotes` is an aggregate integer editable only via admin-restricted generated CRUD (`gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java:79-88`; `@PreAuthorize("hasAuthority('ROLE_ADMIN')")` per the catalog spec). Landing votes are `localStorage`-only (`engagement.spec.ts` asserts local deltas and no server calls).
- Gateway i18n lives in `gateway/src/main/webapp/i18n/en/` and `ar-ly/`; `en/*.json` namespaces are auto-globbed. Every UI string must use a key in both locales (`AGENTS.md`, `docs/superpowers/specs/2026-11-29-gateway-service-catalog-design.md:40`).
- Gateway `app/routes.tsx` renders the landing page at `index`; explicit service landing routes precede guarded `/<service>/*` splats; unregistered routes hit the catch-all that wraps generated `EntitiesRoutes` in `PrivateRoute` (`USER`). New gateway-owned UI routes must be registered explicitly before the catch-all. No module-federation exposure is needed for gateway-owned UI.
- Entity rule: new entities are generated only with `npx --no-install jhipster entity <Name>` inside the owning app (generator 9.4.0 verified in the catalog spec); Liquibase changesets are date-prefixed, forward-only, registered in `master.xml`, and data changesets have an IT (`gateway/AGENTS.md`).
- Approval matrix: drafting specs/ADRs and opening PRs is autonomous; DB migration apply, merging, labels, and payout/infra provisioning remain owner-gated (`docs/agentic-sdlc/approval-matrix.md`). Risk/security flags selected for this change: `auth/identity`, `database migration`, `module federation/UI`.

## Options and trade-offs

### Where the feature lives

| Option                           | Pros                                                                                                                                                                  | Cons                                                                                                                                | Decision                                                                     |
| -------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| **Gateway module (recommended)** | Existing PostgreSQL/Liquibase, entity sub-generator workflow, OIDC session/`Principal`, gateway shell UI, no new deployable; catalog landing is already gateway-owned | Adds domain code to the shell app; extraction later costs a migration                                                               | Recommended for slices 1–3                                                   |
| `blog` (Neo4j, Post/`Blog.user`) | Existing user-authored content and ownership precedent                                                                                                                | Neo4j migrations, no Liquibase, editorial blog domain not matching strategies; rewards/ledger in graph DB harder to audit           | Rejected for v1; revisit only if strategies become long-form editorial posts |
| New `strategies` microservice    | Cleanest long-term boundary and independent scaling                                                                                                                   | Full new app setup (Gradle, Keycloak client, Consul, compose/K8s, gateway remote, CI) for a zero-traffic idea; cost far above value | Deferred until scale/team boundary justifies it                              |
| `mfg` (`/api/me/**`)             | Owns identity surface and consumer offers                                                                                                                             | Unrelated merchant/offer/calendar domain; strategy content is not a merchant offer                                                  | Rejected                                                                     |

### Vote and reward model

| Option                                                                   | Pros                                                                                                          | Cons                                                                                 | Decision           |
| ------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | ------------------ |
| **Server-side one-vote-per-user + milestone point ledger (recommended)** | Correct counts, idempotent, auditable, bounded ledger rows, no money movement, later payout can read a ledger | Requires new entity + migration + transaction logic                                  | Recommended        |
| Reuse `AppCard` counters / localStorage                                  | No backend work                                                                                               | Not per-user, trivially gamed, not a real reward basis, violates one-vote integrity  | Rejected           |
| Per-upvote points with automatic clawback on unvote                      | Simple mental model                                                                                           | Duplicate/race/flapping votes create ledger churn and abuse surface; harder to audit | Rejected           |
| Real money/credit reward now                                             | Matches "later" literally                                                                                     | Requires payments/KYC/legal/owner spend, violates no-spend constraint                | Rejected; deferred |

## Recommended approach

Own the feature in `gateway/` as an isolated `strategy` domain package (`domain`, `repository`, `service`, `web.rest.strategy`, `web.rest.strategy.dto`) with generated entities and a hand-written user-facing REST/service layer. Keep it behind `app.strategies.enabled` (default `false`; enabled in local/compose after owner review) so the feature can ship dark and roll back by config without dropping tables.

- Generate entities with `npx --no-install jhipster entity <Name>` from `gateway/`: `SavingStrategy`, `StrategyUpvote`, `RewardLedgerEntry`.
- Generated CRUD resources stay admin-only via `@PreAuthorize("hasAuthority('ROLE_ADMIN')")` on mutating methods (same deliberate generated-layer exception precedent as `AppCardResource`), and are not the user API.
- Hand-written user-facing controller/service implements ownership checks, publish flow, upvote toggling, moderation transitions, and reward accrual inside database transactions. No hand-written replacement of generated entity/repository/Liquibase layers.
- UI lives in the gateway shell under explicit `/strategies` routes before the catch-all; no new remote, no module-federation config change, no shared-map change.
- After slice 1 proves authoring and slice 2 proves voting, slice 3 records points in an append-only ledger. Cash payout/redemption remains out of scope and owner-gated.

## Data model (sketch — generated in `gateway/`)

### `SavingStrategy`

| Field                     | Type                                      | Notes                                                                                                           |
| ------------------------- | ----------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `id`                      | Long, generated                           | Primary key                                                                                                     |
| `title`                   | String, required, max 140                 | Plain text, validated/trimmed                                                                                   |
| `summary`                 | String, required, max 280                 | One-paragraph summary                                                                                           |
| `steps`                   | TextBlob, required, max 5000              | Plain text / newline-separated steps; render escaped, never raw HTML                                            |
| `category`                | String, required, max 40                  | Fixed vocabulary `GROCERIES`, `TRANSPORT`, `BILLS`, `SUBSCRIPTIONS`, `DEBT`, `SAVING`, `OTHER`; labels via i18n |
| `tags`                    | String, optional, max 280                 | Comma-separated tags, normalized/lowercased by service                                                          |
| `estimatedMonthlySavings` | BigDecimal(12,2), optional                | Author estimate only; must be `> 0` when present                                                                |
| `currency`                | String(3), optional                       | ISO-4217 code; required iff `estimatedMonthlySavings` is present                                                |
| `status`                  | String, required, max 16, default `DRAFT` | `DRAFT`, `PUBLISHED`, `HIDDEN`, `ARCHIVED`                                                                      |
| `authorLogin`             | String, required, max 254                 | Server-derived authenticated login; immutable; never returned in public DTOs                                    |
| `authorDisplayName`       | String, optional, max 254                 | Snapshot at publish; no email/roles; anonymized to `Deleted user` on account removal                            |
| `upvoteCount`             | Integer, required, default 0              | Denormalized net count; reconciled from `StrategyUpvote` in same transaction                                    |
| `publishedDate`           | Instant, optional                         | Set on publish                                                                                                  |
| `createdDate`             | Instant, required                         | Server clock                                                                                                    |
| `moderationReason`        | String, optional, max 280                 | Admin-only audit note when hidden/archived                                                                      |

### `StrategyUpvote`

| Field         | Type                                    | Notes                                             |
| ------------- | --------------------------------------- | ------------------------------------------------- |
| `id`          | Long, generated                         | Primary key                                       |
| `strategy`    | ManyToOne -> `SavingStrategy`, required | Foreign key, cascade delete with strategy         |
| `voterLogin`  | String, required, max 254               | Server-derived authenticated login; never exposed |
| `createdDate` | Instant, required                       | Server clock                                      |

Additional Liquibase changeset adds unique constraint `uq_strategy_upvote_strategy_voter (strategy_id, voter_login)`. Deleting the row is an un-upvote; no soft-delete rows.

### `RewardLedgerEntry` (append-only)

| Field            | Type                              | Notes                                                                                 |
| ---------------- | --------------------------------- | ------------------------------------------------------------------------------------- |
| `id`             | Long, generated                   | Primary key                                                                           |
| `authorLogin`    | String, required, max 254         | Reward owner; not exposed publicly                                                    |
| `strategyId`     | Long, required                    | Reference; no cross-service FK                                                        |
| `entryType`      | String, required, max 32          | `UPVOTE_MILESTONE`, `ADMIN_GRANT`, `ADMIN_REVOKE`                                     |
| `milestone`      | Integer, optional                 | Net-upvote threshold for milestone entries                                            |
| `points`         | Integer, required                 | Positive for grants, negative for revocations; **non-monetary points, no cash value** |
| `idempotencyKey` | String, required, max 128, unique | e.g. `strategy:42:upvote-milestone:10`; unique constraint guarantees one grant        |
| `note`           | String, optional, max 280         | Admin audit note                                                                      |
| `createdDate`    | Instant, required                 | Server clock                                                                          |

Balance is `SUM(points)` per `authorLogin`. No currency, payout status, bank/tax fields, or transferable balance exists in v1.

## API sketch

All `/api/**` routes stay authenticated by default; `ROLE_USER` is sufficient unless noted. Errors use the app's `ProblemDetail` shape with stable codes (e.g. `self_vote`, `strategy_not_published`, `not_strategy_owner`, `strategy_invalid_state`, `strategy_limit`).

| Method & path                                                                                      | Purpose              | Auth / behavior                                                                                                                                                                          |
| -------------------------------------------------------------------------------------------------- | -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/strategies?page=0&size=12&category=&sort=upvotes,desc`                                   | Published feed       | `PUBLISHED` only; paged summary DTO (`id,title,summary,category,tags,estimatedMonthlySavings,currency,authorDisplayName,upvoteCount,publishedDate,upvotedByMe`); no `authorLogin`/voters |
| `GET /api/strategies/{id}`                                                                         | Detail               | Published visible to authenticated users; draft/archived only owner or admin; hidden returns 404 to non-admin                                                                            |
| `POST /api/strategies`                                                                             | Create draft         | Server sets `authorLogin`, `status=DRAFT`, timestamps; 201 with own draft DTO                                                                                                            |
| `PUT /api/strategies/{id}`                                                                         | Edit own draft       | Owner only, `DRAFT` only; 403/409 otherwise                                                                                                                                              |
| `POST /api/strategies/{id}/publish`                                                                | Publish draft        | Owner validates required fields and savings/currency pairing; sets `PUBLISHED`, `publishedDate`, display-name snapshot                                                                   |
| `POST /api/strategies/{id}/archive`                                                                | Archive own strategy | Owner; hides from feed; preserves votes/ledger                                                                                                                                           |
| `POST /api/strategies/{id}/upvotes`                                                                | Idempotent upvote    | Reject self-vote (403 `self_vote`), non-published (409); insert upvote + increment count + evaluate milestones in one transaction; repeat returns current state 200                      |
| `DELETE /api/strategies/{id}/upvotes`                                                              | Idempotent un-upvote | Deletes own row + decrements count; no auto-clawback; repeat returns current state 200                                                                                                   |
| `GET /api/me/strategies`                                                                           | Own strategies       | All statuses for current `authorLogin`, including counts                                                                                                                                 |
| `GET /api/me/rewards`                                                                              | Own reward summary   | `{ pointsBalance, entries[] }` (slice 3)                                                                                                                                                 |
| `POST /api/admin/strategies/{id}/hide` / `restore`                                                 | Moderation           | `ROLE_ADMIN`; `PUBLISHED <-> HIDDEN`, optional reason; restore only to `PUBLISHED`                                                                                                       |
| `POST /api/admin/reward-entries`                                                                   | Manual grant/revoke  | `ROLE_ADMIN`; requires `idempotencyKey` and `note` (slice 3)                                                                                                                             |
| Generated `/api/saving-strategies/**`, `/api/strategy-upvotes/**`, `/api/reward-ledger-entries/**` | Admin CRUD fallback  | Mutations `ROLE_ADMIN`; never used by user UI                                                                                                                                            |

Reward milestone defaults (configurable via `app.strategies.reward.milestones=1:10,5:25,10:50,25:100,50:250`): net upvotes `1 -> 10`, `5 -> 25`, `10 -> 50`, `25 -> 100`, `50 -> 250` points, max 435 points per strategy. A crossing check reads the post-mutation `upvoteCount` and inserts missing milestone rows with unique idempotency keys; duplicate-key means already granted. Thresholds are evaluated in the same transaction as the vote insert/delete so concurrent upvotes cannot double-grant. Unvoting below a threshold does not revoke points automatically; fraud/admin reversals use `ADMIN_REVOKE` entries.

## UI direction (advisory — `frontend-design` hook)

> Unattended assumption (owner to confirm): visual direction below is a proposal, not an approved design system.

- **Concept:** "annotated savings ledger" — a calm, practical field-notes surface where strategies read like structured ledger entries rather than a generic gallery of rounded SaaS cards. The memorable element is the tabular savings figure and upvote "stamp"; everything else stays quiet.
- **Palette tokens (light, with dark token pair):** `--strat-paper: #F2F5F1` (`#141A17` dark), `--strat-raised: #FFFFFF` (`#1D2621`), `--strat-ink: #17231E` (`#E7EEE9`), `--strat-forest: #1E6B4D` (`#5DBB8A`), `--strat-coin: #B7791F` (`#D9A441`), `--strat-rule: #C9D3CC` (`#34443A`). All have `var(--bs-…)` / literal fallbacks per the plan-page spec.
- **Typography roles:** one humanist sans stack for headings/body (system UI stack, no external font fetch); display headings tight-tracked 600 weight; body 16px/1.55 with max ~72ch; numeric savings and points use `font-variant-numeric: tabular-nums`. No all-caps eyebrows, no italicized accent word, no monospace-for-decoration.
- **Layout:** max-width ~1120px left-aligned feed. Strategy card is a horizontal ledger row: left 4px category tab, main column (title, summary, tags), right column (savings figure + currency, upvote stamp button with count). Detail page is two columns: numbered steps (genuine sequence) in main column; sticky "Savings snapshot" receipt panel with estimate, disclaimer, author display name, and upvote action. Mobile collapses to one column with the upvote action sticky at the bottom of the detail header.
- **States and accessibility:** explicit empty ("No strategies yet" + create CTA), loading skeleton rows, form validation inline, error with retry, signed-out redirect via existing flow, hidden/404 state; keyboard focus visible, upvote button uses `aria-pressed`, touch targets ≥44px, reduced-motion respected, light/dark verified, RTL (`ar-ly`) mirrored layout. Every string lives in `strategies.*` i18n keys in both `en` and `ar-ly`.

## Privacy, security, abuse, and cost

- **Identity:** server derives `authorLogin`/`voterLogin` from the authenticated OIDC principal; client-supplied author/voter fields are ignored. Public DTOs expose only `authorDisplayName` and aggregate counts — never logins, emails, voter lists, or per-voter history.
- **Vote integrity:** authenticated `ROLE_USER` only; DB unique constraint `(strategy_id, voter_login)`; self-vote rejected; publish required before voting; transactions keep `upvoteCount`, vote rows, and milestone ledger entries consistent; duplicate requests idempotent.
- **Abuse limits (baseline, no new infra):** configurable in-memory per-login caps (default: 5 strategy creates/day, 60 votes/hour, 20 publishes/day) returning 429 `strategy_limit`; single-instance compose is adequate initially — note in implementation that multi-instance scaling later needs a shared store. Admin hide/restore and reward revoke provide human control; keyword/length validation plus escaped plain-text rendering reduce spam/XSS.
- **Moderation:** user reports/auto-filtering are deferred; slice 2 stores hidden reason and audits admin actions. No content is publicly visible until published and not hidden.
- **Privacy/lifecycle:** on account deletion request, anonymize `authorDisplayName` to `Deleted user` and delete the user's upvotes; published strategies remain unless the author removes them (owner confirm in Q9). No payment/bank/tax data is collected or stored at any slice.
- **Financial-claims safety:** savings amounts are author estimates with a localized "estimate, not financial advice" disclaimer; no guaranteed-return language enforced by validation.
- **Cost:** no new service, database, queue, external API, or paid infrastructure; ledger writes are capped by milestone count (max 5 per strategy) so growth is bounded and linear. Feature flag allows disabling endpoints/route without deleting data.
- **Observability:** Micrometer counters (`gateway.strategy.created{published}`, `gateway.strategy.upvote`, `gateway.strategy.reward.granted`, `gateway.strategy.moderation.hidden`) and structured logs keyed by strategy id (never voter login in logs); admin audit fields on ledger/moderation.
- **Rollback:** forward-only Liquibase; disable `app.strategies.enabled` to hide route/API. No destructive migration needed to disable; dropping tables is never automatic.

## Phased implementation plan

Each slice is independently shippable behind `app.strategies.enabled`, follows TDD via `writing-plans`, and keeps `reactive-mf.jdl` and other apps untouched. Integration tests use Testcontainers (Docker optional locally per repo policy; run when touching migrations/repository/auth wiring).

### Slice 1 — Small: authoring, publishing, feed

**Scope / files (proposed):**

- Generate `SavingStrategy` via `npm exec`/`npx --no-install jhipster entity SavingStrategy` in `gateway/`; accept generated domain/repository/changelog/spec; register changelog in `master.xml` (generator does).
- Add hand-written `gateway/src/main/java/.../service/strategy/StrategyService.java`, DTOs, `web/rest/strategy/StrategyResource.java` (user API), `StrategyExceptionHandler`; lock generated `SavingStrategyResource` mutations to `ROLE_ADMIN`; add `app.strategies.enabled` config guard.
- Gateway UI: `gateway/src/main/webapp/app/modules/strategies/` (`strategy-feed.tsx`, `strategy-card.tsx`, `strategy-detail.tsx`, `strategy-editor.tsx`, `my-strategies.tsx`, `strategies.scss`), routes in `app/routes.tsx` before catch-all inside `PrivateRoute USER`, shell menu entry, icon registrations, and `i18n/en/strategies.json` + `i18n/ar-ly/strategies.json`.
- Tests: `StrategyServiceTest` (validation, ownership, publish transitions), `StrategyResourceIT` (create/edit/publish/visibility/403 negative controls, Testcontainers), Vitest specs for feed/detail/editor/routes/i18n, `microfrontend-wiring.spec.ts` remains green.

**Acceptance criteria:**

- [ ] Authenticated user can create a draft, edit only their own draft, publish it, and see it in the paginated published feed and detail page; another user gets 403 on edit/publish and cannot see drafts.
- [ ] `authorLogin` comes from the server principal; response DTOs omit login/email; generated admin CRUD mutations require `ROLE_ADMIN`.
- [ ] All new strings exist in both `en` and `ar-ly`; no hardcoded UI strings; light/dark and mobile layouts usable.
- [ ] With `app.strategies.enabled=false`, `/strategies` and `/api/strategies/**` are unavailable and existing landing/catalog routes are unchanged.
- [ ] `npm run backend:unit:test --workspace gateway`, `npm run webapp:test --workspace gateway`, `npm run build --workspace gateway`, and targeted `StrategyResourceIT` pass.

### Slice 2 — Medium: server-side upvotes and moderation

**Scope / files (proposed):**

- Generate `StrategyUpvote` entity (ManyToOne to `SavingStrategy`, `voterLogin`, `createdDate`); add a new Liquibase changeset (new date-prefixed file, committed in `master.xml`) for unique constraint `(strategy_id, voter_login)` and supporting indexes (`strategy_id`, `author_login, status`).
- Hand-written `StrategyUpvoteService` (transactional toggle, self-vote/state checks, atomic counter update, per-user rate limiter `StrategyRateLimiter`), endpoints `POST/DELETE /api/strategies/{id}/upvotes`, `GET /api/strategies` sorting/filtering and `upvotedByMe` batch lookup; admin `hide`/`restore` endpoints + audit note; generated `StrategyUpvoteResource` admin-only.
- UI: upvote stamp control on card/detail with server-confirmed state and pending/error handling, upvote sort control, moderation actions exposed via admin-only surface; tests for duplicate click, toggle/unvote, self-vote, hidden strategy 404, concurrency.

**Acceptance criteria:**

- [ ] One user can hold at most one upvote per strategy; duplicate POST is idempotent and returns the same count; DELETE is idempotent; self-vote returns 403 `self_vote`; voting on draft/hidden/archived returns 409/404.
- [ ] Concurrent upvotes from distinct users never lose or double-count (`upvoteCount` equals `COUNT(StrategyUpvote)` after parallel IT); unvote decrements exactly once.
- [ ] Admin can hide and restore a strategy; hidden strategies disappear from feed/detail for non-admins while votes persist; admin action records reason and is audited.
- [ ] Rate limits return 429 `strategy_limit` without partial writes; UI shows localized error and preserves prior state.
- [ ] Targeted backend unit/IT (including migration IT), `npm run webapp:test --workspace gateway`, and `gateway` build pass.

### Slice 3 — Large: non-monetary reward ledger

**Scope / files (proposed):**

- Generate `RewardLedgerEntry` entity; add Liquibase unique constraint on `idempotency_key` and index `(author_login, created_date)`; add `app.strategies.reward.milestones` config (defaults in spec) and feature flag sub-toggle if needed.
- Hand-written `RewardService` invoked inside the upvote transaction: evaluate crossed thresholds, insert ledger rows with deterministic idempotency keys in the same transaction; `GET /api/me/rewards`; admin grant/revoke endpoint with mandatory idempotency key/note; metrics counters. No payout, redemption, currency, or payment fields.
- UI: "Rewards" summary page/section showing points balance and per-strategy milestone entries, plus a small non-monetary points display on "My strategies"; all strings localized; disclaimer that points have no cash value.
- Tests: milestone crossing (1/5/10/25/50), below-threshold no grant, unvote below threshold no clawback, duplicate/concurrent upvote single grant, admin revoke append, idempotency-key collision, account-anonymization behavior; Vitest reward/milestone display specs.

**Acceptance criteria:**

- [ ] Crossing each configured milestone grants points exactly once per `(strategy, milestone)` with an append-only ledger row; concurrent requests cannot double-grant; a strategy grants at most the 5 configured milestones (435 default points).
- [ ] `GET /api/me/rewards` returns accurate balance/entries for the caller only; no endpoint exposes another user's ledger; no payment/bank/tax fields or endpoints exist.
- [ ] Admin can append a grant/revoke with idempotency key and note; duplicate key is rejected/handled idempotently; no auto-clawback on unvote.
- [ ] All UI strings localized (`en`/`ar-ly`), test suite for slice passes, and `npm run prettier:check` is clean for changed files.
- [ ] Owner review confirms reward wording is non-monetary and no payout path is enabled.

### Later — owner-gated, not in this spec

- Cash/credit redemption via `payments` requires a separate spec/ADR covering funding, KYC/tax, fraud review, and legal terms; no work should start without owner approval and spend authorization.
- Extraction to a standalone `strategies` microservice only if traffic/team boundaries demand it; comments, downvotes, user reports, public anonymous browsing, badges, and landing widgets are separate follow-ups.

## Testing and verification plan (for future implementation)

- Targeted unit tests: `npm run backend:unit:test --workspace gateway` (new strategy service/controller unit specs).
- Integration tests (Docker/Testcontainers; run when touching migrations/repository/auth wiring): `npm run backend:integration:test --workspace gateway -- --tests '*Strategy*IT'` or app equivalent.
- Frontend: `npm run webapp:test --workspace gateway` (Vitest specs for strategies UI/routes); `npm run build --workspace gateway`.
- Formatting: `npm run prettier:check` (or targeted Prettier on changed files).
- CI finish verifier: `.github/workflows/ci.yml` runs targeted backend/webapp tests and build for `gateway`; no whole-app suite is required locally per `AGENTS.md` verification-ownership rules.
- Design-review checklist self-review: spec/ADR paths and issue link are present; boundaries, data/migration/rollback, auth/privacy, UI/i18n, and test mapping are covered; remaining owner decisions are listed below. No owner sign-off is fabricated by an agent.

## Open questions for owner (numbered, with recommended default)

1. **Owning app/boundary:** Should strategies live in `gateway` now (recommended default: yes, isolated `strategy` package, extractable later), or should this start as a new microservice / `blog` extension?
2. **Read visibility:** Should published strategies be readable only by signed-in users in the first release (recommended default: signed-in only, matching the current gateway catalog), or public anonymous read?
3. **Reward form:** Confirm rewards are non-monetary points only with no cash value or redemption in this spec (recommended default: yes; actual payouts deferred to a separate `payments`-backed owner-approved spec)?
4. **Reward trigger/schedule:** Use milestones on net upvotes `1/5/10/25/50 -> 10/25/50/100/250` points with no auto-clawback (recommended default: yes), or per-upvote points, or different thresholds/values?
5. **Vote scope:** Upvote-only with un-upvote toggle, no self-votes, no downvotes/comments (recommended default: yes), or include downvotes/comments later?
6. **Eligibility and limits:** Any authenticated `ROLE_USER` can publish, with default limits of 5 creates/day and 60 votes/hour plus admin moderation (recommended default: yes), or require account age/verification or lower/higher caps?
7. **Moderation:** Admin hide/restore with audit note only for v1 (recommended default: yes), or also user reporting/auto-filtering in slice 2?
8. **Estimated savings field:** Keep optional `estimatedMonthlySavings` + ISO currency with "estimate, not financial advice" disclaimer (recommended default: yes), or omit savings amounts entirely in v1?
9. **Content rights/retention:** Author retains their text and grants the platform a display license; on account deletion anonymize display name to "Deleted user" and retain published strategies unless author deletes them (recommended default: yes) — please confirm terms wording.
10. **Points visibility:** Show reward points balance only to the owner on `/api/me/rewards` and "My strategies" in v1 (recommended default: yes), or also show public author points/badges?
11. **Feature flag default:** Ship all slices disabled by default (`app.strategies.enabled=false`) and enable via config after review (recommended default: yes), or enabled by default in local compose?
12. **UI direction:** Accept the "annotated savings ledger" palette/layout proposal in this spec (recommended default: accept as starting point; details can evolve during implementation), or request a different visual direction?

## Unattended assumptions (owner to confirm)

- **A1:** The issue's "later when app is making money" means reward _design_ can be specified now but no payout, spend, KYC, or payment-data collection occurs in this PR or the first implementation slices.
- **A2:** Gateway is the correct first owner because it already holds the authenticated landing shell and the only user-facing SQL/Liquibase catalog; this is an assumption until Q1 is answered.
- **A3:** No DoR sign-off or `ready-for-agents` label was present on #107; those are optional/advisory and not treated as blockers for drafting this design.
- **A4:** This spec-only PR intentionally does not modify application code, migrations, tests, skills, `AGENTS.md`, router config, or labels; only docs change.
