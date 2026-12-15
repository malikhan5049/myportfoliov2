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
