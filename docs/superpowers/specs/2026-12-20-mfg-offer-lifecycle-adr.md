# ADR — MFG offer lifecycle governance (Plan 3a.5)

**Date:** 2026-12-20
**Status:** Accepted
**Slice:** 3a.5 — Offer lifecycle foundation
**Amends:** `docs/superpowers/specs/2026-12-12-mfg-design.md` (D7 and the Plan 3a.5 backlog) and `mfg/AGENTS.md` § Data import

## Context

The offer pipeline built in Plan 2 and the consumer browse surface built in Plan 3a serve a curated snapshot: offers enter only through an admin endpoint or a manual `--mfg.import.dir` runner, `EXPIRED` is computed at read time from `offer_window`, and provenance (`source_url`, `last_verified_at`) is checked at write time only. That is honest for a one-shot hand-curated dataset but cannot support continuous use:

- no automated ingestion exists, so an offer stays visible until someone runs an import;
- an offer with no window or an open-ended `valid_to` is servable forever, however stale its `last_verified_at`;
- withdrawal is a status flip with no timestamp, and there is no record of when or why a status changed;
- the per-offer upsert + child replacement was not atomic and concurrent imports were not serialized.

The Plan 3a.5 slice is the point where the continuous-lifecycle layer lands. That means three rules recorded in the design and in `mfg/AGENTS.md` — "never a schedule", "freshness is a write-time guarantee only", and "`EXPIRED` is never written to `status`" — have to be revised deliberately rather than drifted around. This ADR is that decision.

## Decision

The following rules are adopted for `mfg`:

1. **Scheduling is allowed through the DB-locked hourly job.** `OfferLifecycleScheduler` runs an hourly lifecycle job (`mfg.lifecycle.cron`, default `0 0 * * * *`) against the file-drop CSV as the first automated source (`<mfg.lifecycle.drop-directory>/offers.csv`, hourly default). File drops are handed off atomically: the scheduler ingests `offers.csv` only when the ready marker `offers.csv.ready` exists as a regular file; after a `SUCCEEDED` ingestion it deletes the marker (keeping `offers.csv`), and on `FAILED` or error it keeps the marker for the next retry. The admin endpoint (`POST /api/admin/offers/import`) and the `--mfg.import.dir` runner remain; no other import or write path is added.
2. **Import lock + per-offer transaction.** `OfferImportService.importOffers` holds a PostgreSQL advisory lock for the whole run, and the offer upsert + child replacement (`offer_window`, `eligibility_rule`) is one transaction per offer. Reconciliation holds the same import advisory lock around its transaction so it never races an import.
3. **Read-time freshness TTL of 7 days for CORE offers.** Every CORE serving query requires `last_verified_at >= now UTC - freshness-ttl-days` (default 7, `mfg.lifecycle.freshness-ttl-days`), so a no-window or open-ended `valid_to` offer is not eternal.
4. **Materialized `EXPIRED` / `withdrawn_at`, with read-time `EXPIRY_FILTER` retained as display safety net.** Reconciliation writes `status = EXPIRED` and `expired_at` for an `ACTIVE` offer only when it has at least one window and all windows are in the past, and stamps `withdrawn_at` on `WITHDRAWN` rows that lack it. The shared read-time `EXPIRY_FILTER` stays on the serving queries.
5. **Append-only `offer_status_history`.** Every status transition is recorded as `(offer_id, from_status nullable, to_status, reason, occurred_at)` in UTC; rows are never updated or deleted, and reactivation clears `expired_at` / `withdrawn_at` while recording the transition.
6. **Soft archive only.** No `offer` row is deleted, and there is no separate archive table or purge in this slice.
7. **Weekday/time windows are informational.** Weekday and time-of-day window fields are served as information only in 3a.5; enforcement and UTC vs Asia/Riyadh semantics stay P1.
8. **Single replica PostgreSQL advisory locks.** Serialization uses PostgreSQL session advisory locks only; no ShedLock, Quartz or leader election yet, matching the single `mfg` replica / demo-scale decision.
9. **Hourly file-drop CSV is the first automated source.** Real affiliate/partner/card-network feeds remain P1 behind the existing `SourceAdapter`.
10. **Runner exits 0 on withdrawal-only success.** `OfferImportRunner` exits 0 when it imported or withdrew at least one offer and 1 only when it changed nothing or threw.

## Superseded rules

| Earlier rule                                                                                                   | Where recorded                                               | Revised to                                                                                                     |
| -------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------- |
| "Never a schedule" — one run trigger, the admin endpoint plus the `--mfg.import.dir` entry point               | `2026-12-12-mfg-design.md` D7; `mfg/AGENTS.md` § Data import | The scheduler's DB-locked hourly lifecycle job is a third allowed trigger                                      |
| "Freshness is a write-time guarantee only" — no search predicate filters on `source_url` or `last_verified_at` | `2026-12-12-mfg-design.md` D7; `mfg/AGENTS.md` § Data import | `source_url` stays write-time; CORE serving queries add the read-time freshness TTL on `last_verified_at`      |
| "`EXPIRED` is computed from `offer_window` at read time and is never written to `status`"                      | `mfg/AGENTS.md` § Data import; design D7                     | Reconciliation materializes `EXPIRED` / `expired_at`; read-time `EXPIRY_FILTER` remains the display safety net |
| "Nothing is deleted"                                                                                           | design D7                                                    | **Kept unchanged** — archival stays soft, no offer row is deleted                                              |

## Consequences

- **Serving stays safe by two layers.** Materialized `EXPIRED` / `WITHDRAWN` rows reflect lifecycle truth, and the read-time `EXPIRY_FILTER` plus the freshness TTL keep a stale or just-expired offer off the public surface even before reconciliation runs.
- **Observability replaces trust.** Each lifecycle invocation is a persisted `import_run` row (status, counts, attempts, error) with rejected rows in `import_rejected_row` and Micrometer counters for ingestion and reconciliation.
- **Operational prerequisites.** `mfg` runs as a single replica for the advisory-lock design to be sufficient; scaling out requires revisiting lock ownership (deferred P2). Freshness TTL is configurable and defaults to 7 days; tests override it because fixed-date seed fixtures would otherwise age out.
- **No consumer contract change.** The browse and detail contracts built in Plan 3a are unchanged; the admin entity surfaces may expose the new nullable lifecycle fields.
- **Deferred.** Hard purge/retention policy, weekday/time-of-day enforcement, real feed adapters, multi-replica scheduling and per-source freshness SLAs remain in the design backlog (P1/P2).

## Owner decisions (2026-12-20)

Settled by the owner on 2026-12-20 for Plan 3a.5:

- **Sources/cadence:** scheduled file-drop CSV, hourly default; real affiliate/partner feeds remain P1.
- **Archived:** soft history only (`expired_at`, `withdrawn_at`, `last_seen_at` + append-only `offer_status_history`); no offer row is deleted, no separate archive table, no purge.
- **Freshness SLA:** 7-day TTL for CORE offers (`mfg.lifecycle.freshness-ttl-days=7`, configurable); no-window / open-ended `valid_to` offers are not eternal.
- **Anonymous browse:** stays anonymous through the gateway via PR #32's GET-only permitAll; no gateway change in this slice.
- **Weekday/time-of-day windows:** informational only in 3a.5; enforcement/UTC-vs-Riyadh semantics stay P1.
- **Scale/dataset:** single `mfg` replica, demo scale; PostgreSQL session advisory locks, no ShedLock/leader election yet; builder/curator maintains demo seed, owner supplies production dataset later.
