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
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferNearbyMatchFlagOffIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753&limit=200";
    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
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

    private Long insertMerchant(String slug, String nameEn) {
        return Fixtures.insertMerchant(db, slug, nameEn, null, "GROCERY", null, null, null, null);
    }

    private Long insertOffer(String key, OfferChannel channel, Long merchantId, Long branchId, String cityKey) {
        Long id = Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Legacy " + key,
            null,
            "Legacy summary " + key,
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

    @Test
    void matching_flag_off_returns_legacy_two_groups_with_null_match_and_empty_unmatched() {
        Long branchMerchant = insertMerchant("flag-off-branch-merchant", "Legacy Branch Store");
        Long branch = Fixtures.insertBranch(db, branchMerchant, "Riyadh", "1 Legacy St", null, null, RIYADH_LAT, RIYADH_LON);
        insertOffer("flag-off-branch-offer", OfferChannel.IN_STORE, branchMerchant, branch, null);

        Long cityMerchant = insertMerchant("flag-off-city-merchant", "Legacy City Store");
        insertOffer("flag-off-city-offer", OfferChannel.IN_STORE, cityMerchant, null, "RIYADH");

        Long onlineMerchant = insertMerchant("flag-off-online-merchant", "Legacy Online Store");
        insertOffer("flag-off-online-offer", OfferChannel.ONLINE, onlineMerchant, null, null);

        Long noCityMerchant = insertMerchant("flag-off-nocity-merchant", "Legacy No City Store");
        insertOffer("flag-off-nocity-offer", OfferChannel.IN_STORE, noCityMerchant, null, null);

        String json = getJson(BASE);

        assertThat(strings(json, "$.nearby[*].offerKey"))
            .containsExactlyInAnyOrder("flag-off-branch-offer", "flag-off-city-offer");
        assertThat(strings(json, "$.online[*].offerKey")).containsExactly("flag-off-online-offer");
        assertThat(strings(json, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(row(json, "nearby", "flag-off-nocity-offer")).isNull();
        assertThat(row(json, "online", "flag-off-nocity-offer")).isNull();
        assertThat(row(json, "unmatched", "flag-off-nocity-offer")).isNull();

        Map<String, Object> branchRow = row(json, "nearby", "flag-off-branch-offer");
        Map<String, Object> cityRow = row(json, "nearby", "flag-off-city-offer");
        Map<String, Object> onlineRow = row(json, "online", "flag-off-online-offer");
        assertThat(branchRow).isNotNull();
        assertThat(cityRow).isNotNull();
        assertThat(onlineRow).isNotNull();

        for (Map<String, Object> offer : List.of(branchRow, cityRow, onlineRow)) {
            assertThat(offer.get("match")).as("match is null for %s", offer.get("offerKey")).isNull();
            assertThat(offer.get("anchorType")).isEqualTo("NONE");
        }
        assertThat(branchRow.get("distanceMetres")).isNotNull();
        assertThat(cityRow.get("distanceMetres")).isNotNull();
        assertThat(cityRow.get("branchCity")).isEqualTo("Riyadh");
        assertThat(onlineRow.get("distanceMetres")).isNull();

        assertThat(JsonPath.<Integer>read(json, "$.total")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(json, "$.returned")).isEqualTo(3);
        assertThat(JsonPath.<Boolean>read(json, "$.hasMore")).isFalse();
        assertThat(JsonPath.<Integer>read(json, "$.nextOffset")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(json, "$.taxonomyVersion")).isZero();
    }
}
