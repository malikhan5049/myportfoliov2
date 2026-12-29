package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.CityBoundaryRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.ListSourceAdapter;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
import com.okta.developer.mfg.service.matching.CityBoundaryLoader;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.ObjectMapper;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(properties = { "mfg.features.nearby-business-matching.enabled=true", "mfg.features.taxonomy.enabled=true" })
class OfferNearbyMatchIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753&limit=200";
    private static final double KHOBAR_LAT = 26.2172;
    private static final double KHOBAR_LON = 50.1971;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BrandReferenceImportService brands;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @Autowired
    CityBoundaryRepository boundaries;

    @Autowired
    CityRegistry cities;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    MeterRegistry meterRegistry;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        brands.importBundled().block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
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

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(String json, String group, String offerKey) {
        List<Map<String, Object>> rows = (List<Map<String, Object>>) JsonPath.read(json, "$." + group);
        if (rows == null) {
            return null;
        }
        return rows.stream().filter(map -> offerKey.equals(map.get("offerKey"))).findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value == null ? null : (Map<String, Object>) value;
    }

    private static void assertBigDecimal(Object value, String expected) {
        assertThat(new BigDecimal(String.valueOf(value))).isEqualByComparingTo(expected);
    }

    private Long insertMerchant(String slug, String nameEn, String brandKey, String website) {
        Long id = Fixtures.insertMerchant(db, slug, nameEn, null, "GROCERY", null, website, null, null);
        if (brandKey != null) {
            db.sql("UPDATE merchant SET brand_key = :brandKey WHERE id = :id")
                .bind("brandKey", brandKey)
                .bind("id", id)
                .fetch()
                .rowsUpdated()
                .block();
        }
        return id;
    }

    private Long insertBranch(Long merchantId, String city, double latitude, double longitude) {
        return Fixtures.insertBranch(db, merchantId, city, "Branch address", null, null, latitude, longitude);
    }

    private Long insertOffer(String key, OfferChannel channel, Long merchantId, Long branchId) {
        return insertOffer(key, channel, merchantId, branchId, "Offer " + key, null, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
    }

    private Long insertOffer(
        String key,
        OfferChannel channel,
        Long merchantId,
        Long branchId,
        String title,
        String cityKey,
        LocalDateTime verifiedAt
    ) {
        Long id = Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            title,
            null,
            "Summary " + key,
            null,
            OfferCategory.GROCERY,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            "SAR",
            "https://example.test/offers/" + key,
            verifiedAt,
            "HIGH",
            null,
            null,
            null,
            merchantId,
            branchId
        );
        if (cityKey != null) {
            db.sql("UPDATE offer SET city_key = :cityKey WHERE id = :id")
                .bind("cityKey", cityKey)
                .bind("id", id)
                .fetch()
                .rowsUpdated()
                .block();
        }
        return id;
    }

    private void addBrand(Long offerId, String brandKey) {
        db.sql(
            "INSERT INTO offer_brand (offer_id, brand_key, evidence, confidence) VALUES (:offerId, :brandKey, 'TITLE', 0.850)"
        )
            .bind("offerId", offerId)
            .bind("brandKey", brandKey)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private void addTerm(Long offerId, String termNorm, String termType, int weight) {
        db.sql(
            "INSERT INTO offer_match_term (offer_id, term_norm, term_type, weight, source_field) " +
                "VALUES (:offerId, :termNorm, :termType, :weight, 'title_en')"
        )
            .bind("offerId", offerId)
            .bind("termNorm", termNorm)
            .bind("termType", termType)
            .bind("weight", weight)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private void setOfferFields(Long offerId, String sourceId, LocalDateTime lastObservedAt) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql("UPDATE offer SET source_id = :sourceId, last_observed_at = :lastObservedAt WHERE id = :id")
            .bind("sourceId", sourceId)
            .bind("id", offerId);
        spec = lastObservedAt == null
            ? spec.bindNull("lastObservedAt", LocalDateTime.class)
            : spec.bind("lastObservedAt", lastObservedAt);
        spec.fetch().rowsUpdated().block();
    }

    private Long insertLuluBranchAtRiyadhCentre() {
        Long luluMerchant = insertMerchant("match-it-lulu-branch", "LuLu", "lulu", "https://www.luluhypermarket.com/sa/en");
        return insertBranch(luluMerchant, "Riyadh", 24.7121, 46.6732);
    }

    @Test
    void lulu_coupon_without_branch_appears_nearby_via_brand_match_with_business_anchor() {
        insertLuluBranchAtRiyadhCentre();
        OfferDraft draft = new OfferDraft(
            "match-it-lulu-coupon",
            SourceTier.SEED,
            DatasetTier.BACKGROUND,
            URI.create("https://example.test/offers/match-it-lulu-coupon"),
            LocalDate.now(ZoneOffset.UTC),
            "match-it-lulu-deals",
            "LuLu Deals",
            null,
            OfferCategory.GROCERY,
            OfferChannel.ONLINE,
            "10% off groceries at LuLu",
            null,
            "Fresh milk and rice discount",
            null,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            EligibilityKind.NONE,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            "Eligibility text",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            OfferConfidence.MEDIUM,
            null,
            "SAR",
            "SA",
            "GLOBAL",
            null,
            null,
            null
        );
        assertThat(offers.importOffers(new ListSourceAdapter(List.of(new SourceRow.Valid(1, draft)))).block().created())
            .isEqualTo(1);

        String json = getJson(BASE);

        Map<String, Object> nearby = row(json, "nearby", "match-it-lulu-coupon");
        assertThat(nearby).isNotNull();
        assertThat(row(json, "online", "match-it-lulu-coupon")).isNull();
        Map<String, Object> match = map(nearby.get("match"));
        assertThat(match).isNotNull();
        assertThat(match.get("method")).isEqualTo("BRAND");
        assertThat(match.get("reasonCode")).isEqualTo("NEARBY_BRAND");
        assertBigDecimal(match.get("confidence"), "0.90");
        Map<String, Object> anchor = map(match.get("anchor"));
        assertThat(anchor).isNotNull();
        assertThat(anchor.get("type")).isEqualTo("BUSINESS");
        assertThat(anchor.get("nameEn")).isEqualTo("LuLu");
        assertThat(nearby.get("anchorType")).isEqualTo("BUSINESS");
        assertThat(nearby.get("distanceMetres")).isNotNull();
        assertThat(nearby.get("brandKey")).isEqualTo("lulu");
    }

    @Test
    void unmatched_online_enters_online_and_unmatched_non_online_enters_unmatched_without_anchor() {
        Long merchant = insertMerchant("match-it-unmatched", "Unmatched Merchant", null, null);
        insertOffer("match-it-unmatched-online", OfferChannel.ONLINE, merchant, null);
        insertOffer("match-it-unmatched-instore", OfferChannel.IN_STORE, merchant, null);
        insertOffer("match-it-unmatched-both", OfferChannel.BOTH, merchant, null);
        Long branchOnlyMerchant = insertMerchant("match-it-far-branch", "Far Branch", null, null);
        Long farBranch = insertBranch(branchOnlyMerchant, "Khobar", KHOBAR_LAT, KHOBAR_LON);
        insertOffer("match-it-explicit-branch-far", OfferChannel.IN_STORE, branchOnlyMerchant, farBranch);

        String json = getJson(BASE);

        assertThat(strings(json, "$.nearby[*].offerKey")).isEmpty();
        Map<String, Object> online = row(json, "online", "match-it-unmatched-online");
        assertThat(online).isNotNull();
        assertThat(row(json, "unmatched", "match-it-unmatched-online")).isNull();
        Map<String, Object> onlineMatch = map(online.get("match"));
        assertThat(onlineMatch.get("method")).isEqualTo("NONE");
        assertThat(onlineMatch.get("anchor")).isNull();
        assertThat(online.get("anchorType")).isEqualTo("NONE");
        assertThat(online.get("distanceMetres")).isNull();

        for (String key : List.of("match-it-unmatched-instore", "match-it-unmatched-both")) {
            Map<String, Object> unmatched = row(json, "unmatched", key);
            assertThat(unmatched).as("unmatched group holds %s", key).isNotNull();
            assertThat(row(json, "online", key)).isNull();
            Map<String, Object> match = map(unmatched.get("match"));
            assertThat(match.get("method")).isEqualTo("NONE");
            assertThat(match.get("anchor")).isNull();
            assertThat(unmatched.get("anchorType")).isEqualTo("NONE");
            assertThat(unmatched.get("distanceMetres")).isNull();
        }

        assertThat(row(json, "nearby", "match-it-explicit-branch-far")).isNull();
        assertThat(row(json, "online", "match-it-explicit-branch-far")).isNull();
        assertThat(row(json, "unmatched", "match-it-explicit-branch-far")).isNull();
        assertThat(JsonPath.<Integer>read(json, "$.total")).isEqualTo(3);
    }

    @Test
    void explicit_branch_offer_is_visible_only_inside_that_branch_radius() {
        Long merchant = insertMerchant("match-it-explicit-branch", "Explicit Branch Store", null, null);
        Long riyadhBranch = insertBranch(merchant, "Riyadh", 24.7180, 46.6800);
        insertBranch(merchant, "Khobar", KHOBAR_LAT, KHOBAR_LON);
        insertOffer("match-it-explicit-branch-offer", OfferChannel.IN_STORE, merchant, riyadhBranch);

        String riyadh = getJson(BASE);
        Map<String, Object> nearby = row(riyadh, "nearby", "match-it-explicit-branch-offer");
        assertThat(nearby).isNotNull();
        Map<String, Object> match = map(nearby.get("match"));
        assertThat(match.get("method")).isEqualTo("BRANCH");
        assertThat(match.get("reasonCode")).isEqualTo("EXPLICIT_BRANCH");
        assertBigDecimal(match.get("confidence"), "1.00");
        assertThat(match.get("restriction")).isEqualTo("BRANCH");
        assertThat(nearby.get("anchorType")).isEqualTo("BRANCH");
        assertThat(map(match.get("anchor")).get("type")).isEqualTo("BRANCH");
        assertThat(map(match.get("anchor")).get("source")).isEqualTo("INTERNAL");
        assertThat(nearby.get("distanceMetres")).isNotNull();

        // Khobar has another branch of the same merchant inside its radius, but not the offer's explicit branch.
        String khobar = getJson("/api/offers/nearby?lat=" + KHOBAR_LAT + "&lon=" + KHOBAR_LON + "&limit=200");
        assertThat(strings(khobar, "$.nearby[*].offerKey")).isEmpty();
        assertThat(strings(khobar, "$.online[*].offerKey")).isEmpty();
        assertThat(strings(khobar, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(JsonPath.<Integer>read(khobar, "$.total")).isZero();
    }

    @Test
    void explicit_city_offer_is_visible_inside_city_and_absent_outside_with_boundary_and_fallback() {
        Long merchant = insertMerchant("match-it-city-offer", "City Offer Store", null, null);
        insertOffer("match-it-city-riyadh", OfferChannel.IN_STORE, merchant, null, "Riyadh city offer", "RIYADH", LocalDateTime.now(ZoneOffset.UTC));
        insertOffer("match-it-city-mecca", OfferChannel.IN_STORE, merchant, null, "Mecca city offer", "MECCA", LocalDateTime.now(ZoneOffset.UTC));

        // Boundary missing for both cities first: the 15 km nearest-centre fallback applies and is reported.
        CityRegistry.City mecca = cities.byKey("MECCA").orElseThrow();
        String fallback = getJson("/api/offers/nearby?lat=" + mecca.latitude() + "&lon=" + mecca.longitude() + "&limit=200");
        Map<String, Object> meccaRow = row(fallback, "nearby", "match-it-city-mecca");
        assertThat(meccaRow).isNotNull();
        Map<String, Object> meccaMatch = map(meccaRow.get("match"));
        assertThat(meccaMatch.get("method")).isEqualTo("CITY");
        assertThat(meccaMatch.get("reasonCode")).isEqualTo("CITY_OFFER");
        assertThat(meccaMatch.get("restriction")).isEqualTo("CITY");
        assertThat(meccaMatch.get("restrictionMatch")).isEqualTo("CITY_CENTRE_PROXIMITY");
        assertThat(meccaRow.get("anchorType")).isEqualTo("CITY");
        assertThat(row(fallback, "nearby", "match-it-city-riyadh")).isNull();
        assertThat(row(fallback, "online", "match-it-city-riyadh")).isNull();
        assertThat(row(fallback, "unmatched", "match-it-city-riyadh")).isNull();

        // With the Riyadh boundary loaded, point-in-polygon decides: centre inside, ~2.9 km outside polygon.
        CityBoundaryLoader loader = new CityBoundaryLoader(
            boundaries,
            cities,
            mapper,
            Clock.systemUTC(),
            "/fixtures/offers/city-boundaries-test.geojson"
        );
        assertThat(loader.loadBundled().block()).isEqualTo(1);

        String inside = getJson(BASE);
        Map<String, Object> insideRow = row(inside, "nearby", "match-it-city-riyadh");
        assertThat(insideRow).isNotNull();
        Map<String, Object> insideMatch = map(insideRow.get("match"));
        assertThat(insideMatch.get("method")).isEqualTo("CITY");
        assertThat(insideMatch.get("restrictionMatch")).isNull();
        assertThat(insideRow.get("anchorType")).isIn("CITY", "BUSINESS");

        String outside = getJson("/api/offers/nearby?lat=24.7600&lon=46.6753&limit=200");
        assertThat(row(outside, "nearby", "match-it-city-riyadh")).isNull();
        assertThat(row(outside, "online", "match-it-city-riyadh")).isNull();
        assertThat(row(outside, "unmatched", "match-it-city-riyadh")).isNull();
    }

    @Test
    void product_exact_website_and_product_category_matches_are_anchored_with_expected_confidences() {
        Long laptopMerchant = insertMerchant("match-it-laptop-place", "Jarir Laptop Store", null, null);
        insertBranch(laptopMerchant, "Riyadh", 24.7140, 46.6760);
        Long websiteMerchant = insertMerchant("match-it-website-place", "Hypermarket Branch", null, "https://www.luluhypermarket.com/sa/en");
        insertBranch(websiteMerchant, "Riyadh", 24.7150, 46.6770);
        Long groceryMerchant = insertMerchant("match-it-grocery-place", "Panda Market", "panda", null);
        insertBranch(groceryMerchant, "Riyadh", 24.7160, 46.6780);

        Long offerMerchant = insertMerchant("match-it-product-offers", "Product Offers", null, null);
        Long productOffer = insertOffer("match-it-product-exact", OfferChannel.IN_STORE, offerMerchant, null);
        addTerm(productOffer, "laptop", "PRODUCT", 80);
        Long websiteOfferMerchant = insertMerchant(
            "match-it-website-offers",
            "Website Offers",
            null,
            "https://www.luluhypermarket.com/sa/en"
        );
        insertOffer("match-it-website", OfferChannel.IN_STORE, websiteOfferMerchant, null);
        Long categoryOffer = insertOffer("match-it-product-category", OfferChannel.IN_STORE, offerMerchant, null);
        addTerm(categoryOffer, "milk", "PRODUCT", 80);
        Long keywordOnline = insertOffer("match-it-keyword-online", OfferChannel.ONLINE, offerMerchant, null);
        addTerm(keywordOnline, "weekend", "KEYWORD", 20);
        addTerm(keywordOnline, "sale", "KEYWORD", 20);
        Long keywordNonOnline = insertOffer("match-it-keyword-instore", OfferChannel.IN_STORE, offerMerchant, null);
        addTerm(keywordNonOnline, "weekend", "KEYWORD", 20);
        addTerm(keywordNonOnline, "sale", "KEYWORD", 20);

        String json = getJson(BASE);

        Map<String, Object> productRow = row(json, "nearby", "match-it-product-exact");
        assertThat(productRow).isNotNull();
        Map<String, Object> productMatch = map(productRow.get("match"));
        assertThat(productMatch.get("method")).isEqualTo("PRODUCT_EXACT");
        assertThat(productMatch.get("reasonCode")).isEqualTo("NEARBY_PRODUCT");
        assertBigDecimal(productMatch.get("confidence"), "0.85");
        assertThat(productRow.get("anchorType")).isEqualTo("BUSINESS");
        assertThat(map(productMatch.get("anchor")).get("type")).isEqualTo("BUSINESS");

        Map<String, Object> websiteRow = row(json, "nearby", "match-it-website");
        assertThat(websiteRow).isNotNull();
        Map<String, Object> websiteMatch = map(websiteRow.get("match"));
        assertThat(websiteMatch.get("method")).isEqualTo("WEBSITE");
        assertThat(websiteMatch.get("reasonCode")).isEqualTo("NEARBY_WEBSITE");
        assertBigDecimal(websiteMatch.get("confidence"), "0.80");
        assertThat(websiteRow.get("anchorType")).isEqualTo("BUSINESS");
        assertThat(map(websiteMatch.get("anchor")).get("type")).isEqualTo("BUSINESS");

        Map<String, Object> categoryRow = row(json, "nearby", "match-it-product-category");
        assertThat(categoryRow).isNotNull();
        Map<String, Object> categoryMatch = map(categoryRow.get("match"));
        assertThat(categoryMatch.get("method")).isEqualTo("PRODUCT_CATEGORY");
        assertThat(categoryMatch.get("reasonCode")).isEqualTo("PRODUCT_CATEGORY");
        assertBigDecimal(categoryMatch.get("confidence"), "0.60");
        assertThat(categoryRow.get("anchorType")).isEqualTo("BUSINESS");
        assertThat(map(categoryMatch.get("anchor")).get("type")).isEqualTo("BUSINESS");

        Map<String, Object> keywordOnlineRow = row(json, "online", "match-it-keyword-online");
        assertThat(keywordOnlineRow).isNotNull();
        Map<String, Object> keywordOnlineMatch = map(keywordOnlineRow.get("match"));
        assertThat(keywordOnlineMatch.get("method")).isEqualTo("KEYWORD");
        assertThat(keywordOnlineMatch.get("reasonCode")).isEqualTo("KEYWORD_ONLY");
        assertBigDecimal(keywordOnlineMatch.get("confidence"), "0.20");
        assertThat(keywordOnlineMatch.get("anchor")).isNull();
        assertThat(keywordOnlineRow.get("anchorType")).isEqualTo("NONE");
        assertThat(row(json, "nearby", "match-it-keyword-online")).isNull();

        Map<String, Object> keywordNonOnlineRow = row(json, "unmatched", "match-it-keyword-instore");
        assertThat(keywordNonOnlineRow).isNotNull();
        Map<String, Object> keywordNonOnlineMatch = map(keywordNonOnlineRow.get("match"));
        assertThat(keywordNonOnlineMatch.get("method")).isEqualTo("KEYWORD");
        assertBigDecimal(keywordNonOnlineMatch.get("confidence"), "0.20");
        assertThat(keywordNonOnlineMatch.get("anchor")).isNull();
        assertThat(keywordNonOnlineRow.get("anchorType")).isEqualTo("NONE");
        assertThat(row(json, "nearby", "match-it-keyword-instore")).isNull();
    }

    @Test
    void pagination_stream_is_shared_across_groups_and_global_offset_appends_rows() {
        Long luluMerchant = insertLuluBranchAtRiyadhCentre();
        Long brandOfferMerchant = insertMerchant("match-it-pagination-brands", "Pagination Brands", null, null);
        Long nearbyA = insertOffer("match-it-page-nearby-a", OfferChannel.IN_STORE, brandOfferMerchant, null);
        addBrand(nearbyA, "lulu");
        Long nearbyB = insertOffer("match-it-page-nearby-b", OfferChannel.IN_STORE, brandOfferMerchant, null);
        addBrand(nearbyB, "lulu");
        Long onlineMerchant = insertMerchant("match-it-pagination-online", "Pagination Online", null, null);
        insertOffer("match-it-page-online-a", OfferChannel.ONLINE, onlineMerchant, null);
        insertOffer("match-it-page-online-b", OfferChannel.ONLINE, onlineMerchant, null);
        Long unmatchedMerchant = insertMerchant("match-it-pagination-unmatched", "Pagination Unmatched", null, null);
        insertOffer("match-it-page-unmatched-a", OfferChannel.IN_STORE, unmatchedMerchant, null);
        insertOffer("match-it-page-unmatched-b", OfferChannel.IN_STORE, unmatchedMerchant, null);

        List<String> stream = new ArrayList<>();
        List<String> nextOffsets = List.of("2", "4", "6");
        boolean[] hasMore = { true, true, false };
        for (int pageIndex = 0; pageIndex < 3; pageIndex++) {
            int offset = pageIndex * 2;
            String page = getJson("/api/offers/nearby?lat=24.7136&lon=46.6753&limit=2&offset=" + offset);
            assertThat(JsonPath.<Integer>read(page, "$.total")).isEqualTo(6);
            assertThat(JsonPath.<Integer>read(page, "$.returned")).isEqualTo(2);
            assertThat(JsonPath.<Integer>read(page, "$.nextOffset")).isEqualTo(Integer.parseInt(nextOffsets.get(pageIndex)));
            assertThat(JsonPath.<Boolean>read(page, "$.hasMore")).isEqualTo(hasMore[pageIndex]);
            List<String> nearbyKeys = strings(page, "$.nearby[*].offerKey");
            List<String> onlineKeys = strings(page, "$.online[*].offerKey");
            List<String> unmatchedKeys = strings(page, "$.unmatched[*].offerKey");
            assertThat(nearbyKeys.size() + onlineKeys.size() + unmatchedKeys.size()).isEqualTo(2);
            stream.addAll(nearbyKeys);
            stream.addAll(onlineKeys);
            stream.addAll(unmatchedKeys);
        }
        assertThat(stream)
            .containsExactly(
                "match-it-page-nearby-a",
                "match-it-page-nearby-b",
                "match-it-page-online-a",
                "match-it-page-online-b",
                "match-it-page-unmatched-a",
                "match-it-page-unmatched-b"
            );
        assertThat(stream).doesNotHaveDuplicates();

        String full = getJson("/api/offers/nearby?lat=24.7136&lon=46.6753&limit=6&offset=0");
        List<String> combined = new ArrayList<>();
        combined.addAll(strings(full, "$.nearby[*].offerKey"));
        combined.addAll(strings(full, "$.online[*].offerKey"));
        combined.addAll(strings(full, "$.unmatched[*].offerKey"));
        assertThat(combined).containsExactlyElementsOf(stream);
        assertThat(strings(full, "$.nearby[*].offerKey")).hasSize(2);
        assertThat(strings(full, "$.online[*].offerKey")).hasSize(2);
        assertThat(strings(full, "$.unmatched[*].offerKey")).hasSize(2);
        assertThat(luluMerchant).isNotNull();
    }

    @Test
    void brand_keys_filter_restricts_to_selected_brand() {
        insertLuluBranchAtRiyadhCentre();
        Long brandOfferMerchant = insertMerchant("match-it-brand-filter", "Brand Filter Offers", null, null);
        Long luluOffer = insertOffer("match-it-brand-lulu", OfferChannel.ONLINE, brandOfferMerchant, null);
        addBrand(luluOffer, "lulu");
        Long otherMerchant = insertMerchant("match-it-brand-other", "Other Brand Offers", null, null);
        insertOffer("match-it-brand-none", OfferChannel.ONLINE, otherMerchant, null);

        String filtered = getJson(BASE + "&brandKeys=lulu");
        assertThat(strings(filtered, "$.nearby[*].offerKey")).containsExactly("match-it-brand-lulu");
        assertThat(strings(filtered, "$.online[*].offerKey")).isEmpty();
        assertThat(strings(filtered, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(JsonPath.<Integer>read(filtered, "$.total")).isEqualTo(1);

        String unknown = getJson(BASE + "&brandKeys=not-a-brand");
        assertThat(strings(unknown, "$.nearby[*].offerKey")).isEmpty();
        assertThat(strings(unknown, "$.online[*].offerKey")).isEmpty();
        assertThat(strings(unknown, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(JsonPath.<Integer>read(unknown, "$.total")).isZero();
    }

    @Test
    void freshness_excluded_metric_counts_stale_offers_by_source_with_coalesce_fallback() {
        Long merchant = insertMerchant("match-it-stale", "Stale Merchant", null, null);
        Long stale = insertOffer(
            "match-it-stale-offer",
            OfferChannel.ONLINE,
            merchant,
            null,
            "Offer match-it-stale-offer",
            null,
            // Test profile raises the freshness TTL to 3650 days, so stale means older than that.
            LocalDateTime.now(ZoneOffset.UTC).minusDays(4000)
        );
        setOfferFields(stale, "match-it-stale-source", null);
        double before = freshnessExcludedCount("match-it-stale-source");

        String json = getJson(BASE);
        assertThat(JsonPath.<Integer>read(json, "$.total")).isZero();

        assertThat(freshnessExcludedCount("match-it-stale-source")).isGreaterThan(before);
    }

    private double freshnessExcludedCount(String sourceId) {
        var counter = meterRegistry.find("mfg.offers.freshness.excluded").tag("source", sourceId).counter();
        return counter == null ? 0.0 : counter.count();
    }
}
