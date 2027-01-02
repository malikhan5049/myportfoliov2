package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BankInsightRow;
import com.okta.developer.mfg.repository.FacetEntry;
import com.okta.developer.mfg.repository.OfferInsightsAggregate;
import com.okta.developer.mfg.repository.OfferInsightsRepository;
import com.okta.developer.mfg.repository.StoreInsightRow;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class OfferInsightsServiceTest {

    private static final Instant START = Instant.parse("2026-12-29T18:40:00.987Z");

    private static final OfferInsightsAggregate SAMPLE = new OfferInsightsAggregate(
        3L,
        List.of(new BankInsightRow("SAIB", 2L, 1L)),
        List.of(new StoreInsightRow(42L, "lulu", "lulu", "LuLu", "LuLu AR", 2L)),
        List.of(new FacetEntry("food_drink.grocery", 2L)),
        List.of(new FacetEntry("coupon_code", 1L))
    );

    private static final OfferInsightsResponse SNAPSHOT_RESPONSE = new OfferInsightsResponse(
        "ALL_ACTIVE",
        Instant.parse("2026-12-29T18:39:00Z"),
        9L,
        2L,
        1L,
        List.of(new OfferInsightsResponse.BankInsight("SAIB", 1L, 1L)),
        List.of(new OfferInsightsResponse.StoreInsight(7L, "snapshot-store", null, "Snapshot", null, 9L)),
        List.of(new OfferInsightsResponse.TermInsight("food_drink", 9L)),
        List.of(new OfferInsightsResponse.TermInsight("coupon_code", 9L))
    );

    @Test
    void caches_aggregate_for_sixty_seconds_per_key_and_records_duration_metric() {
        CountingRepository repository = new CountingRepository();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        TestClock clock = new TestClock(START);
        OfferInsightsService service = new OfferInsightsService(
            repository,
            emptySnapshots(),
            lifecycle(7),
            features(true, true),
            registry,
            clock
        );

        OfferInsightsResponse first = service.insights(null).block();
        assertThat(first).isNotNull();
        assertThat(first.scope()).isEqualTo("ALL_ACTIVE");
        assertThat(first.asOf()).isEqualTo(Instant.parse("2026-12-29T18:40:00Z"));
        assertThat(first.totalOffers()).isEqualTo(3L);
        assertThat(first.totalIssuers()).isEqualTo(1L);
        assertThat(first.totalStores()).isEqualTo(1L);
        assertThat(first.banks()).containsExactly(new OfferInsightsResponse.BankInsight("SAIB", 2L, 1L));
        assertThat(first.stores()).containsExactly(new OfferInsightsResponse.StoreInsight(42L, "lulu", "lulu", "LuLu", "LuLu AR", 2L));
        assertThat(first.categories()).containsExactly(new OfferInsightsResponse.TermInsight("food_drink.grocery", 2L));
        assertThat(first.offerTypes()).containsExactly(new OfferInsightsResponse.TermInsight("coupon_code", 1L));

        service.insights(null).block();
        assertThat(repository.calls.get()).as("same key within 60s must reuse the cache").isEqualTo(1);

        clock.advance(Duration.ofSeconds(59));
        service.insights("  sa  ").block();
        assertThat(repository.calls.get()).as("different country key must query again").isEqualTo(2);
        assertThat(repository.lastCountry.get()).isEqualTo("SA");
        assertThat(repository.lastTtl.get()).isEqualTo(7);

        service.insights("sa").block();
        assertThat(repository.calls.get()).as("lowercase country reuses the uppercase cache key").isEqualTo(2);

        clock.advance(Duration.ofSeconds(2));
        service.insights(null).block();
        assertThat(repository.calls.get()).as("cache entry expires after 60 seconds").isEqualTo(3);

        Timer timer = registry.find("mfg.offer.insights.duration").timer();
        assertThat(timer).as("duration timer must be registered").isNotNull();
        assertThat(timer.count()).isEqualTo(3L);
    }

    @Test
    void flag_off_returns_404() {
        CountingRepository repository = new CountingRepository();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OfferInsightsSnapshotService snapshots = emptySnapshots();
        OfferInsightsService service = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(false, true),
            registry,
            new TestClock(START)
        );

        StepVerifier.create(service.insights(null))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ResponseStatusException.class);
                assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            })
            .verify();
        StepVerifier.create(service.insights("SA"))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ResponseStatusException.class);
                assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            })
            .verify();

        assertThat(repository.calls.get()).isZero();
        assertThat(registry.find("mfg.offer.insights.duration").timer()).isNull();
    }

    @Test
    void invalid_country_code_is_rejected() {
        CountingRepository repository = new CountingRepository();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OfferInsightsService service = new OfferInsightsService(
            repository,
            emptySnapshots(),
            lifecycle(7),
            features(true, true),
            registry,
            new TestClock(START)
        );

        for (String invalid : List.of("SAU", "A", "S1", "  ", "S-A", "A%A")) {
            StepVerifier.create(service.insights(invalid))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(ResponseStatusException.class);
                    ResponseStatusException statusError = (ResponseStatusException) error;
                    assertThat(statusError.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(statusError.getReason()).isEqualTo("countryCode must be a 2-letter ISO code");
                })
                .verify();
        }
        assertThat(repository.calls.get()).isZero();

        assertThat(service.insights("sa").block()).isNotNull();
        assertThat(repository.calls.get()).isEqualTo(1);
        assertThat(repository.lastCountry.get()).isEqualTo("SA");
    }

    @Test
    void taxonomy_flag_off_returns_empty_categories_and_offer_types_but_keeps_other_aggregates() {
        CountingRepository repository = new CountingRepository();
        OfferInsightsService service = new OfferInsightsService(
            repository,
            emptySnapshots(),
            lifecycle(7),
            features(true, false),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );

        OfferInsightsResponse response = service.insights(null).block();
        assertThat(response).isNotNull();
        assertThat(response.totalOffers()).isEqualTo(3L);
        assertThat(response.banks()).hasSize(1);
        assertThat(response.stores()).hasSize(1);
        assertThat(response.categories()).isEmpty();
        assertThat(response.offerTypes()).isEmpty();
    }

    @Test
    void coalesces_concurrent_cache_miss_aggregations() {
        AtomicInteger aggregateCalls = new AtomicInteger();
        OfferInsightsRepository repository = new OfferInsightsRepository(null) {
            @Override
            public Mono<OfferInsightsAggregate> aggregate(String countryCodeOrNull, int freshnessTtlDays) {
                return Mono.defer(() -> {
                    aggregateCalls.incrementAndGet();
                    return Mono.just(SAMPLE);
                });
            }
        };
        OfferInsightsService service = new OfferInsightsService(
            repository,
            emptySnapshots(),
            lifecycle(7),
            features(true, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );

        List<OfferInsightsResponse> responses = Flux.merge(service.insights(null), service.insights(null)).collectList().block();

        assertThat(responses).hasSize(2);
        assertThat(aggregateCalls.get()).as("concurrent cold calls must share one aggregation").isEqualTo(1);
        assertThat(responses.get(0)).usingRecursiveComparison().isEqualTo(responses.get(1));
        assertThat(responses.get(0).totalOffers()).isEqualTo(3L);
    }

    @Test
    void failed_aggregation_is_not_cached_and_can_be_retried() {
        AtomicInteger calls = new AtomicInteger();
        OfferInsightsRepository repository = new OfferInsightsRepository(null) {
            @Override
            public Mono<OfferInsightsAggregate> aggregate(String countryCodeOrNull, int freshnessTtlDays) {
                return Mono.defer(() -> {
                    if (calls.incrementAndGet() == 1) {
                        return Mono.error(new IllegalStateException("aggregate failed"));
                    }
                    return Mono.just(SAMPLE);
                });
            }
        };
        OfferInsightsService service = new OfferInsightsService(
            repository,
            emptySnapshots(),
            lifecycle(7),
            features(true, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );

        StepVerifier.create(service.insights(null)).expectError(IllegalStateException.class).verify();
        OfferInsightsResponse retry = service.insights(null).block();

        assertThat(retry).isNotNull();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void fresh_snapshot_is_served_without_querying_the_aggregate() {
        CountingRepository repository = new CountingRepository();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OfferInsightsSnapshotService snapshots = mock(OfferInsightsSnapshotService.class);
        when(snapshots.read(any())).thenReturn(Mono.just(SNAPSHOT_RESPONSE));
        OfferInsightsService service = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(true, true),
            registry,
            new TestClock(START)
        );

        OfferInsightsResponse response = service.insights(" sa ").block();

        assertThat(response).isSameAs(SNAPSHOT_RESPONSE);
        assertThat(repository.calls.get()).as("a fresh snapshot must bypass the live aggregate").isZero();
        verify(snapshots).read("SA");
        assertThat(registry.find("mfg.offer.insights.duration").timer()).isNull();

        OfferInsightsResponse global = service.insights(null).block();
        assertThat(global).isSameAs(SNAPSHOT_RESPONSE);
        verify(snapshots).read(null);
        assertThat(repository.calls.get()).isZero();
    }

    @Test
    void stale_or_missing_snapshot_falls_back_to_the_live_aggregate() {
        CountingRepository repository = new CountingRepository();
        OfferInsightsSnapshotService snapshots = mock(OfferInsightsSnapshotService.class);
        when(snapshots.read(any())).thenReturn(Mono.empty());
        OfferInsightsService service = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(true, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );

        OfferInsightsResponse response = service.insights("SA").block();

        assertThat(response).isNotNull();
        assertThat(response.totalOffers()).isEqualTo(3L);
        assertThat(repository.calls.get()).isEqualTo(1);
        verify(snapshots).read("SA");
    }

    @Test
    void snapshot_read_error_falls_back_to_the_live_aggregate_instead_of_failing() {
        CountingRepository repository = new CountingRepository();
        OfferInsightsSnapshotService snapshots = mock(OfferInsightsSnapshotService.class);
        when(snapshots.read(any())).thenReturn(Mono.error(new IllegalStateException("snapshot store down")));
        OfferInsightsService service = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(true, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );

        OfferInsightsResponse response = service.insights(null).block();

        assertThat(response).isNotNull();
        assertThat(response.totalOffers()).isEqualTo(3L);
        assertThat(repository.calls.get()).isEqualTo(1);
    }

    @Test
    void snapshot_is_not_read_when_flag_is_off_or_country_code_is_invalid() {
        CountingRepository repository = new CountingRepository();
        OfferInsightsSnapshotService snapshots = emptySnapshots();
        OfferInsightsService flagOff = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(false, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );
        StepVerifier.create(flagOff.insights(null)).expectError(ResponseStatusException.class).verify();

        OfferInsightsService enabled = new OfferInsightsService(
            repository,
            snapshots,
            lifecycle(7),
            features(true, true),
            new SimpleMeterRegistry(),
            new TestClock(START)
        );
        StepVerifier.create(enabled.insights("SAU")).expectError(ResponseStatusException.class).verify();

        verify(snapshots, org.mockito.Mockito.never()).read(any());
    }

    private static OfferInsightsSnapshotService emptySnapshots() {
        OfferInsightsSnapshotService snapshots = mock(OfferInsightsSnapshotService.class);
        when(snapshots.read(any())).thenReturn(Mono.empty());
        return snapshots;
    }

    private static OfferLifecycleProperties lifecycle(int freshnessTtlDays) {
        return new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            "",
            freshnessTtlDays,
            3,
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            200,
            Duration.ofMinutes(2)
        );
    }

    private static MfgFeatureProperties features(boolean insights, boolean taxonomy) {
        return new MfgFeatureProperties(
            new MfgFeatureProperties.Toggle(taxonomy),
            new MfgFeatureProperties.Toggle(false),
            new MfgFeatureProperties.Toggle(insights)
        );
    }

    private static final class CountingRepository extends OfferInsightsRepository {

        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicReference<String> lastCountry = new AtomicReference<>();
        private final AtomicInteger lastTtl = new AtomicInteger();

        CountingRepository() {
            super(nullDatabaseClient());
        }

        private static DatabaseClient nullDatabaseClient() {
            return null;
        }

        @Override
        public Mono<OfferInsightsAggregate> aggregate(String countryCodeOrNull, int freshnessTtlDays) {
            calls.incrementAndGet();
            lastCountry.set(countryCodeOrNull);
            lastTtl.set(freshnessTtlDays);
            return Mono.just(SAMPLE);
        }
    }

    private static final class TestClock extends Clock {

        private final AtomicReference<Instant> current;
        private final ZoneId zone = ZoneOffset.UTC;

        TestClock(Instant start) {
            this.current = new AtomicReference<>(start);
        }

        void advance(Duration duration) {
            current.updateAndGet(instant -> instant.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
