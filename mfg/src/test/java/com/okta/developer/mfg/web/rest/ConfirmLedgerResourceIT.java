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
import java.time.YearMonth;
import java.time.ZoneOffset;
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
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class ConfirmLedgerResourceIT {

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
    void anonymous_confirm_is_401_and_creates_no_event() {
        WebTestClient client = authenticatedClient("sub-confirm-anon");
        Long offerId = insertOffer("confirm-anon-offer");
        long itemId = createItem(client, offerId, new BigDecimal("10.00"));
        String token = "confirm-anon-token";
        activateAnon(token);

        expectProblem(
            postConfirm(webTestClient, token, itemId, Map.of("outcome", "USED", "amount", 10)),
            HttpStatus.UNAUTHORIZED.value()
        );

        assertThat(countRows("savings_event")).isZero();
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isNull();
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", itemId)).isNull();
    }

    @Test
    void signed_in_used_confirm_creates_self_reported_event() {
        WebTestClient client = authenticatedClient("sub-used");
        Long offerId = insertOffer("confirm-used-offer");
        long itemId = createItem(client, offerId, new BigDecimal("75.00"));

        String body = postConfirm(client, null, itemId, Map.of("outcome", "USED", "amount", 42.5))
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();

        assertThat(((Number) JsonPath.read(body, "$.item.id")).longValue()).isEqualTo(itemId);
        assertThat(((Number) JsonPath.read(body, "$.item.offerId")).longValue()).isEqualTo(offerId);
        assertThat(((Number) JsonPath.read(body, "$.item.plannedAmount")).doubleValue()).isEqualTo(75.0);
        assertThat(JsonPath.<String>read(body, "$.item.outcome")).isEqualTo("USED");
        assertThat((Object) JsonPath.read(body, "$.item.resolvedAt")).isNotNull();
        assertThat(((Number) JsonPath.read(body, "$.savingsEvent.commitmentItemId")).longValue()).isEqualTo(itemId);
        assertThat(((Number) JsonPath.read(body, "$.savingsEvent.offerId")).longValue()).isEqualTo(offerId);
        assertThat(((Number) JsonPath.read(body, "$.savingsEvent.amount")).doubleValue()).isEqualTo(42.5);
        assertThat(JsonPath.<String>read(body, "$.savingsEvent.grade")).isEqualTo("SELF_REPORTED");
        assertThat((Object) JsonPath.read(body, "$.savingsEvent.occurredAt")).isNotNull();

        assertThat(countRows("savings_event")).isEqualTo(1);
        assertThat(stringOf("SELECT user_key FROM savings_event WHERE commitment_item_id = :id", itemId))
            .isEqualTo("sub-used");
        assertThat(stringOf("SELECT grade FROM savings_event WHERE commitment_item_id = :id", itemId))
            .isEqualTo("SELF_REPORTED");
        assertThat(doubleOf("SELECT amount FROM savings_event WHERE commitment_item_id = :id", itemId)).isEqualTo(42.5);
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isEqualTo("USED");
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", itemId)).isNotNull();
    }

    @Test
    void repeating_confirm_with_different_outcome_or_amount_is_idempotent() {
        WebTestClient client = authenticatedClient("sub-idempotent");
        Long offerId = insertOffer("confirm-idempotent-offer");
        long itemId = createItem(client, offerId, new BigDecimal("50.00"));

        String first = postConfirm(client, null, itemId, Map.of("outcome", "USED", "amount", 42.5))
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        long eventId = ((Number) JsonPath.read(first, "$.savingsEvent.id")).longValue();

        String repeatedOtherOutcome = postConfirm(client, null, itemId, Map.of("outcome", "NOT_USED"))
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(((Number) JsonPath.read(repeatedOtherOutcome, "$.savingsEvent.id")).longValue()).isEqualTo(eventId);
        assertThat(((Number) JsonPath.read(repeatedOtherOutcome, "$.savingsEvent.amount")).doubleValue()).isEqualTo(42.5);
        assertThat(JsonPath.<String>read(repeatedOtherOutcome, "$.item.outcome")).isEqualTo("USED");

        String repeatedOtherAmount = postConfirm(client, null, itemId, Map.of("outcome", "USED", "amount", 999.99))
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(((Number) JsonPath.read(repeatedOtherAmount, "$.savingsEvent.id")).longValue()).isEqualTo(eventId);
        assertThat(((Number) JsonPath.read(repeatedOtherAmount, "$.savingsEvent.amount")).doubleValue()).isEqualTo(42.5);

        assertThat(countRows("savings_event")).isEqualTo(1);
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isEqualTo("USED");
    }

    @Test
    void not_used_and_lapsed_resolve_without_events() {
        WebTestClient client = authenticatedClient("sub-no-event");
        Long offerId = insertOffer("confirm-no-event-offer");
        long notUsedItem = createItem(client, offerId, new BigDecimal("10.00"));
        long lapsedItem = createItem(client, offerId, new BigDecimal("20.00"));

        String notUsedBody = postConfirm(client, null, notUsedItem, Map.of("outcome", "NOT_USED", "amount", 5))
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(JsonPath.<String>read(notUsedBody, "$.item.outcome")).isEqualTo("NOT_USED");
        assertThat((Object) JsonPath.read(notUsedBody, "$.item.resolvedAt")).isNotNull();
        assertThat((Object) JsonPath.read(notUsedBody, "$.savingsEvent")).isNull();

        String lapsedBody = postConfirm(client, null, lapsedItem, Map.of("outcome", "LAPSED"))
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(JsonPath.<String>read(lapsedBody, "$.item.outcome")).isEqualTo("LAPSED");
        assertThat((Object) JsonPath.read(lapsedBody, "$.item.resolvedAt")).isNotNull();
        assertThat((Object) JsonPath.read(lapsedBody, "$.savingsEvent")).isNull();

        assertThat(countRows("savings_event")).isZero();
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", notUsedItem)).isEqualTo("NOT_USED");
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", lapsedItem)).isEqualTo("LAPSED");
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", notUsedItem)).isNotNull();
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", lapsedItem)).isNotNull();
    }

    @Test
    void invalid_outcome_and_invalid_used_amount_are_400() {
        WebTestClient client = authenticatedClient("sub-invalid");
        Long offerId = insertOffer("confirm-invalid-offer");
        long itemId = createItem(client, offerId, new BigDecimal("10.00"));

        expectProblem(postConfirm(client, null, itemId, Map.of("outcome", "BOGUS")), HttpStatus.BAD_REQUEST.value());
        expectProblem(postConfirm(client, null, itemId, Map.of("outcome", "USED")), HttpStatus.BAD_REQUEST.value());
        expectProblem(postConfirm(client, null, itemId, Map.of("outcome", "USED", "amount", 0)), HttpStatus.BAD_REQUEST.value());
        expectProblem(postConfirm(client, null, itemId, Map.of("outcome", "USED", "amount", -5)), HttpStatus.BAD_REQUEST.value());
        expectProblem(
            client.post().uri("/api/me/commitment-items/{id}/confirm", itemId).exchange(),
            HttpStatus.BAD_REQUEST.value()
        );

        assertThat(countRows("savings_event")).isZero();
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isNull();
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", itemId)).isNull();
    }

    @Test
    void another_subjects_item_is_404_and_unchanged() {
        WebTestClient owner = authenticatedClient("sub-owner");
        WebTestClient other = authenticatedClient("sub-other");
        Long offerId = insertOffer("confirm-owner-offer");
        long itemId = createItem(owner, offerId, new BigDecimal("10.00"));

        expectProblem(
            postConfirm(other, null, itemId, Map.of("outcome", "USED", "amount", 10)),
            HttpStatus.NOT_FOUND.value()
        );
        expectProblem(
            postConfirm(owner, null, 999_999L, Map.of("outcome", "USED", "amount", 10)),
            HttpStatus.NOT_FOUND.value()
        );

        assertThat(countRows("savings_event")).isZero();
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isNull();
        assertThat(localDateTimeOf("SELECT resolved_at FROM commitment_item WHERE id = :id", itemId)).isNull();
    }

    @Test
    void concurrent_confirms_produce_one_event_with_identical_id() {
        WebTestClient client = authenticatedClient("sub-race");
        Long offerId = insertOffer("confirm-race-offer");
        long itemId = createItem(client, offerId, new BigDecimal("30.00"));

        Long[] ids = Mono
            .zip(confirmEventIdAsync(client, itemId), confirmEventIdAsync(client, itemId))
            .map(tuple -> new Long[] { tuple.getT1(), tuple.getT2() })
            .block();

        assertThat(ids).isNotNull();
        assertThat(ids[0]).isNotNull();
        assertThat(ids[1]).isNotNull();
        assertThat(ids[0]).isEqualTo(ids[1]);
        assertThat(countRows("savings_event")).isEqualTo(1);
        assertThat(stringOf("SELECT outcome FROM commitment_item WHERE id = :id", itemId)).isEqualTo("USED");
        assertThat(doubleOf("SELECT amount FROM savings_event WHERE commitment_item_id = :id", itemId)).isEqualTo(30.0);
    }

    @Test
    void ledger_returns_total_events_newest_first_and_credits() {
        Instant monthStart = YearMonth.now(ZoneOffset.UTC).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant previousMonth = monthStart.minusSeconds(3600);
        Instant t1 = monthStart.plusSeconds(3600);
        Instant t2 = monthStart.plusSeconds(7200);
        Instant t3 = monthStart.plusSeconds(10800);
        Instant t4 = monthStart.plusSeconds(14400);
        Instant t5 = monthStart.plusSeconds(18000);

        long id1 = insertEvent("sub-ledger", new BigDecimal("10.25"), "VERIFIED", t1);
        long id2 = insertEvent("sub-ledger", new BigDecimal("20.50"), "VERIFIED", t2);
        long id3 = insertEvent("sub-ledger", new BigDecimal("5.00"), "SELF_REPORTED", t3);
        long id4 = insertEvent("sub-ledger", new BigDecimal("7.25"), "SELF_REPORTED", t4);
        long id5 = insertEvent("sub-ledger", new BigDecimal("2.00"), "SELF_REPORTED", t5);
        long id6 = insertEvent("sub-ledger", new BigDecimal("100.00"), "VERIFIED", previousMonth);
        insertEvent("other-ledger", new BigDecimal("999.00"), "VERIFIED", t5);

        WebTestClient client = authenticatedClient("sub-ledger");
        String body = getBody(client, "/api/me/ledger");

        assertThat(((Number) JsonPath.read(body, "$.totalSaved")).doubleValue()).isEqualTo(145.0);
        List<Map<String, Object>> events = JsonPath.read(body, "$.events");
        assertThat(events).hasSize(6);
        assertThat(events.stream().map(event -> ((Number) event.get("id")).longValue()).toList())
            .containsExactly(id5, id4, id3, id2, id1, id6);

        Map<String, Object> newest = events.get(0);
        assertThat(((Number) newest.get("amount")).doubleValue()).isEqualTo(2.0);
        assertThat(newest.get("grade")).isEqualTo("SELF_REPORTED");
        assertThat(newest.get("occurredAt")).isEqualTo(t5.toString());
        assertThat(newest.get("commitmentItemId")).isNull();
        assertThat(newest.get("offerId")).isNull();

        assertThat(((Number) JsonPath.read(body, "$.credits.countingConfirmations")).intValue()).isEqualTo(4);
        assertThat(((Number) JsonPath.read(body, "$.credits.selfReportedCounted")).intValue()).isEqualTo(2);
        assertThat(((Number) JsonPath.read(body, "$.credits.mapSessionCredits")).longValue()).isEqualTo(20L);
        assertThat(((Number) JsonPath.read(body, "$.credits.routeSearchCredits")).longValue()).isEqualTo(8L);
    }

    @Test
    void anonymous_ledger_is_401() {
        expectProblem(webTestClient.get().uri("/api/me/ledger").exchange(), HttpStatus.UNAUTHORIZED.value());

        String token = "ledger-anon-token";
        activateAnon(token);
        expectProblem(
            webTestClient.get().uri("/api/me/ledger").cookie("mfg_anon", token).exchange(),
            HttpStatus.UNAUTHORIZED.value()
        );
    }

    private Mono<Long> confirmEventIdAsync(WebTestClient client, long itemId) {
        return Mono
            .fromCallable(() -> {
                EntityExchangeResult<String> result = client
                    .post()
                    .uri("/api/me/commitment-items/{id}/confirm", itemId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("outcome", "USED", "amount", 30))
                    .exchange()
                    .expectStatus()
                    .isOk()
                    .expectBody(String.class)
                    .returnResult();
                return ((Number) JsonPath.read(result.getResponseBody(), "$.savingsEvent.id")).longValue();
            })
            .subscribeOn(Schedulers.boundedElastic());
    }

    private long createItem(WebTestClient client, Long offerId, BigDecimal plannedAmount) {
        EntityExchangeResult<String> created = client
            .post()
            .uri("/api/me/commitments")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("kind", "PLAN", "offerId", offerId, "plannedAmount", plannedAmount))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(String.class)
            .returnResult();
        return ((Number) JsonPath.read(created.getResponseBody(), "$.items[0].id")).longValue();
    }

    private WebTestClient.ResponseSpec postConfirm(
        WebTestClient client,
        String cookieToken,
        long itemId,
        Object body
    ) {
        WebTestClient.RequestBodySpec spec = client.post().uri("/api/me/commitment-items/{id}/confirm", itemId);
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec.contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
    }

    private Long insertOffer(String offerKey) {
        Long merchantId = Fixtures.insertMerchant(
            db,
            "confirm-merchant-" + offerKey,
            "Confirm Merchant",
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
            "Confirm Offer",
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

    private long insertEvent(String userKey, BigDecimal amount, String grade, Instant occurredAt) {
        return db
            .sql(
                "INSERT INTO savings_event (user_key, amount, grade, occurred_at) " +
                    "VALUES (:userKey, :amount, :grade, :occurredAt) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("amount", amount)
            .bind("grade", grade)
            .bind("occurredAt", LocalDateTime.ofInstant(occurredAt, ZoneOffset.UTC))
            .map((row, metadata) -> row.get("id", Long.class))
            .one()
            .block();
    }

    private WebTestClient authenticatedClient(String subject) {
        return webTestClient.mutateWith(
            mockJwt().jwt(jwt -> jwt.subject(subject)).authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
    }

    private void activateAnon(String token) {
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
    }

    private String getBody(WebTestClient client, String path) {
        return client
            .get()
            .uri(path)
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

    private String stringOf(String sql, Long id) {
        return db
            .sql(sql)
            .bind("id", id)
            .map((row, metadata) -> java.util.Optional.ofNullable(row.get(0, String.class)))
            .one()
            .block()
            .orElse(null);
    }

    private LocalDateTime localDateTimeOf(String sql, Long id) {
        return db
            .sql(sql)
            .bind("id", id)
            .map((row, metadata) -> java.util.Optional.ofNullable(row.get(0, LocalDateTime.class)))
            .one()
            .block()
            .orElse(null);
    }

    private double doubleOf(String sql, Long id) {
        return db
            .sql(sql)
            .bind("id", id)
            .map((row, metadata) -> row.get(0, BigDecimal.class))
            .one()
            .block()
            .doubleValue();
    }

    private Long countRows(String table) {
        return db
            .sql("SELECT count(*) FROM " + table)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }
}
