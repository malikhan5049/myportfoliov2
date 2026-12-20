package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Derived contract test for the curated CORE seed. Rows are selected from {@code offers.csv} by
 * {@code dataset_tier=CORE} — never by a hand-maintained {@code offer_key} list — and every quota and strict rule is
 * asserted against the CSV content plus the sibling reference files.
 *
 * <p>Placeability applies only to physical rows ({@code IN_STORE} or {@code BOTH}); an {@code ONLINE}-only row has no
 * radius/distance slot (design D19), so it is exempt from the merchant-branch requirement.
 */
class CoreSeedContractTest {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final double KHOBAR_LAT = 26.2172;
    private static final double KHOBAR_LON = 50.1971;
    private static final double MAX_DISTANCE_M = 10_000d;
    // Stricter than CsvOfferSourceAdapter.STATED_DISCOUNT: this quota requires an explicitly stated discount,
    // not BOGO or half-price wording.
    private static final Pattern STATED_DISCOUNT = Pattern.compile("(?i)(%|\\boff\\b|discount)");
    private static final Pattern ARABIC = Pattern.compile("[\\u0600-\\u06FF]");

    private static List<OfferDraft> core;
    private static List<CsvRow> branchRows;
    private static Map<String, CsvRow> cardProducts;
    private static Set<String> programmeKeys;

    @BeforeAll
    static void loadSeed() throws Exception {
        CsvTable offers = CsvTable.read(SeedPaths.DIR.resolve("offers.csv"));
        Map<String, OfferDraft> validByKey = new LinkedHashMap<>();
        Map<String, List<String>> rejectedByKey = new LinkedHashMap<>();
        List<SourceRow> parsed = new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv")).fetch().collectList().block();
        assertThat(parsed).isNotNull();
        for (SourceRow row : parsed) {
            if (row instanceof SourceRow.Valid valid) {
                validByKey.put(valid.draft().offerKey(), valid.draft());
            } else if (row instanceof SourceRow.Rejected rejected) {
                rejectedByKey.put(rejected.offerKey(), rejected.reasons());
            }
        }

        List<CsvRow> coreRows = offers.rows().stream().filter(r -> "CORE".equals(r.get("dataset_tier").trim())).toList();
        core = new ArrayList<>();
        for (CsvRow row : coreRows) {
            String key = row.get("offer_key").trim();
            assertThat(rejectedByKey).as("CORE row %s must parse as valid: %s", key, rejectedByKey.get(key)).doesNotContainKey(key);
            OfferDraft draft = validByKey.get(key);
            assertThat(draft).as("CORE row %s parses through the adapter", key).isNotNull();
            assertThat(draft.datasetTier()).isEqualTo(DatasetTier.CORE);
            core.add(draft);
        }

        branchRows = CsvTable.read(SeedPaths.DIR.resolve("branches.csv")).rows();
        cardProducts = new LinkedHashMap<>();
        for (CsvRow row : CsvTable.read(SeedPaths.DIR.resolve("card-products.csv")).rows()) {
            cardProducts.put(row.get("card_key").trim(), row);
        }
        programmeKeys = CsvTable.read(SeedPaths.DIR.resolve("membership-programmes.csv"))
            .rows()
            .stream()
            .map(r -> r.get("programme_key").trim())
            .collect(Collectors.toSet());
    }

    @Test
    void core_row_count_is_between_12_and_15() {
        assertThat(core).hasSizeBetween(12, 15);
    }

    @Test
    void every_core_row_passes_strict_rules_and_reference_keys() {
        for (OfferDraft row : core) {
            assertThat(row.lastVerifiedAt()).as("%s last_verified_at", row.offerKey()).isNotNull();
            assertThat(row.sourceUrl()).as("%s source_url", row.offerKey()).isNotNull();
            assertThat(SourceUrlPolicy.isSpecificOfferPage(row.sourceUrl()))
                .as("%s source_url must be a specific offer page", row.offerKey())
                .isTrue();
            assertThat(row.cardKeys()).as("%s card_keys", row.offerKey()).allSatisfy(k -> assertThat(cardProducts).containsKey(k));
            if (row.programmeKey() != null) {
                assertThat(programmeKeys).as("%s programme_key", row.offerKey()).contains(row.programmeKey());
            }
            if (row.latitude() != null) {
                assertThat(row.city()).as("%s city with coordinates", row.offerKey()).isNotBlank();
            }
            assertScopeTokensResolve(row.cardIssuers(), "issuer", row.offerKey());
            assertScopeTokensResolve(row.cardNetworks(), "network", row.offerKey());
            assertScopeTokensResolve(row.cardTypes(), "type", row.offerKey());
        }
    }

    private static void assertScopeTokensResolve(List<String> tokens, String column, String offerKey) {
        for (String token : tokens) {
            boolean resolved = cardProducts
                .values()
                .stream()
                .anyMatch(p -> p.get(column).trim().toLowerCase(Locale.ROOT).contains(token.trim().toLowerCase(Locale.ROOT)));
            assertThat(resolved).as("%s scope token '%s' must appear in card-products.csv %s", offerKey, token, column).isTrue();
        }
    }

    @Test
    void at_least_five_dining_or_entertainment_core_rows_state_a_discount_on_a_specific_page() {
        long count = core
            .stream()
            .filter(row -> row.category() == OfferCategory.DINING || row.category() == OfferCategory.ENTERTAINMENT)
            .filter(row -> row.titleEn() != null && STATED_DISCOUNT.matcher(row.titleEn()).find())
            .filter(row -> SourceUrlPolicy.isSpecificOfferPage(row.sourceUrl()))
            .count();
        assertThat(count).isGreaterThanOrEqualTo(5);
    }

    @Test
    void at_least_five_core_rows_have_a_price_and_one_has_an_original_price() {
        List<OfferDraft> priced = core.stream().filter(row -> row.priceSar() != null).toList();
        assertThat(priced).hasSizeGreaterThanOrEqualTo(5);
        assertThat(priced.stream().anyMatch(row -> row.originalPriceSar() != null)).isTrue();
    }

    @Test
    void at_least_three_grocery_core_rows_have_a_flyer_url_and_pages() {
        long count = core
            .stream()
            .filter(row -> row.category() == OfferCategory.GROCERY)
            .filter(row -> row.flyerUrl() != null && row.flyerPages() != null && row.flyerPages() > 0)
            .count();
        assertThat(count).isGreaterThanOrEqualTo(3);
    }

    @Test
    void channel_quotas_and_placeability() {
        assertThat(core.stream().filter(row -> row.channel() == OfferChannel.ONLINE).count()).isGreaterThanOrEqualTo(2);
        long placeableInStore = core
            .stream()
            .filter(row -> row.channel() == OfferChannel.IN_STORE)
            .filter(CoreSeedContractTest::isPlaceable)
            .count();
        assertThat(placeableInStore).isGreaterThanOrEqualTo(5);
    }

    @Test
    void eligibility_mix_has_none_programme_and_card_with_scoped_and_product_linked_cards() {
        assertThat(core.stream().filter(row -> row.eligibilityKind() == EligibilityKind.NONE).count()).isGreaterThanOrEqualTo(1);
        assertThat(core.stream().filter(row -> row.eligibilityKind() == EligibilityKind.PROGRAMME).count()).isGreaterThanOrEqualTo(1);
        List<OfferDraft> cardRows = core.stream().filter(row -> row.eligibilityKind() == EligibilityKind.CARD).toList();
        assertThat(cardRows).hasSizeGreaterThanOrEqualTo(1);
        long productLinkedOrScoped = cardRows.stream().filter(row -> !row.cardKeys().isEmpty() || isScoped(row)).count();
        assertThat(productLinkedOrScoped).isGreaterThanOrEqualTo(2);
        assertThat(cardRows.stream().filter(CoreSeedContractTest::isScoped).count()).isGreaterThanOrEqualTo(1);
    }

    private static boolean isScoped(OfferDraft row) {
        return !row.cardIssuers().isEmpty() || !row.cardNetworks().isEmpty() || !row.cardTypes().isEmpty();
    }

    @Test
    void arabic_coverage_and_placeholder_rules() {
        assertThat(core.stream().anyMatch(row -> row.titleAr() != null || row.summaryAr() != null)).isTrue();
        assertThat(core.stream().anyMatch(row -> row.titleAr() == null)).isTrue();
        for (OfferDraft row : core) {
            assertArabicCell(row.offerKey(), "title_ar", row.titleAr(), row.titleEn());
            assertArabicCell(row.offerKey(), "summary_ar", row.summaryAr(), row.summaryEn());
            assertArabicCell(row.offerKey(), "merchant_name_ar", row.merchantNameAr(), row.merchantNameEn());
            assertArabicCell(row.offerKey(), "eligibility_text_ar", row.eligibilityTextAr(), row.eligibilityTextEn());
        }
    }

    private static void assertArabicCell(String offerKey, String column, String value, String english) {
        if (value == null) {
            return;
        }
        assertThat(value.trim()).as("%s %s must not be a literal '?' placeholder", offerKey, column).isNotEqualTo("?");
        assertThat(ARABIC.matcher(value).find()).as("%s %s must contain Arabic characters", offerKey, column).isTrue();
        if (english != null) {
            assertThat(value).as("%s %s must not copy the English cell", offerKey, column).isNotEqualTo(english);
        }
    }

    @Test
    void every_physical_core_row_is_placeable_in_riyadh_or_khobar() {
        for (OfferDraft row : core) {
            if (row.channel() == OfferChannel.ONLINE) {
                continue;
            }
            assertThat(merchantHasBranch(row.merchantSlug()))
                .as("%s merchant_slug %s has a branch row", row.offerKey(), row.merchantSlug())
                .isTrue();
            assertThat(isPlaceable(row)).as("%s is placeable in Riyadh/Khobar", row.offerKey()).isTrue();
        }
    }

    private static boolean merchantHasBranch(String merchantSlug) {
        return branchRows
            .stream()
            .anyMatch(b -> b.get("merchant_slug").trim().equals(merchantSlug) && validCity(b) && coords(b) != null);
    }

    private static boolean isPlaceable(OfferDraft row) {
        if (row.latitude() != null && row.longitude() != null) {
            if (!validCityName(row.city())) {
                return false;
            }
            if (withinRadius(row.latitude(), row.longitude(), row.city())) {
                return true;
            }
            return branchRows
                .stream()
                .filter(b -> b.get("merchant_slug").trim().equals(row.merchantSlug()))
                .filter(b -> b.get("city").trim().equals(row.city()))
                .filter(b -> coords(b) != null)
                .anyMatch(b -> haversine(row.latitude(), row.longitude(), coords(b)[0], coords(b)[1]) <= MAX_DISTANCE_M);
        }
        return branchRows
            .stream()
            .filter(b -> b.get("merchant_slug").trim().equals(row.merchantSlug()))
            .filter(CoreSeedContractTest::validCity)
            .map(CoreSeedContractTest::coords)
            .filter(Objects::nonNull)
            .anyMatch(c -> withinRadius(c[0], c[1], "Riyadh") || withinRadius(c[0], c[1], "Khobar"));
    }

    private static boolean validCityName(String city) {
        return city != null && (city.trim().equals("Riyadh") || city.trim().equals("Khobar"));
    }

    private static boolean validCity(CsvRow branch) {
        return validCityName(branch.get("city"));
    }

    private static double[] coords(CsvRow branch) {
        String lat = branch.get("latitude").trim();
        String lon = branch.get("longitude").trim();
        if (lat.isEmpty() || lon.isEmpty()) {
            return null;
        }
        try {
            return new double[] { Double.parseDouble(lat), Double.parseDouble(lon) };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean withinRadius(double lat, double lon, String city) {
        if (city == null) {
            return false;
        }
        if (city.trim().equals("Riyadh")) {
            return haversine(lat, lon, RIYADH_LAT, RIYADH_LON) <= MAX_DISTANCE_M;
        }
        if (city.trim().equals("Khobar")) {
            return haversine(lat, lon, KHOBAR_LAT, KHOBAR_LON) <= MAX_DISTANCE_M;
        }
        return false;
    }

    private static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double earthRadius = 6_371_000d;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
