# Identity and Ledger Implementation Plan (Plan 3b)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver anonymous-first identity with cookie-bound anon keys and idempotent merge, plus the plan→confirm→savings ledger loop, monthly budget envelopes, aggregate social proof and bounded redemption credits.

**Architecture:** A new `mfg.identity` layer issues opaque anon keys hashed into an `anonymous_key` table with an HttpOnly `mfg_anon` cookie, and resolves `userKey` as JWT `sub` when signed in or `anon:<token>` from an active cookie. User-owned product APIs live under `/api/me/**` and use raw R2DBC SQL over the existing generated tables; `/api/identity/merge` re-keys anon rows transactionally via a conditional tombstone update. Frontend adds an injected `plan` Redux module, a `/mfg/plan` remote page and a Plan action on offer detail; the ledger response carries derived bounded credits until Plan 5 metering arrives.

**Tech Stack:** Spring WebFlux, R2DBC, PostgreSQL/PostGIS, Liquibase, JUnit/Testcontainers/WebTestClient, React, Redux Toolkit, Vitest, Cypress.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` lines 216–234 (D6), 295–306 (D10), 427 (slice row), 515–525 (Testing).

## Global Constraints

- Anonymous-first: `userKey` is the JWT `sub` claim for signed-in users and `anon:<token>` for anonymous users; never `preferred_username` and never a FK to the generator's `User` entity.
- `SavingsEvent` exists only under a signed-in `sub`; confirmation requires login; merge never touches `savings_event`.
- An anonymous visitor may write only rows merge re-keys: `commitment`, `commitment_item` (through its commitment), `budget_envelope` (merge only), `user_card`, `preference_signal`, `usage_event`. No envelope amount is accepted on the anonymous surface or in query strings.
- Generated entity endpoints stay `ROLE_ADMIN` only; the public GET allowlist and anonymous writes are enumerated in `SecurityConfiguration` and pinned by `ApiAccessControlMatrixIT`.
- No card secrets, ever (D13). No hardcoded UI strings: every new string has `en` and `ar-ly` keys.
- New schema goes through a date-prefixed Liquibase changelog registered in `master.xml`; timestamps are naive UTC (`now() AT TIME ZONE 'UTC'`).
- Do not edit generated entity/resource/DTO layers except where this plan names a test or test-data file; do not update the archived timeline (`docs/superpowers/archive/mfg-timeline.md`).
- Run backend commands from the repo root with `--workspace mfg`; integration tests need Docker/Testcontainers.

## Review Focus

- Forged, expired or tombstoned `mfg_anon` cookie on any write must return 401 and create no row under an attacker-chosen `userKey`.
- Repeated or concurrent confirmation of one item must produce exactly one `SavingsEvent` and return the same result even with a different body.
- Merge with a cookie belonging to another signed-in user must remain idempotent, never leak the other user's state, and never re-key rows for a tombstoned key.
- Social proof below the k threshold (including exactly k−1) must not reveal the exact count, and the 7-day window must be naive UTC.
- Anonymous envelope POST/query attempts must be rejected without persisting or echoing an amount; anonymous ledger/confirm must 401.

## Builder calls (decisions made in this plan)

- Cookie: name `mfg_anon`, `HttpOnly`, `SameSite=Lax`, `Path=/`, Max-Age 30 days, `Secure` controlled by `mfg.identity.anon-cookie-secure` (default `false` for local HTTP; set true behind TLS). Token is 32 random bytes base64url (256-bit).
- `anonymous_key` stores only the SHA-256 hash of the token (`key_hash`); rows hold `user_key = anon:<token>`.
- Social proof window is 7 days, counts distinct signed-in `user_key` rows in `savings_event` (any grade); k = 10 (configurable `mfg.identity.social-proof-threshold`). `demoData` is true when `offer.source_tier = 'SEED'`.
- Confirmation accepts the actual saved `amount` for `USED`; grade is `SELF_REPORTED` until an affiliate postback upgrades it. `NOT_USED`/`LAPSED` create no event.
- Credits are derived on read from this month's confirmation events: counting confirmations = verified count + min(self-reported count, 2); credits = 5 × counting `map_session` capped at 240 and 2 × counting `route_search` capped at 40. No metering/entitlement consumption in this plan (Plan 5).
- Envelope creation/listing requires sign-in (D6: envelope amount never on the anonymous surface); merge still re-keys any anonymous envelope rows and applies server-wins conflict semantics.
- Commitment status on create is `ACTIVE`; `planned_amount` is optional, and PlanPage prefills the confirm amount from it.

---

### Task 1: Schema hardening and anonymous-key persistence

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261222090000_identity_ledger_hardening.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/IdentityRepository.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/IdentityRepositoryIT.java`

**Interfaces:**

- Consumes: `IntegrationTest`, `TestDataCleaner.purgeAll()`, R2DBC `DatabaseClient`.
- Produces:
  - Table `anonymous_key(id, key_hash varchar(64) NOT NULL UNIQUE, status varchar(32) NOT NULL, merged_to_user_key varchar(255), created_at timestamp NOT NULL, tombstoned_at timestamp, last_seen_at timestamp NOT NULL)`.
  - `usage_event.user_key varchar(255)` nullable column.
  - Indexes: `ix_commitment__user_key`, `ix_budget_envelope__user_key`, `ix_user_card__user_key`, `ix_preference_signal__user_key`, `ix_usage_event__user_key`, `ix_commitment_item__commitment_id`, `ix_savings_event__user_key_occurred_at`; unique `ux_savings_event__commitment_item_id`.
  - `IdentityRepository` methods:
    - `Mono<Void> insert(String keyHash, Instant now)`
    - `Mono<AnonymousKeyState> findByHash(String keyHash)` where `record AnonymousKeyState(String keyHash, String status, String mergedToUserKey, Instant tombstonedAt)`
    - `Mono<Boolean> tombstoneIfActive(String keyHash, String subject, Instant now)`
    - `Mono<Void> touch(String keyHash, Instant now)`

- [x] **Step 1: Write the failing schema/repository test**

In `IdentityRepositoryIT` (`@IntegrationTest`), purge in `@BeforeEach`/`@AfterEach`, then assert: inserting an `anonymous_key` row and reading it returns status `ACTIVE`; a second insert with the same `key_hash` fails; `tombstoneIfActive` returns true once and false the second time; `usage_event` accepts a row with `user_key = 'anon:test'`; `information_schema` shows the named indexes and unique constraint.

- [x] **Step 2: Run the test to verify it fails**

Run: `./gradlew.bat integrationTest --tests '*IdentityRepositoryIT*'` from `mfg/` (or `npm run backend:unit:test --workspace mfg` later).
Expected: FAIL because the table/column/repository do not exist.

- [x] **Step 3: Add the Liquibase changelog, register it, and implement `IdentityRepository`**

Create `20261222090000_identity_ledger_hardening.xml` with `createTable`/`addColumn`/`addUniqueConstraint`/`createIndex` changesets and add it before the `jhipster-needle-liquibase-add-incremental-changelog` needle in `master.xml`. Add `"anonymous_key"` as the first entry of `TestDataCleaner.PURGE_ORDER`. Implement `IdentityRepository` with parameterized `DatabaseClient` SQL; do not modify generated entities/DTOs for `usage_event`; add `user_key` only in schema and raw SQL.

- [x] **Step 4: Run the test to verify it passes**

Run the same command. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/resources/config/liquibase mfg/src/test/java/com/okta/developer/mfg/TestDataCleaner.java mfg/src/main/java/com/okta/developer/mfg/repository/IdentityRepository.java mfg/src/test/java/com/okta/developer/mfg/repository/IdentityRepositoryIT.java
git commit -m "feat(mfg): add identity key schema and repository"
```

---

### Task 2: Identity resolution, anonymous cookie issuance and security allowlist

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/security/SecurityUtils.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/config/IdentityProperties.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/identity/IdentityKeys.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/identity/IdentityService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/identity/AnonymousIdentityService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/IdentityResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java`
- Modify: `mfg/src/main/resources/config/application.yml`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/identity/IdentityKeysTest.java`, `mfg/src/test/java/com/okta/developer/mfg/web/rest/IdentityResourceIT.java`

**Interfaces:**

- Consumes: `IdentityRepository`, `SecurityConfiguration.PUBLIC_GET_PATTERNS`, `SecurityConfiguration.isPublicGet`.
- Produces:
  - `SecurityUtils.getCurrentUserSubject()` → `Mono<String>` (JWT `sub` via `JwtAuthenticationToken.getToken().getSubject()` or OIDC `getId()`; empty when anonymous).
  - `IdentityProperties(String anonCookieName, boolean anonCookieSecure, Duration anonCookieMaxAge, int anonKeyBytes, int socialProofThreshold, int socialProofWindowDays)`.
  - `IdentityKeys.generateToken(int bytes)`, `IdentityKeys.hashToken(String token)`, `IdentityKeys.anonUserKey(String token)` (`"anon:" + token`).
  - `IdentityService.resolveUserKey(ServerWebExchange exchange)` → `Mono<String>` (sub first, else active anon cookie, else 401); `IdentityService.requireAuthenticatedSubject()` → `Mono<String>`; `IdentityService.anonymousToken(ServerWebExchange exchange)` → `Optional<String>`.
  - `AnonymousIdentityService.issueOrReuse(ServerWebExchange exchange)` → `Mono<AnonymousKeyResponse>` where `record AnonymousKeyResponse(String userKey)`; sets cookie `mfg_anon` and touches `last_seen_at`.
  - `POST /api/identity/anonymous` returns `AnonymousKeyResponse` and `Set-Cookie`.
  - `SecurityConfiguration`: `POST /api/identity/anonymous` permitAll; `/api/me/**` permitAll at the security layer with identity enforced by `IdentityService` (401); all existing rules unchanged.

- [x] **Step 1: Write failing unit and integration tests**

`IdentityKeysTest`: token is ≥43 URL-safe characters, 1000 generated tokens are unique, hash is 64 lowercase hex and deterministic, `anonUserKey("abc")` is `"anon:abc"`.
`IdentityResourceIT` (`@IntegrationTest`, `@AutoConfigureWebTestClient`):

- `POST /api/identity/anonymous` without a cookie returns 200 with `userKey` starting `anon:`, `Set-Cookie` containing `mfg_anon=`, `HttpOnly`, `SameSite=Lax`, `Path=/`; DB has one active row and does not contain the raw token (only its hash).
- Repeating the call with that cookie returns the same `userKey` and creates no second row; a forged cookie creates a new key.
- `IdentityService.resolveUserKey` with a mocked JWT whose `sub` is `sub-1` returns `sub-1` even when a valid anon cookie exists; with only an active cookie returns `anon:<token>`; with no identity fails 401; a tombstoned cookie fails 401.
  Update `ApiAccessControlMatrixIT`: add `IdentityResource` to `CUSTOM_RESOURCES`; assert anonymous POST `/api/identity/anonymous` is not 401/403, anonymous POST `/api/identity/merge` is 401, and an anonymous `GET /api/me/ledger` is 401 (controller returns it in Task 6).

- [x] **Step 2: Run tests to verify they fail**

Run the targeted `IdentityKeysTest` (`./gradlew.bat test --tests '*IdentityKeysTest*'`) and `IdentityResourceIT` (`./gradlew.bat integrationTest --tests '*IdentityResourceIT*'`) from `mfg/`. Expected: FAIL (missing classes/routes/allowlist).

- [x] **Step 3: Implement identity pieces**

Add `getCurrentUserSubject()` to `SecurityUtils` without changing `getCurrentUserLogin()`. Register properties with defaults in `application.yml`:

```yaml
mfg:
  identity:
    anon-cookie-name: mfg_anon
    anon-cookie-secure: false
    anon-cookie-max-age: 30d
    anon-key-bytes: 32
    social-proof-threshold: 10
    social-proof-window-days: 7
```

Implement token generation with `SecureRandom` + `Base64.getUrlEncoder().withoutPadding()`, cookie writing with `ResponseCookie`, and `IdentityService` active-key validation. When `POST /api/identity/anonymous` receives a valid active cookie, return it unchanged; otherwise issue and persist a new key. Add the security matchers and the `SocialProofResource` pattern in Task 7.

- [x] **Step 4: Run tests to verify they pass**

Run targeted tests and `ApiAccessControlMatrixIT`. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/security mfg/src/main/java/com/okta/developer/mfg/config mfg/src/main/java/com/okta/developer/mfg/service/identity mfg/src/main/java/com/okta/developer/mfg/web/rest/IdentityResource.java mfg/src/main/resources/config/application.yml mfg/src/test/java/com/okta/developer/mfg/service/identity mfg/src/test/java/com/okta/developer/mfg/web/rest/IdentityResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java
git commit -m "feat(mfg): issue anonymous identity keys and resolve user keys"
```

---

### Task 3: Merge endpoint, transactional re-keying and merge matrix

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/MergeRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/identity/MergeService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/identity/MergeResponse.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/web/rest/IdentityResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/IdentityMergeIT.java`

**Interfaces:**

- Consumes: `IdentityRepository`, `IdentityKeys`, `IdentityService.requireAuthenticatedSubject()`, `AnonymousIdentityService` cookie name.
- Produces:
  - `MergeResponse(String status, String userKey, boolean merged)` with statuses `MERGED`, `ALREADY_MERGED`, `NO_ANONYMOUS_KEY`.
  - `MergeRepository`: `rekeyCommitments`, `rekeyBudgetEnvelopes`, `rekeyUserCards`, `rekeyPreferenceSignals`, `rekeyUsageEvents`, each `(String fromUserKey, String toUserKey) → Mono<Long>`; no `savings_event` method.
  - `MergeService.merge(String subject, String anonToken)` → `Mono<MergeResponse>`.
  - `POST /api/identity/merge` (authenticated) reads anon token only from the `mfg_anon` cookie, ignores any request body (accept an optional `Mono<Map<String, Object>>` body only to drain/ignore it), returns `MergeResponse`.

- [x] **Step 1: Write the failing merge matrix test**

`IdentityMergeIT` (`@IntegrationTest`) with `mockJwt().jwt(jwt -> jwt.subject("sub-a")).authorities(USER)` and helpers to seed rows via `DatabaseClient`:

1. `merges_all_anonymous_rows_and_tombstones_the_key` — seed anon commitment with two items, envelope, card, preference, usage event; POST merge with anon cookie → `MERGED`, all five tables carry `sub-a`, items resolve through the commitment join, `savings_event` unchanged, identity row `TOMBSTONED` with `merged_to_user_key = sub-a`.
2. `second_device_merges_a_separate_key_to_the_same_subject` — keys A and B both re-key to `sub-a`.
3. `replay_after_tombstone_returns_state_and_rekeys_nothing` — insert a new row under the tombstoned `anon:` key after merge; second POST (including from a different subject) returns `ALREADY_MERGED` with the caller's `userKey`, re-keys nothing, and leaves the row under the anon key.
4. `conflicting_envelope_keeps_server_row_and_sums_nothing` — server envelope 500 and anon envelope 200 same category/period; after merge both rows belong to `sub-a`, both amounts and ids unchanged, `period_end` unchanged.
5. `concurrent_merges_have_one_winner` — two concurrent merge requests for the same cookie/subject; exactly one returns `MERGED`, one `ALREADY_MERGED`; rows are re-keyed once.
6. `ignores_body_anon_key_and_only_uses_cookie` — row under cookie key A re-keyed; body `{"anonKey":"<key B>"}` row under key B stays anon.
7. `no_cookie_returns_no_anonymous_key` — returns `NO_ANONYMOUS_KEY`, nothing re-keyed.
8. `anonymous_merge_is_unauthorized` — POST without JWT returns 401.

- [x] **Step 2: Run the test to verify it fails**

Run targeted `IdentityMergeIT`. Expected: FAIL (route/service missing).

- [x] **Step 3: Implement merge transactionally**

In `MergeService`, inject `TransactionalOperator` and `IdentityRepository`/`MergeRepository`. Resolve subject with `requireAuthenticatedSubject`; read token from cookie; return `NO_ANONYMOUS_KEY` if absent/unknown; inside `transactionalOperator.transactional(...)` call `tombstoneIfActive(keyHash, subject, now)`. If false, read `findByHash`: tombstoned → `ALREADY_MERGED`, absent → `NO_ANONYMOUS_KEY`. If true, run the five `rekey*` updates from `IdentityKeys.anonUserKey(token)` to `subject` and return `MERGED`. Re-keying `commitment` is sufficient for `commitment_item` (join by `commitment_id`). Never call any savings update.

- [x] **Step 4: Run the test to verify it passes**

Run targeted `IdentityMergeIT`. Expected: all 8 cases PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/MergeRepository.java mfg/src/main/java/com/okta/developer/mfg/service/identity mfg/src/main/java/com/okta/developer/mfg/web/rest/IdentityResource.java mfg/src/test/java/com/okta/developer/mfg/web/rest/IdentityMergeIT.java
git commit -m "feat(mfg): merge anonymous identity into signed-in subject"
```

---

### Task 4: Anonymous/owned profile APIs — cards, preferences, envelopes

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/MeProfileRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/me/MeProfileService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCardResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MePreferenceResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeEnvelopeResource.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeProfileResourceIT.java`

**Interfaces:**

- Consumes: `IdentityService.resolveUserKey`, `IdentityService.requireAuthenticatedSubject`.
- Produces:
  - `GET /api/me/cards` → `Flux<UserCardView>`; `POST /api/me/cards` body `CreateUserCardRequest(Long cardProductId, String label)` → 201 `UserCardView(Long id, Long cardProductId, String label)`. Identity may be anon or signed-in; missing identity 401; unknown card product 400.
  - `GET /api/me/preferences` → `Flux<PreferenceSignalView>`; `POST /api/me/preferences` body `PreferenceSignalRequest(OfferCategory category, Long merchantId, String attribute, Double weight)` → 201 `PreferenceSignalView(Long id, OfferCategory category, Long merchantId, String attribute, Double weight, Instant updatedAt)`. Identity may be anon or signed-in; require at least one of category/merchantId/attribute else 400.
  - `GET /api/me/envelopes` and `POST /api/me/envelopes` require a signed-in subject (`requireAuthenticatedSubject`; anon → 401). POST body `UpsertEnvelopeRequest(OfferCategory category, Instant periodStart, Instant periodEnd, BigDecimal amount)`; validate non-null category, `periodEnd > periodStart`, `amount > 0` else 400; insert row with `user_key = sub`; return 201 `BudgetEnvelopeView(Long id, OfferCategory category, Instant periodStart, Instant periodEnd, BigDecimal amount)`. GET returns rows for sub ordered `period_start DESC`.
  - No `POST /api/me/envelopes` query-string amount handling: parameters are ignored/rejected; only body is accepted.

- [x] **Step 1: Write the failing integration test**

`MeProfileResourceIT`: anon cookie + POST card creates row with `user_key = anon:<token>` and lists it; anonymous POST without cookie → 401; signed-in JWT `sub-card` overrides anon cookie; unknown cardProductId → 400; preference POST with category/weights persists under identity; envelope POST with signed-in JWT persists and GET lists; envelope POST with valid anon cookie but no JWT → 401 and no row; envelope with `amount <= 0` or reversed period → 400; all error responses are problem details. Add contract assertions in `ApiAccessControlMatrixIT` for these paths (anonymous no-cookie 401; generated `/api/savings-events` still 403 for USER).

- [x] **Step 2: Run the test to verify it fails**

Run targeted `MeProfileResourceIT`. Expected: FAIL.

- [x] **Step 3: Implement repository, service and resources**

Use parameterized `DatabaseClient` SQL with `RETURNING id`; timestamps bound as naive UTC `java.time.LocalDateTime`/`Instant` consistent with existing repository code. Resolve identity from the `ServerWebExchange` in each handler; `ResponseStatusException(HttpStatus.UNAUTHORIZED, ...)` is produced by `IdentityService`. Validate card product existence with `SELECT 1 FROM card_product WHERE id = :id`.

- [x] **Step 4: Run the test to verify it passes**

Run `MeProfileResourceIT` and `ApiAccessControlMatrixIT`. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/MeProfileRepository.java mfg/src/main/java/com/okta/developer/mfg/service/me mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCardResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/MePreferenceResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/MeEnvelopeResource.java mfg/src/test/java/com/okta/developer/mfg/web/rest/MeProfileResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java
git commit -m "feat(mfg): add anonymous cards, preferences and signed-in envelopes"
```

---

### Task 5: Commitment creation and listing

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/MeCommitmentRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/CommitmentService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/CommitmentViews.java` (package-private/public records `CommitmentView`, `CommitmentItemView`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCommitmentResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCommitmentResourceIT.java`

**Interfaces:**

- Consumes: `IdentityService.resolveUserKey`, `commitment`/`commitment_item`/`offer` tables.
- Produces:
  - `POST /api/me/commitments` body `CreateCommitmentRequest(@NotNull CommitmentKind kind, String city, BigDecimal budgetAmount, Instant deadline, Long offerId, BigDecimal plannedAmount)` → 201 `CommitmentView(Long id, CommitmentKind kind, String status, String city, BigDecimal budgetAmount, Instant startsAt, Instant deadline, List<CommitmentItemView> items)`.
  - `GET /api/me/commitments` → `Flux<CommitmentView>` scoped to resolved identity.
  - `CommitmentItemView(Long id, Long offerId, BigDecimal plannedAmount, String outcome, Instant resolvedAt)`.
  - New commitment `status = "ACTIVE"`, `starts_at = now UTC`; when `offerId` is present insert one item with that offer and `planned_amount`; unknown offer → 404; anonymous and signed-in both allowed with active identity; missing identity → 401.

- [x] **Step 1: Write the failing integration test**

`MeCommitmentResourceIT`: anonymous cookie POST creates commitment+item under `anon:`; signed-in POST uses `sub`; missing identity 401; unknown offer 404; invalid kind 400; GET returns only current identity's rows with items nested; GET for another anon key returns empty; no `savings_event` row exists after creating/listing.

- [x] **Step 2: Run the test to verify it fails**

Run targeted `MeCommitmentResourceIT`. Expected: FAIL.

- [x] **Step 3: Implement creation and listing**

Use `DatabaseClient` with `RETURNING`; if `offerId` is given, verify `SELECT 1 FROM offer WHERE id = :offerId`; create commitment then item in one transaction (`TransactionalOperator`) so a partial item failure cannot leave an orphan commitment. Validate `kind != null`; reject negative budget/plannedAmount with 400.

- [x] **Step 4: Run the test to verify it passes**

Run targeted test. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/MeCommitmentRepository.java mfg/src/main/java/com/okta/developer/mfg/service/ledger mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCommitmentResource.java mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCommitmentResourceIT.java
git commit -m "feat(mfg): create and list user commitments"
```

---

### Task 6: Confirmation state machine, savings ledger and bounded credits

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/LedgerRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/ConfirmService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/CreditPolicy.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/LedgerViews.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCommitmentItemResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeLedgerResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/ledger/CreditPolicyTest.java`, `mfg/src/test/java/com/okta/developer/mfg/web/rest/ConfirmLedgerResourceIT.java`

**Interfaces:**

- Consumes: `IdentityService.requireAuthenticatedSubject`, `commitment_item`, `commitment`, `savings_event`, `offer`.
- Produces:
  - `POST /api/me/commitment-items/{id}/confirm` (signed-in only; anon → 401) body `ConfirmItemRequest(String outcome, BigDecimal amount)` → `ConfirmResponse(CommitmentItemView item, SavingsEventView savingsEvent)`.
  - `SavingsEventView(Long id, Long commitmentItemId, Long offerId, BigDecimal amount, SavingsGrade grade, Instant occurredAt)`.
  - `GET /api/me/ledger` (signed-in only; anon → 401) → `LedgerResponse(BigDecimal totalSaved, List<SavingsEventView> events, CreditSummary credits)`.
  - `CreditSummary(int countingConfirmations, int selfReportedCounted, long mapSessionCredits, long routeSearchCredits)`.
  - `CreditPolicy.summarize(List<SavingsEventView> events, Instant now)` → `CreditSummary` (UTC month containing `now`; verified count all; self-reported counted up to 2; `mapSessionCredits = min(counting * 5, 240)`, `routeSearchCredits = min(counting * 2, 40)`).
  - Outcome set `USED`, `NOT_USED`, `LAPSED`; confirmation sets `outcome` and `resolved_at` via conditional update: `UPDATE commitment_item ci SET outcome=:outcome, resolved_at=:now FROM commitment c WHERE c.id=ci.commitment_id AND ci.id=:id AND c.user_key=:sub AND ci.outcome IS NULL RETURNING ...`. If update count is zero, read the item joined to the commitment: other user's/missing item → 404; already resolved → return the existing result and existing `SavingsEvent` if any (idempotent; same id/amount); no new event. If outcome is `USED`, insert one `savings_event(user_key=sub, amount=amount, grade='SELF_REPORTED', occurred_at=now, commitment_item_id=id, offer_id=item.offerId)` in the same transaction; unique index guarantees at most one. `amount` is required and must be > 0 for `USED`, ignored/rejected for other outcomes; invalid outcome → 400.

- [x] **Step 1: Write failing tests**

`CreditPolicyTest`: zero events → zero credits; one self-reported event → counting 1, 5/2; three self-reported → counting 2, 10/4; two verified + three self-reported → counting 4; 100 verified events → caps 240/40; event outside the UTC month excluded.
`ConfirmLedgerResourceIT`:

- anon cookie confirm → 401 and no event;
- signed-in USED confirmation creates one `SELF_REPORTED` event with exact amount, item outcome USED/resolvedAt set; repeating the request (even with a different amount/outcome) returns the same event id and still one row;
- NOT_USED and LAPSED resolve with no event;
- another subject's item id → 404 and unchanged;
- concurrent `Mono.zip` confirms produce one `SavingsEvent` and identical event id;
- `/api/me/ledger` returns total equal to sum of event amounts, events newest-first, and credits matching `CreditPolicy`; anonymous ledger 401.

- [x] **Step 2: Run tests to verify they fail**

Run `CreditPolicyTest` and `ConfirmLedgerResourceIT`. Expected: FAIL.

- [x] **Step 3: Implement confirm service, credit policy and ledger query**

Use `TransactionalOperator` for the conditional update + event insert. Query ledger: `SELECT id, commitment_item_id, offer_id, amount, grade, occurred_at FROM savings_event WHERE user_key = :sub ORDER BY occurred_at DESC, id DESC`. Compute total in Java using `BigDecimal` scale 2. Use clock injection (`java.time.Clock`) or `Instant.now()` with UTC; tests use fixed instants for `CreditPolicy`.

- [x] **Step 4: Run tests to verify they pass**

Run targeted tests. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/LedgerRepository.java mfg/src/main/java/com/okta/developer/mfg/service/ledger mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCommitmentItemResource.java mfg/src/main/java/com/okta/developer/mfg/web/rest/MeLedgerResource.java mfg/src/test/java/com/okta/developer/mfg/service/ledger mfg/src/test/java/com/okta/developer/mfg/web/rest/ConfirmLedgerResourceIT.java
git commit -m "feat(mfg): confirm commitments idempotently and expose savings ledger"
```

---

### Task 7: Public social proof with k-threshold and demo flag

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/SocialProofService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/SocialProofResource.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/SocialProofView.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/web/filter/PublicRateLimitFilterIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/SocialProofResourceIT.java`

**Interfaces:**

- Consumes: `IdentityProperties.socialProofThreshold()`, `socialProofWindowDays()`, `savings_event`, `offer`.
- Produces:
  - `GET /api/public/offers/{offerId}/social-proof` → `SocialProofView(Long offerId, Long distinctSavers, Integer threshold, boolean visible, boolean demoData)`.
  - `SecurityConfiguration.PUBLIC_GET_PATTERNS` includes `"/api/public/offers/{id}/social-proof"`; `isPublicGet` therefore rate-limits it.
  - `distinctSavers` is `COUNT(DISTINCT se.user_key)` for events with `se.offer_id = :offerId` and `se.occurred_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => :windowDays)`; when count `< threshold`, return `visible = false` and `distinctSavers = null`; `demoData` = offer `source_tier` is `SEED`; unknown offer → 404.

- [ ] **Step 1: Write failing tests**

`SocialProofResourceIT`: offer with 9 distinct users → 200, `visible=false`, `distinctSavers=null`, `threshold=10`; 10 distinct users → `visible=true`, `distinctSavers=10`; two events from the same user count once; events older than 7 days excluded; missing offer → 404; SEED offer `demoData=true` and non-SEED fixture `demoData=false`; anonymous GET allowed. Update `ApiAccessControlMatrixIT` (`PUBLIC_GET_PATTERNS` exact list, `CUSTOM_RESOURCES`, public GET allows the path, anonymous non-GET still 401) and `PublicRateLimitFilterIT` (rate-limit bucket applies to the social-proof GET).

- [ ] **Step 2: Run tests to verify they fail**

Run targeted `SocialProofResourceIT`. Expected: FAIL.

- [ ] **Step 3: Implement service/resource and allowlist**

Add the pattern to `PUBLIC_GET_PATTERNS` (the gateway already permits `GET /services/mfg/api/public/**`). Use parameterized `DatabaseClient` SQL for offer lookup and count; return 404 when no offer row; never expose counts below threshold.

- [ ] **Step 4: Run tests to verify they pass**

Run targeted tests and `ApiAccessControlMatrixIT`. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search mfg/src/main/java/com/okta/developer/mfg/web/rest/SocialProofResource.java mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java mfg/src/test/java/com/okta/developer/mfg/web/rest/SocialProofResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/ApiAccessControlMatrixIT.java mfg/src/test/java/com/okta/developer/mfg/web/filter/PublicRateLimitFilterIT.java
git commit -m "feat(mfg): expose k-thresholded offer social proof"
```

---

### Task 8: Frontend Plan flow, ledger page and gateway wiring

**Files:**

- Create: `mfg/src/main/webapp/app/modules/plan/api/plan-api.ts`
- Create: `mfg/src/main/webapp/app/modules/plan/store/plan-slice.ts`
- Create: `mfg/src/main/webapp/app/modules/plan/components/PlanPage.tsx`
- Create: `mfg/src/main/webapp/app/modules/plan/plan.tsx`
- Create: `mfg/src/main/webapp/i18n/en/mfgPlan.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgPlan.json`
- Modify: `mfg/src/main/webapp/app/routes.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx` (savings spine card links to `plan`)
- Modify: `mfg/src/main/webapp/app/landing/menu-links.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/landing.json`, `mfg/src/main/webapp/i18n/ar-ly/landing.json`
- Modify: `mfg/module-federation.config.ts`
- Modify: `gateway/src/main/webapp/app/routes.tsx`, `gateway/src/main/webapp/app/typings.d.ts`
- Test: `mfg/src/main/webapp/app/modules/plan/plan-core.spec.ts`, `mfg/src/main/webapp/app/modules/plan/components/PlanPage.spec.tsx`, `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx`, `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx`, `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`

**Interfaces:**

- Consumes: `/services/mfg/api/identity/anonymous`, `/services/mfg/api/identity/merge`, `/services/mfg/api/me/commitments`, `/services/mfg/api/me/commitment-items/{id}/confirm`, `/services/mfg/api/me/ledger`; `authentication` reducer state; `InjectableStore`.
- Produces:
  - `plan-api.ts`: `ensureAnonymousIdentity()`, `mergeAnonymous()`, `createCommitment(request)`, `listCommitments()`, `confirmCommitmentItem(id, request)`, `fetchLedger()`; all use `API_BASE = '/services/mfg/api'` and return typed promises matching Task 5/6 views.
  - `plan-slice.ts`: default reducer `plan` with `{ commitments, ledger, loading, error, confirmingId }`; thunks `loadPlanData()` (if authenticated, call `mergeAnonymous()` then `listCommitments` + `fetchLedger`; if anonymous, only `listCommitments`), `confirmItem({ id, outcome, amount })` (then reload ledger/commitments); selectors `selectPlan`, `selectPlanLedger`, `selectPlanCommitments`, `selectPlanError`.
  - `plan.tsx`: default `PlanPage` exported component; calls `store.injectReducer('plan', planReducer)`, awaits `registerTranslations()`, renders `PlanPage` inside nested `<Routes>` for `plan/*`; route added at `app/routes.tsx`: `<Route path="plan/*" element={<PlanPage />} />`.
  - `OfferDetail.tsx`: button `data-cy="offer-plan-button"` with label `mfgPlan.offer.planButton`; on click: if not authenticated, `await ensureAnonymousIdentity()`; `await createCommitment({ kind: 'PLAN', offerId: offer.id, plannedAmount: offer.price ?? null })`; on success `navigate('../../plan')`; on error show translated `mfgPlan.offer.planError` while keeping detail visible.
  - `PlanPage`: heading `mfgPlan.title`; signed-out shows `mfgPlan.signInPrompt` and the commitments list; signed-in shows ledger total in `data-cy="ledger-total"` using `mfgPlan.ledger.total` with `{{amount}}`, events list (`data-cy="ledger-events"`), credits summary, and commitments with unresolved item buttons `data-cy="confirm-used-<itemId>"`, `data-cy="confirm-not-used-<itemId>"`, `data-cy="confirm-lapsed-<itemId>"`; USED uses an amount input `data-cy="confirm-amount-<itemId>"` prefilled from `plannedAmount` and disabled when `<= 0`; errors use `mfgPlan.error`/`mfgPlan.retry`.
  - i18n keys in both locales: `mfgPlan.title`, `mfgPlan.loading`, `mfgPlan.error`, `mfgPlan.retry`, `mfgPlan.signInPrompt`, `mfgPlan.ledger.title`, `mfgPlan.ledger.total`, `mfgPlan.ledger.events`, `mfgPlan.ledger.empty`, `mfgPlan.ledger.credits`, `mfgPlan.ledger.mapCredits`, `mfgPlan.ledger.routeCredits`, `mfgPlan.commitments.title`, `mfgPlan.commitments.empty`, `mfgPlan.item.amountLabel`, `mfgPlan.item.unavailable`, `mfgPlan.item.confirmUsed`, `mfgPlan.item.confirmNotUsed`, `mfgPlan.item.confirmLapsed`, `mfgPlan.item.confirmedUsed`, `mfgPlan.item.confirmedNotUsed`, `mfgPlan.item.confirmedLapsed`, `mfgPlan.offer.planButton`, `mfgPlan.offer.planning`, `mfgPlan.offer.planError`; `mfgLanding.menu.plan`.
  - Module federation exposes `'./plan': './app/modules/plan/plan'`; gateway adds lazy `MfgPlan = loadRemote<any>('mfg/plan')` and a public (not `PrivateRoute`) `<Route path="mfg/plan/*" element={<MfgPlan />} />` before the catch-all, plus `declare module 'mfg/plan'` in `typings.d.ts`.
  - `mfgLanding.menu.plan` link in `menu-links.tsx`: `{ id: 'plan', labelKey: 'mfgLanding.menu.plan', to: '/mfg/plan' }`; savings spine card in `UserHome.tsx` wraps its article with `<Link to="plan" data-cy="spine-savings-link">` and `UserHome.spec.tsx` expects that one link (other spine cards remain link-free).

- [ ] **Step 1: Write failing frontend tests**

`plan-core.spec.ts`: `ensureAnonymousIdentity` posts to identity endpoint and stores `mfg.identity.anonId`; `loadPlanData` calls merge then ledger/commitments for signed-in and skips ledger for anonymous; `confirmItem` posts exact body and reloads ledger; i18n parity test asserts every key above exists non-empty in `en/mfgPlan.json` and `ar-ly/mfgPlan.json` and `mfgLanding.menu.plan` in both `landing.json` files.
`PlanPage.spec.tsx`: authenticated render with mocked axios shows known ledger total (e.g. `245.50`) in `data-cy="ledger-total"` and event rows; clicking `confirm-used-<id>` posts `{ outcome: 'USED', amount }` and updates total after refetch; anonymous render shows sign-in prompt and commitments without calling ledger; failed load shows translated error/retry.
`OfferDetail.spec.tsx`: clicking `offer-plan-button` when anonymous calls identity then commitments with `kind: 'PLAN'`, `offerId`, `plannedAmount`, and navigates to plan; error shows translated plan error; existing detail tests still pass.
`UserHome.spec.tsx`: update spine assertion to allow only `data-cy="spine-savings-link"` and assert it points to `plan`.
Gateway `microfrontend-wiring.spec.ts`: assert `mfg/plan` expose is loaded and `path="mfg/plan/*"` route exists.

- [ ] **Step 2: Run tests to verify they fail**

Run targeted `npx vitest run` for the new specs from `mfg/`. Expected: FAIL (missing module/route/buttons).

- [ ] **Step 3: Implement plan module, offer action, routes and i18n**

Mirror `browse` module structure (`plan.tsx` injects reducer with `useStore() as InjectableStore`, awaits `registerTranslations()`). Use `useAppSelector`/`useAppDispatch`; keep all copy in JSON keys; `axios.post` returns response data. In `OfferDetail`, read `offer.price` from the existing `OfferDetail` type (it is optional) and pass `plannedAmount: offer.price ?? null`. Add `en`/`ar-ly` JSON files (auto-merged by `en.js`/`ar-ly.js`). Add gateway route/typing and remote expose. Update `UserHome` link and its test; run `npm run prettier:format` only after edits and verify only intended files changed.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg` and `npm run webapp:test --workspace gateway`. Expected: all pass.

- [ ] **Step 5: Commit**

Commit the mfg frontend plus gateway route wiring:

```bash
git add mfg/src/main/webapp mfg/module-federation.config.ts gateway/src/main/webapp/app/routes.tsx gateway/src/main/webapp/app/typings.d.ts gateway/src/test/javascript/app/microfrontend-wiring.spec.ts
git commit -m "feat(mfg): add plan and ledger flow to mfg webapp and gateway"
```

---

### Task 9: Social proof badge in offer detail

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/store/browse-slice.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx`
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`
- Test: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.spec.tsx`, `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts`

**Interfaces:**

- Consumes: Task 7 endpoint `/services/mfg/api/public/offers/{id}/social-proof`.
- Produces:
  - `browse-api.ts`: `fetchSocialProof(id: number): Promise<SocialProof>` calling `${API_BASE}/public/offers/${id}/social-proof`; `types.ts` adds `SocialProof { offerId, distinctSavers, threshold, visible, demoData }`.
  - `browse-slice.ts`: `socialProof?: SocialProof | null` state loaded with detail; failure leaves detail usable (no error screen).
  - `OfferDetail.tsx`: when `socialProof.visible` render `data-cy="offer-social-proof"` with `translate('mfgBrowse.detail.socialProof', { count: socialProof.distinctSavers })`; when `demoData` render `data-cy="offer-demo-badge"` with `translate('mfgBrowse.detail.demoBadge')`; when not visible render neither.
  - i18n keys `mfgBrowse.detail.socialProof` and `mfgBrowse.detail.demoBadge` in both `en`/`ar-ly`.

- [ ] **Step 1: Write failing Vitest tests**

`OfferDetail.spec.tsx`: valid detail with visible social proof renders count text and demo badge when `demoData=true`; `visible=false`/`distinctSavers=null` renders neither element; social-proof request failure still renders offer detail. `browse-core.spec.ts`: `fetchSocialProof(7)` calls exact URL and maps response; i18n missing-key test includes the two new keys in both locales.

- [ ] **Step 2: Run tests to verify they fail**

Run targeted Vitest specs. Expected: FAIL.

- [ ] **Step 3: Implement the badge and API**

Fetch social proof alongside detail (separate thunk/call so detail does not depend on it); do not show a spinner blocking detail; add translations to both JSON files.

- [ ] **Step 4: Run tests to verify they pass**

Run `npm run webapp:test --workspace mfg`. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json
git commit -m "feat(mfg): show social proof and demo badge on offer detail"
```

---

### Task 10: Cypress plan→confirm→ledger path and whole-branch verification

**Files:**

- Create: `mfg/src/test/javascript/cypress/e2e/plan.cy.ts`

**Interfaces:**

- Consumes: existing `cy.credentials()` / `cy.login(username, password)` from `support/oauth2.ts` and seed offers from the running stack; existing `data-cy` hooks `offer-plan-button`, `ledger-total`, `confirm-used-*`, `confirm-amount-*`.
- Produces: one e2e path `open → intent → result → plan → confirm → ledger increments` asserting a known savings number derived from a fixed seed offer price after confirming it once.

- [ ] **Step 1: Write the failing Cypress spec**

Create `plan.cy.ts` following `browse.cy.ts` base URL handling and entity `beforeEach` login pattern: login with credentials, visit `/mfg/browse` (or `/browse` standalone), open a known CORE offer detail, click `offer-plan-button`, land on `/mfg/plan`, enter/keep a positive confirm amount, click `confirm-used-<id>`, and assert `ledger-total` equals the entered amount (and a reload keeps the same total and does not duplicate the event). Assert `ledger-events` contains one row for that item. Also assert the anonymous flow shows sign-in prompt on `/mfg/plan` before login (or directly after plan, before confirm if not authenticated) and that after login the anonymous commitment is present.

- [ ] **Step 2: Run the spec to verify it fails**

Run: `npm run e2e:headless --workspace mfg -- --spec "src/test/javascript/cypress/e2e/plan.cy.ts"` (stack ready via `docker-compose`/dev server as the e2e workflow uses). Expected: FAIL before implementation.

- [ ] **Step 3: Implement any missing data-cy/label support found by the e2e**

Keep assertions on `data-cy` attributes and translated copy; do not assert on live map tiles or raw CSS. If the stack is unavailable, report the blocker explicitly rather than skipping.

- [ ] **Step 4: Run the whole verification**

Run from repo root:

- `npm run backend:unit:test --workspace mfg` → BUILD SUCCESSFUL
- `npm run webapp:test --workspace mfg` → all tests pass
- `npm run webapp:test --workspace gateway` → all tests pass
- `npm run prettier:check` → changed files clean (note any pre-existing warning)
- `git diff --check` → clean
- `npm run build --workspace mfg` → succeeds (`remoteEntry.js`/`mf-manifest.json` generated)

- [ ] **Step 5: Commit**

```bash
git add mfg/src/test/javascript/cypress/e2e/plan.cy.ts
git commit -m "test(mfg): cover plan to ledger e2e path"
```

## Out of scope / deferred

- Plan 5: usage metering, entitlement consumption, quota enforcement, graceful degradation UI.
- PDPL account deletion/export procedure (D7) and the 30-day inactive anonymous-key sweep; soft per-key anonymous quotas (D6).
- Affiliate postback upgrade of `SavingsEvent.grade` to `VERIFIED`; the grade field is immutable and only `SELF_REPORTED` is created in this slice.
- Share card, calendar/timing engine (Plan 4), map session metering, and auth-aware public browse chrome changes.
- Envelope, card, and preference management UI (their APIs and merge support ship in this slice; PlanPage surfaces commitments, ledger, credits and the Plan action).
