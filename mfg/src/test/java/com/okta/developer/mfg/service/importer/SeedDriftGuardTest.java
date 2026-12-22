package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.service.importer.csv.CsvTable;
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
    void cities_csv_is_present_and_non_empty() throws Exception {
        Path curated = CURATED.resolve("cities.csv");
        Path shipped = SHIPPED.resolve("cities.csv");
        assertThat(curated).exists();
        assertThat(shipped).exists();
        assertThat(Files.size(curated)).isPositive();
        assertThat(Files.size(shipped)).isPositive();
        assertThat(CsvTable.read(curated).rows()).hasSize(23);
        assertThat(CsvTable.read(shipped).rows()).hasSize(23);
    }

    @Test
    void the_offer_file_keeps_the_historical_rows_and_parses_as_a_table() throws Exception {
        Path offers = SHIPPED.resolve("offers.csv");
        assertThat(CsvTable.read(offers).rows()).hasSizeGreaterThanOrEqualTo(56);
        assertThat(Files.readAllLines(offers)).hasSize(CsvTable.read(offers).rows().size() + 1);
    }

    private List<String> fileNames(Path dir) throws Exception {
        try (var stream = Files.list(dir)) {
            return stream.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".csv")).sorted().toList();
        }
    }
}
