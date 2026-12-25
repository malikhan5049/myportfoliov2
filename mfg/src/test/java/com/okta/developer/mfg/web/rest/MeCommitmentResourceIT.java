package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.identity.IdentityKeys;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class MeCommitmentResourceIT {

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    DatabaseClient db;

    @Autowired
    IdentityRepository identityRepository;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    @Test
    void anon_cookie_post_creates_commitment_and_item_under_anon_key() {
        String token = "commit-anon-token";
        activateAnon(token);
        Long offerId = insertOffer("me-commit-offer-anon");

        EntityExchangeResult<String> created = post(
            webTestClient,
            "/api/me/commitments",
            token,
            Map.of(
                "kind",
                "PLAN",
                "title",
                "Save for trip",
                "city",
                "Riyadh",
                "budgetAmount",
                150.5,
                "deadline",
                "2026-12-31T23:59:59Z",
                "offerId",
                offerId,
                "plannedAmount",
                42.25
            )
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long commitmentId = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(JsonPath.<String>read(createdBody, "$.kind")).isEqualTo("PLAN");
        assertThat(JsonPath.<String>read(createdBody, "$.title")).isEqualTo("Save for trip");
        assertThat(JsonPath.<String>read(createdBody, "$.status")).isEqualTo("ACTIVE");
        assertThat(JsonPath.<String>read(createdBody, "$.city")).isEqualTo("Riyadh");
        assertThat(((Number) JsonPath.read(createdBody, "$.budgetAmount")).doubleValue()).isEqualTo(150.5);
        assertThat((Object) JsonPath.read(createdBody, "$.startsAt")).isNotNull();
        assertThat(JsonPath.<String>read(createdBody, "$.deadline")).isEqualTo("2026-12-31T23:59:59Z");
        assertThat((List<?>) JsonPath.read(createdBody, "$.items")).hasSize(1);
        assertThat(((Number) JsonPath.read(createdBody, "$.items[0].offerId")).longValue()).isEqualTo(offerId);
        assertThat(((Number) JsonPath.read(createdBody, "$.items[0].plannedAmount")).doubleValue()).isEqualTo(42.25);
        assertThat((Object) JsonPath.read(createdBody, "$.items[0].outcome")).isNull();
        assertThat((Object) JsonPath.read(createdBody, "$.items[0].resolvedAt")).isNull();
        long itemId = ((Number) JsonPath.read(createdBody, "$.items[0].id")).longValue();

        assertThat(userKeyOf("commitment", commitmentId)).isEqualTo("anon:" + token);
        assertThat(stringOf("SELECT status FROM commitment WHERE id = :id", commitmentId)).isEqualTo("ACTIVE");
        assertThat(stringOf("SELECT title FROM commitment WHERE id = :id", commitmentId)).isEqualTo("Save for trip");
        assertThat(longOf("SELECT commitment_id FROM commitment_item WHERE id = :id", itemId)).isEqualTo(commitmentId);
        assertThat(longOf("SELECT offer_id FROM commitment_item WHERE id = :id", itemId)).isEqualTo(offerId);
        assertThat((Object) JsonPath.read(createdBody, "$.startsAt")).isNotNull();

        String listBody = getBody(webTestClient, "/api/me/commitments", token);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(commitmentId);
        assertThat(JsonPath.<String>read(listBody, "$[0].title")).isEqualTo("Save for trip");
        assertThat((List<?>) JsonPath.read(listBody, "$[0].items")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[0].items[0].id")).longValue()).isEqualTo(itemId);
        assertThat(countRows("savings_event")).isZero();
    }

    @Test
    void signed_in_post_uses_jwt_subject() {
        WebTestClient client = authenticatedClient("sub-commit");

        EntityExchangeResult<String> created = post(
            client,
            "/api/me/commitments",
            null,
            Map.of("kind", "OCCASION", "city", "Jeddah", "budgetAmount", 500)
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long commitmentId = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(JsonPath.<String>read(createdBody, "$.kind")).isEqualTo("OCCASION");
        assertThat(JsonPath.<String>read(createdBody, "$.status")).isEqualTo("ACTIVE");
        assertThat(userKeyOf("commitment", commitmentId)).isEqualTo("sub-commit");
        assertThat((List<?>) JsonPath.read(createdBody, "$.items")).isEmpty();
        assertThat(countRows("commitment_item")).isZero();

        String listBody = getBody(client, "/api/me/commitments", null);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(commitmentId);
    }

    @Test
    void missing_identity_post_and_get_are_401_problem_and_create_no_row() {
        expectProblem(
            post(webTestClient, "/api/me/commitments", null, Map.of("kind", "WATCH", "city", "Riyadh", "budgetAmount", 100)),
            HttpStatus.UNAUTHORIZED.value()
        );
        expectProblem(webTestClient.get().uri("/api/me/commitments").exchange(), HttpStatus.UNAUTHORIZED.value());
        assertThat(countRows("commitment")).isZero();
    }

    @Test
    void unknown_offer_is_404_problem_and_creates_no_row() {
        String token = "commit-unknown-offer-token";
        activateAnon(token);

        expectProblem(
            post(webTestClient, "/api/me/commitments", token, Map.of("kind", "PLAN", "offerId", 999_999L, "plannedAmount", 20)),
            HttpStatus.NOT_FOUND.value()
        );
        assertThat(countRows("commitment")).isZero();
        assertThat(countRows("commitment_item")).isZero();
    }

    @Test
    void invalid_kind_and_negative_amounts_are_400_problem_and_create_no_row() {
        String token = "commit-invalid-token";
        activateAnon(token);
        Long offerId = insertOffer("me-commit-offer-invalid");

        expectProblem(post(webTestClient, "/api/me/commitments", token, Map.of("kind", "NOT_A_KIND")), HttpStatus.BAD_REQUEST.value());
        expectProblem(post(webTestClient, "/api/me/commitments", token, Map.of("city", "Riyadh")), HttpStatus.BAD_REQUEST.value());
        expectProblem(
            post(webTestClient, "/api/me/commitments", token, Map.of("kind", "PLAN", "budgetAmount", -1)),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(webTestClient, "/api/me/commitments", token, Map.of("kind", "PLAN", "title", "x".repeat(161))),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(webTestClient, "/api/me/commitments", token, Map.of("kind", "PLAN", "offerId", offerId, "plannedAmount", -5)),
            HttpStatus.BAD_REQUEST.value()
        );
        assertThat(countRows("commitment")).isZero();
        assertThat(countRows("commitment_item")).isZero();
    }

    @Test
    void padded_title_at_160_boundary_is_trimmed_before_persisting() {
        String token = "commit-padded-title-token";
        activateAnon(token);
        String expected = "x".repeat(160);

        EntityExchangeResult<String> created = post(
            webTestClient,
            "/api/me/commitments",
            token,
            Map.of("kind", "PLAN", "title", " " + expected + " ")
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String body = created.getResponseBody();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        assertThat(JsonPath.<String>read(body, "$.title")).isEqualTo(expected);
        String storedTitle = stringOf("SELECT title FROM commitment WHERE id = :id", id);
        assertThat(storedTitle).isEqualTo(expected).hasSize(160);
    }

    @Test
    void get_returns_only_current_identity_rows_with_items_nested() {
        String token = "commit-list-token";
        String otherToken = "commit-list-other-token";
        String thirdToken = "commit-list-third-token";
        activateAnon(token);
        activateAnon(otherToken);
        activateAnon(thirdToken);
        Long offerId = insertOffer("me-commit-offer-list");

        long firstId = createCommitment(token, Map.of("kind", "PLAN", "city", "Riyadh", "budgetAmount", 200));
        long secondId = createCommitment(token, Map.of("kind", "WATCH", "offerId", offerId, "plannedAmount", 99.5));
        long otherId = createCommitment(otherToken, Map.of("kind", "OCCASION", "city", "Dammam"));

        String listBody = getBody(webTestClient, "/api/me/commitments", token);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(2);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(firstId);
        assertThat((List<?>) JsonPath.read(listBody, "$[0].items")).isEmpty();
        assertThat(((Number) JsonPath.read(listBody, "$[1].id")).longValue()).isEqualTo(secondId);
        assertThat((List<?>) JsonPath.read(listBody, "$[1].items")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[1].items[0].offerId")).longValue()).isEqualTo(offerId);
        assertThat(((Number) JsonPath.read(listBody, "$[1].items[0].plannedAmount")).doubleValue()).isEqualTo(99.5);

        String otherBody = getBody(webTestClient, "/api/me/commitments", otherToken);
        assertThat((List<?>) JsonPath.read(otherBody, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(otherBody, "$[0].id")).longValue()).isEqualTo(otherId);
        assertThat((List<?>) JsonPath.read(otherBody, "$[0].items")).isEmpty();

        String thirdBody = getBody(webTestClient, "/api/me/commitments", thirdToken);
        assertThat((List<?>) JsonPath.read(thirdBody, "$")).isEmpty();
        assertThat(countRows("savings_event")).isZero();
    }

    @Test
    void get_for_another_anon_key_returns_empty() {
        String token = "commit-empty-token";
        String otherToken = "commit-empty-other-token";
        activateAnon(token);
        activateAnon(otherToken);
        createCommitment(token, Map.of("kind", "PLAN", "city", "Riyadh"));

        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/commitments", otherToken), "$")).isEmpty();
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/commitments", token), "$")).hasSize(1);
    }

    private long createCommitment(String cookieToken, Object body) {
        EntityExchangeResult<String> result = post(webTestClient, "/api/me/commitments", cookieToken, body)
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
        return ((Number) JsonPath.read(result.getResponseBody(), "$.id")).longValue();
    }

    private Long insertOffer(String offerKey) {
        Long merchantId = Fixtures.insertMerchant(
            db,
            "me-commit-merchant-" + offerKey,
            "Commitment Merchant",
            "متجر",
            "GROCERY",
            null,
            null,
            null,
            null
        );
        return Fixtures.insertOffer(
            db,
            offerKey,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Commitment Offer",
            "عرض",
            "Summary",
            "ملخص",
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            null,
            new BigDecimal("10.00"),
            null,
            "SAR",
            "https://example.com/offer/" + offerKey,
            LocalDateTime.now(),
            null,
            null,
            null,
            null,
            merchantId,
            null
        );
    }

    private WebTestClient authenticatedClient(String subject) {
        return webTestClient.mutateWith(
            mockJwt()
                .jwt(jwt -> jwt.subject(subject))
                .authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
    }

    private void activateAnon(String token) {
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
    }

    private WebTestClient.ResponseSpec post(WebTestClient client, String path, String cookieToken, Object body) {
        WebTestClient.RequestBodySpec spec = client.post().uri(path);
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec.bodyValue(body).exchange();
    }

    private String getBody(WebTestClient client, String path, String cookieToken) {
        WebTestClient.RequestHeadersSpec<?> spec = client.get().uri(path);
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    }

    private static void expectProblem(WebTestClient.ResponseSpec response, int status) {
        response.expectStatus().isEqualTo(status);
        response.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        String body = response.expectBody(String.class).returnResult().getResponseBody();
        assertThat(body).as("problem detail body").isNotNull();
        assertThat(((Number) JsonPath.read(body, "$.status")).intValue()).isEqualTo(status);
        assertThat((String) JsonPath.read(body, "$.title")).isNotBlank();
        assertThat((String) JsonPath.read(body, "$.path")).isNotBlank();
    }

    private String userKeyOf(String table, Long id) {
        return stringOf("SELECT user_key FROM " + table + " WHERE id = :id", id);
    }

    private String stringOf(String sql, Long id) {
        return db
            .sql(sql)
            .bind("id", id)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
    }

    private Long longOf(String sql, Long id) {
        return db
            .sql(sql)
            .bind("id", id)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long countRows(String table) {
        return db
            .sql("SELECT count(*) FROM " + table)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }
}
