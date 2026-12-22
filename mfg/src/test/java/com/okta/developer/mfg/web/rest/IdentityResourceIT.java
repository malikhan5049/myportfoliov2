package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.service.identity.IdentityKeys;
import com.okta.developer.mfg.service.identity.IdentityService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.ResponseStatusException;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class IdentityResourceIT {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    IdentityService identityService;

    @Autowired
    IdentityRepository identityRepository;

    @Autowired
    DatabaseClient db;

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
    void anonymous_post_issues_http_only_cookie_and_stores_only_the_hash() {
        EntityExchangeResult<byte[]> result = postAnonymous(null);

        String setCookie = result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("mfg_anon=").contains("HttpOnly").contains("SameSite=Lax").contains("Path=/");
        String token = cookieToken(result);
        assertThat(token).hasSizeGreaterThanOrEqualTo(43);
        assertThat(userKeyOf(result)).isEqualTo("anon:" + token).startsWith("anon:");

        Long rows = countRows();
        assertThat(rows).isEqualTo(1L);
        Long rawTokenRows = db
            .sql("SELECT count(*) FROM anonymous_key WHERE key_hash = :raw")
            .bind("raw", token)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(rawTokenRows).isZero();
        String storedHash = db
            .sql("SELECT key_hash FROM anonymous_key")
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
        assertThat(storedHash).isEqualTo(IdentityKeys.hashToken(token)).matches("^[0-9a-f]{64}$");
    }

    @Test
    void repeat_with_cookie_reuses_key_and_forged_cookie_issues_new_key() {
        EntityExchangeResult<byte[]> first = postAnonymous(null);
        String token = cookieToken(first);
        String userKey = userKeyOf(first);

        EntityExchangeResult<byte[]> second = postAnonymous(token);
        assertThat(userKeyOf(second)).isEqualTo(userKey);
        assertThat(countRows()).isEqualTo(1L);

        EntityExchangeResult<byte[]> forged = postAnonymous("forged-token-value");
        assertThat(userKeyOf(forged)).startsWith("anon:").isNotEqualTo(userKey);
        assertThat(countRows()).isEqualTo(2L);
    }

    @Test
    void resolve_user_key_prefers_jwt_subject_even_with_valid_cookie() {
        String token = "jwt-wins-token";
        identityRepository.insert(IdentityKeys.hashToken(token), NOW).block();
        MockServerWebExchange exchange = exchangeWithCookie(token);
        Jwt jwt = Jwt.withTokenValue("jwt-token").header("alg", "none").subject("sub-1").build();

        String resolved = identityService
            .resolveUserKey(exchange)
            .contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt)))
            .block();

        assertThat(resolved).isEqualTo("sub-1");
    }

    @Test
    void resolve_user_key_uses_active_anonymous_cookie() {
        String token = "active-anon-token";
        identityRepository.insert(IdentityKeys.hashToken(token), NOW).block();

        String resolved = identityService.resolveUserKey(exchangeWithCookie(token)).block();

        assertThat(resolved).isEqualTo("anon:" + token);
    }

    @Test
    void resolve_user_key_without_identity_fails_401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/test").build());

        assertThatThrownBy(() -> identityService.resolveUserKey(exchange).block())
            .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );
    }

    @Test
    void resolve_user_key_with_tombstoned_cookie_fails_401() {
        String token = "tombstoned-token";
        String hash = IdentityKeys.hashToken(token);
        identityRepository.insert(hash, NOW).block();
        assertThat(identityRepository.tombstoneIfActive(hash, "sub-1", NOW).block()).isTrue();

        MockServerWebExchange exchange = exchangeWithCookie(token);

        assertThatThrownBy(() -> identityService.resolveUserKey(exchange).block())
            .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );
    }

    private EntityExchangeResult<byte[]> postAnonymous(String cookieToken) {
        WebTestClient.RequestBodySpec spec = webTestClient.post().uri("/api/identity/anonymous");
        if (cookieToken != null) {
            spec = spec.cookie("mfg_anon", cookieToken);
        }
        return spec.exchange().expectStatus().isOk().expectBody().returnResult();
    }

    private MockServerWebExchange exchangeWithCookie(String token) {
        return MockServerWebExchange.from(
            MockServerHttpRequest.post("/api/me/test").cookie(new HttpCookie("mfg_anon", token)).build()
        );
    }

    private Long countRows() {
        return db
            .sql("SELECT count(*) FROM anonymous_key")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private static String cookieToken(EntityExchangeResult<byte[]> result) {
        String setCookie = result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).as("Set-Cookie header").isNotNull();
        String prefix = "mfg_anon=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        assertThat(start).isGreaterThan(prefix.length() - 1);
        int end = setCookie.indexOf(';', start);
        return end < 0 ? setCookie.substring(start) : setCookie.substring(start, end);
    }

    private static String userKeyOf(EntityExchangeResult<byte[]> result) {
        String body = new String(result.getResponseBody(), StandardCharsets.UTF_8);
        String prefix = "\"userKey\":\"";
        int start = body.indexOf(prefix);
        assertThat(start).as("body should contain userKey: %s", body).isGreaterThanOrEqualTo(0);
        start += prefix.length();
        int end = body.indexOf('"', start);
        return body.substring(start, end);
    }
}
