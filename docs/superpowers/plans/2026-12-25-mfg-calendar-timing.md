# MFG Calendar and Timing (Plan 4) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver Plan 4 — calendar and timing: activate and curate the sale-seasons contract, add the calendar-first timing engine (`buy now` / `wait until` / `unknown` + reason + confidence), add the month view combining sale seasons, recurring/dated offer occurrences and the user's planned occasions (view + create/edit/remove), filtered to the user's cards and city (50 km default radius).

**Architecture:** Backend extends the existing generated `SaleSeason` and `Commitment` tables with nullable additive columns in one forward-only Liquibase changelog. A new `SaleSeasonImportService` validates and upserts `sale-seasons.csv` under the existing import advisory lock, wired to the existing CLI runner and an admin multipart endpoint (no new scheduler). A pure `TimingRules` evaluator computes `TimingAnswerView` from sourced `SaleSeason` rows and `OfferWindow` recurrence; `TimingService` exposes it at `GET /api/public/offers/{id}/timing`. Occasions reuse `Commitment(kind=OCCASION)` with `/api/me/occasions` CRUD; `CalendarService` composes `GET /api/me/calendar` from sale seasons, servable offers with month occurrences, and the resolved user's occasions. Frontend adds an injectable `calendar` Redux module, a `/mfg/calendar` remote page with month grid/agenda, occasion form and shared `TimingBadge`, and gateway module-federation wiring.

**Tech Stack:** Java 21, Spring Boot 4.1.1 WebFlux, R2DBC, PostgreSQL/PostGIS, Liquibase, JUnit 5/AssertJ/Testcontainers/WebTestClient, React 19, Redux Toolkit, react-router, react-bootstrap, dayjs, Vitest, Cypress, Module Federation/Vite.

**Spec:** `docs/superpowers/specs/2026-12-25-mfg-calendar-timing-design.md`; ADR proposals `docs/adr/0004-mfg-calendar-first-timing-engine.md` and `docs/adr/0005-mfg-calendar-planned-occasions.md`; design source `docs/superpowers/specs/2026-12-12-mfg-design.md` (G2, G5, D8, D13, delivery row 428) and `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`.

## Global Constraints

- Plan 3b identity/ledger is delivered; `userKey` is JWT `sub` or `anon:<token>` from the `mfg_anon` cookie, resolved only through `IdentityService`. Never use `preferred_username` or a FK to the generated `User`.
- No entity generation/regeneration: never modify `reactive-mf.jdl` or run `jhipster entity`; edit existing generated entity/DTO/mapper fields only where this plan names them (Plan 3a.5 precedent).
- New schema only through `mfg/src/main/resources/config/liquibase/changelog/20261225090000_mfg_calendar_timing.xml`, registered in `master.xml` after `20261222090000_identity_ledger_hardening.xml` and before the incremental needle; the changeset has a complete `<rollback>`; never edit an applied changeset.
- Naive UTC timestamps (`now() AT TIME ZONE 'UTC'`); all SQL lives in the `repository` package (`TechnicalStructureTest` forbids Persistence → Service); raw SQL only in Liquibase changelogs.
- Generated entity endpoints (`/api/<entity>/**`) stay `ROLE_ADMIN`; public GETs are enumerated in `SecurityConfiguration.PUBLIC_GET_PATTERNS`; `/api/me/**` stays `permitAll` but every resource resolves identity and enforces ownership.
- No new schedule, no Liquibase fixture and no direct insert path: offers stay imported only through `OfferImportService`; sale seasons are imported only through `SaleSeasonImportService` under `LifecycleLockRepository.IMPORT_LOCK_KEY` via the existing CLI runner/admin trigger pattern.
- Sale-season data: `source_url` must be an HTTP(S) page with a host; no `SaleSeason` with blank `source_url` may drive a `BUY_NOW`/`WAIT_UNTIL` answer; never invent offers, prices, sale dates or price history; `UNKNOWN` is legitimate and must render.
- `OfferWindow` weekday/time-of-day stays informational for eligibility (Plan 3a.5); it is only a timing signal + calendar display. Timezone defaults to `Asia/Riyadh`.
- i18n: every UI string has `en` and `ar-ly` keys in the JSON bundles; never hardcode strings; `registerTranslations` auto-loads `i18n/<locale>/*.json`, so new bundles need no registration code.
- Seed CSVs stay byte-identical between `docs/superpowers/specs/2026-12-13-mfg-seed/` and `mfg/src/main/resources/seed/` (`SeedDriftGuardTest`); do not update `docs/superpowers/archive/mfg-timeline.md`.
- No card secrets/PAN/CVV anywhere; generated `/api/**` and `/api/admin/**` behavior unchanged except the new admin sale-season import endpoint.
- Worktree commands: backend from `mfg/` using `./gradlew.bat` on Windows (CI uses `./gradlew`); frontend from repo root `npm run webapp:test --workspace mfg`; gateway `npm run webapp:test --workspace gateway`. PR CI is the finish verifier; run targeted tests locally for changed code.

## Review Focus

- An unsourced or admin-created `SaleSeason` (blank/null `source_url`) must never produce `WAIT_UNTIL`/`BUY_NOW`; it falls through to recurrence or `UNKNOWN` (tested in `TimingRulesTest`).
- Timezone/day boundaries: evaluating around UTC midnight, Riyadh-local weekdays, `startTime`/`endTime` edges and month boundaries must not shift an answer/occurrence to the wrong day or duplicate it (tested in `TimingRulesTest`, `CalendarOccurrencesTest`, `MeCalendarResourceIT`).
- Occasion ownership and kind isolation: another user cannot read/update/delete an occasion, a `PLAN`/`WATCH` commitment cannot be changed/deleted through `/api/me/occasions`, and missing/forged identity returns 401 with no rows written (tested in `MeOccasionResourceIT`).
- Calendar month membership: seasons/offers/occasions touching the first/last day are included, adjacent-month items are excluded, windows crossing the boundary are clamped, and multiple overlapping windows produce one offer with de-duplicated sorted occurrences (tested in `CalendarOccurrencesTest`, `MeCalendarResourceIT`).
- Calendar filters/status: stale (`lastVerifiedAt` past freshness TTL), withdrawn/expired, non-CORE and out-of-radius offers are excluded; online offers are included once; card filtering keeps no-card offers and excludes card-scoped offers for cards the user does not hold (tested in `MeCalendarResourceIT`).

## Builder calls

- `SaleSeason.confidence` reuses `OfferConfidence` (`HIGH|MEDIUM|LOW`); new columns are nullable so existing dev/admin rows remain valid; the importer and timing engine enforce the active contract.
- Planned occasions are `Commitment(kind=OCCASION)` rows with nullable `commitment.title varchar(160)`; occasion date maps to `deadline = date.atTime(23, 59, 59).toInstant(ZoneOffset.UTC)` and the API returns `date` as `LocalDate`.
- Occasion API: `/api/me/occasions`; calendar API: `/api/me/calendar?month=YYYY-MM&lat=&lon=&radius=` (radius metres, default 50000, clamped 1000–50000); timing API: `/api/public/offers/{id}/timing`.
- Timing has no artificial season horizon: the nearest upcoming sourced season is the wait target. Offer timings in the calendar are computed with the same `TimingRules` evaluator as the public endpoint.
- Calendar offers include nearby branch offers and `ONLINE` offers; offers without any `OfferWindow` row are omitted from the month grid.
- Frontend calendar radius defaults to 50 km (slider 1–50 km); existing browse radius defaults stay unchanged.

---

### Task 1: Activate the sale-seasons seed contract and curate the 7 rows

**Files:**

- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed/sale-seasons.csv`
- Modify: `mfg/src/main/resources/seed/sale-seasons.csv`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SaleSeasonSeedContractTest.java`

**Interfaces:**

- Consumes: `CsvTable.read(Path)` / `CsvRow` cell accessors (follow `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvTableTest.java`), `SeedDriftGuardTest`.
- Produces: CSV header `season_key,name_en,name_ar,start_date,end_date,region,confidence,source_url,last_verified_at,notes`; 7 rows with stable `season_key` values (`founding-day-2027`, `national-day-2027`, `white-friday-2027`, `ramadan-2027`, `eid-al-fitr-2027`, `eid-al-adha-2027`, `back-to-school-2027`), all with HTTP(S) `source_url` and ISO `last_verified_at`.

- [ ] **Step 1: Write the failing seed contract test**

Create `SaleSeasonSeedContractTest` with assertions:

```java
class SaleSeasonSeedContractTest {
    private static final Path CURATED = Path.of("../docs/superpowers/specs/2026-12-13-mfg-seed/sale-seasons.csv");
    private static final List<String> HEADER = List.of(
        "season_key", "name_en", "name_ar", "start_date", "end_date",
        "region", "confidence", "source_url", "last_verified_at", "notes");

    @Test
    void sale_seasons_header_shape_and_sources_are_complete() throws Exception {
        CsvTable table = CsvTable.read(CURATED);
        assertThat(table.headers()).containsExactlyElementsOf(HEADER);
        assertThat(table.rows()).hasSize(7);
        for (CsvRow row : table.rows()) {
            assertThat(row.get("season_key")).isNotBlank();
            URI source = URI.create(row.get("source_url"));
            assertThat(source.getScheme()).isIn("http", "https");
            assertThat(source.getHost()).isNotBlank();
            LocalDate.parse(row.get("last_verified_at"));
            assertThat(row.get("confidence")).isIn("HIGH", "MEDIUM", "LOW");
            assertThat(LocalDate.parse(row.get("start_date")))
                .isBeforeOrEqualTo(LocalDate.parse(row.get("end_date")));
        }
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run from `mfg/`: `./gradlew.bat test --tests "*SaleSeasonSeedContractTest"`
Expected: FAIL — actual header lacks `last_verified_at` (and/or empty `source_url` assertions fail).

- [ ] **Step 3: Curate the data and activate the contract doc**

- Research and set a real public `source_url` for each of the 7 rows (official government/statutory announcement pages where they exist; reputable public calendar/news pages for campaign windows). Never invent a discount window or campaign date; preserve the existing `notes` caveats.
- Add a `last_verified_at` column with `2026-12-25` (transcription date) to every row; keep `name_ar`, `region=KSA`, dates and confidences.
- Copy the curated CSV byte-for-byte to `mfg/src/main/resources/seed/sale-seasons.csv`.
- Update `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`: replace the "`sale-seasons.csv` is out of Plan 2 scope" section with the active Plan 4 rules (required columns, `source_url` HTTP(S) required, `last_verified_at` ISO date, confidence values, dates ISO with `end >= start`, missing Arabic warns, upsert by stable `season_key`, no season drives wait-until without `source_url`); update the files table count/columns; remove the `Sale seasons: 4/7 rows have an empty source_url` known-data-issue line.

- [ ] **Step 4: Run the tests to verify they pass**

Run from `mfg/`: `./gradlew.bat test --tests "*SaleSeasonSeedContractTest" --tests "*SeedDriftGuardTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add docs/superpowers/specs/2026-12-13-mfg-seed-contract.md docs/superpowers/specs/2026-12-13-mfg-seed/sale-seasons.csv mfg/src/main/resources/seed/sale-seasons.csv mfg/src/test/java/com/okta/developer/mfg/service/importer/SaleSeasonSeedContractTest.java
git commit -m "feat(mfg): activate and source the sale-seasons seed contract"
```

---

### Task 2: Add sale-season source fields and commitment title schema

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261225090000_mfg_calendar_timing.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (include the new changelog after `20261222090000_identity_ledger_hardening.xml`, before `<!-- jhipster-needle-liquibase-add-incremental-changelog -->`)
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/SaleSeason.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/dto/SaleSeasonDTO.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/mapper/SaleSeasonMapper.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/browse/SaleSeasonView.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/domain/Commitment.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/dto/CommitmentDTO.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/mapper/CommitmentMapper.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/PublicCatalogueResourceIT.java`

**Interfaces:**

- Consumes: existing Liquibase style (`${datetimeType}`, explicit `<rollback>`, named index), existing `SaleSeason`/`Commitment` generated mappers.
- Produces:
  - `sale_season` added columns: `confidence varchar(16)`, `source_url varchar(1024)`, `last_verified_at datetime` (via `${datetimeType}`), `notes varchar(2000)`; unique index `ux_sale_season__key` on `sale_season(key)`.
  - `commitment` added column: `title varchar(160)` nullable.
  - `SaleSeason` fields/getters/setters: `OfferConfidence confidence`, `String sourceUrl`, `Instant lastVerifiedAt`, `String notes`.
  - `SaleSeasonView` record: `(Long id, String key, String nameEn, String nameAr, LocalDate startDate, LocalDate endDate, String region, OfferConfidence confidence, String sourceUrl, Instant lastVerifiedAt)`.
  - `Commitment.title` getter/setter and DTO/mapper field.

- [ ] **Step 1: Write the failing public catalogue assertion**

In `PublicCatalogueResourceIT`'s sale-season test, set the new fields when saving the probe season:

```java
season.setConfidence(OfferConfidence.HIGH);
season.setSourceUrl("https://example.org/seasons/probe");
season.setLastVerifiedAt(Instant.parse("2026-12-25T00:00:00Z"));
season.setNotes("probe note");
// GET /api/public/sale-seasons/{id} assertions:
.jsonPath().value("confidence", "HIGH")
.jsonPath().value("sourceUrl", "https://example.org/seasons/probe")
.jsonPath().value("lastVerifiedAt", "2026-12-25T00:00:00Z");
```

- [ ] **Step 2: Run the test to verify it fails**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*PublicCatalogueResourceIT*"`
Expected: FAIL to compile / missing `setConfidence`/fields.

- [ ] **Step 3: Add the changelog and entity fields**

Create `20261225090000_mfg_calendar_timing.xml` with one changeset `20261225090000-1` (author `mfg`) using `<addColumn>` for all five columns and `<createIndex unique="true" indexName="ux_sale_season__key">` on `sale_season(key)`, plus a complete `<rollback>` dropping the index and columns. Register it in `master.xml` at the stated needle location. Add entity/DTO/mapper fields, update `PublicCatalogueService.toView` to populate the new `SaleSeasonView` fields, and add `title` to `Commitment`/`CommitmentDTO`/`CommitmentMapper`.

- [ ] **Step 4: Run the tests to verify they pass**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*PublicCatalogueResourceIT*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/resources/config/liquibase/changelog/20261225090000_mfg_calendar_timing.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/main/java/com/okta/developer/mfg/domain/SaleSeason.java mfg/src/main/java/com/okta/developer/mfg/service/dto/SaleSeasonDTO.java mfg/src/main/java/com/okta/developer/mfg/service/mapper/SaleSeasonMapper.java mfg/src/main/java/com/okta/developer/mfg/service/browse/SaleSeasonView.java mfg/src/main/java/com/okta/developer/mfg/service/browse/PublicCatalogueService.java mfg/src/main/java/com/okta/developer/mfg/domain/Commitment.java mfg/src/main/java/com/okta/developer/mfg/service/dto/CommitmentDTO.java mfg/src/main/java/com/okta/developer/mfg/service/mapper/CommitmentMapper.java mfg/src/test/java/com/okta/developer/mfg/web/rest/PublicCatalogueResourceIT.java
git commit -m "feat(mfg): add calendar timing schema fields"
```

---

### Task 3: Import sale seasons through the existing importer boundary

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonImportReport.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonRowRejection.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonCsvFormatException.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonImportService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/AdminSaleSeasonImportResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SaleSeasonImportServiceIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/AdminSaleSeasonImportResourceIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java`

**Interfaces:**

- Consumes: `CsvTable`, `CsvRow`, `LifecycleLockRepository.acquire/release`, `LifecycleLockRepository.IMPORT_LOCK_KEY`, `TransactionalOperator`, `DatabaseClient`, `SourceUrlPolicy` conventions, existing temp-file upload pattern in `AdminOfferImportResource`.
- Produces:
  - `public record SaleSeasonImportReport(int rowsRead, int created, int updated, int rejected, List<SaleSeasonRowRejection> rejections)`
  - `public record SaleSeasonRowRejection(int rowNumber, String seasonKey, List<String> reasons)`
  - `public class SaleSeasonCsvFormatException extends RuntimeException`
  - `public Mono<SaleSeasonImportReport> importSeasons(Path csvPath)` on `SaleSeasonImportService`.
  - `POST /api/admin/sale-seasons/import` (multipart part `file`) returning `Mono<SaleSeasonImportReport>` (200), 400 on `SaleSeasonCsvFormatException`.
  - `OfferImportRunner` imports `directory.resolve("sale-seasons.csv")` after offers when that file exists.

- [ ] **Step 1: Write failing importer ITs**

`SaleSeasonImportServiceIT` cases:

```java
@Test
void imports_curated_seasons_and_reimport_upserts_by_key() { /* created=7, updated=0; re-import created=0, updated=7; count(sale_season)=7; fields persisted */ }

@Test
void rejects_rows_with_missing_source_url_invalid_confidence_or_bad_dates() { /* rejected=4; no rows persisted for rejected keys; reasons mention source_url/confidence/end_date */ }
```

`AdminSaleSeasonImportResourceIT`: admin multipart POST returns 200 with JSON `rowsRead/created/updated/rejected`; non-admin is rejected (401/403 per existing access-control behavior); malformed CSV returns 400. `OfferImportRunnerTest`: when the import directory contains `sale-seasons.csv`, the runner invokes the sale-season import too.

- [ ] **Step 2: Run the tests to verify they fail**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*SaleSeasonImportServiceIT*" --tests "*AdminSaleSeasonImportResourceIT*"` and `./gradlew.bat test --tests "*OfferImportRunnerTest*"`
Expected: FAIL — classes/endpoint missing.

- [ ] **Step 3: Implement the import service and triggers**

- Parse with `CsvTable`; missing required header column → throw `SaleSeasonCsvFormatException`.
- Per-row validation (collect all reasons; reject the row, keep importing others): non-blank key; non-blank `name_en`; `name_ar` optional (stored as-is); ISO `start_date`/`end_date` with `end >= start`; non-blank `region`; `confidence` in `HIGH|MEDIUM|LOW`; `source_url` HTTP(S) URI with host; ISO `last_verified_at` parsed to `Instant` at UTC start of day; `notes` optional.
- Acquire `LifecycleLockRepository.IMPORT_LOCK_KEY`, validate all rows, upsert valid rows inside one `TransactionalOperator` transaction with `INSERT INTO sale_season (key, name_en, name_ar, start_date, end_date, region, confidence, source_url, last_verified_at, notes) VALUES (...) ON CONFLICT (key) DO UPDATE SET ... RETURNING (xmax = 0) AS inserted` (or equivalent created/updated detection), releasing the lock with `locks.release`; return counts and rejections.
- `AdminSaleSeasonImportResource` mirrors `AdminOfferImportResource`'s temp-file transfer/delete-in-`doFinally` and maps `SaleSeasonCsvFormatException` to 400.
- Wire `OfferImportRunner` after the offers import: if `Files.exists(directory.resolve("sale-seasons.csv"))`, chain `saleSeasonImportService.importSeasons(...)` and include its counts in the log; keep the existing exit-code rule based on offers changed.

- [ ] **Step 4: Run the tests to verify they pass**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*SaleSeasonImportServiceIT*" --tests "*AdminSaleSeasonImportResourceIT*"` and `./gradlew.bat test --tests "*OfferImportRunnerTest*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonImportReport.java mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonRowRejection.java mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonCsvFormatException.java mfg/src/main/java/com/okta/developer/mfg/service/importer/SaleSeasonImportService.java mfg/src/main/java/com/okta/developer/mfg/web/rest/AdminSaleSeasonImportResource.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java mfg/src/test/java/com/okta/developer/mfg/service/importer/SaleSeasonImportServiceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/AdminSaleSeasonImportResourceIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java
git commit -m "feat(mfg): import sale seasons via the importer boundary"
```

---

### Task 4: Calendar-first timing rules and public timing endpoint

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/timing/TimingAnswer.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/timing/TimingReasonCode.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/timing/TimingAnswerView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/timing/TimingRules.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/timing/TimingService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/config/ClockConfiguration.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferTimingResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/timing/TimingRulesTest.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferTimingResourceIT.java`
- Test: modify the access-control matrix test that pins `SecurityConfiguration.PUBLIC_GET_PATTERNS` (locate via `PUBLIC_GET_PATTERNS`/`ApiAccessControlMatrixIT`) to include the timing GET.

**Interfaces:**

- Consumes: `OfferDetailRepository.findServableById(Long, int)`, `OfferDetail` (`id`, `branchCity`, `windows`), `OfferWindowView(id, validFrom, validTo, daysOfWeek, startTime, endTime, timezone)`, `SaleSeasonRepository.findAll()`, `SaleSeason` fields from Task 2, freshness property `mfg.lifecycle.freshness-ttl-days` (default 7, same pattern as `PublicCatalogueService`), `Clock` bean.
- Produces:
  - `public enum TimingAnswer { BUY_NOW, WAIT_UNTIL, UNKNOWN }`
  - `public enum TimingReasonCode { SALE_SEASON_ACTIVE, SALE_SEASON_UPCOMING, OFFER_WINDOW_CURRENT, OFFER_WINDOW_NEXT, NO_SIGNAL }`
  - `public record TimingAnswerView(Long offerId, TimingAnswer answer, LocalDate waitUntil, TimingReasonCode reasonCode, String seasonKey, String seasonNameEn, String seasonNameAr, OfferConfidence confidence, LocalDate evaluatedOn)`
  - `@Component public class TimingRules { public TimingAnswerView answer(Long offerId, String branchCity, List<OfferWindowView> windows, List<SaleSeason> seasons, Instant now); }`
  - `TimingService.answerForOffer(Long offerId)` → `Mono<TimingAnswerView>`; `ClockConfiguration` provides `Clock.systemUTC()`.
  - `GET /api/public/offers/{id}/timing` → 200 JSON `TimingAnswerView`; unknown/unservable → 404; added to `PUBLIC_GET_PATTERNS`.

- [ ] **Step 1: Write the failing unit tests**

Create `TimingRulesTest` with fixed clocks and these cases/assertions (exact values):

```java
// now = 2026-12-25T09:00:00Z (Riyadh 12:00)
active sourced season (2026-12-20..2026-12-31, HIGH) -> BUY_NOW, SALE_SEASON_ACTIVE, confidence HIGH, waitUntil null
upcoming sourced season (2027-02-08..2027-03-08, MEDIUM), no active window -> WAIT_UNTIL, waitUntil 2027-02-08, SALE_SEASON_UPCOMING, confidence MEDIUM, seasonKey "ramadan-2027"
upcoming unsourced season (sourceUrl "") only -> UNKNOWN, NO_SIGNAL, confidence LOW
sourceUrl "  " season -> ignored
active window (validFrom 2026-12-25, validTo 2026-12-25, daysOfWeek "FRI", 09:00-17:00, Asia/Riyadh; 2026-12-25 is Friday) -> BUY_NOW, OFFER_WINDOW_CURRENT, HIGH
future weekday window (daysOfWeek "MON", 10:00-12:00, validFrom 2026-12-25, validTo 2027-01-31) -> WAIT_UNTIL, waitUntil 2026-12-28, OFFER_WINDOW_NEXT, HIGH
same-day later start (today FRI, 14:00-16:00 at 12:00 Riyadh) -> WAIT_UNTIL, waitUntil 2026-12-25
time window end boundary (local time == endTime) -> not active
no windows and no seasons -> UNKNOWN, NO_SIGNAL, LOW
unsourced upcoming season plus future window -> uses recurrence WAIT_UNTIL (not season)
now 2026-12-31T21:30:00Z (Riyadh 2027-01-01) -> evaluatedOn 2027-01-01; a 2027-01-01 window is active
region "KSA" matches any branchCity; region matching branchCity case-insensitively matches; other region ignored
```

- [ ] **Step 2: Run the tests to verify they fail**

Run from `mfg/`: `./gradlew.bat test --tests "*TimingRulesTest*"`
Expected: FAIL — types missing.

- [ ] **Step 3: Implement `TimingRules`, `TimingService` and `OfferTimingResource`**

Implement the ladder exactly as D4-2 in the spec:

- `ZONE = ZoneId.of("Asia/Riyadh")`; `today = LocalDate.ofInstant(now, ZONE)`; `evaluatedOn = today`.
- Filter seasons by non-blank `sourceUrl` and applicable region (blank, `KSA`, or equal to `branchCity` ignoring case); active (`startDate <= today <= endDate`) sorted by `startDate` asc then `key`; upcoming (`startDate > today`) sorted by `startDate` asc then `key`. Confidence = season confidence or `MEDIUM` when null.
- Window evaluation: timezone = blank/invalid ⇒ `Asia/Riyadh`; date range inclusive with null = unbounded; weekday tokens `MON..SUN` (blank = every day); local time `[startTime, endTime)` (`startTime` null = 00:00, `endTime` null = 24:00, `endTime <= startTime` = no time match). Active window → `BUY_NOW`/`OFFER_WINDOW_CURRENT`/`HIGH`. Otherwise iterate candidate dates from today through `min(validTo or today+366, today+366)` for the earliest matching start instant after `now`; return `WAIT_UNTIL` with that local date/`OFFER_WINDOW_NEXT`/`HIGH`. Else `UNKNOWN`/`NO_SIGNAL`/`LOW`.
- `TimingService` loads the servable offer via `OfferDetailRepository.findServableById(offerId, freshnessTtlDays)` (empty → empty Mono), loads `SaleSeasonRepository.findAll()` and calls `TimingRules.answer(detail.id(), detail.branchCity(), detail.windows(), seasons, clock.instant())`. Inject `Clock`.
- `OfferTimingResource` maps empty to 404 (`ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")`), path `/api/public/offers/{id}/timing`; add the pattern to `PUBLIC_GET_PATTERNS` and update the matrix test.

- [ ] **Step 4: Write and run the endpoint IT**

`OfferTimingResourceIT` (Testcontainers, `TestDataCleaner`) seeds a servable offer with window/seasons and asserts `GET /api/public/offers/{id}/timing` returns 200 JSON with `answer`, `reasonCode`, `confidence`, `evaluatedOn`; unknown id and withdrawn/expired offer return 404; anonymous request allowed. Run from `mfg/`: `./gradlew.bat test --tests "*TimingRulesTest*"` and `./gradlew.bat integrationTest --tests "*OfferTimingResourceIT*"`.
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/timing mfg/src/main/java/com/okta/developer/mfg/config/ClockConfiguration.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferTimingResource.java mfg/src/main/java/com/okta/developer/mfg/config/SecurityConfiguration.java mfg/src/test/java/com/okta/developer/mfg/service/timing/TimingRulesTest.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferTimingResourceIT.java
git commit -m "feat(mfg): add calendar-first timing engine and endpoint"
```

(Include the modified access-control matrix test path in `git add` when changing it.)

---

### Task 5: Planned occasions CRUD on Commitment(kind = OCCASION)

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/MeOccasionRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionRequest.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeOccasionResource.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/ledger/CommitmentService.java`
- Modify: `mfg/src/main/java/com/okta/developer/mfg/repository/MeCommitmentRepository.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeOccasionResourceIT.java`
- Test: modify `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCommitmentResourceIT.java` (optional `title` round-trip)

**Interfaces:**

- Consumes: `IdentityService.resolveUserKey(ServerWebExchange)`, `TransactionalOperator`, `DatabaseClient`, `MeCommitmentRepository` UTC binding (`utc`/`instantOrNull`), `IntegrationTest`, `TestDataCleaner`, `mockJwt()`/cookie helpers from `MeCommitmentResourceIT`.
- Produces:
  - `public record OccasionRequest(String title, LocalDate date, String city, BigDecimal budgetAmount)`
  - `public record OccasionView(Long id, String title, LocalDate date, String city, BigDecimal budgetAmount)`
  - `OccasionService`: `Flux<OccasionView> list(String userKey, LocalDate from, LocalDate to)`, `Mono<OccasionView> create(String userKey, OccasionRequest request)`, `Mono<OccasionView> update(String userKey, Long id, OccasionRequest request)`, `Mono<Void> delete(String userKey, Long id)`.
  - `MeOccasionRepository` methods: `Flux<OccasionRow> list(String userKey, Instant fromInclusive, Instant toExclusive)` (null bounds unbounded), `Mono<OccasionRow> insert(String userKey, String title, Instant startsAt, Instant deadline, String city, BigDecimal budgetAmount)`, `Mono<OccasionRow> update(Long id, String userKey, String title, Instant deadline, String city, BigDecimal budgetAmount)`, `Mono<Long> deleteOccasion(Long id, String userKey)`; nested `record OccasionRow(Long id, String title, Instant deadline, String city, BigDecimal budgetAmount)`.
  - `MeOccasionResource` `@RequestMapping("/api/me/occasions")`: `GET` (`from`/`to` ISO dates both or neither; one missing → 400), `POST` 201, `PUT /{id}` 200, `DELETE /{id}` 204.
  - `CommitmentService.CreateCommitmentRequest` adds optional `String title`; `CommitmentView` adds `String title`; `MeCommitmentRepository.insertCommitment` includes `title` and `listCommitments`/`CommitmentRow` select it (existing callers/tests updated).

- [ ] **Step 1: Write the failing IT**

`MeOccasionResourceIT` cases (use anon cookie via `activateAnon`/`mfg_anon` and JWT via `mockJwt()`):

```java
// POST /api/me/occasions cookie anon {"title":"Eid dinner","date":"2027-03-10","city":"Riyadh","budgetAmount":250}
// -> 201 {"id":..,"title":"Eid dinner","date":"2027-03-10","city":"Riyadh","budgetAmount":250}
// DB row: commitment.kind='OCCASION', status='ACTIVE', user_key='anon:<token>', deadline=2027-03-10T23:59:59Z
// GET /api/me/occasions?from=2027-03-01&to=2027-03-31 returns it; from=2027-04-01 returns empty
// user B (different cookie) GET does not see it; PUT/DELETE by user B -> 404
// PUT by owner updates title/date/city/budget; DELETE by owner removes item rows and commitment -> 204; second DELETE -> 404
// non-OCCASION commitment id via /api/me/occasions/{id} PUT/DELETE -> 404 and row unchanged
// no cookie/header -> 401, no row written; blank title or >160 chars or missing date or negative budget -> 400
// create anon, POST /api/identity/merge as JWT subject with cookie -> GET occasions under subject returns the occasion
```

- [ ] **Step 2: Run the test to verify it fails**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*MeOccasionResourceIT*"`
Expected: FAIL — endpoint/service missing.

- [ ] **Step 3: Implement repository, service, resource and title propagation**

- All SQL restricted to `kind = 'OCCASION'` for list/update/delete; `deadline = date.atTime(23, 59, 59).toInstant(ZoneOffset.UTC)`; `OccasionView.date = deadline.atZone(ZoneOffset.UTC).toLocalDate()`; `startsAt = Instant.now()`.
- Validation in `OccasionService`: non-null request; `title` non-blank and `title.trim().length() <= 160`; `date` non-null; `budgetAmount` null or `>= 0`; invalid → `ResponseStatusException(HttpStatus.BAD_REQUEST, ...)`. Not found/foreign/wrong kind → `ResponseStatusException(HttpStatus.NOT_FOUND, "Occasion not found")`.
- `delete` uses `TransactionalOperator`: delete `commitment_item` rows for the owned OCCASION commitment, then delete the commitment; return empty error → 404.
- Update `MeCommitmentRepository` and `CommitmentService` to carry `title` (existing `/api/me/commitments` still accepts/returns optional title for any kind).
- Add `@RequestBody Mono<OccasionRequest>` handling mirroring `MeCommitmentResource`; identity resolution via `identityService.resolveUserKey(exchange)`.

- [ ] **Step 4: Run the tests to verify they pass**

Run from `mfg/`: `./gradlew.bat integrationTest --tests "*MeOccasionResourceIT*" --tests "*MeCommitmentResourceIT*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/MeOccasionRepository.java mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionService.java mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionRequest.java mfg/src/main/java/com/okta/developer/mfg/service/ledger/OccasionView.java mfg/src/main/java/com/okta/developer/mfg/web/rest/MeOccasionResource.java mfg/src/main/java/com/okta/developer/mfg/service/ledger/CommitmentService.java mfg/src/main/java/com/okta/developer/mfg/repository/MeCommitmentRepository.java mfg/src/test/java/com/okta/developer/mfg/web/rest/MeOccasionResourceIT.java mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCommitmentResourceIT.java
git commit -m "feat(mfg): add planned occasion CRUD on commitment kind OCCASION"
```

---

### Task 6: Calendar month query, occurrences and `/api/me/calendar`

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/CalendarQuery.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/CalendarOfferRow.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/CalendarWindowRow.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/CalendarRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/calendar/CalendarOccurrenceView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/calendar/CalendarOfferView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/calendar/CalendarMonthView.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/calendar/CalendarOccurrences.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/calendar/CalendarService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCalendarResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/calendar/CalendarOccurrencesTest.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCalendarResourceIT.java`

**Interfaces:**

- Consumes: `SaleSeasonRepository.findAll()`, `SaleSeasonView`, `OfferWindowView`/window semantics, `BranchSpatialRepository` spatial/card-filter SQL patterns (`ST_DWithin`, freshness filter, CORE/ACTIVE, scoped card matching), `MeProfileService.listCards(userKey)`, `OccasionService.list`, `TimingRules.answer`, `IdentityService.resolveUserKey`, `LifecycleLockRepository`, `Clock`.
- Produces:
  - `public record CalendarQuery(LocalDate fromDate, LocalDate toDate, double latitude, double longitude, int radiusMetres, List<Long> cardProductIds)` — `fromDate` inclusive, `toDate` exclusive (next month start).
  - `public record CalendarOfferRow(Long id, String offerKey, String titleEn, String titleAr, String summaryEn, String summaryAr, OfferCategory category, OfferChannel channel, BigDecimal price, BigDecimal originalPrice, String currency, String merchantNameEn, String merchantNameAr, String branchCity, String eligibilityTextEn, String eligibilityTextAr, String sourceUrl, Instant lastVerifiedAt, OfferConfidence confidence, Long branchId, Double distanceMetres)`
  - `public record CalendarWindowRow(Long offerId, Long id, LocalDate validFrom, LocalDate validTo, String daysOfWeek, LocalTime startTime, LocalTime endTime, String timezone)`
  - `CalendarRepository.findOffers(CalendarQuery query, int freshnessTtlDays)` and `findWindows(List<Long> offerIds)`.
  - `public record CalendarOccurrenceView(LocalDate date, LocalTime startTime, LocalTime endTime)`
  - `public record CalendarOfferView(Long id, String offerKey, String titleEn, String titleAr, String summaryEn, String summaryAr, OfferCategory category, OfferChannel channel, BigDecimal price, BigDecimal originalPrice, String currency, String merchantNameEn, String merchantNameAr, String branchCity, String eligibilityTextEn, String eligibilityTextAr, String sourceUrl, Instant lastVerifiedAt, OfferConfidence confidence, Long branchId, Double distanceMetres, List<CalendarOccurrenceView> occurrences, TimingAnswerView timing)`
  - `public record CalendarMonthView(String month, List<SaleSeasonView> seasons, List<CalendarOfferView> offers, List<OccasionView> occasions)`
  - `CalendarOccurrences.occurrencesFor(CalendarWindowRow window, YearMonth month)` → sorted `List<CalendarOccurrenceView>`.
  - `CalendarService.monthView(String userKey, YearMonth month, double latitude, double longitude, int radiusMetres)` → `Mono<CalendarMonthView>`.
  - `GET /api/me/calendar` params `month` (optional, default current `Asia/Riyadh` month), `lat`, `lon` required, `radius` default `50000`; returns `CalendarMonthView`; invalid month/coords → 400; radius clamped 1000–50000; missing identity → 401.

- [ ] **Step 1: Write the failing occurrence unit tests**

`CalendarOccurrencesTest` cases:

```java
weekday_window_daysOfWeek_MON_TUE_on_2027_02_month (2027-02-01 is Monday) -> occurrences only on 2027-02-01,02,08,09... within validFrom/validTo; sorted
blank_daysOfWeek_emits_every_date_in_month_clamped_by_validFrom_validTo
blank_startTime_emits_null_startTime_and_null_endTime_emits_null_endTime; explicit times preserved
window_starting_before_month_emits_only_month_dates; window_ending_after_month_does_not_leak_into_next_month
month_with_31_days_ends_on_2027_01_31_no_adjacent_month_dates
```

- [ ] **Step 2: Run the tests to verify they fail**

Run from `mfg/`: `./gradlew.bat test --tests "*CalendarOccurrencesTest*"`
Expected: FAIL — types missing.

- [ ] **Step 3: Implement repository, occurrence expansion, service and resource**

- `CalendarOccurrences.occurrencesFor`: iterate dates from `max(validFrom, monthStart)` to `min(validTo, monthEnd)` (null bounds = month start/end); keep dates whose day token (`MON..SUN`) matches when `daysOfWeek` non-blank; emit `CalendarOccurrenceView(date, startTime, endTime)`; sort by date then startTime then endTime.
- `CalendarRepository` SQL: select `ACTIVE`, `CORE`, freshness-eligible offers (`last_verified_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => :freshness_ttl_days)`) with at least one `offer_window` overlapping `[fromDate, toDate)` (`(valid_from IS NULL OR valid_from < :to_date) AND (valid_to IS NULL OR valid_to > :from_date)`); spatial branch condition (`ST_DWithin` + GeoBox envelope like `BranchSpatialRepository`) **or** `channel = 'ONLINE'`; when `cardProductIds` is non-empty keep offers with no eligibility rule/kind `NONE` plus offers whose primary/card rule matches one of those card product ids using the same scoped matching semantics as `BranchSpatialRepository`; return nearest distance (null for ONLINE), deterministic ordering (distance nulls last, offer id). `findWindows` selects window fields with `valid_from::date`/`valid_to::date` for the offer ids.
- `CalendarService.monthView`: `monthRange = [month.atDay(1), month.plusMonths(1).atDay(1))`; load seasons (`findAll()`, filter overlap month inclusive by `startDate`/`endDate`, map to `SaleSeasonView`, sort startDate then key); load user cards via `MeProfileService.listCards(userKey)` collect `cardProductId` list (ignore nulls); call `calendar.findOffers(query, freshnessTtlDays)`, then `findWindows(ids)`, group windows by offer id, expand occurrences per offer with `CalendarOccurrences`, de-duplicate occurrences (`date,startTime,endTime`) sorted; compute `TimingRules.answer(offer.id(), offer.branchCity(), windowViewsForOffer, seasons, clock.instant())`; build `CalendarOfferView` (skip offers with no occurrences); load `occasionService.list(userKey, monthStart, monthEnd)`; return `CalendarMonthView(month.toString(), seasons, offers, occasions)`.
- `MeCalendarResource`: parse `YearMonth.parse(month)` (400 on `DateTimeParseException`), validate lat/lon bounds as `OfferNearbyResource`, default radius 50000 and clamp 1000–50000 (400 if negative), resolve identity, call service.

- [ ] **Step 4: Write and run the calendar IT**

`MeCalendarResourceIT` cases (seed offers/windows/cards/occasions around the current `Asia/Riyadh` month via fixtures/database):

- anon cookie calendar returns month seasons overlapping the month, offers with occurrences and a timing answer, and only the caller's occasions;
- recurring weekday/time offer produces matching weekday occurrences and preserves times; dated offer spans its window; month-boundary window is clamped, adjacent month excluded, offer with two overlapping windows appears once with de-duplicated sorted occurrences;
- radius filter excludes a far branch; stale (`lastVerifiedAt` older than TTL), `WITHDRAWN`, and `BACKGROUND` offers are excluded; `ONLINE` offer included once;
- user card filtering keeps NONE/no-rule offers and card-matching offers, excludes offers scoped to a card the user does not hold;
- invalid month/coords/radius → 400; missing identity → 401; `radius=999999` is clamped to 50000 (far branch >50 km excluded).

Run from `mfg/`: `./gradlew.bat test --tests "*CalendarOccurrencesTest*"` and `./gradlew.bat integrationTest --tests "*MeCalendarResourceIT*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/CalendarQuery.java mfg/src/main/java/com/okta/developer/mfg/repository/CalendarOfferRow.java mfg/src/main/java/com/okta/developer/mfg/repository/CalendarWindowRow.java mfg/src/main/java/com/okta/developer/mfg/repository/CalendarRepository.java mfg/src/main/java/com/okta/developer/mfg/service/calendar mfg/src/main/java/com/okta/developer/mfg/web/rest/MeCalendarResource.java mfg/src/test/java/com/okta/developer/mfg/service/calendar/CalendarOccurrencesTest.java mfg/src/test/java/com/okta/developer/mfg/web/rest/MeCalendarResourceIT.java
git commit -m "feat(mfg): add month calendar query and endpoint"
```

---

### Task 7: Frontend calendar API, types, grid helpers and Redux slice

**Files:**

- Create: `mfg/src/main/webapp/app/modules/calendar/api/types.ts`
- Create: `mfg/src/main/webapp/app/modules/calendar/api/calendar-api.ts`
- Create: `mfg/src/main/webapp/app/modules/calendar/calendar-utils.ts`
- Create: `mfg/src/main/webapp/app/modules/calendar/store/calendar-slice.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/api/types.ts`
- Modify: `mfg/src/main/webapp/app/modules/browse/api/browse-api.ts`
- Test: `mfg/src/main/webapp/app/modules/calendar/calendar-core.spec.ts`
- Test: `mfg/src/main/webapp/app/modules/calendar/store/calendar-slice.spec.ts`

**Interfaces:**

- Consumes: `axios`, `ensureAnonymousIdentity`/`mergeAnonymous` from `app/modules/plan/api/plan-api`, `CITY_CENTRES`/`CityKey` from `app/modules/browse/location`, `OfferConfidence` enum type (`HIGH|MEDIUM|LOW`), `OfferCategory`/`OfferChannel` from `browse/api/types`.
- Produces:
  - In `browse/api/types.ts`: `TimingAnswer = 'BUY_NOW'|'WAIT_UNTIL'|'UNKNOWN'`, `TimingReasonCode = 'SALE_SEASON_ACTIVE'|'SALE_SEASON_UPCOMING'|'OFFER_WINDOW_CURRENT'|'OFFER_WINDOW_NEXT'|'NO_SIGNAL'`, `TimingAnswerView { offerId; answer; waitUntil?; reasonCode; seasonKey?; seasonNameEn?; seasonNameAr?; confidence; evaluatedOn }`.
  - In `browse-api.ts`: `fetchOfferTiming(offerId: number): Promise<TimingAnswerView>` GET `/services/mfg/api/public/offers/${offerId}/timing`.
  - In `calendar/api/types.ts`: `CalendarSeasonView { id; key; nameEn; nameAr; startDate; endDate; region; confidence?; sourceUrl?; lastVerifiedAt? }`, `CalendarOccurrenceView { date; startTime?; endTime? }`, `CalendarOfferView` (offer card fields from backend `CalendarOfferView` + `occurrences: CalendarOccurrenceView[]` + `timing: TimingAnswerView`), `OccasionView { id; title; date; city?; budgetAmount? }`, `OccasionRequest { title; date; city?; budgetAmount? }`, `CalendarMonthView { month; seasons; offers; occasions }`.
  - `calendar-api.ts`: `fetchCalendar(month, lat, lon, radiusMetres)`, `createOccasion(request)`, `updateOccasion(id, request)`, `deleteOccasion(id)` using `/services/mfg/api/me/calendar?month=&lat=&lon=&radius=` and `/services/mfg/api/me/occasions[/{id}]`.
  - `calendar-utils.ts`: `CALENDAR_DEFAULT_RADIUS_KM = 50`, `CALENDAR_MIN_RADIUS_KM = 1`, `CALENDAR_MAX_RADIUS_KM = 50`, `CalendarDay { date: string; dayOfMonth: number; inMonth: boolean }`, `formatMonthKey(date: Dayjs): string`, `buildMonthGrid(month: string): CalendarDay[][]` (6 rows × 7 days, Sunday-first, days outside the month marked `inMonth: false`), `monthIsoRange(month: string): { from: string; to: string }`.
  - `calendar-slice.ts`: state `{ month, city, radiusKm, data, loading, error, savingOccasion, occasionError }`, reducers `setMonth`, `setCity`, `setRadiusKm`, thunks `loadCalendar()`, `saveOccasion({ id?, request })`, `removeOccasion(id)`, selectors `selectCalendar`, `selectCalendarData`, `selectCalendarLoading`, `selectCalendarError`.

- [ ] **Step 1: Write the failing Vitest specs**

`calendar-core.spec.ts`:

```ts
- fetchCalendar('2027-02', 24.7136, 46.6753, 50000) calls GET '/services/mfg/api/me/calendar' with params { month: '2027-02', lat: 24.7136, lon: 46.6753, radius: 50000 }
- createOccasion/updateOccasion/deleteOccasion call POST/PUT/DELETE '/services/mfg/api/me/occasions[/{id}]'
- buildMonthGrid('2027-02') returns 6 Sunday-first weeks; first week starts 2027-01-31 (inMonth false); 2027-02-01..2027-02-28 are inMonth true; 2027-03-01.. are false
- formatMonthKey(dayjs('2027-02-15')) === '2027-02'
- fetchOfferTiming(7) calls GET '/services/mfg/api/public/offers/7/timing'
```

`calendar-slice.spec.ts`: anonymous `loadCalendar` calls `ensureAnonymousIdentity` then `fetchCalendar` with default month/city/radius and stores data; authenticated calls `mergeAnonymous` then `fetchCalendar`; `saveOccasion` without id calls `createOccasion`, with id calls `updateOccasion`, then reloads; `removeOccasion` calls `deleteOccasion` then reloads; rejected fetch sets `error` and clears `loading`.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL — modules missing.

- [ ] **Step 3: Implement types, API, helpers and slice**

Follow `plan-api.ts`/`plan-slice.ts` patterns (`axios`, `API_BASE`, `rejectWithValue`; reuse `ANON_ID_STORAGE_KEY`/`ensureAnonymousIdentity` from plan-api). The default state month is the current month in `Asia/Riyadh` (format via dayjs), default city `RIYADH`, default radius `CALENDAR_DEFAULT_RADIUS_KM`. `loadCalendar` derives `lat`/`lon` from `CITY_CENTRES[city]` and sends `radius: radiusKm * 1000`. On `setMonth`/`setCity`/`setRadiusKm` reducers update state; CalendarPage dispatches `loadCalendar` on change (component effect or action listener in tests).

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace mfg`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/calendar/api mfg/src/main/webapp/app/modules/calendar/calendar-utils.ts mfg/src/main/webapp/app/modules/calendar/store/calendar-slice.ts mfg/src/main/webapp/app/modules/browse/api/types.ts mfg/src/main/webapp/app/modules/browse/api/browse-api.ts mfg/src/main/webapp/app/modules/calendar/calendar-core.spec.ts mfg/src/main/webapp/app/modules/calendar/store/calendar-slice.spec.ts
git commit -m "feat(mfg): add calendar frontend api and state"
```

---

### Task 8: Calendar page, timing badge, i18n and home/landing entry

**Files:**

- Create: `mfg/src/main/webapp/app/modules/calendar/calendar.tsx` (expose entry)
- Create: `mfg/src/main/webapp/app/modules/calendar/components/CalendarPage.tsx`
- Create: `mfg/src/main/webapp/app/modules/calendar/components/CalendarMonthGrid.tsx`
- Create: `mfg/src/main/webapp/app/modules/calendar/components/OccasionForm.tsx`
- Create: `mfg/src/main/webapp/app/modules/calendar/components/TimingBadge.tsx`
- Create: `mfg/src/main/webapp/app/modules/calendar/calendar.scss`
- Modify: `mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx`
- Modify: `mfg/src/main/webapp/app/modules/home/components/UserHome.tsx`
- Modify: `mfg/src/main/webapp/app/landing/menu-links.tsx`
- Modify: `mfg/src/main/webapp/app/landing/menu-links.spec.tsx`
- Create: `mfg/src/main/webapp/i18n/en/mfgCalendar.json`
- Create: `mfg/src/main/webapp/i18n/ar-ly/mfgCalendar.json`
- Modify: `mfg/src/main/webapp/i18n/en/home.json`, `mfg/src/main/webapp/i18n/ar-ly/home.json`, `mfg/src/main/webapp/i18n/en/landing.json`, `mfg/src/main/webapp/i18n/ar-ly/landing.json`
- Test: `mfg/src/main/webapp/app/modules/calendar/components/CalendarPage.spec.tsx`
- Test: `mfg/src/main/webapp/app/modules/calendar/components/TimingBadge.spec.tsx`
- Test: `mfg/src/main/webapp/app/modules/calendar/calendar-i18n.spec.ts`
- Test: `mfg/src/main/webapp/app/modules/browse/components/OfferDetailTiming.spec.tsx`

**Interfaces:**

- Consumes: calendar slice/API/helpers from Task 7, `fetchOfferTiming`, `LocationPicker` (`{ city, onSelectCity, onUseMyLocation }`), `CITY_REGISTRY`, `dayjs` with existing `ar-ly`/`en` locales, `translate`/`Translate` from `react-jhipster`, `theme` CSS variables/`data-bs-theme`, `useAppDispatch`/`useAppSelector`, `useStore`/`injectReducer` in expose entry.
- Produces:
  - Expose entry `calendar.tsx` mirrors `modules/plan/plan.tsx`: `await registerTranslations()`, named export `CalendarPage`, default component injects `calendar` reducer (`store.injectReducer('calendar', calendarReducer)`) and renders `Routes` with index and wildcard routes.
  - `TimingBadge` props `{ timing: TimingAnswerView; className?: string }`; renders `data-cy="timing-badge"`, the localized answer line (`BUY_NOW`, `WAIT_UNTIL {{date}}`, `UNKNOWN`), localized reason (with localized season name chosen by current locale, dates), and confidence; used in `OfferDetail` (data-cy `offer-timing`, fetched component-locally via `fetchOfferTiming(id)`) and in calendar offer rows.
  - `CalendarPage` renders `data-testid="calendar-page"`, header, previous/next/today month buttons (`data-cy="calendar-prev"`, `calendar-next`, `calendar-today`), localized month title, city `LocationPicker` and radius slider (`data-cy="calendar-radius"`, 1–50 km, default 50), loading (`calendar-loading`), error + retry (`calendar-error`, `calendar-retry`), month grid (`calendar-grid`, day cells `calendar-day-YYYY-MM-DD` with season/offer/occasion entries), occasions add (`occasion-add`), edit/delete (`occasion-edit-{id}`, `occasion-delete-{id}`), `OccasionForm` (`occasion-form`, `occasion-title-input`, `occasion-date-input`, `occasion-city-select`, `occasion-budget-input`, `occasion-save`, `occasion-cancel`) with validation and delete confirmation.
  - `UserHome` calendar link/tile (`data-cy="spine-calendar-link"` to `calendar`); `landingMenuLinks` includes `{ id: 'calendar', labelKey: 'mfgLanding.menu.calendar', to: '/mfg/calendar' }` before plan; i18n keys in `home.json`/`landing.json` both locales.
  - `mfgCalendar` bundle keys (both `en` and `ar-ly`, identical structure): `title`, `loading`, `error`, `retry`, `previousMonth`, `nextMonth`, `today`, `weekdays.{sun,mon,tue,wed,thu,fri,sat}`, `filters.{cityLabel,radiusLabel,radiusKm}`, `seasons.{title,source,verified,unsourced,empty}`, `offers.{title,recurring,empty}`, `occasions.{title,add,edit,delete,confirmDelete,empty,date,city,budget}`, `occasions.form.{title,date,city,budget,save,cancel,titleRequired,titleTooLong,budgetInvalid}`, `timing.{answer.{buyNow,waitUntil,unknown},reason.{SALE_SEASON_ACTIVE,SALE_SEASON_UPCOMING,OFFER_WINDOW_CURRENT,OFFER_WINDOW_NEXT,NO_SIGNAL},confidence.{HIGH,MEDIUM,LOW}}`.

- [ ] **Step 1: Write the failing Vitest specs**

- `TimingBadge.spec.tsx`: renders buy-now/unknown/wait-until variants with interpolated date, localized season name in `en` and `ar-ly`, reason text, confidence label; `data-cy="timing-badge"`.
- `OfferDetailTiming.spec.tsx`: mock `fetchOfferTiming` resolving `WAIT_UNTIL`; render `OfferDetail` with a loaded offer and assert `offer-timing` badge content; mock rejection hides badge without breaking detail.
- `CalendarPage.spec.tsx`: redux store with `calendar`, `authentication`, `locale` reducers (like `PlanPage.spec.tsx`); mock API calls; assert season/offer occurrence/occasion entries render, month nav dispatches load with new month, city/radius change reloads with 50 km default, add/edit/delete occasion calls API and reloads, error/retry works, `ar-ly` locale renders Arabic labels and no hardcoded English keys.
- `calendar-i18n.spec.ts`: assert `mfgCalendar` key sets are identical in `en` and `ar-ly`; `home.json`/`landing.json` calendar keys exist in both locales; no empty translations.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npm run webapp:test --workspace mfg`
Expected: FAIL — components/keys missing.

- [ ] **Step 3: Implement the UI, timing badge, i18n and entry links**

- Build the month page with: month title (dayjs locale-aware), accessible 7-column grid (Sunday-first) with entries grouped by date; season pills (localized name, source link when `sourceUrl` present, verified date), offer occurrences (localized title, recurring marker when applicable, timing badge), occasions (title, city, budget, edit/delete); mobile/narrow layout collapses to a date-ordered agenda via CSS; RTL via `dir`/logical properties; keyboard-focusable buttons/forms; `aria-label`s on month nav and form inputs; theme tokens via `data-bs-theme`.
- `CalendarPage` uses slice thunks: on mount and on month/city/radius change loads calendar for the selected month/city/radius; `OccasionForm` validates non-blank title ≤160 chars, valid ISO date, optional budget ≥0 and maps backend 400/404 to `occasionError`; delete asks for confirmation (`window.confirm` with translated prompt) then calls `removeOccasion`.
- `OfferDetail` fetches timing on offer id change with local loading state; renders `TimingBadge` when resolved; ignores aborted/stale responses.
- `UserHome` adds calendar spine link/tile with `home.user.calendar.*` keys; `landing/menu-links.tsx` adds calendar entry and `menu-links.spec.tsx` asserts it.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace mfg`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/webapp/app/modules/calendar mfg/src/main/webapp/app/modules/browse/components/OfferDetail.tsx mfg/src/main/webapp/app/modules/home/components/UserHome.tsx mfg/src/main/webapp/app/landing/menu-links.tsx mfg/src/main/webapp/app/landing/menu-links.spec.tsx mfg/src/main/webapp/i18n/en/mfgCalendar.json mfg/src/main/webapp/i18n/ar-ly/mfgCalendar.json mfg/src/main/webapp/i18n/en/home.json mfg/src/main/webapp/i18n/ar-ly/home.json mfg/src/main/webapp/i18n/en/landing.json mfg/src/main/webapp/i18n/ar-ly/landing.json mfg/src/main/webapp/app/modules/calendar/components/CalendarPage.spec.tsx mfg/src/main/webapp/app/modules/calendar/components/TimingBadge.spec.tsx mfg/src/main/webapp/app/modules/calendar/calendar-i18n.spec.ts mfg/src/main/webapp/app/modules/browse/components/OfferDetailTiming.spec.tsx
git commit -m "feat(mfg): add calendar month view, timing badge and i18n"
```

---

### Task 9: Module-federation wiring for `/mfg/calendar`

**Files:**

- Modify: `mfg/module-federation.config.ts`
- Modify: `mfg/src/main/webapp/app/routes.tsx`
- Modify: `gateway/src/main/webapp/app/routes.tsx`
- Modify: `gateway/src/main/webapp/app/typings.d.ts`
- Modify: `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts`
- Test: modify `gateway/src/test/java/com/okta/developer/gateway/security/MfgPublicBrowseSecurityIT.java` (cover timing GET + `/api/me/calendar` anonymous pass-through)

**Interfaces:**

- Consumes: existing gateway remote registration/lazy `loadRemote` pattern (`MfgRoutes`, `MfgBrowse`, `MfgPlan`), `mfg/module-federation.config.ts` exposes list, `mfg/src/main/webapp/app/routes.tsx`, `gateway` microfrontend wiring contract.
- Produces:
  - MFG expose `'./calendar': './app/modules/calendar/calendar'` before `// jhipster-needle-expose`.
  - MFG standalone route `<Route path="calendar/*" element={<CalendarPage />} />` importing `CalendarPage from 'app/modules/calendar/calendar'`.
  - Gateway lazy `MfgCalendar = lazy(() => loadRemote('mfg/calendar'))`, route `<Route path="mfg/calendar/*" element={<MfgCalendar />} />` unguarded and strictly before `path="mfg/*"`; `declare module 'mfg/calendar'` in `typings.d.ts`.
  - Wiring spec asserts the new expose, `loadRemote('mfg/calendar')`, route path and ordering before `mfg/*`.
  - Gateway security IT asserts anonymous GET `/services/mfg/api/public/offers/1/timing` and `/services/mfg/api/me/calendar` reach routing (404, not 401); generated entity route remains 401.

- [ ] **Step 1: Write the failing wiring assertions**

Add to `gateway/src/test/javascript/app/microfrontend-wiring.spec.ts` expectations analogous to `./browse`/`./plan`:

```ts
expect(mfgFederationConfig).toContain("'./calendar': './app/modules/calendar/calendar'");
expect(gatewayRoutes).toContain("loadRemote('mfg/calendar')");
expect(gatewayRoutes).toMatch(/path="mfg\/calendar\/\*"[\s\S]*path="mfg\/\*"/);
expect(gatewayTypings).toContain("declare module 'mfg/calendar'");
```

Add gateway security IT tests for anonymous GET `/services/mfg/api/public/offers/1/timing` → 404 and `/services/mfg/api/me/calendar` → 404.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `npm run webapp:test --workspace gateway`
Run from `gateway/` (Docker needed): `./gradlew.bat integrationTest --tests "*MfgPublicBrowseSecurityIT*"`
Expected: FAIL — wiring assertions missing / route not allowed as expected.

- [ ] **Step 3: Implement the wiring**

Update the five files exactly as above; keep shared mappings untouched and relative to Vite root; keep the route before `mfg/*` (gateway `AGENTS.md` rule). No gateway `SecurityConfiguration` change is expected because `/services/mfg/api/public/**` and `/services/mfg/api/me/**` are already permitted.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace gateway`
Run from `gateway/`: `./gradlew.bat integrationTest --tests "*MfgPublicBrowseSecurityIT*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mfg/module-federation.config.ts mfg/src/main/webapp/app/routes.tsx gateway/src/main/webapp/app/routes.tsx gateway/src/main/webapp/app/typings.d.ts gateway/src/test/javascript/app/microfrontend-wiring.spec.ts gateway/src/test/java/com/okta/developer/gateway/security/MfgPublicBrowseSecurityIT.java
git commit -m "feat(mfg): wire calendar microfrontend route through gateway"
```

---

### Task 10: Cypress calendar flow and final targeted verification

**Files:**

- Create: `mfg/src/test/javascript/cypress/e2e/calendar.cy.ts`

**Interfaces:**

- Consumes: existing Cypress helpers/spec patterns (`plan.cy.ts`, `browse.cy.ts`), standalone vs gateway paths (`/calendar` vs `/mfg/calendar`), anonymous identity issuance via `POST /services/mfg/api/identity/anonymous`, API endpoints from Tasks 3–6.
- Produces: e2e coverage of month view, month navigation, city/radius filter, occasion create/edit/delete, and offer-detail timing badge.

- [ ] **Step 1: Write the Cypress spec**

Use intercepted fixtures for `/services/mfg/api/identity/anonymous`, `/services/mfg/api/me/calendar*`, `/services/mfg/api/me/occasions*` (POST/PUT/DELETE) and `/services/mfg/api/public/offers/*/timing`; visit `calendarPath` (`/calendar` standalone, `/mfg/calendar` via gateway); assert grid shows season, offer occurrence and occasion entries; navigate next/previous month and assert refetch with the new `month`; change radius to verify `radius=50000` default and updated value; create an occasion (POST payload matches form), edit it (PUT), delete it (DELETE) and assert the UI refreshes; visit an offer detail path, assert `[data-cy="offer-timing"]` shows wait-until text; assert Arabic locale path renders Arabic calendar labels (`dir="rtl"`).

- [ ] **Step 2: Run the e2e spec when the stack is available**

Run: `npm run e2e:headless --workspace mfg -- --spec "src/test/javascript/cypress/e2e/calendar.cy.ts"` (stack ready via the repo e2e flow). Expected: PASS. If the local stack is running, report result; otherwise record that e2e was not run locally and leave it to the environment.

- [ ] **Step 3: Run final targeted verification and self-review**

Run targeted checks for changed code once:

- `./gradlew.bat test --tests "*TimingRulesTest*" --tests "*CalendarOccurrencesTest*" --tests "*SaleSeasonSeedContractTest*" --tests "*SeedDriftGuardTest*"` from `mfg/`
- `./gradlew.bat integrationTest --tests "*SaleSeasonImportServiceIT*" --tests "*AdminSaleSeasonImportResourceIT*" --tests "*OfferTimingResourceIT*" --tests "*MeOccasionResourceIT*" --tests "*MeCalendarResourceIT*" --tests "*PublicCatalogueResourceIT*"` from `mfg/` (Docker required)
- `npm run webapp:test --workspace mfg` and `npm run webapp:test --workspace gateway`
- `npx prettier --check` on changed files; `git diff --check`
  Expected: all PASS with no formatting/diff errors. Record actual results in the PR verification section; do not claim unrun suites.

- [ ] **Step 4: Commit**

```bash
git add mfg/src/test/javascript/cypress/e2e/calendar.cy.ts
git commit -m "test(mfg): cover calendar month view and occasions e2e"
```

---

## Out of scope / deferred

- Observed price history collection and the ≥90-day observed-price timing rung (returns `UNKNOWN`/dormant; never synthetic).
- Watchlist/price tracking/alerts, share card, map view changes (3a.6), Plan 5 PWA/offline/metering/polish, notifications/push.
- Enforcing `OfferWindow` weekday/time windows as eligibility (stays informational per Plan 3a.5).
- Curating new recurring weekday/time `offers.csv` windows (no invented seed data; engine support exists and is fixture-tested).
- Updating `docs/superpowers/archive/mfg-timeline.md` (archived; do not edit).
- Entity generation/regeneration or JDL changes; new schedulers; new gateway security rules (verified unnecessary by tests).

## Self-review notes

- Spec coverage: D4-1/D4-2 → Tasks 4, 8; D4-3 → Tasks 1–3; D4-4 → Tasks 6, 8; D4-5 → Tasks 2, 5; D4-6 → Task 6; D4-7 → Tasks 7–9; verification/e2e → Task 10.
- Review Focus lines each map to named tests in Tasks 4, 5, 6, 8.
- Types/signatures are consistent across Tasks 2–8 (`TimingAnswerView`, `CalendarMonthView`, `OccasionRequest`/`OccasionView`, `CalendarQuery`, `CalendarOfferView`).
- Owner gates: ADR-0004/ADR-0005 stay `Proposed`; migration apply to a running DB remains owner-gated; issue lifecycle updates are owner-present only.
