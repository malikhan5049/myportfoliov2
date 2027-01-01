package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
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
import com.okta.developer.mfg.config.OfferSearchProperties;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.matching.CityResolver;
import com.okta.developer.mfg.service.matching.NearbyBusinessService;
import com.okta.developer.mfg.service.matching.OfferMatchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class OfferSearchServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;
    private static final int RADIUS_METRES = 5_000;

    private OfferCandidateRepository candidates;
    private OfferLifecycleProperties properties;
    private OfferSearchProperties searchProperties;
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

        searchProperties = new OfferSearchProperties(Duration.ofSeconds(5), 32, Duration.ofSeconds(1));
        service = serviceWith(searchProperties);
    }

    private OfferSearchService serviceWith(OfferSearchProperties search) {
        return new OfferSearchService(
            candidates,
            properties,
            search,
            cityRegistry,
            marketPolicy,
            ranking,
            features,
            taxonomy,
            nearbyBusiness,
            matchService,
            matchProfiles,
            cityResolver,
            metrics
        );
    }

    private static NearbyQuery query(int limit, int offset) {
        return new NearbyQuery(LAT, LON, RADIUS_METRES, null, null, limit).withOffset(offset);
    }

    @Test
    void candidate_cap_uses_a_stable_bounded_window_for_every_page() {
        assertThat(OfferSearchService.candidateCap(6, 0)).isEqualTo(500);
        assertThat(OfferSearchService.candidateCap(50, 0)).isEqualTo(500);
        assertThat(OfferSearchService.candidateCap(200, 2000)).isEqualTo(500);
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_enabled() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);

        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findMatchingCandidates(any(), eq(7), eq(500));
        verify(candidates, never()).findMatchingCandidates(any(), anyInt(), eq(2000));
        verify(candidates, never()).findCandidates(any(), anyInt(), anyInt());
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_disabled() {
        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findCandidates(any(), eq(7), eq(500));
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
    void records_freshness_excluded_count_on_every_search_for_observability_accuracy() {
        when(candidates.countFreshnessExcludedBySource(7))
            .thenReturn(Mono.just(Map.of("source-a", 2L)));

        NearbyQuery request = query(6, 0);
        service.search(request).block();
        service.search(request).block();

        verify(candidates, times(2)).countFreshnessExcludedBySource(7);
        verify(metrics, times(2)).recordFreshnessExcluded("source-a");
    }

    @Test
    void records_candidate_fetch_build_response_and_total_phase_timers() {
        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(metrics).recordPhase(eq("candidate_fetch"), any(Duration.class));
        verify(metrics).recordPhase(eq("build_response"), any(Duration.class));
        verify(metrics).recordPhase(eq("total"), any(Duration.class));
    }

    @Test
    void bulkhead_rejects_concurrent_search_with_503_and_records_busy_rejection() {
        service = serviceWith(new OfferSearchProperties(Duration.ofSeconds(5), 1, Duration.ofSeconds(1)));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.never());

        Disposable held = service.search(query(6, 0)).subscribe();

        Throwable error = catchThrowable(() -> service.search(query(6, 0)).block());
        assertThat(error).isInstanceOf(ResponseStatusException.class);
        ResponseStatusException status = (ResponseStatusException) error;
        assertThat(status.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(status.getReason()).isEqualTo("search_busy");
        verify(metrics).recordRejected("busy");

        held.dispose();

        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        assertThat(service.search(query(6, 0)).block()).isNotNull();
    }

    @Test
    void overall_timeout_maps_to_504_search_timeout_and_releases_the_bulkhead() {
        service = serviceWith(new OfferSearchProperties(Duration.ofMillis(50), 1, Duration.ofMillis(10)));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.never());

        Throwable error = catchThrowable(() -> service.search(query(6, 0)).block());
        assertThat(error).isInstanceOf(ResponseStatusException.class);
        ResponseStatusException status = (ResponseStatusException) error;
        assertThat(status.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(status.getReason()).isEqualTo("search_timeout");
        verify(metrics).recordTimeout();

        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        assertThat(service.search(query(6, 0)).block()).isNotNull();
    }
}
