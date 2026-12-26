package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.metering.MeteringService;
import com.okta.developer.mfg.service.metering.MeteringViews.EntitlementsResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.FeatureEntitlement;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageRequest;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class MeUsageResourceTest {

    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant END = Instant.parse("2027-01-01T00:00:00Z");

    @Mock
    private IdentityService identityService;

    @Mock
    private MeteringService meteringService;

    private MeUsageResource resource;

    @BeforeEach
    void setUp() {
        resource = new MeUsageResource(identityService, meteringService);
    }

    @Test
    void entitlements_delegates_the_resolved_user_key() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/me/entitlements").build());
        EntitlementsResponse expected = new EntitlementsResponse(
            List.of(new FeatureEntitlement("map_session", 120L, 1, 0L, 0L, 120L, 120L, true)),
            START,
            END
        );
        when(identityService.resolveUserKey(exchange)).thenReturn(Mono.just("anon:token-1"));
        when(meteringService.entitlements("anon:token-1")).thenReturn(Mono.just(expected));

        assertThat(resource.entitlements(exchange).block()).isEqualTo(expected);
        verify(meteringService).entitlements("anon:token-1");
    }

    @Test
    void usage_with_missing_body_fails_bad_request_without_resolving_identity() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/usage").build());

        assertThatThrownBy(() -> resource.recordUsage(exchange, null).block()).isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
                assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
                assertThat(error.getReason()).isEqualTo("Feature is required");
            }
        );
        verifyNoInteractions(identityService, meteringService);
    }

    @Test
    void usage_with_blank_or_null_feature_fails_bad_request_without_resolving_identity() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/usage").build());

        for (UsageRequest body : List.of(new UsageRequest("   "), new UsageRequest(""))) {
            assertThatThrownBy(() -> resource.recordUsage(exchange, body).block()).isInstanceOfSatisfying(
                ResponseStatusException.class,
                error -> {
                    assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
                    assertThat(error.getReason()).isEqualTo("Feature is required");
                }
            );
        }
        assertThatThrownBy(() -> resource.recordUsage(exchange, new UsageRequest(null)).block()).isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
                assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
                assertThat(error.getReason()).isEqualTo("Feature is required");
            }
        );
        verifyNoInteractions(identityService, meteringService);
    }

    @Test
    void usage_trims_the_feature_and_records_for_the_resolved_user_key() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/usage").build());
        UsageResponse expected = new UsageResponse(true, "map_session", 1, 1L, 120L, 0L, 119L, START, END);
        when(identityService.resolveUserKey(exchange)).thenReturn(Mono.just("sub-1"));
        when(meteringService.record("sub-1", "map_session")).thenReturn(Mono.just(expected));

        assertThat(resource.recordUsage(exchange, new UsageRequest("  map_session  ")).block()).isEqualTo(expected);
        verify(meteringService).record("sub-1", "map_session");
    }

    @Test
    void usage_returns_denied_response_without_error() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/usage").build());
        UsageResponse denied = new UsageResponse(false, "map_session", 1, 120L, 120L, 0L, 0L, START, END);
        when(identityService.resolveUserKey(exchange)).thenReturn(Mono.just("anon:token-1"));
        when(meteringService.record("anon:token-1", "map_session")).thenReturn(Mono.just(denied));

        UsageResponse response = resource.recordUsage(exchange, new UsageRequest("map_session")).block();

        assertThat(response).isEqualTo(denied);
        assertThat(response.allowed()).isFalse();
    }

    @Test
    void identity_resolution_errors_propagate_unauthorized() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/me/usage").build());
        when(identityService.resolveUserKey(exchange)).thenReturn(
            Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Anonymous identity required"))
        );

        assertThatThrownBy(() -> resource.recordUsage(exchange, new UsageRequest("map_session")).block()).isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        verifyNoInteractions(meteringService);
    }
}
