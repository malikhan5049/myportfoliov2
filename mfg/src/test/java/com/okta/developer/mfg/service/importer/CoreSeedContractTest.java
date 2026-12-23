package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.service.importer.CityRegistry.City;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Derived contract test for the curated CORE seed. Rows are selected from {@code offers.csv} by
 * {@code dataset_tier=CORE} - never by a hand-maintained {@code offer_key} list - and every quota and strict rule is
 * asserted against the CSV content plus the sibling reference files.
 *
 * <p>Nationwide floor: every registry city needs at least 3 servable CORE offers (national {@code ONLINE} rows count
 * for every city) and at least 1 physically placeable CORE offer under {@link SeedPlacement}. A city below either floor
 * must be recorded in {@link #KNOWN_GAPS}; an unrecorded or stale gap fails the test. {@code ONLINE}-only rows have no
 * radius/distance slot (design D19), so they are exempt from the physical-placement requirement.
 */
class CoreSeedContractTest {

    private static final int MIN_TOTAL_CORE_PER_CITY = 3;
    private static final int MIN_PHYSICAL_CORE_PER_CITY = 1;
    // Stricter than CsvOfferSourceAdapter.STATED_DISCOUNT: this quota requires an explicitly stated discount,
    // not BOGO or half-price wording.
    private static final Pattern STATED_DISCOUNT = Pattern.compile("(?i)(%|\\boff\\b|discount)");
    private static final Pattern ARABIC = Pattern.compile("[\\u0600-\\u06FF]");
    private static final Path SEED_CONTRACT = Path.of("../docs/superpowers/specs/2026-12-13-mfg-seed-contract.md");

    record GapException(int verifiedCoreCount, String sourcePlan) {}

    private static final Map<String, GapException> KNOWN_GAPS = createKnownGaps();

    private static Map<String, GapException> createKnownGaps() {
        Map<String, GapException> gaps = new LinkedHashMap<>();
        gaps.put("MECCA", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km); brand store locators and OSM Overpass within 10 km of Mecca centre; published Mecca offer pages for branch-specific CORE rows."));
        gaps.put("TAIF", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (nearest BAE E236 is 22.7 km away); brand store locators and OSM Overpass for Taif; published Taif offer pages for branch-specific CORE rows."));
        gaps.put("QATIF", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no Qatif store; nearest listed store is in Dammam at 8.5 km and cannot count for Qatif); brand store locators and OSM Overpass for Qatif; published Qatif offer pages for branch-specific CORE rows."));
        gaps.put("YANBU", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store); brand store locators and OSM Overpass for Yanbu; published Yanbu offer pages for branch-specific CORE rows."));
        gaps.put("ALULA", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store); brand store locators and OSM Overpass for AlUla; published AlUla offer pages for branch-specific CORE rows."));
        gaps.put("HAIL", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Buraydah s192 at 254.8 km); brand store locators and OSM Overpass for Hail; published Hail offer pages for branch-specific CORE rows."));
        gaps.put("ABHA", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 96.6 km); brand store locators and OSM Overpass for Abha; published Abha offer pages for branch-specific CORE rows."));
        gaps.put("KHAMIS_MUSHAIT", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 113.1 km); brand store locators and OSM Overpass for Khamis Mushait; published Khamis Mushait offer pages for branch-specific CORE rows."));
        gaps.put("JAZAN", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (Jezan optgroup lists only Aramco E273 at 57.7 km from Jazan centre, so no store within 10 km); brand store locators and OSM Overpass for Jazan; published Jazan offer pages for branch-specific CORE rows."));
        gaps.put("NAJRAN", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 191.5 km); brand store locators and OSM Overpass for Najran; published Najran offer pages for branch-specific CORE rows."));
        gaps.put("AL_BAHAH", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E236 at 189.9 km); brand store locators and OSM Overpass for Al Bahah; published Al Bahah offer pages for branch-specific CORE rows."));
        gaps.put("SAKAKA", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E239 at 387.0 km); brand store locators and OSM Overpass for Sakaka; published Sakaka offer pages for branch-specific CORE rows."));
        gaps.put("ARAR", new GapException(9, "Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E239 at 510.9 km); brand store locators and OSM Overpass for Arar; published Arar offer pages for branch-specific CORE rows."));
        return gaps;
    }

    private static CityRegistry registry;
    private static List<OfferDraft> core;
    private static List<CsvRow> branchRows;
    private static Map<String, CsvRow> cardProducts;
    private static Set<String> programmeKeys;

    @BeforeAll
    static void loadSeed() throws Exception {
        registry = CityRegistry.load(SeedPaths.DIR.resolve("cities.csv"));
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
        programmeKeys = CsvTable
            .read(SeedPaths.DIR.resolve("membership-programmes.csv"))
            .rows()
            .stream()
            .map(r -> r.get("programme_key").trim())
            .collect(Collectors.toSet());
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
            if (row.city() != null) {
                assertThat(registry.isValidNameEn(row.city())).as("%s city '%s' must be a cities.csv name_en", row.offerKey(), row.city()).isTrue();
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
    void every_core_row_is_fresh_within_the_seven_day_gate() {
        // Curation is dated in the market's local calendar (Asia/Riyadh), while CI runs in UTC: on a
        // Riyadh morning (UTC still the previous day) a row dated today would otherwise read as "future".
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Riyadh"));
        LocalDate oldestAllowed = today.minusDays(7);
        for (OfferDraft row : core) {
            LocalDate verified = row.lastVerifiedAt();
            assertThat(verified).as("%s last_verified_at", row.offerKey()).isNotNull();
            assertThat(verified.isAfter(today))
                .as("%s last_verified_at %s must not be in the future (today %s)", row.offerKey(), verified, today)
                .isFalse();
            assertThat(verified.isBefore(oldestAllowed))
                .as("%s last_verified_at %s is stale for the 7-day gate (oldest allowed %s)", row.offerKey(), verified, oldestAllowed)
                .isFalse();
        }
    }

    @Test
    void every_registry_city_meets_floor_or_is_a_documented_gap() {
        List<City> cities = registry.cities();
        Map<String, Integer> servable = SeedPlacement.servableCounts(registry, core, branchRows);
        Map<String, Integer> physical = SeedPlacement.physicalCounts(registry, core, branchRows);
        assertThat(floorViolations(cities, servable, physical, KNOWN_GAPS)).isEmpty();
    }

    @Test
    void documented_gap_exceptions_are_accurate_and_necessary() {
        List<City> cities = registry.cities();
        Map<String, Integer> servable = SeedPlacement.servableCounts(registry, core, branchRows);
        Map<String, Integer> physical = SeedPlacement.physicalCounts(registry, core, branchRows);
        for (Map.Entry<String, GapException> entry : KNOWN_GAPS.entrySet()) {
            String key = entry.getKey();
            GapException gap = entry.getValue();
            assertThat(registry.byKey(key)).as("KNOWN_GAPS key %s must resolve in the registry", key).isPresent();
            City city = registry.byKey(key).orElseThrow();
            assertThat(gap.sourcePlan()).as("gap %s sourcePlan", key).isNotBlank();
            int computedServable = servable.getOrDefault(city.key(), 0);
            int computedPhysical = physical.getOrDefault(city.key(), 0);
            assertThat(gap.verifiedCoreCount()).as("gap %s verifiedCoreCount", key).isEqualTo(computedServable);
            assertThat(computedServable < MIN_TOTAL_CORE_PER_CITY || computedPhysical < MIN_PHYSICAL_CORE_PER_CITY)
                .as("gap %s must be necessary: total=%d physical=%d", key, computedServable, computedPhysical)
                .isTrue();
            assertThat(key).as("RIYADH and KHOBAR meet the floor and must not be recorded as gaps").isNotIn("RIYADH", "KHOBAR");
        }
    }

    @Test
    void unrecorded_floor_gap_fails_and_recorded_gap_passes() {
        City city = registry.cities().getFirst();
        List<City> cities = List.of(city);
        Map<String, Integer> servable = Map.of(city.key(), 2);
        Map<String, Integer> physical = Map.of(city.key(), 0);

        List<String> unrecorded = floorViolations(cities, servable, physical, Map.of());
        assertThat(unrecorded).hasSize(1);
        assertThat(unrecorded.getFirst()).contains(city.key());

        assertThat(floorViolations(cities, servable, physical, Map.of(city.key(), new GapException(2, "plan")))).isEmpty();

        List<String> stale = floorViolations(cities, servable, physical, Map.of(city.key(), new GapException(1, "plan")));
        assertThat(stale).hasSize(1);
        assertThat(stale.getFirst()).contains(city.key());
    }

    @Test
    void documented_gap_exceptions_are_listed_in_the_seed_contract() throws Exception {
        String contract = Files.readString(SEED_CONTRACT, StandardCharsets.UTF_8);
        for (Map.Entry<String, GapException> entry : KNOWN_GAPS.entrySet()) {
            String key = entry.getKey();
            String count = String.valueOf(entry.getValue().verifiedCoreCount());
            boolean found = contract
                .lines()
                .map(String::trim)
                .filter(line -> line.startsWith("|") && line.endsWith("|"))
                .map(line -> line.substring(1, line.length() - 1).split("\\|", -1))
                .filter(cells -> cells.length >= 3)
                .anyMatch(cells -> cells[0].trim().replace("`", "").equals(key) && cells[1].trim().equals(count));
            assertThat(found).as("KNOWN_GAPS %s with verified count %s must be on a markdown table row in %s", key, count, SEED_CONTRACT).isTrue();
        }
    }

    @Test
    void khobar_and_dhahran_physical_offers_do_not_cross_count() {
        City dhahran = registry.byKey("DHAHRAN").orElseThrow();
        City khobar = registry.byKey("KHOBAR").orElseThrow();

        assertThat(SeedPlacement.physicalCountsForCity("Khobar", 26.2172, 50.1971, "m", dhahran, List.of(), registry)).isFalse();
        assertThat(SeedPlacement.physicalCountsForCity("Khobar", 26.2172, 50.1971, "m", khobar, List.of(), registry)).isTrue();

        assertThat(SeedPlacement.physicalCountsForCity(null, null, null, "m", dhahran, List.of(), registry)).isFalse();
        assertThat(SeedPlacement.physicalCountsForCity(null, null, null, "m", khobar, List.of(), registry)).isFalse();

        CsvRow khobarBranch = new CsvRow(
            1,
            Map.of(
                "merchant_slug",
                "m",
                "city",
                "Khobar",
                "latitude",
                "26.2172",
                "longitude",
                "50.1971",
                "source_url",
                "https://example.test/branches/khobar"
            )
        );
        assertThat(SeedPlacement.physicalCountsForCity(null, null, null, "m", dhahran, List.of(khobarBranch), registry)).isFalse();
        assertThat(SeedPlacement.physicalCountsForCity(null, null, null, "m", khobar, List.of(khobarBranch), registry)).isTrue();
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
            .filter(row -> SeedPlacement.placeableCity(row, registry, branchRows).isPresent())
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
    void every_physical_core_row_is_placeable_in_a_registry_city() {
        for (OfferDraft row : core) {
            if (row.channel() == OfferChannel.ONLINE) {
                continue;
            }
            assertThat(SeedPlacement.placeableCity(row, registry, branchRows))
                .as("%s must be placeable in a registry city", row.offerKey())
                .isPresent();
        }
    }

    static List<String> floorViolations(
        List<City> cities,
        Map<String, Integer> servable,
        Map<String, Integer> physical,
        Map<String, GapException> gaps
    ) {
        List<String> violations = new ArrayList<>();
        for (City city : cities) {
            int servableCount = servable.getOrDefault(city.key(), 0);
            int physicalCount = physical.getOrDefault(city.key(), 0);
            GapException gap = gaps.get(city.key());
            boolean meetsTotal = servableCount >= MIN_TOTAL_CORE_PER_CITY;
            boolean meetsPhysical = physicalCount >= MIN_PHYSICAL_CORE_PER_CITY;
            if (!meetsTotal || !meetsPhysical) {
                if (gap == null) {
                    violations.add(
                        "UNRECORDED_GAP: city " +
                        city.key() +
                        " has " +
                        servableCount +
                        " servable CORE offers and " +
                        physicalCount +
                        " physical CORE offers; requires >= " +
                        MIN_TOTAL_CORE_PER_CITY +
                        " total and >= " +
                        MIN_PHYSICAL_CORE_PER_CITY +
                        " physical"
                    );
                } else if (gap.verifiedCoreCount() != servableCount) {
                    violations.add(
                        "STALE_GAP: city " +
                        city.key() +
                        " gap records verifiedCoreCount " +
                        gap.verifiedCoreCount() +
                        " but computed servable count is " +
                        servableCount
                    );
                }
            } else if (gap != null) {
                violations.add(
                    "STALE_GAP: city " +
                    city.key() +
                    " meets the floor (" +
                    servableCount +
                    " servable, " +
                    physicalCount +
                    " physical) and must not appear in KNOWN_GAPS"
                );
            }
        }
        return violations;
    }
}
