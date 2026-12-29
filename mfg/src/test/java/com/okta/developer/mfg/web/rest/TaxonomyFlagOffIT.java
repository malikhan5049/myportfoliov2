package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class TaxonomyFlagOffIT {

    @Autowired
    WebTestClient webTestClient;

    @Test
    void taxonomy_metadata_is_404_when_flag_off() {
        webTestClient.get().uri("/api/public/offers/taxonomy").exchange().expectStatus().isNotFound();
    }
}
