package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * The report is this import's own tally, so its numbers (12 merchants, 31 branches, 12 card products, 2
 * programmes) are asserted unchanged. The table counts are a different question: branch, card_product and
 * membership_programme are shared with every other integration test in the same container, and another IT may
 * legitimately plant a branch for a merchant this registry imports. So each table assertion is scoped to the
 * identifiers the seed CSVs actually name, derived from those files rather than frozen here:
 *
 * <ul>
 *   <li>branches by their natural key {@code (merchant slug, latitude, longitude)} - {@code place_id} cannot
 *       scope the set because several seed rows leave it empty, and a planted probe branch is at different
 *       coordinates (or belongs to a merchant the file does not name).</li>
 *   <li>card products by their natural key {@code (issuer, name)} from {@code card-products.csv}.</li>
 *   <li>programmes by name from {@code membership-programmes.csv}.</li>
 * </ul>
 */
@IntegrationTest
class BranchRegistryImportServiceIT {

    @Autowired
    BranchRegistryImportService service;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purgeAfter() {
        cleaner.purgeAll().block();
    }

    private static CsvTable seedFile(String name) {
        try {
            return CsvTable.read(SeedPaths.DIR.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private long count(String sql, List<Object> params) {
        DatabaseClient.GenericExecuteSpec spec = db.sql(sql);
        for (int i = 0; i < params.size(); i++) {
            spec = spec.bind("p" + i, params.get(i));
        }
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    /**
     * The placeholder body of an {@code IN} clause, for the caller to wrap in one pair of parentheses:
     * {@code :p0, :p1, ...} for a single column, {@code (:p0, :p1, :p2), (:p3, :p4, :p5), ...} for a row value.
     */
    private static String placeholders(int values, int width) {
        StringBuilder sql = new StringBuilder();
        for (int i = 0; i < values; i++) {
            if (i > 0) {
                sql.append(", ");
            }
            if (width > 1) {
                sql.append('(');
            }
            for (int column = 0; column < width; column++) {
                sql.append(column == 0 ? "" : ", ").append(":p").append(i * width + column);
            }
            if (width > 1) {
                sql.append(')');
            }
        }
        return sql.toString();
    }

    private long seedBranches() {
        List<CsvRow> rows = seedFile("branches.csv").rows();
        List<Object> params = new ArrayList<>();
        for (CsvRow row : rows) {
            params.add(row.get("merchant_slug").trim());
            params.add(Double.valueOf(row.get("latitude").trim()));
            params.add(Double.valueOf(row.get("longitude").trim()));
        }
        return count(
            "SELECT count(*) FROM branch b JOIN merchant m ON m.id = b.merchant_id " +
                "WHERE (m.slug, b.latitude, b.longitude) IN (" +
                placeholders(rows.size(), 3) +
                ")",
            params
        );
    }

    private long seedMerchantsWithABranch() {
        List<CsvRow> rows = seedFile("branches.csv").rows();
        List<Object> params = new ArrayList<>();
        for (CsvRow row : rows) {
            params.add(row.get("merchant_slug").trim());
        }
        return count(
            "SELECT count(DISTINCT b.merchant_id) FROM branch b JOIN merchant m ON m.id = b.merchant_id " +
                "WHERE m.slug IN (" +
                placeholders(rows.size(), 1) +
                ")",
            params
        );
    }

    private long seedCardProducts() {
        List<CsvRow> rows = seedFile("card-products.csv").rows();
        List<Object> params = new ArrayList<>();
        for (CsvRow row : rows) {
            params.add(row.get("issuer").trim());
            params.add(row.get("name_en").trim());
        }
        return count(
            "SELECT count(*) FROM card_product WHERE (issuer, name) IN (" + placeholders(rows.size(), 2) + ")",
            params
        );
    }

    private long seedProgrammes() {
        List<CsvRow> rows = seedFile("membership-programmes.csv").rows();
        List<Object> params = new ArrayList<>();
        for (CsvRow row : rows) {
            params.add(row.get("name_en").trim());
        }
        return count(
            "SELECT count(*) FROM membership_programme WHERE name IN (" + placeholders(rows.size(), 1) + ")",
            params
        );
    }

    @Test
    void imports_the_registry_once_and_updates_it_on_a_second_run() {
        RegistryReport first = service.importRegistry(SeedPaths.DIR).block();
        // Curated 2026-12-23 registry: 12 merchants, 39 branches (Tamimi Markets Riyadh S131, Khobar, Jeddah S502, Medina S501, Dammam S117, Dhahran S126, Al Ahsa S121, Jubail S119, Tabuk S503, Buraydah S192).
        assertThat(first.merchants()).isEqualTo(12);
        assertThat(first.branches()).isEqualTo(39);
        assertThat(first.cardProducts()).isEqualTo(12);
        assertThat(first.programmes()).isEqualTo(2);
        assertThat(first.rejected()).isZero();

        RegistryReport second = service.importRegistry(SeedPaths.DIR).block();
        assertThat(second.branches()).isEqualTo(39);
        // Scoped to the CSVs' own identifiers, so a branch another IT plants for the same merchant cannot move these.
        assertThat(seedBranches()).isEqualTo(39);
        assertThat(seedMerchantsWithABranch()).isEqualTo(12);
        assertThat(seedCardProducts()).isEqualTo(12);
        assertThat(seedProgrammes()).isEqualTo(2);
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
        Files.writeString(
            dir.resolve("card-products.csv"),
            "card_key,issuer,name_en,name_ar,network,type,tier,image_url,source_url,notes\n",
            StandardCharsets.UTF_8
        );
        Files.writeString(
            dir.resolve("membership-programmes.csv"),
            "programme_key,name_en,name_ar,annual_price_sar,affiliate_url,source_url,notes\n",
            StandardCharsets.UTF_8
        );

        RegistryReport report = service.importRegistry(dir).block();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections().getFirst().reasons()).containsExactly("branch has no coordinates");
    }

    @Test
    void rejects_a_branch_row_with_an_unknown_city(@TempDir Path dir) throws Exception {
        String header = "merchant_slug,merchant_name_en,merchant_name_ar,category,branch_key,city,address_en,"
            + "address_ar,latitude,longitude,phone,place_id,hours,source_url\n";
        Files.writeString(
            dir.resolve("branches.csv"),
            header +
            "atlantis-merchant,Merchant A,,DINING,atlantis-merchant-atlantis-1,Atlantis,Nowhere,,-30.0,20.0,,,,https://example.test/branches\n",
            StandardCharsets.UTF_8
        );
        Files.writeString(
            dir.resolve("card-products.csv"),
            "card_key,issuer,name_en,name_ar,network,type,tier,image_url,source_url,notes\n",
            StandardCharsets.UTF_8
        );
        Files.writeString(
            dir.resolve("membership-programmes.csv"),
            "programme_key,name_en,name_ar,annual_price_sar,affiliate_url,source_url,notes\n",
            StandardCharsets.UTF_8
        );

        RegistryReport report = service.importRegistry(dir).block();
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.rejections().getFirst().reasons()).containsExactly(
            "UNKNOWN_CITY: city 'Atlantis' is not in cities.csv"
        );
    }
}
