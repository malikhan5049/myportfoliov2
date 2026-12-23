package com.okta.developer.mfg.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.config.PublicRateLimitProperties;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.WebFilterChain;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@TestPropertySource(
    properties = {
        "mfg.rate-limit.enabled=true",
        "mfg.rate-limit.capacity=2",
        "mfg.rate-limit.refill-per-second=0.001",
    }
)
class PublicRateLimitFilterIT {

    private static final String NEARBY = "/api/offers/nearby?lat=24.7136&lon=46.6753";

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void throttlesAllowlistedPublicGetsAndLeavesNonPublicEndpointsUntouched() {
        webTestClient.get().uri(NEARBY).exchange().expectStatus().isOk();
        webTestClient.get().uri(NEARBY).exchange().expectStatus().isOk();

        EntityExchangeResult<String> throttled = webTestClient
            .get()
            .uri(NEARBY)
            .exchange()
            .expectStatus()
            .isEqualTo(429)
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.parseMediaType("application/problem+json"))
            .expectHeader()
            .exists("Retry-After")
            .expectHeader()
            .exists("RateLimit-Limit")
            .expectHeader()
            .exists("RateLimit-Remaining")
            .expectHeader()
            .exists("RateLimit-Reset")
            .expectBody(String.class)
            .returnResult();

        assertThat(throttled.getResponseHeaders().getFirst("Content-Type")).contains("problem+json");
        String retryAfter = throttled.getResponseHeaders().getFirst("Retry-After");
        assertThat(retryAfter).isNotBlank();
        assertThat(Integer.parseInt(retryAfter)).isPositive();
        assertThat(throttled.getResponseBody()).contains("\"status\":429").contains("\"title\"");

        // The social-proof GET is on the same public allowlist and is throttled by the same exhausted bucket.
        webTestClient
            .get()
            .uri("/api/public/offers/1/social-proof")
            .exchange()
            .expectStatus()
            .isEqualTo(429);

        // A spoofed X-Forwarded-For from an untrusted peer does not create a new bucket.
        webTestClient
            .get()
            .uri(NEARBY)
            .header("X-Forwarded-For", "203.0.113.99")
            .exchange()
            .expectStatus()
            .isEqualTo(429);

        // Non-public endpoints are untouched by the rate limiter (auth failure, not 429).
        webTestClient
            .get()
            .uri("/api/offers/1")
            .exchange()
            .expectStatus()
            .value(status -> assertThat(status).isNotEqualTo(429));
    }

    @Test
    void trustedProxyForwardedForValuesConsumeSeparateBuckets() throws Exception {
        PublicRateLimitProperties properties = new PublicRateLimitProperties(
            true,
            2,
            1.0,
            List.of("10.0.0.0/8"),
            10000,
            Duration.ofMinutes(10)
        );
        PublicRateLimitFilter filter = new PublicRateLimitFilter(
            properties,
            new ClientIpResolver(properties.trustedProxies()),
            Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC)
        );

        WebFilterChain chain = exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.OK);
            return exchange.getResponse().setComplete();
        };

        assertThat(status(filter, chain, "10.1.1.1", "203.0.113.10")).isEqualTo(200);
        assertThat(status(filter, chain, "10.1.1.1", "203.0.113.10")).isEqualTo(200);
        // A distinct forwarded client behind the trusted proxy gets its own bucket.
        assertThat(status(filter, chain, "10.1.1.1", "203.0.113.11")).isEqualTo(200);
        // The first client is exhausted.
        assertThat(status(filter, chain, "10.1.1.1", "203.0.113.10")).isEqualTo(429);
    }

    @Test
    void throttlesAnonymousIdentityIssuancePostsAndLeavesOtherPostsUntouched() {
        PublicRateLimitProperties properties = new PublicRateLimitProperties(
            true,
            2,
            0.001,
            List.of(),
            10000,
            Duration.ofMinutes(10)
        );
        PublicRateLimitFilter filter = new PublicRateLimitFilter(
            properties,
            new ClientIpResolver(properties.trustedProxies()),
            Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC)
        );

        WebFilterChain chain = exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.OK);
            return exchange.getResponse().setComplete();
        };

        assertThat(statusOf(filter, chain, post("/api/identity/anonymous"))).isEqualTo(200);
        assertThat(statusOf(filter, chain, post("/api/identity/anonymous"))).isEqualTo(200);
        assertThat(statusOf(filter, chain, post("/api/identity/anonymous"))).isEqualTo(429);

        // Other POSTs are not on the public bucket and pass through untouched.
        assertThat(statusOf(filter, chain, post("/api/offers/nearby"))).isEqualTo(200);
        assertThat(statusOf(filter, chain, post("/api/identity/merge"))).isEqualTo(200);
    }

    private static MockServerHttpRequest post(String uri) {
        return MockServerHttpRequest
            .post(uri)
            .remoteAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), 5555))
            .build();
    }

    private static int statusOf(PublicRateLimitFilter filter, WebFilterChain chain, MockServerHttpRequest request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        filter.filter(exchange, chain).block(Duration.ofSeconds(5));
        HttpStatusCode code = exchange.getResponse().getStatusCode();
        return code != null ? code.value() : 200;
    }

    private static int status(PublicRateLimitFilter filter, WebFilterChain chain, String remote, String forwardedFor) throws Exception {
        MockServerHttpRequest request = MockServerHttpRequest
            .get("/api/offers/nearby?lat=24.7136&lon=46.6753")
            .remoteAddress(new InetSocketAddress(InetAddress.getByName(remote), 5555))
            .header("X-Forwarded-For", forwardedFor)
            .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        filter.filter(exchange, chain).block(Duration.ofSeconds(5));
        HttpStatusCode code = exchange.getResponse().getStatusCode();
        return code != null ? code.value() : 200;
    }
}
