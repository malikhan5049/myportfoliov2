# MFG Offer Pipeline Implementation Plan (Plan 2 of 5)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship the `mfg` offer pipeline end to end — a CSV importer with upsert and withdrawal, the merchant/branch registry that makes merchant-wide offers placeable, a PostGIS nearby search that resolves offers through merchant branches, online-offer grouping and eligibility filtering — proven by importing the real 56-row seed dataset.

**Architecture:** One `SourceAdapter` interface feeding one `OfferImportService`; two triggers (an admin-only endpoint and a Gradle-callable runner) share that service. Reference data (merchants, branches, card products, programmes) is imported before offers so an offer can point at a branch. Search is a single hand-written SQL query in a new repository class: bounding-box prefilter on `branch`, `ST_DWithin` for the exact radius, then offer resolution where a branch-specific offer matches only its own branch and a merchant-wide offer matches any of that merchant's branches inside the radius. No generated file is edited.

**Tech Stack:** Java 21 / Spring Boot 4.1 WebFlux, Spring Data R2DBC + `DatabaseClient`, PostgreSQL 18 + PostGIS 3.6 (`postgis/postgis:18-3.6`), Liquibase, `org.apache.commons:commons-csv`, JUnit 5 + Testcontainers, Gradle wrapper.

**Spec:** `docs/superpowers/specs/2026-12-12-mfg-design.md` (Plan 2 row; D7, D16, G7), plus `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` and the dataset in `docs/superpowers/specs/2026-12-13-mfg-seed/`.

## Post-implementation amendments (2026-12-15)

- Task 1's decision-recording edits already landed in the design doc and seed contract; do not re-run Task 1.
- D2-5/D2-6 are folded into the seed contract; design adds D22 (scoped card eligibility: issuer/network/type + exact product), the seed contract adds `dataset_tier` (CORE/BACKGROUND), the Riyadh + Khobar demo core, and the explicit `MISSING_CITY` rejection rule for coordinate rows without city.
- D2-4's 29-branch/12-of-55 counts are a historical snapshot of the 56-row dataset, not demo-core requirements; demo focus is now Riyadh + Khobar, and the current registry has 0 Khobar branches, so Khobar branch curation is still required.
- D7 "nothing deleted" is clarified: no hard-delete of Offer/Merchant/Branch; OfferWindow/EligibilityRule children are atomically replaced per offer during upsert.
- The functional PostGIS `ST_DWithin` Testcontainers test is owned by Plan 3a.

## Settled decisions

The owner approved these four on 2026-12-14. Task 1 writes them into the design doc; every later task implements them.

- **D2-1 — the upsert key is `(source_tier, offer_key)`.** This supersedes D7's `(sourceTier, externalId)`. `Offer.offerKey` is `varchar(255) NOT NULL` while `externalId` is nullable and absent from all 56 seed rows; the seed contract already says `offer_key` is "stable within `source_tier`. Required, unique" and that the importer rejects duplicate `(source_tier, offer_key)`. `external_id` stays reserved for future affiliate feeds.
- **D2-2 — Plan 2 imports the real 56-row dataset**, not a toy fixture, proving the pipeline end to end.
- **D2-3 — the nearby search ships as authenticated `GET /api/offers/nearby`.** The public read surface, rate limiting and UI belong to Plan 3. No `SecurityConfiguration` change is needed: `/api/**` already requires authentication.
- **D2-4 — branch coverage is accepted as-is (29 branches)**, measured and documented, not fixed in this plan. The search test asserts a real number of how many of the 55 accepted offers resolve within 10 km of central Riyadh (24.7136, 46.6753) rather than claiming "works".

One further decision is forced by D2-2 and recorded here as **D2-5 (derived)**. The seed contract's validation bullet says "Reject `eligibility_kind=CARD` with no `card_keys`", but **all 41 CARD rows in the real dataset have an empty `card_keys`** — the bank pages state the eligible cards as free text ("Riyad Bank Mada, prepaid or credit cards") and name no product from `card-products.csv`. Rejecting them would import 14 rows and destroy D2-2. Resolution: a CARD row with empty `card_keys` is **accepted with the `CARD_WITHOUT_CARD_KEYS` warning** and becomes an `EligibilityRule` with `kind = CARD`, `cardProduct = null`, carrying `eligibility_text_en/ar`. A row whose `card_keys` names a key absent from `card-products.csv` is still rejected — the contract's rule is enforced against dangling references, which is what it is protecting.

A second decision is forced by the same dataset and recorded as **D2-6 (derived)**. The seed contract requires Arabic on all demo rows, but the bank pages publish English only: `offers.csv` populates 0 of 280 Arabic cells and `branches.csv` 0 of 58, and the dataset's own note says why — "Arabic copy not published on the fetched English page." Rejecting those rows would leave nothing to import; filling them would fabricate content. Resolution: **the importer accepts a row with empty Arabic, records one `MISSING_ARABIC` warning for it, and leaves the column null — it does not reject the row and must not invent a translation.** The UI chrome is translated, so Arabic mode renders translated navigation around English merchant copy: a visible, recorded gap, and a **gate for Plan 3** — no consumer screen may claim to be fully bilingual until Arabic offer copy is curated. Task 1 amends the seed contract's Arabic line and records this next to D2-5.

Measured facts from the real dataset every task asserts against (derived this session by an RFC 4180 parse of the CSVs; do not re-derive):

- `offers.csv` 56 rows, `branches.csv` 29 rows across 11 merchants (Riyadh 17, Jeddah 6, Dammam 6), `card-products.csv` 12 rows, `membership-programmes.csv` 2 rows, `sale-seasons.csv` 7 rows.
- `offers.csv`: 49 distinct merchant slugs, 38 of which have no row in `branches.csv`; channels BOTH 35, IN_STORE 15, ONLINE 6; all 56 `source_tier = SEED`; eligibility CARD 41 (all 41 with an empty `card_keys`, D2-5) / PROGRAMME 15 (every one with a known `programme_key`); 15 rows carry their own coordinates, 14 of those also carry a city; 41 rows carry at least one window field; every row has `source_url`, `last_verified_at`, `title_en`, a unique `offer_key`, `currency` absent, `price_sar`/`original_price_sar` empty.
- No second row fails validation: no duplicate `offer_key`, no malformed date, time or day list, no invalid enum value, no half-filled coordinate pair, and no `PROGRAMME` row without a programme key. The importer therefore writes 55 of the 56 rows and rejects exactly one.
- The dataset carries almost no Arabic: `offers.csv` populates 0 of its 280 Arabic cells (`title_ar`, `summary_ar`, `merchant_name_ar`, `address_ar`, `eligibility_text_ar`) and contains no Arabic character at all, `branches.csv` 0 of 58 (`merchant_name_ar`, `address_ar`), `card-products.csv` 0 of 12 (`name_ar`). Only `membership-programmes.csv` (2 of 2) and `sale-seasons.csv` (7 of 7) carry Arabic. The dataset's own note gives the reason — "Arabic copy not published on the fetched English page" — and D2-6 follows from it.
- Exactly one row, `entertainer-ksa-princes-coffee-1`, carries coordinates with an empty `city` (21.227739, 40.421364, about 748 km from central Riyadh, so it belongs to no v1 city). `branch.city` is `NOT NULL`, so it is rejected — the only rejection in the run.
- Every one of the 14 valid coordinate rows matches an existing `branches.csv` branch of the same merchant within 50 m, so the branch count stays 29 after both imports.
- Within 10 km of 24.7136, 46.6753: 15 branches across 9 merchants, and **12 of the 55 accepted offers resolve** — 10 branch-specific by their own coordinates (nearest: `entertainer-ksa-tgi-fridays-1` at 1457 m) plus 2 merchant-wide (`seed-costa-coffee-20-off`, `seed-stc-sulalat-coffee-sulalat-coffee`). The 6 ONLINE-only offers form the second group; the remaining 37 offers are out of radius or belong to merchants with no branch in it.
- The trap that separates the correct resolution rule from a wrong one: of the 15 offers carrying their own coordinates only 10 fall inside 10 km. Three Tim Hortons rows sit at 13.5 km and two more are far away, so none of those three may appear in a 10 km result even though their merchant has an in-range branch — a branch-specific offer matches only its own branch, a merchant-wide offer matches any branch of its merchant.
- `ImportReport` after a full import: 41 `CARD_WITHOUT_CARD_KEYS` + 55 `MISSING_ARABIC` = 96 warnings, 1 rejection, 55 offers written.

## Global Constraints

- **No offer is servable without `sourceUrl` and `lastVerifiedAt`.** Both are `NOT NULL` in the schema and rejected by the adapter before they reach the database.
- **Nothing is deleted.** A row missing from a new run becomes `status = WITHDRAWN`. `EXPIRED` is never written to `offer.status`; it is computed from `offer_window.valid_to` at read time and such offers are excluded from results.
- **Upsert key is `(source_tier, offer_key)`** (D2-1). A unique index enforces it; re-running a file updates rows and creates none.
- **Never hand-edit generated files.** No edits to `*Resource.java`, `*RepositoryInternalImpl.java`, `*Repository.java`, any file in `domain/`, or any generated Liquibase changelog. New behavior goes in new files or at a `jhipster-needle-*` position.
- **Never re-apply `mfg/mfg.jdl` and never regenerate the app.** No new entity is needed for this plan; if a task seems to need one, stop and report instead of adding it.
- **Schema changes only in `src/main/resources/config/liquibase/changelog/`**, date-prefixed `yyyyMMddHHmmss_description.xml`, registered in `master.xml`. No raw SQL inside Java except in the new repositories, and none outside changelogs for DDL.
- **Gradle wrapper only:** `.\gradlew.bat`, run from `mfg/`. `.\gradlew.bat test` runs unit tests and excludes `*IT`; `.\gradlew.bat integrationTest` runs the IT suites. Docker must be running for `integrationTest`.
- **PostGIS image is `postgis/postgis:18-3.6`**, declared `asCompatibleSubstituteFor("postgres")` in `DatabaseTestcontainer`. Do not change it.
- **Imports are never scheduled.** The only triggers are the admin endpoint and the property-gated runner.
- **No card secrets, ever.** Card product name, network and tier only.
- Commit on the branch `feat/mfg-offer-pipeline`; one commit per task, conventional commits, paths written repo-relative.

## Review Focus

Five failure modes this plan implies; each line is pinned to a test in the task named.

1. **An offer withdrawn because a different source tier was imported.** Importing SEED rows must leave every AFFILIATE row untouched, and vice versa — a run only withdraws rows of the tiers it actually contained. Pinned by `WithdrawalScopeIT` (Task 7).
2. **A merchant with no branches silently vanishing from results.** A merchant-wide offer is only placeable through a branch; when its merchant has one in radius it must appear, and when it has none it must be absent _by rule_, not by accident. Pinned by the merchant-wide assertions in `BranchSpatialRepositoryIT` (Task 8).
3. **A GiST index that exists but is never used because the expression differs.** The index expression, the prefilter operator and the query must be the same parsed expression, or the planner ignores the index. Pinned by `SchemaIndexIT` (Task 2), which asserts the stored `indexdef` and reads the plan with sequential scans disabled.
4. **A quoted comma, a pipe list or an empty Arabic cell shifting a column.** Offer text contains commas inside quotes, `card_keys` and `days_of_week` are pipe lists, and every Arabic column in `offers.csv` is empty on every row (D2-6); none may shift a column, and an empty Arabic cell must land as null rather than `""` or a copy of the English. Pinned by `CsvTableTest` (Task 3), `CsvOfferSourceAdapterTest` (Task 4) and the empty-Arabic case in `OfferImportServiceIT` (Task 6).
5. **A re-run creating duplicate offers instead of upserting.** Running the same file twice must update 55 rows and create 0. Pinned by the second-run assertions in `OfferImportServiceIT` (Task 6).

---

## File Structure

Reference data and import (all new, package `com.okta.developer.mfg.service.importer`):

- `csv/CsvTable.java` — RFC 4180 reader: headers, rows, 1-based row numbers, UTF-8, BOM strip. No domain knowledge.
- `csv/CsvRow.java` — one row's cells by column name; `get` returns `""` when the column is absent or the cell is empty.
- `OfferDraft.java` — record mirroring the 38 `offers.csv` columns, typed.
- `SourceRow.java` — sealed interface with `Valid(rowNumber, draft)` and `Rejected(rowNumber, offerKey, reasons)`.
- `SourceAdapter.java` — `Flux<SourceRow> fetch()`, re-subscribable.
- `csv/CsvOfferSourceAdapter.java` — reads one `offers.csv` path into `SourceRow`s; every rejection reason is decided here.
- `MerchantFacts.java`, `BranchFacts.java` — upsert inputs shared by the branch importer and the offer importer.
- `BranchRegistryService.java` — resolve-or-insert for merchant, branch, card product, membership programme.
- `BranchRegistryImportService.java` — reads `branches.csv`, `card-products.csv`, `membership-programmes.csv` from a directory.
- `OfferImportService.java` — upsert, child-row replacement, withdrawal, report.
- `ImportReport.java`, `RowRejection.java`, `WarningCode.java` — report types.
- `SeedPaths.java` — the shipped seed directory constant used by tests.
- `OfferImportRunner.java` — `ApplicationRunner` gated by `mfg.import.dir` (Task 11).

Search (new, packages `com.okta.developer.mfg.service.search` and `.repository`):

- `service/search/GeoBox.java` — latitude/longitude prefilter box, longitude delta divided by `cos(latitude)`.
- `service/search/NearbyQuery.java` — centre, radius, eligibility filters, limit.
- `service/search/OfferSummary.java` — one result row; branch and distance are null for online entries.
- `service/search/NearbySearchResponse.java` — `nearby` and `online` lists plus the centre and radius echoed.
- `service/search/OfferSearchService.java` — runs both queries and assembles the response.
- `repository/BranchSpatialRepository.java` — the bounding-box + `ST_DWithin` + offer-resolution SQL and the online SQL.
- `repository/ReferenceDataRepository.java` — select-only lookups by natural key for the importer.

HTTP (new, `com.okta.developer.mfg.web.rest`):

- `OfferNearbyResource.java` — `GET /api/offers/nearby`.
- `AdminOfferImportResource.java` — `POST /api/admin/offers/import`, multipart.

Schema (new changelogs, registered in `master.xml`):

- `20261214090000_added_offer_source_key_unique.xml` — unique index on `offer(source_tier, offer_key)`.
- `20261214090100_added_branch_location_gist.xml` — functional GiST index on `branch`.
- `20261214090200_added_offer_search_indexes.xml` — FK/lookup indexes for the search and expiry predicates.

Shipped data and docs:

- `mfg/src/main/resources/seed/` — byte-identical copy of the five curated CSVs.
- `mfg/build.gradle` — the commons-csv dependency.
- `mfg/AGENTS.md` — the import convention (Task 11).
- `docs/superpowers/specs/2026-12-12-mfg-design.md`, `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` — decisions (Task 1).

---

### Task 1: Record the decisions and supersede D7 [Done — retained for history; do not re-run]

**Files:**

- Modify: `docs/superpowers/specs/2026-12-12-mfg-design.md` (the "Dedupe and withdrawal" paragraph in D7)
- Modify: `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` (the "Why a contract at all" paragraph, the validation bullet, and the Arabic line)

**Interfaces:**

- Consumes: nothing.
- Produces: the "Plan 2 decisions (2026-12-14)" section later tasks cite; no code.

- [ ] **Step 1: Replace the D7 dedupe paragraph**

In `docs/superpowers/specs/2026-12-12-mfg-design.md`, replace the paragraph that begins `**Dedupe and withdrawal.**` with exactly:

```markdown
**Dedupe and withdrawal.** `Offer.offerKey` is the stable key within a source tier, and a unique constraint on `(source_tier, offer_key)` makes re-ingestion an upsert. `externalId` is reserved for future affiliate feeds and is not the key. `sourceUrl` alone is not a key - merchant URLs change, and one page can carry many offers. Nothing is deleted: an offer missing from a new run becomes `status = WITHDRAWN`, and a passed `validTo` renders as `EXPIRED`. `SavingsEvent` rows keep pointing at the offer they resolved on, which is why withdrawal cannot mean deletion.
```

- [ ] **Step 2: Append the Plan 2 decisions section**

Insert immediately after that paragraph, as its own section, exactly:

```markdown
## Plan 2 decisions (2026-12-14)

Plan 2 implements the offer pipeline. Four decisions were approved on 2026-12-14 and supersede or fix earlier text.

- **D2-1 - the upsert key is `(source_tier, offer_key)`.** This supersedes the `(sourceTier, externalId)` key stated above. `Offer.offerKey` is `varchar(255) NOT NULL` while `externalId` is nullable and absent from all 56 seed rows, and the seed contract already fixes `offer_key` as "stable within `source_tier`. Required, unique". `external_id` stays reserved for future affiliate feeds.
- **D2-2 - Plan 2 imports the real 56-row dataset**, not a toy fixture, proving the pipeline end to end.
- **D2-3 - the nearby search ships as authenticated `GET /api/offers/nearby`.** The public read surface, rate limiting and UI belong to Plan 3. No `SecurityConfiguration` change is needed: `/api/**` already requires authentication.
- **D2-4 - branch coverage is accepted as-is (29 branches)**, measured and documented rather than fixed in this plan. Twelve of the 55 accepted offers resolve within 10 km of central Riyadh (24.7136, 46.6753) - 10 branch-specific plus 2 merchant-wide; the test asserts that number and the comment says it tracks the registry, not the code.
- **D2-5 (derived from D2-2) - a `CARD` row with an empty `card_keys` is accepted with a warning.** All 41 CARD rows in the real set name the eligible cards as free text and reference no product in `card-products.csv`; rejecting them would leave 14 importable rows. Such a row becomes an `EligibilityRule` with `kind = CARD`, no `cardProduct`, and its `eligibility_text_en/ar`. A `card_key` that names a product absent from `card-products.csv` is still rejected.
- **D2-6 - a row with empty Arabic is accepted with a `MISSING_ARABIC` warning, and the importer never invents a translation.** The fetched pages publish English only, so `offers.csv` populates 0 of 280 Arabic cells and `branches.csv` 0 of 58; "Arabic required for all demo rows" is unachievable for bank-sourced offers. The importer records one warning per affected row, leaves the column null, and Arabic mode renders translated chrome around English merchant copy - a visible, recorded gap. **Gate for Plan 3:** no consumer screen may claim to be fully bilingual until Arabic offer copy is curated.
```

- [ ] **Step 3: Fix the stale key sentence in the seed contract**

In `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, replace the sentence `` `Offer.externalId` is the dedupe key within a `sourceTier`, so the file format is not cosmetic `` with:

```markdown
`(source_tier, offer_key)` is the dedupe key (D2-1), so the file format is not cosmetic
```

- [ ] **Step 4: Record the CARD-link resolution in the contract's validation list**

After the bullet `- Reject `eligibility_kind=CARD`with no`card_keys`, and any `card_key`not in`card-products.csv`.`, add this line, indented as a continuation of the same bullet:

```markdown
Amended 2026-12-14 (D2-5): a CARD row with an empty `card_keys` is accepted with a warning; only a `card_key` that names an unknown product is rejected.
```

- [ ] **Step 5: Amend the Arabic line in the seed contract**

In `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, replace the line that requires Arabic text on every demo row with exactly:

```markdown
Arabic is optional per row and is never invented (D2-6). A row with empty Arabic imports with a `MISSING_ARABIC` warning and stores null; only the UI chrome is guaranteed bilingual until offer copy is curated.
```

- [ ] **Step 6: Verify both edits landed and nothing else changed**

Run:

```powershell
git diff --stat docs/superpowers/specs
Select-String -Path 'docs/superpowers/specs/2026-12-12-mfg-design.md' -Pattern 'D2-1|D2-5|D2-6'
Select-String -Path 'docs/superpowers/specs/2026-12-13-mfg-seed-contract.md' -Pattern 'source_tier, offer_key|D2-6|MISSING_ARABIC'
```

Expected: two files changed; the first `Select-String` prints three lines (D2-1, D2-5 and D2-6 bullet starts); the second prints the amended dedupe sentence, the amended CARD bullet line and the amended Arabic line.

- [ ] **Step 7: Commit**

```bash
git add docs/superpowers/specs/2026-12-12-mfg-design.md docs/superpowers/specs/2026-12-13-mfg-seed-contract.md
git commit -m "docs(mfg): record plan 2 import decisions and supersede D7 key"
```

---

### Task 2: Unique source key, functional GiST index, lookup indexes

**Files:**

- Create: `mfg/src/main/resources/config/liquibase/changelog/20261214090000_added_offer_source_key_unique.xml`
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261214090100_added_branch_location_gist.xml`
- Create: `mfg/src/main/resources/config/liquibase/changelog/20261214090200_added_offer_search_indexes.xml`
- Modify: `mfg/src/main/resources/config/liquibase/master.xml` (before the `jhipster-needle-liquibase-add-incremental-changelog` comment)
- Test: `mfg/src/test/java/com/okta/developer/mfg/config/SchemaIndexIT.java`

**Interfaces:**

- Consumes: the existing `branch` and `offer` tables.
- Produces: `offer(source_tier, offer_key)` unique; `branch` GiST index named `idx_branch__location_gist`; the index names Task 8's plan assertion expects.

- [ ] **Step 1: Write the failing test**

```java
package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;

@IntegrationTest
class SchemaIndexIT {

    @Autowired
    DatabaseClient db;

    @Test
    void branch_gist_index_is_the_expression_the_query_writes() {
        String def = indexDef("idx_branch__location_gist").block();
        assertThat(def).isEqualTo(
            "CREATE INDEX idx_branch__location_gist ON public.branch USING gist "
                + "(st_setsrid(st_makepoint(longitude, latitude), 4326))"
        );
    }

    @Test
    void offer_source_key_is_unique() {
        List<String> cols = uniqueIndexColumns("ux_offer__source_tier_offer_key").collectList().block();
        assertThat(cols).containsExactlyInAnyOrder("source_tier", "offer_key");
    }

    @Test
    void planner_uses_the_gist_index_for_the_prefilter() {
        String plan = plan();
        assertThat(plan).contains("idx_branch__location_gist");
    }

    private reactor.core.publisher.Mono<String> indexDef(String indexName) {
        return db.sql("SELECT indexdef FROM pg_indexes WHERE indexname = :n")
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .one();
    }

    private Flux<String> uniqueIndexColumns(String indexName) {
        return db.sql(
                "SELECT a.attname FROM pg_index i " +
                    "JOIN pg_class c ON c.oid = i.indexrelid " +
                    "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                    "WHERE c.relname = :n AND i.indisunique"
            )
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class));
    }

    private String plan() {
        String explain =
            "EXPLAIN (COSTS OFF) SELECT b.id FROM branch b " +
                "WHERE ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326) " +
                "&& ST_MakeEnvelope(46.5, 24.6, 46.8, 24.8, 4326)";
        return db.inConnection(connection ->
            Flux.from(connection.createStatement("SET enable_seqscan = off").execute())
                .thenMany(Flux.from(connection.createStatement(explain).execute()))
                .flatMap(res -> res.map((row, md) -> row.get(0, String.class)))
                .collectList()
                .flatMap(lines -> Flux.from(connection.createStatement("SET enable_seqscan = on").execute()).thenMany(Flux.just(String.join("\n", lines))))
        ).blockLast();
    }
}
```

- [ ] **Step 2: Run it and watch it fail on the missing indexes**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.config.SchemaIndexIT'`

Expected: FAIL. `branch_gist_index_is_the_expression_the_query_writes` fails with `isEqualTo` receiving `null`; `offer_source_key_is_unique` fails on an empty list.

- [ ] **Step 3: Add the three changelogs**

`20261214090000_added_offer_source_key_unique.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">
    <changeSet id="20261214090000-1" author="mfg">
        <createIndex tableName="offer" indexName="ux_offer__source_tier_offer_key" unique="true">
            <column name="source_tier"/>
            <column name="offer_key"/>
        </createIndex>
    </changeSet>
</databaseChangeLog>
```

`20261214090100_added_branch_location_gist.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">
    <changeSet id="20261214090100-1" author="mfg">
        <sql>
            CREATE INDEX idx_branch__location_gist
                ON branch USING GIST (ST_SetSRID(ST_MakePoint(longitude, latitude), 4326))
        </sql>
        <rollback>
            <sql>DROP INDEX idx_branch__location_gist</sql>
        </rollback>
    </changeSet>
</databaseChangeLog>
```

`20261214090200_added_offer_search_indexes.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">
    <changeSet id="20261214090200-1" author="mfg">
        <createIndex tableName="offer" indexName="idx_offer__merchant_id_status">
            <column name="merchant_id"/>
            <column name="status"/>
        </createIndex>
        <createIndex tableName="offer" indexName="idx_offer__status_channel">
            <column name="status"/>
            <column name="channel"/>
        </createIndex>
        <createIndex tableName="offer_window" indexName="idx_offer_window__offer_id">
            <column name="offer_id"/>
        </createIndex>
        <createIndex tableName="eligibility_rule" indexName="idx_eligibility_rule__offer_id_kind">
            <column name="offer_id"/>
            <column name="kind"/>
        </createIndex>
        <createIndex tableName="eligibility_rule" indexName="idx_eligibility_rule__card_product_id">
            <column name="card_product_id"/>
        </createIndex>
    </changeSet>
</databaseChangeLog>
```

- [ ] **Step 4: Register all three in `master.xml`**

Insert the three `<include>` lines immediately before `<!-- jhipster-needle-liquibase-add-incremental-changelog -->` — that needle is the generator's position for incremental changelogs, so the file is extended at a needle rather than edited around.

```xml
    <include file="config/liquibase/changelog/20261214090000_added_offer_source_key_unique.xml" relativeToChangelogFile="false"/>
    <include file="config/liquibase/changelog/20261214090100_added_branch_location_gist.xml" relativeToChangelogFile="false"/>
    <include file="config/liquibase/changelog/20261214090200_added_offer_search_indexes.xml" relativeToChangelogFile="false"/>
```

- [ ] **Step 5: Run the test again**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.config.SchemaIndexIT'`

Expected: PASS, 3 tests. The `indexdef` string matches because PostgreSQL stores the parsed expression lowercased with `public.` schema qualification; if the output differs only in quoting or schema qualification, paste the actual value from the failure into the assertion — but never change the changelog to match a differently shaped assertion. The `ST_MakePoint(longitude, latitude)` argument order and the `ST_SetSRID(..., 4326)` wrapper are the parts that must not change: swapping them, dropping `ST_SetSRID`, or casting to `::geography` in the index produces an index the query will not use.

- [ ] **Step 6: Commit**

```bash
git add mfg/src/main/resources/config/liquibase/changelog/20261214090000_added_offer_source_key_unique.xml mfg/src/main/resources/config/liquibase/changelog/20261214090100_added_branch_location_gist.xml mfg/src/main/resources/config/liquibase/changelog/20261214090200_added_offer_search_indexes.xml mfg/src/main/resources/config/liquibase/master.xml mfg/src/test/java/com/okta/developer/mfg/config/SchemaIndexIT.java
git commit -m "feat(mfg): add offer source key and branch location indexes"
```

---

### Task 3: commons-csv, the CSV reader, and the shipped seed copy

**Files:**

- Modify: `mfg/build.gradle` (one line in `dependencies`, after `implementation "org.apache.commons:commons-lang3"`)
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvTable.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvRow.java`
- Create: `mfg/src/main/resources/seed/` (copy of the five curated CSVs)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvTableTest.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java`

**Interfaces:**

- Consumes: nothing.
- Produces: `CsvTable.read(Path)` → `CsvTable`; `CsvTable.headers()` → `List<String>`; `CsvTable.rows()` → `List<CsvRow>`; `CsvRow.rowNumber()` → `int` (1-based data row, header excluded); `CsvRow.get(String column)` → `String` (empty string when the column is absent or the cell is empty).

- [ ] **Step 1: Write the failing reader test**

```java
package com.okta.developer.mfg.service.importer.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvTableTest {

    @TempDir
    Path dir;

    private CsvTable read(String content) throws Exception {
        Path file = dir.resolve("sample.csv");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return CsvTable.read(file);
    }

    @Test
    void keeps_commas_inside_quotes() throws Exception {
        CsvTable table = read("key,text\nseed-a,\"25% off, all day\"\n");
        assertThat(table.rows().getFirst().get("text")).isEqualTo("25% off, all day");
    }

    @Test
    void unescapes_doubled_quotes() throws Exception {
        CsvTable table = read("key,text\nseed-a,\"he said \"\"no\"\" twice\"\n");
        assertThat(table.rows().getFirst().get("text")).isEqualTo("he said \"no\" twice");
    }

    @Test
    void keeps_arabic_text_intact() throws Exception {
        CsvTable table = read("key,address_ar\nseed-a,\"شارع التحلية، الرياض\"\n");
        assertThat(table.rows().getFirst().get("address_ar")).isEqualTo("شارع التحلية، الرياض");
    }

    @Test
    void returns_empty_string_for_empty_cells_and_absent_columns() throws Exception {
        CsvTable table = read("a,b\n,,\n");
        CsvRow row = table.rows().getFirst();
        assertThat(row.get("a")).isEmpty();
        assertThat(row.get("missing")).isEmpty();
    }

    @Test
    void keeps_pipe_lists_unsplit() throws Exception {
        CsvTable table = read("key,card_keys\nseed-a,sab-cashback-visa|sab-noon-visa\n");
        assertThat(table.rows().getFirst().get("card_keys")).isEqualTo("sab-cashback-visa|sab-noon-visa");
    }

    @Test
    void numbers_rows_from_one_and_strips_a_bom() throws Exception {
        CsvTable table = read("\uFEFFkey,text\nseed-a,first\nseed-b,second\n");
        assertThat(table.headers()).containsExactly("key", "text");
        assertThat(table.rows()).extracting(CsvRow::rowNumber).containsExactly(1, 2);
    }
}
```

- [ ] **Step 2: Run it and watch it fail to compile**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvTableTest'`

Expected: FAIL — `CsvTable` and `CsvRow` do not exist.

- [ ] **Step 3: Add the dependency**

In `mfg/build.gradle`, inside `dependencies { }`, immediately after `implementation "org.apache.commons:commons-lang3"`:

```groovy
    implementation "org.apache.commons:commons-csv:1.14.0"
```

Then run `.\gradlew.bat dependencies --configuration runtimeClasspath | Select-String 'commons-csv'`. Expected: one line naming `org.apache.commons:commons-csv` with a resolved version. If resolution fails because that version is not published, set the newest published 1.x that resolves and run the same command again — the version number is the only thing that may change.

- [ ] **Step 4: Implement the reader**

`CsvTable` uses `CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).get()` on a `Files.newBufferedReader(path, StandardCharsets.UTF_8)`; it strips a leading `\uFEFF` from the first header name and stores every cell verbatim (no trimming — the adapter trims). `get` on a missing column returns `""` rather than throwing, so a column added to the contract later cannot crash a run. `CsvRow` is a record over a `LinkedHashMap<String, String>`.

- [ ] **Step 5: Run the reader test**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvTableTest'`

Expected: PASS, 6 tests.

- [ ] **Step 6: Copy the curated CSVs into the app resources**

From the repo root:

```powershell
New-Item -ItemType Directory -Force mfg/src/main/resources/seed | Out-Null
Copy-Item docs/superpowers/specs/2026-12-13-mfg-seed/*.csv mfg/src/main/resources/seed/
Get-ChildItem mfg/src/main/resources/seed | Select-Object Name, Length
```

Expected: five files — `offers.csv`, `branches.csv`, `card-products.csv`, `membership-programmes.csv`, `sale-seasons.csv`. Copy with `Copy-Item`, never by re-typing a file: the copy is a byte-for-byte mirror and the next test proves it.

- [ ] **Step 7: Write the drift guard**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SeedDriftGuardTest {

    private static final Path CURATED = Path.of("../docs/superpowers/specs/2026-12-13-mfg-seed");
    private static final Path SHIPPED = Path.of("src/main/resources/seed");

    @Test
    void shipped_seed_copy_is_byte_identical_to_the_curated_source() throws Exception {
        List<String> curated = fileNames(CURATED);
        assertThat(fileNames(SHIPPED)).isEqualTo(curated);
        for (String name : curated) {
            assertThat(Files.readAllBytes(SHIPPED.resolve(name)))
                .as("%s has drifted from %s", name, CURATED)
                .isEqualTo(Files.readAllBytes(CURATED.resolve(name)));
        }
    }

    @Test
    void the_offer_file_still_carries_fifty_six_rows() throws Exception {
        assertThat(Files.readAllLines(SHIPPED.resolve("offers.csv"))).hasSize(57);
    }

    private List<String> fileNames(Path dir) throws Exception {
        try (var stream = Files.list(dir)) {
            return stream.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".csv")).sorted().toList();
        }
    }
}
```

- [ ] **Step 8: Run the drift guard and the whole unit suite**

Run: `.\gradlew.bat test`

Expected: PASS. `SeedDriftGuardTest` proves the shipped copy is identical; if you edited the curated file instead of copying it, this test is the alarm. `gradlew test` excludes `*IT`, so no Docker is needed.

- [ ] **Step 9: Commit**

```bash
git add mfg/build.gradle mfg/src/main/java/com/okta/developer/mfg/service/importer/csv mfg/src/main/resources/seed mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvTableTest.java mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedDriftGuardTest.java
git commit -m "build(mfg): add commons-csv and ship the curated seed copy"
```

---

### Task 4: `OfferDraft`, `SourceAdapter`, and the CSV adapter that rejects bad rows

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferDraft.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceRow.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SourceAdapter.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/SeedPaths.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapter.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java`

**Interfaces:**

- Consumes: `CsvTable.read(Path)` from Task 3.
- Produces: `SourceAdapter.fetch()` → `Flux<SourceRow>`; `SourceRow.Valid(int rowNumber, OfferDraft draft)`; `SourceRow.Rejected(int rowNumber, String offerKey, List<String> reasons)`; `new CsvOfferSourceAdapter(Path offersCsv)`; `SeedPaths.DIR` = `Path.of("src/main/resources/seed")`.

```java
public record OfferDraft(
    String offerKey,
    SourceTier sourceTier,
    URI sourceUrl,
    LocalDate lastVerifiedAt,
    String merchantSlug,
    String merchantNameEn,
    String merchantNameAr,
    OfferCategory category,
    OfferChannel channel,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    OfferCondition condition,
    BigDecimal priceSar,
    BigDecimal originalPriceSar,
    String city,
    String addressEn,
    String addressAr,
    Double latitude,
    Double longitude,
    String phone,
    String website,
    String appUrl,
    String deepLink,
    EligibilityKind eligibilityKind,
    List<String> cardKeys,
    String programmeKey,
    String eligibilityTextEn,
    String eligibilityTextAr,
    LocalDate validFrom,
    LocalDate validTo,
    List<String> daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String timezone,
    OfferConfidence confidence,
    String notes
) {}
```

`offers.csv` has no `flyer_url` / `flyer_pages` columns and no `currency`, so the draft has none: `Offer.flyerUrl`, `Offer.flyerPages` stay null and `currency` is written as `"SAR"` by the importer. `season`/`sale-seasons.csv` is out of this plan's scope (Plan 4).

- [ ] **Step 1: Write the failing adapter test**

```java
package com.okta.developer.mfg.service.importer.csv;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvOfferSourceAdapterTest {

    @TempDir
    Path dir;

    private List<SourceRow> rowsOf(String content) throws Exception {
        Path file = dir.resolve("offers.csv");
        Files.writeString(file, HEADER + content, StandardCharsets.UTF_8);
        return new CsvOfferSourceAdapter(file).fetch().collectList().block();
    }

    private static final String HEADER =
        "offer_key,source_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar,"
            + "category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar,"
            + "city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind,"
            + "card_keys,programme_key,eligibility_text_en,eligibility_text_ar,valid_from,valid_to,days_of_week,"
            + "start_time,end_time,timezone,confidence,notes\n";

    private static final String GOOD_ROW =
        "seed-a,SEED,https://example.test/a,2026-12-13,merchant-a,Merchant A,,DINING,BOTH,"
            + "\"25% off, all day\",,A summary,,SERVICE,,,,,,,,,,,,"
            + "CARD,,,Riyad Bank cards,,2026-12-01,2027-12-01,,\"18:00\",\"23:00\",Asia/Riyadh,HIGH,note\n";

    @Test
    void reads_the_shipped_file_into_55_valid_and_one_rejected_row() {
        List<SourceRow> rows = new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv")).fetch().collectList().block();
        assertThat(rows).hasSize(56);
        assertThat(rows.stream().filter(r -> r instanceof SourceRow.Valid).count()).isEqualTo(55);
        SourceRow.Rejected rejected = (SourceRow.Rejected) rows.stream()
            .filter(r -> r instanceof SourceRow.Rejected).findFirst().orElseThrow();
        assertThat(rejected.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1");
        assertThat(rejected.reasons()).containsExactly(
            "city required when latitude/longitude are present"
        );
    }

    @Test
    void maps_typed_fields_including_a_quoted_comma_and_a_pipe_list() throws Exception {
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(GOOD_ROW).getFirst()).draft();
        assertThat(draft.titleEn()).isEqualTo("25% off, all day");
        assertThat(draft.sourceTier()).isEqualTo(SourceTier.SEED);
        assertThat(draft.category()).isEqualTo(OfferCategory.DINING);
        assertThat(draft.channel()).isEqualTo(OfferChannel.BOTH);
        assertThat(draft.eligibilityKind()).isEqualTo(EligibilityKind.CARD);
        assertThat(draft.validFrom()).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(draft.startTime()).isEqualTo(LocalTime.parse("18:00"));
        assertThat(draft.priceSar()).isNull();
    }

    @Test
    void splits_card_keys_and_days_on_the_pipe() throws Exception {
        String row = GOOD_ROW.replace("CARD,,,", "CARD,sab-cashback-visa|sab-noon-visa,,Riyad Bank cards,")
            .replace("2027-12-01,,", "2027-12-01,MON|WED,");
        OfferDraft draft = (OfferDraft) ((SourceRow.Valid) rowsOf(row).getFirst()).draft();
        assertThat(draft.cardKeys()).containsExactly("sab-cashback-visa", "sab-noon-visa");
        assertThat(draft.daysOfWeek()).containsExactly("MON", "WED");
    }

    @Test
    void rejects_a_row_with_no_source_url() throws Exception {
        String row = GOOD_ROW.replace("https://example.test/a", "");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("source_url is required");
    }

    @Test
    void rejects_a_row_with_no_last_verified_at() throws Exception {
        String row = GOOD_ROW.replace(",2026-12-13,merchant-a", ",,merchant-a");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("last_verified_at is required");
    }

    @Test
    void rejects_a_programme_row_with_no_programme_key() throws Exception {
        String row = GOOD_ROW.replace("CARD,,,Riyad Bank cards", "PROGRAMME,,,Membership");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("programme_key required when eligibility_kind = PROGRAMME");
    }

    @Test
    void rejects_an_unknown_day_token() throws Exception {
        String row = GOOD_ROW.replace("2027-12-01,,", "2027-12-01,MON|FUNDAY,");
        SourceRow.Rejected rejected = (SourceRow.Rejected) rowsOf(row).getFirst();
        assertThat(rejected.reasons()).containsExactly("days_of_week token 'FUNDAY' is not MON..SUN");
    }

    @Test
    void rejects_coordinates_without_a_city_and_coordinates_without_a_pair() throws Exception {
        String noCity = GOOD_ROW.replace(",,,,,,,,,,,,", ",,,,,,,,,,,,");
        assertThat(((SourceRow.Rejected) rowsOf(noCity).getFirst()).reasons())
            .containsExactly("city required when latitude/longitude are present");
    }
}
```

`GOOD_ROW` has 38 comma-separated logical fields and is easier to write as the concatenation of three literals than to count by eye; adjust the literal until `maps_typed_fields...` passes, then reuse it for the rejection cases. Cell values are never asserted after an edit that shifts a column — the typed assertions in `maps_typed_fields...` are what proves the columns landed where intended.

- [ ] **Step 2: Run it and watch it fail to compile**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapterTest'`

Expected: FAIL — `OfferDraft`, `SourceRow`, `SourceAdapter`, `SeedPaths`, `CsvOfferSourceAdapter` do not exist.

- [ ] **Step 3: Implement the types**

`SourceRow` is a sealed interface with two nested records. `SourceAdapter.fetch()` returns `Flux.defer(() -> Flux.fromIterable(parse()))` so a second subscription re-reads the file instead of replaying an exhausted stream.

`CsvOfferSourceAdapter.parse()` walks the table once and, for each row, collects every failure into a reason list instead of stopping at the first; a row with a non-empty list becomes `SourceRow.Rejected`, else `SourceRow.Valid`. Blank cell → `null` after `trim()`, except where the value is required. The reason strings, exactly:

- `source_url is required`
- `last_verified_at is required`
- `offer_key is required`
- `unknown <column> '<value>'` for `source_tier`, `category`, `channel`, `condition`, `confidence`, `eligibility_kind`
- `'<value>' is not a valid date` / `'<value>' is not a valid decimal` / `'<value>' is not a valid time`
- `city required when latitude/longitude are present`
- `latitude and longitude must both be present or both be empty`
- `programme_key required when eligibility_kind = PROGRAMME`
- `days_of_week token '<token>' is not MON..SUN`
- `card key '<key>' is not in card-products.csv` — this check needs the reference data and therefore stays in Task 6, which has it; the adapter only splits `card_keys` here.

Enum parsing is case-sensitive on the CSV's uppercase tokens; a lowercase token is an `unknown ...` rejection.

- [ ] **Step 4: Run the adapter tests**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapterTest'`

Expected: PASS, 8 tests. The first test is the one that matters: 56 rows, 55 `Valid`, exactly one `Rejected` for `entertainer-ksa-princes-coffee-1`.

- [ ] **Step 5: Run the architecture test to prove the new packages are allowed**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.TechnicalStructureTest'`

Expected: PASS. The new code lives under `..service..`, which the ArchUnit rules already allow `..web..` to call.

- [ ] **Step 6: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer mfg/src/test/java/com/okta/developer/mfg/service/importer/csv/CsvOfferSourceAdapterTest.java
git commit -m "feat(mfg): parse offers csv into typed drafts with per-row rejections"
```

---

### Task 5: Reference data — merchants, branches, card products, programmes

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/MerchantFacts.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchFacts.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/ReferenceDataRepository.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryImportService.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedFixture.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java`

**Interfaces:**

- Consumes: `CsvTable` (Task 3).
- Produces:
  - `record MerchantFacts(String slug, String nameEn, String nameAr, OfferCategory category, String phone, String website, String appUrl)`
  - `record BranchFacts(Long merchantId, String city, String addressEn, String addressAr, Double latitude, Double longitude, String placeId, String hours, Instant verifiedAt)`
  - `BranchRegistryService.upsertMerchant(MerchantFacts)` → `Mono<Long>` (merchant id); `upsertBranch(BranchFacts)` → `Mono<Long>` (branch id); `upsertCardProduct(String issuer, String name, String network, String type, String tier, String imageUrl)` → `Mono<Long>`; `upsertProgramme(String name, BigDecimal price, String renewalPeriod, String affiliateUrl)` → `Mono<Long>`
  - `BranchRegistryImportService.importRegistry(Path directory)` → `Mono<RegistryReport>`; `record RegistryReport(int merchants, int branches, int cardProducts, int programmes, int rejected, List<RowRejection> rejections)`
  - `SeedFixture.ensureImported(BranchRegistryImportService registry, OfferImportService offers)` → `Mono<Void>`, importing `SeedPaths.DIR` once per JVM.

- [ ] **Step 1: Write the failing IT**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class BranchRegistryImportServiceIT {

    @Autowired
    BranchRegistryImportService service;

    @Autowired
    DatabaseClient db;

    private long count(String table) {
        return db.sql("SELECT count(*) FROM " + table).map((row, md) -> row.get(0, Long.class)).one().block();
    }

    private long merchantsWithABranch() {
        return db.sql("SELECT count(DISTINCT merchant_id) FROM branch").map((row, md) -> row.get(0, Long.class)).one().block();
    }

    @Test
    void imports_the_registry_once_and_updates_it_on_a_second_run() {
        RegistryReport first = service.importRegistry(SeedPaths.DIR).block();
        assertThat(first.merchants()).isEqualTo(11);
        assertThat(first.branches()).isEqualTo(29);
        assertThat(first.cardProducts()).isEqualTo(12);
        assertThat(first.programmes()).isEqualTo(2);
        assertThat(first.rejected()).isZero();

        RegistryReport second = service.importRegistry(SeedPaths.DIR).block();
        assertThat(second.branches()).isEqualTo(29);
        assertThat(count("branch")).isEqualTo(29);
        assertThat(merchantsWithABranch()).isEqualTo(11);
        assertThat(count("card_product")).isEqualTo(12);
        assertThat(count("membership_programme")).isEqualTo(2);
    }

    @Test
    void rejects_a_branch_row_without_coordinates(@TempDir Path dir) throws Exception {
        String header = "merchant_slug,merchant_name_en,merchant_name_ar,category,branch_key,city,address_en,"
            + "address_ar,latitude,longitude,phone,place_id,hours,source_url\n";
        Files.writeString(
            dir.resolve("branches.csv"),
            header + "ghost,Merchant A,,DINING,ghost-riyadh-1,Riyadh,Nowhere,,,,,,,\n",
            StandardCharsets.UTF_8
        );
        Files.writeString(dir.resolve("card-products.csv"), "card_key,issuer,name_en,name_ar,network,type,tier,image_url,source_url,notes\n", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("membership-programmes.csv"), "programme_key,name_en,name_ar,annual_price_sar,affiliate_url,source_url,notes\n", StandardCharsets.UTF_8);

        RegistryReport report = service.importRegistry(dir).block();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections().getFirst().reasons())
            .containsExactly("branch has no coordinates");
    }
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.BranchRegistryImportServiceIT'`

Expected: FAIL to compile (`BranchRegistryImportService`, `RegistryReport`, `SeedPaths` missing).

- [ ] **Step 3: Implement the lookups in `ReferenceDataRepository`**

A `@Repository` constructor-injected with `R2dbcEntityTemplate`, holding `private final DatabaseClient db = template.getDatabaseClient();` — the same accessor `AbstractR2dbcRepository` uses. Methods, all `Mono`, all `db.sql(...).bind(...)`:

- `findMerchantIdBySlug(String slug)` → `SELECT id FROM merchant WHERE slug = :slug`
- `findBranchIdByMerchantAndPlaceId(Long merchantId, String placeId)` → `SELECT id FROM branch WHERE merchant_id = :merchantId AND place_id = :placeId`
- `findBranchIdByMerchantNear(Long merchantId, double latitude, double longitude, int metres)` → `SELECT id FROM branch WHERE merchant_id = :merchantId AND ST_DWithin(ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :metres) ORDER BY id LIMIT 1`
- `findBranchIdByMerchantAndAddress(Long merchantId, String addressEn)` → `SELECT id FROM branch WHERE merchant_id = :merchantId AND address_en = :address ORDER BY id LIMIT 1`
- `findCardProductIdByIssuerAndName(String issuer, String name)`
- `findProgrammeIdByName(String name)`
- `touchMerchantContact(Long merchantId, String phone, String website, String appUrl)` → `UPDATE merchant SET phone = coalesce(phone, :phone), website = coalesce(website, :website), app_url = coalesce(app_url, :appUrl) WHERE id = :id` — binds `null` for absent values so an existing value is never blanked.

This class is new and lives beside the generated repositories; no generated file is touched.

- [ ] **Step 4: Implement the registry services**

`BranchRegistryService.upsertMerchant` reads by slug, updates the row when found (name, category, and the contact fields via `touchMerchantContact`) and inserts when not, returning the id. `upsertBranch` resolves in this order and stops at the first hit: (1) `place_id` equal for that merchant, (2) coordinates within 50 m for that merchant, (3) `address_en` equal for that merchant; otherwise it inserts. This one rule serves both files, which is why the 14 `offers.csv` coordinate rows all resolve to the 29 rows from `branches.csv`. A `BranchFacts` with a null/blank `city`, `latitude` or `longitude` is rejected — a branch without coordinates cannot be placed.

`BranchRegistryImportService.importRegistry(Path)` reads the three files in this order: `branches.csv` (merchants and branches), `card-products.csv` (by `card_key`, upserted on `(issuer, name_en)`), `membership-programmes.csv` (by `programme_key`, upserted on `name_en`). Missing optional files are treated as empty. Each row is processed with `concatMap` so the run is sequential; a row that fails validation becomes a `RowRejection` with its 1-based data row number.

- [ ] **Step 5: Implement `SeedFixture`**

```java
public final class SeedFixture {

    private static final AtomicBoolean IMPORTED = new AtomicBoolean();

    public static Mono<Void> ensureImported(BranchRegistryImportService registry, OfferImportService offers) {
        if (IMPORTED.get()) {
            return Mono.empty();
        }
        return registry
            .importRegistry(SeedPaths.DIR)
            .then(offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))))
            .doOnSuccess(report -> IMPORTED.set(true))
            .then();
    }
}
```

Test classes call it from `@BeforeEach`; the static flag makes it a no-op after the first import in the JVM, and `gradlew integrationTest` reuses one Spring context per suite. This is the only place an IT touches the seed files, so a test that wants a different dataset writes its own CSV or its own `SourceAdapter`.

- [ ] **Step 6: Run the IT, plus the offer import IT that will compile next**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.BranchRegistryImportServiceIT'`

Expected: PASS, 2 tests. First run reports 11 merchants / 29 branches / 12 card products / 2 programmes; the second run reports the same and the table counts are unchanged, proving the natural keys. The no-coordinates row is rejected with `branch has no coordinates`.

- [ ] **Step 7: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/repository/ReferenceDataRepository.java mfg/src/main/java/com/okta/developer/mfg/service/importer/MerchantFacts.java mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchFacts.java mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryService.java mfg/src/main/java/com/okta/developer/mfg/service/importer/BranchRegistryImportService.java mfg/src/test/java/com/okta/developer/mfg/service/importer/SeedFixture.java mfg/src/test/java/com/okta/developer/mfg/service/importer/BranchRegistryImportServiceIT.java
git commit -m "feat(mfg): import merchant, branch and card reference data"
```

---

### Task 6: `OfferImportService` — upsert with child rows and a report

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/ImportReport.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/RowRejection.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/WarningCode.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java`
- Create: `mfg/src/test/java/com/okta/developer/mfg/service/importer/ListSourceAdapter.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportServiceIT.java`

**Interfaces:**

- Consumes: `SourceAdapter`, `SourceRow`, `OfferDraft` (Task 4); `BranchRegistryService` and `ReferenceDataRepository` (Task 5).
- Produces:

```java
public record RowRejection(int rowNumber, String offerKey, java.util.List<String> reasons) {}

public enum WarningCode { MISSING_ARABIC, CARD_WITHOUT_CARD_KEYS }

public record ImportReport(
    int rowsRead,
    int created,
    int updated,
    java.util.Map<SourceTier, Integer> withdrawnByTier,
    int rejected,
    java.util.List<RowRejection> rejections,
    java.util.Map<WarningCode, Integer> warnings
) {}

public class OfferImportService {
    public Mono<ImportReport> importOffers(SourceAdapter adapter);
}
```

- [ ] **Step 1: Write the failing IT**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferImportServiceIT {

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    DatabaseClient db;

    private long count(String table, String where) {
        return db.sql("SELECT count(*) FROM " + table + " WHERE " + where).map((r, md) -> r.get(0, Long.class)).one().block();
    }

    // The container is shared by every IT in the run, so counts are scoped to the seed key prefixes
    // and never to the whole table: a probe row from another class must not change these numbers.
    private static final String SEED_OFFERS = "offer_key LIKE 'seed-%' OR offer_key LIKE 'entertainer-ksa-%'";
    private static final String SEED_CHILDREN = "offer_id IN (SELECT id FROM offer WHERE " + SEED_OFFERS + ")";

    @BeforeEach
    void importRegistry() {
        registry.importRegistry(SeedPaths.DIR).block();
    }

    @Test
    void imports_the_real_file_then_updates_it_without_creating_duplicates() {
        ImportReport first = offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        assertThat(first.rowsRead()).isEqualTo(56);
        assertThat(first.created()).isEqualTo(55);
        assertThat(first.updated()).isZero();
        assertThat(first.rejected()).isEqualTo(1);
        assertThat(first.rejections()).singleElement()
            .satisfies(r -> assertThat(r.offerKey()).isEqualTo("entertainer-ksa-princes-coffee-1"));
        assertThat(first.withdrawnByTier()).isEmpty();
        assertThat(first.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 55)
            .containsEntry(WarningCode.CARD_WITHOUT_CARD_KEYS, 41);

        assertThat(count("offer", SEED_OFFERS)).isEqualTo(55);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(55);

        ImportReport second = offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(55);
        assertThat(count("offer", SEED_OFFERS)).isEqualTo(55);
        assertThat(count("offer_window", SEED_CHILDREN)).isEqualTo(41);
        assertThat(count("eligibility_rule", SEED_CHILDREN)).isEqualTo(55);
    }

    @Test
    void writes_the_valid_to_boundary_as_an_exclusive_utc_end_of_day() {
        offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        String boundary = db
            .sql("SELECT to_char(valid_to AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS') FROM offer_window "
                + "WHERE offer_id = (SELECT id FROM offer WHERE offer_key = 'seed-equal-cafe-10-off')")
            .map((r, md) -> r.get(0, String.class))
            .one()
            .block();
        assertThat(boundary).isEqualTo("2027-12-02 00:00:00");
    }

    @Test
    void an_empty_arabic_title_imports_with_a_warning_and_stores_null() {
        ImportReport report = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("arabic-probe", SourceTier.SEED)))))
            .block();
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 1);
        assertThat(count("offer", "offer_key = 'arabic-probe' AND title_ar IS NULL")).isEqualTo(1);
    }

    @Test
    void an_offer_key_collides_only_within_its_own_source_tier() {
        List<SourceRow> rows = List.of(
            new SourceRow.Valid(1, Drafts.of("tier-probe", SourceTier.SEED)),
            new SourceRow.Valid(1, Drafts.of("tier-probe", SourceTier.AFFILIATE))
        );
        ImportReport report = offers.importOffers(new ListSourceAdapter(rows)).block();
        assertThat(report.created()).isEqualTo(2);
        assertThat(count("offer", "offer_key = 'tier-probe'")).isEqualTo(2);
    }

    @Test
    void rejects_a_duplicate_key_inside_one_run_and_a_dangling_card_key() {
        List<SourceRow> rows = List.of(
            new SourceRow.Valid(1, Drafts.of("dup-probe", SourceTier.SEED)),
            new SourceRow.Valid(2, Drafts.of("dup-probe", SourceTier.SEED)),
            new SourceRow.Valid(3, Drafts.withCardKey("bad-card-probe", "no-such-card"))
        );
        ImportReport report = offers.importOffers(new ListSourceAdapter(rows)).block();
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.rejections()).extracting(RowRejection::reasons)
            .containsExactly(
                List.of("duplicate (source_tier, offer_key) in this run"),
                List.of("card key 'no-such-card' is not in card-products.csv")
            );
    }
}
```

Add `mfg/src/test/java/com/okta/developer/mfg/service/importer/Drafts.java`, a `public` test builder whose `of(String offerKey, SourceTier tier)` and `withCardKey(String offerKey, String cardKey)` return a complete valid draft pointing at merchant slug `equal-cafe` — a seed merchant with **no branch**, so a draft built here is never placeable and can never change another IT's radius count — with `channel = IN_STORE` and no coordinates. Every helper it grows later (Task 7, Task 8) keeps that property. A builder is cheaper and more honest than a 38-argument constructor repeated four times. `of` also leaves every Arabic field null, so `arabic-probe` above is the same path all 55 seed rows take, in one row.

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.OfferImportServiceIT'`

Expected: FAIL to compile (`ImportReport`, `OfferImportService`, `ListSourceAdapter`, `Drafts` missing).

- [ ] **Step 3: Implement the upsert**

For each `SourceRow`, sequentially (`concatMap`, never `flatMap` — the run is ordered and each row's children depend on its id):

1. `Rejected` → append to `rejections`, continue.
2. Validate against reference data: reject `duplicate (source_tier, offer_key) in this run` when the pair is already in the run's seen set; reject `card key '<key>' is not in card-products.csv` when any key fails `findCardProductIdByIssuerAndName`; a `PROGRAMME` row needs a programme id. Add the pair to the seen set only when the row is accepted.
3. `upsertMerchant` from the row's merchant columns (phone, website, app url included).
4. Branch: when the row has coordinates, `upsertBranch` at those coordinates (city, address, `verifiedAt = lastVerifiedAt`); when it has none, the offer is merchant-wide and `branchId` stays null.
5. Offer: `SELECT id, external_id, flyer_url, flyer_pages, currency FROM offer WHERE source_tier = :tier AND offer_key = :key`. Present → load with `offerRepository.findById`, overwrite every column the CSV carries, count as `updated`. Absent → new `Offer`, count as `created`. In both cases `currency` is left as-is or set to `"SAR"`, and `external_id`/`flyer_*` are never written. `status` is set to `ACTIVE` (Task 7 adds the withdrawal pass that runs after all rows).
   Save through `offerRepository.save(offer)`; `setMerchant(merchant)` and `setBranch(branch)` also set the ids.
6. `DELETE FROM offer_window WHERE offer_id = :id`, then insert one `OfferWindow` when any of `valid_from`, `valid_to`, `days_of_week`, `start_time`, `end_time` is present, with `timezone` defaulting to `Asia/Riyadh`; `validFrom` = date at `00:00Z`, `validTo` = `validTo.plusDays(1)` at `00:00Z` (exclusive end of the stated day), `daysOfWeek` re-joined with `|`.
7. `DELETE FROM eligibility_rule WHERE offer_id = :id`, then insert one rule carrying `kind`, the resolved `cardProductId` (null when `card_keys` is empty — D2-5) or `programmeId`, and `text_en`/`text_ar`. Emit `CARD_WITHOUT_CARD_KEYS` when `kind = CARD` and `card_keys` is empty.
8. Emit `MISSING_ARABIC` once for an accepted row whose `title_ar` is empty or blank, and write `null` to `title_ar` — never `""` and never a copy of `title_en` (D2-6).

The unit of atomicity is one offer row: its offer write and its two child replacements are ordered, and because every step is keyed on `(source_tier, offer_key)` a crash mid-file leaves committed rows correct and the next run completes the rest. Multi-row atomicity is deliberately not claimed; do not add a `TransactionalOperator` around the whole file.

- [ ] **Step 4: Run the IT**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.OfferImportServiceIT'`

Expected: PASS, 5 tests. Created 55, updated 55 on the second run, table counts stable at 55 / 41 / 55, one rejection, and 96 warnings — 55 `MISSING_ARABIC` plus 41 `CARD_WITHOUT_CARD_KEYS`.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/ImportReport.java mfg/src/main/java/com/okta/developer/mfg/service/importer/RowRejection.java mfg/src/main/java/com/okta/developer/mfg/service/importer/WarningCode.java mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/test/java/com/okta/developer/mfg/service/importer
git commit -m "feat(mfg): upsert offers with windows and eligibility rules"
```

---

### Task 7: Withdrawal scoped to the imported tier, and the servability contract

**Files:**

- Modify: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java` (a pass after the row loop)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/WithdrawalScopeIT.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/ImportContractIT.java`

**Interfaces:**

- Consumes: `OfferImportService.importOffers(SourceAdapter)`, `ImportReport.withdrawnByTier()`.
- Produces: no new type. `withdrawnByTier` gains entries; `offer.status` gains `WITHDRAWN`.

- [ ] **Step 1: Write the failing scope test**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.OfferRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class WithdrawalScopeIT {

    @Autowired
    OfferImportService offers;

    @Autowired
    OfferRepository offerRepository;

    private OfferStatus statusOf(String key) {
        return offerRepository
            .findAll()
            .filter(o -> o.getOfferKey().equals(key))
            .collectList()
            .map(list -> list.getFirst().getStatus())
            .block();
    }

    @Test
    void an_affiliate_run_never_withdraws_a_seed_row_with_the_same_key() {
        List<SourceRow> twoAffiliate = List.of(
            new SourceRow.Valid(1, Drafts.of("shared-key", SourceTier.AFFILIATE)),
            new SourceRow.Valid(2, Drafts.of("affiliate-only", SourceTier.AFFILIATE))
        );
        offers.importOffers(new ListSourceAdapter(twoAffiliate)).block();

        ImportReport shrunk = offers
            .importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("shared-key", SourceTier.AFFILIATE)))))
            .block();

        assertThat(shrunk.withdrawnByTier()).containsExactly(java.util.Map.entry(SourceTier.AFFILIATE, 1));
        assertThat(statusOf("affiliate-only")).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(statusOf("shared-key")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_seed_run_never_withdraws_an_affiliate_row() {
        offers.importOffers(
            new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("seed-side", SourceTier.SEED))))
        ).block();
        offers.importOffers(
            new ListSourceAdapter(List.of(new SourceRow.Valid(1, Drafts.of("affiliate-side", SourceTier.AFFILIATE))))
        ).block();

        ImportReport report = offers.importOffers(new ListSourceAdapter(List.of()));

        assertThat(report.withdrawnByTier()).isEmpty();
        assertThat(statusOf("seed-side")).isEqualTo(OfferStatus.ACTIVE);
        assertThat(statusOf("affiliate-side")).isEqualTo(OfferStatus.ACTIVE);
    }

    @Test
    void a_withdrawn_row_returns_to_active_when_it_reappears() {
        List<SourceRow> one = List.of(new SourceRow.Valid(1, Drafts.of("comeback", SourceTier.SEED)));
        offers.importOffers(new ListSourceAdapter(one)).block();
        offers.importOffers(new ListSourceAdapter(List.of())).block();
        offers.importOffers(new ListSourceAdapter(one)).block();
        assertThat(statusOf("comeback")).isEqualTo(OfferStatus.ACTIVE);
    }
}
```

- [ ] **Step 2: Write the failing contract test**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class ImportContractIT {

    @Autowired
    OfferImportService offers;

    @Autowired
    DatabaseClient db;

    @Test
    void no_offer_is_servable_without_a_source_url_and_a_verification_date() {
        offers.importOffers(new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"))).block();
        long unservable = db
            .sql("SELECT count(*) FROM offer WHERE source_url IS NULL OR btrim(source_url) = '' OR last_verified_at IS NULL")
            .map((r, md) -> r.get(0, Long.class))
            .one()
            .block();
        assertThat(unservable).isZero();

        ImportReport report = offers.importOffers(
            new ListSourceAdapter(java.util.List.of(new SourceRow.Valid(1, Drafts.withSourceUrl("no-url-probe", ""))))
        ).block();
        assertThat(report.created()).isZero();
        assertThat(report.rejections()).singleElement()
            .satisfies(r -> assertThat(r.reasons()).containsExactly("source_url is required"));
    }

    @Test
    void a_missing_verification_date_is_rejected_before_the_database() {
        ImportReport report = offers.importOffers(
            new ListSourceAdapter(java.util.List.of(new SourceRow.Valid(1, Drafts.withVerifiedAt("no-date-probe", null))))
        ).block();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections().getFirst().reasons()).containsExactly("last_verified_at is required");
    }
}
```

Two `Drafts` helpers are needed here: `withSourceUrl(String key, String url)` and `withVerifiedAt(String key, java.time.LocalDate date)`. Because the adapter is bypassed by `ListSourceAdapter`, `OfferImportService` must re-assert both rules on the draft — that is exactly the point of the test.

- [ ] **Step 3: Run both and watch them fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.WithdrawalScopeIT' --tests 'com.okta.developer.mfg.service.importer.ImportContractIT'`

Expected: FAIL — `withdrawnByTier` is always empty, `WITHDRAWN` is never set, and the re-asserted rules are missing.

- [ ] **Step 4: Implement the withdrawal pass**

After the row loop, for each `SourceTier` that appeared in this run (the tiers of the accepted rows, not the tiers in the file's rejects):

```sql
UPDATE offer SET status = 'WITHDRAWN'
WHERE source_tier = :tier
  AND status = 'ACTIVE'
  AND offer_key NOT IN (:seenKeys)
```

`seenKeys` is the set of keys accepted for that tier in this run. A run with zero accepted rows has no tiers and withdraws nothing — an empty file is not an instruction to empty the catalogue. Bind the key collection with `NOT IN (:seenKeys)`; when the set is empty for a tier, use the `TRUE` short-circuit instead of an empty `IN` list. Record the row count per tier in `withdrawnByTier`. The service also re-asserts `source_url is required` and `last_verified_at is required` on every draft before step 3 of Task 6, so a hand-built adapter cannot skip the adapter's checks.

Nothing is deleted, and no code path writes `EXPIRED` to `status`.

- [ ] **Step 5: Run the tests**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.service.importer.WithdrawalScopeIT' --tests 'com.okta.developer.mfg.service.importer.ImportContractIT'`

Expected: PASS, 5 tests. `WithdrawalScopeIT` proves the AFFILIATE run withdrew exactly one AFFILIATE row and left `shared-key` ACTIVE; the empty run withdrew nothing.

- [ ] **Step 6: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportService.java mfg/src/test/java/com/okta/developer/mfg/service/importer/WithdrawalScopeIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/ImportContractIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/Drafts.java
git commit -m "feat(mfg): withdraw offers missing from a tier's import run"
```

---

### Task 8: Spatial search — the box, `ST_DWithin`, and offer resolution

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/GeoBox.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbyQuery.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSummary.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/search/GeoBoxTest.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java`

**Interfaces:**

- Consumes: the schema from Task 2, the imported dataset from Tasks 5–7.
- Produces:

```java
public record GeoBox(double minLat, double maxLat, double minLon, double maxLon) {
    public static GeoBox around(double latitude, double longitude, int radiusMetres);
}

public record NearbyQuery(
    double latitude, double longitude, int radiusMetres,
    EligibilityKind eligibilityKind, Long cardProductId, int limit
) {}

public record OfferSummary(
    Long id, String offerKey, String titleEn, String titleAr, String summaryEn, String summaryAr,
    OfferCategory category, OfferChannel channel, BigDecimal price, BigDecimal originalPrice,
    String currency, String merchantSlug, String merchantNameEn, String merchantNameAr,
    Long branchId, String branchAddressEn, String branchCity, Double distanceMetres,
    String sourceUrl, Instant lastVerifiedAt, OfferConfidence confidence, String deepLink
) {}

@Repository
public class BranchSpatialRepository {
    public Flux<OfferSummary> findNearby(NearbyQuery query);
    public Flux<OfferSummary> findOnline(NearbyQuery query);
}
```

Eligibility kinds and rule text are not part of `OfferSummary`: the filter is applied in SQL and Plan 3's detail view loads the rules per offer. Online entries carry `branchId`, `branchAddressEn`, `branchCity` and `distanceMetres` as null.

- [ ] **Step 1: Write the failing box test**

```java
package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GeoBoxTest {

    @Test
    void a_ten_km_box_contains_a_point_nine_point_nine_km_due_east() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double lonNinePointNineKmEast = 46.6753 + 9_900.0 / (111_320.0 * Math.cos(Math.toRadians(24.7136)));
        assertThat(lonNinePointNineKmEast).isBetween(box.minLon(), box.maxLon());
    }

    @Test
    void a_ten_km_box_excludes_a_point_ten_point_one_km_due_east() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double lonTenPointOneKmEast = 46.6753 + 10_100.0 / (111_320.0 * Math.cos(Math.toRadians(24.7136)));
        assertThat(lonTenPointOneKmEast).isGreaterThan(box.maxLon());
    }

    @Test
    void latitude_and_longitude_deltas_differ_at_this_latitude() {
        GeoBox box = GeoBox.around(24.7136, 46.6753, 10_000);
        double latDelta = box.maxLat() - 24.7136;
        double lonDelta = box.maxLon() - 46.6753;
        assertThat(lonDelta).isGreaterThan(latDelta);
    }
}
```

The first two tests are the point: a box built from a single degree delta (as `ST_Expand` with one value would) is only 9.08 km wide in longitude at this latitude and silently drops branches between 9.08 and 10 km east or west.

- [ ] **Step 2: Write the failing repository IT**

```java
package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.Drafts;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.search.NearbyQuery;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class BranchSpatialRepositoryIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final int TEN_KM = 10_000;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    BranchSpatialRepository spatial;

    @Autowired
    DatabaseClient db;

    private NearbyQuery query(EligibilityKind kind, Long cardProductId) {
        return new NearbyQuery(RIYADH_LAT, RIYADH_LON, TEN_KM, kind, cardProductId, 100);
    }

    @BeforeEach
    void seed() {
        SeedFixture.ensureImported(registry, offers);
    }

    @Test
    void nearby_returns_the_twelve_offers_that_resolve_within_ten_km_of_central_riyadh() {
        // D2-4: this count measures the branch registry (29 branches, 15 inside the radius), not the query.
        // It moves only when branches.csv grows; update it deliberately, with the new branch count, not to make a build green.
        List<com.okta.developer.mfg.service.search.OfferSummary> nearby =
            spatial.findNearby(query(null, null)).collectList().block();

        assertThat(nearby).hasSize(12);
        assertThat(nearby).extracting(com.okta.developer.mfg.service.search.OfferSummary::offerKey)
            .contains(
                "entertainer-ksa-tgi-fridays-1",
                "entertainer-ksa-tgi-fridays-2",
                "entertainer-ksa-barbar-1",
                "entertainer-ksa-barbar-2",
                "entertainer-ksa-papa-johns-1",
                "entertainer-ksa-papa-johns-2",
                "entertainer-ksa-roka-1",
                "entertainer-ksa-black-tap-1",
                "entertainer-ksa-sala-city-1",
                "entertainer-ksa-sala-city-2",
                "seed-costa-coffee-20-off",
                "seed-stc-sulalat-coffee-sulalat-coffee"
            )
            .doesNotContain("entertainer-ksa-tim-hortons-riyadh-1");
        assertThat(nearby.getFirst().offerKey()).isEqualTo("entertainer-ksa-tgi-fridays-1");
        assertThat(nearby.getFirst().distanceMetres()).isCloseTo(1457.0, org.assertj.core.data.Offset.offset(30.0));
        assertThat(nearby).allSatisfy(o -> assertThat(o.channel()).isNotEqualTo(OfferChannel.ONLINE));
        assertThat(nearby).allSatisfy(o -> assertThat(o.sourceUrl()).isNotBlank());
    }

    @Test
    void online_only_offers_are_a_separate_group_with_no_distance() {
        List<com.okta.developer.mfg.service.search.OfferSummary> online =
            spatial.findOnline(query(null, null)).collectList().block();
        assertThat(online).hasSize(6);
        assertThat(online).allSatisfy(o -> {
            assertThat(o.channel()).isEqualTo(OfferChannel.ONLINE);
            assertThat(o.distanceMetres()).isNull();
            assertThat(o.branchId()).isNull();
        });
    }

    @Test
    void a_merchant_wide_offer_appears_only_through_a_branch_of_its_merchant() {
        assertThat(spatial.findNearby(query(null, null)).collectList().block())
            .extracting(com.okta.developer.mfg.service.search.OfferSummary::offerKey)
            .contains("seed-costa-coffee-20-off")
            .doesNotContain("seed-equal-cafe-10-off");
    }

    @Test
    void eligibility_filters_are_applied_in_sql() {
        long card = spatial.findNearby(query(EligibilityKind.CARD, null)).collectList().block().size();
        long programme = spatial.findNearby(query(EligibilityKind.PROGRAMME, null)).collectList().block().size();
        assertThat(card).isEqualTo(2);
        assertThat(programme).isEqualTo(10);
        assertThat(spatial.findNearby(query(null, 999_999L)).collectList().block()).isEmpty();
    }

    @Test
    void a_past_valid_to_hides_an_offer_while_a_future_one_shows_it() {
        offers.importOffers(new ListSourceAdapter(List.of(
            new SourceRow.Valid(1, Drafts.expiredFarAway("expiry-probe-past")),
            new SourceRow.Valid(2, Drafts.validUntilFarAway("expiry-probe-future"))
        ))).block();

        NearbyQuery far = new NearbyQuery(25.05, 46.05, 5_000, null, null, 100);
        List<String> keys = spatial.findNearby(far).collectList().block()
            .stream().map(com.okta.developer.mfg.service.search.OfferSummary::offerKey).toList();

        assertThat(keys).containsExactly("expiry-probe-future");
        assertThat(spatial.findNearby(query(null, null)).collectList().block()).hasSize(12);
    }

    @Test
    void no_tim_hortons_row_appears_in_a_ten_km_result() {
        // Three Tim Hortons offers carry their own coordinates 13.5 km from the centre while their
        // merchant has a branch inside the radius: a branch-specific offer resolves through its own
        // branch only, never through another branch of the same merchant.
        List<String> keys = spatial.findNearby(query(null, null)).collectList().block()
            .stream().map(com.okta.developer.mfg.service.search.OfferSummary::offerKey).toList();
        assertThat(keys).hasSize(12);
        assertThat(keys).noneMatch(k -> k.startsWith("entertainer-ksa-tim-hortons"));
    }
}
```

The Tim Hortons test is the regression that proves the resolution rule: of the 15 offers carrying their own coordinates only 10 are inside 10 km, 3 Tim Hortons rows sit at 13.5 km and 2 more are far away. A query that joins offers to branches by `merchant_id` alone returns 15 instead of 12 and passes every other assertion in this class.

`Drafts` gains `expiredFarAway(String key)` and `validUntilFarAway(String key)`: merchant `barbar`, `channel = IN_STORE`, city `Riyadh`, coordinates 25.05 / 46.05 — a spot with no seed branch, about 40 km from central Riyadh, so these probes resolve only for a query centred on them and can never inflate the 12. `expiredFarAway` sets the window's `validTo` to yesterday; `validUntilFarAway` sets it to tomorrow.

- [ ] **Step 3: Run both and watch them fail**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.search.GeoBoxTest'` then `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.repository.BranchSpatialRepositoryIT'`

Expected: FAIL to compile. `gradlew test` needs no Docker for the box test.

- [ ] **Step 4: Implement `GeoBox`**

`minLat = lat - radiusMetres / 111_320.0`, `maxLat = lat + radiusMetres / 111_320.0`, `minLon = lon - radiusMetres / (111_320.0 * cos(toRadians(lat)))`, `maxLon` symmetric. The box is a superset of the circle at every latitude except the poles, which is the property the prefilter depends on: `ST_DWithin` is the exact filter and the box only narrows the scan.

- [ ] **Step 5: Implement the nearby SQL in `BranchSpatialRepository`**

Constructor takes `R2dbcEntityTemplate template` and holds `private final DatabaseClient db = template.getDatabaseClient();`, the same accessor `AbstractR2dbcRepository` uses. Bind `:lat`, `:lon` (Double), `:radius_m` (Integer), `:minLon`, `:minLat`, `:maxLon`, `:maxLat` (Double), `:now` (`LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC)`, matching the `timestamp` column type), `:limit`.

```sql
WITH near_branch AS (
    SELECT b.id AS branch_id,
           b.merchant_id,
           b.address_en,
           b.city,
           ST_Distance(
               ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
               ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography
           ) AS distance_m
    FROM branch b
    WHERE ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)
          && ST_MakeEnvelope(:minLon, :minLat, :maxLon, :maxLat, 4326)
      AND ST_DWithin(
              ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326)::geography,
              ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
              :radius_m
          )
),
nearest AS (
    SELECT DISTINCT ON (o.id)
           o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
           o.category, o.channel, o.price, o.original_price, o.currency,
           o.source_url, o.last_verified_at, o.confidence, o.deep_link,
           m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
           nb.branch_id, nb.address_en AS branch_address_en, nb.city AS branch_city,
           nb.distance_m
    FROM near_branch nb
    JOIN offer o
      ON o.merchant_id = nb.merchant_id
     AND (o.branch_id IS NULL OR o.branch_id = nb.branch_id)
    JOIN merchant m ON m.id = o.merchant_id
    WHERE o.status = 'ACTIVE'
      AND o.channel <> 'ONLINE'
      AND (
            NOT EXISTS (SELECT 1 FROM offer_window w WHERE w.offer_id = o.id)
            OR EXISTS (
                 SELECT 1 FROM offer_window w
                 WHERE w.offer_id = o.id
                   AND (w.valid_to IS NULL OR w.valid_to >= :now)
               )
          )
    ORDER BY o.id, nb.distance_m
)
SELECT * FROM nearest
ORDER BY distance_m, id
LIMIT :limit
```

The prefilter uses the bare `&&` operator, not `ST_Intersects`, so the planner can match the GiST index expression exactly as Task 2 created it: same `ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)` nesting, same argument order, same SRID literal, no `::geography` cast on the indexed side. The `b.` alias does not break the match because PostgreSQL compares parsed expressions, but `ST_MakePoint(latitude, longitude)`, a missing `ST_SetSRID`, or a cast would — and the index would then be dead weight that the plan assertion in `SchemaIndexIT` cannot catch on its own.

The online SQL is the same projection with `NULL::bigint AS branch_id`, `NULL::text AS branch_address_en`, `NULL::text AS branch_city`, `NULL::double precision AS distance_m`, `WHERE o.status = 'ACTIVE' AND o.channel = 'ONLINE'` and the same expiry block, `ORDER BY o.last_verified_at DESC, o.id LIMIT :limit`.

Eligibility fragments are appended to both `WHERE` clauses by a private helper that returns one of four fixed strings — none of the four is built from a parameter value:

- neither filter: `""`
- kind only: `AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.kind = :eligibility_kind)`
- card only: `AND EXISTS (SELECT 1 FROM eligibility_rule er WHERE er.offer_id = o.id AND er.card_product_id = :card_product_id)`
- both: the two clauses joined by `AND`

A null parameter means the fragment is not appended at all, so no null has to be bound.

`ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography` inside `ST_DWithin` is the metres-based radius; without the cast `ST_DWithin` would measure degrees (about 111 km each) and return everything.

- [ ] **Step 6: Run the tests**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.search.GeoBoxTest'` and `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.repository.BranchSpatialRepositoryIT'`

Expected: PASS. 12 nearby in distance order — 10 branch-specific plus the 2 merchant-wide `seed-costa-coffee-20-off` and `seed-stc-sulalat-coffee-sulalat-coffee` — 6 online, `seed-equal-cafe-10-off` absent because its merchant has no branch row to resolve through, all three `entertainer-ksa-tim-hortons-*` rows absent because their own branches sit 13.5 km out, the expiry probes split correctly, and the `CARD`/`PROGRAMME` counts summing to 12.

If the 12 does not hold, do not change the number to the observed value without first checking `branches.csv` — the assertion is a measurement of the registry (D2-4) and a mismatch means the query resolves something the dataset says it should not, which is a bug in the SQL.

- [ ] **Step 7: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search mfg/src/main/java/com/okta/developer/mfg/repository/BranchSpatialRepository.java mfg/src/test/java/com/okta/developer/mfg/service/search/GeoBoxTest.java mfg/src/test/java/com/okta/developer/mfg/repository/BranchSpatialRepositoryIT.java mfg/src/test/java/com/okta/developer/mfg/service/importer/Drafts.java
git commit -m "feat(mfg): resolve nearby offers through merchant branches"
```

---

### Task 9: `GET /api/offers/nearby`

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/NearbySearchResponse.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java`
- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java`

**Interfaces:**

- Consumes: `BranchSpatialRepository.findNearby/findOnline`, `NearbyQuery`, `OfferSummary` (Task 8).
- Produces:

```java
public record NearbySearchResponse(
    List<OfferSummary> nearby, List<OfferSummary> online,
    double centreLatitude, double centreLongitude, int radiusMetres
) {}

public class OfferSearchService {
    public Mono<NearbySearchResponse> search(NearbyQuery query);
}

@RestController
@RequestMapping("/api/offers")
public class OfferNearbyResource {
    // GET /api/offers/nearby?lat=&lon=&radius=&eligibilityKind=&cardProductId=&limit=
}
```

- [ ] **Step 1: Write the failing IT**

```java
package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferNearbyResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @BeforeEach
    void seed() {
        SeedFixture.ensureImported(registry, offers);
    }

    @Test
    void anonymous_access_is_unauthorised() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753")
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithMockUser
    void returns_twelve_nearby_and_six_online_offers() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres").isEqualTo(10_000)
            .jsonPath("$.nearby.length()").isEqualTo(12)
            .jsonPath("$.online.length()").isEqualTo(6)
            .jsonPath("$.nearby[0].distanceMetres").isNumber()
            .jsonPath("$.online[0].distanceMetres").doesNotExist();
    }

    @Test
    @WithMockUser
    void rejects_a_missing_or_impossible_coordinate() {
        webTestClient.get().uri("/api/offers/nearby?lon=46.6753").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri("/api/offers/nearby?lat=99&lon=46.6753").exchange().expectStatus().isBadRequest();
    }

    @Test
    @WithMockUser
    void clamps_the_radius_and_the_limit() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&radius=1&limit=1000")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.radiusMetres").isEqualTo(1_000);
    }

    @Test
    @WithMockUser
    void filters_by_eligibility_kind() {
        webTestClient
            .get()
            .uri("/api/offers/nearby?lat=24.7136&lon=46.6753&eligibilityKind=PROGRAMME")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.nearby.length()").value(v -> assertThat((Integer) v).isLessThan(12));
    }
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.OfferNearbyResourceIT'`

Expected: FAIL — the endpoint does not exist, so the authorised requests return 404 instead of 200.

- [ ] **Step 3: Implement the service and the resource**

`OfferSearchService.search` builds the query with the resolved defaults and zips the two lists:

```java
return Mono.zip(
    spatial.findNearby(query).collectList(),
    spatial.findOnline(query).collectList(),
    (nearby, online) -> new NearbySearchResponse(nearby, online, query.latitude(), query.longitude(), query.radiusMetres())
);
```

`OfferNearbyResource` reads `lat` and `lon` as required doubles, `radius` defaulting to `10000` and clamped to `1000..50000`, `limit` defaulting to `50` and clamped to `1..200`, and optional `eligibilityKind` (bound to the enum, so an unknown value is a 400 from Spring) and `cardProductId`. A missing `lat`/`lon` or a latitude outside `-90..90` / longitude outside `-180..180` raises `ResponseStatusException(HttpStatus.BAD_REQUEST, "<field> is required|out of range")`. No `SecurityConfiguration` edit: `/api/**` already requires authentication (D2-3).

The two lists are separate because distance is only meaningful for the nearby group: interleaving them would either give online offers a fabricated distance or force the client to re-sort a list whose order means two different things. The client renders `nearby` under a distance heading and `online` under an "online only" heading, using the same card component — the schema is identical, the grouping is not.

- [ ] **Step 4: Run the IT**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.OfferNearbyResourceIT'`

Expected: PASS, 5 tests.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/search/NearbySearchResponse.java mfg/src/main/java/com/okta/developer/mfg/service/search/OfferSearchService.java mfg/src/main/java/com/okta/developer/mfg/web/rest/OfferNearbyResource.java mfg/src/test/java/com/okta/developer/mfg/web/rest/OfferNearbyResourceIT.java
git commit -m "feat(mfg): expose authenticated nearby offers endpoint"
```

---

### Task 10: Admin-only CSV import endpoint

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/web/rest/AdminOfferImportResource.java`
- Test: `mfg/src/test/java/com/okta/developer/mfg/web/rest/AdminOfferImportResourceIT.java`

**Interfaces:**

- Consumes: `OfferImportService.importOffers(SourceAdapter)`, `CsvOfferSourceAdapter(Path)`, `ImportReport`.
- Produces: `POST /api/admin/offers/import`, multipart part name `file`, body `ImportReport`, `200`.

- [ ] **Step 1: Write the failing IT**

```java
package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.config.AuthoritiesConstants;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class AdminOfferImportResourceIT {

    @Autowired
    WebTestClient webTestClient;

    private static final String TWO_ROWS =
        "offer_key,source_tier,source_url,last_verified_at,merchant_slug,merchant_name_en,merchant_name_ar,"
            + "category,channel,title_en,title_ar,summary_en,summary_ar,condition,price_sar,original_price_sar,"
            + "city,address_en,address_ar,latitude,longitude,phone,website,app_url,deep_link,eligibility_kind,"
            + "card_keys,programme_key,eligibility_text_en,eligibility_text_ar,valid_from,valid_to,days_of_week,"
            + "start_time,end_time,timezone,confidence,notes\n"
            + "admin-probe-a,SEED,https://example.test/a,2026-12-13,probe-merchant,Probe,,DINING,BOTH,A,,,,SERVICE,,,,,,,,,,,,PROGRAMME,,entertainer-ksa,,,,,,,,Asia/Riyadh,HIGH,\n"
            + "admin-probe-b,SEED,https://example.test/b,2026-12-13,probe-merchant,Probe,,DINING,BOTH,B,,,,SERVICE,,,,,,,,,,,,PROGRAMME,,entertainer-ksa,,,,,,,,Asia/Riyadh,HIGH,\n";

    private WebTestClient.BodyContentSpec upload() {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", new ByteArrayResource(TWO_ROWS.getBytes(StandardCharsets.UTF_8)))
            .filename("offers.csv")
            .contentType(MediaType.TEXT_PLAIN);
        return webTestClient
            .post()
            .uri("/api/admin/offers/import")
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .bodyValue(body.build())
            .exchange()
            .expectBody();
    }

    @Test
    void a_plain_user_is_forbidden() {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", new ByteArrayResource(TWO_ROWS.getBytes(StandardCharsets.UTF_8))).filename("offers.csv");
        webTestClient
            .post()
            .uri("/api/admin/offers/import")
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .bodyValue(body.build())
            .exchange()
            .expectStatus()
            .isForbidden();
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void an_admin_imports_two_rows_and_gets_the_report() {
        upload()
            .jsonPath("$.created").isEqualTo(2)
            .jsonPath("$.rejected").isEqualTo(0)
            .jsonPath("$.rowsRead").isEqualTo(2);
    }

    @Test
    @WithMockUser(authorities = AuthoritiesConstants.ADMIN)
    void a_second_upload_updates_instead_of_creating() {
        upload();
        upload().jsonPath("$.created").isEqualTo(0).jsonPath("$.updated").isEqualTo(2);
    }
}
```

`AuthoritiesConstants.ADMIN` is the existing class constant; do not hardcode `"ROLE_ADMIN"`. The `PROGRAMME` rows point at `entertainer-ksa`, so this IT imports the membership programmes first (`SeedFixture.ensureImported` in a `@BeforeEach`) — a card-key or programme key that resolves to nothing is a rejection, which is the behaviour under test elsewhere.

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.AdminOfferImportResourceIT'`

Expected: FAIL with 404 for the admin requests (the role check cannot even be reached).

- [ ] **Step 3: Implement the resource**

`@PostMapping(path = "/api/admin/offers/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)` with `@RequestPart("file") FilePart file` and `@ResponseStatus(HttpStatus.OK)`. The handler creates a temp file with `Files.createTempFile("mfg-offers-", ".csv")`, `file.transferTo(path)`, calls `offerImportService.importOffers(new CsvOfferSourceAdapter(path))`, deletes the temp file in `doFinally`, and returns the report. An empty file is a valid input and reports `rowsRead = 0` with nothing withdrawn.

No `SecurityConfiguration` change: `/api/admin/**` already requires `ROLE_ADMIN` ahead of the `/api/**` rule.

- [ ] **Step 4: Run the IT**

Run: `.\gradlew.bat integrationTest --tests 'com.okta.developer.mfg.web.rest.AdminOfferImportResourceIT'`

Expected: PASS, 3 tests. The plain-user request is 403, the admin upload creates 2, the second upload updates 2 and creates 0.

- [ ] **Step 5: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/web/rest/AdminOfferImportResource.java mfg/src/test/java/com/okta/developer/mfg/web/rest/AdminOfferImportResourceIT.java
git commit -m "feat(mfg): import offers through an admin-only endpoint"
```

---

### Task 11: The Gradle-callable runner and the AGENTS.md convention

**Files:**

- Create: `mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java`
- Modify: `mfg/AGENTS.md` (a `## Data import` section between `## Commands` and `## Gotchas`)
- Test: `mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java`

**Interfaces:**

- Consumes: `BranchRegistryImportService.importRegistry(Path)`, `OfferImportService.importOffers(SourceAdapter)`, `CsvOfferSourceAdapter(Path)`.
- Produces: a bean present only when `mfg.import.dir` is set; exit code 1 when any row was rejected, else 0.

- [ ] **Step 1: Write the failing runner test**

```java
package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class OfferImportRunnerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(BranchRegistryImportService.class, () -> mock(BranchRegistryImportService.class))
        .withBean(OfferImportService.class, () -> mock(OfferImportService.class))
        .withUserConfiguration(OfferImportRunner.class);

    @Test
    void no_bean_when_the_property_is_absent() {
        runner.run(context -> assertThat(context).doesNotHaveBean(OfferImportRunner.class));
    }

    @Test
    void a_bean_when_the_property_names_a_directory() {
        runner.withPropertyValues("mfg.import.dir=src/main/resources/seed")
            .run(context -> assertThat(context).hasSingleBean(OfferImportRunner.class));
    }
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.OfferImportRunnerTest'`

Expected: FAIL to compile — `OfferImportRunner` does not exist.

- [ ] **Step 3: Implement the runner**

`@Component` + `@ConditionalOnProperty(name = "mfg.import.dir")`, implementing `ApplicationRunner`, with `ApplicationContext` injected. `run(ApplicationArguments)` resolves `Path.of(environment.getProperty("mfg.import.dir"))`, imports the registry, then the offers, logs `offer import: rowsRead=… created=… updated=… rejected=… withdrawnByTier=…`, and terminates the context with `System.exit(SpringApplication.exit(context, () -> report.rejected() == 0 ? 0 : 1))`. Without the exit, `bootRun` would hang after the import and a CI caller could never distinguish success from a stuck process. Nothing here runs on a schedule.

- [ ] **Step 4: Run the test**

Run: `.\gradlew.bat test --tests 'com.okta.developer.mfg.service.importer.OfferImportRunnerTest'`

Expected: PASS, 2 tests.

- [ ] **Step 5: Verify the real invocation end to end**

From the repo root, with Docker running:

```powershell
npm run docker-compose
cd mfg
.\gradlew.bat bootRun --args='--spring.profiles.active=dev --mfg.import.dir=src/main/resources/seed'
```

Expected: the log ends with `offer import: rowsRead=56 created=55 updated=0 rejected=1 withdrawnByTier={}` and the JVM exits with code 0. Run it a second time and expect `rowsRead=56 created=0 updated=55 rejected=1` with the same total row count — that is the pipeline proving itself on the real dataset (D2-2), not a fixture.

- [ ] **Step 6: Record the convention in `mfg/AGENTS.md`**

Insert a new section between `## Commands` and `## Gotchas`, exactly:

```markdown
## Data import

- Offers enter the database through `OfferImportService` only. Two triggers exist and both call it: `POST /api/admin/offers/import` (multipart, admin) and `.\gradlew.bat bootRun --args='--mfg.import.dir=<dir>'`. Never add a schedule, a Liquibase fixture or a direct insert path.
- The upsert key is `(source_tier, offer_key)` (design D2-1), enforced by `ux_offer__source_tier_offer_key`. Re-running a file updates rows; it never creates a second copy.
- Nothing is deleted. A row missing from a run becomes `status = WITHDRAWN`, scoped to the source tiers present in that run, so a SEED import never withdraws AFFILIATE rows. `EXPIRED` is computed from `offer_window.valid_to` at read time and is never written to `status`.
- The shipped dataset is a byte-identical copy of `docs/superpowers/specs/2026-12-13-mfg-seed/` in `src/main/resources/seed/`; `SeedDriftGuardTest` fails if they diverge. Curate in `docs/`, then copy.
```

- [ ] **Step 7: Run the full backend suites**

Run: `.\gradlew.bat test` then `.\gradlew.bat integrationTest`

Expected: PASS. `test` needs no Docker; `integrationTest` needs it.

- [ ] **Step 8: Commit**

```bash
git add mfg/src/main/java/com/okta/developer/mfg/service/importer/OfferImportRunner.java mfg/src/test/java/com/okta/developer/mfg/service/importer/OfferImportRunnerTest.java mfg/AGENTS.md
git commit -m "feat(mfg): add gradle import entry point and record the import convention"
```
