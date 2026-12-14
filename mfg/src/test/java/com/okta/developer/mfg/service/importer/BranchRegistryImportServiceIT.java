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
}
