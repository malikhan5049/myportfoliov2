package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import com.okta.developer.mfg.service.matching.BrandReferenceImportService;
import com.okta.developer.mfg.service.matching.NearbyGrid;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(
    properties = {
        "mfg.features.nearby-business-matching.enabled=true",
        "mfg.features.taxonomy.enabled=true",
        "mfg.nearby.overpass.enabled=true",
    }
)
class OfferDetailMatchIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final double KHOBAR_LAT = 26.2172;
    private static final double KHOBAR_LON = 50.1971;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BrandReferenceImportService brands;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @Autowired
    NearbyBusinessRepository businessRepository;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        brands.importBundled().block();
        // Every Overpass grid cell touched by the tests is fresh, so cached places are served without a provider call.
        primeOverpassCache(RIYADH_LAT, RIYADH_LON, 10_000);
        primeOverpassCache(RIYADH_LAT, RIYADH_LON, 50_000);
        primeOverpassCache(KHOBAR_LAT, KHOBAR_LON, 10_000);
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    private void primeOverpassCache(double latitude, double longitude, int radiusMetres) {
        List<NearbyGrid.GridCell> cells = NearbyGrid.cellsFor(GeoBox.around(latitude, longitude, radiusMetres));
        Instant now = Instant.now();
        businessRepository.upsertCells("OSM", cells, "FRESH", now, now.plusSeconds(3600), 0, null).block();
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
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Offer " + key,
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
            LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
            "HIGH",
            null,
            null,
            null,
            merchantId,
            branchId
        );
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

    private void tag(Long offerId, String code, boolean primary) {
        db.sql(
            "INSERT INTO offer_taxonomy_term (offer_id, term_code, confidence, derived_by, taxonomy_version, is_primary) " +
                "VALUES (:offerId, :code, 0.900, 'RULES', 1, :primary)"
        )
            .bind("offerId", offerId)
            .bind("code", code)
            .bind("primary", primary)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private Long insertOsmPlace(String nameEn, String brandKey, double latitude, double longitude) {
        Instant now = Instant.now();
        BusinessPlace place = new BusinessPlace(
            null,
            null,
            "N",
            9001L,
            nameEn,
            null,
            "lulu express",
            brandKey,
            "grocery",
            null,
            "OSM address",
            null,
            latitude,
            longitude,
            "OSM",
            null
        );
        businessRepository.upsertOsmPlaces(List.of(place), now, now, now.plusSeconds(3600)).block();
        return db
            .sql("SELECT id FROM business_place WHERE source = 'OSM' AND osm_type = 'N' AND osm_id = 9001")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    @Test
    void detail_with_context_returns_match_anchor_and_distance_for_matched_offer() {
        Long luluMerchant = insertMerchant("detail-match-lulu-branch", "LuLu", "lulu", "https://www.luluhypermarket.com/sa/en");
        insertBranch(luluMerchant, "Riyadh", 24.7121, 46.6732);
        Long offerMerchant = insertMerchant("detail-match-lulu-offers", "LuLu Deals", null, null);
        Long offer = insertOffer("detail-match-lulu-coupon", OfferChannel.ONLINE, offerMerchant, null);
        addBrand(offer, "lulu");
        tag(offer, "food_drink.grocery", true);
        tag(offer, "card_offer", false);

        String json = getJson("/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=" + RIYADH_LON + "&radius=10000");

        Map<String, Object> match = map(JsonPath.read(json, "$.match"));
        assertThat(match).isNotNull();
        assertThat(match.get("method")).isEqualTo("BRAND");
        assertThat(match.get("reasonCode")).isEqualTo("NEARBY_BRAND");
        assertBigDecimal(match.get("confidence"), "0.90");
        assertThat(match.get("restriction")).isEqualTo("NONE");
        Map<String, Object> anchor = map(match.get("anchor"));
        assertThat(anchor).isNotNull();
        assertThat(anchor.get("type")).isEqualTo("BUSINESS");
        assertThat(anchor.get("source")).isEqualTo("INTERNAL");
        assertThat(anchor.get("nameEn")).isEqualTo("LuLu");
        assertThat(JsonPath.<String>read(json, "$.anchorType")).isEqualTo("BUSINESS");
        assertThat((Object) JsonPath.read(json, "$.distanceMetres")).isNotNull();
        assertThat(JsonPath.<String>read(json, "$.brandKey")).isEqualTo("lulu");

        List<Map<String, Object>> terms = JsonPath.read(json, "$.categoryTerms");
        assertThat(terms).extracting(term -> term.get("code")).contains("food_drink.grocery");
        List<String> offerTypes = JsonPath.read(json, "$.offerTypes");
        assertThat(offerTypes).contains("card_offer");
        List<List<String>> paths = JsonPath.read(json, "$.categoryPaths");
        assertThat(paths).isNotEmpty();
    }

    @Test
    void detail_without_context_returns_null_match_and_none_anchor_type() {
        Long luluMerchant = insertMerchant("detail-match-noctx-branch", "LuLu", "lulu", "https://www.luluhypermarket.com/sa/en");
        insertBranch(luluMerchant, "Riyadh", 24.7121, 46.6732);
        Long offerMerchant = insertMerchant("detail-match-noctx-offers", "LuLu Deals", null, null);
        Long offer = insertOffer("detail-match-noctx-coupon", OfferChannel.ONLINE, offerMerchant, null);
        addBrand(offer, "lulu");

        String json = getJson("/api/public/offers/" + offer);

        assertThat((Object) JsonPath.read(json, "$.match")).isNull();
        assertThat(JsonPath.<String>read(json, "$.anchorType")).isEqualTo("NONE");
        assertThat((Object) JsonPath.read(json, "$.distanceMetres")).isNull();
        assertThat(JsonPath.<String>read(json, "$.brandKey")).isEqualTo("lulu");
    }

    @Test
    void detail_with_osm_anchor_preserves_osm_source_for_attribution() {
        Long osmPlaceId = insertOsmPlace("LuLu Express", "lulu", 24.7140, 46.6760);
        Long offerMerchant = insertMerchant("detail-match-osm-offers", "LuLu Express Deals", null, null);
        Long offer = insertOffer("detail-match-osm-lulu", OfferChannel.ONLINE, offerMerchant, null);
        addBrand(offer, "lulu");

        String json = getJson("/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=" + RIYADH_LON + "&radius=10000");

        Map<String, Object> match = map(JsonPath.read(json, "$.match"));
        assertThat(match).isNotNull();
        assertThat(match.get("method")).isEqualTo("BRAND");
        Map<String, Object> anchor = map(match.get("anchor"));
        assertThat(anchor).isNotNull();
        assertThat(anchor.get("type")).isEqualTo("BUSINESS");
        assertThat(anchor.get("source")).isEqualTo("OSM");
        assertThat(anchor.get("nameEn")).isEqualTo("LuLu Express");
        assertThat(anchor.get("businessPlaceId")).isNotNull();
        assertThat(JsonPath.<String>read(json, "$.anchorType")).isEqualTo("BUSINESS");
        assertThat((Object) JsonPath.read(json, "$.distanceMetres")).isNotNull();
        assertThat(osmPlaceId).isNotNull();
    }

    @Test
    void detail_outside_explicit_restriction_returns_null_match_but_200() {
        Long merchant = insertMerchant("detail-match-explicit", "Explicit Store", null, null);
        Long branch = insertBranch(merchant, "Riyadh", 24.7180, 46.6800);
        Long offer = insertOffer("detail-match-explicit-branch", OfferChannel.IN_STORE, merchant, branch);

        String inside = getJson("/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=" + RIYADH_LON + "&radius=10000");
        Map<String, Object> match = map(JsonPath.read(inside, "$.match"));
        assertThat(match).isNotNull();
        assertThat(match.get("method")).isEqualTo("BRANCH");
        assertThat(JsonPath.<String>read(inside, "$.anchorType")).isEqualTo("BRANCH");

        webTestClient
            .get()
            .uri("/api/public/offers/" + offer + "?lat=" + KHOBAR_LAT + "&lon=" + KHOBAR_LON + "&radius=10000")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.offerKey")
            .isEqualTo("detail-match-explicit-branch")
            .jsonPath("$.match")
            .doesNotExist()
            .jsonPath("$.anchorType")
            .isEqualTo("NONE")
            .jsonPath("$.distanceMetres")
            .doesNotExist();
    }

    @Test
    void detail_with_half_or_invalid_context_is_400() {
        Long offerMerchant = insertMerchant("detail-match-invalid-offers", "Invalid Context Offers", null, null);
        Long offer = insertOffer("detail-match-invalid-offer", OfferChannel.ONLINE, offerMerchant, null);

        List<String> invalid = List.of(
            "/api/public/offers/" + offer + "?lat=" + RIYADH_LAT,
            "/api/public/offers/" + offer + "?lon=" + RIYADH_LON,
            "/api/public/offers/" + offer + "?lat=95&lon=" + RIYADH_LON,
            "/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=200",
            "/api/public/offers/" + offer + "?lat=24.7&lon=46.6&radius=-1",
            "/api/public/offers/" + offer + "?lat=abc&lon=46.6"
        );
        for (String uri : invalid) {
            webTestClient.get().uri(uri).exchange().expectStatus().isBadRequest();
        }
    }

    @Test
    void detail_with_large_radius_clamps_to_50_km_for_matching() {
        Long luluMerchant = insertMerchant("detail-match-clamp-branch", "LuLu", "lulu", null);
        insertBranch(luluMerchant, "Riyadh", 24.9, 46.6753);
        Long offerMerchant = insertMerchant("detail-match-clamp-offers", "LuLu Deals", null, null);
        Long offer = insertOffer("detail-match-clamp-coupon", OfferChannel.ONLINE, offerMerchant, null);
        addBrand(offer, "lulu");

        String defaultRadius = getJson("/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=" + RIYADH_LON);
        assertThat(JsonPath.<String>read(defaultRadius, "$.match.method")).isEqualTo("NONE");
        assertThat(JsonPath.<String>read(defaultRadius, "$.anchorType")).isEqualTo("NONE");
        assertThat((Object) JsonPath.read(defaultRadius, "$.distanceMetres")).isNull();

        String clamped = getJson("/api/public/offers/" + offer + "?lat=" + RIYADH_LAT + "&lon=" + RIYADH_LON + "&radius=500000");
        assertThat(JsonPath.<String>read(clamped, "$.match.method")).isEqualTo("BRAND");
        assertThat(JsonPath.<String>read(clamped, "$.anchorType")).isEqualTo("BUSINESS");
        assertThat(JsonPath.<Double>read(clamped, "$.distanceMetres")).isGreaterThan(10_000.0).isLessThan(50_000.0);
    }
}
