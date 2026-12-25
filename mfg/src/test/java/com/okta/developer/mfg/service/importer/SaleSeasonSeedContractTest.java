package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.net.URI;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SaleSeasonSeedContractTest {

    private static final Path CURATED = Path.of("../docs/superpowers/specs/2026-12-13-mfg-seed/sale-seasons.csv");
    private static final List<String> HEADER = List.of(
        "season_key",
        "name_en",
        "name_ar",
        "start_date",
        "end_date",
        "region",
        "confidence",
        "source_url",
        "last_verified_at",
        "notes"
    );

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
            assertThat(row.get("last_verified_at")).isEqualTo("2026-12-25");
            assertThat(row.get("region")).isEqualTo("KSA");
            assertThat(row.get("confidence")).isIn("HIGH", "MEDIUM", "LOW");
            assertThat(LocalDate.parse(row.get("start_date"))).isBeforeOrEqualTo(LocalDate.parse(row.get("end_date")));
            assertThat(row.get("notes")).isNotBlank();
        }
        assertThat(
            table
                .rows()
                .stream()
                .map(row -> row.get("season_key"))
                .distinct()
                .count()
        ).isEqualTo(7);
    }
}
