package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.BrandAliasRow;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.BrandRow;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Imports the bundled brand registry and alias reference CSVs into {@code brand_registry} and {@code brand_alias}.
 * Every category code must be an active taxonomy {@code DOMAIN} term, aliases are normalised with
 * {@link BrandNormalizer}, brands are upserted before aliases in one transaction and re-importing is idempotent.
 */
@Service
public class BrandReferenceImportService {

    private static final String BRANDS_RESOURCE = "/reference/brands.csv";
    private static final String ALIASES_RESOURCE = "/reference/brand_aliases.csv";
    private static final String DOMAIN_DIMENSION = "DOMAIN";
    private static final List<String> BRAND_COLUMNS = List.of(
        "brand_key",
        "canonical_name_en",
        "canonical_name_ar",
        "category_code",
        "active"
    );
    private static final List<String> ALIAS_COLUMNS = List.of(
        "brand_key",
        "alias",
        "locale",
        "match_type",
        "priority"
    );

    private final BrandRepository brands;
    private final TaxonomyRepository taxonomy;
    private final TransactionalOperator tx;

    public BrandReferenceImportService(BrandRepository brands, TaxonomyRepository taxonomy, TransactionalOperator tx) {
        this.brands = brands;
        this.taxonomy = taxonomy;
        this.tx = tx;
    }

    /** Reads the bundled reference CSVs from the classpath and upserts brands then aliases. */
    public Mono<BrandReferenceImportReport> importBundled() {
        return Mono
            .fromCallable(() -> new BundledTables(readTable(BRANDS_RESOURCE), readTable(ALIASES_RESOURCE)))
            .flatMap(tables -> importTables(tables.brands(), tables.aliases()));
    }

    Mono<BrandReferenceImportReport> importTables(CsvTable brandsTable, CsvTable aliasesTable) {
        return Mono.defer(() -> {
            List<BrandRow> brandRows = parseBrands(brandsTable);
            List<BrandAliasRow> aliasRows = parseAliases(aliasesTable, brandRows);
            Set<String> categoryCodes = brandRows
                .stream()
                .map(BrandRow::categoryCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
            return validateCategoryCodes(categoryCodes).then(
                Mono.defer(() -> {
                    Mono<Void> writes = Flux
                        .fromIterable(brandRows)
                        .concatMap(brands::upsertBrand)
                        .thenMany(Flux.fromIterable(aliasRows).concatMap(brands::upsertAlias))
                        .then();
                    return tx
                        .transactional(writes)
                        .thenReturn(new BrandReferenceImportReport(brandRows.size(), aliasRows.size()));
                })
            );
        });
    }

    private Mono<Void> validateCategoryCodes(Set<String> categoryCodes) {
        if (categoryCodes.isEmpty()) {
            return Mono.empty();
        }
        return Flux
            .fromIterable(categoryCodes)
            .concatMap(code -> {
                if (code == null || code.isBlank()) {
                    return Mono.just(new CategoryCheck("(blank)", false));
                }
                return taxonomy
                    .existsActiveCode(code, DOMAIN_DIMENSION)
                    .map(valid -> new CategoryCheck(code, Boolean.TRUE.equals(valid)));
            })
            .filter(check -> !check.valid())
            .map(CategoryCheck::code)
            .collectList()
            .flatMap(invalid -> {
                if (invalid.isEmpty()) {
                    return Mono.<Void>empty();
                }
                return Mono.error(
                    new IllegalArgumentException(
                        "brands.csv references unknown or inactive DOMAIN category code(s): " + String.join(", ", invalid)
                    )
                );
            });
    }

    private static List<BrandRow> parseBrands(CsvTable table) {
        requireColumns(table, "brands.csv", BRAND_COLUMNS);
        List<BrandRow> rows = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>();
        for (CsvRow row : table.rows()) {
            String key = required("brands.csv", row, "brand_key");
            if (!keys.add(key)) {
                throw new IllegalArgumentException("brands.csv has duplicate brand_key '" + key + "'");
            }
            String nameEn = required("brands.csv", row, "canonical_name_en");
            String nameAr = optional(row, "canonical_name_ar");
            String categoryCode = required("brands.csv", row, "category_code");
            boolean active = parseActive(row);
            rows.add(new BrandRow(key, nameEn, nameAr, categoryCode, active));
        }
        return rows;
    }

    private static List<BrandAliasRow> parseAliases(CsvTable table, List<BrandRow> brandRows) {
        requireColumns(table, "brand_aliases.csv", ALIAS_COLUMNS);
        Set<String> brandKeys = brandRows.stream().map(BrandRow::brandKey).collect(Collectors.toCollection(LinkedHashSet::new));
        List<BrandAliasRow> rows = new ArrayList<>();
        Set<String> identities = new LinkedHashSet<>();
        for (CsvRow row : table.rows()) {
            String brandKey = required("brand_aliases.csv", row, "brand_key");
            if (!brandKeys.contains(brandKey)) {
                throw new IllegalArgumentException(
                    "brand_aliases.csv row " + row.rowNumber() + " references unknown brand_key '" + brandKey + "'"
                );
            }
            String alias = required("brand_aliases.csv", row, "alias");
            String aliasNorm = BrandNormalizer.normalize(alias);
            if (aliasNorm.isEmpty()) {
                throw new IllegalArgumentException(
                    "brand_aliases.csv row " + row.rowNumber() + " normalises alias to empty: '" + alias + "'"
                );
            }
            String locale = required("brand_aliases.csv", row, "locale").toLowerCase(Locale.ROOT);
            String matchType = optional(row, "match_type");
            if (matchType != null) {
                matchType = matchType.toUpperCase(Locale.ROOT);
            }
            int priority = parsePriority(row);
            String identity = brandKey + "|" + aliasNorm + "|" + locale;
            if (!identities.add(identity)) {
                throw new IllegalArgumentException(
                    "brand_aliases.csv has duplicate normalised alias '" +
                        aliasNorm +
                        "' for brand '" +
                        brandKey +
                        "' locale '" +
                        locale +
                        "'"
                );
            }
            rows.add(new BrandAliasRow(brandKey, aliasNorm, locale, matchType, priority));
        }
        return rows;
    }

    private static void requireColumns(CsvTable table, String fileName, List<String> required) {
        List<String> missing = required.stream().filter(column -> !table.headers().contains(column)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException(
                fileName + " is missing required column(s): " + String.join(", ", missing)
            );
        }
    }

    private static String required(String fileName, CsvRow row, String column) {
        String value = row.get(column).trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(fileName + " row " + row.rowNumber() + " has blank " + column);
        }
        return value;
    }

    private static String optional(CsvRow row, String column) {
        String value = row.get(column).trim();
        return value.isEmpty() ? null : value;
    }

    private static boolean parseActive(CsvRow row) {
        String raw = row.get("active").trim();
        if (raw.isEmpty() || "true".equalsIgnoreCase(raw)) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw)) {
            return false;
        }
        throw new IllegalArgumentException(
            "brands.csv row " + row.rowNumber() + " has non-boolean active: '" + raw + "'"
        );
    }

    private static int parsePriority(CsvRow row) {
        String raw = row.get("priority").trim();
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                "brand_aliases.csv row " + row.rowNumber() + " has non-integer priority: '" + raw + "'",
                e
            );
        }
    }

    private static CsvTable readTable(String resource) {
        InputStream stream = BrandReferenceImportService.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IllegalStateException("Missing classpath resource " + resource);
        }
        try (Reader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return CsvTable.read(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read classpath resource " + resource, e);
        }
    }

    private record BundledTables(CsvTable brands, CsvTable aliases) {}

    private record CategoryCheck(String code, boolean valid) {}
}
