# MFG Calendar and Timing (Plan 4) — Design

**Date:** 2026-12-25
**Status:** Draft
**Slice:** 4 — Calendar and timing
**Issue:** #69 — MFG Plan 4 - Calendar and timing (unplanned)
**Related ADRs:** [ADR-0004](../../adr/0004-mfg-calendar-first-timing-engine.md) (Accepted), [ADR-0005](../../adr/0005-mfg-calendar-planned-occasions.md) (Accepted)
**Amends / references:** `docs/superpowers/specs/2026-12-12-mfg-design.md` (G2, G5, D8, D13, delivery row 428), `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` (`sale-seasons.csv`), `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` (weekday/time-of-day windows informational), `docs/superpowers/plans/2026-12-22-mfg-identity-ledger.md` (identity/ledger delivered, PR #54), `mfg/AGENTS.md`

## Intent

MFG can browse, plan and track offers, and the ledger/identity foundation is delivered (Plan 3b), but the calendar-and-timing subsystem does not exist. Users cannot see when offers are actually live across a month, cannot see the Saudi sale calendar or their own planned occasions, and every offer lacks the `buy now` / `wait until` / `unknown` answer the design promises (G2, G5, D8).

Plan 4 delivers that slice calendar-first: activate the `sale-seasons.csv` contract with real sources, compute honest timing answers from sale seasons and offer recurrence (no invented price history), and add a month view combining sale seasons, recurring windows, dated offers/events and the user's planned occasions, filtered to the user's cards and city.

## Goals

- **G1 — Activate the sale-seasons contract.** Every shipped sale-season row has a real `source_url` and `last_verified_at`; the importer validates and upserts rows by key; a season without a populated `source_url` never drives a `wait until` answer.
- **G2 — Honest timing answer for every offer.** `GET /api/public/offers/{id}/timing` answers `BUY_NOW`, `WAIT_UNTIL` (+ date) or `UNKNOWN`, with a structured reason code and confidence, from the calendar-first signal ladder (sourced `SaleSeason` → `OfferWindow` recurrence → no signal). The observed-price rung stays dormant; no synthetic history exists.
- **G3 — Recurring windows are a timing signal and calendar display.** `OfferWindow` weekday/time windows remain informational for eligibility (per Plan 3a.5) but drive the recurrence rung and show recurring offers on matching days in the month view.
- **G4 — Month view with planned occasions.** A calendar page (MFG remote at `/mfg/calendar`) shows the month's sale seasons, offer occurrences (dated and recurring), and the user's `Commitment(kind = OCCASION)` rows, filtered to the user's cards and city (default inside 50 km radius), with create/edit/remove of planned occasions.
- **G5 — No invented data or strings.** No invented offers, prices, sale windows or price history; every UI string has `en` and `ar-ly` keys; the archived timeline is not edited.

## Non-goals / anti-goals

- **Observed price history.** No collection, storage or synthetic series; the rung returns no signal until ≥90 days of real first-party history exist (D8/D10 deferred). GASTAT CPI is not a rung.
- **Watchlist / price tracking / alerts.** Deferred (design non-goal 1; Plan 5).
- **Eligibility enforcement of weekday/time windows.** Reversing the Plan 3a.5 owner decision is out of scope.
- **Plan 5 items.** PWA/offline cache, `map_session` metering, rate-limit changes, share card, map view changes (3a.6), notifications/push.
- **New gateway security surface.** `/services/mfg/api/public/**` and `/services/mfg/api/me/**` are already anonymous-permitted at the gateway; no new gateway allow-list rule is expected (verify in tests).
- **Entity generation/regeneration.** No `reactive-mf.jdl` change and no `jhipster entity` regeneration; fields added to existing generated entities follow the Plan 3a.5 precedent.
- **New scheduler.** No new scheduled job; sale-season import uses the existing import boundary (CLI runner when `mfg.import.dir` is set and an admin multipart endpoint), sharing the existing import advisory lock.

## Verified baseline (2026-12-25)

- **Identity/ledger (Plan 3b) is implemented:** `IdentityService.resolveUserKey(exchange)` resolves JWT `sub` or the `mfg_anon` cookie (`anon:<token>`); `/api/me/**` is `permitAll` with identity enforced by resources; `MergeService` re-keys `commitment`, `commitment_item`, `user_card`, `preference_signal`, `usage_event` in one transaction.
- **Existing entities:** `SaleSeason(id, key, nameEn, nameAr, startDate, endDate, region)` with public `GET /api/public/sale-seasons[/{id}]` (`SaleSeasonView` exposes the seven fields); `OfferWindow(offerId, validFrom, validTo, daysOfWeek, startTime, endTime, timezone)`; `Commitment(id, userKey, kind [PLAN|OCCASION|WATCH], status, startsAt, deadline, city, budgetAmount)`; `Offer` has `status`, `datasetTier`, `sourceUrl`, `lastVerifiedAt`, `confidence`, `channel`, `category`, `price`, `originalPrice`, `currency`.
- **Seed data:** `sale-seasons.csv` has 7 rows (2027 dates, region `KSA`, confidence HIGH/MEDIUM/LOW, `notes`) and **no `last_verified_at` column**; 4/7 rows have empty `source_url` (`founding-day-2027`, `national-day-2027`, `white-friday-2027`, `back-to-school-2027`). Curated copy is under `docs/superpowers/specs/2026-12-13-mfg-seed/`, mirrored byte-identical under `mfg/src/main/resources/seed/` (guarded by `SeedDriftGuardTest`).
- **Offers seed:** 64 rows; `days_of_week`, `start_time`, `end_time` are empty in every row; rows use `valid_from`/`valid_to` and `timezone=Asia/Riyadh`. Adding synthetic weekday/happy-hour seed windows would invent data and is not done; the engine supports populated windows and tests use fixtures.
- **Importer boundary:** `OfferImportService.importOffers(SourceAdapter)` holds `LifecycleLockRepository.IMPORT_LOCK_KEY` and applies rows transactionally; `OfferImportRunner` (property `mfg.import.dir`) and `AdminOfferImportResource` (`POST /api/admin/offers/import`, multipart `file`) are the existing entry points; no sale-season import exists.
- **Public browse:** `SecurityConfiguration.PUBLIC_GET_PATTERNS` lists `/api/offers/nearby`, `/api/public/offers/{id}`, `/api/public/offers/{id}/social-proof`, `/api/public/card-products[/{id}]`, `/api/public/sale-seasons[/{id}]`; `OfferNearbyResource` requires `lat`/`lon`, radius default 10 km clamped 1–50 km, and takes optional card product ids. Gateway permits GET `/services/mfg/api/public/**` and `/services/mfg/api/me/**`.
- **Frontend:** MFG routes `/browse/*`, `/plan/*` in `mfg/src/main/webapp/app/routes.tsx`; exposes in `mfg/module-federation.config.ts` (`./browse`, `./plan`, `./landing-menu-links`, `./landing`); gateway mounts `mfg/browse/*` and `mfg/plan/*` before `mfg/*` in `gateway/src/main/webapp/app/routes.tsx` and pins the wiring in `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`; i18n bundles are auto-merged from `i18n/<locale>/*.json`; dayjs is the date library; Redux plan slice is injected by the remote entry (`app/modules/plan/plan.tsx`).
- **Migration/cleanup:** `master.xml` last include is `20261222090000_identity_ledger_hardening.xml` before the incremental needle; `TestDataCleaner.PURGE_ORDER` already covers `commitment`, `commitment_item`, `sale_season` (no new tables planned).

## Decisions

### D4-1 — Timing answer contract is structured and localized by the client

The public endpoint `GET /api/public/offers/{id}/timing` returns:

```json
{
  "offerId": 12,
  "answer": "WAIT_UNTIL",
  "waitUntil": "2027-02-08",
  "reasonCode": "SALE_SEASON_UPCOMING",
  "seasonKey": "ramadan-2027",
  "seasonNameEn": "Ramadan",
  "seasonNameAr": "رمضان",
  "confidence": "MEDIUM",
  "evaluatedOn": "2026-12-25"
}
```

- `answer` ∈ `BUY_NOW | WAIT_UNTIL | UNKNOWN`; `waitUntil` is non-null only for `WAIT_UNTIL`; `evaluatedOn` is the `Asia/Riyadh` date at evaluation time.
- `reasonCode` ∈ `SALE_SEASON_ACTIVE | SALE_SEASON_UPCOMING | OFFER_WINDOW_CURRENT | OFFER_WINDOW_NEXT | NO_SIGNAL`.
- The server returns structured data, not prose. The frontend renders the one-line reason and answer using `mfgCalendar.timing.*` keys so `en` and `ar-ly` work and no backend message bundle is added.
- Unknown/unservable offers return 404 (same servability gate as offer detail); the endpoint is added to `PUBLIC_GET_PATTERNS`.

**Rejected:** returning free-text English reason (breaks i18n, no backend message-source pattern exists); embedding timing in `OfferDetail` (changes the existing detail contract and couples timing to every detail call).

### D4-2 — Calendar-first signal ladder and confidence mapping

Evaluation for an offer at `now` in `Asia/Riyadh`:

1. **Applicable sourced sale seasons** (non-blank `sourceUrl`; `region` blank/`KSA`/equal to the offer's branch city, case-insensitive):
   - If any season is active (`startDate <= today <= endDate`) → `BUY_NOW`, `SALE_SEASON_ACTIVE`; choose the active season with the earliest `startDate`, then `key`.
   - Else if any season is upcoming (`startDate > today`) → `WAIT_UNTIL` with `waitUntil = startDate`, `SALE_SEASON_UPCOMING`; choose the nearest `startDate`, then `key`. No artificial horizon: the next season is the wait target (D8's "usually drops in the last week of November" is the same behaviour).
   - Confidence = the season row's confidence (`HIGH|MEDIUM|LOW`), defaulting to `MEDIUM` only if a legacy/admin row has null confidence. Unsourced seasons are ignored completely.
2. **Offer recurrence** (`OfferWindow` rows, timezone = window `timezone` or `Asia/Riyadh`; invalid/blank zone falls back to `Asia/Riyadh`):
   - A window is active when today is within inclusive `[validFrom, validTo]` (null = unbounded), today's weekday matches `daysOfWeek` (blank = every day), and local time is within `[startTime, endTime)` (null start = 00:00, null end = 24:00; `endTime <= startTime` is treated as no time match).
   - Any active window → `BUY_NOW`, `OFFER_WINDOW_CURRENT`, confidence `HIGH`.
   - Else find the earliest future matching start instant across windows within `[today, validTo or today+366]` (max 366 days ahead): matching weekday, date in range, start time; if that instant is later today, `waitUntil` is today. Result → `WAIT_UNTIL`, `OFFER_WINDOW_NEXT`, confidence `HIGH`.
3. **No signal** → `UNKNOWN`, `NO_SIGNAL`, confidence `LOW`, null season fields.

The observed-price rung is intentionally absent until real ≥90-day first-party history exists; no synthetic series is allowed (D8, D13). Offers are evaluated only when servable per the existing lifecycle/freshness rules (`OfferDetailRepository.findServableById`).

### D4-3 — Sale-season contract activation and schema

- `sale-seasons.csv` gains a `last_verified_at` column: `season_key,name_en,name_ar,start_date,end_date,region,confidence,source_url,last_verified_at,notes`.
- Seed contract (`2026-12-13-mfg-seed-contract.md`) is updated: the `sale-seasons.csv` section is active in Plan 4; `source_url` (http/https with host), `last_verified_at` (ISO date), `start_date`/`end_date` (ISO date, `end >= start`), `region`, `confidence` (`HIGH|MEDIUM|LOW`) and non-blank `season_key`/`name_en` are required and enforced by the importer (single enforcement boundary, seed contract L68). Missing `name_ar` warns (consistent with the contract).
- All 7 rows are curated in Plan 4 with real public source pages and `last_verified_at=2026-12-25`; curated and shipped copies stay byte-identical. The known-data-issues line for unsourced sale seasons is removed once fixed.
- `sale_season` schema adds nullable `confidence varchar(16)`, `source_url varchar(1024)`, `last_verified_at datetime`, `notes varchar(2000)` and a unique index on `key`; existing generated `SaleSeason`/DTO/mapper and the public `SaleSeasonView` carry the new fields (`confidence`, `sourceUrl`, `lastVerifiedAt`). Columns stay nullable so pre-existing dev rows and admin CRUD remain valid; the importer and timing engine enforce the non-blank `source_url` rule.
- Import uses the existing importer conventions: `SaleSeasonImportService.importSeasons(Path)` acquires the existing import advisory lock, validates rows, rejects invalid rows with row-level reasons, and upserts valid rows by `key` in a transaction (`ON CONFLICT (key) DO UPDATE`). No new scheduler, no Liquibase fixture, no direct insert path outside the importer. Wired into `OfferImportRunner` (when `sale-seasons.csv` exists in `mfg.import.dir`) and a new admin multipart endpoint `POST /api/admin/sale-seasons/import`.
- `last_verified_at` is parsed as a local date at UTC start-of-day (matching offer import's date handling); `deadline`/dates are naive UTC per repo convention.

**Rejected:** rejecting/ignoring rows silently; making columns NOT NULL on existing tables with unknown dev data (would fail migration/backfill concerns); a separate sale-season scheduler.

### D4-4 — Recurring windows used as timing signal + calendar display, not eligibility

- `OfferWindow` weekday/time windows stay informational for `Offers/nearby` eligibility (Plan 3a.5 owner decision, design D8 "enforced only as display/timing").
- The calendar expands windows into occurrences per date in the requested month: `daysOfWeek` blank → every day in the window range; `daysOfWeek` pipe list → matching weekdays only; `startTime`/`endTime` are local to the window timezone; `validFrom`/`validTo` inclusive dates bound the occurrence range. Offers without any window row are not placed in the month grid.
- No seed `offers.csv` weekday/time windows are invented; existing dated offers produce dated occurrences, and fixture tests cover weekday/time recurrence.

### D4-5 — Planned occasions reuse `Commitment(kind = OCCASION)`

- No new entity/table. A planned occasion is a `commitment` row with `kind = 'OCCASION'`, `status = 'ACTIVE'`, `user_key` resolved by `IdentityService` (so anonymous and signed-in users both work and existing merge re-keying covers commitments).
- Add nullable `title varchar(160)` to `commitment` (generated `Commitment`/DTO/mapper + ledger `CommitmentView`/`CreateCommitmentRequest`/`MeCommitmentRepository`) so occasions have a user-facing label; existing PLAN/WATCH rows keep `title = null`.
- The occasion's calendar date maps to `deadline = date.atTime(23,59,59).toInstant(ZoneOffset.UTC)`; responses expose `date` (`LocalDate`) so browser timezone cannot shift the day. `startsAt = now` (UTC).
- Bespoke API under `/api/me/occasions` (GET optional `from`/`to` ISO dates, POST, PUT `/{id}`, DELETE `/{id}`): only rows owned by the resolved `userKey` and `kind = OCCASION` are visible/updatable/deletable; missing identity → 401; unknown/foreign/non-OCCASION → 404 (no existence leak); validation: non-blank `title` ≤160 chars, non-null `date`, null or non-negative `budgetAmount`, optional `city`.
- Delete removes the occasion's `commitment_item` rows then the commitment in one transaction.
- Occasions appear in the month view alongside public calendar data from `GET /api/me/calendar?month=YYYY-MM&lat=&lon=&radius=` (radius default 50000 m, clamped 1000–50000; identity required like `/api/me/commitments`).

### D4-6 — Calendar month query

- `GET /api/me/calendar` returns `{ month, seasons, offers, occasions }`:
  - `seasons`: all `sale_season` rows overlapping the month (inclusive), sorted by `startDate`, `key`, with source fields.
  - `offers`: `ACTIVE`, `CORE`, freshness-eligible offers with at least one window overlapping the month, in/near the supplied centre within `radius` (`ST_DWithin` on branch location) **or** `channel = 'ONLINE'` (consistent with browse including online offers); filtered to the user's stored card product ids when the user has any cards (offers with kind `NONE` or no eligibility rule remain visible; card-scoped rules must match one of the user's cards using the same scoped matching semantics as `BranchSpatialRepository`). Each offer carries its fields needed to render a card, its `occurrences` for the month, and its `timing` answer (D4-1/D4-2).
  - `occasions`: the resolved user's `OCCASION` commitments whose date falls in the month, sorted by date then id.
- Month window boundaries are inclusive for seasons/occasions and half-open for offer windows in UTC (`from = first day 00:00 UTC`, `to = first day of next month 00:00 UTC`); windows crossing the boundary are clamped to the month.
- Invalid `month`, missing/invalid `lat`/`lon` or invalid radius → 400; missing identity → 401.
- Card filtering reads the user's stored cards via the existing `MeProfileService`/`MeProfileRepository`; optional client query `cardProductIds` is not added in this slice (the server-side card set is the default filter per G5).

### D4-7 — Frontend route, module federation and filters

- New MFG remote module under `mfg/src/main/webapp/app/modules/calendar/` exposing `./calendar` (`./app/modules/calendar/calendar`) with its own injected `calendar` Redux slice, mirroring `modules/plan`.
- Standalone route `calendar/*` in `mfg/src/main/webapp/app/routes.tsx`; gateway mounts `mfg/calendar/*` before the `mfg/*` splat, with lazy `loadRemote('mfg/calendar')`, `typings.d.ts` module declaration, and updated `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts` contract assertions.
- Entry points: add a calendar link/tile in `UserHome` (next to the plan tile) and a calendar entry in `mfg/src/main/webapp/app/landing/menu-links.tsx` alongside browse/plan; i18n keys under `mfgLanding.menu.calendar` / `home.user.calendar.*`.
- Filters reuse `LocationPicker` and the city registry; default city is the existing browser default (Riyadh) and the calendar radius defaults to 50 km (slider 1–50 km, matching design D4's 50 km default for the calendar city filter). The frontend sends city centre `lat`/`lon` and radius in metres.
- Timing answer is rendered in two places using one shared `TimingBadge`: on the calendar's offer entries (from `CalendarOfferView.timing`) and on `OfferDetail` via `GET /api/public/offers/{id}/timing`.
- Month grid is accessible and responsive (7-column grid with day cells/agenda entries; buttons for previous/next/current month; logical CSS for RTL; light/dark `data-bs-theme` compatible; `data-cy` hooks for tests). Occasion form supports create/edit/delete with validation and confirmation.

## Affected apps and areas

- `mfg` — Liquibase changelog, entity/DTO/mapper/view fields, importer, timing service/endpoint, calendar repository/service/endpoints, occasions API, unit/IT tests, frontend calendar module/UI/i18n/Vitest/Cypress.
- `gateway` — module-federation route/typing for `mfg/calendar`, wiring contract test (no security allow-list change expected; verify).
- `docs` — this spec, ADR-0004/ADR-0005, ADR index, seed contract update, curated sale-seasons CSV.

## Constraints, assumptions and risks

- **Assumption:** Plan 3b identity/ledger is delivered (verified by issue #69 dependency note PR #54 and code presence). If the branch actually lacks it, the occasion/calendar identity work is blocked.
- **Risk — unsourced/invalid sale seasons:** mitigated by importer rejection, `SaleSeasonSeedContractTest`, and the timing engine's `sourceUrl` guard; no wait-until without a source.
- **Risk — timezone/date boundary bugs:** windows store naive-UTC timestamps and time-of-day in `Asia/Riyadh`; the timing/occurrence logic uses `Asia/Riyadh` for day/time and tests use fixed clocks around UTC midnight, month boundaries and overnight/DST-free Riyadh time.
- **Risk — generated-layer drift:** editing generated entity/DTO/mapper fields by hand is limited to the fields named in this spec, following Plan 3a.5 precedent; `TechnicalStructureTest` still enforces repository-only SQL.
- **Risk — data migration on existing dev DB:** new columns are nullable with defaults absent and the changelog has a full `<rollback>`; no existing changeset is edited.
- **Risk — cross-app federation:** gateway route/typing/contract test updated together; shared mappings remain relative to Vite root.
- **Risk — mobile/RTL/accessibility:** month grid needs responsive collapse to agenda on narrow screens, Arabic labels/RTL, keyboard reachable controls, visible focus; Vitest + Cypress cover create/edit/delete and month navigation.
- **No card secrets/PAN/CVV** are introduced anywhere; prices/offer data come from the existing seed/API.
- **Owner approval:** ADR-0004/ADR-0005 remain `Proposed`; applying DB migration to a running database remains `Approve-then-act` per the approval matrix. This design/plan session does not implement application code.

## Acceptance criteria → verification

| #    | Acceptance criterion                                                                                                                                                                                                                                                                                                                                                                          | Verification (deterministic)                                                                                                                                                |
| ---- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| AC1  | Curated `sale-seasons.csv` (and shipped mirror) has the 10-column header, 7 rows, all with valid HTTP(S) `source_url` and ISO `last_verified_at`; contract doc activated                                                                                                                                                                                                                      | `SaleSeasonSeedContractTest`, `SeedDriftGuardTest` (`./gradlew.bat test --tests "*SaleSeasonSeedContractTest"`, `*SeedDriftGuardTest`); `git diff --check`                  |
| AC2  | Importer upserts valid rows by key, updates existing keys without duplicates, and rejects rows with missing/invalid `source_url`, `last_verified_at`, confidence or dates                                                                                                                                                                                                                     | `SaleSeasonImportServiceIT` (Testcontainers), `AdminSaleSeasonImportResourceIT`; `./gradlew.bat integrationTest --tests "*SaleSeasonImport*"`                               |
| AC3  | Timing endpoint returns the exact answer/reason/confidence shape; active sourced season → `BUY_NOW` `SALE_SEASON_ACTIVE`; upcoming sourced season → `WAIT_UNTIL` `SALE_SEASON_UPCOMING`; unsourced seasons are ignored; active window → `BUY_NOW` `OFFER_WINDOW_CURRENT`; future window → `WAIT_UNTIL` `OFFER_WINDOW_NEXT`; no signal → `UNKNOWN` `NO_SIGNAL`; unknown/unservable offer → 404 | `TimingRulesTest` (fixed clock), `OfferTimingResourceIT`; `./gradlew.bat test --tests "*TimingRulesTest"`; `./gradlew.bat integrationTest --tests "*OfferTimingResourceIT"` |
| AC4  | Public timing GET is in `PUBLIC_GET_PATTERNS`; generated entity routes stay admin-only                                                                                                                                                                                                                                                                                                        | `ApiAccessControlMatrixIT` / `SecurityConfigurationTest`; gateway `MfgPublicBrowseSecurityIT`                                                                               |
| AC5  | `GET /api/me/calendar` returns month seasons, offer occurrences (dated + recurring weekday/time, month-boundary clamped, no duplicates) with timing answers, and the resolved user's occasions only; filters by radius, freshness, CORE/ACTIVE and user's cards; invalid input 400; missing identity 401                                                                                      | `CalendarOccurrencesTest`, `MeCalendarResourceIT`; `./gradlew.bat integrationTest --tests "*MeCalendarResourceIT"`                                                          |
| AC6  | Occasion CRUD (POST/GET/PUT/DELETE) works for resolved anon/JWT identity, isolates ownership, rejects invalid input, deletes items + commitment, and existing merge re-keys occasions; non-OCCASION commitments are untouched via occasion endpoints                                                                                                                                          | `MeOccasionResourceIT`; `./gradlew.bat integrationTest --tests "*MeOccasionResourceIT"`                                                                                     |
| AC7  | Schema migration adds `sale_season` source fields + unique key and `commitment.title` with rollback; generated entity/DTO/mapper and public sale-season view expose new fields                                                                                                                                                                                                                | `SaleSeasonPublicResourceIT` / `PublicCatalogueResourceIT` + migration ITs; `./gradlew.bat integrationTest --tests "*SaleSeason*"`                                          |
| AC8  | Calendar UI shows month grid/agenda with seasons, recurring/dated offer occurrences, timing badge, and occasions; supports month navigation, city/radius filter (50 km default), create/edit/delete occasion; every string has en + ar-ly keys; accessible/RTL/responsive                                                                                                                     | `npm run webapp:test --workspace mfg` (calendar Vitest specs incl. i18n parity), Cypress `calendar.cy.ts`; `npm run webapp:test --workspace gateway`                        |
| AC9  | Gateway wiring loads `mfg/calendar` and routes `mfg/calendar/*` before `mfg/*`; MFG expose `./calendar` exists                                                                                                                                                                                                                                                                                | `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`; gateway tests                                                                                               |
| AC10 | No synthetic price history / invented offers; archived timeline untouched; generated layers not regenerated; diff formatting clean                                                                                                                                                                                                                                                            | code review + `SeedDriftGuardTest` + `git diff --check`; Prettier on changed files                                                                                          |

## Testing and delivery

- **Backend unit tests (no Docker):** pure `TimingRulesTest` and `CalendarOccurrencesTest`, plus seed contract tests and existing unit suite (`./gradlew.bat test --tests ...` from `mfg/`; repo command `npm run backend:unit:test --workspace mfg`).
- **Backend integration tests (Docker/Testcontainers):** `SaleSeasonImportServiceIT`, `OfferTimingResourceIT`, `MeOccasionResourceIT`, `MeCalendarResourceIT`, updated `PublicCatalogueResourceIT`/`ApiAccessControlMatrixIT`; repo command `npm run backend:integration:test --workspace mfg` or targeted `./gradlew.bat integrationTest --tests ...`.
- **Frontend unit:** Vitest specs under `modules/calendar/` and updated `OfferDetail` spec; `npm run webapp:test --workspace mfg`; gateway wiring spec `npm run webapp:test --workspace gateway`.
- **E2E (optional, stack needed):** `mfg/src/test/javascript/cypress/e2e/calendar.cy.ts` (anonymous calendar load, month navigation, city/radius filter, create/edit/delete occasion, timing badge on offer detail); `npm run e2e:headless --workspace mfg -- --spec "src/test/javascript/cypress/e2e/calendar.cy.ts"`. E2E is run when the stack is available; it is not a local finishing gate per `AGENTS.md`.
- **Delivery order:** tasks in `docs/superpowers/plans/2026-12-25-mfg-calendar-timing.md` are independently testable, TDD-ordered: seed contract/data → migration/fields → sale-season importer → timing engine/endpoint → occasions API → calendar query/endpoint → frontend API/slice → frontend UI/i18n → gateway wiring → e2e/verification. PR CI is the finish verifier; integration tests are run for the migration/importer/API work per repo guidance.
- **Eval seeds / thresholds:** none — this slice adds no prompts, skills, `AGENTS.md`, router presets or eval changes.

## Rollback and observability

- **Migration rollback:** `20261225090000_mfg_calendar_timing.xml` has a full `<rollback>` dropping the new unique index and the added columns; existing data in existing columns is untouched. No applied changeset is edited.
- **Importer rollback/forward recovery:** upsert by stable `season_key`; re-importing the previous curated CSV restores row values; invalid rows are rejected without touching existing rows. Import reports row counts/rejections in logs/admin response.
- **Timing/calendar APIs are additive:** no existing endpoint payload is removed; `SaleSeasonView` only gains fields; `CommitmentView` gains `title`; `SecurityConfiguration` only adds one public GET pattern. Existing `OfferNearbyResource` behavior is unchanged.
- **Observability:** existing Spring logging/metrics patterns; import report logs rows read/created/updated/rejected; calendar/timing errors use standard problem responses (400/401/404). No new infrastructure.
- **Operational note:** seed import/curation remains run via the existing admin import endpoint or `mfg.import.dir` runner; applying the migration to a live dev database is an owner-gated action.

## Builder calls (recorded as builder decisions, not owner decisions)

- Reuse `OfferConfidence` enum for sale-season `confidence` (values already HIGH/MEDIUM/LOW; frontend enum translations exist) rather than adding a duplicate enum.
- Add nullable `title varchar(160)` to `commitment` for occasion labels; no separate occasion table/entity.
- Occasions endpoint path `/api/me/occasions`; calendar endpoint path `/api/me/calendar`; both identity-resolved under `/api/me/**`, no new gateway security rule.
- Calendar radius parameter is named `radius` (metres, default `50000`, clamped 1000–50000) matching `OfferNearbyResource` naming; month parameter `month=YYYY-MM` (default current `Asia/Riyadh` month).
- Calendar offers include nearby branch offers and `ONLINE` offers; offers with no `OfferWindow` rows are omitted from the month grid.
- Timing endpoint path `/api/public/offers/{id}/timing`; `evaluatedOn` included so UIs/tests can display the evaluation date.
