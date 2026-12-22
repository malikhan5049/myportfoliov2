package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.service.importer.CityRegistry.City;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CityRegistryTest {

    private static final List<String> APPROVED_KEYS = List.of(
        "RIYADH",
        "JEDDAH",
        "MECCA",
        "MEDINA",
        "TAIF",
        "DAMMAM",
        "KHOBAR",
        "DHAHRAN",
        "AL_AHSA",
        "JUBAIL",
        "QATIF",
        "YANBU",
        "ALULA",
        "TABUK",
        "BURAYDAH",
        "HAIL",
        "ABHA",
        "KHAMIS_MUSHAIT",
        "JAZAN",
        "NAJRAN",
        "AL_BAHAH",
        "SAKAKA",
        "ARAR"
    );

    private static final String HEADER = "city_key,name_en,name_ar,latitude,longitude,region";

    private static CityRegistry registry() {
        return CityRegistry.load(SeedPaths.DIR.resolve("cities.csv"));
    }

    @Test
    void loads_the_23_approved_cities_in_registry_order() {
        CityRegistry registry = registry();
        assertThat(registry.cities()).hasSize(23);
        assertThat(registry.cities()).extracting(City::key).containsExactlyElementsOf(APPROVED_KEYS);
    }

    @Test
    void keys_and_english_names_are_unique() {
        CityRegistry registry = registry();
        assertThat(registry.cities()).extracting(City::key).doesNotHaveDuplicates();
        assertThat(registry.cities()).extracting(City::nameEn).doesNotHaveDuplicates();
    }

    @Test
    void every_city_has_required_text_and_saudi_coordinates() {
        for (City city : registry().cities()) {
            assertThat(city.nameEn()).as("nameEn of %s", city.key()).isNotBlank();
            assertThat(city.nameAr()).as("nameAr of %s", city.key()).isNotBlank();
            assertThat(city.region()).as("region of %s", city.key()).isNotBlank();
            assertThat(city.latitude()).as("latitude of %s", city.key()).isBetween(16d, 33d);
            assertThat(city.longitude()).as("longitude of %s", city.key()).isBetween(34d, 56d);
        }
    }

    @Test
    void looks_up_mecca_by_key_with_its_coordinates() {
        City mecca = registry().byKey("MECCA").orElseThrow();
        assertThat(mecca.nameEn()).isEqualTo("Mecca");
        assertThat(mecca.latitude()).isEqualTo(21.3891);
        assertThat(mecca.longitude()).isEqualTo(39.8579);
    }

    @Test
    void looks_up_english_names_exactly_after_trimming() {
        CityRegistry registry = registry();
        assertThat(registry.byNameEn("Khobar")).map(City::key).contains("KHOBAR");
        assertThat(registry.byNameEn("  Khobar  ")).map(City::key).contains("KHOBAR");
        assertThat(registry.isValidNameEn("Khobar")).isTrue();
    }

    @Test
    void rejects_unknown_and_wrong_case_city_names() {
        CityRegistry registry = registry();
        assertThat(registry.isValidNameEn("Atlantis")).isFalse();
        assertThat(registry.isValidNameEn("riyadh")).isFalse();
        assertThat(registry.byNameEn("Atlantis")).isEmpty();
    }

    @Test
    void classpath_load_reads_the_shipped_registry() {
        assertThat(CityRegistry.load().cities()).hasSize(23);
    }

    @Test
    void rejects_a_duplicate_city_key_naming_the_duplicate(@TempDir Path tempDir) throws Exception {
        Path csv = tempDir.resolve("cities.csv");
        Files.writeString(
            csv,
            HEADER +
            "\nRIYADH,Riyadh,الرياض,24.7136,46.6753,Riyadh" +
            "\nRIYADH,Riyadh Two,الرياض,24.7136,46.6753,Riyadh\n",
            StandardCharsets.UTF_8
        );
        assertThatThrownBy(() -> CityRegistry.load(csv))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("RIYADH");
    }

    @Test
    void rejects_a_duplicate_english_name(@TempDir Path tempDir) throws Exception {
        Path csv = tempDir.resolve("cities.csv");
        Files.writeString(
            csv,
            HEADER +
            "\nKHOBAR,Khobar,الخبر,26.2172,50.1971,Eastern Province" +
            "\nKHOBAR_TWO,Khobar,الخبر,26.2172,50.1971,Eastern Province\n",
            StandardCharsets.UTF_8
        );
        assertThatThrownBy(() -> CityRegistry.load(csv)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Khobar");
    }

    @Test
    void rejects_a_missing_required_column(@TempDir Path tempDir) throws Exception {
        Path csv = tempDir.resolve("cities.csv");
        Files.writeString(csv, "city_key,name_en,latitude,longitude\nRIYADH,Riyadh,24.7136,46.6753\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> CityRegistry.load(csv)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejects_blank_cells_and_invalid_coordinates(@TempDir Path tempDir) throws Exception {
        Path blank = tempDir.resolve("blank.csv");
        Files.writeString(blank, HEADER + "\nRIYADH,,الرياض,24.7136,46.6753,Riyadh\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> CityRegistry.load(blank)).isInstanceOf(IllegalArgumentException.class);

        Path nonNumeric = tempDir.resolve("non-numeric.csv");
        Files.writeString(nonNumeric, HEADER + "\nRIYADH,Riyadh,الرياض,abc,46.6753,Riyadh\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> CityRegistry.load(nonNumeric)).isInstanceOf(IllegalArgumentException.class);

        Path outOfRange = tempDir.resolve("out-of-range.csv");
        Files.writeString(outOfRange, HEADER + "\nRIYADH,Riyadh,الرياض,60.0,46.6753,Riyadh\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> CityRegistry.load(outOfRange)).isInstanceOf(IllegalArgumentException.class);
    }
}
