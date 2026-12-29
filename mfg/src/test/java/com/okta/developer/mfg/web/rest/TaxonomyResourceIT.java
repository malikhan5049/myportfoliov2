package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.config.SecurityConfiguration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(properties = "mfg.features.taxonomy.enabled=true")
class TaxonomyResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Test
    void anonymous_get_returns_all_active_terms_ordered_by_dimension_sort_order_code() {
        String json = webTestClient
            .get()
            .uri("/api/public/offers/taxonomy")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();

        List<Map<String, Object>> terms = JsonPath.read(json, "$");
        assertThat(terms).hasSize(68);
        assertThat(terms).allSatisfy(term -> {
            assertThat(term.get("code")).isInstanceOf(String.class);
            assertThat((String) term.get("dimension")).isIn("DOMAIN", "OFFER_TYPE");
            assertThat((String) term.get("labelEn")).isNotBlank();
            assertThat((String) term.get("labelAr")).isNotBlank();
            assertThat(term.get("sortOrder")).isNotNull();
            assertThat(term.get("active")).isEqualTo(true);
        });
        assertThat(
            terms
                .stream()
                .filter(term -> "DOMAIN".equals(term.get("dimension")))
                .count()
        ).isEqualTo(55);
        assertThat(
            terms
                .stream()
                .filter(term -> "OFFER_TYPE".equals(term.get("dimension")))
                .map(term -> (String) term.get("code"))
                .toList()
        )
            .hasSize(13)
            .contains("other_offer");

        Comparator<Map<String, Object>> order = Comparator.comparing((Map<String, Object> term) -> (String) term.get("dimension"))
            .thenComparingInt(term -> ((Number) term.get("sortOrder")).intValue())
            .thenComparing(term -> (String) term.get("code"));
        assertThat(terms).isSortedAccordingTo(order);

        Map<String, Object> grocery = terms
            .stream()
            .filter(term -> "food_drink.grocery".equals(term.get("code")))
            .findFirst()
            .orElseThrow();
        assertThat(grocery.get("dimension")).isEqualTo("DOMAIN");
        assertThat(grocery.get("parentCode")).isEqualTo("food_drink");
    }

    @Test
    void taxonomy_path_is_public_get() {
        assertThat(
            SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.get("/api/public/offers/taxonomy").build()))
        ).isTrue();
        assertThat(
            SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.post("/api/public/offers/taxonomy").build()))
        ).isFalse();
        assertThat(SecurityConfiguration.PUBLIC_GET_PATTERNS).contains("/api/public/offers/taxonomy");
    }
}
