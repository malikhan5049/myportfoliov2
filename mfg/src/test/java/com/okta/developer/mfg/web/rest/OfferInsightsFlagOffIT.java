package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class OfferInsightsFlagOffIT {

    @Autowired
    WebTestClient webTestClient;

    @Test
    void insights_is_404_when_flag_off() {
        webTestClient.get().uri("/api/offers/insights").exchange().expectStatus().isNotFound();
        webTestClient.get().uri("/api/offers/insights?countryCode=SA").exchange().expectStatus().isNotFound();
    }
}
