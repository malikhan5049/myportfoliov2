package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.CityRegistry.City;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import com.okta.developer.mfg.service.importer.SeedPaths;
import com.okta.developer.mfg.service.importer.SeedPlacement;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.csv.CsvOfferSourceAdapter;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Nearby integration coverage across representative registry cities. Expected CORE keys are derived from the
 * curated {@code offers.csv}/{@code branches.csv} through {@link SeedPlacement} rather than frozen in this class,
 * so a documented floor gap is asserted honestly (national ONLINE CORE offers only, no fabricated nearby rows) and
 * a curated city physically covered by a verified branch asserts its placeable CORE offers.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferNearbyNationalIT {

    private static final int RADIUS_METRES = 10_000;

    private static CityRegistry registry;
    private static List<OfferDraft> coreDrafts;
    private static Set<String> coreKeys;
    private static Map<String, OfferDraft> allDraftsByKey;
    private static List<CsvRow> branchRows;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registryImporter;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @BeforeAll
    static void loadSeed() throws Exception {
        registry = CityRegistry.load(SeedPaths.DIR.resolve("cities.csv"));
        Set<String> coreKeySet = CsvTable
            .read(SeedPaths.DIR.resolve("offers.csv"))
            .rows()
            .stream()
            .filter(row -> "CORE".equals(row.get("dataset_tier").trim()))
            .map(row -> row.get("offer_key").trim())
            .collect(Collectors.toCollection(LinkedHashSet::new));

        List<SourceRow> parsed = new CsvOfferSourceAdapter(SeedPaths.DIR.resolve("offers.csv"), registry)
            .fetch()
            .collectList()
            .block();
        assertThat(parsed).isNotNull();
        Map<String, OfferDraft> validByKey = new LinkedHashMap<>();
        for (SourceRow row : parsed) {
            if (row instanceof SourceRow.Valid valid) {
                validByKey.put(valid.draft().offerKey(), valid.draft());
            }
        }

        coreDrafts = coreKeySet
            .stream()
            .map(key -> {
                OfferDraft draft = validByKey.get(key);
                assertThat(draft).as("CORE row %s parses through the adapter", key).isNotNull();
                return draft;
            })
            .toList();
        coreKeys = Set.copyOf(coreKeySet);
        allDraftsByKey = Map.copyOf(validByKey);
        branchRows = CsvTable.read(SeedPaths.DIR.resolve("branches.csv")).rows();
    }

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        SeedFixture.ensureImported(registryImporter, offers).block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void mecca_medina_and_taif_centres_return_placeable_core_offers_and_filters_work() {
        for (String cityKey : List.of("MECCA", "MEDINA", "TAIF")) {
            City city = registry.byKey(cityKey).orElseThrow();
            String json = getJson(nearbyUri(city, ""));
            assertEcho(json, city);

            List<String> nearbyKeys = strings(json, "$.nearby[*].offerKey");
            List<String> onlineKeys = strings(json, "$.online[*].offerKey");
            List<String> expectedPhysical = placeableKeys(city);
            List<String> expectedOnline = onlineKeys();
            List<String> allNonExpiredOnline = allDraftsByKey.values().stream()
                .filter(draft -> draft.channel() == OfferChannel.ONLINE)
                .filter(draft -> !isExpired(draft))
                .map(OfferDraft::offerKey)
                .toList();
            List<String> allNonExpiredNonOnline = allDraftsByKey.values().stream()
                .filter(draft -> draft.channel() != OfferChannel.ONLINE)
                .filter(draft -> !isExpired(draft))
                .map(OfferDraft::offerKey)
                .toList();

            assertThat(onlineKeys)
                .as("%s online lists the national ONLINE CORE offers", cityKey)
                .containsAll(expectedOnline);
            assertThat(allNonExpiredOnline)
                .as("%s online keys are a subset of eligible ONLINE seed offers", cityKey)
                .containsAll(onlineKeys);
            assertThat(allNonExpiredNonOnline)
                .as("%s nearby keys are a subset of eligible non-ONLINE seed offers", cityKey)
                .containsAll(nearbyKeys);
            assertThat(nearbyKeys)
                .as("%s every placeable physical CORE offer appears nearby", cityKey)
                .containsAll(expectedPhysical);

            if (expectedPhysical.isEmpty()) {
                // Documented gap city (see CoreSeedContractTest.KNOWN_GAPS): there is no verified branch/placeable
                // physical CORE row, so the honest partial response is national ONLINE CORE offers and no nearby rows.
                assertThat(nearbyKeys).as("%s gap city must not fabricate nearby offers", cityKey).isEmpty();
                assertThat(onlineKeys).as("%s gap city still serves national ONLINE CORE offers", cityKey).isNotEmpty();
            } else {
                assertThat(nearbyKeys).as("%s has placeable physical CORE offers", cityKey).isNotEmpty();
            }

            String diningJson = getJson(nearbyUri(city, "&categories=DINING"));
            assertEcho(diningJson, city);
            assertFilteredSubset(
                diningJson,
                city,
                "category",
                OfferCategory.DINING.name(),
                draft -> draft.category() == OfferCategory.DINING
            );

            String programmeJson = getJson(nearbyUri(city, "&eligibilityKind=PROGRAMME"));
            assertEcho(programmeJson, city);
            assertFilteredSubset(
                programmeJson,
                city,
                "eligibilityKind",
                EligibilityKind.PROGRAMME.name(),
                draft -> draft.eligibilityKind() == EligibilityKind.PROGRAMME
            );
        }
    }

    @Test
    void khobar_and_dhahran_centres_each_return_their_own_physical_core_offers() {
        City khobar = registry.byKey("KHOBAR").orElseThrow();
        City dhahran = registry.byKey("DHAHRAN").orElseThrow();

        List<String> expectedKhobar = placeableKeys(khobar);
        List<String> expectedDhahran = placeableKeys(dhahran);
        assertThat(expectedKhobar).as("Khobar has placeable physical CORE offers").isNotEmpty();
        assertThat(expectedDhahran).as("Dhahran has placeable physical CORE offers").isNotEmpty();

        assertOwnCityPhysical(khobar, expectedKhobar);
        assertOwnCityPhysical(dhahran, expectedDhahran);

        List<CsvRow> khobarBranches = branchRows
            .stream()
            .filter(row -> "Khobar".equals(row.get("city").trim()))
            .toList();
        List<CsvRow> dhahranBranches = branchRows
            .stream()
            .filter(row -> "Dhahran".equals(row.get("city").trim()))
            .toList();
        assertThat(khobarBranches).isNotEmpty();
        assertThat(dhahranBranches).isNotEmpty();

        // Matching-city floor rule: Khobar-city branch rows count only for Khobar, Dhahran-city only for Dhahran.
        Map<String, Integer> khobarOnlyCounts = SeedPlacement.physicalCounts(registry, coreDrafts, khobarBranches);
        assertThat(khobarOnlyCounts.get("KHOBAR")).isPositive();
        assertThat(khobarOnlyCounts.get("DHAHRAN")).as("Khobar-city branch rows must not count for Dhahran").isZero();

        Map<String, Integer> dhahranOnlyCounts = SeedPlacement.physicalCounts(registry, coreDrafts, dhahranBranches);
        assertThat(dhahranOnlyCounts.get("DHAHRAN")).isPositive();
        assertThat(dhahranOnlyCounts.get("KHOBAR")).as("Dhahran-city branch rows must not count for Khobar").isZero();

        Map<String, Integer> allCounts = SeedPlacement.physicalCounts(registry, coreDrafts, branchRows);
        assertThat(allCounts.get("KHOBAR")).isPositive();
        assertThat(allCounts.get("DHAHRAN")).isPositive();

        // Merchant-wide Tamimi CORE offers (offer.city null) are placed through a verified branch in the target city.
        assertThat(
            SeedPlacement.physicalCountsForCity(null, null, null, "tamimi-markets", dhahran, khobarBranches, registry)
        )
            .as("Khobar Tamimi branch must not place merchant-wide offers for Dhahran")
            .isFalse();
        assertThat(
            SeedPlacement.physicalCountsForCity(null, null, null, "tamimi-markets", khobar, dhahranBranches, registry)
        )
            .as("Dhahran Tamimi branch must not place merchant-wide offers for Khobar")
            .isFalse();
    }

    private void assertOwnCityPhysical(City city, List<String> expectedPhysical) {
        String json = getJson(nearbyUri(city, ""));
        assertEcho(json, city);
        List<String> nearbyKeys = strings(json, "$.nearby[*].offerKey");
        assertThat(nearbyKeys).as("%s nearby returns CORE physical offers", city.key()).isNotEmpty();
        assertThat(nearbyKeys)
            .as("%s nearby contains at least one CORE physical offer that counts for the city", city.key())
            .containsAnyElementsOf(expectedPhysical);

        List<String> allNonExpiredNonOnline = allDraftsByKey.values().stream()
            .filter(draft -> draft.channel() != OfferChannel.ONLINE)
            .filter(draft -> !isExpired(draft))
            .map(OfferDraft::offerKey)
            .toList();
        assertThat(allNonExpiredNonOnline)
            .as("%s nearby keys are a subset of eligible non-ONLINE seed offers", city.key())
            .containsAll(nearbyKeys);

        Map<String, OfferDraft> byKey = coreDrafts.stream().collect(Collectors.toMap(OfferDraft::offerKey, draft -> draft));
        assertThat(nearbyKeys)
            .as("%s every returned CORE nearby offer counts for the queried city under SeedPlacement", city.key())
            .allSatisfy(key -> {
                OfferDraft draft = byKey.get(key);
                if (draft != null) {
                    assertThat(draft.channel()).isNotEqualTo(OfferChannel.ONLINE);
                    assertThat(SeedPlacement.countsForCity(draft, city, registry, branchRows))
                        .as("%s counts for %s", key, city.key())
                        .isTrue();
                }
            });

        // The nearby endpoint is purely spatial within the radius: a physical row for an adjacent city whose geometry
        // sits inside 10 km may be returned without counting toward the queried city's floor. The matching-city
        // non-cross-count rule is enforced by SeedPlacement and the seed contract, not by this spatial endpoint.
    }

    private void assertFilteredSubset(
        String json,
        City city,
        String field,
        String expectedValue,
        Predicate<OfferDraft> predicate
    ) {
        List<String> nearbyKeys = strings(json, "$.nearby[*].offerKey");
        List<String> onlineKeys = strings(json, "$.online[*].offerKey");

        List<String> expectedNearby = coreDrafts
            .stream()
            .filter(draft -> SeedPlacement.isPlaceableIn(draft, city, registry, branchRows))
            .filter(predicate)
            .map(OfferDraft::offerKey)
            .toList();
        List<String> expectedOnline = coreDrafts
            .stream()
            .filter(draft -> draft.channel() == OfferChannel.ONLINE)
            .filter(draft -> !isExpired(draft))
            .filter(predicate)
            .map(OfferDraft::offerKey)
            .toList();

        List<String> allMatchingNonExpiredNearby = allDraftsByKey.values().stream()
            .filter(draft -> draft.channel() != OfferChannel.ONLINE)
            .filter(draft -> !isExpired(draft))
            .filter(predicate)
            .map(OfferDraft::offerKey)
            .toList();
        List<String> allMatchingNonExpiredOnline = allDraftsByKey.values().stream()
            .filter(draft -> draft.channel() == OfferChannel.ONLINE)
            .filter(draft -> !isExpired(draft))
            .filter(predicate)
            .map(OfferDraft::offerKey)
            .toList();
        assertThat(nearbyKeys).as("%s filtered nearby result must be expected placeable CORE rows", city.key()).containsAll(expectedNearby);
        assertThat(onlineKeys).as("%s filtered online result must be expected ONLINE CORE rows", city.key()).containsAll(expectedOnline);
        assertThat(allMatchingNonExpiredNearby).as("%s filtered nearby keys are a subset of matching seed offers", city.key()).containsAll(nearbyKeys);
        assertThat(allMatchingNonExpiredOnline).as("%s filtered online keys are a subset of matching seed offers", city.key()).containsAll(onlineKeys);
        assertThat(strings(json, "$.nearby[*]." + field)).allMatch(expectedValue::equals);
        assertThat(strings(json, "$.online[*]." + field)).allMatch(expectedValue::equals);
    }

    private String nearbyUri(City city, String extra) {
        return "/api/offers/nearby?lat=" + city.latitude() + "&lon=" + city.longitude() + "&radius=" + RADIUS_METRES + extra;
    }

    private List<String> placeableKeys(City city) {
        return coreDrafts
            .stream()
            .filter(draft -> SeedPlacement.isPlaceableIn(draft, city, registry, branchRows))
            .map(OfferDraft::offerKey)
            .toList();
    }

    private static boolean isExpired(OfferDraft draft) {
        return draft.validTo() != null && draft.validTo().isBefore(java.time.LocalDate.now(java.time.ZoneOffset.UTC));
    }

    private static List<String> onlineKeys() {
        return coreDrafts
            .stream()
            .filter(draft -> draft.channel() == OfferChannel.ONLINE)
            .filter(draft -> !isExpired(draft))
            .map(OfferDraft::offerKey)
            .toList();
    }

    private void assertEcho(String json, City city) {
        assertThat(((Number) JsonPath.read(json, "$.centreLatitude")).doubleValue()).isEqualTo(city.latitude());
        assertThat(((Number) JsonPath.read(json, "$.centreLongitude")).doubleValue()).isEqualTo(city.longitude());
        assertThat(((Number) JsonPath.read(json, "$.radiusMetres")).intValue()).isEqualTo(RADIUS_METRES);
    }

    private String getJson(String uri) {
        return webTestClient
            .get()
            .uri(uri)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    }

    private static List<String> strings(String json, String path) {
        List<?> raw = JsonPath.read(json, path);
        return raw == null ? List.of() : raw.stream().map(String::valueOf).toList();
    }
}
