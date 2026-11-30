package com.okta.developer.gateway.web.rest;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.gateway.IntegrationTest;
import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import java.time.Instant;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests asserting that {@link AppCardResource} mutations are reserved for administrators.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class AppCardAdminAuthorizationIT {

    private static final String ENTITY_API_URL = "/api/app-cards";

    @Autowired
    private ObjectMapper om;

    @Autowired
    private AppCardRepository appCardRepository;

    @Autowired
    private WebTestClient webTestClient;

    private WebTestClient csrfClient;

    @BeforeEach
    void setupCsrf() {
        csrfClient = webTestClient.mutateWith(csrf());
    }

    @AfterEach
    void cleanup() {
        // The test body leaves serviceKey null, which keeps the seeded blog/store cards untouched.
        appCardRepository.findAll().filter(card -> card.getServiceKey() == null).flatMap(appCardRepository::delete).then().block();
    }

    private AppCard createBody() {
        return new AppCard()
            .title("External app")
            .description("An administrator managed app.")
            .classification("Learning")
            .internal(false)
            .targetUrl("https://example.com")
            .addedDate(Instant.ofEpochMilli(1703267314559L))
            .upvotes(0)
            .downvotes(0)
            .commentCount(0)
            .impressions(0);
    }

    @Test
    @WithMockUser(authorities = { "ROLE_USER" })
    void createAppCardAsUserIsForbidden() throws Exception {
        csrfClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsString(createBody()))
            .exchange()
            .expectStatus()
            .isForbidden();
    }

    @Test
    @WithMockUser(authorities = { "ROLE_ADMIN" })
    void createAppCardAsAdminIsAllowed() throws Exception {
        csrfClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsString(createBody()))
            .exchange()
            .expectStatus()
            .isCreated();

        Assertions.assertThat(appCardRepository.findAll().filter(card -> "External app".equals(card.getTitle())).collectList().block())
            .hasSize(1);
    }
}
