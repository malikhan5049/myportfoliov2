# MFG Data Readiness — 13-City CORE Gaps and Freshness Re-verification

**Date:** 2027-01-02
**Issue:** Refs #71 (references #52, #62; companion to live-source work in #108)
**Status:** Proposed — design-only, pending owner review
**Classification:** Extra-large data-readiness slice (design only; no implementation in this PR)
**Companion to:** `2026-12-12-mfg-design.md` (D7, D16, D18, D19, D21, D22), `2026-12-13-mfg-seed-contract.md`, `2026-12-22-mfg-nationwide-offer-data-design.md`, `2026-12-20-mfg-offer-lifecycle-adr.md`, `2026-12-29-mfg-real-live-offers-design.md`

## Relationship to the #52 readiness design

This document is the **execution/curation plan** for closing the 13 gap cities and re-verifying CORE freshness (issue #71, PR #156).

The companion spec `docs/superpowers/specs/2027-01-02-mfg-data-readiness-design.md` (issue #52, PR #163) governs the **readiness gate and governance**: all 23 registry cities at the existing CORE floors, `KNOWN_GAPS` empty, seven-day `Asia/Riyadh` freshness, and no Plan 4/5 or real-user trial until that gate is met. This plan defers to that gate: `KNOWN_GAPS` exceptions recorded here are interim curation bookkeeping only and do not satisfy #52 readiness; any waiver requires an explicit owner decision. Owner questions stay attributed per issue: §8 below carries the #71 curation questions; the #52 design carries the #52 gate/governance questions.

## 1. Problem and current evidence

Issue #71 tracks two recurring data-readiness obligations for the curated MFG CORE seed:

1. Thirteen of the 23 registry cities are below the per-city CORE floor and recorded in
   `CoreSeedContractTest.KNOWN_GAPS` and the seed contract's exception table.
2. The 7-day `mfg.lifecycle.freshness-ttl-days` gate makes CORE rows expire unless a human or agent
   re-verifies each one against its live `source_url` and re-dates `last_verified_at`.

The issue body also carries a 2026-12-15 snapshot of pre-CORE data issues. That snapshot is partly
stale. Audited against the current seed CSV files on 2027-01-02 (baseline `c374185`):

| Area              | Current evidence (2027-01-02)                                                                                                                                                                                                                                                           |
| ----------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| CORE set          | 15 CORE rows: 9 national `ONLINE`, 5 `IN_STORE` (2 Riyadh ENTERTAINER and 3 merchant-wide Tamimi flyers) and 1 merchant-wide STC `BOTH` offer.                                                                                                                                          |
| Per-city floor    | 10 registry cities meet both floors; 13 remain in `KNOWN_GAPS`, each with verified CORE count 9 (online only) and physical CORE count 0: `MECCA`, `TAIF`, `QATIF`, `YANBU`, `ALULA`, `HAIL`, `ABHA`, `KHAMIS_MUSHAIT`, `JAZAN`, `NAJRAN`, `AL_BAHAH`, `SAKAKA`, `ARAR`.                 |
| Branch registry   | 39 branches across 10 cities (Riyadh, Jeddah, Dammam, Khobar, Medina, Dhahran, Al Ahsa, Jubail, Tabuk, Buraydah); none in the 13 gap cities.                                                                                                                                            |
| Freshness         | All 15 CORE rows carry `last_verified_at=2026-12-31` (Asia/Riyadh). Under the 7-day gate they become stale after 2027-01-07, so the clock-driven contract test will fail unless they are re-verified live and re-dated.                                                                 |
| CORE prices/flyer | 5 CORE rows carry `price_sar` (2 with `original_price_sar`); 3 CORE rows carry `flyer_url`/`flyer_pages`. The global price and flyer quotas are currently met.                                                                                                                          |
| CARD eligibility  | 41 CARD rows still have empty `card_keys`; only 2 CORE CARD rows carry a scope (`card_issuers=STC Bank`). The contract allows scoped or D2-5 fallback rows, but CORE coverage is thin for the "my cards" filter.                                                                        |
| Known metadata    | Branch Arabic addresses are 0/39 and no literal `?` placeholders remain. Card products: 0/12 `name_ar`, 6/12 empty `network`, 12/12 empty `image_url`; `snb-wessam-gold-world` now has `source_url=https://kredit.ae/sa/banks/saudi-national-bank-snb` and an empty `image_url`.        |
| Already resolved  | `sale-seasons.csv` has 7/7 `source_url` values; the ENTERTAINER price conflict is resolved in `membership-programmes.csv` notes (KSA 2027 published at SAR 285); sale-seasons and CORE rows pass the current contract tests.                                                            |
| Still open        | `tim-hortons-riyadh-22` in `branches.csv` sits in Jeddah (naming inconsistency); `entertainer-ksa-princes-coffee-1` remains a BACKGROUND row with coordinates and empty `city` and is rejected as `MISSING_CITY`; BACKGROUND rows still contain historical directory/aggregate sources. |

The hard constraint is honesty: no invented offers, branches, coordinates, addresses, prices or
Arabic copy. A gap is closed only by real, verifiable public data or recorded as a documented
contract exception.

## 2. Goals and non-goals

### Goals

- Close the 13 `KNOWN_GAPS` cities to the per-city floor (≥3 servable CORE offers within 10 km,
  ≥1 physically placeable `IN_STORE`/`BOTH` offer), removing each city from `KNOWN_GAPS` only when
  both floors are met; record any genuinely unfillable city as a current documented exception with a
  city-specific source plan and matching verified count (interim #71 bookkeeping; it does not
  satisfy the #52 readiness gate).
- Keep every CORE row traceable to a specific published offer page (`source_url`) and current
  `last_verified_at`; re-verify and re-date expiring rows rather than re-shipping old dates.
- Resolve the remaining CORE-blocking pre-CORE data issues from the issue snapshot, and explicitly
  close or defer the stale/non-blocking ones with evidence.
- Leave a repeatable, documented freshness re-verification routine that a curator or agent can run
  without changing serving logic, schema or API.
- Keep the single enforcement boundary intact: `CoreSeedContractTest`, `SeedDriftGuardTest` and the
  seed contract remain the gate; data and contract prose change together.

### Non-goals

- No schema, entity, Liquibase, REST API or generated-layer change; no frontend UI change; no change
  to the 23-city registry or the 7-day freshness TTL.
- No Plan 4 calendar/timing implementation; only the `sale-seasons.csv` data it consumes (already
  sourced).
- No automated re-verification service, new scheduler, live-source adapter expansion or paid data
  account; live ingestion remains the #108 workstream.
- No invented or translated copy, no relaxed floor, no city removal, no paid geocoding or scraping
  behind logins/paywalls, and no secrets or cardholder data.

## 3. Assumptions for owner confirmation

- **A1 — Evidence baseline:** the 2027-01-02 CSV audit above supersedes the 2026-12-15 issue snapshot;
  items already resolved are closed rather than reworked.
- **A2 — No spend:** curation uses free public pages, brand store locators and the existing
  OSM Overpass approach only; no paid API, affiliate account or infrastructure is provisioned.
- **A3 — Freshness remains manual in this issue:** the 7-day gate is unchanged and re-verification is
  a curation activity; automation is deferred to the live-source roadmap.
- **A4 — Placement semantics unchanged:** the D6 placement rule (city-name match plus 10 km centre
  radius for coordinate rows; verified branch in the city for merchant-wide rows) is the only
  counting rule.

## 4. Options and trade-offs

### 4.1 Closing the 13 city gaps

| Option                                                     | Approach                                                                                                                                                                                                            | Trade-offs                                                                                                                                                                                    |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A — City-by-city offer curation                            | Work through each gap city, find a local merchant and a branch-specific published offer page, add branch + offer.                                                                                                   | Highest per-city specificity, but roughly 13 separate sourcing passes; slowest path and fragile for cities with few published local offers.                                                   |
| B — Merchant-leverage branch registry + merchant-wide CORE | First add verified branches (brand locators/OSM) in gap cities for merchants that already have a specific-page merchant-wide CORE offer, or verify one such offer; then add city-specific offers only where needed. | One verified branch can make an existing merchant-wide CORE flyer/offer count for a city; fastest honest path to the physical floor. Requires careful source verification and city placement. |
| C — Rely on national ONLINE offers alone                   | Add more national ONLINE CORE rows and count them for every city.                                                                                                                                                   | Does not satisfy the `≥1 physical` floor; every gap city would keep an empty physical section. Rejected.                                                                                      |
| D — Relax the floor or drop gap cities                     | Lower the floor or remove cities from the registry.                                                                                                                                                                 | Violates the owner ruling (D6 option B) and the fixed registry; rejected.                                                                                                                     |
| E — Live feeds / automated ingestion                       | Fetch live offers/cities and re-verify automatically through source adapters.                                                                                                                                       | Better long-term freshness, but outside #71, depends on source terms/adapters, and adds runtime complexity; tracked by #108.                                                                  |

**Recommendation:** a hybrid of **B then A** — merchant-leverage branch and national-offer closure
first, city-specific branch/offer curation for what remains, and documented gap exceptions only
after a live-source pass per city. Never relax the floor or fabricate rows.

### 4.2 Freshness re-verification

| Option                                  | Approach                                                                                                                                                     | Trade-offs                                                                                                                                              |
| --------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A — Manual checklist/runbook            | Document a repeatable live re-verification pass before demos/releases and at least every 7 days while active; update `last_verified_at` and the seed copies. | Zero code, honest, aligned with existing curation; relies on human scheduling and discipline.                                                           |
| B — Read-only audit helper              | Add a small script that reports CORE rows approaching expiry and per-city floor/gap counts.                                                                  | Convenient, but duplicates `CoreSeedContractTest` logic and risks drift from the single enforcement boundary; not required if the test output is clear. |
| C — Scheduled automatic re-verification | Re-fetch each `source_url` on a schedule and auto-date rows.                                                                                                 | Fragile selectors, source terms/robots and anti-bot risks, false confidence if a page changes; belongs in the live-source workstream (#108).            |

**Recommendation:** **A** for #71. Optionally revisit **B** only if the contract test output proves
insufficient during curation; defer **C** to #108.

## 5. Recommended approach and data/API sketch

### 5.1 Data model and contract impact

No schema, entity, Liquibase or API changes. The interface is the existing seed CSV contract plus
the derived contract test:

- **Branches:** add rows to `branches.csv` with registry-valid `city` (exact `name_en`), coordinates
  within 10 km of the city centre, non-blank public `source_url`, published address only where
  available, and a stable `branch_key` in `<merchant_slug>-<city>-<short-slug>` form. A branch only
  counts as verified when city, coordinates and `source_url` are all present.
- **Offers:** add/promote CORE rows only with a specific publishing offer page (`source_url`),
  `last_verified_at` set to the live verification date in `Asia/Riyadh`, stable `offer_key`, and
  no invented fields. A merchant-wide CORE row (`city` empty, no coordinates) counts as physical in
  city X only when that merchant has a verified branch in X. A coordinate-bearing row counts only
  when its `city` equals X's `name_en` and its coordinates are within 10 km of X's centre.
- **Card eligibility:** for CORE CARD rows, populate `card_issuers` / `card_networks` /
  `card_types` or resolvable `card_keys` only from published card-offer wording; otherwise keep the
  D2-5 text-only fallback. Never guess a card product or network.
- **Gap bookkeeping:** `KNOWN_GAPS` in `CoreSeedContractTest` and the markdown exception table in
  `2026-12-13-mfg-seed-contract.md` stay in step. Remove an entry only when both floors are met;
  update the verified count when it changes; an unrecorded or stale gap fails the test.
- **Seed shipping:** curate under `docs/superpowers/specs/2026-12-13-mfg-seed/`, then copy
  byte-identically to `mfg/src/main/resources/seed/`; `SeedDriftGuardTest` enforces the copy.
- **No new runtime endpoint/table.** Curators use existing CSV files, the contract tests and
  `CoreSeedContractTest`/`SeedDriftGuardTest` output as the operating interface.

### 5.2 Curation playbook per gap city

1. Check existing source plans in the contract exception table and the current KNOWN_GAPS row;
   avoid repeating the Tamimi locator checks already recorded for 2026-12-23 unless a new store may
   have appeared.
2. Look first for merchants already represented by a specific-page merchant-wide CORE offer (or an
   easily verified one) that have a store in the city; confirm the branch from the official locator
   or OSM, record coordinates, address only if published, and `source_url`.
3. If no merchant-leverage path exists, find city-specific published offer pages (merchant/mall
   promotion pages, card-offer detail pages) and verify the branch inside 10 km of the city centre.
4. Add only rows that pass the strict CORE rules and global quotas; write the live verification date
   to `last_verified_at`; run `CoreSeedContractTest` and `SeedDriftGuardTest`.
5. If the city still cannot reach both floors from live public sources, record a documented gap
   exception with the current verified count and a refreshed city-specific source plan; do not
   invent or relax data. Such an exception is interim curation bookkeeping and does not satisfy the
   #52 readiness gate, which requires `KNOWN_GAPS` empty unless the owner explicitly waives it.

### 5.3 Freshness runbook

1. Choose a verification date in `Asia/Riyadh`; before a demo or release, and at least every 7 days
   while a CORE demo is active.
2. For every CORE row, open its `source_url` live, confirm the offer is still published with the
   same core terms, and either re-date it to the verification date or withdraw/demote it if no
   longer valid (a row that is no longer live must not be silently re-dated).
3. Re-run the contract tests; the clock-driven freshness test must pass on the verification date and
   every CI run while the dataset is fresh.
4. Record the verification date and any withdrawals in the PR/issue log; note the next expiry date
   (verification date + 7 days) in the handoff.

## 6. Privacy, security and cost considerations

- **Privacy:** no user personal data is collected or processed. Branch coordinates and addresses are
  public business locations already published by the merchant or OSM; do not collect personal
  contact details beyond published business phone numbers.
- **Security:** never commit tokens, credentials, cardholder data or card numbers/CVV; card product
  metadata stays issuer/name/network/type/tier/image only per design D13. Do not scrape behind a
  login, paywall or anti-bot control; respect robots/terms and rate-limit OSM Overpass requests.
- **Attribution/licensing:** keep the specific `source_url` on every CORE row; write original short
  summaries rather than copying copyrighted prose or flyer images; preserve CC BY attribution
  metadata where live sources are used (not part of this seed slice).
- **Cost:** zero infrastructure/API spend; no paid geocoding or accounts. The cost is curation time
  (13 city passes plus recurring re-verification) and CI time; no new cloud resources or services
  are provisioned.

## 7. Phased implementation plan

Each slice is a separate implementation PR referencing #71; only the final slice should close #71 if
the owner agrees. Data edits must keep the two seed directories byte-identical and the contract tests
green, with a live source check for every new/changed CORE row.

### Slice S — Small: baseline reconciliation, hygiene and runbooks

Scope:

- Record the 2027-01-02 baseline (13 gap cities with verified count 9/physical 0, 15 CORE rows,
  expiry date 2027-01-07) and reconcile the issue's 2026-12-15 known-issues list as resolved,
  deferred or open in the linked docs/issue notes.
- Add the freshness re-verification runbook and city curation playbook (from §5.2–5.3) to the
  appropriate seed/contract docs.
- Resolve low-risk hygiene items that do not require new sourcing:
  - `tim-hortons-riyadh-22` naming inconsistency (fix in a coordinated seed update while preserving
    branch identity; do not rename opportunistically outside the batch).
  - `entertainer-ksa-princes-coffee-1`: confirm the published city for its coordinates and fill the
    registry `city` if the source confirms it, otherwise leave it as a documented BACKGROUND
    rejection; never promote it to CORE without a verified city.
  - Confirm/close the already-resolved items (membership price, sale-seasons `source_url`,
    `snb-wessam-gold-world` alignment) and explicitly defer non-CORE metadata gaps (`name_ar`,
    missing `network`/`image_url`) until they block eligibility/display.
- Re-verify and re-date the 15 existing CORE rows if the pass happens after 2027-01-07, so the
  freshness test stays green.

Acceptance criteria:

1. Baseline table matches the current CSVs and contract tests; all 13 gap cities and 15 CORE rows
   are accounted for.
2. Runbooks are checked in and cover live re-verification, expiry dating in `Asia/Riyadh`, and
   city/gap bookkeeping.
3. Hygiene changes are traceable, keep `SeedDriftGuardTest` byte-identical, and exist only where
   evidence permits; unresolved items are explicitly documented, not silently dropped.
4. `CoreSeedContractTest` and `SeedDriftGuardTest` pass; docs formatting (`prettier --check` on
   changed files) and `git diff --check` pass.

### Slice M — Medium: first-wave gap closure (merchant leverage)

Scope:

- Close the first wave of gap cities (target at least half of the 13, in batches chosen by verified
  branch/offer availability) using merchant-leverage branches and verified merchant-wide CORE offers
  where available, plus city-specific offers where needed.
- Add verified branches only with registry-valid city, coordinates within 10 km of city centre, and
  a public `source_url`; add/promote only strict CORE rows with specific offer-page URLs and fresh
  `last_verified_at`.
- Remove each closed city from `KNOWN_GAPS` and the contract table only after both floors are met;
  keep counts and source plans current for remaining gaps.
- Re-verify current CORE rows in the same live pass so freshness stays green.

Acceptance criteria:

1. Every closed city has ≥3 servable CORE offers and ≥1 physical `IN_STORE`/`BOTH` under the D6
   placement rule, with all rows traceable to live specific offer pages and current dates.
2. No row is invented, no floor is relaxed, no city is dropped; remaining `KNOWN_GAPS` entries match
   their computed verified counts and refreshed source plans.
3. Global CORE quotas remain met; `CoreSeedContractTest` (floor, quotas, strict rules, freshness)
   and `SeedDriftGuardTest` pass; docs copy updated.
4. Changed-file formatting and `git diff --check` pass.

### Slice L — Large: remaining cities, CORE hygiene and ongoing freshness

Scope:

- Close the remaining gap cities or record each genuinely unfillable city as a current documented
  exception with verified count and source plan after a complete live-source pass (interim #71
  bookkeeping; the #52 readiness gate stays unmet pending an explicit owner waiver).
- Resolve remaining CORE-blocking pre-CORE issues: scoped/product-linked eligibility for CORE CARD
  rows where published (no guessed card data), verified source URLs, published-only Arabic copy
  (otherwise keep `MISSING_ARABIC` and the English-only badge path), and any CORE row repairs
  surfaced by the audit.
- Perform a final live re-verification pass on the full CORE set and write current dates; document
  the next expiry/handoff date and the recurring cadence.
- Update the contract prose/exception table, `KNOWN_GAPS`, design/issue references and acceptance
  evidence.

Acceptance criteria:

1. All 23 registry cities meet both floors and have been removed from `KNOWN_GAPS` with matching
   verified counts; if a city remains genuinely unfillable, it stays in `KNOWN_GAPS` with a refreshed
   city-specific source plan as an interim exception that leaves the #52 readiness gate unmet
   pending an explicit owner waiver. Unrecorded/stale gaps fail the contract test.
2. Every CORE row has a specific offer-page `source_url` and current `last_verified_at`; every
   global quota and strict rule is retained; CORE CARD rows have published-only eligibility data
   where the source states it.
3. Both seed directories are byte-identical; `CoreSeedContractTest`, `SeedDriftGuardTest` and any
   affected backend unit tests pass; no schema/API/UI change was introduced.
4. Freshness cadence and next re-verification date are recorded; docs formatting and
   `git diff --check` pass.

## 8. Open questions for owner — #71 curation plan (with recommended defaults)

1. **Acceptance of documented gap exceptions after curation:** if a city cannot meet both floors
   from live public sources after one complete source pass, should it stay as a documented
   `KNOWN_GAPS` exception (keeping the city in the registry/picker) rather than dropping the city or
   relaxing the floor? **Recommended default:** yes — record the verified count and refreshed source
   plan as interim #71 bookkeeping; never fabricate or relax. This does not satisfy the #52 readiness
   gate, which still requires `KNOWN_GAPS` empty unless the owner explicitly waives it.
2. **Freshness cadence and ownership:** should CORE re-verification be manual before demos/releases
   and at least every 7 days while a demo is active, with automated re-verification deferred to the
   live-source workstream? **Recommended default:** yes — manual runbook in #71; revisit automation
   under #108.
3. **Curation priority order:** should gap cities be closed in merchant-leverage order (chains with
   verified branches/offers that unlock several cities first), with no special city priority?
   **Recommended default:** yes — merchant-leverage first, then city-specific; owner hands-on
   Riyadh/Khobar already meet the floor.
4. **Pre-CORE hygiene scope:** should this effort fix only CORE-blocking/contract-gated data issues
   and leave historical BACKGROUND rows and non-blocking card metadata (`name_ar`, missing
   `network`/`image_url`) deferred unless needed? **Recommended default:** yes — CORE-blocking first;
   never invent missing network/Arabic/image data.
5. **Arabic policy for new CORE rows:** should curation harvest published Arabic where it exists and
   keep the `MISSING_ARABIC` warning/English-only badge fallback where the source is English-only?
   **Recommended default:** yes — unchanged contract policy; never translate or invent copy.
6. **`entertainer-ksa-princes-coffee-1` disposition:** should it be corrected only if its live
   source confirms the registry city, otherwise kept as a documented BACKGROUND rejection?
   **Recommended default:** yes — source-confirm `city` first; never promote it to CORE without a
   verified city.
