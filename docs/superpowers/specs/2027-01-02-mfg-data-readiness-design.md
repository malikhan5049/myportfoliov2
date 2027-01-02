# MFG Data Readiness — Readiness Gate and Curation Plan

- **Date:** 2027-01-02
- **Status:** Draft — for owner review; spec-only (no implementation in this PR)
- **Issues:** Refs #52 ([data readiness deferred](https://github.com/malikhan5049/myportfoliov2/issues/52)), Refs #71 ([MFG Data readiness - 13-city CORE gaps and freshness re-verification](https://github.com/malikhan5049/myportfoliov2/issues/71)); related [#62](https://github.com/malikhan5049/myportfoliov2/issues/62); supersedes #156 (not closed)
- **Scope:** `mfg` data curation/governance and docs
- **Risk flags:** none identified for schema/API/migration/auth/UI; operational risks below
- **Owning main designs (rules cited, not restated):**
  - [`2026-12-22-mfg-nationwide-offer-data-design.md`](./2026-12-22-mfg-nationwide-offer-data-design.md) — 23-city registry, per-city CORE floors and placement, 7-day freshness, owner ruling on documented gap exceptions, deferred 250–400-row production density
  - [`2026-12-13-mfg-seed-contract.md`](./2026-12-13-mfg-seed-contract.md) — `KNOWN_GAPS` mechanism and gap table, canonical/shipped seed contract and drift guard, no-invented-data and Arabic rules, known pre-CORE issues, freshness
  - [`2026-12-20-mfg-offer-lifecycle-adr.md`](./2026-12-20-mfg-offer-lifecycle-adr.md) — write path, import/lifecycle governance, 7-day TTL
  - [`2026-12-29-mfg-real-live-offers-design.md`](./2026-12-29-mfg-real-live-offers-design.md) — live adapters, attribution/licensing, serving, no-schema/API/paid-feed constraints

## Intent and scope

Issue #52 recommends continuing Plan 3b identity/ledger work now without blocking on nationwide data, while running a small bounded data-readiness track in parallel; nationwide coverage must be achieved before Plan 4/5 or any real-user trial. Issue #71 tracks the recurring 13-city CORE gap closure and freshness re-verification work.

This single document holds the #52 readiness gate/governance and the #71 execution/curation plan. It is design-only and does not authorize application implementation, schema/API/migration changes, a new schedule, a paid feed, or a new ADR.

## Readiness gate (new — owner approval required)

Readiness is met only when all of the following hold:

- all 23 registry cities meet the existing CORE per-city floors (≥3 CORE offers per city, including ≥1 physically placed CORE offer);
- `KNOWN_GAPS` is empty in both `CoreSeedContractTest` and the seed-contract gap table;
- every CORE row has a current `last_verified_at` within the seven-day `Asia/Riyadh` window;
- every known pre-CORE data issue is resolved, or explicitly waived by the owner with rationale and impact;
- source, licensing and attribution evidence is accepted.

The gate blocks Plan 4/5 and any real-user trial. Any waiver requires an explicit owner decision. Documented `KNOWN_GAPS` exceptions are interim #71 curation bookkeeping only and do not satisfy this gate.

**Approval note:** this gate is stricter than the Approved 2026-12-22 nationwide design ruling (D6 option B, which accepts a documented `KNOWN_GAPS` exception as satisfying the seed contract). It requires explicit owner approval (#52 Q2); until approved, the 2026-12-22 ruling remains in force.

## Assumptions (unattended — owner to confirm)

- **A1 — Parallel track:** Plan 3b proceeds independently; the readiness track does not alter Plan 3b scope.
- **A2 — Evidence baseline:** the 2027-01-02 CSV audit supersedes the 2026-12-15 issue snapshot; resolved items are closed rather than reworked.
- **A3 — No spend or automation:** curation uses free public pages, brand locators and the existing OSM Overpass approach only; freshness stays manual, and automation or live-source expansion stays in the live-source workstream (#108).
- **A4 — Existing rules unchanged:** the Approved 2026-12-22 per-city floors, placement rule and 7-day freshness gate apply as written; only the stricter readiness gate above is proposed for owner approval.

## Dated baseline and audit snapshot — 2027-01-02

**Dated snapshot, not current state.** Audited against the seed CSVs on 2027-01-02 (baseline `c374185`). The 2026-12-15 known-issues snapshot in #71 is partly stale; re-audit before any slice or readiness claim.

| Area                 | 2027-01-02 evidence                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Registry and floor   | 23 registry cities; 10 meet both floors; 13 remain in `KNOWN_GAPS`, each with verified CORE count 9 (online only) and physical CORE count 0: `MECCA`, `TAIF`, `QATIF`, `YANBU`, `ALULA`, `HAIL`, `ABHA`, `KHAMIS_MUSHAIT`, `JAZAN`, `NAJRAN`, `AL_BAHAH`, `SAKAKA`, `ARAR`.                                                                                                                                                                                                                                                                    |
| CORE set             | 15 CORE rows: 9 national `ONLINE`, 5 `IN_STORE` (2 Riyadh ENTERTAINER and 3 merchant-wide Tamimi flyers) and 1 merchant-wide STC `BOTH` offer.                                                                                                                                                                                                                                                                                                                                                                                                 |
| Branch registry      | 39 branches across 10 cities (Riyadh, Jeddah, Dammam, Khobar, Medina, Dhahran, Al Ahsa, Jubail, Tabuk, Buraydah); none in the 13 gap cities.                                                                                                                                                                                                                                                                                                                                                                                                   |
| Freshness            | All 15 CORE rows carry `last_verified_at=2026-12-31` (Asia/Riyadh). Under the 7-day gate they become stale after 2027-01-07, so the clock-driven contract test fails unless they are live re-verified and re-dated.                                                                                                                                                                                                                                                                                                                            |
| CORE prices / flyers | 5 CORE rows carry `price_sar` (2 with `original_price_sar`); 3 carry `flyer_url`/`flyer_pages`. Global price and flyer quotas are currently met.                                                                                                                                                                                                                                                                                                                                                                                               |
| CARD eligibility     | 41 CARD rows still have empty `card_keys`; only 2 CORE CARD rows carry a scope (`card_issuers=STC Bank`). CORE coverage is thin for the "my cards" filter.                                                                                                                                                                                                                                                                                                                                                                                     |
| Metadata             | Branch Arabic addresses are 0/39 and no literal `?` placeholders remain. Card products: 0/12 `name_ar`, 6/12 empty `network`, 12/12 empty `image_url`; `snb-wessam-gold-world` now has `source_url=https://kredit.ae/sa/banks/saudi-national-bank-snb` and an empty `image_url`.                                                                                                                                                                                                                                                               |
| Resolved vs open     | **Resolved:** `sale-seasons.csv` has 7/7 `source_url` values; the ENTERTAINER price conflict is resolved in `membership-programmes.csv` notes (KSA 2027 published at SAR 285); sale-seasons and CORE rows pass current contract tests. **Still open:** `tim-hortons-riyadh-22` in `branches.csv` sits in Jeddah (naming inconsistency); `entertainer-ksa-princes-coffee-1` remains a BACKGROUND row with coordinates and empty `city` and is rejected as `MISSING_CITY`; BACKGROUND rows still contain historical directory/aggregate sources. |

## Runtime drift findings

- Shared serving freshness uses `COALESCE(o.last_observed_at, o.last_verified_at) >= (now() AT TIME ZONE 'UTC') - freshness_ttl_days` (`BranchSpatialRepository.java:134-140`, `OfferDetailRepository.java:23,81-87`, `OfferCandidateRepository.java:601-617`). Calendar still gates on `dataset_tier='CORE'` and uses `last_verified_at` (`CalendarRepository.java:29,137`).
- Nearby/search serving no longer gates on `dataset_tier=CORE`; fresh CORE and BACKGROUND rows can be servable (`OfferDetailRepository` class doc: dataset tier and channel are not eligibility gates; `BranchSpatialRepository`/`OfferCandidateRepository` omit the tier filter). Production freshness TTL is 7 days (`mfg/src/main/resources/config/application.yml:240`); the test profile uses 3650, `OfferFreshnessIT` uses 7, and `OfferLifecycleProperties` has a minimum/default of 7.
- Docs still describe CORE-only `last_verified_at` serving (`mfg/AGENTS.md:34` and the 2026-12-29 design §7.6). That is stale documentation drift; align it in a separate docs-only follow-up (#52 Q7), not in this PR.
- Eight live adapters (`couponsradar`, `ksavoucherbank`, `ksavouchercodes`, `sauditawfeer`, `couponkhassm`, `oroodtoday`, `saudioffers`, `saudicaroffers`) are configured in `application.yml:268-344`, disabled in base config, and enabled in dev/prod through `MFG_SOURCES_<KEY>_ENABLED` kill switches. They run inside the existing hourly lifecycle and import only through `OfferImportService` (see the lifecycle ADR and 2026-12-29 design).
- **Live-source rows stance:** existing live-source rows are supplemental to CURATED SEED floors; they do not satisfy curated CORE floors and do not demote live CORE serving rows. Runtime serving semantics stay as verified above unless a separate owner-approved design changes them.

## Curation playbook and freshness runbook

Batch sizing: one city per PR, at most three cities per curation cycle, merchant-leverage-first. Each implementation PR references #71; only the final slice closes #71 if the owner agrees. Data and contract prose change together per the seed contract and lifecycle ADR (canonical-first, byte-identical shipped copy, contract tests and gap ledger in step). No schema, API, Liquibase, new schedule or paid feed is introduced (see owning designs).

### Curation playbook per gap city

1. Check the current source plan in the contract `KNOWN_GAPS` table; do not repeat the 2026-12-23 Tamimi locator checks unless a new store may have appeared.
2. Merchant leverage first: for merchants with an existing specific-page merchant-wide CORE offer (or one easily verified) that have a store in the city, confirm the branch from the official locator or OSM, record coordinates, published address only, and `source_url`.
3. If no merchant-leverage path exists, find city-specific published offer pages and verify the branch is within 10 km of the city centre under the 2026-12-22 placement rule.
4. Add only strict CORE rows that pass the placement rules and global quotas; write the live verification date (`Asia/Riyadh`) to `last_verified_at`; run `CoreSeedContractTest` and `SeedDriftGuardTest`.
5. If the city still cannot reach both floors from live public sources, record a documented `KNOWN_GAPS` exception with the current verified count and a refreshed city-specific source plan; that exception is interim #71 bookkeeping only and does not satisfy the #52 readiness gate. Never invent or relax data.

### Freshness re-verification runbook

1. Choose a verification date in `Asia/Riyadh`; run before a demo or release, and at least every 7 days while a CORE demo is active.
2. For every CORE row, open its `source_url` live, confirm the offer is still published with the same core terms, and either re-date it to the verification date or withdraw/demote it if no longer valid. A non-live row must not be silently re-dated.
3. Re-run the contract tests; the clock-driven freshness test must pass on the verification date and on every CI run while the dataset is fresh.
4. Record the verification date and any withdrawals in the PR/issue log; note the next expiry (verification date + 7 days) in the handoff.

## Delivery slices (compact; follow-on implementation only)

| Slice                                                     | Scope                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | Acceptance criteria                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| --------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **S — baseline reconciliation, hygiene, runbooks**        | Record the 2027-01-02 baseline; reconcile the 2026-12-15 issue list as resolved/deferred/open; add the playbook and runbook to the seed-contract docs; resolve low-risk hygiene (`tim-hortons-riyadh-22` naming in a coordinated seed update; `entertainer-ksa-princes-coffee-1` source-confirm `city` or keep as documented BACKGROUND rejection; close already-resolved items; defer non-CORE metadata); re-verify/re-date the 15 CORE rows if the pass happens after 2027-01-07.                                                                      | Baseline matches the CSVs and contract tests; runbooks checked in and cover live re-verification, `Asia/Riyadh` expiry dating, and city/gap bookkeeping; hygiene changes are traceable and `SeedDriftGuardTest` stays byte-identical; `CoreSeedContractTest` and `SeedDriftGuardTest` pass; changed-file `prettier --check` and `git diff --check` pass.                                                                                                                                                                                                                           |
| **M — first-wave gap closure (merchant leverage)**        | Close at least half of the 13 gap cities in batches chosen by verified branch/offer availability, using merchant-leverage branches and verified merchant-wide CORE offers first plus city-specific offers where needed; add verified branches and strict CORE rows only; remove closed cities from `KNOWN_GAPS` and the contract table only after both floors are met; re-verify current CORE rows in the same live pass.                                                                                                                                | Every closed city has ≥3 servable CORE offers and ≥1 physical `IN_STORE`/`BOTH` offer under the placement rule, with live specific offer-page URLs and current dates; no row is invented, no floor is relaxed, no city is dropped; remaining `KNOWN_GAPS` entries match computed counts and refreshed source plans; global CORE quotas and contract tests pass; docs copy updated; formatting and `git diff --check` pass.                                                                                                                                                         |
| **L — remaining cities, CORE hygiene, ongoing freshness** | Close the remaining gap cities or record each genuinely unfillable city as a current documented exception with verified count and source plan after a complete live-source pass (interim #71 bookkeeping only; the #52 gate remains unmet pending explicit owner waiver); resolve remaining CORE-blocking pre-CORE issues (published-only card eligibility, published-only Arabic with no translation/invention); run the final live re-verification pass and record the next expiry/cadence; update contract prose, `KNOWN_GAPS`, and issue references. | All 23 cities meet both floors with `KNOWN_GAPS` empty (or an unfillable city stays in `KNOWN_GAPS` with a refreshed city-specific plan and the #52 gate stays unmet pending explicit waiver); every CORE row has a specific offer-page `source_url` and current `last_verified_at`; global quotas and strict rules retained; CORE CARD rows have published-only eligibility data; both seed directories are byte-identical; contract tests pass; no schema/API/UI change introduced; cadence and next re-verification date recorded; docs formatting and `git diff --check` pass. |

## Risks and mitigations

- **Freshness expiry fails CI:** assign primary/backup curators, run the weekly runbook, and never relax the gate.
- **Pressure to close gaps invents or re-dates stale data:** require public source evidence and live verification; remove gaps only after both floors pass.
- **Live-source volatility mistaken for CORE readiness:** live-source rows remain supplemental to curated seed floors; do not demote live CORE serving rows.
- **Seed drift or test-profile TTL masks production freshness:** change canonical first and mirror byte-identically; rely on the production 7-day config and contract tests, not the 3650-day test profile.
- **Documentation drift persists:** track the `mfg/AGENTS.md` alignment as a separate docs-only follow-up.

## Verification for follow-on slices

- `npm run backend:unit:test --workspace mfg` (runs `CoreSeedContractTest` and `SeedDriftGuardTest`)
- `npx prettier --check <changed-files>`
- `git diff --check`

## Owner questions (14 total; recommended defaults)

### #52 readiness gate/governance (8 questions)

1. **Who owns weekly re-verification, and who is the backup?**
   **Recommended default:** assign one MFG maintainer and one backup, with a weekly `Asia/Riyadh` cadence tracked in #71.
2. **What exactly gates Plan 4/5 and a real-user trial, and do you approve the stricter gate?**
   **Recommended default:** all 23 cities at CORE floors, `KNOWN_GAPS` empty, all CORE rows within seven days, pre-CORE issues resolved or explicitly waived, and source/licensing evidence accepted. This is stricter than the Approved 2026-12-22 ruling and needs your approval.
3. **How large should each curation batch be?**
   **Recommended default:** one city per PR, with at most three cities in a curation cycle.
4. **May live-source rows satisfy curated CORE floors?**
   **Recommended default:** no; they supplement servable freshness/catalogue breadth until the owner approves a separate policy change.
5. **Must the deferred 250–400-row production density be complete before Plan 4/5?**
   **Recommended default:** no; treat it as deferred capacity work and use the existing contract floors as the readiness gate.
6. **Must every known pre-CORE data issue be fixed before a real-user trial?**
   **Recommended default:** yes, unless the owner records an explicit waiver with rationale and impact.
7. **Should the stale `mfg/AGENTS.md` serving description be fixed in this PR?**
   **Recommended default:** no; keep this PR design-only and handle the correction in a separate docs-only follow-up.
8. **Is a new ADR required?**
   **Recommended default:** no; existing decisions cover the recommended approach, and revisit only if CORE eligibility, freshness semantics, or schema/ETL architecture changes.

### #71 curation plan (6 questions)

1. **Acceptance of documented gap exceptions after curation:** if a city cannot meet both floors from live public sources after one complete source pass, should it stay as a documented `KNOWN_GAPS` exception (keeping the city in the registry/picker) rather than dropping the city or relaxing the floor?
   **Recommended default:** yes — record the verified count and refreshed source plan as interim #71 bookkeeping; never fabricate or relax. This does not satisfy the #52 readiness gate, which requires `KNOWN_GAPS` empty unless the owner explicitly waives it.
2. **Freshness cadence and ownership:** should CORE re-verification be manual before demos/releases and at least every 7 days while a demo is active, with automated re-verification deferred to the live-source workstream (#108)?
   **Recommended default:** yes — manual runbook in #71; revisit automation under #108.
3. **Curation priority order:** should gap cities be closed in merchant-leverage order (chains with verified branches/offers that unlock several cities first), with no special city priority?
   **Recommended default:** yes — merchant-leverage first, then city-specific; Riyadh and Khobar already meet the floor.
4. **Pre-CORE hygiene scope:** should this effort fix only CORE-blocking/contract-gated data issues and leave historical BACKGROUND rows and non-blocking card metadata (`name_ar`, missing `network`/`image_url`) deferred unless needed?
   **Recommended default:** yes — CORE-blocking first; never invent missing network/Arabic/image data.
5. **Arabic policy for new CORE rows:** should curation harvest published Arabic where it exists and keep the `MISSING_ARABIC` warning/English-only badge fallback where the source is English-only?
   **Recommended default:** yes — unchanged contract policy; never translate or invent copy.
6. **`entertainer-ksa-princes-coffee-1` disposition:** should it be corrected only if its live source confirms the registry city, otherwise kept as a documented BACKGROUND rejection?
   **Recommended default:** yes — source-confirm `city` first; never promote it to CORE without a verified city.

## References

- Refs #52 — [#52 — data readiness deferred](https://github.com/malikhan5049/myportfoliov2/issues/52)
- Refs #71 — [#71 — MFG Data readiness - 13-city CORE gaps and freshness re-verification](https://github.com/malikhan5049/myportfoliov2/issues/71)
- Related plan issue: [#62](https://github.com/malikhan5049/myportfoliov2/issues/62)
- [`docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md`](./2026-12-22-mfg-nationwide-offer-data-design.md)
- [`docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`](./2026-12-13-mfg-seed-contract.md)
- [`docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`](./2026-12-20-mfg-offer-lifecycle-adr.md)
- [`docs/superpowers/specs/2026-12-29-mfg-real-live-offers-design.md`](./2026-12-29-mfg-real-live-offers-design.md)
- [`docs/superpowers/specs/2026-12-13-mfg-seed/`](./2026-12-13-mfg-seed/)
- `mfg/src/main/resources/seed/`, `mfg/src/test/java/` (`CoreSeedContractTest`, `SeedDriftGuardTest`, `SeedPlacement`), `mfg/AGENTS.md`

**Verification boundary:** This is a Draft design-only document. No application changes are included, and no passing test is claimed here. The commands in the slices are required verification for the eventual implementation PRs.
