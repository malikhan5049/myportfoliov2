package com.okta.developer.mfg.service.metering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MeteringProperties;
import com.okta.developer.mfg.config.MeteringProperties.FeatureQuota;
import com.okta.developer.mfg.repository.MeteringRepository;
import com.okta.developer.mfg.service.ledger.ConfirmService;
import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import com.okta.developer.mfg.service.ledger.LedgerViews.LedgerResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.EntitlementsResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.FeatureEntitlement;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class MeteringServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    private static final Instant PERIOD_START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PERIOD_END = Instant.parse("2027-01-01T00:00:00Z");

    @Mock
    private MeteringRepository repository;

    @Mock
    private ConfirmService confirmService;

    private MeteringService service;

    @BeforeEach
    void setUp() {
        MeteringProperties properties = new MeteringProperties(
            Map.of(
                "map_session",
                new FeatureQuota(10L, 1),
                "place_search",
                new FeatureQuota(5L, 1),
                "route_search",
                new FeatureQuota(4L, 2)
            )
        );
        service = new MeteringService(repository, confirmService, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void entitlements_lists_sorted_features_with_period_usage_and_credits() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 10L, 4L))));
        when(repository.sumUsage("user-1", "map_session", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(3L));
        when(repository.sumUsage("user-1", "place_search", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(0L));
        when(repository.sumUsage("user-1", "route_search", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(1L));

        EntitlementsResponse response = service.entitlements("user-1").block();

        assertThat(response).isNotNull();
        assertThat(response.periodStart()).isEqualTo(PERIOD_START);
        assertThat(response.periodEnd()).isEqualTo(PERIOD_END);
        assertThat(response.features()).containsExactly(
            new FeatureEntitlement("map_session", 10L, 1, 3L, 10L, 20L, 17L, true),
            new FeatureEntitlement("place_search", 5L, 1, 0L, 0L, 5L, 5L, true),
            new FeatureEntitlement("route_search", 4L, 2, 1L, 4L, 8L, 7L, true)
        );
    }

    @Test
    void record_inserts_configured_cost_units_when_allowed() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 0L, 0L))));
        when(repository.sumUsage("user-1", "map_session", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(3L));
        when(repository.insertUsage("user-1", "map_session", 1, NOW)).thenReturn(Mono.<Void>empty());

        UsageResponse response = service.record("user-1", "map_session").block();

        assertThat(response).isEqualTo(new UsageResponse(true, "map_session", 1, 4L, 10L, 0L, 6L, PERIOD_START, PERIOD_END));
        verify(repository).insertUsage("user-1", "map_session", 1, NOW);
    }

    @Test
    void record_denied_at_limit_returns_not_allowed_without_inserting() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 0L, 0L))));
        when(repository.sumUsage("user-1", "map_session", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(10L));

        UsageResponse response = service.record("user-1", "map_session").block();

        assertThat(response).isEqualTo(new UsageResponse(false, "map_session", 1, 10L, 10L, 0L, 0L, PERIOD_START, PERIOD_END));
        verify(repository, never()).insertUsage(anyString(), anyString(), anyInt(), any(Instant.class));
    }

    @Test
    void record_unknown_feature_fails_bad_request() {
        assertThatThrownBy(() -> service.record("user-1", "concierge_answer").block()).isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
                assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.BAD_REQUEST.value());
                assertThat(error.getReason()).isEqualTo("Unknown metered feature");
            }
        );
        verifyNoInteractions(repository, confirmService);
    }

    @Test
    void record_applies_earned_credits_capped_at_twice_the_limit() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 30L, 0L))));
        when(repository.sumUsage("user-1", "map_session", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(0L));
        when(repository.insertUsage("user-1", "map_session", 1, NOW)).thenReturn(Mono.<Void>empty());

        UsageResponse response = service.record("user-1", "map_session").block();

        assertThat(response).isEqualTo(new UsageResponse(true, "map_session", 1, 1L, 10L, 20L, 29L, PERIOD_START, PERIOD_END));
    }

    @Test
    void record_route_search_charges_configured_two_cost_units() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 0L, 4L))));
        when(repository.sumUsage("user-1", "route_search", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(2L));
        when(repository.insertUsage("user-1", "route_search", 2, NOW)).thenReturn(Mono.<Void>empty());

        UsageResponse response = service.record("user-1", "route_search").block();

        assertThat(response).isEqualTo(new UsageResponse(true, "route_search", 2, 4L, 4L, 4L, 4L, PERIOD_START, PERIOD_END));
        verify(repository).insertUsage("user-1", "route_search", 2, NOW);
    }

    @Test
    void record_denied_when_remaining_is_less_than_cost_units() {
        when(confirmService.ledger("user-1")).thenReturn(Mono.just(ledger(new CreditSummary(0, 0, 0L, 0L))));
        when(repository.sumUsage("user-1", "route_search", PERIOD_START, PERIOD_END)).thenReturn(Mono.just(3L));

        UsageResponse response = service.record("user-1", "route_search").block();

        assertThat(response).isEqualTo(new UsageResponse(false, "route_search", 2, 3L, 4L, 0L, 1L, PERIOD_START, PERIOD_END));
        verify(repository, never()).insertUsage(anyString(), anyString(), anyInt(), any(Instant.class));
    }

    private static LedgerResponse ledger(CreditSummary credits) {
        return new LedgerResponse(BigDecimal.ZERO, List.of(), credits);
    }
}
