package com.okta.developer.mfg.service.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

class OfferTaxonomyServiceTest {

    private static final Instant START = Instant.parse("2027-01-01T10:00:00Z");
    private static final NearbyQuery QUERY = new NearbyQuery(24.7136, 46.6753, 5_000, null, null, 6);

    private TaxonomyRepository repository;
    private OfferTaxonomyClassifier classifier;
    private OfferCandidateRepository candidates;
    private TestClock clock;
    private OfferTaxonomyService service;

    @BeforeEach
    void setUp() {
        repository = mock(TaxonomyRepository.class);
        classifier = mock(OfferTaxonomyClassifier.class);
        candidates = mock(OfferCandidateRepository.class);
        clock = new TestClock(START);
        when(repository.fillZeroCounts(any(), eq("DOMAIN"))).thenReturn(Mono.just(List.of()));
        when(repository.fillZeroCounts(any(), eq("OFFER_TYPE"))).thenReturn(Mono.just(List.of()));
        service = new OfferTaxonomyService(repository, classifier, candidates, clock);
    }

    @Test
    void caches_facets_for_sixty_seconds_and_recomputes_after_expiry() {
        AtomicInteger computeCalls = new AtomicInteger();
        when(candidates.computeFacets(eq(QUERY), anyInt(), eq(true), eq(true))).thenReturn(
            Mono.defer(() -> {
                computeCalls.incrementAndGet();
                return Mono.just(new FacetCounts(List.of(), List.of()));
            })
        );

        FacetCounts first = service.facets(QUERY, 7).block();
        FacetCounts second = service.facets(QUERY, 7).block();

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(computeCalls.get()).as("same query and ttl within 60s must reuse the cache").isEqualTo(1);

        clock.advance(Duration.ofSeconds(61));
        service.facets(QUERY, 7).block();
        assertThat(computeCalls.get()).as("facet cache expires after 60 seconds").isEqualTo(2);

        service.facets(QUERY, 3).block();
        assertThat(computeCalls.get()).as("a different freshness ttl is a distinct cache key").isEqualTo(3);
    }

    @Test
    void coalesces_concurrent_cache_miss_computations() {
        AtomicInteger computeCalls = new AtomicInteger();
        Sinks.One<FacetCounts> sink = Sinks.one();
        when(candidates.computeFacets(eq(QUERY), eq(7), eq(true), eq(true))).thenReturn(
            Mono.defer(() -> {
                computeCalls.incrementAndGet();
                return sink.asMono();
            })
        );

        CompletableFuture<List<FacetCounts>> results = Flux
            .merge(service.facets(QUERY, 7), service.facets(QUERY, 7))
            .collectList()
            .toFuture();
        sink.tryEmitValue(new FacetCounts(List.of(), List.of()));

        List<FacetCounts> computed = results.join();
        assertThat(computed).hasSize(2);
        assertThat(computed.get(0)).usingRecursiveComparison().isEqualTo(computed.get(1));
        assertThat(computeCalls.get()).as("concurrent cold facet calls must share one computation").isEqualTo(1);
    }

    @Test
    void failed_facet_computation_is_not_cached_and_can_be_retried() {
        AtomicInteger computeCalls = new AtomicInteger();
        when(candidates.computeFacets(eq(QUERY), eq(7), eq(true), eq(true))).thenReturn(
            Mono.defer(() -> {
                if (computeCalls.incrementAndGet() == 1) {
                    return Mono.error(new IllegalStateException("facets failed"));
                }
                return Mono.just(new FacetCounts(List.of(), List.of()));
            })
        );

        StepVerifier.create(service.facets(QUERY, 7)).expectError(IllegalStateException.class).verify();
        FacetCounts retry = service.facets(QUERY, 7).block();

        assertThat(retry).isNotNull();
        assertThat(computeCalls.get()).isEqualTo(2);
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
