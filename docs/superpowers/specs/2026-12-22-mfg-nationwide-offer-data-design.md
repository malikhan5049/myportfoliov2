# MFG Nationwide Offer Data Readiness — Design

**Date:** 2026-12-22
**Status:** Approved
**Companion to:** `2026-12-12-mfg-design.md` (D7, D16, D18, D19, D21, D22), `2026-12-13-mfg-seed-contract.md`, `2026-12-20-mfg-offer-lifecycle-adr.md`
**Branch:** `feat/mfg-offer-data-readiness`

## Intent

Replace the two-city (Riyadh/Khobar) demo data setup with an honest nationwide Saudi offer-data foundation. Users in every major Saudi city can pick their city and see servable offers that are real, sourced and verified.

This is a small, bounded data-readiness slice — not the full production dataset. It covers the city registry, the seed-contract rules, the curated seed rows needed for the 23 approved cities, and the frontend picker. The 250–400 row production catalogue, live feeds and automated re-verification remain later work.

## Goals

- One shared, testable city registry of the 23 approved Saudi cities across all regions, replacing the two-city hardcoding in the frontend and the two-city allowlist in the contract test.
- A searchable city picker in the browse and home surfaces, with English and Arabic labels from i18n, preserving the existing default city (Riyadh), default radius (10 km), geolocation and map behaviour.
- A seed contract that requires every registry city to have servable CORE offers, while keeping every existing strict rule and quota.
- A curated seed set with verified branches and offers for all 23 cities, byte-identical between `docs/superpowers/specs/2026-12-13-mfg-seed/` and `mfg/src/main/resources/seed/`, protected by drift tests.
- Honest freshness: the 7-day hard gate stays, CORE rows are re-verified and dated at curation time, and staleness is surfaced as a recurring curation obligation rather than hidden.

## Non-goals / anti-goals

- **No invented data.** No invented offers, branches, coordinates, addresses or Arabic copy. A missing city is a curation gap to fill from a real source, never a reason to synthesize a row.
- **No production dataset build.** The 250–400 row target, additional source domains and mall/source sweeps beyond meeting the per-city floor are out of scope.
- **No live feeds or provider adapters.** No affiliate/partner/card-network ingestion, no new importer trigger, no file-drop or scheduler change.
- **No automated re-verification service.** Freshness stays a date + TTL gate; re-verification is a curation activity.
- **No schema, entity or API change.** Offers, branches and the nearby endpoint already carry city as a string and search by latitude/longitude + radius; no Liquibase changelog, generated-layer edit or API contract change is needed.
- **No runtime geocoding.** Coordinates come from the curated registry and curated branches, not from a geocoder at request time.
- **No picker redesign beyond the city control.** No map/radius/geolocation regression, no new UI framework or dependency, no unrelated landing-page redesign.
- **No edits to `main` and no work outside the feature branch.** Generated entity layers remain untouched.

## Constraints

- Follow `AGENTS.md`, `mfg/AGENTS.md` and the seed contract's "single enforcement boundary": the importer enforces only rules written in the seed contract, so any new city validation must be written there first.
- Every visible UI string uses an i18n key present in both `en` and `ar-ly`; Arabic is `ar-ly`, never a bare `ar` bundle.
- Contract tests derive their expected values from the registry and CSV content, never from a frozen hand-written list of city keys or offer keys.
- `docs/superpowers/specs/2026-12-13-mfg-seed/` is the curated source; `mfg/src/main/resources/seed/` is its byte-identical shipped copy. Curate in `docs/`, then copy.
- Current shipped state (verified 2026-12-22): `CityKey` is `'RIYADH' | 'KHOBAR'`; `location.ts`, `LocationPicker.tsx`, `BrowseResults.tsx`, `UserHome.tsx` and `CoreSeedContractTest.java` hardcode those two cities; `CoreSeedContractTest` enforces 12–15 CORE rows; `cities.csv` does not yet exist in either seed directory; `SeedDriftGuardTest` compares every `*.csv` file in the two seed directories.
- Existing seed rows verified 2026-12-18 are subject to the 7-day `mfg.lifecycle.freshness-ttl-days` gate and expire around 2026-12-25.

## Decisions

### D1 — City registry is a curated `cities.csv`, shipped byte-identically

Add `cities.csv` to `docs/superpowers/specs/2026-12-13-mfg-seed/` and the same bytes to `mfg/src/main/resources/seed/`. `SeedDriftGuardTest` already enumerates every `*.csv` file in both directories and compares bytes, so the new file is covered with no new drift mechanism. `SeedDriftGuardTest` also needs an assertion that `cities.csv` is present and non-empty.

Columns:

| Column      | Type    | Notes                                                          |
| ----------- | ------- | -------------------------------------------------------------- |
| `city_key`  | string  | Stable uppercase key, unique. Frontend/TS and Java lookup key. |
| `name_en`   | string  | English label; also the exact `city` value used in seed CSVs.  |
| `name_ar`   | string  | Arabic label, used for `ar-ly` UI copy.                        |
| `latitude`  | decimal | City centre latitude (WGS84, 5+ decimal places).               |
| `longitude` | decimal | City centre longitude (WGS84, 5+ decimal places).              |
| `region`    | string  | Saudi region name (metadata; not rendered as a UI string yet). |

The approved 23-city registry (initial values; the builder verifies each centre against OSM/public gazetteer sources before shipping, keeping the key and names fixed):

| `city_key`       | `name_en`      | `name_ar` | `latitude` | `longitude` | `region`         |
| ---------------- | -------------- | --------- | ---------- | ----------- | ---------------- |
| `RIYADH`         | Riyadh         | الرياض    | 24.7136    | 46.6753     | Riyadh           |
| `JEDDAH`         | Jeddah         | جدة       | 21.4858    | 39.1925     | Makkah           |
| `MECCA`          | Mecca          | مكة       | 21.3891    | 39.8579     | Makkah           |
| `MEDINA`         | Medina         | المدينة   | 24.4672    | 39.6111     | Madinah          |
| `TAIF`           | Taif           | الطائف    | 21.2703    | 40.4158     | Makkah           |
| `DAMMAM`         | Dammam         | الدمام    | 26.4207    | 50.0888     | Eastern Province |
| `KHOBAR`         | Khobar         | الخبر     | 26.2172    | 50.1971     | Eastern Province |
| `DHAHRAN`        | Dhahran        | الظهران   | 26.2362    | 50.1544     | Eastern Province |
| `AL_AHSA`        | Al Ahsa        | الأحساء   | 25.3637    | 49.5877     | Eastern Province |
| `JUBAIL`         | Jubail         | الجبيل    | 27.0046    | 49.6460     | Eastern Province |
| `QATIF`          | Qatif          | القطيف    | 26.5196    | 50.0115     | Eastern Province |
| `YANBU`          | Yanbu          | ينبع      | 24.0895    | 38.0618     | Madinah          |
| `ALULA`          | AlUla          | العلا     | 26.6085    | 37.9238     | Madinah          |
| `TABUK`          | Tabuk          | تبوك      | 28.3835    | 36.5662     | Tabuk            |
| `BURAYDAH`       | Buraydah       | بريدة     | 26.3260    | 43.9750     | Qassim           |
| `HAIL`           | Hail           | حائل      | 27.5219    | 41.6907     | Ha'il            |
| `ABHA`           | Abha           | أبها      | 18.2164    | 42.5053     | Asir             |
| `KHAMIS_MUSHAIT` | Khamis Mushait | خميس مشيط | 18.3061    | 42.7333     | Asir             |
| `JAZAN`          | Jazan          | جازان     | 16.8892    | 42.5511     | Jazan            |
| `NAJRAN`         | Najran         | نجران     | 17.4917    | 44.1322     | Najran           |
| `AL_BAHAH`       | Al Bahah       | الباحة    | 20.0129    | 41.4677     | Al Bahah         |
| `SAKAKA`         | Sakaka         | سكاكا     | 29.9697    | 40.2064     | Al Jawf          |
| `ARAR`           | Arar           | عرعر      | 30.9754    | 41.0381     | Northern Borders |

### D2 — Seed CSV `city` values resolve against the registry

- `branches.csv` `city` is required and must equal a registry `name_en` exactly (after trimming). An unknown city rejects the branch row — a branch that cannot be placed in a known city is not usable by the radius search.
- `offers.csv` keeps its existing shape: `city` is empty for merchant-wide offers; a branch-specific row with coordinates must name a registry `name_en`. Existing values `Riyadh` and `Khobar` remain valid unchanged.
- Backend adds a small Java `CityRegistry` (in the importer package, used by import validation and contract tests) that reads `cities.csv` from the shipped seed resources. It exposes the ordered entries, lookup by English name and key, and validates schema/uniqueness. `BranchRegistryImportService` and `CsvOfferSourceAdapter` validate city names through it. The seed contract is updated with the new `UNKNOWN_CITY` rejection/validation rules before the importer change so the enforcement boundary stays honest.
- `Background` rows remain importable as today; no `dataset_tier` change.
- No entity, database or REST change: nearby search already takes `lat`, `lon`, `radius`, and returns online plus nearby offers.

### D3 — Frontend city list is a derived typed registry with a drift test

Add `mfg/src/main/webapp/app/modules/browse/cities.ts` containing the ordered list of all 23 entries (`CityKey`, `nameEn`, `nameAr`, latitude/longitude, region, label key). `CityKey` in `api/types.ts` is derived from this registry (a union of the 23 keys) rather than hand-written in two places; `CITY_CENTRES` in `location.ts` is derived from it; `isCityKey` checks registry membership; `locationLabelKey` and city-label helpers use the new label-key lookup.

Drift between `cities.csv` and the frontend registry is prevented by a Vitest guard that parses the shipped `mfg/src/main/resources/seed/cities.csv` (via `node:fs`) and asserts exact 1:1 equality on keys, order, English names, Arabic names, coordinates and regions. The same test asserts both `i18n/en/mfgBrowse.json` and `i18n/ar-ly/mfgBrowse.json` contain every `mfgBrowse.city.<key lowercased>` key, with `en` matching `name_en` and `ar-ly` matching `name_ar`. A backend test (`CityRegistryTest`) separately validates the shipped CSV itself (23 entries, unique keys, non-empty names/regions, coordinates inside Saudi bounds). Any edit to one side without the other fails a test.

### D4 — i18n for city labels and picker chrome

City names stay under `mfgBrowse.city` using the lowercased registry key as the leaf: existing `riyadh` and `khobar` plus `jeddah`, `mecca`, `medina`, `taif`, `dammam`, `dhahran`, `al_ahsa`, `jubail`, `qatif`, `yanbu`, `alula`, `tabuk`, `buraydah`, `hail`, `abha`, `khamis_mushait`, `jazan`, `najran`, `al_bahah`, `sakaka`, `arar`. Both `en` and `ar-ly` bundles are updated.

New picker chrome keys in both bundles: `mfgBrowse.location.searchCitiesLabel`, `mfgBrowse.location.searchCitiesPlaceholder`, `mfgBrowse.location.noCitiesMatch`. Region values are metadata only and are not rendered in this slice; if the UI later shows them, they need their own i18n keys.

### D5 — `LocationPicker` becomes a searchable list

Replace the two hard-coded city buttons with:

- A labelled search input (`type="search"` or text input with `aria-label`) filtering the registry by localized city name (English and Arabic names checked, case-insensitive) and by key.
- A selectable list of city options rendered as buttons in a list (or equivalent accessible listbox), showing the localized city label, with the selected city marked (`aria-pressed` / current styling). Selecting calls the existing `onSelectCity(cityKey)` callback; the list is scrollable if long and shows all cities when the search box is empty.
- The existing "Use my location" primary/secondary button stays unchanged in behaviour.

Search state is local UI state; no store shape change beyond the wider `CityKey` union. Geolocation flow (`setGeolocationCoords`), persistence in `localStorage` under `mfg.browse.city`, default city `RIYADH`, default radius `10000`, max radius and map view remain exactly as today. Invalid or legacy stored city values fall back to Riyadh. Cypress selectors are updated for the new option controls while keeping the existing `location-picker` container hook.

### D6 — Seed contract widens to a per-city floor

Replace the "12–15 CORE rows, focused on Riyadh and Khobar" rule with:

- **Per-city floor:** for each of the 23 registry cities, at least **3 CORE offers** are servable within 10 km of the city's registry centre. A physical offer (`IN_STORE` or `BOTH`) counts for a city when it is branch-specific with coordinates within 10 km of that centre, or merchant-wide for a merchant with a verified branch in that city within 10 km of that centre (same placement logic the current contract test uses, now driven by the registry). At least **1** of each city's floor offers must be a physically placeable `IN_STORE`/`BOTH` offer. National `ONLINE` CORE offers count toward every city's floor because they appear in that city's online section (they have no radius slot, design D19). One national CORE row can count for several cities.
- **No upper cap on CORE rows.** The 12–15 test is deleted. Total CORE count is minimum-only, derived from city coverage, not a fixed range. A curation target of roughly 75–100 rows gives margin against future withdrawals but is not enforced.
- **Existing global quotas remain** across the full CORE set: ≥5 dining/entertainment stated-discount offers with a specific offer-page `source_url`; ≥5 offers with `price_sar` and at least one with `original_price_sar`; ≥3 grocery flyer offers with `flyer_url` and `flyer_pages`; ≥2 `ONLINE`; ≥5 placeable `IN_STORE`; eligibility mix across `NONE` / `PROGRAMME` / `CARD` with scoped and/or product-linked card examples; Arabic coverage/no-placeholder rules.
- **Strict per-row rules unchanged:** every CORE row has `source_url` pointing at the specific publishing offer page and a `last_verified_at` date; no invented offers; prices as advertised; stable `offer_key`; Arabic copy only where published; unknown card/programme references rejected; coordinate rows must have a registry city.
- `BACKGROUND` remains importable but unserved, including historical rows whose sources are directories or aggregates.

Update `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` itself (files table, `city` enum, demo-core section, row counts, city coverage) and update the scope statements in `docs/superpowers/specs/2026-12-12-mfg-design.md` that defer cities beyond Riyadh/Khobar (demo policy, D18 branch priority, open item 9, demo/first-user scope) so they describe the nationwide foundation and leave density/production expansion open.

### D7 — Freshness stays a 7-day hard gate

`mfg.lifecycle.freshness-ttl-days` stays 7 days; serving logic is unchanged. Curation re-verifies every promoted, retained or newly added CORE row against its live `source_url` and writes the transcription date into `last_verified_at`. The current seed rows verified 2026-12-18 expire around 2026-12-25 under that gate; they must be re-verified and re-dated, not merely re-shipped. The design and contract documents note that the dataset needs periodic re-verification (at minimum before a demo or release) and that expiry produces honest empty states rather than stale offers.

### D8 — Curation plan

- Re-verify the existing BACKGROUND rows (the historical 2026-12-13 draft and any rows not yet re-verified) and promote only those that pass the strict CORE rules and city placement checks; keep the rest as BACKGROUND calibration data.
- Keep the existing CORE rows that still pass and re-date them after verification.
- Fill city gaps with verified branches and offers: branches from published source pages/OSM (the existing Overpass-first approach) with coordinates, `address_en`/`address_ar` only where published, `source_url` and stable `branch_key`; offers from specific published offer pages, with merchant-wide national offers backed by registry-covered branches where appropriate.
- Keep every CORE row traceable to a live page. If a city cannot reach the floor from real pages, record the gap and source plan rather than fabricating rows; the contract test is the gate.
- Edit the curated CSV files under `docs/superpowers/specs/2026-12-13-mfg-seed/`, then copy them byte-identically to `mfg/src/main/resources/seed/` (including the new `cities.csv`).
- Update contract/design prose and derived tests alongside the data so the contract remains the single source of enforced rules.

## Verification

- **Backend contract/unit:** `CityRegistryTest` for the 23-city CSV; updated `CoreSeedContractTest` asserting the registry allowlist, per-city placeability floor (including at least one physical `IN_STORE`/`BOTH` per city), placement logic driven by registry centres, and all retained global quotas/strict rules; removed 12–15 count test; updated `CsvOfferSourceAdapterTest`/`BranchRegistryImportServiceIT` expectations for registry validation and row counts; `SeedDriftGuardTest` proving `cities.csv` and all seed CSVs are byte-identical and present.
- **Backend integration:** nearby search tests for representative cities including Mecca, Medina and Taif at their registry centres with 10 km radius, asserting the placeable CORE offers appear and city/eligibility/category filters still work (Testcontainers PostGIS required).
- **Frontend:** Vitest for `cities` registry drift against shipped `cities.csv`, i18n key coverage and label accuracy in `en` and `ar-ly`, `location.ts` city validation/persistence/default fallback, `LocationPicker` search/filter/selection/accessibility/Use-my-location, `BrowseResults`/`UserHome` city labels and city switching, and store slice defaults with the wider `CityKey` union.
- **Suites and hygiene:** `npm run backend:unit:test --workspace mfg` and `npm run webapp:test --workspace mfg`; targeted Prettier on changed files; `git diff --check`.

## Parts left to the builder

- Exact component structure and keyboard interaction details for the searchable picker, and final `data-cy` names, keeping existing test hooks where practical.
- Final verification of the 23 centre coordinates against public gazetteer/OSM data (keys and names are fixed by this design).
- City-by-city curation sequencing and source choices to reach the per-city floor without inventing data; exact number of national versus local offers.
- Exact wording of the seed-contract/design-spec prose updates and the precise importer rejection code/message for a city not in the registry (must be added to the contract first).
- Whether any existing frontend/Cypress fixtures or seed-count assertions need adjustment for the expanded city list and CORE set; test-file organization.

## Acceptance criteria

1. `cities.csv` exists in both seed directories, byte-identical, with the 23 approved cities and all required columns; `SeedDriftGuardTest` and backend/frontend registry tests pass.
2. Frontend `CityKey`, centres, validation and labels derive from the registry; no `RIYADH | KHOBAR` hardcoding remains in city types, location helpers, picker, browse results or home.
3. `LocationPicker` offers searchable selection across all 23 cities with English and Arabic i18n labels; default city Riyadh, 10 km default radius, geolocation, map and persistence behaviour are unchanged; all new UI strings have keys in both `en` and `ar-ly`.
4. Seed contract and design-spec prose are updated to the city registry and per-city CORE floor; importer validation enforces the contract's city allowlist; no schema/API change.
5. The curated seed satisfies the per-city placeability floor (≥3 servable CORE offers within 10 km per city, ≥1 physical `IN_STORE`/`BOTH`), retains all global quotas and strict source/date/Arabic rules, and every CORE row has a specific offer-page `source_url` and current `last_verified_at`.
6. 7-day freshness gate remains in force; expired rows are honestly withheld until re-verified.
7. Backend and frontend tests for the changed areas pass, including representative city integration tests (Mecca, Medina, Taif), and the full mfg backend and webapp suites pass; Prettier and `git diff --check` are clean.
