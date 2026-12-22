# MFG Nationwide Offer Data Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the two-city demo seed with a 23-city registry, a per-city CORE floor with explicit documented gap exceptions, a searchable nationwide city picker, and verified curated seed rows, with no schema, entity or API change.

**Architecture:** A curated `cities.csv` ships byte-identically in `docs/superpowers/specs/2026-12-13-mfg-seed/` and `mfg/src/main/resources/seed/`. A Java `CityRegistry` reads it from the shipped resources and validates `branches.csv` and `offers.csv` city values through the importer, after the seed contract documents `UNKNOWN_CITY`. `CoreSeedContractTest` derives the 23-city per-city floor and placement semantics from the CSV and a `KNOWN_GAPS` map, with a shared test utility `SeedPlacement`. The frontend derives `CityKey`, `CITY_CENTRES` and labels from a matching `cities.ts` registry guarded by a Vitest drift test, and `LocationPicker` becomes a searchable list. Data curation re-verifies existing rows and adds real verified branches/offers per city, recording an explicit gap where a city cannot meet the floor.

**Tech Stack:** Spring WebFlux, Java 17, JUnit 5/AssertJ, Testcontainers/PostGIS, React, Redux Toolkit, TypeScript, Vitest, Cypress, Prettier.

**Spec:** `docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md` (binding). Companion docs: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` and `docs/superpowers/specs/2026-12-12-mfg-design.md`.

## Global Constraints

- No invented offers, branches, coordinates, addresses or Arabic copy. Unfillable city floors are documented `KNOWN_GAPS` exceptions, never fabricated or relaxed rows.
- No schema, Liquibase, entity, generated-layer or API contract change; nearby search stays latitude/longitude/radius based.
- Single enforcement boundary: update the seed contract before any importer rule change. The importer enforces only rules written in the contract.
- Curate in `docs/superpowers/specs/2026-12-13-mfg-seed/`, then copy byte-identically to `mfg/src/main/resources/seed/`. `SeedDriftGuardTest` must stay green.
- The 23-city list is fixed for this slice: keys `RIYADH`, `JEDDAH`, `MECCA`, `MEDINA`, `TAIF`, `DAMMAM`, `KHOBAR`, `DHAHRAN`, `AL_AHSA`, `JUBAIL`, `QATIF`, `YANBU`, `ALULA`, `TABUK`, `BURAYDAH`, `HAIL`, `ABHA`, `KHAMIS_MUSHAIT`, `JAZAN`, `NAJRAN`, `AL_BAHAH`, `SAKAKA`, `ARAR`; English names and Arabic labels exactly as in the spec D1 table.
- Every visible UI string has an i18n key in both `en` and `ar-ly`; Arabic bundle is `ar-ly`, never bare `ar`.
- Default city `RIYADH`, default radius `10000`, max radius `50000`, geolocation, map view and `localStorage` key `mfg.browse.city` stay unchanged; invalid stored city falls back to Riyadh.
- Freshness TTL stays 7 days (`mfg.lifecycle.freshness-ttl-days: 7`); every CORE row needs a specific offer-page `source_url` and a current `last_verified_at`.
- Do not edit generated entity/resource/DTO layers or `main`; work only on `feat/mfg-offer-data-readiness`. Integration tests need Docker/Testcontainers.
- Run npm commands from the repo root with `--workspace mfg`; run Gradle via `.\gradlew.bat` from `mfg/` (or use `npm run backend:unit:test --workspace mfg` for full suites).

## Review Focus

- Any non-empty `city` in `branches.csv` or `offers.csv` that is not an exact registry `name_en` must be rejected with `UNKNOWN_CITY`; blank `city` with coordinates still fails `MISSING_CITY`, and blank `city` on a merchant-wide (coordinate-less) offer stays valid.
- A registry city below the per-city floor and absent from the explicit `KNOWN_GAPS` map must fail `CoreSeedContractTest`; a stale gap entry (wrong count or for a city already meeting the floor) must also fail, never a silent skip.
- A physical CORE row in Khobar (even within 10 km of Dhahran's centre, since they are about 4.8 km apart) must not count toward Dhahran's floor; a merchant-wide physical row counts for a city only with a verified branch in that exact city within 10 km and a non-blank `source_url`. Tested in `CoreSeedContractTest` (synthetic placement) and `OfferNearbyNationalIT` (centres).
- Editing `cities.csv` without matching `cities.ts` and `en`/`ar-ly` labels must fail the Vitest drift test; legacy or unknown stored city values must fall back to Riyadh; Arabic city search must match Arabic labels.
- A CORE row older than the 7-day freshness window must be reported as stale by `CoreSeedContractTest` and honestly withheld by serving/TTL tests; curation must re-date rows, not merely re-ship them.

## Builder calls (decisions made in this plan)

- `UNKNOWN_CITY` rejection reason text is exactly `UNKNOWN_CITY: city '<value>' is not in cities.csv` in both `CsvOfferSourceAdapter` and `BranchRegistryImportService` (value trimmed).
- `CityRegistry` is a `@Component` with a no-arg constructor reading classpath `/seed/cities.csv`; static `load()` and `load(Path)` support runtime and tests. `CsvOfferSourceAdapter(Path)` keeps a one-arg constructor that delegates with `CityRegistry.load()` so existing tests and callers compile unchanged.
- Per-city counting: a CORE `ONLINE` row counts toward every registry city's total floor. A physical (`IN_STORE` or `BOTH`) CORE row counts for target city X only if (a) it has coordinates, its `city` equals X's `name_en`, and its coordinates are within 10,000 m of X's centre, or (b) it is merchant-wide (blank `city`, no coordinates) and its merchant has a `branches.csv` row with registry-valid `city == X`, coordinates present within 10,000 m of X's centre, and non-blank `source_url`. A physical row must count for X for X's `>= 1 physical` requirement. The global `>= 5 placeable IN_STORE` quota counts CORE `IN_STORE` rows placeable in at least one registry city.
- `KNOWN_GAPS` entry is `GapException(int verifiedCoreCount, String sourcePlan)` where `verifiedCoreCount` is the same servable count used by the floor (including national ONLINE). Gaps are required only when total or physical floor fails; entries must match the computed count and a city meeting the floor must not appear. The initial gap list covers the 21 cities other than `RIYADH` and `KHOBAR` with count `9` (online only) and a city-specific source plan; curation removes entries as cities meet the floor, updating contract prose and test together.
- Contract test freshness assertion uses `LocalDate.now()` as the reference date: every CORE `last_verified_at` must not be in the future and must be on or after `LocalDate.now().minusDays(7)`. This intentionally surfaces the recurring curation obligation.
- Frontend picker hooks: container keeps `data-cy="location-picker"`; search input `data-cy="city-search"`, labelled by `mfgBrowse.location.searchCitiesLabel` with placeholder `mfgBrowse.location.searchCitiesPlaceholder`; option buttons `data-cy="city-option-<key lowercased>"` with `aria-pressed`; no-match message `data-cy="city-no-match"` using `mfgBrowse.location.noCitiesMatch`; selecting leaves the filter text in place. Picker chrome Arabic labels: label `ابحث عن مدينة`, placeholder `اكتب اسم المدينة`, no-match `لا توجد مدن مطابقة`.
- Curation avoids adding new national `ONLINE` CORE rows and avoids adding new Riyadh/Khobar physical rows so existing exact nearby integration expectations stay stable; if a curation batch changes those lists, update `OfferNearbyResourceIT`, `OfferSearchBrowseIT` and `BranchSpatialRepositoryIT` in the same task.
- The nearby API stays purely spatial (no city filter); matching-city non-cross-count is enforced by the contract floor and placement helper, and the backend integration test proves both centres return their own physical CORE offers.

---

## File Structure Map

- Seed data (curated source + byte-identical shipped copy):
  - Create `docs/superpowers/specs/2026-12-13-mfg-seed/cities.csv`, `mfg/src/main/resources/seed/cities.csv`.
  - Modify `docs/superpowers/specs/2026-12-13-mfg-seed/{branches.csv,offers.csv}` and `mfg/src/main/resources/seed/{branches.csv,offers.csv}`.
- Backend registry and importer:
  - Create `mfg/src/main/java/com/okta/developer/mfg/service/importer/CityRegistry.java`.
  - Modify `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`.
  - Modify `mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryImportService.java`.
- Backend tests:
  - Create `mfg/src/test/java/com/okta/developer/mfg/service/importer/CityRegistryTest.java`.
  - Create `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedPlacement.java` (shared test utility).
  - Modify `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java`.
  - Modify `mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java`.
  - Modify `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`.
  - Modify `mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java`.
  - Create `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyNationalIT.java`.
  - Update `mfg/src/test/java/com/okta/developer/mfg/web/rest/{OfferNearbyResourceIT.java,OfferSearchBrowseIT.java}` and `mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java` only when curation changes their exact lists.
- Frontend:
  - Create `mfg/src/main/webapp/app/modules/browse/cities.ts` and `mfg/src/main/webapp/app/modules/browse/cities.spec.ts`.
  - Modify `mfg/src/main/webapp/app/modules/browse/api/types.ts`, `location.ts`, `components/LocationPicker.tsx`, `components/BrowseResults.tsx`.
  - Create `mfg/src/main/webapp/app/modules/browse/components/LocationPicker.spec.tsx`.
  - Modify `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx`, `mfg/src/main/webapp/i18n/en/mfgBrowse.json`, `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`.
  - Modify `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts`, `location.spec.ts`, `components/BrowseResults.spec.tsx`, `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx`.
  - Modify `mfg/src/test/javascript/cypress/e2e/browse.cy.ts` selectors for the new option controls, keeping `location-picker`.
- Docs:
  - Modify `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` and `docs/superpowers/specs/2026-12-12-mfg-design.md`.

---

### Task 1: 23-city registry CSV, `CityRegistry` loader and drift presence guard

**Files:**

- Create: `docs/superpowers/specs/2026-12-13-mfg-seed/cities.csv`
- Create: `mfg/src/main/resources/seed/cities.csv`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/CityRegistry.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/CityRegistryTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java`

**Interfaces:**

- Consumes: `CsvTable.read(Path)`, `CsvTable.read(Reader)`, `SeedPaths.DIR`.
- Produces:
  - `@Component public final class CityRegistry` with `public record City(String key, String nameEn, String nameAr, double latitude, double longitude, String region)`.
  - `CityRegistry.load()` (classpath `/seed/cities.csv`), `CityRegistry.load(Path csv)` (file), no-arg constructor delegating to `load()`.
  - `List<City> cities()` (CSV order), `Optional<City> byKey(String key)`, `Optional<City> byNameEn(String nameEn)` (trimmed exact match), `boolean isValidNameEn(String nameEn)`.
  - Columns: `city_key,name_en,name_ar,latitude,longitude,region`.

- [x] **Step 1: Write the failing tests**

In `CityRegistryTest`: load `SeedPaths.DIR.resolve("cities.csv")`; assert 23 entries; derived keys exactly the 23 approved keys in spec order; unique keys and unique `nameEn`; non-empty `nameEn`, `nameAr`, `region`; latitude in `[16, 33]`, longitude in `[34, 56]`; `byKey("MECCA")` returns `Mecca` with coordinates `21.3891, 39.8579`; `byNameEn("Khobar")` and `byNameEn("  Khobar  ")` resolve; `isValidNameEn("Atlantis")` and `isValidNameEn("riyadh")` are false; a temp CSV with a duplicate `city_key` throws `IllegalArgumentException` naming the duplicate.

In `SeedDriftGuardTest` add `cities_csv_is_present_and_non_empty`: both `CURATED.resolve("cities.csv")` and `SHIPPED.resolve("cities.csv")` exist, are non-empty, and `CsvTable.read` returns 23 rows.

- [x] **Step 2: Run tests to verify they fail**

Run from `mfg/`: `.\gradlew.bat test --tests '*CityRegistryTest*' --tests '*SeedDriftGuardTest*'`
Expected: FAIL (missing `CityRegistry`, missing `cities.csv`).

- [x] **Step 3: Add `cities.csv` to both seed directories and implement `CityRegistry`**

Write the same bytes to both directories:

```csv
city_key,name_en,name_ar,latitude,longitude,region
RIYADH,Riyadh,الرياض,24.7136,46.6753,Riyadh
JEDDAH,Jeddah,جدة,21.4858,39.1925,Makkah
MECCA,Mecca,مكة,21.3891,39.8579,Makkah
MEDINA,Medina,المدينة,24.4672,39.6111,Madinah
TAIF,Taif,الطائف,21.2703,40.4158,Makkah
DAMMAM,Dammam,الدمام,26.4207,50.0888,Eastern Province
KHOBAR,Khobar,الخبر,26.2172,50.1971,Eastern Province
DHAHRAN,Dhahran,الظهران,26.2362,50.1544,Eastern Province
AL_AHSA,Al Ahsa,الأحساء,25.3637,49.5877,Eastern Province
JUBAIL,Jubail,الجبيل,27.0046,49.6460,Eastern Province
QATIF,Qatif,القطيف,26.5196,50.0115,Eastern Province
YANBU,Yanbu,ينبع,24.0895,38.0618,Madinah
ALULA,AlUla,العلا,26.6085,37.9238,Madinah
TABUK,Tabuk,تبوك,28.3835,36.5662,Tabuk
BURAYDAH,Buraydah,بريدة,26.3260,43.9750,Qassim
HAIL,Hail,حائل,27.5219,41.6907,Ha'il
ABHA,Abha,أبها,18.2164,42.5053,Asir
KHAMIS_MUSHAIT,Khamis Mushait,خميس مشيط,18.3061,42.7333,Asir
JAZAN,Jazan,جازان,16.8892,42.5511,Jazan
NAJRAN,Najran,نجران,17.4917,44.1322,Najran
AL_BAHAH,Al Bahah,الباحة,20.0129,41.4677,Al Bahah
SAKAKA,Sakaka,سكاكا,29.9697,40.2064,Al Jawf
ARAR,Arar,عرعر,30.9754,41.0381,Northern Borders
```

Implement `CityRegistry` reading through `CsvTable`; fail loudly (IllegalStateException) when the classpath resource is missing and `IllegalArgumentException` on missing required columns, blank required cells, non-numeric/out-of-range coordinates, duplicate keys or duplicate English names. Use `LinkedHashMap` to preserve order.

- [x] **Step 4: Run tests to verify they pass**

Run the same gradle command. Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed/cities.csv mfg/src/main/resources/seed/cities.csv mfg/src/main/java/com/okta/developer/mfg/service/importer/CityRegistry.java mfg/src/test/java/com/okta/developer/mfg/service/importer/CityRegistryTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java
git commit -m "feat(mfg): add 23-city registry seed and loader"
```

---

### Task 2: Upgrade seed contract and design-spec scope for nationwide cities

**Files:**

- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`
- Modify: `docs/superpowers/specs/2026-12-12-mfg-design.md`

**Interfaces:**

- Consumes: Task 1's `cities.csv` schema and approved 23-city values; spec D1–D7.
- Produces: documented `cities.csv` contract, registry city rules, `UNKNOWN_CITY` rule, per-city floor and placement rules, verified-branch definition, `KNOWN_GAPS` exception mechanism, updated design scope prose.

- [x] **Step 1: Update the seed contract**

Edit `2026-12-13-mfg-seed-contract.md` so that:

- The Files table adds `cities.csv | 23 | CityRegistry (not an entity)` and changes `branches.csv` target to "verified branches per merchant per city (curation target 2–5, not enforced)" and `offers.csv` to "250–400 (CORE: minimum per-city floor, no upper cap)".
- Add the `cities.csv` columns table (`city_key`, `name_en`, `name_ar`, `latitude`, `longitude`, `region`) and state `name_en` is the exact `city` value used in seed CSVs.
- Replace the demo-focus-cities paragraph with the registry-driven rule: every registry city is eligible; Riyadh remains the default UI city and Khobar the owner's hands-on test city.
- Change `branches.csv` `city` from the four-city enum to "Required; must equal a `cities.csv` `name_en` exactly after trimming." Change `offers.csv` city text to add "any non-empty `city` must equal a registry `name_en`; empty stays valid only for merchant-wide coordinate-less offers."
- In "Validation the importer must enforce" add: `MISSING_CITY` keeps rejecting coordinate-bearing rows with blank `city`; any non-empty `city` on `branches.csv` or `offers.csv` not in `cities.csv` is rejected as `UNKNOWN_CITY: city '<value>' is not in cities.csv`.
- Replace the "Demo core (2026-12-15)" 12–15 rule with: per-city floor of at least 3 servable CORE offers counting toward each registry city (national `ONLINE` CORE rows count for every city) and at least 1 physically placeable `IN_STORE`/`BOTH` offer per city; placement semantics and verified-branch definition exactly as builder calls above; no upper cap on CORE rows; all existing global quotas and strict per-row rules retained; `BACKGROUND` remains importable and unserved.
- Add the `KNOWN_GAPS` exception section: every city below total or physical floor must appear in a documented table with `city_key`, current verified CORE count and source plan; an unrecorded or stale gap fails the contract test; never fabricate or relax rows. Record the initial 21 non-Riyadh/Khobar cities with verified count `9` (online only) and a city-specific source plan until curation fills them.
- Add a freshness note: the 7-day `mfg.lifecycle.freshness-ttl-days` gate stays; `last_verified_at` must be re-written on live re-verification before demos/releases; expiry produces honest empty states.

- [x] **Step 2: Update design-spec scope statements**

In `2026-12-12-mfg-design.md`: update the demo-policy paragraph (line ~250), D18 branch-registry priority (~404–410), rollout/demo scope (~529–531), open item 9 (~544), and the demo-core/Khobar note (~556) to describe the 23-city nationwide foundation while leaving the 250–400 production catalogue, live feeds and density expansion as later work. Add one sentence to the freshness/serving rules noting periodic CORE re-verification and honest expiry empty states.

- [x] **Step 3: Verify docs formatting and scope**

Run from repo root: `npx prettier --check docs/superpowers/specs/2026-12-13-mfg-seed-contract.md docs/superpowers/specs/2026-12-12-mfg-design.md`
Expected: PASS (run `npx prettier --write` on these two docs only if formatting fails). Confirm `grep` shows no remaining "12–15" CORE rule or four-city `city` enum in the contract.

- [x] **Step 4: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed-contract.md docs/superpowers/specs/2026-12-12-mfg-design.md
git commit -m "docs(mfg): widen seed contract to nationwide city registry"
```

---

### Task 3: Importer city validation through `CityRegistry`

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryImportService.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java`

**Interfaces:**

- Consumes: Task 1 `CityRegistry` (`isValidNameEn(String)`, no-arg constructor/bean).
- Produces: `CsvOfferSourceAdapter(Path offersCsv)` delegating to `CsvOfferSourceAdapter(Path offersCsv, CityRegistry cities)`; `BranchRegistryImportService(BranchRegistryService registry, CityRegistry cities)`; rejection reason `UNKNOWN_CITY: city '<value>' is not in cities.csv`.

- [x] **Step 1: Write failing importer tests**

In `CsvOfferSourceAdapterTest` add:

- `accepts_a_registry_city_with_coordinates` — `goodRow().with("city","Mecca").with("latitude","21.3891").with("longitude","39.8579")` yields valid draft with city `Mecca`.
- `rejects_an_unknown_non_empty_city_with_or_without_coordinates` — city `Meccah` (with and without coordinates) produces exactly `UNKNOWN_CITY: city 'Meccah' is not in cities.csv`; city `riyadh` (wrong case) also rejected.
- `blank_city_stays_valid_for_merchant_wide_and_missing_city_for_coordinates` — existing `MISSING_CITY` assertion remains and a goodRow with empty city/no coordinates still parses valid.

In `BranchRegistryImportServiceIT` add `rejects_a_branch_row_with_an_unknown_city`: temp directory with a branch row city `Atlantis`, valid merchant fields and coordinates → `report.rejected() == 1` and first rejection reasons contain exactly `UNKNOWN_CITY: city 'Atlantis' is not in cities.csv`; existing `rejects_a_branch_row_without_coordinates` still expects exactly `branch has no coordinates`.

- [x] **Step 2: Run targeted tests to verify they fail**

Run from `mfg/`: `.\gradlew.bat test --tests '*CsvOfferSourceAdapterTest*'`
Expected: FAIL (unknown city row currently parses valid). The branch IT is run after implementation because it needs Docker/Testcontainers.

- [x] **Step 3: Implement `CityRegistry` validation in both importers**

In `CsvOfferSourceAdapter` add a `CityRegistry` field; keep `CsvOfferSourceAdapter(Path)` calling `this(offersCsv, CityRegistry.load())`. After computing `city = text(row, "city")`, keep the existing latitude/longitude pairing check and `MISSING_CITY` check, then add: when `city != null && !cities.isValidNameEn(city)`, append `UNKNOWN_CITY: city '<city>' is not in cities.csv` to `reasons`. Do not reject blank city on coordinate-less rows.

In `BranchRegistryImportService` add `CityRegistry` constructor parameter; after the existing null-coordinate/city check, when `city != null && !cities.isValidNameEn(city)` add the same exact `UNKNOWN_CITY` reason before the rejection tally. Keep the existing `branch has no coordinates` reason for coordinate-less rows.

- [x] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat test --tests '*CsvOfferSourceAdapterTest*'` and `.\gradlew.bat integrationTest --tests '*BranchRegistryImportServiceIT*'` (Docker required).
Expected: PASS.

- [x] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryImportService.java mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java
git commit -m "feat(mfg): validate seed city values against city registry"
```

---

### Task 4: Per-city CORE floor, placement helper and documented gap gate

**Files:**

- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedPlacement.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java`
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` (gap table alignment)

**Interfaces:**

- Consumes: `CityRegistry`, `SeedPaths.DIR`, `CsvOfferSourceAdapter`, `OfferDraft`, `CsvRow`, `CsvTable`, `OfferChannel`.
- Produces: `public final class SeedPlacement` in the importer test package with:
  - `static final double MAX_DISTANCE_M = 10_000d;`
  - `static double distanceMetres(double lat1, double lon1, double lat2, double lon2);`
  - `static boolean isVerifiedBranch(CsvRow branch, CityRegistry.City target, CityRegistry registry);`
  - `static boolean physicalCountsForCity(String rowCity, Double latitude, Double longitude, String merchantSlug, CityRegistry.City target, List<CsvRow> branchRows, CityRegistry registry);`
  - `static boolean countsForCity(OfferDraft row, CityRegistry.City target, CityRegistry registry, List<CsvRow> branchRows);`
  - `static boolean isPlaceableIn(OfferDraft row, CityRegistry.City target, CityRegistry registry, List<CsvRow> branchRows);`
  - `static Optional<CityRegistry.City> placeableCity(OfferDraft row, CityRegistry registry, List<CsvRow> branchRows);`
  - `static Map<String, Integer> servableCounts(CityRegistry registry, List<OfferDraft> core, List<CsvRow> branchRows);`
  - `static Map<String, Integer> physicalCounts(CityRegistry registry, List<OfferDraft> core, List<CsvRow> branchRows);`
  - `CoreSeedContractTest` also exposes package-private `static List<String> floorViolations(List<CityRegistry.City> cities, Map<String, Integer> servable, Map<String, Integer> physical, Map<String, GapException> gaps)` and `record GapException(int verifiedCoreCount, String sourcePlan)`.

- [ ] **Step 1: Write the failing contract-test restructuring**

Rewrite `CoreSeedContractTest` to load `CityRegistry.load(SeedPaths.DIR.resolve("cities.csv"))` and add `KNOWN_GAPS` with 21 entries (all cities except `RIYADH` and `KHOBAR`, each `new GapException(9, "<city-specific source plan>")`). Add/replace tests:

- Remove `core_row_count_is_between_12_and_15`.
- `every_core_row_passes_strict_rules_and_reference_keys` adds: non-null `row.city()` must satisfy `registry.isValidNameEn(row.city())`.
- `every_core_row_is_fresh_within_the_seven_day_gate`: for each CORE row, `lastVerifiedAt` is not after `LocalDate.now()` and not before `LocalDate.now().minusDays(7)`.
- `every_registry_city_meets_floor_or_is_a_documented_gap`: `floorViolations(cities, SeedPlacement.servableCounts(...), SeedPlacement.physicalCounts(...), KNOWN_GAPS)` is empty.
- `documented_gap_exceptions_are_accurate_and_necessary`: every `KNOWN_GAPS` key resolves in the registry, `sourcePlan` is non-blank, `verifiedCoreCount` equals the computed servable count, and the city truly fails total `>= 3` or physical `>= 1`; a gap for Riyadh or Khobar fails.
- `unrecorded_floor_gap_fails_and_recorded_gap_passes`: using one registry city and count maps keyed by `city.key()` with synthetic servable `2` and physical `0`, `floorViolations` returns a message naming the city with empty gaps, and returns empty when a matching `GapException(2, "plan")` is supplied; a stale count (`GapException(1, ...)`) fails.
- `documented_gap_exceptions_are_listed_in_the_seed_contract`: reads `../docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` and asserts each `KNOWN_GAPS` key appears on a markdown table row containing the verified count string.
- `khobar_and_dhahran_physical_offers_do_not_cross_count`: with loaded registry and an empty branch list, `SeedPlacement.physicalCountsForCity("Khobar", 26.2172, 50.1971, "m", dhahran, List.of(), registry)` is false while the target `khobar` is true; a merchant-wide row (`city=null`, no coords) is false for both without branches and false for Dhahran when only a Khobar verified branch exists.
- Replace `every_physical_core_row_is_placeable_in_riyadh_or_khobar` with `every_physical_core_row_is_placeable_in_a_registry_city`: for each CORE row with channel not `ONLINE`, `SeedPlacement.placeableCity(row, registry, branchRows)` is present.
- Update `channel_quotas_and_placeability`: `ONLINE` >= 2 unchanged; placeable `IN_STORE` count now counts CORE `IN_STORE` rows where `SeedPlacement.placeableCity(...)` is present, still >= 5.
- Keep `at_least_five_dining_or_entertainment...`, `at_least_five_core_rows_have_a_price...`, `at_least_three_grocery...`, `eligibility_mix...` and `arabic_coverage...` unchanged.
- Update contract gap table to list the same 21 cities/counts/source plans.

- [ ] **Step 2: Run contract test to verify it fails**

Run from `mfg/`: `.\gradlew.bat test --tests '*CoreSeedContractTest*'`
Expected: FAIL before `SeedPlacement`/new assertions exist (or against initial code). Alternatively write the test first and observe the missing-engine failure, then implement.

- [ ] **Step 3: Implement `SeedPlacement` and finalise contract-test helpers**

Implement `SeedPlacement` with Haversine (`earthRadius = 6_371_000d`), `isVerifiedBranch` requiring registry-valid `city == target.nameEn()`, parseable coordinates within `MAX_DISTANCE_M` of target centre, and non-blank `source_url`. `physicalCountsForCity`: coordinates present → `target.nameEn().equals(rowCity == null ? null : rowCity.trim())` and distance `<= MAX_DISTANCE_M`; no coordinates → any branch matching merchant slug where `isVerifiedBranch`. `countsForCity` returns true for `ONLINE`, else `physicalCountsForCity`; `isPlaceableIn` returns true for physical rows that count for target (and false for `ONLINE`); `placeableCity` returns the first registry city where `isPlaceableIn` is true; counts iterate the 23 cities using the rules. `floorViolations`: for each city, if total `< 3` or physical `< 1`, fail unless gap exists with matching count; if city meets both and gap exists, fail as stale; format messages with city key, counts and requirements.

- [ ] **Step 4: Run contract test to verify it passes**

Run: `.\gradlew.bat test --tests '*CoreSeedContractTest*'`
Expected: PASS (Riyadh and Khobar meet floor; other 21 documented gaps with count 9 pass).

- [ ] **Step 5: Commit**

```bash
git add mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedPlacement.java mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "test(mfg): enforce nationwide per-city CORE floor with documented gaps"
```

---

### Task 5: Frontend derived city registry, i18n city labels and drift guard

**Files:**

- Create: `mfg/src/main/webapp/app/modules/browse/cities.ts`
- Create: `mfg/src/main/webapp/app/modules/browse/cities.spec.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/location.ts`
- Modify: `mfg/src/main/webapp/i18n/en/mfgBrowse.json`
- Modify: `mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json`
- Modify: `mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/location.spec.ts`

**Interfaces:**

- Consumes: Task 1 shipped `mfg/src/main/resources/seed/cities.csv`; `mfgBrowse.city.*` keys.
- Produces in `cities.ts`: `export const CITIES` (ordered `as const` entries with `key`, `nameEn`, `nameAr`, `latitude`, `longitude`, `region`), `export type CityKey = (typeof CITIES)[number]['key']`, `export interface CityEntry` adding `labelKey: string`, `export const CITY_REGISTRY: readonly CityEntry[]` (or frozen readonly list), `export const cityLabelKey = (city: CityKey): string => \`mfgBrowse.city.\${city.toLowerCase()}\``, `export const isCityKey = (value: string): value is CityKey`.
- `api/types.ts` imports/re-exports `CityKey` from `../cities`; `location.ts` derives `CITY_CENTRES` from `CITY_REGISTRY`, re-exports `CityKey` and `isCityKey`, and `locationLabelKey` returns `'mfgBrowse.nearCitySetLocation'` for default or `cityLabelKey(city)` otherwise.

- [ ] **Step 1: Write the failing drift and location tests**

`cities.spec.ts`: read shipped `cities.csv` via `node:fs` (same candidate-path pattern as existing i18n tests: `src/main/resources/seed/cities.csv`, `mfg/src/main/resources/seed/cities.csv`), parse header and rows; assert 23 rows and exact ordered deep equality on `key`, `nameEn`, `nameAr`, numeric latitude/longitude and `region` against `CITY_REGISTRY`. Read `i18n/en/mfgBrowse.json` and `i18n/ar-ly/mfgBrowse.json`; assert for every city entry that `mfgBrowse.city.<key lowercased>` exists, is non-blank, `en` equals `nameEn`, `ar-ly` equals `nameAr`, and no extra `mfgBrowse.city.*` leaf lacks a registry key. Assert `cityLabelKey('AL_AHSA') === 'mfgBrowse.city.al_ahsa'`, `isCityKey` true for all 23 and false for `UNKNOWN`/`riyadh`/empty.

Update `browse-core.spec.ts` location tests: `CITY_CENTRES.MECCA` equals `{ lat: 21.3891, lon: 39.8579 }`; `CITY_CENTRES` has 23 keys; `readLastCity` normalises stored `mecca` to `MECCA` and unknown/legacy to `RIYADH`; `locationLabelKey('MECCA','manual') === 'mfgBrowse.city.mecca'`; add `searchCitiesLabel`, `searchCitiesPlaceholder`, `noCitiesMatch` to `PINNED_KEYS`. `location.spec.ts`: `writeLastCity(storage,'TAIF')` round-trips.

- [ ] **Step 2: Run frontend tests to verify they fail**

Run from repo root: `npm run webapp:test --workspace mfg`
Expected: FAIL missing `cities.ts` and missing city/i18n keys.

- [ ] **Step 3: Implement `cities.ts`, derived types/location and both i18n bundles**

Create `CITIES` with all 23 rows and exact spec values/names/Arabic labels in the same order as `cities.csv`; compute `labelKey` from `cityLabelKey(entry.key)` and expose `CITY_REGISTRY`. Remove the hardcoded `CityKey` union from `api/types.ts` and re-export from `cities.ts`. Replace `CITY_CENTRES` literal in `location.ts` with a reduce/fromEntries over `CITY_REGISTRY`; make `isCityKey` membership-based via a `Set` of `CITIES.map(c => c.key)`; `locationLabelKey` uses `cityLabelKey(city)`.

Add to `en/mfgBrowse.json` under `city`: all 23 lowercased keys with `nameEn`; under `location`: `searchCitiesLabel: "Search cities"`, `searchCitiesPlaceholder: "Type a city name"`, `noCitiesMatch: "No cities match"`. Add to `ar-ly/mfgBrowse.json` under `city`: all 23 lowercased keys with exact `name_ar`; under `location`: `searchCitiesLabel: "ابحث عن مدينة"`, `searchCitiesPlaceholder: "اكتب اسم المدينة"`, `noCitiesMatch: "لا توجد مدن مطابقة"`.

- [ ] **Step 4: Run frontend tests to verify they pass**

Run: `npm run webapp:test --workspace mfg`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/cities.ts mfg/src/main/webapp/app/modules/browse/cities.spec.ts mfg/src/main/webapp/app/modules/browse/api/types.ts mfg/src/main/webapp/app/modules/browse/location.ts mfg/src/main/webapp/i18n/en/mfgBrowse.json mfg/src/main/webapp/i18n/ar-ly/mfgBrowse.json mfg/src/main/webapp/app/modules/browse/browse-core.spec.ts mfg/src/main/webapp/app/modules/browse/location.spec.ts
git commit -m "feat(mfg): derive frontend city registry and labels from cities.csv"
```

---

### Task 6: Searchable `LocationPicker` and derived city labels in browse and home

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/browse/components/LocationPicker.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx`
- Create: `mfg/src/main/webapp/app/modules/browse/components/LocationPicker.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx`
- Modify: `mfg/src/test/javascript/cypress/e2e/browse.cy.ts`

**Interfaces:**

- Consumes: `CITY_REGISTRY`, `cityLabelKey`, `locationLabelKey`, existing `LocationPickerProps { city, onSelectCity, onUseMyLocation }`, `data-cy` hooks from Builder calls.
- Produces: searchable list component; `BrowseResults` and `UserHome` label lookup through `cityLabelKey` with no `RIYADH | KHOBAR` label maps.

- [ ] **Step 1: Write failing component tests**

`LocationPicker.spec.tsx`:

- Renders container `data-cy="location-picker"`, search input labelled/placeholder from i18n (`data-cy="city-search"`), all 23 city buttons when query empty, selected city `aria-pressed="true"`, others false; Use my location button calls callback.
- Typing `mecc` filters to Mecca; typing Arabic `مكة` filters to Mecca; typing `khamis` matches Khamis Mushait; uppercase `JEDDAH` matches Jeddah.
- Typing `zzzz` renders `noCitiesMatch` text and no city buttons.
- Clicking Mecca option calls `onSelectCity('MECCA')`.

Update `BrowseResults.spec.tsx`: existing two-city tests still work with option buttons by accessible name; add `selects_a_new_registry_city_and_requests_its_centre`: type `mecca` in city search, click option, assert last nearby params `{lat:21.3891, lon:39.8579, radius:10000}`, `localStorage['mfg.browse.city'] === 'MECCA'`, location label contains translated `mfgBrowse.city.mecca`. Add `gap_city_shows_honest_empty_state_without_hiding_city`: mock empty nearby/online, select `arar`, assert `results-empty` text, city option remains pressed and label shows Arar; with only online offers mock, assert online section renders and nearby empty (existing `renderResults` handles partial). Update `UserHome.spec.tsx`: selecting `Taif` updates `landing-city-note` with translated Taif label; keep geolocation/radius/map behaviours untouched.

Cypress `browse.cy.ts`: keep `[data-cy="location-picker"]`; update/add city selection to use `[data-cy="city-search"]` and `[data-cy="city-option-<key>"]`; keep existing stored-city tests unchanged.

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL (old two-button picker, missing new behaviour).

- [ ] **Step 3: Implement searchable picker and derive labels**

`LocationPicker`: local `useState` query; filter `CITY_REGISTRY` by trimmed lowercase query matching `nameEn` lowercase, `key` lowercase, and Arabic `nameAr` containing the trimmed query; empty query shows all. Render labelled `<input type="search" ...>` (or `Form.Control`) with `aria-label`, placeholder and `data-cy="city-search"`. Render options as buttons inside a scrollable list (`maxHeight: '12rem'`, `overflowY: 'auto'`) with localized `translate(entry.labelKey)`, `aria-pressed={city === entry.key}`, `data-cy={\`city-option-\${entry.key.toLowerCase()}\`}`, calling `onSelectCity(entry.key)`. Render no-match message when list empty. Keep the existing Use my location button unchanged (`data-cy="use-my-location"`).

`BrowseResults.tsx`: delete `CITY_LABEL_KEYS`; use `translate(cityLabelKey(city))` in the existing `locationLabelKey` label interpolation. Keep geolocation, `setCity`, `loadNearby`, map and radius logic unchanged.

`UserHome.tsx`: delete two-city ternary; derive `cityLabel = translate(cityLabelKey(city))`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `npm run webapp:test --workspace mfg`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/browse/components/LocationPicker.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.tsx mfg/src/main/webapp/app/modules/browse/components/LocationPicker.spec.tsx mfg/src/main/webapp/app/modules/browse/components/BrowseResults.spec.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.spec.tsx mfg/src/test/javascript/cypress/e2e/browse.cy.ts
git commit -m "feat(mfg): make location picker searchable across all registry cities"
```

---

### Task 7: Re-verify existing CORE rows and promote qualified BACKGROUND rows

**Files:**

- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv`
- Modify: `mfg/src/main/resources/seed/offers.csv` (byte-identical copy)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java` (gap counts if promotions change floors)

**Interfaces:**

- Consumes: contract strict rules, `SourceUrlPolicy`, `CityRegistry`, `SeedPlacement`; live source pages.
- Produces: re-verified CORE rows dated at verification time; promoted CORE rows only when they pass strict rules and placement; byte-identical shipped copy.

- [ ] **Step 1: Re-verify and re-date existing CORE rows**

For each of the 15 CORE rows in the curated `offers.csv`, fetch its live `source_url`, confirm the offer/discount/price/flyer and eligibility text still match the page (do not invent Arabic where the page is English-only), and set `last_verified_at` to the verification date (ISO `YYYY-MM-DD`). If a row no longer matches its page or is expired/withdrawn, do not silently keep it as CORE: either demote it to `BACKGROUND` (keeping historical calibration) or remove the row from the curated file if its source is gone, and update affected tests.

- [ ] **Step 2: Review BACKGROUND rows for promotion**

Re-fetch each of the 48 BACKGROUND rows' `source_url` and check strict CORE eligibility: specific publishing offer page (`SourceUrlPolicy.isSpecificOfferPage`), stated discount/price/flyer, registry-valid non-empty city for coordinate rows, resolved card/programme references, no placeholder/invented Arabic. Promote only rows that pass to `dataset_tier=CORE` with current `last_verified_at`; leave the rest `BACKGROUND`. Prefer promotions that add physical `IN_STORE`/`BOTH` floor coverage (e.g. city-specific rows) and avoid promoting rows (national `ONLINE` or merchant-wide physical) that would change exact Riyadh/Khobar nearby lists unless those tests are updated in this task. If any promotion changes branches/merchants counts, update `BranchRegistryImportServiceIT` in the same task.

- [ ] **Step 3: Copy curated offers to shipped resources and update derived test expectations**

Copy `docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv` byte-identically to `mfg/src/main/resources/seed/offers.csv`. Update `CsvOfferSourceAdapterTest.reads_the_shipped_file...` to derive counts from `CsvTable.read(SeedPaths.DIR.resolve("offers.csv"))`: total parsed rows equals CSV row count; valid + rejected equals total; rejected remains only the retained missing-city row with its `MISSING_CITY` reason; CORE valid count equals CSV rows with `dataset_tier=CORE`; BACKGROUND count equals the rest; keep warning assertion. Update `CoreSeedContractTest` `KNOWN_GAPS` counts and contract table for any city whose floor changed by promotions.

- [ ] **Step 4: Run contract and adapter tests**

From `mfg/`: `.\gradlew.bat test --tests '*CoreSeedContractTest*' --tests '*CsvOfferSourceAdapterTest*' --tests '*SeedDriftGuardTest*'`
Expected: PASS (every CORE row fresh within 7 days, specific URL, floor/gap gate holds).

- [ ] **Step 5: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv mfg/src/main/resources/seed/offers.csv mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "data(mfg): re-verify core seed rows and promote verified offers"
```

---

### Task 8: Curate verified branches and offers for Western/Central cities

**Files:**

- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv`, `offers.csv`
- Modify: `mfg/src/main/resources/seed/branches.csv`, `offers.csv` (byte-identical copies)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java` (`KNOWN_GAPS`)
- Modify: `mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java` (curated branch/merchant expectations)
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` (gap table)

**Interfaces:**

- Consumes: `CityRegistry` city names/centres; contract strict rules; existing OSM Overpass/published-page curation method; `SeedPlacement`.
- Produces: floor coverage or updated documented gaps for `JEDDAH`, `MECCA`, `MEDINA`, `TAIF`, `YANBU`, `ALULA`.

- [ ] **Step 1: Curate each city from real public sources**

For each city in this batch, find real verified branches and offers:

- Branches: published brand store locators or OSM Overpass POIs in that city with exact coordinates within 10 km of the registry centre, `city` equal to the registry `name_en` (`Jeddah`, `Mecca`, `Medina`, `Taif`, `Yanbu`, `AlUla`), stable `branch_key`, `source_url` non-blank, `address_en`/`address_ar` only where published, `phone`/`hours`/`place_id` only where published. No invented coordinates, addresses or Arabic.
- Offers: from specific published offer pages, `source_tier=SEED`, `dataset_tier=CORE`, stable `offer_key`, `last_verified_at` set to today's verification date, stated discount/price/flyer, resolved card/programme references, eligibility text as published, Arabic only where published. Prefer branch-specific `IN_STORE`/`BOTH` rows with `city` set to the target `name_en` and coordinates within 10 km, or merchant-wide physical rows whose merchant has a verified branch in that city. Avoid adding national `ONLINE` CORE rows and avoid adding new Riyadh/Khobar rows.

Prioritise `MECCA`, `MEDINA`, `TAIF` so Task 11's integration tests have physical CORE offers at their centres. Each city must reach total floor `>= 3` (national ONLINE rows count) and physical floor `>= 1`.

- [ ] **Step 2: Record any unfillable city as an explicit gap, never fabricate**

If a city cannot meet the floor from real pages, do not invent rows or relax the floor. Keep its `KNOWN_GAPS` entry with the computed verified CORE count and a specific source plan, and keep the same entry in the contract markdown table. If it meets the floor, remove it from `KNOWN_GAPS` and the contract table.

- [ ] **Step 3: Copy CSVs to shipped resources and run the contract gate**

Copy curated `branches.csv` and `offers.csv` byte-identically to `mfg/src/main/resources/seed/`. Update `BranchRegistryImportServiceIT.imports_the_registry_once...` expectations for curated merchant/branch counts (derive the expected merchant set and branch row count from the CSV, or update the exact curated values; card products/programmes remain 12 and 2 unless changed). Run from `mfg/`: `.\gradlew.bat test --tests '*CoreSeedContractTest*' --tests '*SeedDriftGuardTest*' --tests '*CsvOfferSourceAdapterTest*'`
Expected: PASS (documented gaps accurate; new rows parse, fresh, strict-rule valid).

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv mfg/src/main/resources/seed/branches.csv mfg/src/main/resources/seed/offers.csv mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "data(mfg): curate verified branches and offers for western and central cities"
```

---

### Task 9: Curate verified branches and offers for Eastern cities (matching-city rule)

**Files:** same as Task 8 (including `BranchRegistryImportServiceIT` expectations), plus update any exact nearby lists if this batch changes them (`OfferNearbyResourceIT`, `OfferSearchBrowseIT`, `BranchSpatialRepositoryIT`).

**Interfaces:**

- Consumes: Task 8 curation rules; `SeedPlacement` matching-city placement; registry centres for `DAMMAM`, `DHAHRAN`, `AL_AHSA`, `JUBAIL`, `QATIF` (`KHOBAR` already covered).
- Produces: floor coverage or documented gaps for those 5 cities; Khobar rows never count for Dhahran and vice versa.

- [ ] **Step 1: Curate the Eastern batch**

Repeat Task 8's branch/offer curation for `DAMMAM`, `DHAHRAN`, `AL_AHSA`, `JUBAIL`, `QATIF`, using `city` equal to each registry `name_en`. For `DHAHRAN`, every physical offer counting toward its floor must be either a branch-specific row whose `city` is `Dhahran` with coordinates within 10 km of Dhahran centre or a merchant-wide physical row whose merchant has a verified branch with `city` `Dhahran` within 10 km and a `source_url`; a Khobar-city row at Khobar centre must not be used for Dhahran. Do not add new Riyadh/Khobar physical rows unless updating the exact-list tests in this task.

- [ ] **Step 2: Update gaps, copy shipped CSVs and run the gate**

Update `KNOWN_GAPS` and the contract table for each city that meets or remains below the floor (actual verified count and source plan). Copy curated CSVs byte-identically to `mfg/src/main/resources/seed/` and update `BranchRegistryImportServiceIT` curated counts. Run: `.\gradlew.bat test --tests '*CoreSeedContractTest*' --tests '*SeedDriftGuardTest*' --tests '*CsvOfferSourceAdapterTest*'`
Expected: PASS.

- [ ] **Step 3: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv mfg/src/main/resources/seed/branches.csv mfg/src/main/resources/seed/offers.csv mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "data(mfg): curate verified branches and offers for eastern cities"
```

(Include any updated nearby-list test files in the add list when touched.)

---

### Task 10: Curate verified branches and offers for Northern and Southern cities

**Files:** same as Task 8/9.

**Interfaces:**

- Consumes: Task 8 curation rules; `SeedPlacement`; registry centres for `TABUK`, `BURAYDAH`, `HAIL`, `ABHA`, `KHAMIS_MUSHAIT`, `JAZAN`, `NAJRAN`, `AL_BAHAH`, `SAKAKA`, `ARAR`.
- Produces: floor coverage or documented gaps for these 10 cities; final curated seed dataset.

- [ ] **Step 1: Curate the Northern/Southern batch**

Repeat Task 8's branch/offer curation for each city using exact registry `name_en` values. Keep `last_verified_at` current. Never invent rows; record any city that cannot reach the floor from real public sources as a `KNOWN_GAPS` entry with its actual servable count and a specific source plan.

- [ ] **Step 2: Update gaps, contract prose and shipped copies**

Update `KNOWN_GAPS` and contract table for the batch; copy curated `branches.csv`/`offers.csv` byte-identically to shipped resources and update `BranchRegistryImportServiceIT` curated counts. Update contract "Known data issues" counts only where the curated files changed them. Run: `.\gradlew.bat test --tests '*CoreSeedContractTest*' --tests '*SeedDriftGuardTest*' --tests '*CsvOfferSourceAdapterTest*'`
Expected: PASS.

- [ ] **Step 3: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed/branches.csv docs/superpowers/specs/2026-12-13-mfg-seed/offers.csv mfg/src/main/resources/seed/branches.csv mfg/src/main/resources/seed/offers.csv mfg/src/test/java/com/okta/developer/mfg/service/importer/CoreSeedContractTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "data(mfg): curate verified branches and offers for northern and southern cities"
```

---

### Task 11: Backend nearby integration tests for representative cities and Khobar/Dhahran

**Files:**

- Create: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyNationalIT.java`
- Modify if needed: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java`, `OfferSearchBrowseIT.java`, `mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java`

**Interfaces:**

- Consumes: `@IntegrationTest`, `@AutoConfigureWebTestClient`, `SeedFixture.ensureImported(registry, offers)`, `CityRegistry.load(SeedPaths.DIR.resolve("cities.csv"))`, `SeedPlacement`, `CsvOfferSourceAdapter`, `CsvTable`.
- Produces: integration coverage for Mecca/Medina/Taif centres with filters, and Khobar/Dhahran own-city physical offers.

- [ ] **Step 1: Write the failing integration tests**

Create `OfferNearbyNationalIT` seeded in `@BeforeEach` with `cleaner.purgeAll()` + `SeedFixture.ensureImported(registry, offers)` and purged after each test. Add:

- `mecca_medina_and_taif_centres_return_placeable_core_offers_and_filters_work`: load registry and CORE drafts/branch rows; for each of `MECCA`, `MEDINA`, `TAIF`, GET `/api/offers/nearby?lat=<centre.lat>&lon=<centre.lon>&radius=10000`; assert status 200, echoed centre/radius, every expected physical CORE offer key from `SeedPlacement` (for that target city) appears in `nearby`, every nearby key is fresh CORE from `offers.csv`, and querying `categories=DINING` / `eligibilityKind=PROGRAMME` returns subsets whose returned categories/kinds match the filter. If curation recorded one of these as a gap, the test asserts the honest partial state instead: only national ONLINE CORE keys in `online`, no fake `nearby` offers.
- `khobar_and_dhahran_centres_each_return_their_own_physical_core_offers`: query both centres with `radius=10000`; assert Khobar response `nearby` contains at least one CORE row whose curated `city` is `Khobar` and coordinates are within Khobar centre; Dhahran response `nearby` contains at least one CORE row whose curated `city` is `Dhahran` within Dhahran centre; assert `SeedPlacement.physicalCounts` for Dhahran does not count any `Khobar`-city branch row (matching-city floor rule) and vice versa. Comment that the nearby endpoint is purely spatial within radius, so cross-city physical rows within 10 km are returned by geometry; the floor non-cross-count is enforced by `SeedPlacement`/contract.

- [ ] **Step 2: Run the integration tests to verify behaviour**

Run from `mfg/`: `.\gradlew.bat integrationTest --tests '*OfferNearbyNationalIT*'` (Docker/PostGIS required).
Expected: FAIL before seed curation/helper changes if run early; after Tasks 1–10 PASS. Update exact-list tests in `OfferNearbyResourceIT`, `OfferSearchBrowseIT` and `BranchSpatialRepositoryIT` only if the curated seed changed their Riyadh/Khobar responses; derive expected CORE keys from CSV where practical.

- [ ] **Step 3: Commit**

```bash
git add mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyNationalIT.java
git commit -m "test(mfg): verify nearby search across representative registry cities"
```

(Include any adjusted list-test files in the add list.)

---

### Task 12: Whole-branch verification and documentation consistency

**Files:** any generated/formatting fixups in changed files; final review of `docs/superpowers/plans/2026-12-22-mfg-nationwide-offer-data.md`, the spec/contract prose, and seed copies.

**Interfaces:**

- Consumes: every prior task's deliverables.
- Produces: green full suites, clean prepush hygiene, final gap/contract/data consistency.

- [ ] **Step 1: Run full backend and frontend suites**

Run from repo root:
`npm run backend:unit:test --workspace mfg`
`npm run webapp:test --workspace mfg`
Expected: both PASS (Docker/PostGIS required for backend ITs).

- [ ] **Step 2: Run formatting and whitespace checks**

Run from repo root:
`npx prettier --check "mfg/src/main/webapp/app/modules/browse/**/*.{ts,tsx}" "mfg/src/main/webapp/app/modules/home/**/*.{ts,tsx}" "mfg/src/main/webapp/i18n/**/*.json" "mfg/src/test/javascript/cypress/e2e/browse.cy.ts" "docs/superpowers/specs/2026-12-13-mfg-seed-contract.md" "docs/superpowers/specs/2026-12-12-mfg-design.md" "docs/superpowers/plans/2026-12-22-mfg-nationwide-offer-data.md"`
Expected: PASS; if formatting fails, run `npx prettier --write` on the named changed files only and re-check.
`git diff --check`
Expected: no output.

- [ ] **Step 3: Audit final docs and gap records**

Confirm: `SeedDriftGuardTest` byte-identity holds including `cities.csv`; `CoreSeedContractTest` passes with `KNOWN_GAPS` matching the contract markdown table and all remaining gap cities have accurate counts and source plans; no remaining `RIYADH | KHOBAR` hardcoding in city types, `location.ts`, `LocationPicker`, `BrowseResults` or `UserHome`; every new UI string exists in both `en` and `ar-ly`; no generated entity or schema files are modified by this branch. Fix any drift inline and commit with `chore(mfg): finalize nationwide offer data verification` if files changed.

---
