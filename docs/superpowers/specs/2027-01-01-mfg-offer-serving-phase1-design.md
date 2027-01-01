# MFG Offer Serving Phase 1 Design

## Intent and why

Phase 0 (issue #130) bounded the post-login `/api/offers/nearby` and `/api/offers/insights` hotpath: capped candidate window, TTL caches with single-flight, off-event-loop response building, Overpass off the request path, and lazy/429-safe browse UI. Phase 1 closes the architectural gaps the investigation identified without splitting the service or changing the API shape.

## Bounded contexts inside `mfg` (modular monolith)

| Context               | Packages                                                                                       | Owns                                                                                           |
| --------------------- | ---------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| Catalogue / Ingestion | `service.lifecycle`, `service.importer.*`, `domain` (`Offer`, `Merchant`, `Branch`, `Source*`) | Offer intake (CSV, file drop, live sources), lifecycle/reconciliation/backfill, source policy  |
| Discovery Search      | `service.search`, `repository` (`OfferCandidateRepository`, `OfferSearch*`)                    | Nearby search, ranking/dedupe, facets, read-side caches                                        |
| Matching & Taxonomy   | `service.matching`, `service.taxonomy`                                                         | Nearby business matching (internal branches + cached Overpass), taxonomy classification/facets |
| Insights / Analytics  | `service.search` (`OfferInsights*`), `OfferInsightsSnapshot*`                                  | Precomputed catalogue insights snapshot refreshed by the lifecycle pass                        |
| Personalisation       | `service.me`, `service.calendar`, `service.timing`                                             | `/api/me/**`, calendar, card/ledger/envelope state                                             |

Rules enforced by `TechnicalStructureTest` (ArchUnit): `service.search` must not depend on `service.lifecycle` or `service.importer`; `service..` must not depend on `web.rest..`; `repository..` must not depend on `service..` (existing layering rules stay).

## CQRS read model for analytics

`offer_insights_snapshot(scope_key, payload, generated_at)` stores the JSON `OfferInsightsResponse` for `ALL` and each active country scope, refreshed at the end of the existing hourly lifecycle pass (inside the scheduler lock, errors swallowed and logged). `OfferInsightsService` reads fresh snapshots (≤15 min) first and falls back to the existing single-flight + 60 s cached live aggregate when missing/stale/unparseable. No new schedule or insert path is introduced.

## Resilience and deadlines

- Ingestion: per-source timeout (`mfg.lifecycle.source-timeout`), feed `max-bytes` enforced while reading (plus Content-Length fast reject), blocking file-drop checks offloaded to `boundedElastic`, backfill bounded by `backfill-max-batches` and `backfill-timeout`.
- Search: semaphore bulkhead (`mfg.search.max-concurrent`, default 32) rejecting with 503 `search_busy`, request deadline (`mfg.search.timeout`, default 5 s) mapping timeouts to 504 `search_timeout`, plus Phase 0 candidate/build timeout. Slow requests log a warning above `mfg.search.slow-threshold`.
- Overpass stays off the request path (cache/internal branches only).

## Observability

- `OfferSearchMetrics`: existing counters plus `mfg.offer.search.phase{phase}` timer (`candidate_fetch`, `build_response`, `total`), `mfg.offer.search.rejected{reason}`, `mfg.offer.search.timeout`.
- `OfferLifecycleMetrics`: existing ingestion/reconciliation counters plus `mfg.lifecycle.run.duration` and `mfg.lifecycle.backfill.duration` timers.
- `WebFeedClient`: `mfg.feed.fetch.duration{source}` timer alongside the redirect counter.

## Build

Root `gradle.properties` sets `org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8` so Gradle daemons no longer OOM-dump at 512 MB.

## Non-goals

Paid/keyed adapters, HTML scraping, a dedicated external search index, physical service extraction, or changes to other apps.
