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
import com.okta.developer.mfg.service.importer.BranchRegistryImportService;
import com.okta.developer.mfg.service.importer.OfferImportService;
import com.okta.developer.mfg.service.importer.SeedFixture;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferSearchStreamIT {

    private static final String BASE = "/api/offers/nearby?lat=24.7136&lon=46.6753";
    private static final String LONDON = "/api/offers/nearby?lat=51.5074&lon=-0.1278";

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    BranchRegistryImportService registry;

    @Autowired
    OfferImportService offers;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    DatabaseClient db;

    @BeforeEach
    void purgeBefore() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purgeAfter() {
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

    private Map<String, Object> getMap(String uri) {
        return webTestClient
            .get()
            .uri(uri)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {})
            .returnResult()
            .getResponseBody();
    }

    private static List<String> strings(String json, String path) {
        List<?> raw = JsonPath.read(json, path);
        return raw == null ? List.of() : raw.stream().map(String::valueOf).toList();
    }

    private static int intValue(String json, String path) {
        Number value = JsonPath.read(json, path);
        return value == null ? 0 : value.intValue();
    }

    private static boolean booleanValue(String json, String path) {
        Boolean value = JsonPath.read(json, path);
        return Boolean.TRUE.equals(value);
    }

    private Long insertStreamOffer(
        String offerKey,
        OfferChannel channel,
        Long merchantId,
        Long branchId,
        int priority,
        String sourceId,
        LocalDateTime observedAt,
        String dedupeKey
    ) {
        Long id = Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Stream " + offerKey,
            null,
            "Offer summary " + offerKey,
            null,
            OfferCategory.DINING,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            "https://example.test/offers/" + offerKey,
            observedAt,
            "HIGH",
            null,
            null,
            null,
            merchantId,
            branchId
        );
        db.sql(
            "UPDATE offer SET source_priority = :priority, source_id = :sourceId, last_observed_at = :observedAt, " +
                "market_scope = 'GLOBAL', country_code = 'SA', dedupe_key = :dedupeKey WHERE id = :id"
        )
            .bind("priority", priority)
            .bind("sourceId", sourceId)
            .bind("observedAt", observedAt)
            .bind("dedupeKey", dedupeKey)
            .bind("id", id)
            .fetch()
            .rowsUpdated()
            .block();
        return id;
    }

    @Test
    void repo_does_not_limit_before_ranking_and_stream_pages_are_stable_with_total_and_next_offset() {
        Long merchantId = Fixtures.insertMerchant(db, "stream-page-merchant", "Stream Page Merchant", null, "DINING", null, null, null, null);
        LocalDateTime observed = LocalDateTime.now(ZoneOffset.UTC);
        insertStreamOffer("stream-page-a1", OfferChannel.ONLINE, merchantId, null, 10, "source-a", observed.minusMinutes(1), "dp-a1");
        insertStreamOffer("stream-page-a2", OfferChannel.ONLINE, merchantId, null, 11, "source-a", observed.minusMinutes(2), "dp-a2");
        insertStreamOffer("stream-page-b1", OfferChannel.ONLINE, merchantId, null, 20, "source-b", observed.minusMinutes(3), "dp-b1");
        insertStreamOffer("stream-page-c1", OfferChannel.ONLINE, merchantId, null, 30, "source-c", observed.minusMinutes(4), "dp-c1");
        insertStreamOffer("stream-page-c2", OfferChannel.ONLINE, merchantId, null, 31, "source-c", observed.minusMinutes(5), "dp-c2");

        String page0 = getJson(BASE + "&limit=2&offset=0");
        assertThat(intValue(page0, "$.total")).isEqualTo(5);
        assertThat(intValue(page0, "$.returned")).isEqualTo(2);
        assertThat(intValue(page0, "$.nextOffset")).isEqualTo(2);
        assertThat(booleanValue(page0, "$.hasMore")).isTrue();
        assertThat(strings(page0, "$.online[*].offerKey")).containsExactly("stream-page-a1", "stream-page-b1");
        assertThat(strings(page0, "$.nearby[*].offerKey")).isEmpty();
        assertThat(strings(page0, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(getJson(BASE + "&limit=2&offset=0")).isEqualTo(page0);

        String page1 = getJson(BASE + "&limit=2&offset=2");
        assertThat(intValue(page1, "$.total")).isEqualTo(5);
        assertThat(intValue(page1, "$.returned")).isEqualTo(2);
        assertThat(intValue(page1, "$.nextOffset")).isEqualTo(4);
        assertThat(booleanValue(page1, "$.hasMore")).isTrue();
        List<String> keys1 = strings(page1, "$.online[*].offerKey");
        assertThat(keys1).containsExactly("stream-page-c1", "stream-page-a2");
        assertThat(keys1).doesNotContainAnyElementsOf(strings(page0, "$.online[*].offerKey"));

        String page2 = getJson(BASE + "&limit=2&offset=4");
        assertThat(intValue(page2, "$.total")).isEqualTo(5);
        assertThat(intValue(page2, "$.returned")).isEqualTo(1);
        assertThat(intValue(page2, "$.nextOffset")).isEqualTo(5);
        assertThat(booleanValue(page2, "$.hasMore")).isFalse();
        assertThat(strings(page2, "$.online[*].offerKey")).containsExactly("stream-page-c2");

        String beyond = getJson(BASE + "&limit=2&offset=5");
        assertThat(intValue(beyond, "$.returned")).isZero();
        assertThat(booleanValue(beyond, "$.hasMore")).isFalse();
    }

    @Test
    void limit_six_includes_multiple_sources_from_same_day_imports() {
        Long merchantId = Fixtures.insertMerchant(db, "stream-diverse-merchant", "Stream Diverse Merchant", null, "DINING", null, null, null, null);
        LocalDateTime observed = LocalDateTime.now(ZoneOffset.UTC);
        for (String source : List.of("s1", "s2", "s3", "s4")) {
            for (int index = 0; index < 3; index++) {
                insertStreamOffer(
                    "stream-diverse-" + source + "-" + index,
                    OfferChannel.ONLINE,
                    merchantId,
                    null,
                    100,
                    source,
                    observed,
                    "dd-" + source + "-" + index
                );
            }
        }

        String json = getJson(BASE + "&limit=6&offset=0");

        assertThat(intValue(json, "$.total")).isEqualTo(12);
        assertThat(intValue(json, "$.returned")).isEqualTo(6);
        assertThat(intValue(json, "$.nextOffset")).isEqualTo(6);
        assertThat(booleanValue(json, "$.hasMore")).isTrue();
        List<String> sourceIds = strings(json, "$.online[*].sourceId");
        assertThat(sourceIds).hasSize(6);
        Map<String, Long> perSource = sourceIds.stream().collect(Collectors.groupingBy(value -> value, Collectors.counting()));
        assertThat(perSource.values()).allMatch(count -> count <= 2);
        assertThat(perSource).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void page_slicing_partitions_into_nearby_online_unmatched_without_breaking_global_order() {
        SeedFixture.ensureImported(registry, offers).block();

        String full = getJson(BASE + "&limit=200&offset=0");
        List<String> nearbyKeys = strings(full, "$.nearby[*].offerKey");
        List<String> onlineKeys = strings(full, "$.online[*].offerKey");
        assertThat(strings(full, "$.unmatched[*].offerKey")).isEmpty();
        assertThat(nearbyKeys).isNotEmpty();
        assertThat(onlineKeys).isNotEmpty();
        assertThat(strings(full, "$.nearby[*].channel")).allMatch(channel -> !"ONLINE".equals(channel));
        assertThat(strings(full, "$.online[*].channel")).allMatch("ONLINE"::equals);
        assertThat(strings(full, "$.nearby[*].distanceMetres")).isNotEmpty();
        assertThat(nearbyKeys).doesNotContainAnyElementsOf(onlineKeys);
        int total = intValue(full, "$.total");
        assertThat(total).isEqualTo(nearbyKeys.size() + onlineKeys.size());
        assertThat(intValue(full, "$.returned")).isEqualTo(total);
        assertThat(intValue(full, "$.nextOffset")).isEqualTo(total);
        assertThat(booleanValue(full, "$.hasMore")).isFalse();
        assertThat(intValue(full, "$.taxonomyVersion")).isZero();
        assertThat(strings(full, "$.facets.domain[*]")).isEmpty();
        assertThat(strings(full, "$.facets.offerType[*]")).isEmpty();

        List<String> pagedNearby = new ArrayList<>();
        List<String> pagedOnline = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int offset = 0;
        while (true) {
            String page = getJson(BASE + "&limit=7&offset=" + offset);
            assertThat(intValue(page, "$.total")).isEqualTo(total);
            assertThat(strings(page, "$.unmatched[*].offerKey")).isEmpty();
            assertThat(strings(page, "$.nearby[*].channel")).allMatch(channel -> !"ONLINE".equals(channel));
            assertThat(strings(page, "$.online[*].channel")).allMatch("ONLINE"::equals);
            List<String> pageNearby = strings(page, "$.nearby[*].offerKey");
            List<String> pageOnline = strings(page, "$.online[*].offerKey");
            int returned = intValue(page, "$.returned");
            assertThat(returned).isEqualTo(pageNearby.size() + pageOnline.size());
            int nextOffset = intValue(page, "$.nextOffset");
            assertThat(nextOffset).isEqualTo(offset + returned);
            boolean hasMore = booleanValue(page, "$.hasMore");
            assertThat(hasMore).isEqualTo(nextOffset < total);
            for (String key : pageNearby) {
                assertThat(seen.add(key)).as("offer %s appears on exactly one page", key).isTrue();
            }
            for (String key : pageOnline) {
                assertThat(seen.add(key)).as("offer %s appears on exactly one page", key).isTrue();
            }
            pagedNearby.addAll(pageNearby);
            pagedOnline.addAll(pageOnline);
            offset = nextOffset;
            if (!hasMore) {
                break;
            }
        }
        List<String> allKeys = new ArrayList<>(nearbyKeys);
        allKeys.addAll(onlineKeys);
        assertThat(seen).containsExactlyInAnyOrderElementsOf(allKeys);
        assertThat(pagedNearby).doesNotHaveDuplicates();
        assertThat(pagedOnline).doesNotHaveDuplicates();
        assertThat(pagedNearby).containsExactlyInAnyOrderElementsOf(nearbyKeys);
        assertThat(pagedOnline).containsExactlyInAnyOrderElementsOf(onlineKeys);
    }

    private void setMarketScope(String offerKey, String scope, String countryCode) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql("UPDATE offer SET market_scope = :scope, country_code = :countryCode WHERE offer_key = :offerKey")
            .bind("scope", scope)
            .bind("offerKey", offerKey);
        spec = countryCode == null ? spec.bindNull("countryCode", String.class) : spec.bind("countryCode", countryCode);
        spec.fetch().rowsUpdated().block();
    }

    @Test
    void market_resolved_and_resolved_country_are_reported() {
        Long merchantId = Fixtures.insertMerchant(db, "stream-market-merchant", "Stream Market Merchant", null, "DINING", null, null, null, null);
        LocalDateTime observed = LocalDateTime.now(ZoneOffset.UTC);
        insertStreamOffer("stream-market-global", OfferChannel.ONLINE, merchantId, null, 10, "source-g", observed, "dm-global");
        insertStreamOffer("stream-market-sa", OfferChannel.ONLINE, merchantId, null, 11, "source-s", observed, "dm-sa");
        insertStreamOffer("stream-market-gcc", OfferChannel.ONLINE, merchantId, null, 12, "source-c", observed, "dm-gcc");
        setMarketScope("stream-market-sa", "COUNTRY", "SA");
        setMarketScope("stream-market-gcc", "GCC", null);

        Map<String, Object> riyadh = getMap(BASE);
        assertThat(riyadh.get("marketResolved")).isEqualTo(true);
        assertThat(riyadh.get("resolvedCountry")).isEqualTo("SA");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> riyadhOnline = (List<Map<String, Object>>) riyadh.get("online");
        assertThat(riyadhOnline.stream().map(row -> row.get("offerKey")).toList())
            .containsExactly("stream-market-global", "stream-market-sa", "stream-market-gcc");
        assertThat(riyadh.get("taxonomyVersion")).isEqualTo(0);
        assertThat((List<?>) riyadh.get("unmatched")).isEmpty();
        @SuppressWarnings("unchecked")
        Map<String, Object> facets = (Map<String, Object>) riyadh.get("facets");
        assertThat((List<?>) facets.get("domain")).isEmpty();
        assertThat((List<?>) facets.get("offerType")).isEmpty();
        @SuppressWarnings("unchecked")
        Map<String, Object> applied = (Map<String, Object>) riyadh.get("applied");
        assertThat((List<?>) applied.get("category")).isEmpty();
        assertThat((List<?>) applied.get("offerTypes")).isEmpty();
        assertThat((List<?>) applied.get("merchantIds")).isEmpty();
        assertThat((List<?>) applied.get("issuers")).isEmpty();

        Map<String, Object> london = getMap(LONDON);
        assertThat(london.get("marketResolved")).isEqualTo(false);
        assertThat(london.get("resolvedCountry")).isNull();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> londonOnline = (List<Map<String, Object>>) london.get("online");
        assertThat(londonOnline.stream().map(row -> row.get("offerKey")).toList())
            .containsExactly("stream-market-global")
            .doesNotContain("stream-market-sa", "stream-market-gcc");
    }

    @Test
    void country_code_override_changes_market_resolution_and_invalid_override_is_400() {
        Map<String, Object> overridden = getMap(BASE + "&countryCode=AE");
        assertThat(overridden.get("marketResolved")).isEqualTo(true);
        assertThat(overridden.get("resolvedCountry")).isEqualTo("AE");

        Map<String, Object> saudi = getMap(BASE);
        assertThat(saudi.get("resolvedCountry")).isEqualTo("SA");

        webTestClient.get().uri(BASE + "&countryCode=SAU").exchange().expectStatus().isBadRequest();
        webTestClient.get().uri(BASE + "&countryCode=1").exchange().expectStatus().isBadRequest();
    }
}
