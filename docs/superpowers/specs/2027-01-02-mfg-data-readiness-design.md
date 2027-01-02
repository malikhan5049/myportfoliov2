# MFG Data Readiness — Design

- **Date:** 2027-01-02
- **Status:** Draft — for owner review
- **Issue:** [#52 — data readiness deferred](https://github.com/malikhan5049/myportfoliov2/issues/52)
- **Related issue:** [#71 — MFG Data readiness - 13-city CORE gaps and freshness re-verification](https://github.com/malikhan5049/myportfoliov2/issues/71)
- **Scope:** `mfg` data curation/governance and docs
- **Risk flags:** none identified for schema/API/migration/auth/UI; operational risks are tracked below
- **Related designs:** `docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md`, `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md`

## Relationship to the #71 curation plan

This document governs **readiness gate and governance** for MFG data readiness (issue #52): all 23 registry cities at the existing CORE floors, `KNOWN_GAPS` empty, seven-day `Asia/Riyadh` CORE freshness, and no Plan 4/5 or real-user trial until that gate is met.

Execution and curation are governed by the companion spec `docs/superpowers/specs/2027-01-02-mfg-data-readiness-13-city-core-design.md` (issue #71, PR #156), which holds the city-by-city playbook for closing the 13 gap cities and re-verifying freshness. Where the #71 plan records a temporary `KNOWN_GAPS` exception for a city that cannot yet meet the floors, that exception is interim curation bookkeeping only and does not satisfy this readiness gate. Any waiver of this gate is an explicit owner decision. The owner questions stay attributed per issue: this document carries the #52 gate/governance questions; the #71 plan carries its own #71 curation questions.

## Intent and problem

Issue #52 recommends continuing Plan 3b identity/ledger work now, without blocking it on nationwide data, while running a small bounded data-readiness track in parallel. Nationwide coverage must be achieved before Plan 4/5 or any real-user trial.

The current MFG seed foundation is fixed at 23 cities, but `branches.csv` currently contains branches in only 10 of them. Thirteen cities have no physically placed CORE offer and remain documented `KNOWN_GAPS`. The CORE seed contract also requires every CORE offer to have a `last_verified_at` value no older than seven days in `Asia/Riyadh`, which creates a recurring curation obligation rather than a one-time seed task.

This design defines a contract-first readiness track that:

- runs in parallel without blocking Plan 3b;
- closes the 13 known gaps using verified curated data only;
- preserves honest seven-day freshness without re-dating unverified rows;
- uses the existing CSV, gap-ledger, import, and test contracts;
- introduces no schema, API, migration, infrastructure, paid feed, or new schedule;
- treats live adapters as supplemental rather than a replacement for curated CORE readiness unless the owner explicitly decides otherwise.

This document is design-only. It does not authorize or include application implementation.

## Goals

- **G1 — Bounded parallel track.** Establish a readiness process that can proceed alongside Plan 3b without expanding Plan 3b scope.
- **G2 — Nationwide contract coverage.** Move all 23 registry cities to the existing CORE floors: at least three CORE offers per city, including at least one physically placed CORE offer.
- **G3 — Honest gap accounting.** Keep `KNOWN_GAPS` and the Markdown gap table accurate; remove a gap only when its city meets the floor with verified evidence.
- **G4 — Honest freshness.** Re-verify CORE rows at least weekly and never change `last_verified_at` without live verification.
- **G5 — Existing-contract delivery.** Use canonical/shipped seed CSVs, `OfferImportService`, existing lifecycle processing, and existing contract tests.
- **G6 — Release readiness evidence.** Produce a reviewable evidence packet before Plan 4/5 or a real-user trial.
- **G7 — No scope or cost expansion.** Add no schema, API, Liquibase, infrastructure, paid/auth-required feed, or new scheduled job.

## Non-goals and anti-goals

- Expanding or changing the fixed 23-city registry.
- Inventing branches, offers, prices, coordinates, source URLs, or verification dates.
- Relaxing the seven-day CORE freshness gate to make CI pass.
- Treating live-source imports as automatic satisfaction of curated CORE floors.
- Adding production ETL, new database tables, new API endpoints, migrations, or infrastructure.
- Starting paid, authenticated, or licensed-incompatible data feeds.
- Editing `mfg/AGENTS.md` in this design-only PR.
- Claiming implementation status of later designs from checkbox state.
- Blocking Plan 3b while nationwide curation proceeds.

## Assumptions requiring owner confirmation

- **Unattended assumption (owner to confirm):** Plan 3b can proceed independently of nationwide data readiness; the readiness track is parallel and does not alter Plan 3b scope.
- **Unattended assumption (owner to confirm):** “Nationwide coverage” means all 23 registry cities meet the existing CORE floors with zero `KNOWN_GAPS`; the deferred 250–400-row production density is not the release gate.
- **Unattended assumption (owner to confirm):** Existing live adapters remain supplemental and do not satisfy curated CORE floors without a separate policy decision.
- **Unattended assumption (owner to confirm):** No new paid/authenticated feed, infrastructure, or schema work is authorized by this track.

## Verified baseline and current state

### Seed and registry

- `mfg/src/main/resources/seed/cities.csv:1-24` fixes 23 cities. `SeedDriftGuardTest` asserts the count.
- `offers.csv` has 64 data rows and 44 columns. Fifteen rows are `dataset_tier=CORE`, all with `last_verified_at=2026-12-31`: nine `ONLINE`, one `BOTH`, and five `IN_STORE`. The other 49 rows have an empty `dataset_tier` (historical/background data per the seed contract) and `last_verified_at=2026-12-13`.
- `branches.csv` has 39 data rows across 10 cities: Al Ahsa, Buraydah, Dammam, Dhahran, Jeddah, Jubail, Khobar, Medina, Riyadh, and Tabuk.
- Canonical seed data lives in `docs/superpowers/specs/2026-12-13-mfg-seed/`; the shipped copy is under `mfg/src/main/resources/seed/`. `SeedDriftGuardTest.java:13-25` enforces byte-identical CSVs, 23 city rows, and at least 56 offer rows.

### Derived CORE contract

`CoreSeedContractTest` is the contract boundary:

- CORE selection is solely `dataset_tier=CORE`; there is no hand-maintained offer-key list (`CoreSeedContractTest.java:93`).
- Floors are `MIN_TOTAL_CORE_PER_CITY = 3` and `MIN_PHYSICAL_CORE_PER_CITY = 1` (`CoreSeedContractTest.java:41-42`).
- `ONLINE` CORE rows count for every registry city. Physical rows require exact city placement or a merchant-wide verified branch within 10 km. Coordinates require exact `city == name_en` and at most 10,000 m haversine distance; branch rows require a registry-valid city, coordinates within 10 km, and non-blank `source_url`. Adjacent-city cross-counting is prevented (`SeedPlacement.java:45-82`).
- `KNOWN_GAPS` contains 13 `GapException(int verifiedCoreCount, String sourcePlan)` entries, all with `verifiedCoreCount=9`: MECCA, TAIF, QATIF, YANBU, ALULA, HAIL, ABHA, KHAMIS_MUSHAIT, JAZAN, NAJRAN, AL_BAHAH, SAKAKA, and ARAR (`CoreSeedContractTest.java:49-69`).
- Tests reject unrecorded gaps, stale gap counts, gaps that should have been removed, and Markdown/code ledger drift (`CoreSeedContractTest.java:170-231, 352-403`).
- Every CORE row must have a non-null, non-future `last_verified_at` no earlier than seven days before the current `Asia/Riyadh` date (`CoreSeedContractTest.java:152-167`). This is a recurring weekly obligation.

The existing seed contract documents the per-city floor, verified-branch rule, gap table, freshness rule, and pre-CORE issues: prices, flyers, card keys, directory URLs, Arabic, placeholders, card-product misalignment, membership-price conflict, and sale-season `source_url` gaps (`docs/superpowers/specs/2026-12-13-mfg-seed-contract.md:160-223`). That list is dated 2026-12-15 and must be re-verified against current data in the first slice rather than assumed still open.

### Runtime freshness and live sources

- Shared serving freshness is `COALESCE(o.last_observed_at, o.last_verified_at) >= now() AT TIME ZONE 'UTC' - freshness_ttl_days` (`BranchSpatialRepository.java:134-140`, `OfferDetailRepository.java:23,81-87`, `OfferCandidateRepository.java:601-617`).
- Nearby/search serving no longer gates on `dataset_tier=CORE`; fresh CORE and BACKGROUND rows can be servable. Calendar still gates on `dataset_tier='CORE'` and uses `last_verified_at` (`CalendarRepository.java:29,123,137,167-183`).
- Production freshness TTL is seven days (`mfg/src/main/resources/config/application.yml:240`). The test profile uses 3650, `OfferFreshnessIT.java` uses seven, and `OfferLifecycleProperties` has a minimum/default of seven.
- `mfg/AGENTS.md:34` still describes `last_verified_at`-only CORE serving. That is stale documentation drift and should be aligned in a separate follow-up, not in this design PR.
- Eight RSS/adapter sources are configured in `application.yml:268-344`, all disabled in base config. Dev/prod enable them through `MFG_SOURCES_<KEY>_ENABLED` kill switches. They run inside the existing hourly lifecycle pass and import only through `OfferImportService`.
- Licenses/attribution URLs exist; some sources are CC BY and require retained attribution. No new paid or auth-required feeds are in scope.

### Existing write-path constraints

Per `mfg/AGENTS.md`:

- offers enter the database only through `OfferImportService` via admin multipart, CLI runner, or hourly file-drop;
- no direct inserts, Liquibase fixtures, or new schedule;
- upsert key is `(source_id, offer_key)`;
- no offer is servable without a specific `source_url` and `last_verified_at`;
- rows are not deleted; they become `WITHDRAWN` or `EXPIRED`;
- no card secrets/PAN/CVV; only public card-product metadata such as names, network, and tier.

Later designs shift serving toward freshness-first CORE-or-BACKGROUND behavior and live sources, but the 23-city foundation and 250–400-row production density remain deferred curation work. This spec does not infer their implementation status from checkboxes.

## Options considered

| Option                                 | Advantages                                                                                          | Disadvantages                                                                                                                                                       | Decision                         |
| -------------------------------------- | --------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------- |
| Status quo ad hoc curation             | Lowest process overhead; no new governance                                                          | Weekly test fragility; weak release evidence; gap closure can be rushed or undocumented; Plan 4/5 readiness remains implicit                                        | Rejected                         |
| Live-source-first automation           | Uses configured adapters and existing hourly lifecycle; can improve freshness and catalogue breadth | Does not guarantee curated CORE floors or physical city coverage; source quality/licensing vary; disabled-by-default switches; cannot honestly replace verification | Rejected as primary strategy     |
| Contract-first curated readiness track | Uses existing CSV/gap ledger/tests; bounded and parallel; evidence-based; no schema/API/infra/spend | Requires recurring human curation and CI discipline; weekly freshness is operationally real                                                                         | **Recommended**                  |
| Production ETL/schema expansion        | Could automate ingestion, evidence, and monitoring at scale                                         | Introduces schema/API/infra/cost and delivery risk; delays Plan 3b; unnecessary for current contract                                                                | Deferred/rejected for this track |

## Recommended approach and decisions

Adopt the contract-first curated readiness track.

- **D1 — Fixed registry.** Keep the 23-city registry unchanged. Nationwide means coverage of the existing registry, not new cities.
- **D2 — Contract-first readiness.** Readiness is defined by existing floors, zero `KNOWN_GAPS`, fresh CORE rows, and complete source/licensing evidence. The deferred 250–400-row density is not the default gate.
- **D3 — Canonical-first data changes.** Curate canonical CSVs under `docs/superpowers/specs/2026-12-13-mfg-seed/`, then mirror them byte-for-byte to `mfg/src/main/resources/seed/`.
- **D4 — Honest freshness.** Never re-date without live verification. Keep the seven-day CORE test gate. Runtime `last_observed_at` semantics do not relax the seed-contract requirement.
- **D5 — Honest gap ledger.** Remove a `KNOWN_GAPS` entry and its Markdown row only when the city meets the floor and the evidence is recorded.
- **D6 — Live sources supplement.** Existing adapters may add fresh servable offers through `OfferImportService`, but do not replace curated CORE readiness unless the owner approves a policy change.
- **D7 — Parallel, bounded execution.** Plan 3b proceeds now. Readiness work is sliced into small batches and must produce evidence before Plan 4/5 or a real-user trial.
- **D8 — Existing infrastructure only.** No new schema, API, migration, Liquibase, scheduled job, paid feed, or provisioning.
- **D9 — No new ADR.** Existing nationwide/seed decisions already cover no-invented-data, the fixed registry, seven-day freshness, and the seed pipeline. A new ADR would be required only if the owner changes CORE eligibility, freshness semantics, or introduces schema/ETL architecture.

## Data model and API sketch

No new entities, tables, columns, endpoints, migrations, or APIs are proposed.

| Artifact      | Existing contract                                                                                 | Treatment                                    |
| ------------- | ------------------------------------------------------------------------------------------------- | -------------------------------------------- |
| City registry | Fixed 23 rows in `cities.csv`                                                                     | Unchanged                                    |
| Offers CSV    | 44 columns including `offer_key`, `dataset_tier`, `channel`, `source_url`, and `last_verified_at` | Curated rows only; no new columns            |
| Branches CSV  | City, coordinates, and `source_url` support physical placement                                    | Evidence-backed additions only               |
| Gap ledger    | `GapException(verifiedCoreCount, sourcePlan)` plus matching Markdown table                        | Updated atomically with verified gap closure |
| Serving       | Existing repositories and freshness predicates                                                    | Unchanged                                    |
| Import path   | `OfferImportService` and existing hourly lifecycle                                                | Unchanged                                    |

**API sketch:** none. This is a data/governance design, not an application feature.

## Privacy, security, and cost

- Collect only public offer, branch, and card-product metadata. Do not collect card secrets, PAN, CVV, credentials, or personal data.
- Require a specific public `source_url` for every servable offer and retain source evidence for curated rows.
- Preserve license and attribution requirements, including CC BY attribution where applicable. Exclude sources whose terms cannot be met.
- Do not bypass source kill switches or add authenticated/paid feeds.
- No infrastructure provisioning, new scheduled jobs, or cloud spend is authorized.
- The principal cost is recurring human curation and review time, plus existing CI execution. The owner must explicitly accept that weekly freshness is an ongoing operational obligation.

## Phased implementation plan

The slices below are follow-on work, not implementation in this design-only PR.

### Small slice — readiness audit and operating runbook

**Deliverables**

- Reconcile issue #71 against the current 13 `KNOWN_GAPS` and the pre-CORE issue list.
- Define the minimum evidence bundle per curated branch/offer: public source URL, verification date, placement evidence, and license/attribution note.
- Define the weekly re-verification rota, backup owner, and release evidence checklist in the existing seed-contract documentation.
- Record the stale `mfg/AGENTS.md` serving description as a separate docs-alignment follow-up.

**File touchpoints**

- This spec.
- `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`.
- Issue #71 checklist/links.
- No CSV or application-code changes in this slice.

**Verification commands**

```bash
npx prettier --check docs/superpowers/specs/2027-01-02-mfg-data-readiness-design.md
npm run backend:unit:test --workspace mfg
git diff --check
```

**Acceptance criteria**

- All 13 gaps and all listed pre-CORE issues are mapped to an owner/action or an explicit open question.
- The weekly cadence and evidence requirements are documented without weakening the seven-day gate.
- No data, schema, API, infrastructure, or application behavior changes are introduced.
- Baseline MFG unit tests and formatting checks pass in the eventual PR.

### Medium slice — close gap cities in bounded batches

**Deliverables**

- Select a small batch of gap cities, recommended default one city per PR.
- Add only verified curated branches/offers that satisfy the existing placement rules.
- Mirror canonical CSVs byte-for-byte to the shipped seed copy.
- Remove `KNOWN_GAPS` entries and matching Markdown rows only for cities that meet both floors.
- Re-verify affected CORE rows and retain source/license evidence.

**File touchpoints**

- `docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv`
- `docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv`
- `mfg/src/main/resources/seed/offers.csv`
- `mfg/src/main/resources/seed/branches.csv`
- `mfg/src/test/java/.../CoreSeedContractTest.java` for verified gap-ledger changes
- `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` for the matching gap table

**Verification commands**

```bash
npm run backend:unit:test --workspace mfg
npm run prettier:check
git diff --check
```

**Acceptance criteria**

- Each selected city has at least three CORE offers and at least one physically placed CORE offer under `SeedPlacement` rules.
- No stale or unrecorded gap remains; code and Markdown ledgers match.
- Every added CORE row has a specific `source_url` and an honest, live-verified `last_verified_at`.
- Canonical and shipped CSVs remain byte-identical.
- No invented data, direct database writes, new feeds, schema/API changes, or spend are introduced.
- Source licenses and attribution are satisfied.

### Large slice — nationwide readiness and recurring freshness

**Deliverables**

- Close all remaining gap cities until all 23 registry cities meet the existing CORE floors.
- Resolve the documented pre-CORE data issues or obtain explicit owner-approved waivers.
- Exercise the weekly re-verification runbook through at least one complete cycle.
- Confirm live adapters remain supplemental and attribution-compliant.
- Assemble the readiness evidence packet for Plan 4/5 and any real-user trial.
- Schedule the separate `mfg/AGENTS.md` docs-alignment follow-up.

**File touchpoints**

- Canonical and shipped seed CSVs.
- `CoreSeedContractTest` gap ledger and matching seed-contract Markdown table.
- Existing seed-contract documentation and issue #71.
- `mfg/AGENTS.md` only in a separate follow-up, not this design PR.

**Verification commands**

```bash
npm run backend:unit:test --workspace mfg
npm run prettier:check
git diff --check
```

**Acceptance criteria**

- All 23 cities meet the three-CORE/one-physical floor.
- `KNOWN_GAPS` is empty and the Markdown table agrees.
- All CORE rows are within the seven-day `Asia/Riyadh` freshness window at release.
- Pre-CORE issues are resolved or explicitly waived by the owner with rationale.
- Source evidence, licensing, and attribution are reviewable.
- The weekly runbook has an assigned primary and backup owner.
- Plan 3b was not blocked; Plan 4/5/trial readiness evidence is accepted before those activities begin.
- No schema, API, migration, infrastructure, paid feed, or new schedule was added.

## Risks and mitigations

| Risk                                                        | Mitigation                                                                                           |
| ----------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| Weekly freshness expires and CI fails                       | Assign primary/backup curation owners; use a documented weekly runbook; do not relax the gate        |
| Pressure to close gaps causes invented or stale data        | Require public source evidence and live verification; remove gaps only after floors pass             |
| License or attribution non-compliance                       | Review source terms; retain required attribution; exclude incompatible sources                       |
| Live-source volatility is mistaken for CORE readiness       | Keep adapters supplemental unless owner changes policy                                               |
| Canonical/shipped seed drift                                | Change canonical first, mirror exactly, and run `SeedDriftGuardTest`                                 |
| Test profile TTL masks production freshness                 | Rely on the CORE contract test and production seven-day configuration, not the 3650-day test profile |
| Readiness work expands into Plan 3b                         | Keep slices bounded and evidence-oriented; no schema/API/infra work                                  |
| Documentation drift persists                                | Track `mfg/AGENTS.md` alignment as a separate docs follow-up                                         |
| Deferred 250–400-row density is treated as an implicit gate | Owner must confirm the readiness definition; default is contract floors, not density                 |

## Owner open questions — #52 readiness gate (governance)

These are the #52 gate/governance questions; the companion #71 curation plan keeps its own #71 curation questions in its §8.

1. **Who owns weekly re-verification, and who is the backup?**
   **Recommended default:** Assign one MFG maintainer and one backup, with a weekly `Asia/Riyadh` cadence tracked in issue #71.

2. **What exactly gates Plan 4/5 and a real-user trial?**
   **Recommended default:** All 23 cities meet existing CORE floors, `KNOWN_GAPS` is empty, all CORE rows are within seven days, pre-CORE issues are resolved or explicitly waived, and source/licensing evidence is accepted.

3. **How large should each curation batch be?**
   **Recommended default:** One city per PR, with at most three cities in a curation cycle, to keep evidence review bounded.

4. **May live-source rows satisfy curated CORE floors?**
   **Recommended default:** No. They supplement servable freshness/catalogue breadth until the owner approves a separate policy change.

5. **Must the deferred 250–400-row production density be complete before Plan 4/5?**
   **Recommended default:** No. Treat it as deferred capacity work; use the existing contract floors as the readiness gate.

6. **Must every known pre-CORE data issue be fixed before a real-user trial?**
   **Recommended default:** Yes, unless the owner records an explicit waiver with rationale and impact.

7. **Should the stale `mfg/AGENTS.md` serving description be fixed in this PR?**
   **Recommended default:** No. Keep this PR design-only and handle the correction in a separate docs-only follow-up.

8. **Is a new ADR required?**
   **Recommended default:** No. Existing decisions cover the recommended approach; revisit only if CORE eligibility, freshness semantics, or schema/ETL architecture changes.

## References

- Refs #52 — [#52 — data readiness deferred](https://github.com/malikhan5049/myportfoliov2/issues/52)
- Refs #71 — [#71 — MFG Data readiness - 13-city CORE gaps and freshness re-verification](https://github.com/malikhan5049/myportfoliov2/issues/71)
- Related plan issue: [#62](https://github.com/malikhan5049/myportfoliov2/issues/62)
- `docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md`
- `docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data.md`
- `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`
- `docs/superpowers/specs/2026-12-13-mfg-seed/`
- `docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md`
- `docs/superpowers/specs/2026-12-29-mfg-offer-matching-taxonomy-browse-design.md`
- `docs/superpowers/specs/2027-01-01-mfg-offer-serving-phase1-design.md`
- `mfg/src/main/resources/seed/`
- `mfg/src/test/java/` — `CoreSeedContractTest`, `SeedDriftGuardTest`, `SeedPlacement`
- `mfg/AGENTS.md`

**Verification boundary:** This is a Draft design-only document. No application changes are included, and no passing test or formatting result is claimed here. The commands above are required verification for the eventual docs/data PRs.
