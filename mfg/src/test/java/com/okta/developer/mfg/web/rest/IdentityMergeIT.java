package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.identity.IdentityKeys;
import com.okta.developer.mfg.service.identity.MergeResponse;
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
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class IdentityMergeIT {

    private static final LocalDateTime STARTS_AT = LocalDateTime.of(2026, 12, 22, 10, 0);
    private static final LocalDateTime PERIOD_START = LocalDateTime.of(2026, 12, 1, 0, 0);
    private static final LocalDateTime PERIOD_END = LocalDateTime.of(2026, 12, 31, 23, 59, 59);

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
    void merges_all_anonymous_rows_and_tombstones_the_key() {
        String token = "anon-token-all-rows";
        String anonKey = IdentityKeys.anonUserKey(token);
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();

        Long commitmentId = insertCommitment(anonKey);
        Long itemOne = insertCommitmentItem(commitmentId, new BigDecimal("100.00"));
        Long itemTwo = insertCommitmentItem(commitmentId, new BigDecimal("250.00"));
        Long savingsId = insertSavingsEvent(anonKey, itemOne, new BigDecimal("40.00"));
        Long envelopeId = insertEnvelope(anonKey, "GROCERY", PERIOD_START, PERIOD_END, new BigDecimal("200.00"));
        Long cardProductId = Fixtures.insertCardProduct(db, "merge-issuer", "Merge Card", "VISA", "CREDIT", "GOLD", null);
        Long cardId = insertUserCard(anonKey, cardProductId);
        Long merchantId = Fixtures.insertMerchant(
            db,
            "merge-merchant",
            "Merge Merchant",
            "تاجر",
            "GROCERY",
            null,
            null,
            null,
            null
        );
        Long preferenceId = insertPreferenceSignal(anonKey, merchantId);
        Long usageId = insertUsageEvent(anonKey);

        MergeResponse response = postMerge(authenticatedClient("sub-a"), token, null);

        assertThat(response.status()).isEqualTo("MERGED");
        assertThat(response.userKey()).isEqualTo("sub-a");
        assertThat(response.merged()).isTrue();

        assertThat(userKeyOf("commitment", commitmentId)).isEqualTo("sub-a");
        assertThat(userKeyOf("budget_envelope", envelopeId)).isEqualTo("sub-a");
        assertThat(userKeyOf("user_card", cardId)).isEqualTo("sub-a");
        assertThat(userKeyOf("preference_signal", preferenceId)).isEqualTo("sub-a");
        assertThat(userKeyOf("usage_event", usageId)).isEqualTo("sub-a");
        assertThat(ownerThroughCommitment(itemOne)).isEqualTo("sub-a");
        assertThat(ownerThroughCommitment(itemTwo)).isEqualTo("sub-a");
        assertThat(userKeyOf("savings_event", savingsId)).isEqualTo(anonKey);

        IdentityRepository.AnonymousKeyState state = identityRepository.findByHash(IdentityKeys.hashToken(token)).block();
        assertThat(state).isNotNull();
        assertThat(state.status()).isEqualTo("TOMBSTONED");
        assertThat(state.mergedToUserKey()).isEqualTo("sub-a");
        assertThat(state.tombstonedAt()).isNotNull();
    }

    @Test
    void second_device_merges_a_separate_key_to_the_same_subject() {
        String tokenA = "device-key-a";
        String tokenB = "device-key-b";
        identityRepository.insert(IdentityKeys.hashToken(tokenA), Instant.now()).block();
        identityRepository.insert(IdentityKeys.hashToken(tokenB), Instant.now()).block();
        Long commitmentA = insertCommitment(IdentityKeys.anonUserKey(tokenA));
        Long commitmentB = insertCommitment(IdentityKeys.anonUserKey(tokenB));

        MergeResponse first = postMerge(authenticatedClient("sub-a"), tokenA, null);
        MergeResponse second = postMerge(authenticatedClient("sub-a"), tokenB, null);

        assertThat(first.status()).isEqualTo("MERGED");
        assertThat(first.userKey()).isEqualTo("sub-a");
        assertThat(second.status()).isEqualTo("MERGED");
        assertThat(second.userKey()).isEqualTo("sub-a");
        assertThat(userKeyOf("commitment", commitmentA)).isEqualTo("sub-a");
        assertThat(userKeyOf("commitment", commitmentB)).isEqualTo("sub-a");
    }

    @Test
    void replay_after_tombstone_returns_state_and_rekeys_nothing() {
        String token = "replay-token";
        String anonKey = IdentityKeys.anonUserKey(token);
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
        insertCommitment(anonKey);

        assertThat(postMerge(authenticatedClient("sub-a"), token, null).status()).isEqualTo("MERGED");

        Long lateCommitment = insertCommitment(anonKey);

        MergeResponse sameCaller = postMerge(authenticatedClient("sub-a"), token, null);
        assertThat(sameCaller.status()).isEqualTo("ALREADY_MERGED");
        assertThat(sameCaller.userKey()).isEqualTo("sub-a");
        assertThat(sameCaller.merged()).isFalse();

        MergeResponse otherCaller = postMerge(authenticatedClient("sub-b"), token, null);
        assertThat(otherCaller.status()).isEqualTo("ALREADY_MERGED");
        assertThat(otherCaller.userKey()).isEqualTo("sub-b");
        assertThat(otherCaller.merged()).isFalse();

        assertThat(userKeyOf("commitment", lateCommitment)).isEqualTo(anonKey);
        IdentityRepository.AnonymousKeyState state = identityRepository.findByHash(IdentityKeys.hashToken(token)).block();
        assertThat(state).isNotNull();
        assertThat(state.mergedToUserKey()).isEqualTo("sub-a");
    }

    @Test
    void conflicting_envelope_keeps_server_row_and_sums_nothing() {
        String token = "envelope-token";
        String anonKey = IdentityKeys.anonUserKey(token);
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
        Long serverId = insertEnvelope("sub-a", "GROCERY", PERIOD_START, PERIOD_END, new BigDecimal("500.00"));
        Long anonId = insertEnvelope(anonKey, "GROCERY", PERIOD_START, PERIOD_END, new BigDecimal("200.00"));

        MergeResponse response = postMerge(authenticatedClient("sub-a"), token, null);

        assertThat(response.status()).isEqualTo("MERGED");
        assertThat(userKeyOf("budget_envelope", serverId)).isEqualTo("sub-a");
        assertThat(userKeyOf("budget_envelope", anonId)).isEqualTo("sub-a");
        assertThat(amountOfEnvelope(serverId)).isEqualByComparingTo(new BigDecimal("500.00"));
        assertThat(amountOfEnvelope(anonId)).isEqualByComparingTo(new BigDecimal("200.00"));
        assertThat(periodEndOfEnvelope(serverId)).isEqualTo(PERIOD_END);
        assertThat(periodEndOfEnvelope(anonId)).isEqualTo(PERIOD_END);
        Long rows = db
            .sql("SELECT count(*) FROM budget_envelope WHERE user_key = :userKey")
            .bind("userKey", "sub-a")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(rows).isEqualTo(2L);
    }

    @Test
    void concurrent_merges_have_one_winner() {
        String token = "concurrent-token";
        String anonKey = IdentityKeys.anonUserKey(token);
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
        Long commitmentId = insertCommitment(anonKey);

        WebTestClient firstClient = authenticatedClient("sub-a");
        WebTestClient secondClient = authenticatedClient("sub-a");
        Mono<MergeResponse> first = Mono
            .fromCallable(() -> postMerge(firstClient, token, null))
            .subscribeOn(Schedulers.boundedElastic());
        Mono<MergeResponse> second = Mono
            .fromCallable(() -> postMerge(secondClient, token, null))
            .subscribeOn(Schedulers.boundedElastic());

        List<MergeResponse> responses = Mono
            .zip(first, second)
            .map(tuple -> List.of(tuple.getT1(), tuple.getT2()))
            .block();

        assertThat(responses).isNotNull().hasSize(2);
        assertThat(responses.stream().map(MergeResponse::status).toList())
            .containsExactlyInAnyOrder("MERGED", "ALREADY_MERGED");
        assertThat(userKeyOf("commitment", commitmentId)).isEqualTo("sub-a");
        Long owned = db
            .sql("SELECT count(*) FROM commitment WHERE user_key = :userKey")
            .bind("userKey", "sub-a")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(owned).isEqualTo(1L);
        Long stillAnon = db
            .sql("SELECT count(*) FROM commitment WHERE user_key = :userKey")
            .bind("userKey", anonKey)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(stillAnon).isZero();
    }

    @Test
    void ignores_body_anon_key_and_only_uses_cookie() {
        String tokenA = "cookie-key";
        String tokenB = "body-key";
        String anonA = IdentityKeys.anonUserKey(tokenA);
        String anonB = IdentityKeys.anonUserKey(tokenB);
        identityRepository.insert(IdentityKeys.hashToken(tokenA), Instant.now()).block();
        identityRepository.insert(IdentityKeys.hashToken(tokenB), Instant.now()).block();
        Long cookieRow = insertCommitment(anonA);
        Long bodyRow = insertCommitment(anonB);

        MergeResponse response = postMerge(authenticatedClient("sub-a"), tokenA, Map.of("anonKey", tokenB));

        assertThat(response.status()).isEqualTo("MERGED");
        assertThat(response.userKey()).isEqualTo("sub-a");
        assertThat(userKeyOf("commitment", cookieRow)).isEqualTo("sub-a");
        assertThat(userKeyOf("commitment", bodyRow)).isEqualTo(anonB);
        IdentityRepository.AnonymousKeyState bodyKey = identityRepository.findByHash(IdentityKeys.hashToken(tokenB)).block();
        assertThat(bodyKey).isNotNull();
        assertThat(bodyKey.status()).isEqualTo("ACTIVE");
    }

    @Test
    void no_cookie_returns_no_anonymous_key() {
        String token = "untouched-token";
        String anonKey = IdentityKeys.anonUserKey(token);
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
        Long commitmentId = insertCommitment(anonKey);

        MergeResponse response = postMerge(authenticatedClient("sub-a"), null, null);

        assertThat(response.status()).isEqualTo("NO_ANONYMOUS_KEY");
        assertThat(response.userKey()).isEqualTo("sub-a");
        assertThat(response.merged()).isFalse();
        assertThat(userKeyOf("commitment", commitmentId)).isEqualTo(anonKey);
        IdentityRepository.AnonymousKeyState state = identityRepository.findByHash(IdentityKeys.hashToken(token)).block();
        assertThat(state).isNotNull();
        assertThat(state.status()).isEqualTo("ACTIVE");
    }

    @Test
    void anonymous_merge_is_unauthorized() {
        String token = "anon-no-jwt";
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();

        webTestClient
            .post()
            .uri("/api/identity/merge")
            .cookie("mfg_anon", token)
            .bodyValue(Map.of("anonKey", token))
            .exchange()
            .expectStatus()
            .value(status -> assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED.value()));
    }

    private WebTestClient authenticatedClient(String subject) {
        return webTestClient.mutateWith(
            mockJwt().jwt(jwt -> jwt.subject(subject)).authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
    }

    private MergeResponse postMerge(WebTestClient client, String cookieToken, Map<String, Object> body) {
        WebTestClient.RequestBodySpec spec = client.post().uri("/api/identity/merge");
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        WebTestClient.RequestHeadersSpec<?> request = body != null ? spec.bodyValue(body) : spec;
        return request.exchange().expectStatus().isOk().expectBody(MergeResponse.class).returnResult().getResponseBody();
    }

    private Long insertCommitment(String userKey) {
        return db
            .sql(
                "INSERT INTO commitment (user_key, kind, status, starts_at, deadline, city, budget_amount) " +
                    "VALUES (:userKey, 'SAVE', 'ACTIVE', :startsAt, :deadline, 'Cairo', :budgetAmount) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("startsAt", STARTS_AT)
            .bind("deadline", STARTS_AT.plusDays(30))
            .bind("budgetAmount", new BigDecimal("1000.00"))
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertCommitmentItem(Long commitmentId, BigDecimal plannedAmount) {
        return db
            .sql(
                "INSERT INTO commitment_item (planned_amount, commitment_id) VALUES (:plannedAmount, :commitmentId) RETURNING id"
            )
            .bind("plannedAmount", plannedAmount)
            .bind("commitmentId", commitmentId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertSavingsEvent(String userKey, Long commitmentItemId, BigDecimal amount) {
        return db
            .sql(
                "INSERT INTO savings_event (user_key, amount, grade, occurred_at, commitment_item_id) " +
                    "VALUES (:userKey, :amount, 'A', :occurredAt, :commitmentItemId) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("amount", amount)
            .bind("occurredAt", STARTS_AT)
            .bind("commitmentItemId", commitmentItemId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertEnvelope(
        String userKey,
        String category,
        LocalDateTime periodStart,
        LocalDateTime periodEnd,
        BigDecimal amount
    ) {
        return db
            .sql(
                "INSERT INTO budget_envelope (user_key, category, period_start, period_end, amount) " +
                    "VALUES (:userKey, :category, :periodStart, :periodEnd, :amount) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("category", category)
            .bind("periodStart", periodStart)
            .bind("periodEnd", periodEnd)
            .bind("amount", amount)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertUserCard(String userKey, Long cardProductId) {
        return db
            .sql("INSERT INTO user_card (user_key, label, card_product_id) VALUES (:userKey, 'My Card', :cardProductId) RETURNING id")
            .bind("userKey", userKey)
            .bind("cardProductId", cardProductId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertPreferenceSignal(String userKey, Long merchantId) {
        return db
            .sql(
                "INSERT INTO preference_signal (user_key, category, attribute, weight, updated_at, merchant_id) " +
                    "VALUES (:userKey, 'GROCERY', 'organic', 0.8, :updatedAt, :merchantId) RETURNING id"
            )
            .bind("userKey", userKey)
            .bind("updatedAt", STARTS_AT)
            .bind("merchantId", merchantId)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private Long insertUsageEvent(String userKey) {
        return db
            .sql(
                "INSERT INTO usage_event (feature, cost_units, occurred_at, user_key) " +
                    "VALUES ('map_session', 1, :occurredAt, :userKey) RETURNING id"
            )
            .bind("occurredAt", STARTS_AT)
            .bind("userKey", userKey)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private String userKeyOf(String table, Long id) {
        return db
            .sql("SELECT user_key FROM " + table + " WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
    }

    private String ownerThroughCommitment(Long itemId) {
        return db
            .sql("SELECT c.user_key FROM commitment_item ci JOIN commitment c ON c.id = ci.commitment_id WHERE ci.id = :id")
            .bind("id", itemId)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
    }

    private BigDecimal amountOfEnvelope(Long id) {
        return db
            .sql("SELECT amount FROM budget_envelope WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get(0, BigDecimal.class))
            .one()
            .block();
    }

    private LocalDateTime periodEndOfEnvelope(Long id) {
        return db
            .sql("SELECT period_end FROM budget_envelope WHERE id = :id")
            .bind("id", id)
            .map((row, metadata) -> row.get(0, LocalDateTime.class))
            .one()
            .block();
    }
}
