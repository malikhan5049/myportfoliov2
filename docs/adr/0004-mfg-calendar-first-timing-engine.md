# ADR-0004: MFG timing answers use the calendar-first signal ladder

Status: Proposed
Date: 2026-12-25
Decision owner: Repository owner (solo developer)
Related: Issue #69, `docs/superpowers/specs/2026-12-25-mfg-calendar-timing-design.md`, `docs/superpowers/plans/2026-12-25-mfg-calendar-timing.md`, `docs/superpowers/specs/2026-12-12-mfg-design.md` (G2, D8, D13)

## Context

MFG's design (G2, D8) requires every offer to answer **now or later** with a reason and confidence, using a signal ladder: Saudi sale seasons, the offer's own recurrence, then observed price history only where ≥90 days of real first-party history exist. The observed-price rung has no data source for Saudi Arabia today, and the design explicitly forbids inventing price history or presenting synthetic series as real (D8, D13).

Existing foundations:

- `SaleSeason` exists as a generated entity with public read endpoints, and the seed contract says `sale-seasons.csv`'s contract activates in Plan 4. The draft has 7 rows and 4/7 lack `source_url`; the design rule is that no `SaleSeason` may drive a "wait until" answer without a populated `sourceUrl`.
- `OfferWindow` stores `validFrom`, `validTo`, `daysOfWeek`, `startTime`, `endTime`, `timezone`. Plan 3a.5 settled that weekday/time-of-day windows are informational only for eligibility, not enforced as availability.
- No sale-season importer exists; the seed importer boundary is `OfferImportService` with advisory-lock serialization, transactional row application and existing admin/CLI triggers.

The decision needed: what a timing answer contains, which signals are authoritative and in what order, how confidence is derived, and how sale-season sourcing is enforced.

## Decision

MFG timing answers are computed **calendar-first** and exposed as a structured public contract.

1. **Answer contract.** `GET /api/public/offers/{id}/timing` returns `{ offerId, answer, waitUntil, reasonCode, seasonKey, seasonNameEn, seasonNameAr, confidence, evaluatedOn }`.
   - `answer` is one of `BUY_NOW`, `WAIT_UNTIL`, `UNKNOWN`; `waitUntil` is set only for `WAIT_UNTIL`.
   - `reasonCode` is one of `SALE_SEASON_ACTIVE`, `SALE_SEASON_UPCOMING`, `OFFER_WINDOW_CURRENT`, `OFFER_WINDOW_NEXT`, `NO_SIGNAL`.
   - The server returns structured fields and the client localizes the one-line reason (no backend message bundle). Unknown or non-servable offers return 404, matching offer detail's servability gate.
2. **Signal ladder.** Evaluate in `Asia/Riyadh`:
   - **Sourced sale seasons first.** Applicable seasons are those with a non-blank `source_url` and a region matching the offer (blank, `KSA`, or the offer's branch city). An active season (`startDate <= today <= endDate`) yields `BUY_NOW` / `SALE_SEASON_ACTIVE`; otherwise the nearest upcoming season (`startDate > today`) yields `WAIT_UNTIL` with that `startDate` / `SALE_SEASON_UPCOMING`. Confidence is the season row's confidence, defaulting to `MEDIUM` only for legacy rows. Unsourced seasons are ignored completely.
   - **Offer recurrence next.** Windows use their own `timezone` (default `Asia/Riyadh`). A window is active when today is within inclusive dates, today's weekday matches `daysOfWeek`, and local time is within `[startTime, endTime)`. An active window yields `BUY_NOW` / `OFFER_WINDOW_CURRENT`; else the earliest future matching window start (within 366 days) yields `WAIT_UNTIL` / `OFFER_WINDOW_NEXT`; confidence `HIGH` for both. Weekday/time windows remain informational for eligibility (no reversal of the Plan 3a.5 decision).
   - **No signal** yields `UNKNOWN` / `NO_SIGNAL` with confidence `LOW`.
   - **Observed price history is dormant.** It is never synthesized, never faked from editorial guesses, and GASTAT CPI is not a rung. The rung can only be added when real first-party history exists.
3. **Sale-season contract activation.** The `sale-seasons.csv` contract is active in Plan 4: `source_url` (HTTP/HTTPS), `last_verified_at` (ISO date), `confidence`, dates, region and key/name are required and enforced by the sale-season importer; all 7 seed rows are curated with real public source pages and byte-identical mirror. The importer upserts by stable `season_key` under the existing import advisory lock and rejects invalid rows; it adds no scheduler or alternate write path.
4. **Schema.** `sale_season` gains nullable `confidence`, `source_url`, `last_verified_at`, `notes` and a unique key index; the public sale-season view carries `confidence`, `sourceUrl`, `lastVerifiedAt`. Timing itself needs no new table.

## Consequences

### Positive

- Timing ships honestly today with only sourced editorial seasons and existing recurrence data — no fabricated discount claims or price series.
- One fixed answer shape (`buy now` / `wait until <date>` / `unknown` + reason + confidence) can be rendered consistently in `en` and `ar-ly` and tested deterministically with a fixed clock.
- The `source_url` gate is enforced in two layers (importer rejects unsourced seed rows; the engine ignores any unsourced stored row), satisfying D7/D8/D13.
- Recurrence is used as a timing signal and calendar display without changing browse eligibility semantics settled in Plan 3a.5.

### Trade-offs and risks

- Wait-until can point months ahead (nearest upcoming season) because there is no arbitrary horizon; this is intentional calendar-first behaviour but may feel conservative when an offer is currently available.
- Seeded `offers.csv` has no weekday/time windows today; recurrence is exercised by fixtures until real curated windows exist, and no seed windows are invented.
- Adding source columns to the existing generated `SaleSeason` entity/DTO/mapper touches generated layers; this follows the Plan 3a.5 precedent and keeps columns nullable for existing dev rows.
- The timing endpoint is public and adds one entry to `PUBLIC_GET_PATTERNS`; the offer servability gate and access-control matrix test keep generated admin endpoints protected.

### Mitigations

- Fixed-clock unit tests cover active/upcoming/unsourced seasons, timezone and weekday/time windows, month boundaries and unknown fallback.
- `SaleSeasonSeedContractTest` + `SeedDriftGuardTest` guard data and mirror integrity; importer ITs cover rejection and idempotent upsert.
- The changelog is forward-only with a full `<rollback>`; applying migrations to a running database remains owner-gated.

## Alternatives considered

- **Price-history-first timing.** Rejected for v1: no legitimate source exists for `amazon.sa` and first-party history needs months of observation (design D8).
- **Free-text reason from the backend.** Rejected: no backend message bundle exists in `mfg`, and `en`/`ar-ly` are client bundles.
- **Enforce weekday/time windows as eligibility.** Rejected: reverses the Plan 3a.5 owner decision; this ADR only uses them as a signal/display.
- **Return `unknown` whenever no active season exists.** Rejected: leaves offers with no recurrence signal unexplained and ignores sourced future seasons; D8 expects `wait until` from a sourced upcoming season.
- **Separate sale-season scheduler or Liquibase seed fixture.** Rejected by `mfg/AGENTS.md` import rules; reuse the existing lock/triggers.

## Follow-ups

- Once real first-party price observations exist (≥90 days), evaluate adding the observed-price rung in a future plan/ADR without assuming it exists today.
- Curate real `OfferWindow` weekday/time windows through the normal offer import process when source pages support them; never add invented seed windows.
- Owner review/acceptance of this ADR (status remains `Proposed` until the owner accepts).
