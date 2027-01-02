package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.BrandAliasRow;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.BrandRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.io.IOException;
import java.io.StringReader;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class BrandReferenceImportIT {

    @Autowired
    BrandReferenceImportService service;

    @Autowired
    BrandRepository brands;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    @Test
    void import_bundled_seeds_lulu_and_top_brands_idempotently() {
        BrandReferenceImportReport first = service.importBundled().block();
        assertThat(first).isNotNull();
        assertThat(first.brands()).isEqualTo(20);
        assertThat(first.aliases()).isGreaterThanOrEqualTo(40);

        List<BrandRow> brandsAfterFirst = brands.findAllBrands().collectList().block();
        List<BrandAliasRow> aliasesAfterFirst = brands.findAllAliases().collectList().block();
        assertThat(brandsAfterFirst).hasSize(first.brands());
        assertThat(aliasesAfterFirst).hasSize(first.aliases());

        BrandReferenceImportReport second = service.importBundled().block();
        assertThat(second).isEqualTo(first);
        assertThat(brands.findAllBrands().collectList().block()).hasSize(first.brands());
        assertThat(brands.findAllAliases().collectList().block()).hasSize(first.aliases());

        Optional<BrandRow> lulu = brands.findBrand("lulu").block();
        assertThat(lulu).isPresent();
        assertThat(lulu.get().canonicalNameEn()).isEqualTo("LuLu");
        assertThat(lulu.get().canonicalNameAr()).isEqualTo("لولو");
        assertThat(lulu.get().categoryCode()).isEqualTo("food_drink.grocery");
        assertThat(lulu.get().active()).isTrue();

        List<BrandAliasRow> aliases = brands.findAllAliases().collectList().block();
        assertThat(aliases)
            .anySatisfy(alias -> {
                assertThat(alias.brandKey()).isEqualTo("lulu");
                assertThat(alias.aliasNorm()).isEqualTo("لولو");
                assertThat(alias.locale()).isEqualTo("ar");
                assertThat(alias.matchType()).isEqualTo("EXACT");
                assertThat(alias.priority()).isEqualTo(10);
            });
        assertThat(aliases)
            .anySatisfy(alias -> {
                assertThat(alias.brandKey()).isEqualTo("lulu");
                assertThat(alias.aliasNorm()).isEqualTo("lulu");
                assertThat(alias.locale()).isEqualTo("en");
                assertThat(alias.matchType()).isEqualTo("EXACT");
                assertThat(alias.priority()).isEqualTo(10);
            });
        assertThat(aliases).isSortedAccordingTo(Comparator.comparingInt(BrandAliasRow::priority));

        Set<String> categoryCodes = brandsAfterFirst
            .stream()
            .map(BrandRow::categoryCode)
            .filter(code -> code != null && !code.isBlank())
            .collect(Collectors.toSet());
        assertThat(categoryCodes).isNotEmpty();
        for (String code : categoryCodes) {
            Boolean exists = db
                .sql("SELECT EXISTS (SELECT 1 FROM taxonomy_term WHERE code = :code AND dimension = 'DOMAIN' AND active = true)")
                .bind("code", code)
                .map((row, md) -> Boolean.TRUE.equals(row.get(0, Boolean.class)))
                .one()
                .block();
            assertThat(exists).as("DOMAIN term %s", code).isTrue();
        }

        assertThat(brands.findBrand("no-such-brand").block()).isEmpty();
    }

    @Test
    void import_bundled_normalizes_aliases_and_maps_lulu_hypermarket() {
        service.importBundled().block();

        List<BrandAliasRow> aliases = brands.findAllAliases().collectList().block();
        assertThat(aliases).isNotNull();
        assertThat(aliases)
            .anySatisfy(alias -> {
                assertThat(alias.brandKey()).isEqualTo("lulu");
                assertThat(alias.aliasNorm()).isEqualTo("lulu hypermarket");
                assertThat(alias.locale()).isEqualTo("en");
                assertThat(alias.matchType()).isEqualTo("EXACT");
                assertThat(alias.priority()).isEqualTo(20);
            });
        assertThat(aliases)
            .anySatisfy(alias -> {
                assertThat(alias.brandKey()).isEqualTo("mcdonalds");
                assertThat(alias.aliasNorm()).isEqualTo("mcdonalds");
                assertThat(alias.locale()).isEqualTo("en");
            });
        assertThat(aliases)
            .anySatisfy(alias -> {
                assertThat(alias.brandKey()).isEqualTo("shein");
                assertThat(alias.aliasNorm()).isEqualTo("شي ان");
                assertThat(alias.locale()).isEqualTo("ar");
            });
        assertThat(aliases).allSatisfy(alias -> assertThat(alias.aliasNorm()).isEqualTo(BrandNormalizer.normalize(alias.aliasNorm())));
    }

    @Test
    void import_rejects_unknown_domain_category_code_without_writing() throws IOException {
        CsvTable brandsTable = CsvTable.read(
            new StringReader("brand_key,canonical_name_en,canonical_name_ar,category_code,active\nprobe,Probe,بروب,not.a.domain,true\n")
        );
        CsvTable aliasesTable = CsvTable.read(
            new StringReader("brand_key,alias,locale,match_type,priority\nprobe,Probe,en,EXACT,10\n")
        );

        assertThatThrownBy(() -> service.importTables(brandsTable, aliasesTable).block())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("not.a.domain");
        assertThat(brands.findBrand("probe").block()).isEmpty();
    }

    @Test
    void import_rejects_alias_referencing_unknown_brand() throws IOException {
        CsvTable brandsTable = CsvTable.read(
            new StringReader("brand_key,canonical_name_en,canonical_name_ar,category_code,active\nprobe,Probe,بروب,food_drink.grocery,true\n")
        );
        CsvTable aliasesTable = CsvTable.read(
            new StringReader("brand_key,alias,locale,match_type,priority\nmissing-brand,Missing,en,EXACT,10\n")
        );

        assertThatThrownBy(() -> service.importTables(brandsTable, aliasesTable).block())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("missing-brand");
        assertThat(brands.findBrand("probe").block()).isEmpty();
    }

    @Test
    void import_rejects_blank_category_code_without_writing() throws IOException {
        CsvTable brandsTable = CsvTable.read(
            new StringReader("brand_key,canonical_name_en,canonical_name_ar,category_code,active\nprobe,Probe,بروب,,true\n")
        );
        CsvTable aliasesTable = CsvTable.read(
            new StringReader("brand_key,alias,locale,match_type,priority\nprobe,Probe,en,EXACT,10\n")
        );

        assertThatThrownBy(() -> service.importTables(brandsTable, aliasesTable).block())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("category_code")
            .hasMessageContaining("row 1");
        assertThat(brands.findBrand("probe").block()).isEmpty();
    }

    @Test
    void import_rejects_blank_category_code_on_a_later_row_and_reports_its_row_number() throws IOException {
        CsvTable brandsTable = CsvTable.read(
            new StringReader(
                "brand_key,canonical_name_en,canonical_name_ar,category_code,active\n" +
                    "first,First,الأول,food_drink.grocery,true\n" +
                    "second,Second,الثاني,,true\n"
            )
        );
        CsvTable aliasesTable = CsvTable.read(
            new StringReader("brand_key,alias,locale,match_type,priority\nfirst,First,en,EXACT,10\nsecond,Second,en,EXACT,10\n")
        );

        assertThatThrownBy(() -> service.importTables(brandsTable, aliasesTable).block())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("category_code")
            .hasMessageContaining("row 2");
        assertThat(brands.findBrand("first").block()).isEmpty();
        assertThat(brands.findBrand("second").block()).isEmpty();
        assertThat(brands.findAllBrands().collectList().block()).isEmpty();
    }
}