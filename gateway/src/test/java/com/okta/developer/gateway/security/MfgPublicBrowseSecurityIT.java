package com.okta.developer.gateway.security;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.gateway.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Integration tests for the gateway edge authorization of mfg's anonymous public browse surface.
 * <p>
 * The test profile disables Consul discovery, so a permitted request reaches the gateway routing layer
 * without a matching route and answers 404 instead of being proxied to mfg.
 */
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_TIMEOUT)
@IntegrationTest
class MfgPublicBrowseSecurityIT {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    @WithAnonymousUser
    void anonymousGetNearbyOffersIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/offers/nearby")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetPublicCatalogueIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/public/card-products")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetGeneratedEntityRouteIsUnauthorized() {
        webTestClient
            .get()
            .uri("/services/mfg/api/offers")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithAnonymousUser
    void anonymousPostToPublicPathIsUnauthorized() {
        webTestClient
            .mutateWith(csrf())
            .post()
            .uri("/services/mfg/api/offers/nearby")
            .contentType(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithAnonymousUser
    void anonymousPostIdentityAnonymousIsAllowed() {
        webTestClient
            .mutateWith(csrf())
            .post()
            .uri("/services/mfg/api/identity/anonymous")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousPostIdentityMergeIsUnauthorized() {
        webTestClient
            .mutateWith(csrf())
            .post()
            .uri("/services/mfg/api/identity/merge")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{}")
            .exchange()
            .expectStatus()
            .isUnauthorized();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetTimingIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/public/offers/1/timing")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetCalendarIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/me/calendar")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetMeCommitmentsIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/me/commitments")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    @WithAnonymousUser
    void anonymousGetMeLedgerIsAllowed() {
        webTestClient
            .get()
            .uri("/services/mfg/api/me/ledger")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }
}
