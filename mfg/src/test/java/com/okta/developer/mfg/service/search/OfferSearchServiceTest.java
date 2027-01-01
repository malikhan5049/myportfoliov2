package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.matching.CityResolver;
import com.okta.developer.mfg.service.matching.NearbyBusinessService;
import com.okta.developer.mfg.service.matching.OfferMatchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class OfferSearchServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;
    private static final int RADIUS_METRES = 5_000;
    private static final Instant START = Instant.parse("2027-01-01T10:00:00Z");

    private OfferCandidateRepository candidates;
    private OfferLifecycleProperties properties;
    private CityRegistry cityRegistry;
    private OfferMarketPolicy marketPolicy;
    private OfferRankingService ranking;
    private MfgFeatureProperties features;
    private OfferTaxonomyService taxonomy;
    private NearbyBusinessService nearbyBusiness;
    private OfferMatchService matchService;
    private OfferMatchRepository matchProfiles;
    private CityResolver cityResolver;
    private OfferSearchMetrics metrics;
    private TestClock clock;
    private OfferSearchService service;

    @BeforeEach
    void setUp() {
        candidates = mock(OfferCandidateRepository.class);
        properties = mock(OfferLifecycleProperties.class);
        cityRegistry = mock(CityRegistry.class);
        marketPolicy = mock(OfferMarketPolicy.class);
        ranking = mock(OfferRankingService.class);
        features = mock(MfgFeatureProperties.class);
        taxonomy = mock(OfferTaxonomyService.class);
        nearbyBusiness = mock(NearbyBusinessService.class);
        matchService = mock(OfferMatchService.class);
        matchProfiles = mock(OfferMatchRepository.class);
        cityResolver = mock(CityResolver.class);
        metrics = mock(OfferSearchMetrics.class);
        clock = new TestClock(START);

        when(properties.freshnessTtlDays()).thenReturn(7);
        when(marketPolicy.resolve(anyDouble(), anyDouble(), any()))
            .thenReturn(new OfferMarketPolicy.MarketResolution(true, "SA"));
        when(cityRegistry.cities()).thenReturn(List.of());
        when(features.taxonomyEnabled()).thenReturn(false);
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(false);
        when(candidates.countFreshnessExcludedBySource(anyInt())).thenReturn(Mono.just(Map.of()));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        when(candidates.findMatchingCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        when(ranking.rank(anyList(), any())).thenReturn(List.of());
        when(ranking.diversify(anyList(), anyInt())).thenReturn(List.of());
        when(ranking.page(anyList(), anyInt(), anyInt())).thenReturn(List.of());
        when(matchProfiles.findProfiles(any())).thenReturn(Mono.just(Map.of()));
        when(nearbyBusiness.findWithinLocalBranches(anyDouble(), anyDouble(), anyInt()))
            .thenReturn(Mono.just(List.of()));

        service = new OfferSearchService(
            candidates,
            properties,
            cityRegistry,
            marketPolicy,
            ranking,
            features,
            taxonomy,
            nearbyBusiness,
            matchService,
            matchProfiles,
            cityResolver,
            metrics,
            clock
        );
    }

    private static NearbyQuery query(int limit, int offset) {
        return new NearbyQuery(LAT, LON, RADIUS_METRES, null, null, limit).withOffset(offset);
    }

    @Test
    void candidate_cap_bounds_the_window_by_requested_page() {
        assertThat(OfferSearchService.candidateCap(6, 0)).isEqualTo(30);
        assertThat(OfferSearchService.candidateCap(50, 0)).isEqualTo(250);
        assertThat(OfferSearchService.candidateCap(200, 2000)).isEqualTo(2000);
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_enabled() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);

        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findMatchingCandidates(any(), eq(7), eq(30));
        verify(candidates, never()).findMatchingCandidates(any(), anyInt(), eq(2000));
        verify(candidates, never()).findCandidates(any(), anyInt(), anyInt());
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_disabled() {
        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findCandidates(any(), eq(7), eq(30));
        verify(candidates, never()).findCandidates(any(), anyInt(), eq(2000));
        verify(candidates, never()).findMatchingCandidates(any(), anyInt(), anyInt());
    }

    @Test
    void search_uses_local_branches_only_when_matching_enabled() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);

        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(nearbyBusiness).findWithinLocalBranches(eq(LAT), eq(LON), eq(RADIUS_METRES));
        verify(nearbyBusiness, never()).findWithin(anyDouble(), anyDouble(), anyInt());
    }

    @Test
    void caches_freshness_excluded_count_for_sixty_seconds_per_ttl() {
        when(candidates.countFreshnessExcludedBySource(7))
            .thenReturn(Mono.just(Map.of("source-a", 2L)));

        NearbyQuery request = query(6, 0);
        service.search(request).block();
        service.search(request).block();

        verify(candidates, times(1)).countFreshnessExcludedBySource(7);
        verify(metrics, times(1)).recordFreshnessExcluded("source-a");

        clock.advance(Duration.ofSeconds(61));
        service.search(request).block();

        verify(candidates, times(2)).countFreshnessExcludedBySource(7);
        verify(metrics, times(2)).recordFreshnessExcluded("source-a");

        when(properties.freshnessTtlDays()).thenReturn(3);
        service.search(request).block();

        verify(candidates, times(1)).countFreshnessExcludedBySource(3);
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
