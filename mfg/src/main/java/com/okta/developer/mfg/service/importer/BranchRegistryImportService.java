package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Imports the curated reference data - {@code branches.csv}, {@code card-products.csv} and
 * {@code membership-programmes.csv} - from one directory, in that order, so an offer imported afterwards can point
 * at a branch. Rows are processed sequentially with {@code concatMap}; a row that fails validation becomes a
 * {@link RowRejection} and is not persisted.
 */
@Service
public class BranchRegistryImportService {

    /** The price in {@code membership-programmes.csv} is an annual one, so the renewal period is fixed. */
    private static final String ANNUAL = "ANNUAL";

    private final BranchRegistryService registry;
    private final CityRegistry cities;

    public BranchRegistryImportService(BranchRegistryService registry, CityRegistry cities) {
        this.registry = registry;
        this.cities = cities;
    }

    public Mono<RegistryReport> importRegistry(Path directory) {
        return Mono.defer(() -> {
            try {
                List<CsvRow> branches = readRows(directory.resolve("branches.csv"));
                List<CsvRow> cardProducts = readRows(directory.resolve("card-products.csv"));
                List<CsvRow> programmes = readRows(directory.resolve("membership-programmes.csv"));
                Tally tally = new Tally();
                return importBranches(branches, tally)
                    .then(importCardProducts(cardProducts, tally))
                    .then(importProgrammes(programmes, tally))
                    .then(Mono.fromSupplier(tally::toReport));
            } catch (IOException e) {
                return Mono.error(new UncheckedIOException("could not read the reference data in " + directory, e));
            }
        });
    }

    private Mono<Void> importBranches(List<CsvRow> rows, Tally tally) {
        return Flux.fromIterable(rows).concatMap(row -> importBranch(row, tally)).then();
    }

    private Mono<Void> importBranch(CsvRow row, Tally tally) {
        List<String> reasons = new ArrayList<>();
        String slug = trimmed(row.get("merchant_slug"));
        String nameEn = trimmed(row.get("merchant_name_en"));
        String branchKey = trimmed(row.get("branch_key"));
        String city = trimmed(row.get("city"));
        OfferCategory category = parseCategory(trimmed(row.get("category")), reasons);
        Double latitude = parseDecimal(row.get("latitude"), "latitude", reasons);
        Double longitude = parseDecimal(row.get("longitude"), "longitude", reasons);
        if (slug == null) {
            reasons.add("merchant_slug is required");
        }
        if (nameEn == null) {
            reasons.add("merchant_name_en is required");
        }
        if (latitude == null || longitude == null || city == null) {
            reasons.add("branch has no coordinates");
        }
        if (city != null && !cities.isValidNameEn(city)) {
            reasons.add("UNKNOWN_CITY: city '" + city + "' is not in cities.csv");
        }
        if (!reasons.isEmpty()) {
            tally.rejected(row.rowNumber(), branchKey, reasons);
            return Mono.empty();
        }

        MerchantFacts merchant = new MerchantFacts(slug, nameEn, trimmed(row.get("merchant_name_ar")), category, trimmed(row.get("phone")), null, null);
        String addressEn = trimmed(row.get("address_en"));
        String addressAr = trimmed(row.get("address_ar"));
        String placeId = trimmed(row.get("place_id"));
        String hours = trimmed(row.get("hours"));
        return registry
            .upsertMerchant(merchant)
            .flatMap(merchantId -> {
                tally.merchant(slug);
                return registry.upsertBranch(new BranchFacts(merchantId, city, addressEn, addressAr, latitude, longitude, placeId, hours, null));
            })
            .doOnNext(branchId -> tally.branches++)
            .then();
    }

    private Mono<Void> importCardProducts(List<CsvRow> rows, Tally tally) {
        return Flux
            .fromIterable(rows)
            .concatMap(row -> {
                List<String> reasons = new ArrayList<>();
                String cardKey = trimmed(row.get("card_key"));
                String issuer = trimmed(row.get("issuer"));
                String name = trimmed(row.get("name_en"));
                if (cardKey == null) {
                    reasons.add("card_key is required");
                }
                if (issuer == null) {
                    reasons.add("issuer is required");
                }
                if (name == null) {
                    reasons.add("name_en is required");
                }
                if (!reasons.isEmpty()) {
                    tally.rejected(row.rowNumber(), cardKey, reasons);
                    return Mono.<Void>empty();
                }
                return registry
                    .upsertCardProduct(
                        issuer,
                        name,
                        trimmed(row.get("network")),
                        trimmed(row.get("type")),
                        trimmed(row.get("tier")),
                        trimmed(row.get("image_url"))
                    )
                    .doOnNext(id -> tally.cardProducts++)
                    .then();
            })
            .then();
    }

    private Mono<Void> importProgrammes(List<CsvRow> rows, Tally tally) {
        return Flux
            .fromIterable(rows)
            .concatMap(row -> {
                List<String> reasons = new ArrayList<>();
                String programmeKey = trimmed(row.get("programme_key"));
                String name = trimmed(row.get("name_en"));
                BigDecimal price = parsePrice(row.get("annual_price_sar"), reasons);
                if (programmeKey == null) {
                    reasons.add("programme_key is required");
                }
                if (name == null) {
                    reasons.add("name_en is required");
                }
                if (!reasons.isEmpty()) {
                    tally.rejected(row.rowNumber(), programmeKey, reasons);
                    return Mono.<Void>empty();
                }
                return registry
                    .upsertProgramme(name, price, ANNUAL, trimmed(row.get("affiliate_url")))
                    .doOnNext(id -> tally.programmes++)
                    .then();
            })
            .then();
    }

    private static List<CsvRow> readRows(Path path) throws IOException {
        return Files.exists(path) ? CsvTable.read(path).rows() : List.of();
    }

    private static OfferCategory parseCategory(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return OfferCategory.valueOf(value);
        } catch (IllegalArgumentException e) {
            reasons.add("unknown category '" + value + "'");
            return null;
        }
    }

    private static Double parseDecimal(String value, String column, List<String> reasons) {
        String trimmed = value == null ? null : value.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            return null;
        }
        try {
            return Double.valueOf(trimmed);
        } catch (NumberFormatException e) {
            reasons.add("'" + trimmed + "' is not a valid decimal");
            return null;
        }
    }

    private static BigDecimal parsePrice(String value, List<String> reasons) {
        String trimmed = value == null ? null : value.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(trimmed);
        } catch (NumberFormatException e) {
            reasons.add("'" + trimmed + "' is not a valid decimal");
            return null;
        }
    }

    private static String trimmed(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static final class Tally {

        private final Set<String> merchantSlugs = new LinkedHashSet<>();
        private final List<RowRejection> rejections = new ArrayList<>();
        private int branches;
        private int cardProducts;
        private int programmes;

        void merchant(String slug) {
            merchantSlugs.add(slug);
        }

        void rejected(int rowNumber, String key, List<String> reasons) {
            rejections.add(new RowRejection(rowNumber, key, List.copyOf(reasons)));
        }

        RegistryReport toReport() {
            return new RegistryReport(
                merchantSlugs.size(),
                branches,
                cardProducts,
                programmes,
                rejections.size(),
                List.copyOf(rejections)
            );
        }
    }
}
