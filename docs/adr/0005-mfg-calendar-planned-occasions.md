# ADR-0005: MFG planned calendar occasions reuse Commitment with kind OCCASION

Status: Proposed
Date: 2026-12-25
Decision owner: Repository owner (solo developer)
Related: Issue #69, `docs/superpowers/specs/2026-12-25-mfg-calendar-timing-design.md`, `docs/superpowers/plans/2026-12-25-mfg-calendar-timing.md`, `docs/superpowers/specs/2026-12-12-mfg-design.md` (G5, D6), `docs/superpowers/plans/2026-12-22-mfg-identity-ledger.md`

## Context

G5 requires the month view to show "the user's own planned occasions". The MFG domain model already defines `Commitment` with `userKey`, `kind (PLAN/OCCASION/WATCH)`, `status`, `startsAt`, `deadline`, `city`, `budgetAmount`. Plan 3b delivered identity resolution (JWT `sub` or `anon:<token>`), anonymous key merge and the ledger/commitment endpoints; its merge transaction re-keys `commitment` and `commitment_item`.

There is no dedicated Occasion entity. Owner intake for Plan 4 chose that the month view should let users view, create, edit and remove planned occasions. Today `/api/me/commitments` supports list/create only, `Commitment` has no title, and there is no calendar-scoped query or update/delete path.

The decision needed: whether planned occasions become a new entity/table or reuse the existing identity-owned `Commitment` rows, and what API shape exposes CRUD without weakening ownership or merge semantics.

## Decision

Planned occasions **reuse `Commitment(kind = OCCASION)`** — no new entity or table is added.

1. **Storage.** A planned occasion is a `commitment` row with `kind = 'OCCASION'`, `status = 'ACTIVE'`, and `user_key` resolved through `IdentityService` (so anonymous and signed-in users both work and existing merge re-keying applies automatically).
2. **Label.** Add nullable `title varchar(160)` to `commitment` (generated entity/DTO/mapper and ledger `CommitmentView`/`CreateCommitmentRequest` carry it; existing PLAN/WATCH rows leave it null).
3. **Date mapping.** The occasion date maps to `deadline = date.atTime(23, 59, 59).toInstant(ZoneOffset.UTC)` and responses return an explicit `date` (`LocalDate`) derived in UTC, avoiding browser-timezone day shifts. `startsAt` is creation time in UTC.
4. **API.** Bespoke `/api/me/occasions` endpoints: `GET` (optional `from`/`to` ISO dates), `POST`, `PUT /{id}`, `DELETE /{id}`. Only rows matching the resolved `userKey` and `kind = OCCASION` are visible/updatable/deletable; missing identity → 401; unknown/foreign/non-OCCASION → 404. Invalid payloads (blank title, title > 160, missing date, negative budget) → 400.
5. **Deletion.** `DELETE` removes the occasion's `commitment_item` rows and then the commitment in one transaction; other kinds are never touched through occasion endpoints.
6. **Calendar composition.** `GET /api/me/calendar?month=YYYY-MM&lat=&lon=&radius=` composes the month's sale seasons, servable offer occurrences and the resolved user's occasions in one identity-scoped response. The public offer/season data stays on public endpoints; occasions remain user-scoped under `/api/me/**`.
7. **Generated endpoints stay admin-only.** `/api/commitments/**` remains a generated `ROLE_ADMIN` route; users use the purpose-built `/api/me/occasions` and `/api/me/commitments` endpoints.

## Consequences

### Positive

- Anonymous-first ownership and the Plan 3b merge path (`commitment` re-keying) work for occasions with no merge changes.
- No generator run, no new table, no new cleanup ordering in `TestDataCleaner`; existing `commitment`/`commitment_item` purge order covers it.
- Occasions can later link offer `commitment_item` rows through the existing ledger without a migration.
- Month view gets a single identity-scoped response (`offers`, `seasons`, `occasions`) with consistent 401/400 semantics.

### Trade-offs and risks

- `commitment` mixes plans, occasions and future watchlist rows; queries must always constrain `kind` for occasion endpoints and calendar results.
- Adding `title` edits the generated `Commitment` entity/DTO/mapper; it is a nullable additive column and follows the Plan 3a.5 precedent.
- `deadline` stores an instant while the API exposes a local `date`; tests must pin the UTC end-of-day mapping so timezones do not shift a day.
- Deleting items + commitment must be transactional; a partial delete would orphan items.

### Mitigations

- ITs cover POST/GET/PUT/DELETE, ownership isolation, foreign/non-OCCASION 404s, validation, delete-with-items, 401 without identity, and anonymous create → merge → visible under signed-in subject.
- Migration changelog adds `commitment.title` nullable with a full rollback; `TechnicalStructureTest` keeps SQL in the repository package.
- Calendar integration tests pin month boundaries (first/last day inclusion, adjacent-month exclusion) in UTC/`Asia/Riyadh`.

## Alternatives considered

- **New `PlannedOccasion` entity/table.** Rejected: needs a JHipster entity run, new merge re-keying (Plan 3b merge only re-keys existing tables), new purge ordering, and duplicates budget/city/ownership semantics already on `Commitment`.
- **Client-only/localStorage occasions.** Rejected: breaks anonymous/signed-in identity continuity and merge, and is not visible across devices after sign-in.
- **Extend `/api/me/commitments` with PUT/DELETE only.** Rejected as the primary API: mixes PLAN/OCCASION/WATCH mutation semantics and offers no kind-scoped list/validation; keeping occasion CRUD explicit keeps guards simple (existing `/api/me/commitments` remains unchanged except accepting optional `title`).
- **Reuse `deadline` as an instant sent to the browser.** Rejected: timezone rendering could shift an occasion to the wrong calendar day.

## Follow-ups

- If occasions later grow recurrence or richer metadata, add a dedicated extension/ADR only when the need is real; do not pre-build it.
- Owner review/acceptance of this ADR (status remains `Proposed` until the owner accepts).
