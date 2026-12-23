package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.identity.IdentityKeys;
import java.math.BigDecimal;
import java.time.Instant;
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
class MeProfileResourceIT {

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
    void anon_cookie_card_post_persists_under_anon_key_and_lists_it() {
        String token = "card-anon-token";
        activateAnon(token);
        Long cardProductId = Fixtures.insertCardProduct(db, "me-card-issuer", "Me Card", "VISA", "CREDIT", "GOLD", null);

        EntityExchangeResult<String> created = post(
            webTestClient,
            "/api/me/cards",
            token,
            Map.of("cardProductId", cardProductId, "label", "My Gold")
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long cardId = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(((Number) JsonPath.read(createdBody, "$.cardProductId")).longValue()).isEqualTo(cardProductId);
        assertThat(JsonPath.<String>read(createdBody, "$.label")).isEqualTo("My Gold");
        assertThat(userKeyOf("user_card", cardId)).isEqualTo("anon:" + token);

        String listBody = getBody(webTestClient, "/api/me/cards", token);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(cardId);
        assertThat(JsonPath.<String>read(listBody, "$[0].label")).isEqualTo("My Gold");

        String otherToken = "other-card-anon-token";
        activateAnon(otherToken);
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/cards", otherToken), "$")).isEmpty();
    }

    @Test
    void anonymous_card_post_without_cookie_is_401_problem_and_creates_no_row() {
        Long cardProductId = Fixtures.insertCardProduct(db, "me-card-issuer-2", "Me Card 2", "VISA", "CREDIT", "GOLD", null);

        expectProblem(
            post(webTestClient, "/api/me/cards", null, Map.of("cardProductId", cardProductId, "label", "Orphan")),
            HttpStatus.UNAUTHORIZED.value()
        );
        assertThat(countRows("user_card")).isZero();

        expectProblem(webTestClient.get().uri("/api/me/cards").exchange(), HttpStatus.UNAUTHORIZED.value());
        expectProblem(webTestClient.get().uri("/api/me/preferences").exchange(), HttpStatus.UNAUTHORIZED.value());
    }

    @Test
    void signed_in_jwt_subject_overrides_anon_cookie_for_cards() {
        String token = "shadowed-anon-token";
        activateAnon(token);
        Long cardProductId = Fixtures.insertCardProduct(db, "me-card-issuer-3", "Me Card 3", "VISA", "CREDIT", "GOLD", null);
        WebTestClient client = authenticatedClient("sub-card");

        EntityExchangeResult<String> created = post(
            client,
            "/api/me/cards",
            token,
            Map.of("cardProductId", cardProductId, "label", "Subject Card")
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long cardId = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(userKeyOf("user_card", cardId)).isEqualTo("sub-card");
        assertThat(JsonPath.<String>read(createdBody, "$.label")).isEqualTo("Subject Card");

        String subjectList = getBody(client, "/api/me/cards", token);
        assertThat((List<?>) JsonPath.read(subjectList, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(subjectList, "$[0].id")).longValue()).isEqualTo(cardId);

        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/cards", token), "$")).isEmpty();
    }

    @Test
    void unknown_card_product_is_400_problem_and_creates_no_row() {
        String token = "unknown-product-token";
        activateAnon(token);

        expectProblem(
            post(webTestClient, "/api/me/cards", token, Map.of("cardProductId", 999_999L, "label", "Ghost")),
            HttpStatus.BAD_REQUEST.value()
        );
        assertThat(countRows("user_card")).isZero();
    }

    @Test
    void preference_post_persists_under_identity_and_lists_it() {
        String token = "pref-anon-token";
        activateAnon(token);

        EntityExchangeResult<String> created = post(
            webTestClient,
            "/api/me/preferences",
            token,
            Map.of("category", "GROCERY", "attribute", "organic", "weight", 0.8)
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long id = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(JsonPath.<String>read(createdBody, "$.category")).isEqualTo("GROCERY");
        assertThat(JsonPath.<String>read(createdBody, "$.attribute")).isEqualTo("organic");
        assertThat(((Number) JsonPath.read(createdBody, "$.weight")).doubleValue()).isEqualTo(0.8);
        assertThat((Object) JsonPath.read(createdBody, "$.updatedAt")).isNotNull();
        assertThat(userKeyOf("preference_signal", id)).isEqualTo("anon:" + token);

        String listBody = getBody(webTestClient, "/api/me/preferences", token);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(id);
        assertThat(JsonPath.<String>read(listBody, "$[0].category")).isEqualTo("GROCERY");
        assertThat(((Number) JsonPath.read(listBody, "$[0].weight")).doubleValue()).isEqualTo(0.8);
    }

    @Test
    void preference_post_requires_at_least_one_signal_field() {
        String token = "pref-empty-token";
        activateAnon(token);

        expectProblem(
            post(webTestClient, "/api/me/preferences", token, Map.of("weight", 0.5)),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(post(webTestClient, "/api/me/preferences", token, Map.of()), HttpStatus.BAD_REQUEST.value());
        assertThat(countRows("preference_signal")).isZero();
    }

    @Test
    void signed_in_envelope_post_persists_and_get_lists_ordered() {
        WebTestClient client = authenticatedClient("sub-env");

        EntityExchangeResult<String> december = post(
            client,
            "/api/me/envelopes",
            null,
            Map.of(
                "category",
                "GROCERY",
                "periodStart",
                "2026-12-01T00:00:00Z",
                "periodEnd",
                "2026-12-31T23:59:59Z",
                "amount",
                250.5
            )
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String decemberBody = december.getResponseBody();
        long decemberId = ((Number) JsonPath.read(decemberBody, "$.id")).longValue();
        assertThat(JsonPath.<String>read(decemberBody, "$.category")).isEqualTo("GROCERY");
        assertThat(JsonPath.<String>read(decemberBody, "$.periodStart")).isEqualTo("2026-12-01T00:00:00Z");
        assertThat(JsonPath.<String>read(decemberBody, "$.periodEnd")).isEqualTo("2026-12-31T23:59:59Z");
        assertThat(((Number) JsonPath.read(decemberBody, "$.amount")).doubleValue()).isEqualTo(250.5);
        assertThat(userKeyOf("budget_envelope", decemberId)).isEqualTo("sub-env");

        EntityExchangeResult<String> november = post(
            client,
            "/api/me/envelopes",
            null,
            Map.of(
                "category",
                "DINING",
                "periodStart",
                "2026-11-01T00:00:00Z",
                "periodEnd",
                "2026-11-30T23:59:59Z",
                "amount",
                100
            )
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        long novemberId = ((Number) JsonPath.read(november.getResponseBody(), "$.id")).longValue();

        String listBody = getBody(client, "/api/me/envelopes", null);
        assertThat((List<?>) JsonPath.read(listBody, "$")).hasSize(2);
        assertThat(((Number) JsonPath.read(listBody, "$[0].id")).longValue()).isEqualTo(decemberId);
        assertThat(((Number) JsonPath.read(listBody, "$[1].id")).longValue()).isEqualTo(novemberId);

        WebTestClient other = authenticatedClient("sub-env-other");
        assertThat((List<?>) JsonPath.read(getBody(other, "/api/me/envelopes", null), "$")).isEmpty();
    }

    @Test
    void signed_in_envelope_ignores_query_string_amount_and_requires_body_amount() {
        WebTestClient client = authenticatedClient("sub-query");

        EntityExchangeResult<String> created = post(
            client,
            "/api/me/envelopes?amount=9999",
            null,
            Map.of(
                "category",
                "SHOPPING",
                "periodStart",
                "2026-12-01T00:00:00Z",
                "periodEnd",
                "2026-12-31T23:59:59Z",
                "amount",
                75
            )
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        long id = ((Number) JsonPath.read(created.getResponseBody(), "$.id")).longValue();
        BigDecimal storedAmount = db
            .sql("SELECT amount FROM budget_envelope WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get(0, BigDecimal.class))
            .one()
            .block();
        assertThat(storedAmount).isEqualByComparingTo("75");

        expectProblem(
            post(
                client,
                "/api/me/envelopes?amount=500",
                null,
                Map.of(
                    "category",
                    "SHOPPING",
                    "periodStart",
                    "2026-12-01T00:00:00Z",
                    "periodEnd",
                    "2026-12-31T23:59:59Z"
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        assertThat(countRows("budget_envelope")).isEqualTo(1L);
    }

    @Test
    void anonymous_envelope_post_and_get_are_401_without_row() {
        String token = "env-anon-token";
        activateAnon(token);
        Map<String, Object> body = Map.of(
            "category",
            "GROCERY",
            "periodStart",
            "2026-12-01T00:00:00Z",
            "periodEnd",
            "2026-12-31T23:59:59Z",
            "amount",
            100
        );

        expectProblem(
            post(webTestClient, "/api/me/envelopes", token, body),
            HttpStatus.UNAUTHORIZED.value()
        );
        expectProblem(
            post(webTestClient, "/api/me/envelopes?amount=100", token, body),
            HttpStatus.UNAUTHORIZED.value()
        );
        expectProblem(
            webTestClient.get().uri("/api/me/envelopes").cookie("mfg_anon", token).exchange(),
            HttpStatus.UNAUTHORIZED.value()
        );
        assertThat(countRows("budget_envelope")).isZero();
    }

    @Test
    void envelope_validation_rejects_invalid_amount_period_and_category() {
        WebTestClient client = authenticatedClient("sub-invalid");

        expectProblem(
            post(
                client,
                "/api/me/envelopes",
                null,
                Map.of(
                    "category",
                    "GROCERY",
                    "periodStart",
                    "2026-12-01T00:00:00Z",
                    "periodEnd",
                    "2026-12-31T23:59:59Z",
                    "amount",
                    0
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(
                client,
                "/api/me/envelopes",
                null,
                Map.of(
                    "category",
                    "GROCERY",
                    "periodStart",
                    "2026-12-01T00:00:00Z",
                    "periodEnd",
                    "2026-12-31T23:59:59Z",
                    "amount",
                    -10
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(
                client,
                "/api/me/envelopes",
                null,
                Map.of(
                    "category",
                    "GROCERY",
                    "periodStart",
                    "2026-12-31T00:00:00Z",
                    "periodEnd",
                    "2026-12-01T00:00:00Z",
                    "amount",
                    50
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(
                client,
                "/api/me/envelopes",
                null,
                Map.of(
                    "category",
                    "GROCERY",
                    "periodStart",
                    "2026-12-01T00:00:00Z",
                    "periodEnd",
                    "2026-12-01T00:00:00Z",
                    "amount",
                    50
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            post(
                client,
                "/api/me/envelopes",
                null,
                Map.of(
                    "periodStart",
                    "2026-12-01T00:00:00Z",
                    "periodEnd",
                    "2026-12-31T23:59:59Z",
                    "amount",
                    50
                )
            ),
            HttpStatus.BAD_REQUEST.value()
        );
        assertThat(countRows("budget_envelope")).isZero();
    }

    private WebTestClient authenticatedClient(String subject) {
        return webTestClient.mutateWith(
            mockJwt().jwt(jwt -> jwt.subject(subject)).authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
    }

    private void activateAnon(String token) {
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
    }

    private WebTestClient.ResponseSpec post(
        WebTestClient client,
        String path,
        String cookieToken,
        Object body
    ) {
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
        return db
            .sql("SELECT user_key FROM " + table + " WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get(0, String.class))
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
