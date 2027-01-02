# MFG Deferred Architecture Backlog (P2) — Design

- **Date:** 2027-01-02
- **Status:** Draft — spec-only, no implementation; owner review required for the policy questions below
- **Scope:** `mfg` backend and operations; docs. `gateway` changes are conditional on an owner-approved external API-key requirement.
- **Issue:** `Refs #73` (this document is a design/spec packet; it does **not** close #73)
- **Related:** `Refs #72` (P1 backlog), `Refs #71` and `Refs #52` (data readiness), `Refs #70` (Plan 5 PWA/metering), `Refs #61` (Plan 3b identity/ledger), `Refs #59` (Plan 3a.5 lifecycle), `Refs #66` (lifecycle governance ADR), `Refs #130` (offer-serving Phase 0/1)
- **Based on / amends:** builds on the accepted decisions in `docs/superpowers/specs/2026-12-12-mfg-design.md` and `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`; does not supersede either without owner approval.

## Intent

Turn the five deferred P2 items from the MFG architecture backlog into an implementable, evidence-backed design with explicit owner gates. The preferred approach avoids new infrastructure (no Redis, ShedLock, CDN, or separate worker at this stage), preserves the accepted soft-archive and single-schedule rules, and turns policy choices into small, independently verifiable slices.

**Recommended shape in one paragraph:** keep offers and ledger data indefinitely and add opt-in, bounded housekeeping only for import-run/rejected-row history inside the existing hourly lifecycle pass; add a short-TTL, bounded Caffeine response cache for public nearby/catalogue reads with lifecycle-triggered invalidation; implement soft per-anonymous-key accounting through the existing `usage_event` metering path (observe first, then optional advisory enforcement), while using Keycloak OAuth2 clients rather than bespoke API keys unless an owner-approved external consumer requires otherwise; keep the existing PostgreSQL session advisory lock and single-replica deployment for now (it already prevents duplicate lifecycle passes across instances), adding ShedLock or a separate worker only on an explicit scale trigger; and make dev faker data opt-in while onboarding owner-curated production data through the existing importer contract only.

## Problem / current pain

The P0 lifecycle backbone is implemented and accepted, with P1/P2 items explicitly deferred. Current verified pain points:

1. **Retention/purge is undecided.** The accepted governance ADR keeps soft archive only: no offer row is deleted, no separate archive table exists, and no purge policy is settled (`docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` L28, L56; `mfg/AGENTS.md` L35). Meanwhile operational tables grow: `import_run` and `import_rejected_row` have no retention or cascade delete (`20261220100100_added_import_run_tables.xml` L7–73), and the only current cleanup deletes expired OSM cache rows (`NearbyBusinessRepository.java` L265). This is deliberate for offers but unbounded for operational history.
2. **Hot public reads are not response-cached.** Pagination and search have landed: `/api/offers/nearby` uses a global ranked stream with `offset`/`limit` and `nextOffset`, bounded candidates (`OfferSearchService.java` L79, L179, L536, L785; matching design §6.6.1 L236–243). Phase 0 added in-process TTL caches and single-flight for insights/facets (`OfferInsightsService.java` L45–46; `OfferTaxonomyService.java` L38–39). There is no response cache for the repeated nearby/catalogue GETs, and no new cache tier since Phase 1 (`2027-01-01-mfg-offer-serving-phase1-design.md` L5, L21–33).
3. **Anonymous callers have hard burst protection and account metering, but no per-key soft quota.** `PublicRateLimitFilter` is an in-memory per-IP token bucket (`capacity 60`, `refill 1/s`, idle expiry) with `RateLimit-*` headers and 429 problem+json (`PublicRateLimitFilter.java` L22–27, L75–105; `application.yml` L229–235). Metering already supports soft per-`user_key` quotas over `usage_event` for `map_session`, `place_search`, and `route_search`, with anonymous keys derived as `anon:<token>` from the `mfg_anon` cookie (`MeteringService.java` L50–87; Plan 5 design L36–38, L84–114). There is no anonymous per-key quota for the public read surface and no API-key credential model.
4. **Multi-replica scheduling has not been revisited.** The accepted ADR assumes one `mfg` replica and no ShedLock/Quartz/leader election (`2026-12-20-mfg-offer-lifecycle-adr.md` L30, L47, L60). The code already uses PostgreSQL session advisory locks across instances: `OfferLifecycleService.runOnce` takes `SCHEDULER_LOCK_KEY` with `tryAcquire` and skips when another instance holds it (`LifecycleLockRepository.java` L12–31; `OfferLifecycleService.java` L81–103). ShedLock would therefore duplicate existing duplicate-run protection unless a lease or non-PostgreSQL requirement appears.
5. **Dev and production datasets are not cleanly separated.** Dev loads Liquibase context `dev, faker` (`application-dev.yml` L61–63); prod loads `prod` only (`application-prod.yml` L47–48), but faker fixtures remain in the default dev startup path. Production-dataset ownership is still an open owner TODO (`2026-12-12-mfg-design.md` L558–566); the demo seed is guarded for drift (`SeedDriftGuardTest`, `mfg/AGENTS.md` L38), while production data must enter through the existing importer path, not Liquibase fixtures or direct inserts (`mfg/AGENTS.md` L31).

## Goals

- **G1:** Give the owner a single, citation-backed decision packet for all five P2 backlog items, with explicit recommended defaults and owner gates.
- **G2:** Bound operational data growth without violating the accepted soft-archive rule for offers or the ledger.
- **G3:** Improve hot public nearby/catalogue latency and database load with an in-process cache that is privacy-safe, bounded, invalidated on catalogue changes, and deployable without new infrastructure.
- **G4:** Define soft per-anonymous-key quotas using existing identity/metering primitives, and make an explicit build/defer decision for external API keys.
- **G5:** Define when, if ever, `mfg` needs multi-replica scheduling or a separate worker, and avoid adding ShedLock/worker complexity before a measured trigger.
- **G6:** Make dev faker data opt-in and define a safe production-dataset onboarding path that uses the existing import contract and preserves provenance/license/attribution.

## Non-goals

- Implementing application code, configuration, migrations, tests, or infrastructure in this PR; this is a docs-only design packet.
- Hard-deleting or purging `offer` rows, weakening `offer_status_history`, or changing the accepted soft-archive semantics without a new owner-approved ADR.
- Adding a new scheduled job; the only lifecycle schedule remains the hourly DB-locked `OfferLifecycleScheduler` (`mfg/AGENTS.md` L31; `2026-12-20-mfg-offer-lifecycle-adr.md` L23).
- Adding Redis, Spring Cache, ShedLock, Quartz, a CDN, a cloud queue, or a new deployable in the recommended baseline.
- Collecting raw location history, IP addresses, card secrets, or other sensitive personal data; logging raw latitude/longitude is already forbidden (matching design L1200).
- Redesigning the UI, module-federation wiring, or PWA service-worker caching; Plan 5 already owns the anonymous public-offer PWA cache (`2026-12-26-mfg-plan-5-design.md` L55–77).
- Implementing `place_search`, `route_search`, or `concierge_answer`; those remain future features in Plan 5.
- Provisioning external accounts, paid feeds, or production infrastructure.

## Verified baseline and constraints

| Area                         | Verified fact                                                                                                                                                                                                                           | Evidence                                                                                                                                                                 |
| ---------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Accepted lifecycle decisions | Hourly DB-locked scheduler; import/reconciliation serialized; 7-day CORE freshness TTL; soft archive only; **no ShedLock/Quartz/leader election yet**; single replica assumed                                                           | `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` L23–32, L47, L56–60                                                                                       |
| P2 source wording            | Retention/purge after owner decision; cache hot nearby/catalogue after pagination/search; anonymous quotas/API keys; ShedLock/leader election if multi-replica; worker separation if contention; production dataset + dev faker cleanup | `docs/superpowers/specs/2026-12-12-mfg-design.md` L460–464                                                                                                               |
| Settled owner answers        | Soft archive only; 7-day TTL; anonymous gateway browse; windows informational; single replica with advisory locks; scale/multi-replica/production-dataset timing (Q6) remains open                                                      | `2026-12-12-mfg-design.md` L466–475                                                                                                                                      |
| Pagination/search            | Global ranked stream, `offset` 0..2000, `limit` 1..200, `total`/`hasMore`/`nextOffset`; candidate cap 2,000; Phase 0 TTL caches + single-flight                                                                                         | matching design L236–243; `OfferSearchService.java` L79, L179, L536, L785; `2027-01-01-mfg-offer-search-hotpath.md` L16–17, L24–25, L70–71, L113                         |
| Existing caches              | Caffeine dependency; hand-rolled in-process TTL caches for insights/facets; Overpass cell cache + 7-day stale retention; no Redis/Spring Cache                                                                                          | `mfg/build.gradle` L93; `OfferInsightsService.java` L45–46; `OfferTaxonomyService.java` L38–39; `application.yml` L257–267; matching design L392–419                     |
| Scheduling/locking           | Only `OfferLifecycleScheduler` (`@Scheduled` hourly); lifecycle and season import share PostgreSQL session advisory locks; skip when try-lock is already held                                                                           | `OfferLifecycleScheduler.java` L17–27; `LifecycleLockRepository.java` L24–31; `OfferLifecycleService.java` L81–103; `mfg/build.gradle` L73–98 (no ShedLock/Quartz/Redis) |
| Metering/identity            | Soft `user_key` quotas over `usage_event` (UTC month, credits, no hard transaction); anonymous key from `mfg_anon` cookie; `GET /api/me/entitlements`, `POST /api/me/usage`; hard per-IP token bucket remains for public GETs           | Plan 5 design L36–38, L84–114, L121–145; `MeteringService.java` L50–87; `PublicRateLimitFilter.java` L22–105                                                             |
| Public endpoints             | `GET /api/offers/nearby`, `GET /api/public/offers/{id}`, `GET /api/public/offers/taxonomy`, admin-only `POST /api/admin/offers/import`; no admin retention/API-key endpoints                                                            | `OfferNearbyResource.java` L45, L95; `OfferDetailResource.java` L24, L37; `TaxonomyResource.java` L19, L30; `AdminOfferImportResource.java` L50                          |
| Schema/data                  | `offer` has status/expiry/withdraw/last-seen fields, no archive/deleted column; `import_run`/`import_rejected_row` unbounded with no cascade; insights snapshot is upserted per scope; no API-key/retention schema exists               | `Offer.java` L77–79, L139–146; `20261220100100_added_import_run_tables.xml` L7–73; `20270101120000_offer_insights_snapshot.xml`; `master.xml` L14–56                     |
| Seed/profiles                | Dev Liquibase contexts include `faker`; prod uses `prod` only; demo seed copied byte-identically from `docs/superpowers/specs/2026-12-13-mfg-seed/`; production dataset owner TODO open                                                 | `application-dev.yml` L61–63; `application-prod.yml` L47–48; `mfg/AGENTS.md` L31, L35, L38; `2026-12-12-mfg-design.md` L558–566                                          |

Repo constraints that apply to every implementation slice:

- Never edit `mfg.jdl` or regenerate the app; new entities use `jhipster entity` generation if an entity is required, and new Liquibase changelogs are date-prefixed and registered in `master.xml` (`AGENTS.md` root; `mfg/AGENTS.md` L15, L45).
- No new schedule and no direct insert/fixture path for offers; only `OfferImportService` triggers (`OfferImportService` admin, CLI runner, or the hourly lifecycle pass) may ingest (`mfg/AGENTS.md` L31).
- Timestamps are naive UTC; SQL must compare with `now() AT TIME ZONE 'UTC'` (`mfg/AGENTS.md` L46).
- `TechnicalStructureTest` enforces the bounded-context dependency direction (`mfg/AGENTS.md` L10, L42–47).
- No card secrets ever (`mfg/AGENTS.md` L51); no raw latitude/longitude logging (matching design L1200); no billing/checkout or external account provisioning.
- Boot 4.1 property names matter (`AGENTS.md` root); any new `mfg.*` property must be added with real binding metadata and tests, not assumed by analogy.

## Options and trade-offs

### 1. Retention and purge

| Option                                                    | What it does                                                                                                                                                                                                                                                                                                                                                             | Trade-offs                                                                                                                                                                                                        | Verdict                                                                            |
| --------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| **A — Tiered, opt-in operations retention (recommended)** | Never purge `offer` or ledger data. Add configurable cleanup only for bounded operational tables (`import_run` + child `import_rejected_row`, starting at 90 days), run inside the existing hourly lifecycle pass under the advisory lock. Keep existing Overpass cache cleanup (`stale-retention-days: 7`). Make `mfg.retention.enabled: false` the owner gate/default. | Small schema-free code slice; no loss of catalogue/audit history; still needs owner decision on windows and whether any additional table is eligible. Import rows older than the window are deleted permanently.  | **Recommended**                                                                    |
| B — Hard purge offers after a retention period            | Remove old/expired offers and children.                                                                                                                                                                                                                                                                                                                                  | Directly conflicts with the accepted soft-archive decision (`2026-12-20-mfg-offer-lifecycle-adr.md` L28, L56) and risks broken commitment/savings references; requires ADR supersession and legal/privacy review. | Rejected for P2                                                                    |
| C — Separate archive table or cold store                  | Move old offers/status rows to an archive schema/file.                                                                                                                                                                                                                                                                                                                   | Duplicates ownership and makes serving/reconciliation harder; already rejected in the lifecycle ADR; adds migration/ops cost with no current consumer.                                                            | Rejected for P2                                                                    |
| D — Do nothing                                            | Keep unbounded operational tables.                                                                                                                                                                                                                                                                                                                                       | Simple, but `import_run`/`import_rejected_row` grow every hourly run and clutter admin diagnostics; no owner policy exists.                                                                                       | Acceptable only as the initial default until A is approved; not a long-term answer |

**Recommended retention policy:** preserve offers, `offer_status_history`, commitments/savings/ledger, `usage_event`, and current `offer_insights_snapshot` rows by default; only clean `import_rejected_row` then `import_run` after the owner-approved window (proposed 90 days) in child-first order because the FK has no `ON DELETE CASCADE`. Run cleanup after reconciliation/backfill/insights refresh in `OfferLifecycleService.runLocked`, inside the existing scheduler lock, batched and time-bounded; a cleanup failure is logged/metricked and never fails the lifecycle pass. Do not expose a public/admin delete API for retention in the first slice; rely on the scheduler and config. Revisit `offer_observation`/dedupe/taxonomy derived rows and other tables after the S1 inventory, and never delete ledger/accounting rows without a separate owner decision.

### 2. Hot nearby/catalogue response cache

| Option                                                           | What it does                                                                                                                                                                                                                                                                                                                                                                                         | Trade-offs                                                                                                                                                                                                                                                                                                             | Verdict                                    |
| ---------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------ |
| **A — Bounded in-process Caffeine response cache (recommended)** | Cache successful public GET responses in `mfg` with Caffeine (already a dependency), short TTL (proposed 30 s), bounded entries (proposed 500), single-flight on miss, metrics, and explicit invalidation after a successful lifecycle/import pass. Cache `GET /api/offers/nearby` and public offer detail reads; do not duplicate the already cached insights/facets or cache identity/admin paths. | No new infrastructure; fits single replica and current heap budget; per-instance cache only (fine for one replica, stale across replicas until TTL/invalidations); cache keys must be canonical and privacy-safe; TTL permits ≤30 s stale data for admin/CLI imports unless the event invalidation path is also wired. | **Recommended**                            |
| B — Shared Redis / Spring Cache                                  | External shared cache for all replicas.                                                                                                                                                                                                                                                                                                                                                              | Adds a new datastore, deployment, failure mode, and cost; not present in `mfg` today and unnecessary at single-replica scale; would still need cache-key/privacy design.                                                                                                                                               | Defer until multi-replica or measured need |
| C — CDN / edge cache (for example CloudFront)                    | Cache public GETs at the edge/gateway.                                                                                                                                                                                                                                                                                                                                                               | Requires CDN provisioning/cost, invalidation/versioning, cache-control policy, and gateway changes; out of scope and overlaps separate issue #102; not needed to remove DB load for one service.                                                                                                                       | Rejected for P2                            |
| D — Precomputed per-query read model                             | Materialize top query responses in PostgreSQL.                                                                                                                                                                                                                                                                                                                                                       | High cardinality of location/radius/filter combinations; more tables/jobs and invalidation complexity; existing insights snapshot already covers the aggregate read model only.                                                                                                                                        | Rejected for P2                            |

**Recommended cache design:**

- Introduce one small cache component owned by the search/catalogue layer (not a cross-service cache). Configuration sketch (names provisional until implementation):
  - `mfg.cache.responses.enabled: false` in the base profile (tests stay deterministic and cache-free); enable in dev/prod through env (`MFG_CACHE_RESPONSES_ENABLED`, default true in prod after owner review) with a kill switch.
  - `mfg.cache.responses.ttl: PT30S`, `mfg.cache.responses.max-entries: 500`, `mfg.cache.responses.single-flight: true`.
- Cache only deterministic public responses. Eligible initial endpoints: `GET /api/offers/nearby` and `GET /api/public/offers/{id}`. Never cache `/api/me/**`, `/api/identity/**`, `/api/admin/**`, `/api/usage-events/**`, auth failures, or responses with `Set-Cookie`/personalised fields. `/api/public/offers/taxonomy` facets already have a 60 s cache (`OfferTaxonomyService` L38–39), so avoid double caching.
- Cache key = hash of canonical request/query fields and cache version/config fingerprint, including latitude/longitude, radius, filters, `limit`, `offset`, `freshnessTtlDays`, and feature flags. Do not log raw coordinates or keys; metrics label only endpoint and coarse country/grid bucket if needed, consistent with matching design L1200. If identity/cookie variation is discovered in testing, bypass caching for that request rather than keying on user data.
- Invalidate all public response cache entries after the lifecycle pass completes its reconciliation/backfill/insights refresh, inside the same locked path, and on successful admin/CLI import events if the event wiring can be added without violating the bounded-context rule. Short TTL bounds any missed invalidation (for example an import started outside the scheduler).
- Single-flight only in process; on loader/DB error do not cache errors. Do not cache 4xx/5xx responses. Add Micrometer counters/timers for cache requests (`hit`/`miss`/`bypass`/`error`), evictions, and an estimated hit ratio; never log query coordinates.

### 3. Anonymous soft quotas and API keys

| Option                                                              | What it does                                                                                                                                                                                                                                                                                                                                                                                         | Trade-offs                                                                                                                                                                                                                                                            | Verdict                                                      |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ |
| **A — Existing anonymous key + soft metering quota (recommended)**  | Treat the existing `mfg_anon` cookie key (`anon:<token>`) as the anonymous key. Add `nearby_search` (name provisional) to `mfg.metering.features` and record public search usage in `usage_event`; optionally enforce a soft monthly per-key limit for anonymous keys while keeping the hard per-IP token bucket. Start in observe-only mode, then enable advisory enforcement after owner approval. | Reuses identity/metering and `usage_event`; no new schema or credential store; anonymous users without a key still get the existing hard IP burst limit; no protection against a caller clearing cookies (IP bucket remains the backstop). No billing/checkout.       | **Recommended**                                              |
| B — Bespoke API-key issuance for external consumers                 | New `api_key` table, hashed keys, admin issue/revoke endpoints, filter, gateway route review.                                                                                                                                                                                                                                                                                                        | Adds credential lifecycle/security burden, gateway auth interaction, migration, rotation/revocation support and tests; no current external programmatic consumer or owner requirement identified. Auth/identity risk-flagged; would need ADR-0007 and owner approval. | Defer; conditional large slice only if Q4 says yes           |
| C — Keycloak OAuth2 clients/service accounts for external consumers | Use existing gateway OAuth2/JWT resource-server flow; each client gets a client id/subject and normal token auth.                                                                                                                                                                                                                                                                                    | Uses existing auth infrastructure, no bespoke secret table/filter; requires Keycloak admin provisioning and a signed-in/token flow; not suitable for anonymous browser callers, who already use `mfg_anon`.                                                           | Recommended if external programmatic consumers are confirmed |
| D — Replace in-memory rate limiter with a distributed quota service | Shared buckets/limits across replicas.                                                                                                                                                                                                                                                                                                                                                               | Extra infrastructure/cost and complexity; single replica and existing per-IP bucket plus per-key metering suffice for current scale.                                                                                                                                  | Rejected for P2                                              |

**Recommended anonymous quota behavior:**

- Reuse the existing `POST /api/identity/anonymous` + `mfg_anon` cookie path; do not create a new identity mechanism. When a request carries a valid anonymous cookie (or JWT), `IdentityService.resolveUserKey` yields `anon:<token>` (or JWT `sub`); record one metered usage row (`feature`, `cost_units`, `occurred_at`, `user_key`) only when the request reaches the expensive public search path. If no key is present, keep current anonymous public behavior under `PublicRateLimitFilter` (do not persist raw IP and do not require a cookie for browse).
- Add a feature key (proposed `nearby_search`, UTC calendar month, cost unit 1, soft accounting) to `mfg.metering.features`; existing Plan 5 semantics apply: concurrent requests may overshoot by one, credits are derived on read, and no hard transaction/billing exists. Proposed initial anonymous limit: **300 / UTC month per `anon:*` key** (owner to confirm); authenticated users keep existing Plan 5 limits unless the owner extends this quota to them.
- Rollout in two modes: `observe-only` records usage and emits metrics/entitlement views without blocking; then owner-approved **soft enforcement** rejects only uncached expensive searches at the limit with the existing 429 problem+json shape and `Retry-After` to the next UTC month while cached/basic responses may still be served. Do not re-use `RateLimit-*` headers for monthly quota state if both limits are reported; expose state through existing `GET /api/me/entitlements` (and optionally additive response headers only if a client requires them). If the UI surfaces exhaustion, add/use i18n keys in both `en` and `ar-ly` (`mfgBrowse.json` pattern, not hardcoded strings).
- **API keys recommendation:** do not build bespoke API-key issuance in P2 unless the owner confirms an external programmatic consumer that cannot use OAuth2/Keycloak. If confirmed later, the conditional design is: `api_key` schema with unique `key_prefix` (lookup), `key_hash` (SHA-256 of random 256-bit secret), `label`, `owner_sub`, `scopes`, optional `quota_feature`, `created_at`, `expires_at`, `last_used_at`, `revoked_at`; return plaintext once on admin-only creation; store only the hash; admin list/revoke endpoints return metadata only; authenticate a dedicated gateway route/header without bypassing existing security; revoke/rotate and audit; no key in logs. This is a credentialed auth/identity change and must be a separate owner-gated slice with ADR-0007.

### 4. Multi-replica scheduling and worker separation

| Option                                                                                   | What it does                                                                                                                                                                                                                         | Trade-offs                                                                                                                                                                                                                                                                          | Verdict                            |
| ---------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------- |
| **A — Keep PostgreSQL session advisory lock + single API replica for now (recommended)** | Continue using `SCHEDULER_LOCK_KEY`/`IMPORT_LOCK_KEY`; add contention/release tests and operational documentation; allow multiple API replicas only after proving the lock behavior under the deployment shape. Do not add ShedLock. | Zero new dependency/table; advisory lock is already cross-instance and released on session close/crash; only one replica performs the hourly pass (other replicas skip), so no work distribution; readiness/ops should make the lock-skip state visible.                            | **Recommended baseline**           |
| B — ShedLock with JDBC lock provider                                                     | Add ShedLock dependency/table or lock provider around the scheduled method.                                                                                                                                                          | Duplicates existing PostgreSQL advisory-lock behavior; adds dependency, schema, clock/TTL configuration and JDBC/R2DBC wiring; still does not distribute work; worthwhile only if a future worker needs persistent lease/TTL semantics or non-Postgres locking.                     | Defer until a concrete requirement |
| C — Separate `mfg-worker` process/deployable                                             | Run scheduler/ingestion/backfill in a dedicated process while API replicas serve reads.                                                                                                                                              | Isolates heavy scheduled work from API latency and CPU/memory; costs another deployable/health checks, config split, deployment manifests and operations; phase 1 explicitly keeps physical service extraction a non-goal (`2027-01-01-mfg-offer-serving-phase1-design.md` L39–41). | Defer to an explicit trigger       |
| D — Kubernetes Lease / Consul leader election                                            | External leader election for scheduler.                                                                                                                                                                                              | Additional infrastructure/client dependency, not needed with existing PostgreSQL lock and single DB; more failure modes.                                                                                                                                                            | Rejected for P2                    |

**Recommendation:** the code already implements the cross-instance guarantee (`OfferLifecycleService.runOnce` uses `tryAcquire` and skips when held; `LifecycleLockRepository` explicitly documents across-instance serialization). Keep this and add a two-instance contention integration test and lock-skip/held metrics in the early slice. Adopt ShedLock only if the owner needs a persistent lease/TTL beyond PostgreSQL session locks or deploys a non-Postgres backend; adopt a separate worker only if measured lifecycle contention hurts API latency/CPU or the pass routinely exceeds the slow-run threshold. Proposed worker trigger (owner to confirm): lifecycle pass p95 > 5 minutes, or lifecycle CPU/heap pressure causes API p95 degradation, or independent scaling of ingestion and serving becomes necessary. Any separate worker must reuse the same `OfferImportService`/lock ownership and be covered by a new design/ADR; it must not introduce a second schedule or direct insert path.

### 5. Production dataset onboarding and dev faker cleanup

| Option                                                                                                 | What it does                                                                                                                                                                                                                                                                                                                                            | Trade-offs                                                                                                                                                                                                            | Verdict         |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------- |
| **A — Opt-in dev faker + owner-curated production onboarding through existing importer (recommended)** | Remove `faker` from the default dev Liquibase contexts; make it explicit via profile/env when demo fixtures are wanted. Keep demo seed CSVs guarded by `SeedDriftGuardTest`; production data is curated outside the repo by the owner and imported through the existing admin/file-drop/live path with source/license/attribution/freshness validation. | Cleaner dev/prod separation; keeps generator demo fixtures available on demand; requires owner to supply production data (already an open TODO); production import must not become a Liquibase fixture/direct insert. | **Recommended** |
| B — Delete all faker changesets and demo seed                                                          | Remove sample data completely.                                                                                                                                                                                                                                                                                                                          | Risks breaking generated entity screens/tests and removes useful offline demo; still does not solve production dataset onboarding.                                                                                    | Rejected        |
| C — Keep default dev faker and rely on prod profile only                                               | Current behavior.                                                                                                                                                                                                                                                                                                                                       | Dev starts with faker rows by default; harder to detect seed drift or accidental promotion of demo rows; issue explicitly asks for dev faker cleanup.                                                                 | Rejected        |

**Recommended production-dataset path:** keep `application-prod.yml` without `faker`; add a profile/context guard test so prod cannot accidentally include faker. Define an owner onboarding checklist: dataset owner and provenance, license/attribution URLs retained on every row, real `source_url` and UTC `last_verified_at`, CORE floor and city coverage as applicable, source IDs that reconcile correctly, no card secrets, and import through `POST /api/admin/offers/import` or the configured file-drop/lifecycle path (never a new fixture). Run the existing importer into a staging/prod-appropriate database, inspect the import report/rejected rows and freshness exclusions, then promote. S1/S6 add a deterministic contract/preflight check where possible (CSV/timestamp/provenance/license checks; no network calls). Demo seed remains the checked-in calibration/demo set only.

## Recommended approach by backlog item

| Issue #73 item                             | Recommendation                                                                                                                             | Owner gate / default                                                                    |
| ------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------- |
| Retention/purge                            | Tiered opt-in operations retention; 90-day import history; never purge offers/ledger; cleanup inside existing hourly lock                  | Default `mfg.retention.enabled: false`; owner approves windows/enablement (Q1–Q2)       |
| Hot nearby/catalogue cache                 | In-process Caffeine response cache, 30 s TTL, 500 entries, single-flight, lifecycle invalidation, no Redis/CDN                             | Recommended enabled in prod after measurement/kill switch; owner confirms defaults (Q3) |
| Anonymous quotas/API keys                  | Reuse `mfg_anon` key + `usage_event` soft quota; observe-only then soft 429; bespoke API keys deferred in favor of Keycloak OAuth2 clients | Owner confirms limit/enforcement (Q4–Q6); external API keys require Q4=yes and ADR-0007 |
| ShedLock/leader election/worker separation | Keep PostgreSQL session advisory lock; do not add ShedLock now; separate worker only on measured trigger                                   | Owner confirms replica/worker scale triggers (Q7–Q8)                                    |
| Production dataset/dev faker               | Opt-in faker; production data via existing importer and owner contract/checklist                                                           | Owner supplies dataset, license/provenance and timing (Q9–Q10)                          |

## Data model and API sketch

### Existing data and APIs reused

- **No schema migration** is required for the recommended S1–S6 baseline: retention uses existing `import_run`/`import_rejected_row`; response cache is in-memory; anonymous soft quota reuses `usage_event`/metering config. If the metering query chooses a composite index to avoid scanning `usage_event`, add it as an additive, date-prefixed Liquibase changelog after `EXPLAIN` evidence; do not change existing columns.
- **Tables:** `offer` (soft status/expiry/withdraw fields, no purge), `offer_status_history` (append-only), `offer_insights_snapshot` (current per-scope row upserted hourly), `import_run`/`import_rejected_row` (candidate retention cleanup, child first), `usage_event` (`feature`, `cost_units`, `occurred_at`, `user_key`), and existing `business_place`/OSM grid cache cleaned at stale retention.
- **Endpoints unchanged:** `GET /api/offers/nearby` (existing response fields `nearby`, `online`, `unmatched`, `total`, `returned`, `hasMore`, `nextOffset`, `facets`, `applied`), `GET /api/public/offers/{id}`, `GET /api/public/offers/taxonomy`, `POST /api/identity/anonymous`, `GET /api/me/entitlements`, `POST /api/me/usage`; no new public endpoint is required. The only new operational input is configuration.
- **Retention cleanup contract (internal):** load `RetentionProperties` (`mfg.retention.*`) → if enabled, per lock pass call `ImportHistoryRetentionRepository.deleteRejectedRowsBefore(cutoff, batchLimit)` then `deleteRunsBefore(cutoff, batchLimit)` until empty or deadline; metrics only, no API.
- **Response cache contract (internal):** cache wrapper around the public search/detail service call, keyed by a hash of canonical request fields + cache version; skip cache on error/non-200/personalised routes; invalidate through a `PublicResponseCache` seam callable from lifecycle/import completion.

### Conditional API-key schema sketch (only if Q4 = yes, owner-gated)

```text
api_key
  id             bigint PK
  key_prefix     varchar(16) unique not null   -- lookup id, safe to log internally
  key_hash       varchar(64) not null          -- SHA-256 of the one-time secret, never plaintext
  label          varchar(120) not null
  owner_sub      varchar(255) not null         -- Keycloak subject or owner reference
  scopes         varchar(512) not null         -- explicit allowlisted scopes/features
  quota_feature  varchar(64) null              -- metering feature key if applicable
  created_at     timestamp not null
  expires_at     timestamp null
  last_used_at   timestamp null
  revoked_at     timestamp null
```

Conditional admin API sketch (all admin-only): `POST /api/admin/api-keys` (returns plaintext secret once plus metadata), `GET /api/admin/api-keys` (metadata only), `DELETE /api/admin/api-keys/{id}` (revoke). Prefer Keycloak OAuth2 clients/service accounts over this table if external consumers can use normal auth. No plaintext key, raw cookie, or raw location coordinates in logs/metrics.

### Configuration sketch (provisional names; verify bindings in implementation)

```yaml
mfg:
  retention:
    enabled: false
    import-history-days: 90
    batch-size: 500
    max-duration: PT30S
  cache:
    responses:
      enabled: false # enabled per-dev/prod profile with env kill switch after owner review
      ttl: PT30S
      max-entries: 500
      single-flight: true
  metering:
    features:
      nearby_search:
        limit: 300
        cost-units: 1
    anonymous-quota:
      enabled: false
      observe-only: true
      features: [nearby_search]
```

## Privacy, security, and cost considerations

- **Location privacy:** never log raw latitude/longitude, cache keys, or user cookies. Cache metrics use endpoint/coarse country or grid labels only; cache entries expire in memory and are not exposed as an API. Existing Overpass grid/retention rules and matching design L1200 remain authoritative; production Overpass enablement is still an owner decision (matching design §17 L1233).
- **Identity and API keys:** anonymous quotas use the existing opaque `mfg_anon` token and `anon:<token>` key; do not persist raw IPs. If external API keys are ever approved, store only SHA-256 hashes, return plaintext once, support revocation/expiry, enforce admin authorization and tenant scopes, and add a gateway security review. Do not weaken gateway `permitAll` allowlists or generated admin-only rules (`SecurityConfiguration`; `mfg/AGENTS.md` L9). No card secrets, ever.
- **Credential/secret handling:** Keycloak client credentials or API keys must come from environment/secret injection, never committed in the repo, docs, logs, or test fixtures. No new external accounts or paid services are provisioned by this design.
- **Cost:** recommended baseline adds **no managed infrastructure cost**: Caffeine is already in `mfg/build.gradle`, advisory locks use PostgreSQL, cleanup uses the existing hourly lock pass, and profile/test guards are code/docs. Redis/CDN or a separate worker would add infrastructure and operational cost, which is why they are deferred behind explicit triggers. OSM/Overpass stays on the free/public fallback until the owner opts into production usage; paid sources remain out of scope.
- **Data retention/licensing:** preserve attribution/license fields for CC BY/RSS feeds and ODbL obligations for cached OSM places; the existing ODbL retention-limit review remains an owner gate before production Overpass use. Retention cleanup must never delete ledger or offer audit data implicitly.

## Affected areas and ownership

| Area            | Ownership    | Scope                                                                                                                                   |
| --------------- | ------------ | --------------------------------------------------------------------------------------------------------------------------------------- |
| `mfg` backend   | Primary      | Retention/config + lifecycle cleanup call, response cache, metering/quota extension, profile guards, tests/metrics                      |
| `mfg` Liquibase | Conditional  | Additive index only if needed for quota query; `api_key` table only if Q4 approves bespoke API keys                                     |
| `gateway`       | Conditional  | Only an approved API-key route/auth change; no gateway change for recommended anonymous-cookie path (already permitted for public GETs) |
| `mfg` webapp    | Minimal/none | No UI redesign; if quota exhaustion is surfaced, use existing i18n bundles in `en` and `ar-ly`                                          |
| `docs` / ops    | Primary      | This spec; implementation runbooks/checklists and any follow-up plan/ADR; no production dataset in repo                                 |

## Phased implementation plan (small/medium/large slices)

> Implementation is not part of this PR. Each slice below is independently testable and should be planned/delivered separately after the owner answers the gating questions. Sizes are relative t-shirt estimates; auth/identity, database migration, and secrets/config/infra slices keep their risk flags.

### Slice S1 — Small: Baseline guardrails, retention inventory, and contention proof

- **Size:** Small (tests/docs/config baseline; no runtime behavior change to production data)
- **Goal:** Lock in the invariants the P2 work relies on before adding behavior.

**Likely files/areas:** targeted tests under `mfg/src/test/java/...` for profile context/faker guards and lifecycle scheduler lock contention; `mfg/AGENTS.md`/spec references if a documented invariant changes; retention table inventory in the eventual implementation plan.

**Acceptance criteria:**

1. A test asserts `application-prod.yml` Liquibase contexts do not include `faker` and documents the default dev/faker expectation (S2 changes it to opt-in).
2. An integration/unit test proves two concurrent lifecycle calls (separate DB connections/instances where Testcontainers is available) produce at most one executed ingestion/reconciliation pass; the loser returns the existing skip/LOCKED outcome, and releasing/cancelling the winner releases the lock.
3. A documented inventory lists every unbounded/derived table (`import_run`, `import_rejected_row`, `offer_status_history`, `usage_event`, observation/dedupe/taxonomy tables, insights snapshot) with owner/retention status; no table is purged by S1.
4. Targeted backend tests pass; no new `@Scheduled` method is added.

**Verification:** `npm run backend:unit:test --workspace mfg` (targeted test classes); optional `npm run backend:integration:test --workspace mfg` with Docker for the lock test; `npx prettier --check` on changed docs per slice.

### Slice S2 — Small: Dev faker opt-in and production profile guard

- **Size:** Small
- **Goal:** Remove faker sample loading from default dev startup while keeping it available explicitly for demo/test needs.

**Likely files/areas:** `mfg/src/main/resources/config/application-dev.yml` (remove `faker` from default contexts), profile docs/tests, possibly `application-prod.yml` comment/test guard; no production dataset and no new fixture.

**Acceptance criteria:**

1. Default `dev` Liquibase contexts do not include `faker`; explicit opt-in (profile/env documented in the implementation plan) still loads faker fixtures when requested, and tests assert both paths.
2. `prod` contexts never include `faker`; a regression test fails if either default context changes unintentionally.
3. Existing curated demo seed and `SeedDriftGuardTest` are untouched and still pass.
4. No application behavior/API/schema change beyond profile context handling.

**Verification:** targeted profile/context tests via `npm run backend:unit:test --workspace mfg`; `SeedDriftGuardTest`; Prettier check.

### Slice S3 — Medium: Bounded in-process public response cache

- **Size:** Medium (reactive caching/invalidation + metrics/tests; no schema change)
- **Goal:** Serve repeated public nearby/detail reads from a short-TTL, bounded Caffeine cache and invalidate on catalogue updates.

**Likely files/areas:** `mfg` search/catalogue service and config properties; `mfg/build.gradle` already has Caffeine; metrics; `OfferSearchService`/`PublicCatalogueService` cache seam; lifecycle completion invalidation; tests for key canonicalization, TTL, single-flight, bypass routes, invalidation, and no raw-coordinate logging.

**Acceptance criteria:**

1. With `mfg.cache.responses.enabled=true` and a test clock, a repeated eligible `GET /api/offers/nearby` (and detail read) within TTL returns a cache hit without repeating the DB/service work; after TTL it misses and reloads.
2. Cache is bounded (`max-entries`), no caching of errors/non-200/personalised or `/api/me/**`/admin paths; keys do not log raw latitude/longitude; a cache hit/miss/bypass metric is recorded.
3. A successful lifecycle pass (and, if wired, admin/CLI import) clears the public response cache; a mutation without event invalidation is bounded by the 30 s TTL.
4. With the default flag false, existing response payloads/shapes and behavior are unchanged. Targeted backend tests pass.

**Verification:** `npm run backend:unit:test --workspace mfg` (cache/key/invalidation tests; Testcontainers only if exercising the DB path); optional frontend PWA tests are not required because cache is server-side.

### Slice S4 — Medium: Opt-in import-history retention inside the existing lifecycle lock

- **Size:** Medium (repository deletes + lifecycle integration + metrics/tests; no destructive offer policy)
- **Goal:** Bound `import_run`/`import_rejected_row` growth only after owner approval, without adding a schedule or deleting offers/ledger data.

**Likely files/areas:** new `RetentionProperties` and repository queries in `mfg` repository layer, call from `OfferLifecycleService.runLocked` after reconciliation/backfill/insights, tests with Testcontainers for child-first deletion, disabled/flag behavior, cutoff UTC boundary, batch/time budget, metrics; optional admin runbook.

**Acceptance criteria:**

1. With `mfg.retention.enabled=false` (default), no rows are deleted and existing lifecycle behavior is unchanged.
2. With the flag true in a Testcontainers test, rows older than the configured UTC window are deleted child-first (`import_rejected_row` then `import_run`); rows at/after the cutoff and all `offer`/ledger/history rows remain untouched.
3. Cleanup runs inside `OfferLifecycleService` under the existing scheduler advisory lock; a cleanup error is logged/metricked and does not fail ingestion/reconciliation; batch/time limits cap work.
4. Metrics report cleanup success/skip/failure and deleted counts without row contents. Full targeted backend tests (and integration tests with Docker) pass.

**Verification:** `npm run backend:unit:test --workspace mfg`; `npm run backend:integration:test --workspace mfg` for Testcontainers cleanup/lock cases; Prettier/check.

### Slice S5 — Medium: Anonymous soft quota accounting and advisory enforcement

- **Size:** Medium (metering/config/public path; auth/identity risk flag; no schema migration in first pass)
- **Goal:** Count and optionally soft-limit anonymous public search calls per `mfg_anon` key using existing metering, while preserving public browse and hard IP burst protection.

**Likely files/areas:** metering properties/service extension for `nearby_search`, optional anonymous quota properties, public nearby path integration, entitlement/API response/error handling, i18n if UI surfaces exhaustion, metrics/tests; no new table; optional additive index only with query-plan evidence.

**Acceptance criteria:**

1. `usage_event` records usage for eligible keyed anonymous public searches with `user_key=anon:<token>` (or JWT subject) and UTC month attribution; unkeyed requests do not store raw IP and still pass through `PublicRateLimitFilter`.
2. Observe-only mode never blocks requests and exposes quota state through existing `GET /api/me/entitlements`/metrics; enforcing mode returns the agreed 429 problem+json + `Retry-After` only for uncached over-limit searches, with cached/basic responses continuing where designed.
3. Concurrent requests may overshoot by at most the documented soft-accounting tolerance; no billing/checkout; quota configuration and disabled/enabled behavior are tested with a fixed clock.
4. No raw location/cookie values in logs; existing security allowlists and admin-only rules unchanged; targeted backend tests pass.

**Verification:** `npm run backend:unit:test --workspace mfg`; optional Testcontainers test for `usage_event` aggregation; gateway/public route tests only if a header/route changes; Prettier/check.

### Slice S6 — Medium: Production dataset onboarding contract and preflight

- **Size:** Medium (validation/runbook + owner data dependency; no schema/API change)
- **Goal:** Make production dataset onboarding deterministic and separated from demo/faker data using the existing importer path.

**Likely files/areas:** docs/runbook under `docs/superpowers/specs/` or app docs, optional CSV/contract preflight test/CLI helper under `mfg` (offline, no network), `application-prod.yml` guard from S1/S2; owner-curated production CSV kept outside the repo.

**Acceptance criteria:**

1. An owner-facing onboarding checklist documents provenance/owner, source IDs, license/attribution, `source_url`, UTC `last_verified_at`, CORE/city coverage expectations, no card secrets, and the only allowed import triggers (`POST /api/admin/offers/import`, CLI runner, file-drop/lifecycle).
2. A deterministic offline preflight check validates the agreed CSV contract fields (including required provenance/timestamp/license/attribution and rejection of faker/demo markers) or is skipped only when no dataset path is supplied; it runs no live feeds/network and does not commit production data.
3. Production import instructions verify report/rejected rows/freshness exclusions after load; `SeedDriftGuardTest` still guards only the demo seed; no new Liquibase fixture/direct insert path is introduced.
4. Owner supplies dataset and approves/signs off import (owner gate); no external account/secret is created by agents.

**Verification:** targeted backend test/CLI check (`npm run backend:unit:test --workspace mfg` or documented Node/Gradle check), owner staging import report, Prettier/check.

### Slice S7 — Large (conditional, trigger-gated): Multi-replica scheduling hardening or worker separation

- **Size:** Large (auth/ops/infra decision; only after Q7/Q8 trigger)
- **Goal:** Scale scheduling/serving beyond the recommended single-replica baseline only when measured need or owner direction exists.

**Likely files/areas:** if ShedLock is chosen: `mfg/build.gradle`, date-prefixed Liquibase lock table, scheduler/lock tests and metrics; if worker separation is chosen: a dedicated worker process/deployment with `mfg.lifecycle.enabled` split, shared importer/lock ownership, health checks, and a new/updated design/ADR. No second schedule or direct insert path.

**Acceptance criteria:**

1. Owner-approved trigger and ADR/spec update exist before implementation; the accepted governance ADR decision on locking/worker topology is explicitly amended or confirmed.
2. If ShedLock/lease is implemented: migration and test prove at most one pass per schedule across two simulated instances, lock release/recovery, clock/TTL behavior, and no regression to advisory-lock ownership; if worker separation is implemented: API replicas serve reads while exactly one worker performs the locked lifecycle pass, with health/metrics and no duplicate import.
3. Operational runbook documents deployment replicas, lock ownership, rollback/disable path, and cost.
4. Relevant unit/integration tests and build pass; no secrets/infra provisioning by agents.

**Verification:** targeted unit/integration tests with Testcontainers; deployment smoke/readiness checks; Prettier/check.

### Slice S8 — Large (conditional, owner-gated): Bespoke external API keys

- **Size:** Large (auth/identity + database migration + gateway security review; only if Q4 = yes)
- **Goal:** Issue, authenticate, scope, and revoke API keys for external programmatic consumers if Keycloak OAuth2 clients are not viable.

**Likely files/areas:** Liquibase `api_key` changelog (or generated entity via `jhipster entity` if appropriate), hashing/key service, admin-only controllers, auth filter/gateway route change, audit/metrics, security tests; no plaintext secrets stored/logged.

**Acceptance criteria:**

1. Owner-approved ADR-0007 and gateway/mfg security review exist; key creation returns plaintext once and stores only a hash; list/revoke return metadata only; revocation takes effect immediately; expiry/scopes are enforced.
2. Keys never appear in logs/fixtures/responses beyond one-time creation; gateway allowlist changes do not weaken other routes; admin endpoints remain admin-only.
3. Migration, unit/integration tests (including revoked/expired/malformed keys and quota association), and targeted security checks pass; rollback/disable path documented.

**Verification:** targeted unit/integration/security tests (Docker/Testcontainers for migration); gateway route tests; Prettier/check.

## Testing and verification

- **This PR (docs-only):** no application tests, build, migrations, or Docker/Testcontainers are required. Verify formatting of the changed spec with `npx prettier --check docs/superpowers/specs/2027-01-02-mfg-deferred-architecture-p2-design.md` (or repository `npm run prettier:check` after formatting); CI `scope` ignores docs and `validate` checks changed-file formatting and secret scan. Report the actual output in the PR.
- **Future implementation slices:** targeted backend unit tests with `npm run backend:unit:test --workspace mfg`; Testcontainers integration tests with `npm run backend:integration:test --workspace mfg` for lock/retention/migration cases (Docker required); no live feeds in tests; fixtures under `src/test/resources/fixtures/offers/` only. Run CI as the final verifier for PR-bound slices; do not run full suites/builds locally as a finishing gate.
- **Deterministic acceptance mapping:**

| Slice | Primary proof                                                           | Expected result                                                 |
| ----- | ----------------------------------------------------------------------- | --------------------------------------------------------------- |
| S1    | Profile guard tests + two-instance lock contention test + inventory doc | Pass; only one lifecycle pass executes; no new schedule         |
| S2    | Profile/context tests + `SeedDriftGuardTest`                            | Pass; dev default has no faker; prod guard passes               |
| S3    | Cache hit/miss/TTL/bypass/invalidation tests with fixed clock           | Pass; responses unchanged with flag off; no raw coordinate logs |
| S4    | Testcontainers retention test (child-first/cutoff/flag off)             | Pass; no offer/ledger delete; cleanup inside lock               |
| S5    | Metering/quota unit + optional Testcontainers aggregation test          | Pass; observe-only non-blocking; soft 429 contract verified     |
| S6    | Offline contract preflight/runbook + owner staging import report        | Preflight passes; report/freshness checks pass; owner sign-off  |
| S7    | Conditional ShedLock/worker integration test + deployment readiness     | Only one pass, lock recovery/readiness verified (if triggered)  |
| S8    | Conditional key lifecycle/security tests + gateway route tests          | Pass (only if owner approves)                                   |

- **Agent eval seeds / thresholds:** not required for this docs-only design packet; optional later if prompt/router/skill/AGENTS files change.

## Rollout, observability, and rollback

- **Rollout order:** S1 guardrails → S2 faker opt-in → S3 response cache (flag off in base, enable after observing hit rate/DB load) → S4 retention (flag off until owner approves) → S5 quota observe-only, then enforcement on owner approval → S6 production dataset onboarding when owner supplies data → S7/S8 only after explicit triggers/ADR.
- **Observability:** use Micrometer/Actuator/Prometheus already present (`mfg/build.gradle` L73, L95; `OfferSearchMetrics`/`OfferLifecycleMetrics` patterns). Proposed new metrics (names provisional): cache hit/miss/bypass/eviction and loader latency; retention deleted/skip/failure counters and run timer; anonymous quota usage/over-limit/observe counters by feature/key-type only; lifecycle lock-skip counter (existing `LOCKED` ingestion-skip signal); no raw location/user identifiers in labels/logs.
- **Rollback:** all new behavior is config-gated (`mfg.cache.responses.enabled`, `mfg.retention.enabled`, anonymous quota observe/enforce); disabling returns prior behavior immediately. Cache is in-memory (restart/short TTL clears it). Retention deletes only owner-approved operational history (irreversible for deleted rows; keep that window conservative and verified in tests). Profile/faker change rolls back by config/profile only. API-key/multi-replica changes require their own deployment rollback plan and no data deletion rollback for keys unless explicitly designed.

## Open questions for owner (numbered; recommended default for each)

1. **Retention windows and enablement:** Do you approve cleaning only `import_run`/`import_rejected_row` older than 90 days, while preserving `offer`, `offer_status_history`, ledger/savings, and `usage_event` indefinitely? **Recommended default:** yes; ship with `mfg.retention.enabled=false` and enable only after your explicit approval.
2. **Other tables:** Should any other current tables (`offer_observation`/dedupe/taxonomy cache, `usage_event`, `offer_insights_snapshot`) get a retention window now? **Recommended default:** no; classify them in S1 inventory and revisit after at least one real retention cycle or a legal/accounting requirement.
3. **Hot response cache defaults:** Approve in-process Caffeine caching of public nearby/detail GETs at 30 s TTL, 500-entry cap, single-flight, lifecycle invalidation, no Redis/CDN? **Recommended default:** yes; default flag false in base tests, enabled in dev/prod with a kill switch after measurement.
4. **Meaning of API keys:** Are API keys required for external programmatic consumers, or does “anonymous quotas/API keys” mean the existing `mfg_anon` cookie key for anonymous callers? **Recommended default:** interpret as the existing anonymous key; do not build bespoke API keys; use Keycloak OAuth2 clients/service accounts for external consumers when needed.
5. **Anonymous quota limit and mode:** Should anonymous public search use a soft `nearby_search` quota starting with observe-only accounting, and what monthly limit? **Recommended default:** yes; 300 per UTC calendar month per `anon:<token>` key, observe-only first; no raw IP storage; authenticated users keep existing Plan 5 limits.
6. **Exhaustion behavior:** When a keyed anonymous caller reaches the soft quota, should uncached expensive searches return 429 problem+json with `Retry-After`, with cached/basic browse continuing? **Recommended default:** yes; keep the existing 429 shape and add i18n keys in `en`/`ar-ly` only if the UI surfaces it.
7. **Replica and scheduling policy:** Do you plan to run more than one `mfg` replica? **Recommended default:** remain single API replica now; keep PostgreSQL session advisory locks (already cross-instance) and add contention proof; revisit ShedLock only if a concrete lease/TTL or non-Postgres requirement appears.
8. **Worker separation trigger:** When should ingestion/backfill move to a separate worker? **Recommended default:** not now; trigger when lifecycle p95 exceeds 5 minutes or scheduled work causes measurable API p95/CPU/heap contention, and require a new design/ADR plus deployment cost review.
9. **Production dataset owner and timing:** Who supplies the owner-curated production dataset, under which license/provenance, and when? **Recommended default:** owner supplies it outside the repo through the existing importer contract; no demo/faker rows in prod; dev faker becomes opt-in in S2.
10. **Production Overpass/OSM enablement:** Should production use the keyless public Overpass cache under ODbL? **Recommended default:** no change in this design; keep `MFG_NEARBY_OVERPASS_ENABLED=false` until the owner accepts attribution/usage and retention limits from the matching spec.

## ADR impact

No new ADR is required to accept this design packet as a draft. The accepted `2026-12-20-mfg-offer-lifecycle-adr.md` already settles soft archive/no purge (decision 6), single replica/advisory locks/no ShedLock (decision 8), and no second schedule (decision 1); this spec builds on them. If the owner answers Q1/Q2/Q4/Q7/Q8 by superseding any of those decisions (hard purge, bespoke API keys, ShedLock/leader election, or worker separation), create `docs/adr/0007-<short-title>.md` as **Proposed** using the `docs/adr/README.md` template, add it to the README index, and record the supersession; do not edit accepted decision text in place. Implementation plans for approved slices should live under `docs/superpowers/plans/YYYY-MM-DD-mfg-p2-<slice>.md`.

## Design review checklist (advisory)

| Check                                                                   | Result                 | Evidence / note                                                                                                       |
| ----------------------------------------------------------------------- | ---------------------- | --------------------------------------------------------------------------------------------------------------------- |
| Problem, goals, non-goals and baseline facts verified                   | pass                   | Cited paths/lines above; no implementation claims                                                                     |
| Options and trade-offs documented                                       | pass                   | Retention, cache, quotas/API keys, scheduling/worker, dataset options tables                                          |
| Existing accepted decisions respected or receipt of supersession stated | pass                   | Lifecycle governance ADR cited; no hard purge/new schedule; ADR-0007 condition stated                                 |
| Data ownership and privacy/security                                     | pass                   | Existing `mfg` ownership; no raw lat/lon/raw IP/card secrets; API keys conditional                                    |
| Cost and infrastructure                                                 | pass                   | No new managed infra in recommended path; Redis/CDN/worker deferred with costs                                        |
| Acceptance criteria mapped to verification per slice                    | pass                   | S1–S8 slices and table above                                                                                          |
| Owner-gated/risk-flagged items explicit                                 | gap (owners to decide) | Auth/identity, retention policy, DB migration conditional, multi-replica/worker trigger, production dataset ownership |
| Implementation plan written to `docs/superpowers/plans/`                | N/A by design          | This PR is spec-only; slices are proposed and plan files follow owner approval                                        |
| UI direction                                                            | N/A                    | No UI redesign; conditional i18n text only, using `en`/`ar-ly` bundles                                                |

**Owner gates / approvals needed:** answer Q1–Q10 (at minimum Q1–Q6 and Q9 before implementation slices that depend on them); approve any ADR-0007 for superseding decisions; owner supplies production dataset and approves its license/provenance; CI/bot-run approvals follow repository rules. No owner label or `ready-for-agents` action is taken by this design PR.

## References

- Issue: https://github.com/malikhan5049/myportfoliov2/issues/73 (`Refs #73`)
- `docs/superpowers/specs/2026-12-12-mfg-design.md` — P2 backlog L460–464; owner questions L466–475; serving/perf L508–513; owner TODOs L558–566
- `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` — accepted lifecycle governance decisions
- `docs/superpowers/specs/2026-12-26-mfg-plan-5-design.md` — metering/quotas/entitlements, PWA cache policy, deferred limits
- `docs/superpowers/specs/2026-12-29-mfg-offer-matching-taxonomy-browse-design.md` — pagination §6.6.1, Overpass cache/rate limits §7.8, config/observability §15, open questions §17
- `docs/superpowers/specs/2027-01-01-mfg-offer-serving-phase1-design.md` — Phase 0/1 hotpath, snapshot, resilience, non-goals
- `docs/superpowers/plans/2027-01-01-mfg-offer-search-hotpath.md` — Phase 0 cache/candidate contracts
- `docs/superpowers/plans/2027-01-01-mfg-offer-serving-phase1.md` — Phase 1 snapshot/reliability contracts
- `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` and `docs/superpowers/specs/2026-12-13-mfg-seed/` — seed contract and demo dataset
- `docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md`, `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md` — data readiness and live-source context
- `docs/adr/README.md` — ADR format/index for conditional ADR-0007
- `mfg/AGENTS.md` — data import, scheduler, Liquibase, seed, security rules
- Code/config references: `mfg/src/main/java/com/okta/developer/mfg/service/lifecycle/OfferLifecycleScheduler.java`; `.../OfferLifecycleService.java`; `.../repository/LifecycleLockRepository.java`; `.../service/search/OfferSearchService.java`; `.../service/search/OfferInsightsService.java`; `.../service/taxonomy/OfferTaxonomyService.java`; `.../service/metering/MeteringService.java`; `.../web/filter/PublicRateLimitFilter.java`; `mfg/src/main/resources/config/application.yml`; `application-dev.yml`; `application-prod.yml`; `mfg/src/main/resources/config/liquibase/master.xml`; `20261220100100_added_import_run_tables.xml`; `20270101120000_offer_insights_snapshot.xml`; `mfg/build.gradle`
