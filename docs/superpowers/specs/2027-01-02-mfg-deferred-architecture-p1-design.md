# MFG Deferred Architecture Backlog (P1) — Design

**Date:** 2027-01-02
**Issue:** #72 (deferred architecture P1; `Refs #72`)
**Status:** Draft for owner review
**Scope:** `mfg` backend, Liquibase schema, lifecycle jobs and `mfg` webapp (admin operations and browse/detail semantics). No other app changes.
**Risk flags:** database migration; secrets/config/infra; module federation/UI (admin operations screen inside the existing `mfg` remote, no new route exposure or shared import change).
**Related:**

- `docs/superpowers/specs/2026-12-12-mfg-design.md` — `## Deferred architecture backlog — Plan 3a.5` (P1/P2 registers)
- `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` — lifecycle P0 owner decisions
- `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md` — issue #108 live-offer backbone (merged, PR #113)
- `docs/superpowers/specs/2026-12-29-mfg-offer-matching-taxonomy-browse-design.md` — issue #115 taxonomy/browse/pagination (closed completed)
- `docs/superpowers/specs/2027-01-01-mfg-offer-serving-phase1-design.md` — issue #130 serving hotpath hardening
- `docs/adr/0004-mfg-calendar-first-timing-engine.md` (Accepted 2026-12-25) — weekday/time windows informational
- `docs/superpowers/archive/mfg-timeline.md` line 107 — 3a.5 final-review deferrals
- Open related issues: #146 (lifecycle reliability, promo-code dedupe, windowless/stale offer retirement), #149 (affiliate/partner offers), #150 (browse radius performance)

## 1. Intent and why

Issue #72 is the P1 production-hardening register for the MFG offer lifecycle. Since the register was written, several P1 capabilities shipped through #108 (live keyless feeds), #115 (matching, taxonomy, pagination, browse redesign) and #130 (serving hotpath bounds). This design reconciles the register against the current tree, retires items that are already delivered, and specifies the remaining P1 work as independently shippable slices so each slice can get its own implementation plan, migration gate and verification.

The target is a live offer catalogue that is operationally trustworthy: offers come from tracked sources with explicit freshness rules, searches handle Arabic and English text without full scans, availability windows have one pinned time semantics, dead sources are detected and retired rather than silently lingering, operators can inspect runs/rejections/offer states, and the test suite proves time-boundary and scheduler behaviour deterministically.

## 2. Goals

- **G1 — Source adapters production-ready.** Extend the `SourceAdapter` seam with keyed-auth configuration, per-source cursors/conditional requests, per-source rate limiting and deterministic-vs-transient retry classification, without adding any provider account or secret to the repo.
- **G2 — Registry administration.** Route registry imports (`card_key`, card products, programmes) through the admin/CLI import path with a DB-backed `card_key` index instead of runtime classpath seed lookup.
- **G3 — Search quality.** Use PostgreSQL `pg_trgm` GIN, `unaccent` and Arabic normalisation for `q` search with the existing ranked nearby response shape.
- **G4 — Temporal windows.** Pin UTC-vs-`Asia/Riyadh` semantics and (subject to owner approval, see Q1/Q2) enforce weekday/time-of-day windows at serving with predictable multi-window behaviour.
- **G5 — Freshness and re-verification.** Per-source freshness SLA, dead-feed detection with safe automatic withdrawal, and a bounded re-verification loop for public offers.
- **G6 — Operations.** Admin-only ops filters (status/tier/expired/stale), persisted admin/CLI import runs and rejections, and lifecycle metrics/alerts contracts.
- **G7 — Contract honesty.** Persist or remove the dropped `Offer.external_id` / `OfferDraft.notes` contract fields with explicit uniqueness/privacy rules.
- **G8 — Test hardening.** Retire the 3650-day test TTL and add deterministic time-boundary, scheduler/cron, cancellation-lock and default-binding tests.
- **G9 — No regression.** `/api/offers/nearby`, `/api/offers/{id}`, `/api/offers/{id}/timing`, `/api/offers/insights` remain backward compatible; no offer row is physically deleted; existing anonymous browse and gateway auth boundaries stay unchanged.

## 3. Non-goals

- P2 items from `2026-12-12-mfg-design.md`: retention/purge, caching hot responses after pagination/search, anonymous quotas/API keys, leader election/worker separation, production-dataset onboarding.
- New microservices, search engines, message brokers, external infrastructure or paid data providers.
- Provider-specific affiliate/partner account onboarding; #149 tracks business onboarding and this spec only builds the framework (`auth`, `cursor`, rate limits, retries). No sign-ups, no spending and no secrets are added by this design.
- Implementing or duplicating #146's immediate lifecycle fixes (stuck `RUNNING` rows, reconciliation independence, promo-code dedupe, windowless offer retirement). This design depends on #146's Phase 0 and reuses its stale-state vocabulary; where overlap exists, #146 owns the fix and this spec only adds the P1 layer on top.
- Physical deletes or `admin` CRUD delete/history bypass extensions.
- Changes to `reactive-mf.jdl`, generated entity regeneration, other apps, or Kubernetes/compose provisioning.

## 4. Verified baseline

Evidence was read from the current checkout at `origin/main` (`c374185`, 2027-01-02).

| #72 P1 item                                                                  | Current state                                                                                                                                                                                                                                                                                                            | Evidence                                                                                                                                                                                                                                                                           |
| ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Real adapters behind `SourceAdapter` (auth, per-source cursor, rate-limit)   | **Partially delivered.** Eight keyless public adapters and `SourceDescriptor` exist; keyed auth, cursors, ETag/Last-Modified and rate-limit respect remain deferred.                                                                                                                                                     | `mfg/src/main/java/com/okta/developer/mfg/service/importer/live/` (`SourceAdapterFactory`, `WebFeedClient`, `FeedHttpClient`, `FeedRedirectPolicy`); `2026-12-29-mfg-real-live-offers-design.md` L144, L258; issue #149 open                                                       |
| Registry import via admin + DB-backed `card_key` index                       | **Not delivered.** `card_key` resolves through `ReferenceKeyIndex` from bundled CSV; admin/CLI report-only.                                                                                                                                                                                                              | `service/importer/ReferenceKeyIndex.java:19-95`; `service/importer/OfferImportService.java:54-55`; `web/rest/AdminOfferImportResource.java:32,44,50-59`                                                                                                                            |
| Pagination/cursor for `/api/offers/nearby` + browse                          | **Delivered by #115.** Global ranked stream with `limit` 1–200, `offset` 0–2000, `total`/`hasMore`/`nextOffset`; browse load-more. No further P1 work; deep keyset cursor deferred.                                                                                                                                      | `web/rest/OfferNearbyResource.java:34,103,150`; `service/search/OfferSearchService.java:62-66,154-180`; `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts:32-37`; `store/browse-slice.ts:52-54,162-170,382-384`; issue #115 closed completed 2027-01-02                    |
| `pg_trgm` GIN + `unaccent` + Arabic normalisation                            | **Not delivered.** Search uses `lower(...) LIKE` on six title/summary/merchant columns; no `pg_trgm`, `unaccent` or GIN extension migration.                                                                                                                                                                             | `repository/OfferCandidateRepository.java:158-168`; no extension migration under `config/liquibase/changelog/`                                                                                                                                                                     |
| Enforce weekday/time windows + UTC vs `Asia/Riyadh` + multi-window semantics | **Not delivered; decision conflict.** `OfferWindow` persists window fields, but ADR-0004 (Accepted) says windows stay informational for eligibility.                                                                                                                                                                     | `docs/adr/0004-...md` L15, L30, L62; `domain/OfferWindow.java`; `service/OfferWindowService.java`; `domain/OfferWindowTest.java`                                                                                                                                                   |
| Re-verification loop + per-source freshness SLA + dead-feed withdrawal       | **Partially delivered.** Hourly scheduler ingests and reconciles; single global 7-day freshness TTL hides stale offers at read time; missing rows withdraw on successful run. No per-source SLA, dead-feed state or `source_url` re-verification. #146 tracks immediate reliability and windowless retirement.           | `config/OfferLifecycleProperties.java:17` (`freshnessTtlDays=7`); `service/lifecycle/OfferLifecycleService.java:27-44`; `mfg/AGENTS.md:29-36`; issue #146 body                                                                                                                     |
| Admin ops filters, persisted import runs/rejections, metrics/alerts          | **Partially delivered.** `import_run` and `import_rejected_row` tables exist and `OfferIngestionService` persists scheduled/file-drop runs; admin endpoint and CLI runner call `OfferImportService` directly and remain report-only. No ops filter endpoints/UI or alert rules. Metrics exist for lifecycle/search runs. | `changelog/20261220100100_added_import_run_tables.xml:7-78`; `service/lifecycle/OfferIngestionService.java:60-119`; `web/rest/AdminOfferImportResource.java:44-59`; `service/importer/OfferImportRunner.java:22-26,52-78`; `OfferLifecycleMetrics.java`; `OfferSearchMetrics.java` |
| Persist/remove `external_id`, `notes`                                        | **Open.** `Offer.external_id` is nullable and persisted but unused by adapters; `OfferDraft.notes` exists but `Offer` has no `notes` column, so it is dropped on import.                                                                                                                                                 | `domain/Offer.java:74-75`; `changelog/20261213031456_added_entity_Offer.xml:50`; `service/importer/OfferDraft.java:65,121,167`; no `offer.notes` changelog column                                                                                                                  |
| 3a.5 deferrals (retry classification, test TTL, test hardening)              | **Open.** Retry uses generic `maxAttempts`/backoff without HTTP-class classification; test profile raises freshness TTL to 3650 days.                                                                                                                                                                                    | `config/OfferLifecycleProperties.java:18-19`; `mfg/src/test/resources/config/application.yml:104`; `OfferFreshnessIT.java:34`; `BranchSpatialRepositoryIT.java:37`; `docs/superpowers/archive/mfg-timeline.md:107`                                                                 |

Verified current constraints:

- Offers enter only through `OfferImportService`; triggers are `POST /api/admin/offers/import`, `--mfg.import.dir` runner and the DB-locked hourly `OfferLifecycleScheduler` (`@Scheduled(cron = "${mfg.lifecycle.cron:0 0 * * * *}")`). Imports are serialized by a PostgreSQL advisory lock; no offer row is deleted; status history is append-only (`mfg/AGENTS.md:29-36`).
- All timestamps are naive UTC; SQL must use `now() AT TIME ZONE 'UTC'` (`mfg/AGENTS.md:46`).
- New Liquibase files are date-prefixed `yyyyMMddHHmmss_description.xml`, registered in `master.xml`, no raw SQL outside changelogs (`mfg/AGENTS.md:45`); internal tables such as `import_run` and `offer_insights_snapshot` are raw-SQL changelogs, while new admin-visible JPA entities must be generated with `jhipster entity` (`AGENTS.md` "Source of truth and entity generation").
- Spring Boot 4.1 property names apply; boot properties are bound via `@ConfigurationProperties` (`config/OfferSourcesProperties.java`, `config/OfferLifecycleProperties.java`).
- Issue #146 opens on lifecycle reliability and windowless/promo dedupe; its design notes state re-verification is a follow-up P1 phase. This spec must not conflict with #146's eventual schema (see Q7/Q8).

## 5. Design decisions

### D1 — Source adapter capability model (G1)

Keep one `SourceAdapter` interface (`descriptor()`, `Flux<SourceRow> fetch()`) and add orthogonal capabilities as configuration/state rather than provider subclasses:

- **Auth config** in `mfg.sources.<sourceId>`: `auth.type` (`NONE`, `API_KEY_HEADER`, `BEARER`, `BASIC`, `OAUTH2_CLIENT_CREDENTIALS`), header name, and **secret references only** (`${ENV_VAR}` placeholders; never literal secret values committed). Secrets are resolved at request time, redacted from logs/metrics/errors, and rotated by changing environment variables without a DB migration.
- **Cursor/conditional state** in new internal table `source_cursor(source_id varchar(128) PK, cursor_value text, etag varchar(512), last_modified varchar(128), updated_at timestamp)`. Adapters receive the previous cursor through a `SourceFetchContext` and return a cursor update only on success. Conditional `If-None-Match`/`If-Modified-Since` returning `304` counts as a successful empty observation (updates `last_observed_at`/freshness eligibility but does not withdraw missing offers).
- **Rate limits** per source: existing `minInterval` becomes a token bucket (`requestsPerWindow`, `window`, `maxBurst`) honoring HTTP `Retry-After` and `429`. All fetches remain bounded by `timeout` and `maxBytes` (`OfferSourcesProperties.SourceConfig`).
- **Retry classification:** transient = network timeout/reset, `408`, `425`, `429`, `5xx` (retry with backoff + jitter, bounded by `maxAttempts`); deterministic = `400`, `401`, `403`, `404`, `422`, schema/parse/validation errors (do not retry the HTTP call; record `FAILED` run and surface the configuration error in ops). Only transient failures increment the source failure streak (D5).
- **Provider onboarding is out of scope:** #149 business/account decisions drive which source IDs get enabled; the framework ships with zero enabled keyed sources.

**Rejected alternative:** one adapter class per provider with bespoke retry/cursor code. It duplicates rate-limit/auth/retry state, bypasses retry classification and complicates tests.

### D2 — Registry import and DB `card_key` index (G2)

Add `card_key_index` (internal table, raw-SQL changelog or generated entity only if exposed as admin CRUD) mapping `card_key varchar(128) PK -> card_product_id bigint NULL, programme_id bigint NULL, issuer/name_en normalised, updated_at`, populated by a first migration/backfill from the existing bundled `card-products.csv` and then only through the admin/registry import path (`POST /api/admin/registry/import` or a registry section in the existing admin import resource) and CLI (`--mfg.import.registry`). `ReferenceKeyIndex` reads the DB index for offer imports; classpath CSV stays only as seed fixture guarded by `SeedDriftGuardTest`. Reject offers whose `card_key` is unknown with a typed rejection row instead of silently skipping.

Admin and CLI imports route through `OfferIngestionService` (or a shared run-recording wrapper) so every trigger produces `import_run` and `import_rejected_row` entries, not only scheduled/file-drop runs.

**Rejected alternative:** keep CSV lookup in classpath. It requires a redeploy for registry updates, cannot be audited, and is inconsistent with the DB-backed registry data.

### D3 — Search normalization and trigram index (G3)

Enable PostgreSQL extensions `pg_trgm` and `unaccent` in a Liquibase changeset (owner migration-apply gate). Add a normalised, immutable search text column or generated expression `offer.search_text` containing normalised `title_en`, `title_ar`, `summary_en`, `summary_ar`, merchant `name_en`/`name_ar`, with a GIN `gin_trgm_ops` index. Arabic normalisation (in application code and/or SQL function) folds: diacritics/tatweel removal, alef variants `أإآٱ -> ا`, `ى -> ي`, `ة -> ه` (for matching only), Arabic-Indic digits to ASCII. `unaccent` handles Latin accents; English is lowercased.

Query path: a single parameterised `search_text % :q_normalized` / `ILIKE` combined with trigram similarity threshold (configurable `mfg.search.trigram-threshold`, default `0.2`), still OR-ranked with existing relevance/source diversity. Keep existing `q` request param and response shape; add a short-query fallback (existing `LIKE` prefix for 1–2 characters because GIN trigram cannot index sub-3-char patterns) and an index-usage integration test (`EXPLAIN` assertion). No external search engine.

**Rejected alternative:** external search engine (OpenSearch/Elastic). Adds an infra dependency and cost for a catalogue bounded by the candidate window; the 7-day freshness and ≤2000-candidate cap make Postgres sufficient.

### D4 — Temporal windows semantics (G4, owner-gated)

**Conflict to resolve:** ADR-0004 (Accepted) explicitly rejected enforcing weekday/time windows as eligibility. Issue #72 still lists enforcement as P1. Per the approval matrix and ADR conventions, reversing ADR-0004 requires an owner-approved superseding ADR (`ADR-0007 — mfg temporal window enforcement`) recorded before implementation. This spec recommends proposing ADR-0007 with the semantics below; if the owner declines, the slice reduces to documentation/timing display only.

Recommended semantics if approved:

- A window is evaluated in its own `timezone` (default `Asia/Riyadh`) as local wall-clock. `valid_from`/`valid_to` remain naive UTC instants (`valid_to` exclusive: `valid_to == now` means expired); `days_of_week` uses ISO-8601 `1=Monday … 7=Sunday`; `start_time`/`end_time` are local `[start, end)` with `end <= start` treated as overnight crossing midnight (or rejected at import — decide in implementation plan; recommend supporting overnight explicitly and pinning tests).
- **No window rows** on an offer = no window restriction (still subject to validity/freshness). **One or more windows** = offer is available if **any** window matches now (OR across windows); each matching window must satisfy its own fields (AND within a window).
- An offer whose windows are all past/inactive is **not servable** for browse/nearby/detail-as-active, but remains in DB with history until reconciliation marks expiry; detail still returns the offer with `currentlyAvailable=false` and its next window occurrence.
- Serving filter is applied in SQL with a pinned `now()` parameter passed from `Clock` (no `now()` scattered per row) and exposed through a feature flag `mfg.features.temporal-window-enforcement.enabled` (default `false` until ADR approval and backfill verification).
- Multi-window detail semantics: response adds optional `activeNow` (boolean) and `nextWindowStartsAt`/`nextWindowEndsAt` (ISO UTC) for active offers; `/timing` remains the authority for buy/wait answers.
- UI: "Available now" / "Starts <local time>" status chip on offer cards/detail, translated in `en` and `ar-ly` (i18n keys, RTL-safe).

**Rejected alternative:** keep windows purely informational. Lowest cost and matches ADR-0004 today, but fails the P1 promise that offers with explicit opening hours do not show as available outside those hours. Rejected unless owner chooses it in Q1.

### D5 — Per-source freshness SLA and dead-feed handling (G5)

Extend source config and persisted source state:

- `mfg.sources.<sourceId>.freshness-ttl-days` overrides the global 7-day default per source (CLI/CSV source inherits global). Freshness predicate uses the offer's source SLA. Persist `source_id` on freshness checks.
- New internal table `source_health(source_id varchar(128) PK, last_success_at timestamp, last_attempt_at timestamp, consecutive_failures int, state varchar(32), degraded_since timestamp, updated_at timestamp)` with states `ACTIVE`, `DEGRADED`, `DEAD`. Update on every lifecycle run: success resets failures and `last_success_at`, sets `ACTIVE`; transient failure increments; deterministic/config failure marks `DEGRADED` immediately for operator visibility; `DEAD` when `now - last_success_at > source freshness SLA` **and** `consecutive_failures >= mfg.lifecycle.dead-feed-failure-threshold` (default 3).
- **Automatic withdrawal:** a `DEAD` source's active offers transition to `WITHDRAWN` (or the stale state introduced by #146) with `offer_status_history` reason `SOURCE_DEAD`, scoped to that `source_id`, only via the existing locked lifecycle pass; no physical delete. Offers hidden earlier by freshness TTL are not resurrected until a successful fetch updates them.
- Failure isolation: one failing source never blocks others or reconciliation (#146 Phase 0 invariant); lock always releases on cancel/timeout.
- **Rejected alternative:** withdraw on first fetch failure. A transient upstream outage would mass-withdraw the whole feed; rejected.

### D6 — Offer re-verification loop (G5, depends on #146)

A bounded re-verification worker runs inside the existing hourly lifecycle pass (no second scheduler owner) over a bounded batch (`mfg.lifecycle.reverify.max-per-run`, default 25; timeout budget; per-host rate limit; reuse `FeedRedirectPolicy`/`SourceUrlPolicy` SSRF and scheme checks):

- Verifies `source_url` (and optionally `deep_link`) with a conditional `HEAD`/bounded `GET` (cap bytes, timeout); checks HTTP 2xx/3xx final status and, where present, promo-code/price markers. Result persisted in `offer_verification(offer_id PK, last_checked_at, last_outcome, http_status, next_check_at, failure_count)` with outcomes `VERIFIED`, `STALE`, `UNAVAILABLE`.
- `VERIFIED` refreshes verification metadata (if it was a genuine offer-page verification; keep `last_observed_at` for feed observation and `last_verified_at` for source-stated dates distinct — do not silently overwrite source-stated dates), resets failures; `UNAVAILABLE` increments failures; consecutive failures over `mfg.lifecycle.reverify.failure-threshold` (default 3) withdraw the offer with history reason `REVERIFICATION_FAILED`.
- Config: opt-in per source `mfg.sources.<sourceId>.reverify.enabled` (default false); never run in tests against live hosts; deterministic fixture HTTP server in ITs.
- Precedence: #146 Phase 1 owns the initial cleaned model; this slice builds on its state vocabulary. If #146 already introduces verification columns, reuse them rather than duplicating tables.
- **Cost/privacy:** verification traffic is bounded (batch size, per-host concurrency 1, no private IP targets, no cookies/credentials logged); respects robots/ToS where applicable; owner enables per source.

### D7 — Admin operations, persistence and alerting (G6)

- **Persistence:** all import triggers (admin upload, CLI runner, scheduled file-drop, configured sources) record `import_run` and `import_rejected_row` through one shared path (D2). Add `trigger` column (e.g. `ADMIN_UPLOAD`, `CLI`, `FILE_DROP`, `SOURCE`) and index `(source_name, started_at)` if missing; retain runs indefinitely for now (retention is P2, see Q9).
- **Admin API** (`ROLE_ADMIN` only, under `/api/admin/ops/**`, consistent with existing admin paths):
  - `GET /api/admin/ops/import-runs?source=&status=&from=&to=&page=&size=` and `GET /api/admin/ops/import-runs/{id}/rejections`
  - `GET /api/admin/ops/sources` (health, state, last success, failure streak, SLA)
  - `GET /api/admin/ops/offers?status=&tier=&source=&expired=true&stale=true&page=&size=` (read-only filters over `offer`/lifecycle columns; no writes)
  - `POST /api/admin/ops/sources/{sourceId}/reverify`? — recommend not adding manual run triggers in this slice; ops can inspect only.
  - Response envelopes reuse existing paging fields (`total`, `hasMore`, `nextOffset` or Spring `Page` shape; pin one contract with contract tests).
- **Metrics/alerts contract** (Micrometer; no new infra provisioning):
  - `mfg.lifecycle.run.duration` (timer), `mfg.lifecycle.source.failure{source,kind}` counter (`kind=transient|deterministic`), `mfg.lifecycle.source.state{source,state}` gauge, `mfg.lifecycle.rejected_rows{source,reason}` counter, `mfg.lifecycle.reverification.outcome{source,outcome}` counter, `mfg.import.run.outcome{trigger,status}` counter, `mfg.offers.freshness_excluded{source}` (existing metric aligned with SLA), `mfg.offers.stale_total{source}` gauge.
  - Alert rules (documented thresholds, e.g. source `DEAD` > 0 for 15 min, lifecycle pass not succeeded in > 2× cron interval, rejection ratio > 10% over 1h) land in repo ops docs/config only if existing observability wiring exists; otherwise document as owner-owned alerting contract.
- **UI direction (admin ops console inside `mfg` remote):** reuse existing administration layout, no new microfrontend route expose; add an "Offer operations" section with a dense, scannable table and filter bar. Tokens: surface `#FFFFFF`/dark `#111827`, ink `#111827`/`#F9FAFB`, boundary `#E5E7EB`, status accent teal `#0F766E` (active), amber `#B45309` (degraded/stale), red `#B91C1C` (dead/rejected), neutral slate `#64748B`. Typography roles: page title (existing heading scale), monospace/tabular numerals for counts/timestamps, body for descriptions. Layout: sticky filter bar (source, status, tier, expired, stale, date range), run list with expandable rejection rows, source-health strip at top; states: loading skeleton, empty ("No runs match"), error with retry. Principles: operational density over decoration, colour always paired with text/icon (not colour-only), keyboard-focusable filters, `en`/`ar-ly` i18n keys for every label, RTL-safe layout, accessible contrast (WCAG AA).

### D8 — Contract fields (G7)

- **`external_id`:** keep and document as source-supplied external identifier reserved for keyed/partner adapters. Enforce uniqueness only when present: partial unique index on `(source_id, external_id) WHERE external_id IS NOT NULL`; import rejects duplicate `external_id` within a source as a validation rejection. Expose in admin DTO only, not public offer cards unless source requires it.
- **`notes`:** currently dropped (`OfferDraft.notes` with no `offer.notes` column). Recommend persisting `offer.notes varchar(1000)` as nullable, sanitised plain text (length cap, control characters stripped, rendered escaped, admin-visible only; never put into public search text or public DTO). If the owner prefers removal (Q4), remove `notes` from `OfferDraft`/CSV contract and seed docs instead — do not leave it silently dropped.
- Migration is additive/forward-only; existing rows get `notes = NULL`, `external_id` stays as-is.

### D9 — Test and verification hardening (G8)

- Replace the 3650-day test freshness TTL (`mfg/src/test/resources/config/application.yml:104`, `OfferFreshnessIT.java:34`, `BranchSpatialRepositoryIT.java:37`) with tests that set offer `last_observed_at`/`last_verified_at` explicitly relative to a fixed `Clock` (or a test-only property of the intended TTL) so tests exercise the real 7-day production rule. Keep a small number of explicit long-TTL tests only where necessary with documented reason.
- Add deterministic tests: exact UTC timestamp assertions on lifecycle transitions/history, `valid_to == now` boundary (expired at equality) and `now < valid_to`, scheduler bean/cron presence and property binding defaults, cancellation/timeout lock release and terminal `import_run` status, default-binding for new properties, Arabic normalisation fixtures (alef/yaa/taa marbuta/diacritics/digits), trigram index plan/IT, window boundary cases (start inclusive, end exclusive, overnight, DST-free Asia/Riyadh fixed offset), source failure classification, dead-feed withdrawal scoping, verification failure threshold.
- Integration tests (Testcontainers) required for migration, SQL search/spatial queries, lifecycle/reconciliation and auth matrix changes; unit tests for pure rules. CI remains the finish verifier; local targeted tests only during implementation.

## 6. Data model and API sketch

Proposed Liquibase changelogs (date-prefixed, additive, one concern per file; dates are placeholders for implementation day):

| Slice | Proposed changelog / schema                            | Notes                                                                                                                               |
| ----- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| S2    | `20270102...offer_external_id_notes.xml`               | partial unique index on `(source_id, external_id) WHERE external_id IS NOT NULL`; `offer.notes varchar(1000)`                       |
| S3    | `...registry_card_key_index.xml`                       | `card_key_index(card_key PK, card_product_id, programme_id, updated_at)`; `import_run.trigger varchar(32)` + index                  |
| S4    | `...offer_search_trgm.xml`                             | `CREATE EXTENSION pg_trgm`, `unaccent`; normalised `search_text` column/generated expression + GIN `gin_trgm_ops`; backfill + index |
| S5    | `...source_cursor.xml`                                 | `source_cursor(source_id PK, cursor_value, etag, last_modified, updated_at)`                                                        |
| S6    | none (uses existing `offer_window`) or index if needed | window enforcement query/index on `(offer_id, days_of_week, start_time, end_time)` only if plans show need                          |
| S7    | `...source_health.xml`                                 | `source_health(source_id PK, last_success_at, last_attempt_at, consecutive_failures, state, degraded_since, updated_at)`            |
| S8    | `...offer_verification.xml`                            | `offer_verification(offer_id PK, last_checked_at, last_outcome, http_status, next_check_at, failure_count)`                         |
| S9    | `...import_run_trigger_index.xml` (if not in S3)       | ops indexes only; no new entity tables                                                                                              |

Config properties (all with safe defaults; new ones fail-safe disabled where network is involved):

- `mfg.sources.<id>.auth.*`, `.rate-limit.*`, `.cursor.enabled`, `.freshness-ttl-days`, `.reverify.enabled`
- `mfg.lifecycle.dead-feed-failure-threshold` (default 3), `.reverify.max-per-run` (25), `.reverify.failure-threshold` (3), `.reverify.timeout`
- `mfg.search.trigram-threshold` (0.2), `.min-query-length` (1)
- `mfg.features.temporal-window-enforcement.enabled` (false)

API/response compatibility:

- Nearby/search: unchanged request params and response shape (`nearby`/`online`/`unmatched`, `total`, `returned`, `hasMore`, `nextOffset`, `facets`), except optional additive fields (`activeNow`, `nextWindowStartsAt`) when temporal enforcement is enabled and the client understands them. No breaking change to existing fields.
- Detail: additive window availability fields only.
- Admin ops endpoints: new, `ROLE_ADMIN`, CSRF/auth per existing admin matrix; negative access tests for anonymous/user roles.
- Errors: existing problem/error shape; rejections typed with stable reason codes (`UNKNOWN_CARD_KEY`, `DUPLICATE_EXTERNAL_ID`, `WINDOW_INVALID`, etc.).

## 7. Privacy, security, cost and operations

- **No sensitive data:** no PAN/CVV/card secrets anywhere (existing mfg rule); `notes` and feed content are untrusted input, length-capped, escaped on render, excluded from public search/DTO; logs redact auth headers, cookies, query tokens and raw coordinates.
- **Secrets:** keyed adapter credentials come only from environment/secret manager via property references; never committed, never logged, never stored in DB or `import_run.error_message`. Any real provider credentials/accounts are owner-provisioned (out of scope; see Q10/#149).
- **SSRF/safety:** re-verification and feed redirects use existing `SourceUrlPolicy`/`FeedRedirectPolicy` (public scheme only, private/loopback targets blocked, bounded redirects); no arbitrary user-supplied URLs; rate limits prevent accidental abuse.
- **Migration gates:** DB migration apply is `Approve-then-act` (approval matrix); implementation PRs ship forward-only changesets with rollback/forward-recovery notes; extensions/schema changes require owner approval before application to a running DB.
- **Cost:** no paid services/keys spend; compute cost is bounded by candidate caps, GIN index size, re-verification batch/time limits and existing hourly single-replica lock; document index/disk cost and `EXPLAIN` verification.
- **Observability/rollback:** feature flags gate temporal enforcement and re-verification; source enablement uses env kill switches; rollback = disable flag/source, forward-only schema retained (no destructive rollback migration); metrics and run history give operators evidence.

## 8. Phased implementation plan (small / medium / large slices)

Each slice is independently reviewable and ships with its own follow-up implementation plan + PR; migration-bearing slices require owner migration-apply approval. Ordering reflects dependencies; parallelisable slices are noted.

### S1 — Test hardening foundation (small)

- **Scope:** retire 3650-day test TTL, add fixed-clock/UTC boundary tests, scheduler bean/cron and default-binding tests, cancellation lock/run finalization tests (coordinate with #146 so they are not duplicated). Add test fixtures for Arabic normalisation and window boundaries ahead of their slices.
- **Files:** `mfg/src/test/resources/config/application.yml`, `OfferFreshnessIT`, `BranchSpatialRepositoryIT`, `OfferLifecycleServiceTest`, `OfferLifecyclePropertiesTest`, `OfferWindowTest`/`CalendarOccurrencesTest`, new focused tests.
- **Verification:** `npm run backend:unit:test --workspace mfg` (targeted classes); integration classes require Docker only if touched.
- **Acceptance criteria:**
  - No test relies on `freshness-ttl-days: 3650` to make offers fresh; freshness tests pass with production 7-day TTL and explicit timestamps/Clock.
  - Exact UTC timestamp, `valid_to == now` expiry boundary, scheduler cron presence and default-binding tests exist and pass.
  - Timeout/cancel path releases the advisory lock and finalises `import_run` (if not already covered by #146, add here; otherwise add regression assertions referencing #146 tests).

### S2 — Contract fields `external_id` / `notes` (small, migration gate)

- **Scope:** D8 migration + import/DTO handling + seed/doc contract update (`2026-12-13-mfg-seed-contract.md` if CSV semantics change), admin-only exposure; if owner chooses remove-notes in Q4, remove from `OfferDraft`/CSV docs instead.
- **Verification:** targeted importer tests, `SeedDriftGuardTest`, migration/schema IT (`OfferSchemaColumnsIT`/`SchemaIndexIT`), `npm run backend:unit:test --workspace mfg`.
- **Acceptance criteria:**
  - `external_id` accepted/persisted, unique per `(source_id, external_id)` when non-null, duplicate produces typed rejection; `notes` either persisted with length/control-char sanitisation and never exposed in public DTO/search, or fully removed from contract with tests proving nothing silently drops.
  - Migration applies cleanly on a fresh and existing DB (Testcontainers) and is registered in `master.xml`.

### S3 — Registry import + DB-backed `card_key` index + unified run persistence (medium)

- **Scope:** D2; `card_key_index` table + backfill; `ReferenceKeyIndex` DB-backed; admin/registry import endpoint and CLI registry flag; route admin/CLI offer imports through run/rejection persistence with `import_run.trigger`.
- **Verification:** unit tests for index resolution/rejection, `ImportContractIT`, `AdminOfferImportResourceIT`, `OfferImportRunnerTest`, `OfferSchemaColumnsIT`, security matrix test for admin endpoint.
- **Acceptance criteria:**
  - `OfferImportService` resolves `card_key` from DB index; unknown keys reject rows with `UNKNOWN_CARD_KEY` and appear in `import_rejected_row`.
  - Admin upload and CLI runner create `import_run` rows with correct `trigger` and rejections; existing scheduled/file-drop behaviour unchanged.
  - Registry import updates `card_key_index` transactionally under the import lock; seed CSV still matches bundled data (`SeedDriftGuardTest`).

### S4 — Search normalisation + `pg_trgm` GIN (medium, migration gate)

- **Scope:** D3; extensions, normalised search text, GIN index, query rewrite with short-query fallback, Arabic normalisation unit tests/fixtures, `EXPLAIN` IT.
- **Verification:** backend unit tests (`ArabicSearchNormalizerTest`, repository/query tests), ITs (`OfferSearchBrowseIT`, `OfferNearbyResourceIT`, new `OfferSearchTrigramIT`), `npm run backend:unit:test --workspace mfg`, optional `backend:integration:test --workspace mfg`.
- **Acceptance criteria:**
  - Queries with Arabic variants (`أحمد`/`احمد`, `قهوة`/`قهوه`, diacritics, Arabic-Indic digits) and English/accented terms return matching offers; 1–2 char queries still work via fallback.
  - GIN index is used on representative `q` queries (IT plan assertion) and results remain compatible with existing filters/facets/source diversity/pagination.
  - Extensions/changelog documented; migration applies cleanly.

### S5 — Keyed adapter framework: auth, cursors, rate limits, retry classification (medium)

- **Scope:** D1; config extensions, `source_cursor` table, conditional requests, token bucket/Retry-After, transient-vs-deterministic retry classification, metrics `mfg.lifecycle.source.failure{source,kind}`; provider adapters remain disabled/unimplemented until #149/accounts.
- **Verification:** unit tests with local JDK `HttpServer` (401/403 no retry, 429 Retry-After respected, 5xx retried with bound, 304 no withdrawal, cursor round-trip, secret redaction), config binding tests, schema IT; ensure no live network in tests.
- **Acceptance criteria:**
  - A source configured with bearer/API-key env reference fetches with redacted logs and no secret in errors; missing secret fails fast with deterministic classification and `DEGRADED` health.
  - Cursor/ETag persists across runs; 304 updates observation freshness without withdrawing offers; 4xx do not retry while transient errors retry ≤ `maxAttempts` and respect rate limits.
  - No keyed source is enabled by default; zero provider accounts/credentials added.

### S6 — Temporal window enforcement (medium, owner-gated ADR-0007 + migration/flag)

- **Scope:** D4; ADR-0007 proposal (supersedes relevant ADR-0004 clause if approved), SQL window predicate in serving with parameterised Clock time and `Asia/Riyadh` semantics, feature flag, additive detail fields, i18n UI chips (`en`/`ar-ly`), tests.
- **Verification:** unit tests for window boundary/overnight/multi-window OR, ITs with fixed clock across UTC/Riyadh day boundary and `valid_to == now`, `npm run webapp:test --workspace mfg`, accessibility/i18n specs.
- **Acceptance criteria:**
  - **Gate:** owner-approved ADR-0007 recorded in Issue/PR before implementation; if declined, slice stops at documentation/timing-display change and no enforcement ships.
  - With flag off, behaviour is byte-for-byte compatible with current serving; with flag on, offers with explicit windows are hidden outside all matching windows and no-window offers stay unrestricted.
  - Multi-window detail shows active-now and next occurrence; all strings translated in `en`/`ar-ly`; RTL-safe.

### S7 — Per-source freshness SLA + dead-feed withdrawal (medium, migration gate, depends on #146)

- **Scope:** D5; `source_health` table, per-source SLA binding/freshness predicate, degraded/dead state machine, scoped auto-withdrawal with history reason, metrics `mfg.lifecycle.source.state`, tests; align with #146 stale-state/windowless ownership.
- **Verification:** lifecycle/schema unit+IT tests (`OfferLifecycleServiceTest`, new `SourceHealthIT`, `OfferFreshnessIT`, `WithdrawalScopeIT`), metric tests.
- **Acceptance criteria:**
  - Freshness predicate uses per-source SLA with global fallback; changing config changes servability without code change.
  - Transient failure increments failures without immediate withdrawal; `DEAD` after SLA breach + threshold withdraws only that source's active offers with history and no physical delete; successful fetch restores `ACTIVE`.
  - One failing/dead source never blocks other sources or reconciliation.

### S8 — Re-verification loop (large, migration gate, depends on S7/#146)

- **Scope:** D6; `offer_verification` table/columns, bounded hourly verification pass with SSRF policy/rate limits/timeout, outcomes, failure-threshold withdrawal, opt-in per source, metrics, deterministic fixture HTTP IT; integrate with #146 Phase 1 rather than duplicating verification fields.
- **Verification:** unit tests for policy/budget/threshold, ITs with local HTTP server (2xx, 404, timeout, redirect to private IP blocked, concurrency/batch cap), lifecycle regression; no live network.
- **Acceptance criteria:**
  - With re-verification disabled (default) zero verification traffic occurs; with enabled source, pass verifies ≤ configured batch, respects per-host limit, and stores outcomes/next check times.
  - Consecutive unavailable results over threshold withdraw affected offers with history reason and metric; a later verified result does not silently resurrect without a fresh re-import.
  - `last_verified_at` source-stated semantics are not overwritten by synthetic verification timestamps (pin field semantics in tests/docs).

### S9 — Admin ops API, persistence completion and alerts (large, migration/index gate; depends on S3/S7/S8)

- **Scope:** D7; admin ops endpoints (import runs/rejections, source health, offer filters), uniform persistence/indexes, Micrometer metrics/alert contract documentation, admin ops UI in `mfg` webapp with i18n/a11y, API access-control tests.
- **Verification:** backend ITs for endpoints and role matrix (`ApiAccessControlMatrixIT`), lifecycle/import tests, `npm run webapp:test --workspace mfg` (Vitest) and targeted Cypress if UI route added; formatting/secret scan via CI.
- **Acceptance criteria:**
  - Admin can filter runs by source/status/date, drill into rejections, see source health and filter offers by status/tier/expired/stale; anonymous and non-admin requests are denied/401/403 as per existing matrix.
  - Admin/CLI/scheduled imports all appear in ops data with correct trigger/status/rejection counts; queries bounded/paginated.
  - Metrics names/tags documented and emitted in tests; alert thresholds documented for owner-owned alerting; UI strings exist in `en` and `ar-ly`, keyboard accessible, states (loading/empty/error) covered.

**Dependency summary:** S1 first (or parallel), S2 independent, S3 then S9, S4 independent, S5 independent, S6 gated on ADR-0007, S7 after #146 Phase 0, S8 after S7, S9 last for ops surface.

## 9. Acceptance criteria mapping and verification plan

| Criterion                                  | Deterministic verification (implementation phase)                                  |
| ------------------------------------------ | ---------------------------------------------------------------------------------- |
| G1 auth/cursor/rate/retry                  | Unit tests with local HTTP server + config binding + schema IT                     |
| G2 registry/DB index + uniform persistence | Importer unit/IT, admin endpoint IT, runner tests, `SeedDriftGuardTest`            |
| G3 Arabic/trigram search                   | Normalizer unit tests, `OfferSearchTrigramIT` with `EXPLAIN`, existing search ITs  |
| G4 window semantics                        | Fixed-clock unit/IT boundary matrix, `OfferNearbyResourceIT`, frontend Vitest      |
| G5 SLA/dead-feed/re-verification           | Lifecycle unit/IT (`SourceHealthIT`, verification HTTP IT), withdrawal scope tests |
| G6 ops filters/runs/metrics                | Admin endpoint IT + access matrix, metric assertions, webapp Vitest                |
| G7 contract fields                         | Schema/IT + import contract tests                                                  |
| G8 test hardening                          | Targeted backend test classes; no 3650-day dependency                              |
| G9 no regression                           | Existing mfg unit/integration suites targeted by touched areas; CI finish verifier |

Repo finish verification follows root `AGENTS.md`: push PR and use `.github/workflows/ci.yml` (`scope` → `validate` changed-file formatting + secret scan → `test` targeted backend/webapp). Integration tests (Docker/Testcontainers) are required for migration, SQL search and lifecycle/auth slices. No application commands are run while producing this spec-only PR beyond document formatting checks.

## 10. Open questions for the owner

Each has a recommended default used in this draft if unanswered.

1. **Window enforcement vs ADR-0004.** ADR-0004 (Accepted) made weekday/time windows informational; issue #72 P1 says enforce them. Do you approve a superseding `ADR-0007` to enforce explicit windows at serving (flag off until verified)? **Recommended default:** yes — enforce only offers with explicit windows, no windows = unrestricted, behind a feature flag; absent approval, S6 ships display/documentation only.
2. **Multi-window detail semantics.** If an offer has several windows, should it be considered available when any window matches (OR), or require all? **Recommended default:** OR for servability; detail lists each window and next occurrence; `activeNow` reflects any match.
3. **Window timezone and boundaries.** Should window weekdays/times be evaluated in each window's own `timezone` (default `Asia/Riyadh`) as local `[start, end)` with `valid_to` exclusive in UTC? **Recommended default:** yes; support overnight windows (`end <= start` crosses midnight) and pin tests.
4. **`external_id` / `notes` policy.** Keep `external_id` (unique per `(source_id, external_id)` when present) and persist admin-only `notes` (`varchar(1000)`, sanitised), or remove both from the contract? **Recommended default:** persist both with the constraints above; never expose `notes` publicly.
5. **Registry source of truth.** After backfilling `card_key_index` from bundled CSV, should runtime offer import stop reading classpath CSV entirely and rely on DB/admin imports? **Recommended default:** yes; keep bundled CSV only for seed/drift tests and initial backfill.
6. **Per-source freshness SLA values.** Should each source get its own `freshness-ttl-days` config (global default 7), and which public feeds (if any) need shorter/longer values? **Recommended default:** per-source override capability with inherited global 7 days; no per-source override changed in this work without a measured need.
7. **Dead-feed threshold and action.** Is failing to fetch a source for its freshness SLA plus 3 consecutive failures the right "dead" trigger, and should that auto-withdraw all its active offers (soft archive, history reason)? **Recommended default:** yes; never withdraw on a single transient failure; keep scraper/CSV sources governed by the same rule only when configured.
8. **Re-verification scope and budget.** Should re-verification be opt-in per source, HTTP status/structured-marker checks only (no redemption/code-use flow), bounded to ~25 offers per hourly pass? **Recommended default:** yes, opt-in per source, budgeted, reusing SSRF/redirect policy; code redemption is a separate future issue.
9. **Import run/rejection retention.** Persist admin/CLI/scheduled runs indefinitely for now and leave purge/retention to P2, or add a bounded retention window in this work? **Recommended default:** persist with paginated queries now; retention/purge stays P2 per existing scope.
10. **Keyed provider secrets and onboarding.** Confirm that credentials enter only via environment/secret-manager references and that no provider accounts are created in this work (business onboarding via #149). **Recommended default:** yes; adapter framework ships disabled with no credentials/accounts.

## 11. Unattended assumptions (owner to confirm)

- **A1:** Issue #72 remains the umbrella P1 deliverable; individual implementation slices will each need their own issue/plan and DB-migration approval, and #146 is assumed to land its Phase 0 lifecycle fixes before S7/S8 depend on it. If #146 changes field/state names, S7/S8 will adapt to that schema instead of introducing parallel concepts.
- **A2:** The 2026-12-29 #115 design's pagination contract (global bounded offset stream, no keyset cursor) fully satisfies #72's pagination item; deep cursor paging remains deferred. If the owner wants keyset pagination beyond offset 2000, add it as a follow-up rather than reopening S1–S9.
- **A3:** Window enforcement cannot be applied without superseding ADR-0004; this spec treats Q1 as an owner-gated decision and defaults to flag-off implementation pending approval.
- **A4:** Admin ops UI stays inside the existing `mfg` remote administration area; if a new route expose is required, implementation must follow module-federation rules (relative shared-mapping paths, route contract tests) and add the `module federation/UI` gate to that slice's plan.
- **A5:** No new external infrastructure (search engine, queue, scheduler process, paid feeds) is introduced; all work stays inside the existing `mfg` service and PostgreSQL/PostGIS instance.

## 12. Design review checklist (self-review, advisory)

- Scope/traceability: **pass** — #72 and related issues/specs/ADRs cited; goals/non-goals/assumptions/alternatives listed; delivered items reconciled with evidence.
- Architecture/boundaries: **pass** — stays in `mfg` modular monolith, no service split, reuses `SourceAdapter`, lifecycle scheduler, internal raw-SQL tables vs generator rule noted.
- Data/migrations/rollback: **pass** — additive date-prefixed changelogs, migration-apply owner gate, forward-only rollback notes, no entity regeneration/JDL edits, no card secrets.
- Identity/security/privacy: **pass** — admin-only ops endpoints with negative tests, SSRF/rate-limit reuse, secrets via env references only, untrusted notes sanitised, privacy/cost section included.
- UI/microfrontends/i18n: **pass** — admin ops UI within existing remote, i18n `en`/`ar-ly`, a11y/RTL/responsive states, no new shared import change.
- Testing/evals/verification: **pass** — every acceptance criterion maps to deterministic tests/commands; integration layers named; no eval thresholds needed (no prompt/skill/router change).
- Environment/delivery: **pass** — Boot 4.1 property naming noted, CI finish verifier, no deploy/infra changes.
- **Change-type mini-checklists:** DB change (generator/raw-SQL precedent, `master.xml`, ITs, migration gate) pass; auth/admin endpoints (authority matrix + negative controls) pass; UI route/MF/i18n (existing remote, i18n, RTL/a11y) pass; API contract (additive compatibility/versioning) pass.
- **Owner gates needed before implementation:** ADR-0007 window decision (Q1–Q3), migration apply approvals per slice, secret/provider onboarding confirmation (Q10), and per-slice Issue/plan creation.

## 13. Trace links and next gate

- **Issue:** #72 · **Related delivered work:** #108/#115/#130 · **Related open work:** #146/#149/#150
- **Proposed ADR (not written in this PR):** `docs/adr/0007-mfg-temporal-window-enforcement.md` (`Proposed`, supersedes the eligibility part of ADR-0004 if Q1 approved)
- **Proposed implementation plans (not written):** one per slice under `docs/superpowers/plans/`, created after owner review of Q1–Q10 and per-slice issue intake.
- **Next owner action:** review this draft, answer Q1–Q10 (at minimum Q1/Q4/Q10), approve/decline ADR-0007, then start S1–S5 in small implementation PRs. This PR is spec-only (no implementation, no application code, no migration applied).
