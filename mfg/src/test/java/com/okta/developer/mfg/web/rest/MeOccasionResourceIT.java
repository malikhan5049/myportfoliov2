package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.jayway.jsonpath.JsonPath;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.identity.IdentityKeys;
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
class MeOccasionResourceIT {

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
    void anon_cookie_post_creates_occasion_commitment_in_utc_and_lists_by_range() {
        String token = "occasion-anon-token";
        activateAnon(token);

        EntityExchangeResult<String> created = post(
            webTestClient,
            "/api/me/occasions",
            token,
            Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", 250)
        )
            .expectStatus()
            .isCreated()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String createdBody = created.getResponseBody();
        long id = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
        assertThat(JsonPath.<String>read(createdBody, "$.title")).isEqualTo("Eid dinner");
        assertThat(JsonPath.<String>read(createdBody, "$.date")).isEqualTo("2027-03-10");
        assertThat(JsonPath.<String>read(createdBody, "$.city")).isEqualTo("Riyadh");
        assertThat(((Number) JsonPath.read(createdBody, "$.budgetAmount")).doubleValue()).isEqualTo(250.0);

        assertThat(userKeyOf("commitment", id)).isEqualTo("anon:" + token);
        assertThat(stringOf("SELECT kind FROM commitment WHERE id = :id", id)).isEqualTo("OCCASION");
        assertThat(stringOf("SELECT status FROM commitment WHERE id = :id", id)).isEqualTo("ACTIVE");
        assertThat(stringOf("SELECT title FROM commitment WHERE id = :id", id)).isEqualTo("Eid dinner");
        assertThat(deadlineOf(id)).isEqualTo(LocalDateTime.of(2027, 3, 10, 23, 59, 59));

        String march = getBody(webTestClient, "/api/me/occasions?from=2027-03-01&to=2027-03-31", token);
        assertThat((List<?>) JsonPath.read(march, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(march, "$[0].id")).longValue()).isEqualTo(id);
        assertThat(JsonPath.<String>read(march, "$[0].date")).isEqualTo("2027-03-10");
        assertThat(JsonPath.<String>read(march, "$[0].title")).isEqualTo("Eid dinner");
        assertThat(((Number) JsonPath.read(march, "$[0].budgetAmount")).doubleValue()).isEqualTo(250.0);

        assertThat(
            (List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions?from=2027-04-01&to=2027-04-30", token), "$")
        ).isEmpty();
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions?from=2027-03-10&to=2027-03-10", token), "$")).hasSize(
            1
        );
        assertThat(
            (List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions?from=2027-03-11&to=2027-03-31", token), "$")
        ).isEmpty();
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions", token), "$")).hasSize(1);
    }

    @Test
    void get_rejects_one_sided_date_range() {
        String token = "occasion-range-token";
        activateAnon(token);

        expectProblem(
            webTestClient.get().uri("/api/me/occasions?from=2027-03-01").cookie("mfg_anon", token).exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient.get().uri("/api/me/occasions?to=2027-03-31").cookie("mfg_anon", token).exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
    }

    @Test
    void other_anon_user_cannot_see_update_or_delete_occasion() {
        String token = "occasion-owner-token";
        String otherToken = "occasion-other-token";
        activateAnon(token);
        activateAnon(otherToken);
        long id = createOccasion(token, Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", 250));

        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions", otherToken), "$")).isEmpty();
        expectProblem(
            put(
                webTestClient,
                "/api/me/occasions/" + id,
                otherToken,
                Map.of("title", "Hijacked", "date", "2027-03-12", "city", "Jeddah", "budgetAmount", 300)
            ),
            HttpStatus.NOT_FOUND.value()
        );
        expectProblem(delete(webTestClient, "/api/me/occasions/" + id, otherToken), HttpStatus.NOT_FOUND.value());

        assertThat(stringOf("SELECT title FROM commitment WHERE id = :id", id)).isEqualTo("Eid dinner");
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions", token), "$")).hasSize(1);
    }

    @Test
    void owner_update_and_delete_round_trip() {
        String token = "occasion-update-token";
        activateAnon(token);
        long id = createOccasion(token, Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", 250));
        long itemId = insertItem(id);

        EntityExchangeResult<String> updated = put(
            webTestClient,
            "/api/me/occasions/" + id,
            token,
            Map.of("title", "Eid brunch", "date", "2027-03-12", "city", "Jeddah", "budgetAmount", 300.5)
        )
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult();
        String updatedBody = updated.getResponseBody();
        assertThat(((Number) JsonPath.read(updatedBody, "$.id")).longValue()).isEqualTo(id);
        assertThat(JsonPath.<String>read(updatedBody, "$.title")).isEqualTo("Eid brunch");
        assertThat(JsonPath.<String>read(updatedBody, "$.date")).isEqualTo("2027-03-12");
        assertThat(JsonPath.<String>read(updatedBody, "$.city")).isEqualTo("Jeddah");
        assertThat(((Number) JsonPath.read(updatedBody, "$.budgetAmount")).doubleValue()).isEqualTo(300.5);
        assertThat(deadlineOf(id)).isEqualTo(LocalDateTime.of(2027, 3, 12, 23, 59, 59));
        assertThat(userKeyOf("commitment", id)).isEqualTo("anon:" + token);

        delete(webTestClient, "/api/me/occasions/" + id, token)
            .expectStatus()
            .isNoContent();
        assertThat(countRows("commitment")).isZero();
        assertThat(countRows("commitment_item")).isZero();
        assertThat(itemId).isPositive();
        expectProblem(delete(webTestClient, "/api/me/occasions/" + id, token), HttpStatus.NOT_FOUND.value());
    }

    @Test
    void non_occasion_commitment_is_404_for_update_and_delete_and_stays_unchanged() {
        String token = "occasion-kind-token";
        activateAnon(token);
        String userKey = "anon:" + token;
        long commitmentId = db
            .sql(
                "INSERT INTO commitment (user_key, kind, status, title, starts_at, deadline, city, budget_amount) " +
                    "VALUES (:userKey, 'PLAN', 'ACTIVE', 'Plan title', :startsAt, :deadline, 'Riyadh', 100) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("startsAt", LocalDateTime.of(2026, 12, 25, 10, 0))
            .bind("deadline", LocalDateTime.of(2027, 3, 10, 23, 59, 59))
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();

        expectProblem(
            put(
                webTestClient,
                "/api/me/occasions/" + commitmentId,
                token,
                Map.of("title", "Overwrite", "date", "2027-03-12", "city", "Jeddah", "budgetAmount", 300)
            ),
            HttpStatus.NOT_FOUND.value()
        );
        expectProblem(delete(webTestClient, "/api/me/occasions/" + commitmentId, token), HttpStatus.NOT_FOUND.value());

        assertThat(stringOf("SELECT kind FROM commitment WHERE id = :id", commitmentId)).isEqualTo("PLAN");
        assertThat(stringOf("SELECT title FROM commitment WHERE id = :id", commitmentId)).isEqualTo("Plan title");
        assertThat(stringOf("SELECT city FROM commitment WHERE id = :id", commitmentId)).isEqualTo("Riyadh");
        assertThat(deadlineOf(commitmentId)).isEqualTo(LocalDateTime.of(2027, 3, 10, 23, 59, 59));
        assertThat((List<?>) JsonPath.read(getBody(webTestClient, "/api/me/occasions", token), "$")).isEmpty();
    }

    @Test
    void missing_identity_is_401_problem_and_creates_no_row() {
        expectProblem(
            post(
                webTestClient,
                "/api/me/occasions",
                null,
                Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", 250)
            ),
            HttpStatus.UNAUTHORIZED.value()
        );
        expectProblem(webTestClient.get().uri("/api/me/occasions").exchange(), HttpStatus.UNAUTHORIZED.value());
        assertThat(countRows("commitment")).isZero();
        assertThat(countRows("commitment_item")).isZero();
    }

    @Test
    void invalid_payloads_are_400_problem_and_create_no_row() {
        String token = "occasion-invalid-token";
        activateAnon(token);

        for (Map<String, Object> payload : invalidPayloads()) {
            expectProblem(post(webTestClient, "/api/me/occasions", token, payload), HttpStatus.BAD_REQUEST.value());
        }
        assertThat(countRows("commitment")).isZero();
        assertThat(countRows("commitment_item")).isZero();
    }

    @Test
    void merged_anon_occasions_are_listed_under_subject() {
        String token = "occasion-merge-token";
        String subject = "sub-occasion-merge";
        activateAnon(token);
        long id = createOccasion(token, Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", 250));

        authenticatedClient(subject).post().uri("/api/identity/merge").cookie("mfg_anon", token).exchange().expectStatus().isOk();

        String body = getBody(authenticatedClient(subject), "/api/me/occasions", null);
        assertThat((List<?>) JsonPath.read(body, "$")).hasSize(1);
        assertThat(((Number) JsonPath.read(body, "$[0].id")).longValue()).isEqualTo(id);
        assertThat(JsonPath.<String>read(body, "$[0].title")).isEqualTo("Eid dinner");
        assertThat(userKeyOf("commitment", id)).isEqualTo(subject);
    }

    private List<Map<String, Object>> invalidPayloads() {
        return List.of(
            Map.of("title", "   ", "date", "2027-03-10", "city", "Riyadh"),
            Map.of("title", "x".repeat(161), "date", "2027-03-10", "city", "Riyadh"),
            Map.of("title", "Eid dinner", "city", "Riyadh"),
            Map.of("title", "Eid dinner", "date", "2027-03-10", "city", "Riyadh", "budgetAmount", -1),
            Map.of("date", "2027-03-10", "city", "Riyadh")
        );
    }

    private long createOccasion(String token, Map<String, Object> body) {
        EntityExchangeResult<String> result = post(webTestClient, "/api/me/occasions", token, body)
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
        return ((Number) JsonPath.read(result.getResponseBody(), "$.id")).longValue();
    }

    private long insertItem(long commitmentId) {
        return db
            .sql("INSERT INTO commitment_item (commitment_id, planned_amount) " + "VALUES (:commitmentId, 25) RETURNING id")
            .bind("commitmentId", commitmentId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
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

    private WebTestClient.ResponseSpec put(WebTestClient client, String path, String cookieToken, Object body) {
        WebTestClient.RequestBodySpec spec = client.put().uri(path);
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec.bodyValue(body).exchange();
    }

    private WebTestClient.ResponseSpec delete(WebTestClient client, String path, String cookieToken) {
        WebTestClient.RequestHeadersSpec<?> spec = client.delete().uri(path);
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec.exchange();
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

    private LocalDateTime deadlineOf(Long id) {
        return db
            .sql("SELECT deadline FROM commitment WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get("deadline", LocalDateTime.class))
            .one()
            .block();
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

    private Long countRows(String table) {
        return db
            .sql("SELECT count(*) FROM " + table)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }
}
